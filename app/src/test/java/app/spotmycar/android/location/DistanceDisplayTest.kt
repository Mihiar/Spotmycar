package app.spotmycar.android.location

import app.spotmycar.android.location.DistanceDisplay.Kind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DistanceDisplayTest {

    @Test
    fun `GPS precis, distance au metre`() {
        assertEquals(DistanceDisplay.Shown(Kind.EXACT, 47), DistanceDisplay.of(47.3f, 6f))
    }

    @Test
    fun `incertitude moyenne, distance arrondie a 10 m`() {
        assertEquals(DistanceDisplay.Shown(Kind.ABOUT, 50), DistanceDisplay.of(47.3f, 22f))
        // Jamais « environ 0 m ».
        assertEquals(DistanceDisplay.Shown(Kind.ABOUT, 10), DistanceDisplay.of(3f, 20f))
    }

    @Test
    fun `grande incertitude, seulement une borne`() {
        // 47 m + 45 m d'incertitude = 92 m → « moins de 100 m ».
        assertEquals(DistanceDisplay.Shown(Kind.LESS_THAN, 100), DistanceDisplay.of(47f, 45f))
    }

    @Test
    fun `position inutilisable, aucune distance`() {
        assertNull(DistanceDisplay.of(47f, PositionFusion.MAX_USABLE_METERS + 1f))
    }
}
