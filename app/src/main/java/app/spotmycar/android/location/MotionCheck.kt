package app.spotmycar.android.location

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos

/**
 * Détecte les mouvements incohérents pendant le guidage :
 *
 * 1. **Saut de position** : le GPS fait bouger le point plus vite qu'une personne qui marche
 *    (au-delà des marges d'incertitude). La position est refusée.
 * 2. **Boussole à contresens** : en marchant dehors avec un GPS précis, la direction réelle
 *    de la marche est connue. Si le téléphone indique l'inverse, la boussole ment.
 * 3. **Pas sans déplacement** : beaucoup de pas comptés alors que le GPS précis dit qu'on
 *    n'a pas bougé (téléphone secoué, podomètre trompé).
 *
 * Chaque incohérence est comptée dans [incoherences] : l'écran s'en sert pour élargir
 * l'incertitude et repasser aux repères visuels.
 *
 * Aucun appel Android : testable seul.
 */
class MotionCheck {

    private data class Point(val lat: Double, val lng: Double, val accuracy: Float, val atMillis: Long)

    private var last: Point? = null
    private var anchor: Point? = null
    private var stepsSinceAnchor = 0

    /** Nombre d'incohérences détectées depuis le début du guidage. */
    var incoherences = 0
        private set

    /**
     * Nouvelle position. [headingNorth] : où pointe le téléphone (nord géographique), si connu.
     * @return faux si la position est un saut impossible et doit être ignorée.
     */
    fun checkFix(lat: Double, lng: Double, accuracy: Float, atMillis: Long, headingNorth: Float?): Boolean {
        val prev = last
        if (prev != null && atMillis > prev.atMillis) {
            val seconds = (atMillis - prev.atMillis) / 1_000f
            val moved = PositionFusion.distance(prev.lat, prev.lng, lat, lng)
            val unexplained = moved - prev.accuracy - accuracy
            if (unexplained > 0f && unexplained / seconds > MAX_WALK_SPEED_MPS) {
                incoherences += 1
                return false
            }
        }
        val point = Point(lat, lng, accuracy, atMillis)
        last = point

        if (accuracy > PRECISE_METERS) {
            anchor = null
            stepsSinceAnchor = 0
            return true
        }
        val start = anchor
        if (start == null) {
            anchor = point
            stepsSinceAnchor = 0
            return true
        }
        val walked = PositionFusion.distance(start.lat, start.lng, lat, lng)
        if (walked >= COURSE_MIN_METERS) {
            if (headingNorth != null) {
                val course = bearing(start.lat, start.lng, lat, lng)
                if (abs(HeadingFilter.delta(course, headingNorth)) > COURSE_MISMATCH_DEGREES) incoherences += 1
            }
            anchor = point
            stepsSinceAnchor = 0
        } else if (stepsSinceAnchor >= STEPS_WITHOUT_MOVE && walked < STILL_METERS) {
            incoherences += 1
            anchor = point
            stepsSinceAnchor = 0
        }
        return true
    }

    /** Un pas compté par le podomètre. */
    fun onStep() {
        if (anchor != null) stepsSinceAnchor += 1
    }

    companion object {
        /** Une personne qui marche vite ou trottine. Au-delà, ce n'est pas un déplacement réel. */
        const val MAX_WALK_SPEED_MPS = 3.5f
        const val PRECISE_METERS = 15f
        const val COURSE_MIN_METERS = 12f
        const val COURSE_MISMATCH_DEGREES = 100f
        const val STEPS_WITHOUT_MOVE = 25
        const val STILL_METERS = 3f

        /** Cap de A vers B, 0..360 depuis le nord. */
        fun bearing(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Float {
            val meanLat = Math.toRadians((lat1 + lat2) / 2)
            val north = lat2 - lat1
            val east = (lng2 - lng1) * cos(meanLat)
            return HeadingFilter.normalize(Math.toDegrees(atan2(east, north)).toFloat())
        }
    }
}
