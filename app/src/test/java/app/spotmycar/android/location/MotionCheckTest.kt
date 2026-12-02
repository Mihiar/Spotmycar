package app.spotmycar.android.location

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MotionCheckTest {
    private val lat = 34.0
    private val lng = -6.8

    private fun north(meters: Float) = PositionFusion.offset(lat, lng, meters, 0f)

    @Test
    fun `marche normale acceptee`() {
        val m = MotionCheck()
        assertTrue(m.checkFix(lat, lng, 5f, 0L, null))
        val (a, b) = north(3f)
        assertTrue(m.checkFix(a, b, 5f, 2_000L, null))
        assertEquals(0, m.incoherences)
    }

    @Test
    fun `saut GPS impossible a pied refuse`() {
        val m = MotionCheck()
        m.checkFix(lat, lng, 5f, 0L, null)
        val (a, b) = north(120f) // 120 m en 2 s
        assertFalse(m.checkFix(a, b, 5f, 2_000L, null))
        assertEquals(1, m.incoherences)
    }

    @Test
    fun `saut explique par l imprecision accepte`() {
        val m = MotionCheck()
        m.checkFix(lat, lng, 40f, 0L, null)
        val (a, b) = north(60f) // dans les marges : 40 + 30 m
        assertTrue(m.checkFix(a, b, 30f, 2_000L, null))
        assertEquals(0, m.incoherences)
    }

    @Test
    fun `boussole a contresens de la marche detectee`() {
        val m = MotionCheck()
        m.checkFix(lat, lng, 5f, 0L, headingNorth = 180f)
        val (a, b) = north(15f) // on marche vers le nord, le téléphone dit sud
        assertTrue(m.checkFix(a, b, 5f, 10_000L, headingNorth = 180f))
        assertEquals(1, m.incoherences)
    }

    @Test
    fun `boussole dans le sens de la marche`() {
        val m = MotionCheck()
        m.checkFix(lat, lng, 5f, 0L, headingNorth = 10f)
        val (a, b) = north(15f)
        m.checkFix(a, b, 5f, 10_000L, headingNorth = 10f)
        assertEquals(0, m.incoherences)
    }

    @Test
    fun `beaucoup de pas sans bouger detectes`() {
        val m = MotionCheck()
        m.checkFix(lat, lng, 5f, 0L, null)
        repeat(30) { m.onStep() }
        val (a, b) = north(1f)
        m.checkFix(a, b, 5f, 20_000L, null)
        assertEquals(1, m.incoherences)
    }

    @Test
    fun `cap nord vers est`() {
        val (a, b) = PositionFusion.offset(lat, lng, 50f, 90f)
        assertEquals(90f, MotionCheck.bearing(lat, lng, a, b), 1f)
    }
}
