package com.littleredbigstudio.ui.theme

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.HapticFeedbackConstants
import android.view.View

/**
 * Tactile studio haptics designed for Little Red's Big Studio:
 * - crisp mechanical detents on the Q-Range dial & faders
 * - warm double-pulse when locking a checkpoint or Vault certificate
 * - gentle heartbeat when Buddy reacts to a tap or speech start
 */
object StudioHaptics {
    private fun vibrator(context: Context): Vibrator? = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }.getOrNull()

    fun detentTick(view: View?, context: Context) {
        view?.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        val vib = vibrator(context) ?: return
        if (!vib.hasVibrator()) return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vib.vibrate(VibrationEffect.createOneShot(12L, 70))
            } else {
                @Suppress("DEPRECATION")
                vib.vibrate(12L)
            }
        }
    }

    fun detentTick(context: Context) = detentTick(null, context)

    fun softTap(view: View?) {
        view?.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
    }

    fun softTap(context: Context) {
        val vib = vibrator(context) ?: return
        if (!vib.hasVibrator()) return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vib.vibrate(VibrationEffect.createOneShot(8L, 50))
            } else {
                @Suppress("DEPRECATION")
                vib.vibrate(8L)
            }
        }
    }

    fun checkpointSaved(context: Context) {
        val vib = vibrator(context) ?: return
        if (!vib.hasVibrator()) return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vib.vibrate(
                    VibrationEffect.createWaveform(
                        longArrayOf(0, 22, 65, 38),
                        intArrayOf(0, 120, 0, 210),
                        -1,
                    ),
                )
            } else {
                @Suppress("DEPRECATION")
                vib.vibrate(longArrayOf(0, 22, 65, 38), -1)
            }
        }
    }

    fun buddyHeartbeat(context: Context) {
        val vib = vibrator(context) ?: return
        if (!vib.hasVibrator()) return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vib.vibrate(
                    VibrationEffect.createWaveform(
                        longArrayOf(0, 28, 95, 22),
                        intArrayOf(0, 140, 0, 95),
                        -1,
                    ),
                )
            } else {
                @Suppress("DEPRECATION")
                vib.vibrate(longArrayOf(0, 28, 95, 22), -1)
            }
        }
    }
}
