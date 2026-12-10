package app.spotmycar.android.location

import app.spotmycar.android.data.LocationSource
import app.spotmycar.android.data.ParkingSpot

/**
 * Ce que l'app sait vraiment de la place, en deux mesures séparées :
 *
 * - [positionGrade] : la position GPS enregistrée est-elle celle de la voiture, et précise ?
 *   C'est elle seule qui autorise une direction « fiable » et l'annonce « vous y êtes ».
 * - [score] (0 à 100) : position + repères confirmés par l'utilisateur (niveau, zone, place,
 *   photo). Sert à la barre de fiabilité et au mode de secours.
 *
 * Une « dernière position connue » est souvent l'entrée du parking, pas la voiture :
 * elle ne peut jamais donner une position « élevée ».
 */
object Reliability {
    enum class Grade { HIGH, MEDIUM, LOW }

    /** En dessous, on demande un geste à l'utilisateur (mode de secours). */
    const val FALLBACK_BELOW = 50

    /** À partir d'ici, la barre est verte. */
    const val HIGH_FROM = 70

    private const val PRECISE_METERS = 25f
    private const val USABLE_METERS = 60f

    /** La position enregistrée est-elle celle de la voiture, et à quel point ? */
    fun positionGrade(spot: ParkingSpot): Grade {
        val accuracy = spot.accuracyMeters
        return when {
            !spot.hasCoordinates || spot.source != LocationSource.GPS -> Grade.LOW
            accuracy != null && accuracy <= PRECISE_METERS -> Grade.HIGH
            accuracy != null && accuracy <= USABLE_METERS -> Grade.MEDIUM
            else -> Grade.LOW
        }
    }

    /** Vrai quand la position enregistrée est celle de l'entrée du parking (ou d'avant), pas de la voiture. */
    fun isApproachOnly(spot: ParkingSpot): Boolean =
        spot.hasCoordinates && spot.source == LocationSource.LAST_KNOWN

    fun score(spot: ParkingSpot): Int {
        var points = 0
        val accuracy = spot.accuracyMeters
        if (spot.hasCoordinates) {
            points += when {
                spot.source == LocationSource.LAST_KNOWN -> 25
                accuracy == null -> 40
                accuracy <= PRECISE_METERS -> 70
                accuracy <= USABLE_METERS -> 50
                else -> 30
            }
        }
        // Seuls les repères confirmés comptent : « enregistré automatiquement » ou
        // « baromètre présent » ne disent rien de l'endroit où est la voiture.
        if (spot.level.isNotBlank()) points += 15
        if (spot.zone.isNotBlank() || spot.place.isNotBlank()) points += 10
        if (spot.photoPath != null) points += 10
        return points.coerceIn(0, 98)
    }

    fun grade(score: Int): Grade = when {
        score >= HIGH_FROM -> Grade.HIGH
        score >= FALLBACK_BELOW -> Grade.MEDIUM
        else -> Grade.LOW
    }

    fun grade(spot: ParkingSpot): Grade = grade(score(spot))

    /** Vrai quand il faut passer par le mode de secours après la détection. */
    fun needsHelp(spot: ParkingSpot): Boolean = score(spot) < FALLBACK_BELOW
}
