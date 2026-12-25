package com.example

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.firebase.configureAppCheck
import com.example.data.model.DropRecord
import com.example.data.model.DropType
import com.example.data.model.IncomingDropPayload
import com.example.data.model.PosterStyle
import com.example.data.repository.NameDropRepository
import com.example.service.NameDropRuntimeBus
import com.example.service.NameDropService
import com.example.ui.ActiveDropOutcome
import com.example.ui.components.ContactCardOverlay
import com.example.ui.theme.NameDropTheme
import com.example.util.ContactsHelper
import com.example.util.QuickShareHelper
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.launch

class NameDropOverlayActivity : ComponentActivity() {

    private var intentTriggerCounter = mutableLongStateOf(0L)

    @Suppress("DEPRECATION")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureAppCheck(this, intent)
        enableEdgeToEdge()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                    WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
            )
        }

        intentTriggerCounter.longValue = intent.getLongExtra(
            NameDropService.EXTRA_TRIGGER_TS,
            System.currentTimeMillis()
        )

        val repository = NameDropRepository(applicationContext)

        setContent {
            NameDropTheme {
                val activeDrop by NameDropRuntimeBus.activeOverlayDrop.collectAsStateWithLifecycle()
                val scope = rememberCoroutineScope()
                var outcome by remember { mutableStateOf(ActiveDropOutcome()) }

                val keyguardManager = remember {
                    getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
                }

                LaunchedEffect(activeDrop) {
                    if (activeDrop == null) {
                        finish()
                    }
                }

                BackHandler {
                    NameDropRuntimeBus.dismissOverlay()
                    finish()
                }

                Box(modifier = Modifier.fillMaxSize()) {
                    val drop = activeDrop
                    if (drop != null) {
                        val effectiveDrop = if (keyguardManager.isKeyguardLocked && !drop.requiresUnlock) {
                            when (drop) {
                                is IncomingDropPayload.ContactDrop -> drop.copy(requiresUnlock = true)
                                is IncomingDropPayload.PhotoDrop -> drop.copy(requiresUnlock = true)
                            }
                        } else {
                            drop
                        }

                        ContactCardOverlay(
                            payload = effectiveDrop,
                            outcome = outcome,
                            onReceiveContact = { contactDrop, isSwap ->
                                scope.launch {
                                    val contactRes = ContactsHelper.saveContactToDevice(
                                        context = this@NameDropOverlayActivity,
                                        displayName = contactDrop.peerName,
                                        phoneNumber = contactDrop.peerPhone,
                                        email = contactDrop.peerEmail,
                                        socialHandle = contactDrop.peerSocial,
                                        tagline = contactDrop.peerTagline
                                    )
                                    val uid = Firebase.auth.currentUser?.uid
                                    val dropId = if (uid != null) {
                                        repository.recordDrop(
                                            DropRecord(
                                                userId = uid,
                                                peerName = contactDrop.peerName,
                                                peerPhone = contactDrop.peerPhone,
                                                peerEmail = contactDrop.peerEmail,
                                                peerSocial = contactDrop.peerSocial,
                                                peerTagline = contactDrop.peerTagline,
                                                peerPosterStyle = contactDrop.posterStyle.name,
                                                dropType = if (isSwap) DropType.CONTACT_SWAPPED.name else DropType.CONTACT_RECEIVED.name,
                                                rssiDbm = contactDrop.rssiDbm.toLong(),
                                                topEdgeScore = contactDrop.topEdgeScore.toDouble(),
                                                savedToContacts = contactRes.isSuccess,
                                                note = if (isSwap) "Swapped over lock screen" else "Received via NameDrop"
                                            )
                                        ).getOrNull()
                                    } else null

                                    outcome = ActiveDropOutcome(
                                        dropId = dropId,
                                        rawContactId = contactRes.getOrNull(),
                                        received = true,
                                        swapped = isSwap,
                                        statusBanner = if (contactRes.isSuccess) {
                                            "Saved ${contactDrop.peerName} to Contacts"
                                        } else {
                                            "Accepted ${contactDrop.peerName}"
                                        }
                                    )
                                }
                            },
                            onUnreceiveOrDeclineContact = { contactDrop ->
                                scope.launch {
                                    outcome.rawContactId?.let {
                                        ContactsHelper.removeSavedContact(this@NameDropOverlayActivity, it)
                                    }
                                    val existingId = outcome.dropId
                                    if (existingId != null && Firebase.auth.currentUser != null) {
                                        repository.updateDropStatus(
                                            dropId = existingId,
                                            dropType = DropType.CONTACT_DECLINED,
                                            savedToContacts = false,
                                            note = "Unreceived from lock-screen overlay"
                                        )
                                    }
                                    NameDropRuntimeBus.dismissOverlay()
                                    finish()
                                }
                            },
                            onAcceptPhotos = { photoDrop ->
                                scope.launch {
                                    val uid = Firebase.auth.currentUser?.uid
                                    if (uid != null) {
                                        repository.recordDrop(
                                            DropRecord(
                                                userId = uid,
                                                peerName = photoDrop.senderName,
                                                peerTagline = photoDrop.summaryLabel,
                                                peerPosterStyle = PosterStyle.NEON_COBALT.name,
                                                dropType = DropType.PHOTO_RECEIVED.name,
                                                rssiDbm = photoDrop.rssiDbm.toLong(),
                                                topEdgeScore = photoDrop.topEdgeScore.toDouble(),
                                                savedToContacts = false,
                                                note = "Accepted via Quick Share Bridge"
                                            )
                                        )
                                    }
                                    if (photoDrop.photoUris.isNotEmpty()) {
                                        QuickShareHelper.launchQuickShareHandoff(
                                            this@NameDropOverlayActivity,
                                            photoDrop.photoUris,
                                            mimeType = photoDrop.mimeType
                                        )
                                        NameDropRuntimeBus.clearArmedPhotos()
                                    } else {
                                        android.widget.Toast.makeText(
                                            this@NameDropOverlayActivity,
                                            "Ready to receive ${photoDrop.photoCount} item(s) via Quick Share",
                                            android.widget.Toast.LENGTH_LONG
                                        ).show()
                                    }
                                    NameDropRuntimeBus.dismissOverlay()
                                    finish()
                                }
                            },
                            onDismiss = {
                                NameDropRuntimeBus.dismissOverlay()
                                finish()
                            }
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        intentTriggerCounter.longValue = intent.getLongExtra(
            NameDropService.EXTRA_TRIGGER_TS,
            System.currentTimeMillis()
        )
    }
}
