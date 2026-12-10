package app.spotmycar.android.location

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Défaut P0-4 de l'audit : une boussole perturbée doit être signalée. */
class CompassQualityTest {
    @Test
    fun `precision inconnue - on fait confiance`() {
        assertTrue(CompassQuality.isReliable(CompassQuality.ACCURACY_UNKNOWN, null))
    }

    @Test
    fun `capteur magnetique peu fiable - boussole douteuse`() {
        assertFalse(CompassQuality.isReliable(0, null))
        assertFalse(CompassQuality.isReliable(1, null))
    }

    @Test
    fun `capteur magnetique moyen ou haut - fiable`() {
        assertTrue(CompassQuality.isReliable(2, null))
        assertTrue(CompassQuality.isReliable(3, 0.2f))
    }

    @Test
    fun `erreur de cap de 60 degres - douteuse, meme si le capteur se dit bon`() {
        assertFalse(CompassQuality.isReliable(3, Math.toRadians(60.0).toFloat()))
    }

    @Test
    fun `erreur de cap negative - inconnue, ignoree`() {
        assertTrue(CompassQuality.isReliable(3, -1f))
    }
}
