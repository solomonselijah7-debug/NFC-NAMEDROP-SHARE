package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.data.firebase.OperationType
import com.example.data.firebase.handleFirestoreError
import com.example.data.model.ContactCardProfile
import com.example.data.model.DropRecord
import com.example.data.model.DropType
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class NameDropRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    fun observeMyCard(userId: String): Flow<ContactCardProfile?> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch" }
        val docRef = db.collection("users").document(userId)
        emitAll(
            docRef.snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(
                            ContactCardProfile::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    } else {
                        null
                    }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, docRef.path)
                    }
                    throw error
                }
        )
    }

    suspend fun saveMyCard(profile: ContactCardProfile): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid)
            docPath = docRef.path

            val safeName = profile.displayName.trim().take(60).ifBlank { "NameDrop User" }
            val safePhone = profile.phoneNumber.trim().take(30)
            val safeEmail = profile.email.trim().take(100)
            val safeSocial = profile.socialHandle.trim().take(60)
            val safeTagline = profile.tagline.trim().take(140)
            val safeStyle = profile.posterEnum.name
            val safeToken = profile.shareToken.trim().take(32).ifBlank {
                uid.take(8).uppercase()
            }
            val safeAvatar = profile.avatarUri?.trim()?.take(500)?.takeIf { it.isNotBlank() }

            val existing = docRef.get().await()
            if (existing.exists()) {
                val updates = mutableMapOf<String, Any>(
                    "displayName" to safeName,
                    "phoneNumber" to safePhone,
                    "email" to safeEmail,
                    "socialHandle" to safeSocial,
                    "tagline" to safeTagline,
                    "posterStyle" to safeStyle,
                    "shareToken" to safeToken,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (safeAvatar != null) {
                    updates["avatarUri"] = safeAvatar
                }
                docRef.update(updates).await()
            } else {
                val payload = mutableMapOf<String, Any>(
                    "userId" to uid,
                    "displayName" to safeName,
                    "phoneNumber" to safePhone,
                    "email" to safeEmail,
                    "socialHandle" to safeSocial,
                    "tagline" to safeTagline,
                    "posterStyle" to safeStyle,
                    "shareToken" to safeToken,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (safeAvatar != null) {
                    payload["avatarUri"] = safeAvatar
                }
                docRef.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    fun observeDrops(userId: String): Flow<List<DropRecord>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch" }
        val path = "users/$userId/drops"
        emitAll(
            db.collection("users")
                .document(userId)
                .collection("drops")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        DropRecord::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun recordDrop(record: DropRecord): Result<String> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/drops"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("drops").document()
            docPath = docRef.path

            val safeRssi = record.rssiDbm.coerceIn(-100L, 0L)
            val safeScore = record.topEdgeScore.coerceIn(0.0, 1.0)
            val payload = mapOf<String, Any>(
                "userId" to uid,
                "peerName" to record.peerName.trim().take(60).ifBlank { "Nearby Peer" },
                "peerPhone" to record.peerPhone.trim().take(30),
                "peerEmail" to record.peerEmail.trim().take(100),
                "peerSocial" to record.peerSocial.trim().take(60),
                "peerTagline" to record.peerTagline.trim().take(140),
                "peerPosterStyle" to record.peerPosterEnum.name,
                "dropType" to record.dropTypeEnum.name,
                "rssiDbm" to safeRssi,
                "topEdgeScore" to safeScore,
                "savedToContacts" to record.savedToContacts,
                "note" to record.note.trim().take(240),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateDropStatus(
        dropId: String,
        dropType: DropType,
        savedToContacts: Boolean,
        note: String
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/drops/$dropId"
        return try {
            val uid = requireUserId()
            require(dropId.isNotBlank()) { "Drop ID must not be blank" }
            val docRef = db.collection("users").document(uid).collection("drops").document(dropId)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "dropType" to dropType.name,
                    "savedToContacts" to savedToContacts,
                    "note" to note.trim().take(240),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteDrop(dropId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/drops/$dropId"
        return try {
            val uid = requireUserId()
            require(dropId.isNotBlank()) { "Drop ID must not be blank" }
            val docRef = db.collection("users").document(uid).collection("drops").document(dropId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }
}
