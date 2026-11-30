package app.spotmycar.android.location

import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import kotlin.math.abs
import kotlin.math.ln

/**
 * Le « radar de recul » du guidage, comme les capteurs de stationnement d'une voiture :
 *
 * 1. Des bips (et une petite vibration) de plus en plus rapprochés quand on s'approche,
 *    puis un long bip à l'arrivée.
 * 2. Une vibration nette « tac-tac » quand le téléphone pointe vers la voiture.
 *
 * Honnêteté : quand la position n'est pas fiable, le radar reste doux (bips lents,
 * pas de vibration de direction). Sans distance, il se tait : il n'invente rien.
 */
class ParkingRadar(context: Context) {
    private val appContext = context.applicationContext
    private val audio = appContext.getSystemService(AudioManager::class.java)
    private val vibrator: Vibrator? = try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            appContext.getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            appContext.getSystemService(Vibrator::class.java)
        }
    } catch (e: Exception) {
        null
    }
    private var loud: ToneGenerator? = null
    private var soft: ToneGenerator? = null

    /** Vrai tant que le téléphone pointe vers la voiture (avec une marge anti-tremblement). */
    private var aligned = false
    private var lastAlignBuzz = 0L
    private var arrivalPlayed = false

    /**
     * Combien de temps attendre avant le prochain bip, selon la distance (en mètres).
     * 60 m et plus : 1,4 s. Puis de plus en plus vite. 4 m et moins : 0,15 s.
     */
    fun intervalMillis(distanceMeters: Float, reliable: Boolean): Long {
        val d = distanceMeters.coerceIn(NEAR_METERS, FAR_METERS)
        // Échelle logarithmique : on sent mieux la différence entre 5 et 10 m qu'entre 50 et 55 m.
        val t = (ln(d / NEAR_METERS) / ln(FAR_METERS / NEAR_METERS)).toFloat()
        val base = (FASTEST_MS + t * (SLOWEST_MS - FASTEST_MS)).toLong()
        // Position peu sûre : on ralentit pour ne pas faire croire qu'on y est presque.
        return if (reliable) base else (base * 1.6f).toLong().coerceAtLeast(500L)
    }

    /** Un bip du radar. */
    fun beep(sound: Boolean, vibration: Boolean, reliable: Boolean, close: Boolean) {
        if (sound && canMakeSound()) {
            tone(reliable)?.startTone(ToneGenerator.TONE_PROP_BEEP, if (close) 70 else 90)
        }
        if (vibration) vibrate(longArrayOf(0L, 18L), intArrayOf(0, if (reliable) 120 else 60))
    }

    /** Le long bip de l'arrivée (une seule fois). */
    fun arrived(sound: Boolean, vibration: Boolean) {
        if (arrivalPlayed) return
        arrivalPlayed = true
        if (sound && canMakeSound()) tone(reliable = true)?.startTone(ToneGenerator.TONE_PROP_ACK, 600)
        if (vibration) vibrate(longArrayOf(0L, 70L, 90L, 70L, 90L, 220L), intArrayOf(0, 255, 0, 255, 0, 255))
    }

    /** On repart de la voiture (ex. fausse alerte) : l'arrivée pourra rejouer. */
    fun resetArrival() {
        arrivalPlayed = false
    }

    /**
     * À appeler quand la boussole bouge. [relativeAngle] = où est la voiture par rapport
     * au haut du téléphone (0 = droit devant). Vibre « tac-tac » en entrant dans le bon cône.
     */
    fun onDirection(relativeAngle: Float?, reliable: Boolean, vibration: Boolean) {
        if (relativeAngle == null || !reliable) {
            aligned = false
            return
        }
        val off = abs(normalize(relativeAngle))
        if (!aligned && off <= ENTER_DEGREES) {
            aligned = true
            val now = System.currentTimeMillis()
            if (vibration && now - lastAlignBuzz > ALIGN_COOLDOWN_MS) {
                lastAlignBuzz = now
                alignBuzz()
            }
        } else if (aligned && off >= EXIT_DEGREES) {
            aligned = false
        }
    }

    val isAligned: Boolean get() = aligned

    fun release() {
        loud?.release()
        soft?.release()
        loud = null
        soft = null
        vibrator?.cancel()
    }

    // ── Détails ─────────────────────────────────────────────────────────────

    /** Mode silencieux ou vibreur du téléphone : pas de son, seulement les vibrations. */
    private fun canMakeSound(): Boolean =
        audio == null || audio.ringerMode == AudioManager.RINGER_MODE_NORMAL

    private fun tone(reliable: Boolean): ToneGenerator? = try {
        if (reliable) {
            loud ?: ToneGenerator(AudioManager.STREAM_MUSIC, 80).also { loud = it }
        } else {
            soft ?: ToneGenerator(AudioManager.STREAM_MUSIC, 45).also { soft = it }
        }
    } catch (e: RuntimeException) {
        null
    }

    private fun alignBuzz() {
        val v = vibrator ?: return
        try {
            // Les téléphones récents ont des « clics » nets ; sinon une forme d'onde équivalente.
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
                v.areAllPrimitivesSupported(VibrationEffect.Composition.PRIMITIVE_CLICK)
            ) {
                v.vibrate(
                    VibrationEffect.startComposition()
                        .addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 1f)
                        .addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 1f, 80)
                        .compose(),
                )
            } else {
                vibrate(longArrayOf(0L, 30L, 80L, 30L), intArrayOf(0, 255, 0, 255))
            }
        } catch (e: Exception) {
            // Pas de vibration : ce n'est qu'un bonus.
        }
    }

    private fun vibrate(timings: LongArray, amplitudes: IntArray) {
        val v = vibrator ?: return
        try {
            if (!v.hasVibrator()) return
            val effect = if (v.hasAmplitudeControl()) {
                VibrationEffect.createWaveform(timings, amplitudes, -1)
            } else {
                VibrationEffect.createWaveform(timings, -1)
            }
            v.vibrate(effect)
        } catch (e: Exception) {
            // Pas de vibration : ce n'est qu'un bonus.
        }
    }

    companion object {
        const val NEAR_METERS = 4f
        const val FAR_METERS = 60f
        private const val FASTEST_MS = 150f
        private const val SLOWEST_MS = 1_400f

        /** Cône « droit devant » : on y entre à ±20°, on en sort à ±35°. */
        private const val ENTER_DEGREES = 20f
        private const val EXIT_DEGREES = 35f
        private const val ALIGN_COOLDOWN_MS = 1_500L

        fun normalize(angle: Float): Float {
            var a = angle % 360f
            if (a > 180f) a -= 360f
            if (a < -180f) a += 360f
            return a
        }
    }
}
