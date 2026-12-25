package com.example.service

import android.net.Uri
import com.example.data.model.IncomingDropPayload
import com.example.data.model.ProximityTelemetry
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicLong

object NameDropRuntimeBus {
    private val seqGenerator = AtomicLong(1L)

    private val _isServiceRunning = MutableStateFlow(false)
    val isServiceRunning: StateFlow<Boolean> = _isServiceRunning.asStateFlow()

    private val _isAppInForeground = MutableStateFlow(false)
    val isAppInForeground: StateFlow<Boolean> = _isAppInForeground.asStateFlow()

    private val _telemetry = MutableStateFlow(ProximityTelemetry())
    val telemetry: StateFlow<ProximityTelemetry> = _telemetry.asStateFlow()

    private val _activeOverlayDrop = MutableStateFlow<IncomingDropPayload?>(null)
    val activeOverlayDrop: StateFlow<IncomingDropPayload?> = _activeOverlayDrop.asStateFlow()

    private val _armedMediaUris = MutableStateFlow<List<Uri>>(emptyList())
    val armedPhotos: StateFlow<List<Uri>> = _armedMediaUris.asStateFlow()

    private val _armedMimeType = MutableStateFlow("*/*")
    val armedMimeType: StateFlow<String> = _armedMimeType.asStateFlow()

    private val _waveTriggerEvents = MutableSharedFlow<Long>(replay = 1, extraBufferCapacity = 8)
    val waveTriggerEvents: SharedFlow<Long> = _waveTriggerEvents.asSharedFlow()

    fun setServiceRunning(running: Boolean) {
        _isServiceRunning.value = running
    }

    fun setAppInForeground(foreground: Boolean) {
        _isAppInForeground.value = foreground
    }

    fun publishTelemetry(telemetry: ProximityTelemetry) {
        _telemetry.value = telemetry
    }

    fun setArmedPhotos(uris: List<Uri>, mimeType: String = "image/*") {
        _armedMediaUris.value = uris
        _armedMimeType.value = mimeType
    }

    fun clearArmedPhotos() {
        _armedMediaUris.value = emptyList()
        _armedMimeType.value = "*/*"
    }

    fun triggerDropOverlay(payload: IncomingDropPayload) {
        val seq = seqGenerator.incrementAndGet()
        _activeOverlayDrop.value = payload
        _waveTriggerEvents.tryEmit(seq)
    }

    fun dismissOverlay() {
        _activeOverlayDrop.value = null
    }
}
