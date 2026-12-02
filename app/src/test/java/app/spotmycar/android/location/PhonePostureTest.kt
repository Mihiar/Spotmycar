package app.spotmycar.android.location

import app.spotmycar.android.location.PhonePosture.Posture
import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.math.cos

class PhonePostureTest {
    /** Inclinaison en degrés depuis « à plat écran vers le haut ». */
    private fun z(tiltDegrees: Double) = cos(Math.toRadians(tiltDegrees)).toFloat()

    @Test
    fun `a plat ou un peu incline reste a plat`() {
        assertEquals(Posture.FLAT, PhonePosture.next(Posture.FLAT, z(0.0)))
        assertEquals(Posture.FLAT, PhonePosture.next(Posture.FLAT, z(45.0)))
    }

    @Test
    fun `tenu debout comme pour une photo`() {
        assertEquals(Posture.UPRIGHT, PhonePosture.next(Posture.FLAT, z(75.0)))
        assertEquals(Posture.UPRIGHT, PhonePosture.next(Posture.UPRIGHT, z(90.0)))
    }

    @Test
    fun `pas de bascule permanente autour de la limite`() {
        // 55° : entre les deux seuils, on garde l'état précédent.
        assertEquals(Posture.FLAT, PhonePosture.next(Posture.FLAT, z(55.0)))
        assertEquals(Posture.UPRIGHT, PhonePosture.next(Posture.UPRIGHT, z(55.0)))
        assertEquals(Posture.FLAT, PhonePosture.next(Posture.UPRIGHT, z(40.0)))
    }

    @Test
    fun `ecran vers le bas puis repris en main`() {
        assertEquals(Posture.FACE_DOWN, PhonePosture.next(Posture.FLAT, z(150.0)))
        assertEquals(Posture.FACE_DOWN, PhonePosture.next(Posture.FACE_DOWN, z(122.0)))
        assertEquals(Posture.UPRIGHT, PhonePosture.next(Posture.FACE_DOWN, z(90.0)))
        assertEquals(Posture.FLAT, PhonePosture.next(Posture.FACE_DOWN, z(10.0)))
    }
}
