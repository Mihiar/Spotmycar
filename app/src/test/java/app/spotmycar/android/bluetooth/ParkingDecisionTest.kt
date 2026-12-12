package app.spotmycar.android.bluetooth

import app.spotmycar.android.bluetooth.ParkingDecision.Verdict
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Les situations réelles de la sauvegarde automatique (défauts P0-1 et P0-2 de l'audit). */
class ParkingDecisionTest {
    private val minute = 60_000L
    private val now = 1_000_000_000L

    private fun decide(
        hasExisting: Boolean = true,
        details: Boolean = false,
        savedMinutesAgo: Long = 60,
        distance: Float? = null,
    ) = ParkingDecision.decide(hasExisting, details, now - savedMinutesAgo * minute, distance, now)

    @Test
    fun `premiere place - on enregistre`() {
        assertEquals(Verdict.SAVE_NEW, decide(hasExisting = false))
    }

    @Test
    fun `nouvel endroit loin de l'ancien - on enregistre, meme si l'ancienne avait une photo`() {
        assertEquals(Verdict.SAVE_NEW, decide(details = true, distance = 900f))
    }

    @Test
    fun `P0-1 retour dans la voiture en sous-sol sans GPS - le niveau et la photo ne sont pas effaces`() {
        assertEquals(Verdict.ASK_USER, decide(details = true, savedMinutesAgo = 45, distance = null))
    }

    @Test
    fun `meme endroit avec niveau - peut-etre un autre etage, on demande`() {
        assertEquals(Verdict.ASK_USER, decide(details = true, distance = 20f))
    }

    @Test
    fun `meme endroit sans details - meme stationnement, rien ne change`() {
        assertEquals(Verdict.SAME_PLACE, decide(details = false, distance = 30f))
    }

    @Test
    fun `sans position, place toute recente sans details - meme stationnement`() {
        assertEquals(Verdict.SAME_PLACE, decide(details = false, savedMinutesAgo = 5, distance = null))
    }

    @Test
    fun `sans position, ancienne place sans details - nouvelle place`() {
        assertEquals(Verdict.SAVE_NEW, decide(details = false, savedMinutesAgo = 120, distance = null))
    }

    @Test
    fun `P0-2 coupure en roulant - 1,5 km en 2 min, ce n'est pas un stationnement`() {
        assertTrue(ParkingDecision.stillDriving(1_500f, 2 * minute))
    }

    @Test
    fun `a pied apres s'etre gare - 150 m en 2 min, c'est un stationnement`() {
        assertFalse(ParkingDecision.stillDriving(150f, 2 * minute))
    }

    @Test
    fun `GPS qui saute un peu - pas une conduite`() {
        assertFalse(ParkingDecision.stillDriving(60f, 10_000L))
    }

    @Test
    fun `verification tres en retard - 400 m en 9 min de marche, c'est un stationnement`() {
        assertFalse(ParkingDecision.stillDriving(400f, 9 * minute))
    }

    @Test
    fun `mode test - verification apres 30 secondes au lieu de 2 minutes`() {
        assertEquals(30_000L, ParkingDecision.confirmDelay(testMode = true))
        assertEquals(2 * minute, ParkingDecision.confirmDelay(testMode = false))
    }
}
