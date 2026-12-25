package com.example.util

import android.bluetooth.BluetoothManager
import android.content.Context
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object DebugLogStore {
    private const val MAX_LINES = 200
    private const val FILE_NAME = "namedrop_debug_log.txt"
    private val lock = Any()
    private val ringBuffer = ArrayDeque<String>(MAX_LINES + 4)
    private var logFile: File? = null
    private val timeFormat = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)

    private val _lines = MutableStateFlow<List<String>>(emptyList())
    val lines: StateFlow<List<String>> = _lines.asStateFlow()

    fun init(context: Context) {
        synchronized(lock) {
            if (logFile == null) {
                logFile = File(context.applicationContext.filesDir, FILE_NAME)
                runCatching {
                    val file = logFile
                    if (file != null && file.exists()) {
                        file.readLines().takeLast(MAX_LINES).forEach { line ->
                            if (line.isNotBlank()) ringBuffer.addLast(line)
                        }
                        _lines.value = ringBuffer.toList()
                    }
                }
            }
        }
    }

    fun log(tag: String, message: String, error: Throwable? = null) {
        val ts = synchronized(lock) { timeFormat.format(Date()) }
        val entry = if (error != null) {
            val stackPreview = error.stackTrace.take(3).joinToString(" <- ") {
                "${it.className.substringAfterLast('.')}.${it.methodName}:${it.lineNumber}"
            }
            "[$ts][$tag] $message | ${error::class.java.simpleName}: ${error.message ?: "no message"} ($stackPreview)"
        } else {
            "[$ts][$tag] $message"
        }
        synchronized(lock) {
            while (ringBuffer.size >= MAX_LINES) {
                ringBuffer.removeFirst()
            }
            ringBuffer.addLast(entry)
            val snapshot = ringBuffer.toList()
            _lines.value = snapshot
            runCatching {
                logFile?.writeText(snapshot.joinToString("\n"))
            }
        }
    }

    fun clear() {
        synchronized(lock) {
            ringBuffer.clear()
            _lines.value = emptyList()
            runCatching { logFile?.delete() }
        }
    }

    fun buildDeviceHeader(context: Context): String {
        val androidRelease = Build.VERSION.RELEASE ?: "unknown"
        val apiLevel = Build.VERSION.SDK_INT
        val brand = Build.BRAND ?: "unknown"
        val manufacturer = Build.MANUFACTURER ?: "unknown"
        val model = Build.MODEL ?: "unknown"

        val bleAdvSupported = try {
            val bm = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
            val adapter = bm?.adapter
            val hasAdv = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                adapter != null && adapter.isMultipleAdvertisementSupported && adapter.bluetoothLeAdvertiser != null
            } else false
            if (hasAdv) "Yes" else "No"
        } catch (_: Throwable) {
            "No (error/unavailable)"
        }

        val gmsAvailable = if (GmsHelper.isGmsAvailable(context)) "Yes" else "No"

        val overlayGranted = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                if (Settings.canDrawOverlays(context)) "Granted" else "Denied"
            } else "Granted (<API 23)"
        } catch (_: Throwable) {
            "Unknown"
        }

        val batteryUnrestricted = try {
            val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && pm != null) {
                if (pm.isIgnoringBatteryOptimizations(context.packageName)) "Unrestricted" else "Restricted"
            } else "Unrestricted"
        } catch (_: Throwable) {
            "Unknown"
        }

        return buildString {
            appendLine("=== Name Drop Device Diagnostics ===")
            appendLine("Android Version: Android $androidRelease (API $apiLevel)")
            appendLine("Device: $brand / $manufacturer $model")
            appendLine("BLE Advertising Supported: $bleAdvSupported")
            appendLine("Google Services Available: $gmsAvailable")
            appendLine("Display Over Other Apps: $overlayGranted")
            appendLine("Battery Mode: $batteryUnrestricted")
            append("====================================")
        }
    }

    fun exportFullLog(context: Context): String {
        val header = buildDeviceHeader(context)
        val body = lines.value.joinToString("\n")
        return "$header\n$body"
    }
}
