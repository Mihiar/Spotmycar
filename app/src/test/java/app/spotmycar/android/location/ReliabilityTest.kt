package app.spotmycar.android.location

import app.spotmycar.android.data.LocationSource
import app.spotmycar.android.data.ParkingSpot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Défaut P0-3 de l'audit : l'entrée du parking n'est pas la voiture. */
class ReliabilityTest {
    private fun spot(source: LocationSource, accuracy: Float?, full: Boolean = false) = ParkingSpot(
        savedAt = 1L,
        latitude = 34.0,
        longitude = -6.8,
        accuracyMeters = accuracy,
        source = source,
        level = if (full) "-2" else "",
        zone = if (full) "C" else "",
        place = if (full) "148" else "",
        photoPath = if (full) "/photo.jpg" else null,
        auto = true,
        pressureHpa = 1013f,
    )

    @Test
    fun `GPS precis - position elevee`() {
        assertEquals(Reliability.Grade.HIGH, Reliability.positionGrade(spot(LocationSource.GPS, 8f)))
    }

    @Test
    fun `GPS a 40 m - position moyenne`() {
        assertEquals(Reliability.Grade.MEDIUM, Reliability.positionGrade(spot(LocationSource.GPS, 40f)))
    }

    @Test
    fun `derniere position connue avec tous les reperes - jamais une position elevee`() {
        val entrance = spot(LocationSource.LAST_KNOWN, 5f, full = true)
        assertEquals(Reliability.Grade.LOW, Reliability.positionGrade(entrance))
        assertTrue(Reliability.isApproachOnly(entrance))
        // Avant la correction : 75 % (« élevé »). Maintenant les repères comptent, pas le reste.
        assertTrue(Reliability.score(entrance) < Reliability.HIGH_FROM)
    }

    @Test
    fun `enregistre automatiquement et barometre ne gonflent plus le score`() {
        val bare = spot(LocationSource.GPS, 40f)
        assertEquals(50, Reliability.score(bare))
        assertFalse(Reliability.isApproachOnly(bare))
    }

    @Test
    fun `sans GPS mais avec tous les reperes - position faible, seuls les reperes comptent`() {
        val underground = ParkingSpot(savedAt = 1L, level = "-2", zone = "C", photoPath = "/p.jpg")
        assertEquals(Reliability.Grade.LOW, Reliability.positionGrade(underground))
        assertEquals(35, Reliability.score(underground))
    }
}
