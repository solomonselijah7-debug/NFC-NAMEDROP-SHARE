package com.example.util

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/**
 * Generates an original, pleasant two-note rising chime (~0.6s) in code via AudioTrack,
 * plus haptic feedback when silent or confirming actions.
 * Does NOT copy or imitate Apple Pay sounds.
 */
object OriginalChimePlayer {

    fun playSuccessChime(context: Context) {
        HapticsHelper.playNameDropPulse(context)
        try {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            if (am?.ringerMode == AudioManager.RINGER_MODE_SILENT) {
                return
            }
            Thread {
                try {
                    val sampleRate = 44_100
                    val durationSec = 0.62
                    val totalSamples = (sampleRate * durationSec).toInt()
                    val pcm = ShortArray(totalSamples)

                    // Note 1: D5 (587.33 Hz) from 0.00s..0.24s; Note 2: A5 (880.0 Hz) from 0.16s..0.62s
                    for (i in 0 until totalSamples) {
                        val t = i.toDouble() / sampleRate
                        var sample = 0.0
                        if (t < 0.28) {
                            val env1 = envelope(t, attack = 0.012, decay = 0.085)
                            sample += env1 * (0.72 * sin(2.0 * PI * 587.33 * t) + 0.18 * sin(2.0 * PI * 1174.66 * t))
                        }
                        if (t >= 0.15) {
                            val t2 = t - 0.15
                            val env2 = envelope(t2, attack = 0.014, decay = 0.145)
                            sample += env2 * (0.78 * sin(2.0 * PI * 880.0 * t2) + 0.20 * sin(2.0 * PI * 1760.0 * t2))
                        }
                        val clamped = (sample * 0.42).coerceIn(-0.95, 0.95)
                        pcm[i] = (clamped * Short.MAX_VALUE).toInt().toShort()
                    }

                    val bufBytes = pcm.size * 2
                    val track = AudioTrack.Builder()
                        .setAudioAttributes(
                            AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                                .build()
                        )
                        .setAudioFormat(
                            AudioFormat.Builder()
                                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                                .setSampleRate(sampleRate)
                                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                                .build()
                        )
                        .setTransferMode(AudioTrack.MODE_STATIC)
                        .setBufferSizeInBytes(bufBytes)
                        .build()

                    track.write(pcm, 0, pcm.size)
                    track.play()
                    Thread.sleep(720L)
                    runCatching {
                        track.stop()
                        track.release()
                    }
                } catch (t: Throwable) {
                    DebugLogStore.log("Chime", "AudioTrack chime playback error", t)
                }
            }.start()
        } catch (t: Throwable) {
            DebugLogStore.log("Chime", "Chime failed", t)
        }
    }

    private fun envelope(t: Double, attack: Double, decay: Double): Double {
        if (t < 0.0) return 0.0
        val att = if (t < attack) t / attack else 1.0
        val dec = exp(-t / decay)
        return att * dec
    }

    @Suppress("DEPRECATION")
    fun playDeclinedBuzz(context: Context) {
        try {
            val v = getVibrator(context) ?: return
            if (!v.hasVibrator()) return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                v.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 75, 50, 95), intArrayOf(0, 210, 0, 220), -1))
            } else {
                v.vibrate(longArrayOf(0, 75, 50, 95), -1)
            }
        } catch (_: Throwable) {
        }
    }

    @Suppress("DEPRECATION")
    private fun getVibrator(context: Context): Vibrator? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            vm?.defaultVibrator
        } else {
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }
}
