package com.example.nfc

import android.app.KeyguardManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.nfc.cardemulation.HostApduService
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.util.Log
import androidx.core.app.NotificationCompat
import com.example.NameDropOverlayActivity
import com.example.R
import com.example.data.model.IncomingDropPayload
import com.example.data.model.PosterStyle
import com.example.service.NameDropRuntimeBus
import com.example.service.NameDropService
import com.example.util.HapticsHelper

data class NfcContactPayload(
    val name: String,
    val handle: String = "",
    val phone: String = "",
    val email: String = "",
    val message: String = "",
    val mode: String = MODE_CONTACT,
    val mediaCount: Int = 0
) {
    val isMediaMode: Boolean
        get() = mode.equals(MODE_MEDIA, ignoreCase = true) && mediaCount > 0

    companion object {
        const val MODE_CONTACT = "CONTACT"
        const val MODE_MEDIA = "MEDIA"
    }
}

class NameDropHceService : HostApduService() {

    companion object {
        private const val TAG = "NameDropHceService"
        private const val CHANNEL_INCOMING = "namedrop_incoming_channel"
        private const val NOTIFICATION_ID_NFC_INCOMING = 4003
        const val AID_HEX = "F04E44524F5001"
        const val DEFAULT_PAYLOAD = "NAME:Elijah|HANDLE:@elijah|MSG:Hi from NFC NameDrop Share!"
        private const val MAX_PAYLOAD_BYTES = 220

        // SELECT APDU header + length (0x07) + AID (F04E44524F5001)
        val SELECT_APDU = byteArrayOf(
            0x00, 0xA4.toByte(), 0x04, 0x00, 0x07,
            0xF0.toByte(), 0x4E, 0x44, 0x52, 0x4F, 0x50, 0x01
        )
        val STATUS_OK = byteArrayOf(0x90.toByte(), 0x00)
        val STATUS_UNKNOWN = byteArrayOf(0x6F, 0x00)

        // Active payload advertised over NFC HCE (Contact card by default; temporarily MEDIA during Gallery Share)
        @Volatile
        var currentPayload: String = DEFAULT_PAYLOAD

        @Volatile
        private var savedContactPayload: String = DEFAULT_PAYLOAD

        fun updateFromProfile(
            profile: com.example.data.model.ContactCardProfile
        ) {
            val encoded = encodePayload(
                name = profile.displayName,
                handle = profile.socialHandle,
                phone = profile.phoneNumber,
                email = profile.email,
                message = profile.tagline
            )
            savedContactPayload = encoded
            if (!parsePayload(currentPayload).isMediaMode) {
                currentPayload = encoded
            }
        }

        fun updateFromCachedFields(
            name: String,
            handle: String,
            phone: String,
            email: String,
            message: String
        ) {
            if (name.isBlank() && handle.isBlank() && phone.isBlank() && email.isBlank()) return
            val encoded = encodePayload(
                name = name,
                handle = handle,
                phone = phone,
                email = email,
                message = message
            )
            savedContactPayload = encoded
            if (!parsePayload(currentPayload).isMediaMode) {
                currentPayload = encoded
            }
        }

        fun setTemporaryMediaSharePayload(senderName: String, mediaCount: Int) {
            val safeName = sanitizeField(senderName).ifBlank {
                parsePayload(savedContactPayload).name.ifBlank { "Nearby Phone" }
            }
            val safeCount = mediaCount.coerceAtLeast(1)
            currentPayload = encodePayload(
                name = safeName,
                message = "$safeCount item${if (safeCount == 1) "" else "s"} ready via Quick Share",
                mode = NfcContactPayload.MODE_MEDIA,
                mediaCount = safeCount
            )
        }

        fun restoreContactPayload() {
            currentPayload = savedContactPayload
        }

        fun buildTwoWaySelectApdu(outgoingPayload: String = currentPayload): ByteArray {
            val payloadBytes = outgoingPayload.toByteArray(Charsets.UTF_8)
            val safePayload = if (payloadBytes.size > MAX_PAYLOAD_BYTES) {
                payloadBytes.copyOf(MAX_PAYLOAD_BYTES)
            } else {
                payloadBytes
            }
            return SELECT_APDU + safePayload
        }

        fun encodePayload(
            name: String,
            handle: String = "",
            phone: String = "",
            email: String = "",
            message: String = "",
            mode: String = NfcContactPayload.MODE_CONTACT,
            mediaCount: Int = 0
        ): String {
            val cleanName = sanitizeField(name).ifBlank { "Elijah" }
            val cleanHandle = sanitizeField(handle)
            val cleanPhone = sanitizeField(phone)
            val cleanEmail = sanitizeField(email)
            val cleanMessage = sanitizeField(message).ifBlank { "Hi from NFC NameDrop Share!" }

            val parts = mutableListOf<String>()
            if (mode.equals(NfcContactPayload.MODE_MEDIA, ignoreCase = true) && mediaCount > 0) {
                parts += "MODE:MEDIA"
                parts += "COUNT:$mediaCount"
            }
            parts += "NAME:$cleanName"
            if (cleanHandle.isNotBlank()) parts += "HANDLE:$cleanHandle"
            if (cleanPhone.isNotBlank()) parts += "PHONE:$cleanPhone"
            if (cleanEmail.isNotBlank()) parts += "EMAIL:$cleanEmail"
            if (cleanMessage.isNotBlank()) parts += "MSG:$cleanMessage"

            var joined = parts.joinToString("|")
            val bytes = joined.toByteArray(Charsets.UTF_8)
            if (bytes.size > MAX_PAYLOAD_BYTES) {
                val overflow = bytes.size - MAX_PAYLOAD_BYTES
                val allowedMsg = (cleanMessage.length - overflow).coerceAtLeast(16)
                parts[parts.lastIndex] = "MSG:${cleanMessage.take(allowedMsg)}"
                joined = parts.joinToString("|")
            }
            return joined
        }

        fun parsePayload(raw: String): NfcContactPayload {
            val trimmed = raw.trim()
            if (trimmed.isBlank()) {
                return NfcContactPayload(name = "Nearby NFC Device")
            }
            var name = ""
            var handle = ""
            var phone = ""
            var email = ""
            var message = ""
            var mode = NfcContactPayload.MODE_CONTACT
            var mediaCount = 0

            var matchedAnyKey = false
            trimmed.split("|").forEach { segment ->
                val idx = segment.indexOf(':')
                if (idx > 0) {
                    val key = segment.substring(0, idx).trim().uppercase()
                    val value = segment.substring(idx + 1).trim()
                    when (key) {
                        "MODE" -> {
                            mode = value.uppercase()
                            matchedAnyKey = true
                        }
                        "COUNT" -> {
                            mediaCount = value.toIntOrNull()?.coerceAtLeast(0) ?: 0
                            matchedAnyKey = true
                        }
                        "NAME" -> {
                            name = value
                            matchedAnyKey = true
                        }
                        "HANDLE" -> {
                            handle = value
                            matchedAnyKey = true
                        }
                        "PHONE" -> {
                            phone = value
                            matchedAnyKey = true
                        }
                        "EMAIL" -> {
                            email = value
                            matchedAnyKey = true
                        }
                        "MSG" -> {
                            message = value
                            matchedAnyKey = true
                        }
                    }
                }
            }

            return if (matchedAnyKey) {
                NfcContactPayload(
                    name = name.ifBlank { handle.ifBlank { "Nearby NFC Device" } },
                    handle = handle,
                    phone = phone,
                    email = email,
                    message = message,
                    mode = mode,
                    mediaCount = mediaCount
                )
            } else {
                NfcContactPayload(name = "Nearby NFC Device", message = trimmed)
            }
        }

        fun toIncomingDropPayload(
            parsed: NfcContactPayload,
            nowMs: Long = System.currentTimeMillis(),
            requiresUnlock: Boolean = false
        ): IncomingDropPayload {
            return if (parsed.isMediaMode) {
                val count = parsed.mediaCount.coerceAtLeast(1)
                IncomingDropPayload.PhotoDrop(
                    id = "nfc_photo_$nowMs",
                    senderName = parsed.name,
                    photoUris = emptyList(),
                    photoCount = count,
                    mimeType = "image/*",
                    summaryLabel = parsed.message.ifBlank {
                        "$count photo${if (count == 1) "" else "s"} ready via Quick Share"
                    },
                    rssiDbm = -24,
                    topEdgeScore = 1.0f,
                    requiresUnlock = requiresUnlock,
                    isOutgoingHandoff = false,
                    triggeredAtMs = nowMs,
                    isDemo = false
                )
            } else {
                IncomingDropPayload.ContactDrop(
                    id = "nfc_contact_$nowMs",
                    peerName = parsed.name,
                    peerPhone = parsed.phone,
                    peerEmail = parsed.email,
                    peerSocial = parsed.handle,
                    peerTagline = parsed.message.ifBlank { "Shared via NFC NameDrop" },
                    posterStyle = PosterStyle.AURORA,
                    rssiDbm = -24,
                    topEdgeScore = 1.0f,
                    requiresUnlock = requiresUnlock,
                    triggeredAtMs = nowMs,
                    isDemo = false
                )
            }
        }

        private fun sanitizeField(value: String): String =
            value.replace("|", " ").replace("\n", " ").replace("\r", " ").trim()
    }

