package app.spotmycar.android.location

/**
 * La boussole est-elle digne de confiance ? (sans appel Android : testable seule)
 *
 * Sous terre, le béton armé et les voitures perturbent le champ magnétique.
 * Android le signale de deux façons : la « précision » du capteur magnétique
 * (0 = pas fiable … 3 = haute) et, sur beaucoup de téléphones, une estimation
 * de l'erreur de cap en radians. Inconnue = on fait confiance, faute de mieux.
 */
object CompassQuality {
    /** Valeurs d'Android (SensorManager.SENSOR_STATUS_ACCURACY_*). */
    const val ACCURACY_UNKNOWN = -1
    const val ACCURACY_MEDIUM = 2

    /** Au-delà de cette erreur de cap estimée, la flèche peut montrer le mauvais côté. */
    const val MAX_HEADING_ERROR_DEGREES = 35f

    /**
     * @param magneticAccuracy précision annoncée du capteur magnétique, ou [ACCURACY_UNKNOWN].
     * @param headingErrorRadians erreur de cap estimée par Android, ou null / négative si inconnue.
     */
    fun isReliable(magneticAccuracy: Int, headingErrorRadians: Float?): Boolean {
        if (magneticAccuracy != ACCURACY_UNKNOWN && magneticAccuracy < ACCURACY_MEDIUM) return false
        if (headingErrorRadians != null && headingErrorRadians > 0f) {
            val degrees = Math.toDegrees(headingErrorRadians.toDouble()).toFloat()
            if (degrees > MAX_HEADING_ERROR_DEGREES) return false
        }
        return true
    }
}
