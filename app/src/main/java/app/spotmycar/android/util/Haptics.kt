package app.spotmycar.android.util

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

/** Les vibrations de l'app. */
object Haptics {
    /**
     * « Bip-bip » : deux petites vibrations, comme quand on ouvre une voiture à la clé.
     * Calées sur les deux appels de phares de l'écran « Trouvée ! ».
     */
    fun carChirp(context: Context) {
        try {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                context.getSystemService(VibratorManager::class.java)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Vibrator::class.java)
            } ?: return
            if (!vibrator.hasVibrator()) return
            val timings = longArrayOf(0L, 45L, 325L, 45L)
            val amplitudes = intArrayOf(0, 200, 0, 255)
            val effect = if (vibrator.hasAmplitudeControl()) {
                VibrationEffect.createWaveform(timings, amplitudes, -1)
            } else {
                VibrationEffect.createWaveform(timings, -1)
            }
            vibrator.vibrate(effect)
        } catch (e: Exception) {
            // Pas de vibration : ce n'est qu'un bonus.
        }
    }
}
