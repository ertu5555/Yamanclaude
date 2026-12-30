package com.example.core

import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log

private const val FEEDBACK_TAG = "FeedbackController"

class FeedbackController(context: Context) {

    private val appContext = context.applicationContext

    private val vibrator: Vibrator? by lazy {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                appContext.getSystemService(VibratorManager::class.java)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                appContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
        } catch (e: Exception) {
            Log.w(FEEDBACK_TAG, "Vibrator unavailable: ${e.message}")
            null
        }
    }

    fun playListenStart() {
        vibrateSingle(durationMs = 24L, amplitude = 95)
        playSoftTone(ToneGenerator.TONE_PROP_BEEP, durationMs = 70, volume = 38)
    }

    fun playCommandSuccess() {
        vibratePattern(
            timings = longArrayOf(0L, 26L, 60L, 34L),
            amplitudes = intArrayOf(0, 110, 0, 155)
        )
    }

    fun playSecurityPrompt() {
        vibratePattern(
            timings = longArrayOf(0L, 35L, 55L, 35L, 55L, 45L),
            amplitudes = intArrayOf(0, 140, 0, 140, 0, 190)
        )
        playSoftTone(ToneGenerator.TONE_PROP_ACK, durationMs = 110, volume = 42)
    }

    private fun vibrateSingle(durationMs: Long, amplitude: Int) {
        try {
            val vib = vibrator ?: return
            if (!vib.hasVibrator()) return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vib.vibrate(VibrationEffect.createOneShot(durationMs, amplitude))
            } else {
                @Suppress("DEPRECATION")
                vib.vibrate(durationMs)
            }
        } catch (e: Exception) {
            Log.w(FEEDBACK_TAG, "Haptic single failed: ${e.message}")
        }
    }

    private fun vibratePattern(timings: LongArray, amplitudes: IntArray) {
        try {
            val vib = vibrator ?: return
            if (!vib.hasVibrator()) return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vib.vibrate(VibrationEffect.createWaveform(timings, amplitudes, -1))
            } else {
                @Suppress("DEPRECATION")
                vib.vibrate(timings, -1)
            }
        } catch (e: Exception) {
            Log.w(FEEDBACK_TAG, "Haptic pattern failed: ${e.message}")
        }
    }

    private fun playSoftTone(toneType: Int, durationMs: Int, volume: Int) {
        try {
            val generator = ToneGenerator(AudioManager.STREAM_NOTIFICATION, volume)
            generator.startTone(toneType, durationMs)
            // Release after tone completes using a lightweight post-delay thread
            Thread {
                try {
                    Thread.sleep(durationMs + 80L)
                } catch (_: InterruptedException) {
                } finally {
                    runCatching { generator.release() }
                }
            }.start()
        } catch (e: Exception) {
            Log.w(FEEDBACK_TAG, "Soft tone skipped: ${e.message}")
        }
    }
}
