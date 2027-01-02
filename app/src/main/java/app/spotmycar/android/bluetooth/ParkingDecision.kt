package app.spotmycar.android.bluetooth

import app.spotmycar.android.data.Fix
import app.spotmycar.android.location.PositionFusion

/**
 * Les règles de la sauvegarde automatique, sans aucun appel Android (testées seules).
 *
 * La coupure du Bluetooth de la voiture n'enregistre plus la place tout de suite :
 * 1. on attend [CONFIRM_DELAY_MILLIS] ; si le Bluetooth revient entre-temps, c'était
 *    une coupure courte (feu rouge, radio qui saute) et on ne fait rien ;
 * 2. on vérifie que la voiture est à l'arrêt ([stillDriving]) ;
 * 3. on compare avec la place déjà enregistrée ([decide]) : une place qui a un niveau,
 *    une zone, une note ou une photo n'est jamais remplacée sans l'accord de l'utilisateur.
 */
object ParkingDecision {

    enum class Verdict {
        /** Nouvelle place : elle remplace l'ancienne (qui part dans l'historique). */
        SAVE_NEW,

        /** Même stationnement (contact remis, coffre…) : on garde la place existante. */
        SAME_PLACE,

        /** Place complétée par l'utilisateur, nouvelle position douteuse : on lui demande. */
        ASK_USER,

        /** Le téléphone roule encore : la coupure n'est pas un stationnement. */
        DRIVING,

        /** Le Bluetooth de la voiture est toujours là (une seule de ses liaisons a coupé). */
        STILL_CONNECTED,
    }

    /** Ce qu'on sait de la place déjà enregistrée. */
    data class Existing(
        val savedAt: Long,
        val hasDetails: Boolean,
        val latitude: Double?,
        val longitude: Double?,
        val accuracyMeters: Float?,
    )

    /**
     * Toute la vérification, d'un coup : deux positions (à la coupure et maintenant), l'état
     * du Bluetooth et l'ancienne place.
     *
     * @param first la position notée à la coupure (parfois vieille, parfois absente).
     * @param second la position au moment de la vérification.
     */
    fun evaluate(
        first: Fix?,
        second: Fix?,
        carConnected: Boolean,
        existing: Existing?,
        disconnectedAt: Long,
    ): Verdict {
        if (carConnected) return Verdict.STILL_CONNECTED
        if (stillDriving(first, second, disconnectedAt)) return Verdict.DRIVING
        val parked = ParkingFix.best(first, second, disconnectedAt)
        val distance = if (parked != null && existing?.latitude != null && existing.longitude != null) {
            PositionFusion.distance(existing.latitude, existing.longitude, parked.latitude, parked.longitude)
        } else {
            null
        }
        return decide(
            hasExisting = existing != null,
            existingHasDetails = existing?.hasDetails == true,
            existingSavedAt = existing?.savedAt ?: 0L,
            distanceMeters = distance,
            disconnectedAt = disconnectedAt,
            errorMeters = if (parked != null) {
                ParkingFix.errorMeters(parked, disconnectedAt) + (existing?.accuracyMeters ?: 0f)
            } else {
                0f
            },
        )
    }

    /** Délai avant de confirmer une coupure. */
    const val CONFIRM_DELAY_MILLIS = 2L * 60L * 1000L

    /** Délai en mode test, pour voir le résultat sans attendre dans le parking. */
    const val TEST_CONFIRM_DELAY_MILLIS = 30L * 1000L

    fun confirmDelay(testMode: Boolean): Long =
        if (testMode) TEST_CONFIRM_DELAY_MILLIS else CONFIRM_DELAY_MILLIS

    /** Deux positions plus proches que ça : même stationnement. */
    const val SAME_PLACE_METERS = 75f

    /** Sans position pour comparer : même stationnement si la place vient d'être notée. */
    const val SAME_PLACE_WINDOW_MILLIS = 10L * 60L * 1000L

    /** En dessous, un écart de positions peut venir du GPS ou de la marche : pas une conduite. */
    const val DRIVING_MIN_METERS = 200f

    /** Plus vite que ça en moyenne (≈ 11 km/h), on ne marche pas : on roule encore. */
    const val DRIVING_MIN_SPEED_MPS = 3f

    /** Une position « de la coupure » date au plus de quelques secondes avant. */
    const val FRESH_FIX_MILLIS = 15_000L

