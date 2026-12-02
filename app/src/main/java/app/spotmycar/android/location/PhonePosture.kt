package app.spotmycar.android.location

/**
 * Comment l'utilisateur tient son téléphone, pour calculer le bon cap.
 *
 * - **FLAT** : à plat ou incliné (jusqu'à ~60°), écran vers le haut. Le cap est celui du haut de l'écran.
 * - **UPRIGHT** : tenu debout, comme pour prendre une photo. Le cap calculé « à plat » devient
 *   instable ; on prend alors la direction du dos du téléphone (là où l'on regarde).
 * - **FACE_DOWN** : écran vers le bas (poche, table). La boussole ne dit rien d'utile pour l'écran.
 *
 * Une marge (hystérésis) évite de basculer sans arrêt autour de la limite.
 * Aucun appel Android : testable seul.
 */
object PhonePosture {

    enum class Posture { FLAT, UPRIGHT, FACE_DOWN }

    /** Au-dessus : à plat (inclinaison < ~49°). */
    const val FLAT_ABOVE = 0.65f
    /** En dessous : debout (inclinaison > 60°). */
    const val UPRIGHT_BELOW = 0.5f
    /** En dessous : écran vers le bas. */
    const val FACE_DOWN_BELOW = -0.6f
    /** Pour quitter « écran vers le bas ». */
    const val FACE_DOWN_LEAVE = -0.45f

    /**
     * @param zUp composante verticale de l'axe Z du téléphone (élément [8] de la matrice de rotation) :
     * 1 = à plat écran vers le haut, 0 = debout, -1 = écran vers le bas.
     */
    fun next(previous: Posture, zUp: Float): Posture = when (previous) {
        Posture.FACE_DOWN -> when {
            zUp <= FACE_DOWN_LEAVE -> Posture.FACE_DOWN
            zUp >= FLAT_ABOVE -> Posture.FLAT
            else -> Posture.UPRIGHT
        }
        Posture.FLAT -> when {
            zUp < FACE_DOWN_BELOW -> Posture.FACE_DOWN
            zUp < UPRIGHT_BELOW -> Posture.UPRIGHT
            else -> Posture.FLAT
        }
        Posture.UPRIGHT -> when {
            zUp < FACE_DOWN_BELOW -> Posture.FACE_DOWN
            zUp >= FLAT_ABOVE -> Posture.FLAT
            else -> Posture.UPRIGHT
        }
    }
}
