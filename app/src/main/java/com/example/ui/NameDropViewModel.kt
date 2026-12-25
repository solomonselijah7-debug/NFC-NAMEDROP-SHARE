package com.example.ui

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.ContactCardProfile
import com.example.data.model.DropRecord
import com.example.data.model.DropType
import com.example.data.model.IncomingDropPayload
import com.example.data.model.PosterStyle
import com.example.data.model.ProximityTelemetry
import com.example.data.model.UiState
import com.example.data.preferences.LocalNameDropSettings
import com.example.data.preferences.LocalPrefsRepository
import com.example.data.repository.ExtractedContact
import com.example.data.repository.GeminiAiRepository
import com.example.data.repository.NameDropRepository
import com.example.nfc.NameDropHceService
import com.example.service.NameDropRuntimeBus
import com.example.service.NameDropService
import com.example.util.ContactsHelper
import com.example.util.HapticsHelper
import com.example.util.QuickShareHelper
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ActiveDropOutcome(
    val dropId: String? = null,
    val rawContactId: Long? = null,
    val received: Boolean = false,
    val swapped: Boolean = false,
    val statusBanner: String? = null
)

class NameDropViewModel(
    private val repository: NameDropRepository,
    private val geminiRepo: GeminiAiRepository,
    private val prefsRepo: LocalPrefsRepository,
    private val currentUserId: String
) : ViewModel() {

    val settingsState: StateFlow<LocalNameDropSettings> = prefsRepo.settingsFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = LocalNameDropSettings()
        )

    val myCardState: StateFlow<UiState<ContactCardProfile>> = repository.observeMyCard(currentUserId)
        .map<ContactCardProfile?, UiState<ContactCardProfile>> { profile ->
            val resolved = profile ?: defaultProfileFromAuth()
            prefsRepo.cacheCardSummary(resolved)
            NameDropHceService.updateFromProfile(resolved)
            UiState.Success(resolved)
        }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<com.google.firebase.firestore.FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing Contact Card", rootError)
            emit(UiState.Error(rootError.message ?: "Failed to load Contact Card"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    val dropsState: StateFlow<UiState<List<DropRecord>>> = repository.observeDrops(currentUserId)
        .map<List<DropRecord>, UiState<List<DropRecord>>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<com.google.firebase.firestore.FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing Drop history", rootError)
            emit(UiState.Error(rootError.message ?: "Failed to load Drop history"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    val telemetry: StateFlow<ProximityTelemetry> = NameDropRuntimeBus.telemetry
    val isServiceRunning: StateFlow<Boolean> = NameDropRuntimeBus.isServiceRunning
    val activeOverlayDrop: StateFlow<IncomingDropPayload?> = NameDropRuntimeBus.activeOverlayDrop
    val armedPhotos: StateFlow<List<Uri>> = NameDropRuntimeBus.armedPhotos
    val armedMimeType: StateFlow<String> = NameDropRuntimeBus.armedMimeType

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _aiLoading = MutableStateFlow(false)
    val aiLoading: StateFlow<Boolean> = _aiLoading.asStateFlow()

    private val _aiError = MutableStateFlow<String?>(null)
    val aiError: StateFlow<String?> = _aiError.asStateFlow()

    private val _activeDropOutcome = MutableStateFlow(ActiveDropOutcome())
    val activeDropOutcome: StateFlow<ActiveDropOutcome> = _activeDropOutcome.asStateFlow()

    private fun defaultProfileFromAuth(): ContactCardProfile {
        val user = Firebase.auth.currentUser
        val name = user?.displayName?.takeIf { it.isNotBlank() } ?: "Alex Rivera"
        val email = user?.email.orEmpty()
        val handle = "@" + name.lowercase().replace(Regex("[^a-z0-9]"), "").take(16).ifBlank { "namedrop" }
        return ContactCardProfile(
            userId = currentUserId,
            displayName = name,
            phoneNumber = "+1 415 555 0192",
            email = email,
            socialHandle = handle,
            tagline = "Tap top edges to swap contacts & photos",
            posterStyle = PosterStyle.AURORA.name,
            avatarUri = user?.photoUrl?.toString(),
            shareToken = currentUserId.take(8).uppercase()
        )
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    fun clearAiError() {
        _aiError.value = null
    }

    fun toggleNameDropService(context: Context, enabled: Boolean) {
        viewModelScope.launch {
            prefsRepo.setServiceEnabled(enabled)
            if (enabled) {
                HapticsHelper.playNameDropPulse(context)
                NameDropService.start(context)
                _statusMessage.value = "Live NameDrop Active — bring top camera bars together"
            } else {
                NameDropService.stop(context)
                _statusMessage.value = "NameDrop Off — Demo Mode available for offline preview"
            }
        }
    }

    fun updateRssiThreshold(dbm: Int) {
        viewModelScope.launch {
            prefsRepo.setRssiThreshold(dbm)
        }
    }

    fun updateStrictSensorMode(strict: Boolean) {
        viewModelScope.launch {
            prefsRepo.setStrictTopEdgeSensor(strict)
        }
    }

    fun armMediaForDrop(uris: List<Uri>, mimeType: String) {
        val merged = (NameDropRuntimeBus.armedPhotos.value + uris).distinct()
        NameDropRuntimeBus.setArmedPhotos(merged, mimeType)
        if (uris.isNotEmpty()) {
            _statusMessage.value = "${merged.size} item${if (merged.size == 1) "" else "s"} ready — touch top camera bars to send"
        }
    }

    fun removeArmedPhoto(uri: Uri) {
        val remaining = NameDropRuntimeBus.armedPhotos.value.filterNot { it == uri }
        if (remaining.isEmpty()) {
            NameDropRuntimeBus.clearArmedPhotos()
        } else {
            NameDropRuntimeBus.setArmedPhotos(remaining, NameDropRuntimeBus.armedMimeType.value)
        }
    }

    fun clearArmedPhotos() {
        NameDropRuntimeBus.clearArmedPhotos()
    }

    fun launchQuickShareArmedMedia(context: Context, uris: List<Uri>, mimeType: String) {
        if (uris.isEmpty()) {
            _statusMessage.value = "Pick photos or files first to send via Quick Share"
            return
        }
        HapticsHelper.playNameDropPulse(context)
        val res = QuickShareHelper.launchQuickShareHandoff(
            context = context,
            uris = uris,
            mimeType = mimeType
        )
        res.onSuccess {
            _statusMessage.value = "Quick Share opened with ${uris.size} item${if (uris.size == 1) "" else "s"}"
        }.onFailure { err ->
            _statusMessage.value = err.localizedMessage ?: "Unable to open Quick Share"
        }
    }

    fun saveContactCard(profile: ContactCardProfile, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            val result = repository.saveMyCard(profile)
            result.onSuccess {
                prefsRepo.cacheCardSummary(profile)
                NameDropHceService.updateFromProfile(profile)
                _statusMessage.value = "Contact Card saved & ready for live BLE/NFC drops"
                onDone()
            }.onFailure { err ->
                _statusMessage.value = err.localizedMessage ?: "Failed to save Contact Card"
            }
        }
    }

    fun polishTaglineWithAi(
        displayName: String,
        socialHandle: String,
        currentTagline: String,
        onPolished: (String) -> Unit
    ) {
        viewModelScope.launch {
            _aiLoading.value = true
            _aiError.value = null
            val res = geminiRepo.polishTagline(displayName, socialHandle, currentTagline)
            _aiLoading.value = false
            res.onSuccess(onPolished)
                .onFailure { err ->
                    _aiError.value = err.localizedMessage ?: "Gemini tagline polish failed."
                }
        }
    }

    fun extractContactWithAi(
        rawText: String,
        onExtracted: (ExtractedContact) -> Unit
    ) {
        viewModelScope.launch {
            _aiLoading.value = true
            _aiError.value = null
            val res = geminiRepo.extractContactFromText(rawText)
            _aiLoading.value = false
            res.onSuccess(onExtracted)
                .onFailure { err ->
                    _aiError.value = err.localizedMessage ?: "Gemini extraction failed."
                }
        }
    }

    fun generateIcebreaker(drop: DropRecord) {
        viewModelScope.launch {
            _aiLoading.value = true
            _aiError.value = null
            val myName = (myCardState.value as? UiState.Success)?.data?.displayName ?: "me"
            val res = geminiRepo.generateIcebreaker(drop.peerName, drop.peerTagline, myName)
            _aiLoading.value = false
            res.onSuccess { line ->
                repository.updateDropStatus(
                    dropId = drop.id,
                    dropType = drop.dropTypeEnum,
                    savedToContacts = drop.savedToContacts,
                    note = line
                )
                _statusMessage.value = "Gemini icebreaker added to ${drop.peerName}"
            }.onFailure { err ->
                _aiError.value = err.localizedMessage ?: "Gemini icebreaker failed."
            }
        }
    }

    /**
     * Offline Demo Mode ONLY (does not send real Bluetooth packets or real files).
     */
    fun simulateDemoTap(context: Context, lockedMode: Boolean) {
        if (isServiceRunning.value) {
            _statusMessage.value = "Turn NameDrop OFF first to use offline Demo Mode"
            return
        }
        HapticsHelper.playNameDropPulse(context)
        _activeDropOutcome.value = ActiveDropOutcome()
        val now = System.currentTimeMillis()
        val threshold = settingsState.value.rssiThresholdDbm
        val simulatedRssi = (threshold + 5).coerceAtMost(-32)
        val chosen = if (lockedMode) {
            IncomingDropPayload.ContactDrop(
                id = "demo_locked_$now",
                peerName = "Jordan Vance",
                peerPhone = "+1 650 555 0178",
                peerEmail = "jordan@vance.dev",
                peerSocial = "@jordanvance",
                peerTagline = "Offline Demo • Android systems & ambient UI",
                posterStyle = PosterStyle.AURORA,
                rssiDbm = simulatedRssi,
                topEdgeScore = 0.94f,
                requiresUnlock = true,
                triggeredAtMs = now,
                isDemo = true
            )
        } else {
            IncomingDropPayload.ContactDrop(
                id = "demo_unlocked_$now",
                peerName = "Maya Lin",
                peerPhone = "+1 415 555 0142",
                peerEmail = "maya.lin@studio.io",
                peerSocial = "@mayalin",
                peerTagline = "Offline Demo • Spatial UI & BLE hardware",
                posterStyle = PosterStyle.PRISM,
                rssiDbm = simulatedRssi,
                topEdgeScore = 0.96f,
                requiresUnlock = false,
                triggeredAtMs = now,
                isDemo = true
            )
        }
        NameDropRuntimeBus.triggerDropOverlay(chosen)
    }

    /**
     * Offline Demo Photo Drop preview ONLY (no real files transferred).
     */
    fun simulateDemoPhotoDrop(context: Context) {
        if (isServiceRunning.value) {
            _statusMessage.value = "Turn NameDrop OFF first to use offline Demo Mode"
            return
        }
        HapticsHelper.playNameDropPulse(context)
        _activeDropOutcome.value = ActiveDropOutcome()
        val now = System.currentTimeMillis()
        val threshold = settingsState.value.rssiThresholdDbm
        val payload = IncomingDropPayload.PhotoDrop(
            id = "demo_photo_$now",
            senderName = "Elena Rostova (Demo)",
            photoUris = emptyList(),
            photoCount = 3,
            mimeType = "image/*",
            summaryLabel = "3 sample photos (Offline Demo Preview)",
            rssiDbm = (threshold + 5).coerceAtMost(-31),
            topEdgeScore = 0.95f,
            requiresUnlock = false,
            isOutgoingHandoff = false,
            triggeredAtMs = now,
            isDemo = true
        )
        NameDropRuntimeBus.triggerDropOverlay(payload)
    }

    fun acceptContactDrop(
        context: Context,
        drop: IncomingDropPayload.ContactDrop,
        isSwap: Boolean
    ) {
        viewModelScope.launch {
            if (drop.isDemo) {
                val banner = if (isSwap) {
                    "Demo Preview: Swapped cards with ${drop.peerName}"
                } else {
                    "Demo Preview: Received ${drop.peerName}"
                }
                _activeDropOutcome.value = ActiveDropOutcome(
                    received = true,
                    swapped = isSwap,
                    statusBanner = banner
                )
                _statusMessage.value = banner
                return@launch
            }

            val contactResult = ContactsHelper.saveContactToDevice(
                context = context,
                displayName = drop.peerName,
                phoneNumber = drop.peerPhone,
                email = drop.peerEmail,
                socialHandle = drop.peerSocial,
                tagline = drop.peerTagline
            )
            val savedLocally = contactResult.isSuccess
            val rawId = contactResult.getOrNull()

            val dropType = if (isSwap) DropType.CONTACT_SWAPPED else DropType.CONTACT_RECEIVED
            val myCardName = (myCardState.value as? UiState.Success)?.data?.displayName ?: "your card"
            val note = if (isSwap) "Swapped with $myCardName" else "Received via NameDrop"

            val recordRes = repository.recordDrop(
                DropRecord(
                    userId = currentUserId,
                    peerName = drop.peerName,
                    peerPhone = drop.peerPhone,
                    peerEmail = drop.peerEmail,
                    peerSocial = drop.peerSocial,
                    peerTagline = drop.peerTagline,
                    peerPosterStyle = drop.posterStyle.name,
                    dropType = dropType.name,
                    rssiDbm = drop.rssiDbm.toLong(),
                    topEdgeScore = drop.topEdgeScore.toDouble(),
                    savedToContacts = savedLocally,
                    note = note
                )
            )

            val docId = recordRes.getOrNull()
            val banner = buildString {
                append(if (isSwap) "Swapped cards with ${drop.peerName}" else "Received ${drop.peerName}")
                append(if (savedLocally) " • Saved to Contacts" else " • Cloud saved (grant Contacts permission to write locally)")
            }
            _activeDropOutcome.value = ActiveDropOutcome(
                dropId = docId,
                rawContactId = rawId,
                received = true,
                swapped = isSwap,
                statusBanner = banner
            )
            _statusMessage.value = banner
        }
    }

    fun unreceiveOrDeclineDrop(
        context: Context,
        drop: IncomingDropPayload.ContactDrop
    ) {
        viewModelScope.launch {
            if (drop.isDemo) {
                _statusMessage.value = "Closed offline demo preview"
                dismissOverlay()
                return@launch
            }

            val currentOutcome = _activeDropOutcome.value
            val removedLocal = currentOutcome.rawContactId?.let {
                ContactsHelper.removeSavedContact(context, it)
            } ?: false

            val existingDocId = currentOutcome.dropId
            if (existingDocId != null) {
                repository.updateDropStatus(
                    dropId = existingDocId,
                    dropType = DropType.CONTACT_DECLINED,
                    savedToContacts = false,
                    note = if (removedLocal) "Unreceived & removed from Contacts" else "Unreceived by user"
                )
            } else {
                repository.recordDrop(
                    DropRecord(
                        userId = currentUserId,
                        peerName = drop.peerName,
                        peerPhone = drop.peerPhone,
                        peerEmail = drop.peerEmail,
                        peerSocial = drop.peerSocial,
                        peerTagline = drop.peerTagline,
                        peerPosterStyle = drop.posterStyle.name,
                        dropType = DropType.CONTACT_DECLINED.name,
                        rssiDbm = drop.rssiDbm.toLong(),
                        topEdgeScore = drop.topEdgeScore.toDouble(),
                        savedToContacts = false,
                        note = "Declined on NameDrop card"
                    )
                )
            }

            _statusMessage.value = if (currentOutcome.received) {
                "Unreceived ${drop.peerName}"
            } else {
                "Declined drop from ${drop.peerName}"
            }
            dismissOverlay()
        }
    }

    fun acceptPhotoDrop(context: Context, drop: IncomingDropPayload.PhotoDrop) {
        viewModelScope.launch {
            if (drop.isDemo) {
                _statusMessage.value = "Demo Preview: Quick Share popup verified (no files sent)"
                dismissOverlay()
                return@launch
            }

            val type = if (drop.isOutgoingHandoff) DropType.PHOTO_SHARED else DropType.PHOTO_RECEIVED
            repository.recordDrop(
                DropRecord(
                    userId = currentUserId,
                    peerName = drop.senderName,
                    peerPhone = "",
                    peerEmail = "",
                    peerSocial = "",
                    peerTagline = drop.summaryLabel,
                    peerPosterStyle = PosterStyle.NEON_COBALT.name,
                    dropType = type.name,
                    rssiDbm = drop.rssiDbm.toLong(),
                    topEdgeScore = drop.topEdgeScore.toDouble(),
                    savedToContacts = false,
                    note = "Quick Share / Bluetooth handoff (${drop.photoCount} items)"
                )
            )

            if (drop.photoUris.isNotEmpty()) {
                val res = QuickShareHelper.launchQuickShareHandoff(
                    context = context,
                    uris = drop.photoUris,
                    mimeType = drop.mimeType
                )
                res.onFailure { err ->
                    _statusMessage.value = err.localizedMessage ?: "Quick Share chooser unavailable"
                }
                NameDropRuntimeBus.clearArmedPhotos()
            } else {
                _statusMessage.value = "Ready to accept ${drop.photoCount} items via Android Quick Share"
            }
            dismissOverlay()
        }
    }

    fun unreceiveHistoryDrop(drop: DropRecord) {
        viewModelScope.launch {
            repository.updateDropStatus(
                dropId = drop.id,
                dropType = DropType.CONTACT_DECLINED,
                savedToContacts = false,
                note = "Unreceived from history"
            )
            _statusMessage.value = "Marked ${drop.peerName} as Unreceived"
        }
    }

    fun saveHistoryDropToContacts(context: Context, drop: DropRecord) {
        viewModelScope.launch {
            val res = ContactsHelper.saveContactToDevice(
                context = context,
                displayName = drop.peerName,
                phoneNumber = drop.peerPhone,
                email = drop.peerEmail,
                socialHandle = drop.peerSocial,
                tagline = drop.peerTagline
            )
            res.onSuccess {
                repository.updateDropStatus(
                    dropId = drop.id,
                    dropType = DropType.CONTACT_RECEIVED,
                    savedToContacts = true,
                    note = drop.note.ifBlank { "Saved to Android Contacts" }
                )
                _statusMessage.value = "Saved ${drop.peerName} to Android Contacts"
            }.onFailure { err ->
                _statusMessage.value = err.localizedMessage ?: "Grant Contacts permission first"
            }
        }
    }

    fun deleteHistoryDrop(dropId: String) {
        viewModelScope.launch {
            repository.deleteDrop(dropId)
        }
    }

    fun dismissOverlay() {
        _activeDropOutcome.value = ActiveDropOutcome()
        NameDropRuntimeBus.dismissOverlay()
    }

    private companion object {
        const val TAG = "NameDropVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