    /** En dessous, la vitesse donnée par le GPS est crédible. */
    const val PRECISE_METERS = 30f

    /** Deux coupures sans reconnexion entre elles, dans ce délai : une seule et même coupure. */
    const val SAME_CUT_WINDOW_MILLIS = 2L * 60L * 1000L

    /** Toujours pas de position après la vérification (sous-sol) : on en attend une, le temps de sortir. */
    const val AWAIT_POSITION_MILLIS = 20L * 60L * 1000L

    /**
     * Que faire de la coupure confirmée ?
     *
     * @param hasExisting une place est déjà enregistrée.
     * @param existingHasDetails elle a un niveau, une zone, une place, une note ou une photo.
     * @param existingSavedAt l'heure où elle a été notée.
     * @param distanceMeters écart entre l'ancienne et la nouvelle position, ou null si l'une manque.
     * @param disconnectedAt l'heure de la nouvelle coupure.
     * @param errorMeters erreur possible sur cet écart : il doit la dépasser nettement pour prouver un déplacement.
     */
    fun decide(
        hasExisting: Boolean,
        existingHasDetails: Boolean,
        existingSavedAt: Long,
        distanceMeters: Float?,
        disconnectedAt: Long,
        errorMeters: Float = 0f,
    ): Verdict {
        if (!hasExisting) return Verdict.SAVE_NEW
        val samePlace = when {
            distanceMeters == null -> null
            distanceMeters <= SAME_PLACE_METERS -> true
            distanceMeters - errorMeters > SAME_PLACE_METERS -> false
            // L'écart peut venir de l'imprécision seule : on ne sait pas.
            else -> null
        }
        return when {
            // Clairement ailleurs : c'est un nouveau stationnement.
            samePlace == false -> Verdict.SAVE_NEW
            // Même endroit (peut-être un autre niveau) ou position inconnue : on ne perd
            // jamais le niveau ou la photo sans demander.
            existingHasDetails -> Verdict.ASK_USER
            samePlace == true -> Verdict.SAME_PLACE
            disconnectedAt - existingSavedAt <= SAME_PLACE_WINDOW_MILLIS -> Verdict.SAME_PLACE
            else -> Verdict.SAVE_NEW
        }
    }

    /**
     * Vrai si, entre la coupure et la vérification, le téléphone a avancé trop vite pour
     * quelqu'un à pied : la coupure a eu lieu en roulant, ce n'est pas un stationnement.
     */
    fun stillDriving(distanceMeters: Float, elapsedMillis: Long): Boolean {
        if (elapsedMillis <= 0L || distanceMeters < DRIVING_MIN_METERS) return false
        val speed = distanceMeters / (elapsedMillis / 1000f)
        return speed >= DRIVING_MIN_SPEED_MPS
    }

    /**
     * La même question avec deux positions réelles. La première ne compte que si elle date
     * bien de la coupure : comparée à une « dernière position connue » vieille de dix minutes,
     * la fin du trajet normal passerait pour une conduite et la place serait perdue.
     */
    fun stillDriving(first: Fix?, second: Fix?, disconnectedAt: Long): Boolean {
        if (second == null) return false
        val secondAt = second.takenAt ?: return false
        if (secondAt <= disconnectedAt) return false
        val secondAccuracy = second.accuracyMeters ?: return false
        // La vitesse mesurée par le GPS lui-même, quand la position est précise.
        val speed = second.speedMps
        if (speed != null && speed >= DRIVING_MIN_SPEED_MPS && secondAccuracy <= PRECISE_METERS) return true
        val firstAt = first?.takenAt ?: return false
        if (firstAt < disconnectedAt - FRESH_FIX_MILLIS) return false
        val moved = PositionFusion.distance(first.latitude, first.longitude, second.latitude, second.longitude)
        return stillDriving(moved - (first.accuracyMeters ?: return false) - secondAccuracy, secondAt - firstAt)
    }

    /**
     * Vrai si une coupure annonce le même stationnement que celle déjà en attente : une voiture
     * a souvent plusieurs liaisons Bluetooth, qui coupent l'une après l'autre. On garde la première,
     * la plus proche de la voiture.
     */
    fun isSameCut(waitingSince: Long, now: Long): Boolean = now - waitingSince in 0L..SAME_CUT_WINDOW_MILLIS
}
