package app.spotmycar.android.location

import kotlin.math.ceil
import kotlin.math.roundToInt

/**
 * Comment annoncer la distance sans faire croire à une précision qu'on n'a pas.
 *
 * - Incertitude ≤ [EXACT_UP_TO] m : distance au mètre (« 47 m »).
 * - Jusqu'à [ABOUT_UP_TO] m : arrondie à 10 m (« environ 50 m »).
 * - Au-delà : seulement une borne (« moins de 100 m »), la distance + l'incertitude, arrondie à 50 m.
 * - Au-delà de [PositionFusion.MAX_USABLE_METERS] : rien, les repères guident.
 *
 * Aucun appel Android : testable seul.
 */
object DistanceDisplay {

    enum class Kind { EXACT, ABOUT, LESS_THAN }

    data class Shown(val kind: Kind, val meters: Int)

    const val EXACT_UP_TO = 15f
    const val ABOUT_UP_TO = 30f

    fun of(distanceMeters: Float, uncertaintyMeters: Float): Shown? {
        if (uncertaintyMeters > PositionFusion.MAX_USABLE_METERS) return null
        val d = distanceMeters.coerceAtLeast(0f)
        return when {
            uncertaintyMeters <= EXACT_UP_TO -> Shown(Kind.EXACT, d.roundToInt())
            uncertaintyMeters <= ABOUT_UP_TO -> Shown(Kind.ABOUT, (((d / 10f).roundToInt()) * 10).coerceAtLeast(10))
            else -> Shown(Kind.LESS_THAN, (ceil((d + uncertaintyMeters) / 50f).toInt() * 50).coerceAtLeast(50))
        }
    }
}
