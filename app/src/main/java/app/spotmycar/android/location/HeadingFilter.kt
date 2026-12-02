package app.spotmycar.android.location

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Filtre de la boussole pendant le guidage.
 *
 * 1. **Sauts brusques** : un écart de plus de [SPIKE_DEGREES] d'un coup (aimant, voiture, poutre
 *    métallique) n'est cru que s'il dure [CONFIRM_SAMPLES] mesures de suite. Sinon il est ignoré.
 * 2. **Vitesse de rotation limitée** : même confirmé, le cap ne tourne pas plus vite que
 *    [MAX_TURN_DEGREES_PER_SECOND] (une personne qui se retourne), donc pas de « téléportation ».
 * 3. **Lissage** : la boussole tremble, on adoucit sans trop retarder.
 * 4. **Stabilité** : l'étalement des dernières mesures brutes dit si la boussole est fiable
 *    en ce moment ([spreadDegrees]). Trop étalé = direction douteuse.
 *
 * Aucun appel Android : testable seul.
 */
class HeadingFilter {

    data class Output(
        /** Cap filtré, 0..360 (même référence que l'entrée). */
        val degrees: Float,
        /** Étalement des dernières mesures brutes, en degrés (0 = parfaitement stable). */
        val spreadDegrees: Float,
    ) {
        val stable: Boolean get() = spreadDegrees <= UNSTABLE_SPREAD_DEGREES
    }

    private var current: Float? = null
    /** Dernière mesure brute acceptée : la référence pour repérer un saut. */
    private var lastRaw: Float? = null
    private var lastAtMillis = 0L
    private var pending: Float? = null
    private var pendingCount = 0
    private val recent = ArrayDeque<Float>()

    /** Nouvelle mesure brute [raw] (degrés) prise à [atMillis]. */
    fun update(raw: Float, atMillis: Long): Output {
        val r = normalize(raw)
        recent.addLast(r)
        while (recent.size > WINDOW) recent.removeFirst()

        val now = current
        val reference = lastRaw
        if (now == null || reference == null) {
            current = r
            lastRaw = r
            lastAtMillis = atMillis
            return Output(r, spread())
        }
        val seconds = (atMillis - lastAtMillis).coerceIn(1L, 1_000L) / 1_000f
        lastAtMillis = atMillis

        // Saut brusque par rapport à la dernière mesure acceptée : on n'y croit que s'il dure.
        if (abs(delta(reference, r)) > SPIKE_DEGREES) {
            val p = pending
            if (p != null && abs(delta(p, r)) <= CONFIRM_TOLERANCE_DEGREES) {
                pendingCount += 1
            } else {
                pending = r
                pendingCount = 1
            }
            if (pendingCount < CONFIRM_SAMPLES) return Output(now, spread())
        }
        // Mesure acceptée (normale, ou nouveau cap confirmé) : elle devient la référence.
        pending = null
        pendingCount = 0
        lastRaw = r

        // On rejoint la mesure en douceur, sans tourner plus vite qu'une personne qui se retourne.
        val maxStep = MAX_TURN_DEGREES_PER_SECOND * seconds
        val step = (delta(now, r) * SMOOTHING).coerceIn(-maxStep, maxStep)
        val next = normalize(now + step)
        current = next
        return Output(next, spread())
    }

    fun reset() {
        current = null
        lastRaw = null
        pending = null
        pendingCount = 0
        recent.clear()
    }

    /** Écart-type circulaire des dernières mesures, en degrés. */
    private fun spread(): Float {
        if (recent.size < 3) return 0f
        var x = 0.0
        var y = 0.0
        recent.forEach {
            val a = Math.toRadians(it.toDouble())
            x += cos(a)
            y += sin(a)
        }
        val r = (sqrt(x * x + y * y) / recent.size).coerceIn(1e-9, 1.0)
        return Math.toDegrees(sqrt(-2.0 * ln(r))).toFloat()
    }

    companion object {
        const val SPIKE_DEGREES = 45f
        const val CONFIRM_SAMPLES = 5
        const val CONFIRM_TOLERANCE_DEGREES = 25f
        const val SMOOTHING = 0.25f
        const val MAX_TURN_DEGREES_PER_SECOND = 220f
        const val WINDOW = 12
        /** Au-delà de cet étalement, la boussole n'est plus crue. */
        const val UNSTABLE_SPREAD_DEGREES = 30f

        fun normalize(degrees: Float): Float = ((degrees % 360f) + 360f) % 360f

        fun delta(from: Float, to: Float): Float {
            var d = normalize(to) - normalize(from)
            if (d > 180f) d -= 360f
            if (d < -180f) d += 360f
            return d
        }
    }
}
