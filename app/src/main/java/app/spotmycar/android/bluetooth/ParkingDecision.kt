package app.spotmycar.android.bluetooth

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

    /**
     * Que faire de la coupure confirmée ?
     *
     * @param hasExisting une place est déjà enregistrée.
     * @param existingHasDetails elle a un niveau, une zone, une place, une note ou une photo.
     * @param existingSavedAt l'heure où elle a été notée.
     * @param distanceMeters écart entre l'ancienne et la nouvelle position, ou null si l'une manque.
     * @param disconnectedAt l'heure de la nouvelle coupure.
     */
    fun decide(
        hasExisting: Boolean,
        existingHasDetails: Boolean,
        existingSavedAt: Long,
        distanceMeters: Float?,
        disconnectedAt: Long,
    ): Verdict {
        if (!hasExisting) return Verdict.SAVE_NEW
        val samePlace = distanceMeters?.let { it <= SAME_PLACE_METERS }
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
}
