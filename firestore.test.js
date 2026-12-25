const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_uid_123";
const BOB_UID = "bob_uid_456";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

function validCard(uid, now = new Date(Date.now() - 2000)) {
  return {
    userId: uid,
    displayName: "Alex Rivera",
    phoneNumber: "+1 415 555 0199",
    email: "alex@example.com",
    socialHandle: "@alexrivera",
    tagline: "Design & hardware enthusiast",
    posterStyle: "AURORA",
    shareToken: "ND8A92K1",
    createdAt: now,
    updatedAt: now,
  };
}

function validDrop(uid, now = new Date(Date.now() - 2000)) {
  return {
    userId: uid,
    peerName: "Maya Lin",
    peerPhone: "+1 415 555 0142",
    peerEmail: "maya@studio.io",
    peerSocial: "@mayalin",
    peerTagline: "Spatial UI & BLE audio",
    peerPosterStyle: "PRISM",
    dropType: "CONTACT_RECEIVED",
    rssiDbm: -38,
    topEdgeScore: 0.94,
    savedToContacts: true,
    note: "Met at the hardware lab!",
    createdAt: now,
    updatedAt: now,
  };
}

test("Unauthenticated user cannot read or write ContactCard or Drops", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).set(validCard(ALICE_UID)));
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("drops").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("drops").doc("drop_1").set(validDrop(ALICE_UID)));
});

test("Owner can create, read, and partially update ContactCard; rejects ghost fields & immutable mutations", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const cardRef = aliceDb.collection("users").doc(ALICE_UID);

  await assertSucceeds(cardRef.set(validCard(ALICE_UID)));
  await assertSucceeds(cardRef.get());

  await assertSucceeds(
    cardRef.update({
      tagline: "Building seamless Bluetooth drops",
      posterStyle: "PRISM",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Ghost field rejected
  await assertFails(
    cardRef.update({
      isVerified: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Immutable createdAt mutation rejected
  await assertFails(
    cardRef.update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Future timestamp rejected
  await assertFails(
    cardRef.update({
      updatedAt: new Date(Date.now() + 60000),
    })
  );
});

test("Cross-user access to ContactCard and Drops is strictly denied", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(BOB_UID).set(validCard(BOB_UID));
    await db.collection("users").doc(BOB_UID).collection("drops").doc("drop_bob").set(validDrop(BOB_UID));
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(aliceDb.collection("users").doc(BOB_UID).get());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).update({ displayName: "Hijack", updatedAt: new Date(Date.now() - 500) }));
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("drops").get());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("drops").doc("drop_bob").get());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("drops").doc("drop_new").set(validDrop(BOB_UID)));
});

test("Owner can create, list, update (unreceive/note), and delete DropRecords; rejects @DocumentId id field", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const dropsCol = aliceDb.collection("users").doc(ALICE_UID).collection("drops");

  // Empty list query succeeds
  await assertSucceeds(dropsCol.get());

  // Create valid drop (no 'id' field)
  await assertSucceeds(dropsCol.doc("drop_1").set(validDrop(ALICE_UID)));

  // Reject payload containing 'id' field
  await assertFails(
    dropsCol.doc("drop_2").set({
      id: "drop_2",
      ...validDrop(ALICE_UID),
    })
  );

  // Partial update to mark unreceived/declined and add note succeeds
  await assertSucceeds(
    dropsCol.doc("drop_1").update({
      dropType: "CONTACT_DECLINED",
      savedToContacts: false,
      note: "Unreceived by user",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject invalid RSSI out of bounds
  await assertFails(
    dropsCol.doc("drop_3").set({
      ...validDrop(ALICE_UID),
      rssiDbm: 15,
    })
  );

  await assertSucceeds(dropsCol.doc("drop_1").delete());
});
