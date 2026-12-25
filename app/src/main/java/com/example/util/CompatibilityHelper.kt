package com.example.util

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat

data class BatteryGuide(
    val brandLabel: String,
    val steps: List<String>
)

data class PermissionPromptStep(
    val permission: String,
    val title: String,
    val explanation: String
)

object CompatibilityHelper {

    fun isBluetoothEnabled(context: Context): Boolean {
        return try {
            val bm = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
            bm?.adapter?.isEnabled == true
        } catch (_: Throwable) {
            false
        }
    }

    fun supportsBleAdvertising(context: Context): Boolean {
        return try {
            val bm = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
            val adapter: BluetoothAdapter = bm?.adapter ?: return false
            adapter.isEnabled &&
                adapter.isMultipleAdvertisementSupported &&
                adapter.bluetoothLeAdvertiser != null
        } catch (_: Throwable) {
            false
        }
    }

    fun supportsBleScanner(context: Context): Boolean {
        return try {
            val bm = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
            val adapter = bm?.adapter ?: return false
            adapter.isEnabled && adapter.bluetoothLeScanner != null
        } catch (_: Throwable) {
            false
        }
    }

    fun isLocationServicesEnabled(context: Context): Boolean {
        return try {
            val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return false
            LocationManagerCompat.isLocationEnabled(lm)
        } catch (_: Throwable) {
            false
        }
    }

    fun needsLocationServicesForBle(): Boolean = Build.VERSION.SDK_INT <= Build.VERSION_CODES.R

    fun canDrawOverlays(context: Context): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                Settings.canDrawOverlays(context)
            } else true
        } catch (_: Throwable) {
            false
        }
    }

    fun isBatteryUnrestricted(context: Context): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return true
                pm.isIgnoringBatteryOptimizations(context.packageName)
            } else true
        } catch (_: Throwable) {
            true
        }
    }

    /**
     * Returns only the Bluetooth & discovery permissions that actually exist on this phone's Android version.
     * Never requests BLUETOOTH_SCAN / CONNECT / ADVERTISE on Android 10/11 (API <= 30).
     */
    fun getBluetoothPermissionSteps(): List<PermissionPromptStep> {
        val steps = ArrayList<PermissionPromptStep>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            steps += PermissionPromptStep(
                permission = Manifest.permission.BLUETOOTH_SCAN,
                title = "Nearby device scanning",
                explanation = "Allows Name Drop to discover another Name Drop phone held top-to-top using Bluetooth Low Energy."
            )
            steps += PermissionPromptStep(
                permission = Manifest.permission.BLUETOOTH_CONNECT,
                title = "Bluetooth connections",
                explanation = "Allows Name Drop to exchange your contact card, photos, and tap-to-pay receipts securely."
            )
            steps += PermissionPromptStep(
                permission = Manifest.permission.BLUETOOTH_ADVERTISE,
                title = "Share presence nearby",
                explanation = "Allows your phone to announce Name Drop when turned On so another phone sees it immediately."
            )
        } else {
            steps += PermissionPromptStep(
                permission = Manifest.permission.ACCESS_FINE_LOCATION,
                title = "Location permission for Bluetooth",
                explanation = "Android ${Build.VERSION.RELEASE} requires Location permission to scan for nearby Bluetooth devices. Name Drop never tracks your location."
            )
            if (Build.VERSION.SDK_INT == Build.VERSION_CODES.Q) {
                steps += PermissionPromptStep(
                    permission = Manifest.permission.ACCESS_BACKGROUND_LOCATION,
                    title = "Background Bluetooth on Android 10",
                    explanation = "Allows Bluetooth proximity detection to keep working on Android 10 when the app is minimized or locked."
                )
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            steps += PermissionPromptStep(
                permission = Manifest.permission.POST_NOTIFICATIONS,
                title = "Persistent status notification",
                explanation = "Shows 'Name Drop is on' while active in the background with Pause, Quick Share mode, and Stop buttons."
            )
        }
        return steps
    }

    fun hasAllCoreBluetoothPermissions(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            hasPerm(context, Manifest.permission.BLUETOOTH_SCAN) &&
                hasPerm(context, Manifest.permission.BLUETOOTH_CONNECT)
        } else {
            hasPerm(context, Manifest.permission.ACCESS_FINE_LOCATION)
        }
    }

    fun hasScanPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            hasPerm(context, Manifest.permission.BLUETOOTH_SCAN)
        } else {
            hasPerm(context, Manifest.permission.ACCESS_FINE_LOCATION)
        }
    }

    fun hasConnectPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            hasPerm(context, Manifest.permission.BLUETOOTH_CONNECT)
        } else true
    }

    fun hasAdvertisePermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            hasPerm(context, Manifest.permission.BLUETOOTH_ADVERTISE)
        } else true
    }

    fun hasLocationPermissionForRegion(context: Context): Boolean {
        return hasPerm(context, Manifest.permission.ACCESS_COARSE_LOCATION) ||
            hasPerm(context, Manifest.permission.ACCESS_FINE_LOCATION)
    }

    private fun hasPerm(context: Context, permission: String): Boolean {
        return try {
            ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
        } catch (_: Throwable) {
            false
        }
    }

    fun openOverlaySettings(context: Context) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                val intent = Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:${context.packageName}")
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(intent)
            }
        } catch (t: Throwable) {
            DebugLogStore.log("Compat", "Unable to open overlay settings", t)
        }
    }

    fun openBatteryOptimizationSettings(context: Context) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                val direct = Intent(
                    Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                    Uri.parse("package:${context.packageName}")
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(direct)
            }
        } catch (_: Throwable) {
            try {
                val fallback = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(fallback)
            } catch (t: Throwable) {
                DebugLogStore.log("Compat", "Unable to open battery settings", t)
            }
        }
    }

    fun openLocationSettings(context: Context) {
        try {
            context.startActivity(
                Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        } catch (t: Throwable) {
            DebugLogStore.log("Compat", "Unable to open location settings", t)
        }
    }

    fun batteryGuideForManufacturer(): BatteryGuide {
        val mfg = (Build.MANUFACTURER ?: "").lowercase()
        return when {
            mfg.contains("huawei") || mfg.contains("honor") -> BatteryGuide(
                brandLabel = "Huawei / Honor",
                steps = listOf(
                    "Open Settings → Battery → App launch.",
                    "Find Name Drop and turn OFF 'Manage automatically'.",
                    "Turn ON Auto-launch, Secondary launch, and Run in background."
                )
            )
            mfg.contains("samsung") -> BatteryGuide(
                brandLabel = "Samsung",
                steps = listOf(
                    "Open Settings → Apps → Name Drop → Battery.",
                    "Select 'Unrestricted' so background BLE listening stays active."
                )
            )
            mfg.contains("xiaomi") || mfg.contains("redmi") || mfg.contains("poco") -> BatteryGuide(
                brandLabel = "Xiaomi / Redmi / POCO",
                steps = listOf(
                    "Open Settings → Apps → Manage apps → Name Drop.",
                    "Turn ON Autostart.",
                    "Tap Battery saver → select 'No restrictions'."
                )
            )
            else -> BatteryGuide(
                brandLabel = "Android (Pixel & Standard)",
                steps = listOf(
                    "Open Settings → Apps → Name Drop → App battery usage.",
                    "Select 'Unrestricted' (or disable Battery optimization)."
                )
            )
        }
    }
}
