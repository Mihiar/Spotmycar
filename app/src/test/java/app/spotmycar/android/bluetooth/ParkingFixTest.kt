package app.spotmycar.android.bluetooth

import app.spotmycar.android.bluetooth.ParkingDecision.Verdict
import app.spotmycar.android.data.Fix
import app.spotmycar.android.data.LocationSource
import app.spotmycar.android.location.PositionFusion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Les cas réels où la place était perdue ou fausse après la coupure Bluetooth. */
class ParkingFixTest {
    private val cut = 1_000_000_000L
    private val lat = 33.59
    private val lng = -7.61

    /** Une position à [meters] mètres au nord de la voiture, mesurée [seconds] s après la coupure. */
    private fun fix(meters: Float, seconds: Int, accuracy: Float = 10f, speed: Float? = null): Fix {
        val (la, ln) = PositionFusion.offset(lat, lng, meters, 0f)
        return Fix(la, ln, accuracy, LocationSource.GPS, takenAt = cut + seconds * 1000L, speedMps = speed)
    }

    private fun evaluate(first: Fix?, second: Fix?, connected: Boolean = false, existing: ParkingDecision.Existing? = null) =
        ParkingDecision.evaluate(first, second, connected, existing, cut)

    @Test
    fun `derniere position vieille de 10 min a 4 km, puis GPS pres de la voiture - la place n'est plus jetee`() {
        val old = fix(4_000f, seconds = -600)
        val now = fix(100f, seconds = 120)
        assertEquals(Verdict.SAVE_NEW, evaluate(old, now))
        assertEquals(now, ParkingFix.best(old, now, cut))
    }

    @Test
    fun `rien a la coupure, GPS deux minutes apres - on garde cette position, annoncee comme approximative`() {
        val now = fix(120f, seconds = 120)
        val parked = ParkingFix.asParked(ParkingFix.best(null, now, cut)!!, cut)
        assertEquals(LocationSource.LAST_KNOWN, parked.source)
        assertEquals(178f, parked.accuracyMeters!!, 1f)
    }

    @Test
    fun `GPS a la coupure - il reste la position de la voiture`() {
        val first = fix(0f, seconds = 3)
        assertEquals(first, ParkingFix.best(first, fix(130f, seconds = 120), cut))
        assertEquals(LocationSource.GPS, ParkingFix.asParked(first, cut).source)
    }

    @Test
    fun `position prise 5 s avant la coupure - assez fraiche pour guider jusqu'a la voiture`() {
        assertEquals(LocationSource.GPS, ParkingFix.asParked(fix(10f, seconds = -5), cut).source)
    }

    @Test
    fun `position trop vieille et seule - on ne promet rien`() {
        assertNull(ParkingFix.best(fix(5_000f, seconds = -900), null, cut))
    }

    @Test
    fun `coupure en roulant - reconnue par les deux positions ou par la vitesse`() {
        assertEquals(Verdict.DRIVING, evaluate(fix(0f, 2), fix(1_500f, 120)))
        assertEquals(Verdict.DRIVING, evaluate(null, fix(1_500f, 120, speed = 12f)))
    }

    @Test
    fun `position Wi-Fi a 800 m pres - son erreur n'est pas une conduite`() {
        assertEquals(Verdict.SAVE_NEW, evaluate(fix(700f, 2, accuracy = 800f), fix(80f, 120)))
    }

    @Test
    fun `une seule liaison Bluetooth coupee, voiture toujours connectee - rien n'est enregistre`() {
        assertEquals(Verdict.STILL_CONNECTED, evaluate(fix(0f, 2), fix(5f, 120), connected = true))
    }

    @Test
    fun `place avec photo, position vague a 900 m - on demande au lieu d'effacer`() {
        val existing = ParkingDecision.Existing(cut - 3_600_000L, true, lat, lng, 10f)
        assertEquals(Verdict.ASK_USER, evaluate(fix(900f, seconds = -200), null, existing = existing))
        assertEquals(Verdict.SAVE_NEW, evaluate(fix(900f, seconds = 3), null, existing = existing))
    }

    @Test
    fun `deux liaisons qui coupent l'une apres l'autre - une seule coupure`() {
        assertTrue(ParkingDecision.isSameCut(cut, cut + 8_000L))
        assertFalse(ParkingDecision.isSameCut(cut, cut + 10 * 60_000L))
        assertFalse(ParkingDecision.isSameCut(cut, cut - 1L))
    }
}
