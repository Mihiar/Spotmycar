package app.spotmycar.android.location

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class HeadingFilterTest {

    /** Une mesure toutes les 60 ms, comme SENSOR_DELAY_UI. */
    private fun feed(f: HeadingFilter, values: List<Float>, start: Long = 0L): HeadingFilter.Output {
        var out = f.update(values.first(), start)
        values.drop(1).forEachIndexed { i, v -> out = f.update(v, start + (i + 1) * 60L) }
        return out
    }

    @Test
    fun `un saut isole (aimant, poutre) est ignore`() {
        val f = HeadingFilter()
        feed(f, List(10) { 90f })
        val out = f.update(250f, 600L) // un seul pic à 160° d'écart
        assertEquals(90f, out.degrees, 0.5f)
        val back = f.update(91f, 660L)
        assertEquals(90f, back.degrees, 2f)
    }

    @Test
    fun `un vrai demi-tour est suivi, mais sans teleportation`() {
        val f = HeadingFilter()
        feed(f, List(10) { 0f })
        // L'utilisateur se retourne : le nouveau cap dure.
        var out = f.update(180f, 600L)
        for (i in 1 until HeadingFilter.CONFIRM_SAMPLES) out = f.update(180f, 600L + i * 60L)
        // Confirmé, mais limité à 220°/s : après 60 ms, pas plus de ~13°.
        assertTrue("trop rapide : ${out.degrees}", abs(HeadingFilter.delta(0f, out.degrees)) <= 14f)
        // Une à deux secondes plus tard, le cap a rejoint le demi-tour.
        out = feed(f, List(30) { 180f }, start = 1_000L)
        assertEquals(180f, out.degrees, 3f)
    }

    @Test
    fun `passage par le nord sans faire le tour complet`() {
        val f = HeadingFilter()
        feed(f, List(10) { 350f })
        val out = feed(f, List(20) { 10f }, start = 600L)
        assertTrue(abs(HeadingFilter.delta(out.degrees, 10f)) < 3f)
    }

    @Test
    fun `boussole stable puis affolee`() {
        val f = HeadingFilter()
        assertTrue(feed(f, List(12) { 45f + (it % 3) }).stable)
        val noisy = listOf(0f, 120f, 240f, 30f, 200f, 300f, 90f, 160f, 280f, 10f, 140f, 260f)
        assertFalse(feed(f, noisy, start = 1_000L).stable)
    }
}
