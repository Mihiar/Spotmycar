package app.spotmycar.android.location

import android.annotation.SuppressLint
import android.content.Context
import android.hardware.GeomagneticField
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Location
import android.os.Build
import android.os.Looper
import android.view.Surface
import android.view.WindowManager
import android.os.SystemClock
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.math.abs

/**
 * Ce qu'il faut pour l'écran « Retour à la voiture » : la position en direct
 * et la direction vers laquelle pointe le téléphone (boussole).
 */
object Guidance {

    /** Positions successives, toutes les deux secondes environ, tant que l'écran est ouvert. */
    @SuppressLint("MissingPermission")
    fun liveLocation(context: Context): Flow<Location> = callbackFlow {
        val appContext = context.applicationContext
        if (!LocationFetcher.hasForegroundPermission(appContext)) {
            close()
            return@callbackFlow
        }
        val client = LocationServices.getFusedLocationProviderClient(appContext)
        val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 2_000L)
            .setMinUpdateIntervalMillis(1_000L)
            .build()
        val callback = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                result.lastLocation?.let { trySend(it) }
            }
        }
        try {
            client.requestLocationUpdates(request, callback, Looper.getMainLooper())
        } catch (e: SecurityException) {
            close()
        }
        awaitClose { client.removeLocationUpdates(callback) }
    }

    /**
     * Dernière position connue du téléphone (sans attendre le GPS), ou rien.
     * Sert de point de départ quand on ouvre le guidage déjà sous terre.
     */
    @SuppressLint("MissingPermission")
    suspend fun lastKnown(context: Context): Location? {
        val appContext = context.applicationContext
        if (!LocationFetcher.hasForegroundPermission(appContext)) return null
        return suspendCancellableCoroutine { continuation ->
            try {
                LocationServices.getFusedLocationProviderClient(appContext).lastLocation
                    .addOnSuccessListener { location -> if (continuation.isActive) continuation.resume(location) }
                    .addOnFailureListener { if (continuation.isActive) continuation.resume(null) }
            } catch (e: SecurityException) {
                continuation.resume(null)
            }
        }
    }

    /** La position du téléphone, dans le format de [PositionFusion] (avec son âge). */
    fun toFusionFix(location: Location): PositionFusion.Fix = PositionFusion.Fix(
        latitude = location.latitude,
        longitude = location.longitude,
        // Sans précision annoncée, on la considère comme vague.
        accuracy = if (location.hasAccuracy()) location.accuracy else PositionFusion.MAX_USABLE_METERS,
        ageMillis = ((SystemClock.elapsedRealtimeNanos() - location.elapsedRealtimeNanos) / 1_000_000L)
            .coerceAtLeast(0L),
    )

    /** Une mesure brute de la boussole. */
    data class HeadingReading(
        /** Cap en degrés par rapport au nord magnétique (0 = nord, 90 = est), non lissé. */
        val degrees: Float,
        /** Faux tant que le téléphone signale une boussole mal calibrée. */
        val calibrated: Boolean,
        /** Erreur possible du cap, en degrés. */
        val errorDegrees: Float,
        /** Horloge du capteur, en millisecondes. */
        val atMillis: Long,
        /** Comment le téléphone est tenu (à plat, debout, écran vers le bas). */
        val posture: PhonePosture.Posture = PhonePosture.Posture.FLAT,
        /** Rotation de l'écran (Surface.ROTATION_0, _90, _180, _270). */
        val screenRotation: Int = Surface.ROTATION_0,
    )

    /**
     * Boussole brute : le cap, si elle est calibrée, et son erreur possible.
     * Le lissage et le rejet des sauts sont faits par [HeadingFilter].
     * Rien n'est émis si le téléphone n'a pas de boussole.
     */
    fun heading(context: Context): Flow<HeadingReading> = callbackFlow {
        val sensors = context.getSystemService(SensorManager::class.java)
        val sensor = sensors?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        if (sensors == null || sensor == null) {
            close()
            return@callbackFlow
        }
        val rotation = FloatArray(9)
        val remapped = FloatArray(9)
        val orientation = FloatArray(3)
        var posture = PhonePosture.Posture.FLAT
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                SensorManager.getRotationMatrixFromVector(rotation, event.values)
                // rotation[8] : à quel point l'écran regarde vers le ciel (1 = à plat, 0 = debout).
                posture = PhonePosture.next(posture, rotation[8])
                val screen = screenRotation(context)
                val (axisX, axisY) = axesFor(screen, posture == PhonePosture.Posture.UPRIGHT)
                SensorManager.remapCoordinateSystem(rotation, axisX, axisY, remapped)
                SensorManager.getOrientation(remapped, orientation)
                val degrees = normalize(Math.toDegrees(orientation[0].toDouble()).toFloat())
                // Android donne l'état de calibration, et souvent une erreur estimée (en radians).
                val statusError = when (event.accuracy) {
                    SensorManager.SENSOR_STATUS_ACCURACY_HIGH -> 10f
                    SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM -> 20f
                    SensorManager.SENSOR_STATUS_ACCURACY_LOW -> 45f
                    else -> 90f
                }
                val estimated = event.values.getOrNull(4)
                    ?.takeIf { it > 0f }
                    ?.let { Math.toDegrees(it.toDouble()).toFloat() }
                val error = maxOf(statusError, estimated ?: 0f).coerceAtMost(180f)
                trySend(
                    HeadingReading(
                        degrees = degrees,
                        calibrated = event.accuracy >= SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM &&
                            error <= MAX_CALIBRATED_ERROR_DEGREES,
                        errorDegrees = error,
                        atMillis = event.timestamp / 1_000_000L,
                        posture = posture,
                        screenRotation = screen,
                    ),
                )
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        sensors.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
        awaitClose { sensors.unregisterListener(listener) }
    }

    /** Rotation actuelle de l'écran (0, 90, 180, 270), ou 0 si on ne peut pas la lire. */
    private fun screenRotation(context: Context): Int = try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            context.display?.rotation ?: Surface.ROTATION_0
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(WindowManager::class.java)?.defaultDisplay?.rotation ?: Surface.ROTATION_0
        }
    } catch (e: Exception) {
        Surface.ROTATION_0
    }

    /**
     * Axes à donner à [SensorManager.remapCoordinateSystem] pour que le cap suive
     * le haut de l'écran (à plat) ou le dos du téléphone (debout), quelle que soit la rotation.
     */
    private fun axesFor(screen: Int, upright: Boolean): Pair<Int, Int> = if (!upright) {
        when (screen) {
            Surface.ROTATION_90 -> SensorManager.AXIS_Y to SensorManager.AXIS_MINUS_X
            Surface.ROTATION_180 -> SensorManager.AXIS_MINUS_X to SensorManager.AXIS_MINUS_Y
            Surface.ROTATION_270 -> SensorManager.AXIS_MINUS_Y to SensorManager.AXIS_X
            else -> SensorManager.AXIS_X to SensorManager.AXIS_Y
        }
    } else {
        when (screen) {
            Surface.ROTATION_90 -> SensorManager.AXIS_Z to SensorManager.AXIS_MINUS_X
            Surface.ROTATION_180 -> SensorManager.AXIS_MINUS_X to SensorManager.AXIS_MINUS_Z
            Surface.ROTATION_270 -> SensorManager.AXIS_MINUS_Z to SensorManager.AXIS_X
            else -> SensorManager.AXIS_X to SensorManager.AXIS_Z
        }
    }

    /** Au-delà de cette erreur, la boussole est considérée comme à calibrer. */
    const val MAX_CALIBRATED_ERROR_DEGREES = 30f

    /** Écart entre nord magnétique et nord géographique à cet endroit. */
    fun declination(location: Location): Float =
        GeomagneticField(
            location.latitude.toFloat(),
            location.longitude.toFloat(),
            location.altitude.toFloat(),
            System.currentTimeMillis(),
        ).declination

    /** Ramène un angle entre 0 et 360. */
    fun normalize(degrees: Float): Float = ((degrees % 360f) + 360f) % 360f

    /** Plus court chemin d'un angle à l'autre, entre -180 et 180. */
    fun delta(from: Float, to: Float): Float {
        var d = normalize(to) - normalize(from)
        if (d > 180f) d -= 360f
        if (d < -180f) d += 360f
        return d
    }

    /** 0..7 : nord, nord-est, est… pour dire la direction avec des mots. */
    fun octant(bearing: Float): Int = ((normalize(bearing) + 22.5f) / 45f).toInt() % 8

    fun isClose(distanceMeters: Float, accuracyMeters: Float): Boolean =
        distanceMeters <= maxOf(10f, abs(accuracyMeters).coerceAtMost(25f))
}
