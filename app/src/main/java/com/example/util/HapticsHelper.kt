package com.example.util

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

object HapticsHelper {
    @Suppress("DEPRECATION")
    fun playNameDropPulse(context: Context) {
        try {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vm?.defaultVibrator
            } else {
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            } ?: return

            if (!vibrator.hasVibrator()) return

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                // Smooth rising two-beat NameDrop liquid wave pulse
                val timings = longArrayOf(0L, 45L, 60L, 95L)
                val amplitudes = intArrayOf(0, 140, 0, 235)
                vibrator.vibrate(VibrationEffect.createWaveform(timings, amplitudes, -1))
            } else {
                vibrator.vibrate(longArrayOf(0L, 45L, 60L, 95L), -1)
            }
        } catch (_: Exception) {
        }
    }
}
