package com.example.util

import android.content.Context
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability

/**
 * Safely checks whether Google Play Services exists on this phone (for Huawei / AOSP phones without GMS).
 * Always wrapped in try/catch(Throwable) so missing GMS classes never crash.
 */
object GmsHelper {
    @Volatile
    private var cachedResult: Boolean? = null

    fun isGmsAvailable(context: Context): Boolean {
        cachedResult?.let { return it }
        val available = try {
            val status = GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(context)
            status == ConnectionResult.SUCCESS
        } catch (_: Throwable) {
            false
        }
        cachedResult = available
        return available
    }
}