    override fun processCommandApdu(commandApdu: ByteArray?, extras: Bundle?): ByteArray {
        if (commandApdu == null) return STATUS_UNKNOWN
        if (commandApdu.size >= SELECT_APDU.size &&
            commandApdu.copyOfRange(0, SELECT_APDU.size).contentEquals(SELECT_APDU)
        ) {
            val peerPayloadText = if (commandApdu.size > SELECT_APDU.size) {
                String(
                    commandApdu.copyOfRange(SELECT_APDU.size, commandApdu.size),
                    Charsets.UTF_8
                )
            } else {
                ""
            }
            val parsedPeer = if (peerPayloadText.isNotBlank()) {
                parsePayload(peerPayloadText)
            } else {
                NfcContactPayload(
                    name = "Nearby NFC Phone",
                    message = "Held close via NFC NameDrop"
                )
            }
            dispatchIncomingTapOverlay(parsedPeer)

            val dataBytes = currentPayload.toByteArray(Charsets.UTF_8)
            return dataBytes + STATUS_OK
        }
        return STATUS_UNKNOWN
    }

    override fun onDeactivated(reason: Int) {
        // Called when the two phones move apart
    }

    @Suppress("DEPRECATION")
    private fun dispatchIncomingTapOverlay(parsed: NfcContactPayload) {
        val now = System.currentTimeMillis()
        val keyguardManager = getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        val isLocked = keyguardManager?.isKeyguardLocked == true
        val payload = toIncomingDropPayload(parsed = parsed, nowMs = now, requiresUnlock = isLocked)

        runCatching { HapticsHelper.playNameDropPulse(applicationContext) }
        NameDropRuntimeBus.triggerDropOverlay(payload)

        // Pop the frosted overlay up immediately even if the user is outside the app or on the lock screen
        if (!NameDropRuntimeBus.isAppInForeground.value || isLocked) {
            val powerManager = getSystemService(Context.POWER_SERVICE) as? PowerManager
            if (powerManager != null && !powerManager.isInteractive) {
                runCatching {
                    val wl = powerManager.newWakeLock(
                        PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP,
                        "NameDrop:NfcWake"
                    )
                    wl.acquire(4_000L)
                }
            }

            val overlayIntent = Intent(this, NameDropOverlayActivity::class.java).apply {
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP
                )
                putExtra(NameDropService.EXTRA_LOCKED_MODE, isLocked)
                putExtra(NameDropService.EXTRA_TRIGGER_TS, now)
            }

            runCatching { startActivity(overlayIntent) }
                .onFailure { Log.w(TAG, "Deferred NFC overlay launch to fullScreenIntent: ${it.message}") }

            postIncomingFullScreenNotification(overlayIntent, payload)
        }
    }

    private fun postIncomingFullScreenNotification(overlayIntent: Intent, payload: IncomingDropPayload) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_INCOMING,
                getString(R.string.channel_namedrop_incoming),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
            }
            nm.createNotificationChannel(channel)
        }

        val fullScreenPendingIntent = PendingIntent.getActivity(
            this,
            202,
            overlayIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val title = when (payload) {
            is IncomingDropPayload.ContactDrop -> "NameDrop from ${payload.peerName}"
            is IncomingDropPayload.PhotoDrop -> "${payload.senderName} is sharing ${payload.photoCount} photo${if (payload.photoCount == 1) "" else "s"}"
        }
        val notif = NotificationCompat.Builder(this, CHANNEL_INCOMING)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText("Tap to open NameDrop overlay")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setFullScreenIntent(fullScreenPendingIntent, true)
            .build()
        nm.notify(NOTIFICATION_ID_NFC_INCOMING, notif)
    }
}
