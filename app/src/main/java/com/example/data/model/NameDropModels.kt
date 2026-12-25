package com.example.data.model

import android.net.Uri
import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class PosterStyle(val label: String) {
    AURORA("Liquid Aurora"),
    PRISM("Iridescent Prism"),
    NEON_COBALT("Neon Cobalt"),
    VOID_VIOLET("Void Violet");

    companion object {
        fun fromRaw(raw: String?): PosterStyle =
            entries.firstOrNull { it.name == raw } ?: AURORA
    }
}

enum class DropType(val label: String) {
    CONTACT_RECEIVED("Contact Received"),
    CONTACT_SWAPPED("Contact Swapped"),
    CONTACT_DECLINED("Declined / Unreceived"),
    PHOTO_SHARED("Photos Shared"),
    PHOTO_RECEIVED("Photos Received");

    companion object {
        fun fromRaw(raw: String?): DropType =
            entries.firstOrNull { it.name == raw } ?: CONTACT_RECEIVED
    }
}

@Keep
@IgnoreExtraProperties
data class ContactCardProfile(
    val userId: String = "",
    val displayName: String = "",
    val phoneNumber: String = "",
    val email: String = "",
    val socialHandle: String = "",
    val tagline: String = "",
    val posterStyle: String = PosterStyle.AURORA.name,
    val avatarUri: String? = null,
    val shareToken: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val posterEnum: PosterStyle
        get() = PosterStyle.fromRaw(posterStyle)
}

@Keep
@IgnoreExtraProperties
data class DropRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val peerName: String = "",
    val peerPhone: String = "",
    val peerEmail: String = "",
    val peerSocial: String = "",
    val peerTagline: String = "",
    val peerPosterStyle: String = PosterStyle.PRISM.name,
    val dropType: String = DropType.CONTACT_RECEIVED.name,
    val rssiDbm: Long = -45L,
    val topEdgeScore: Double = 0.95,
    val savedToContacts: Boolean = false,
    val note: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val dropTypeEnum: DropType
        get() = DropType.fromRaw(dropType)

    val peerPosterEnum: PosterStyle
        get() = PosterStyle.fromRaw(peerPosterStyle)
}

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

data class ProximityTelemetry(
    val isListening: Boolean = false,
    val isAdvertising: Boolean = false,
    val rawRssiDbm: Int? = null,
    val smoothedRssiDbm: Int? = null,
    val thresholdDbm: Int = -55,
    val rssiPasses: Boolean = false,
    val hasPhysicalProximitySensor: Boolean = false,
    val topProximityNear: Boolean = false,
    val pitchDegrees: Float = 0f,
    val orientationAligned: Boolean = true,
    val topEdgeScore: Float = 0f,
    val dwellProgress: Float = 0f,
    val nearestPeerLabel: String? = null,
    val nearbyPeerCount: Int = 0,
    val gateStatusReason: String = "Standby — toggle NameDrop Active on both phones",
    val strictSensorMode: Boolean = false,
    val bluetoothHardwareReady: Boolean = true
)

sealed interface IncomingDropPayload {
    val id: String
    val rssiDbm: Int
    val topEdgeScore: Float
    val requiresUnlock: Boolean
    val triggeredAtMs: Long
    val isDemo: Boolean

    data class ContactDrop(
        override val id: String,
        val peerName: String,
        val peerPhone: String,
        val peerEmail: String,
        val peerSocial: String,
        val peerTagline: String,
        val posterStyle: PosterStyle,
        override val rssiDbm: Int,
        override val topEdgeScore: Float,
        override val requiresUnlock: Boolean,
        override val triggeredAtMs: Long = System.currentTimeMillis(),
        override val isDemo: Boolean = false
    ) : IncomingDropPayload

    data class PhotoDrop(
        override val id: String,
        val senderName: String,
        val photoUris: List<Uri>,
        val photoCount: Int,
        val mimeType: String = "*/*",
        val summaryLabel: String,
        override val rssiDbm: Int,
        override val topEdgeScore: Float,
        override val requiresUnlock: Boolean,
        val isOutgoingHandoff: Boolean = false,
        override val triggeredAtMs: Long = System.currentTimeMillis(),
        override val isDemo: Boolean = false
    ) : IncomingDropPayload
}
