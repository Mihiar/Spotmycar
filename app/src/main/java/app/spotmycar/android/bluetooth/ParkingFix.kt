package app.spotmycar.android.bluetooth

import app.spotmycar.android.data.Fix
import app.spotmycar.android.data.LocationSource
import kotlin.math.abs

/**
 * Quelle position dit le mieux où est la voiture ? (aucun appel Android, testé seul)
 *
 * Une position n'est celle de la voiture qu'à l'instant de la coupure. Avant, la voiture
 * roulait ; après, c'est le téléphone qui s'éloigne à pied. On compare donc les positions
 * sur leur **erreur possible** : la précision annoncée, plus ce qu'on a pu parcourir
 * entre la position et la coupure.
 */
object ParkingFix {
    /** Vitesse moyenne en ville dans les dernières minutes avant de se garer. */
    const val DRIVING_MPS = 5f

    /** Marche rapide, après s'être garé. */
    const val WALKING_MPS = 1.4f

    /** Au-delà, la position ne dit plus rien d'utile : mieux vaut ne rien promettre. */
    const val MAX_ERROR_METERS = 2_000f

    /** En dessous, la position est celle de la voiture ; au-dessus, seulement les environs. */
    const val CAR_ERROR_METERS = 60f

    /** Au-delà, la place est notée mais on attend encore une meilleure position. */
    const val ACCEPTABLE_ERROR_METERS = 300f

    /** Faut-il continuer à chercher, avec une erreur de [errorMeters] (null : aucune position) ? */
    fun needsBetter(errorMeters: Float?): Boolean = errorMeters == null || errorMeters > ACCEPTABLE_ERROR_METERS

    /** Précision supposée quand le téléphone n'en annonce pas. */
    private const val UNKNOWN_ACCURACY_METERS = 100f

    /** Rayon, en mètres, dans lequel la voiture doit se trouver d'après [fix]. */
    fun errorMeters(fix: Fix, disconnectedAt: Long): Float {
        val gapSeconds = ((fix.takenAt ?: disconnectedAt) - disconnectedAt) / 1000f
        val speed = if (gapSeconds < 0f) DRIVING_MPS else WALKING_MPS
        return (fix.accuracyMeters ?: UNKNOWN_ACCURACY_METERS) + abs(gapSeconds) * speed
    }

    /** La position la plus sûre des deux, ou rien si aucune n'est exploitable. */
    fun best(first: Fix?, second: Fix?, disconnectedAt: Long): Fix? =
        listOfNotNull(first, second)
            .filter { errorMeters(it, disconnectedAt) <= MAX_ERROR_METERS }
            .minByOrNull { errorMeters(it, disconnectedAt) }

    /**
     * La position telle qu'on l'enregistre pour la voiture : avec son erreur réelle, et
     * « GPS » seulement si elle est assez sûre pour guider jusqu'à la voiture.
     */
    fun asParked(fix: Fix, disconnectedAt: Long): Fix {
        val error = errorMeters(fix, disconnectedAt)
        return fix.copy(
            accuracyMeters = error,
            source = if (error <= CAR_ERROR_METERS) LocationSource.GPS else LocationSource.LAST_KNOWN,
        )
    }
}
