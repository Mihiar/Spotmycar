package app.spotmycar.android.location

import android.annotation.SuppressLint
import android.content.Context
import android.hardware.GeomagneticField
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Location
import android.os.Looper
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

    /** Le cap du téléphone, et si la boussole est fiable à ce moment-là. */
    data class Heading(val degrees: Float, val reliable: Boolean)

    /**
     * Cap du téléphone en degrés par rapport au nord magnétique (0 = nord, 90 = est),
     * avec la fiabilité de la boussole (voir [CompassQuality]).
     * Rien n'est émis si le téléphone n'a pas de boussole.
     */
    fun heading(context: Context): Flow<Heading> = callbackFlow {
        val sensors = context.getSystemService(SensorManager::class.java)
        val sensor = sensors?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        if (sensors == null || sensor == null) {
            close()
            return@callbackFlow
        }
        // Le capteur magnétique seul sert à connaître sa précision (calibration).
        val magnetic = sensors.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)
        var magneticAccuracy = CompassQuality.ACCURACY_UNKNOWN
        val rotation = FloatArray(9)
        val orientation = FloatArray(3)
        var smoothed: Float? = null
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                if (event.sensor.type == Sensor.TYPE_MAGNETIC_FIELD) {
                    magneticAccuracy = event.accuracy
                    return
                }
                SensorManager.getRotationMatrixFromVector(rotation, event.values)
                SensorManager.getOrientation(rotation, orientation)
                val degrees = normalize(Math.toDegrees(orientation[0].toDouble()).toFloat())
                // Lissage : la boussole tremble beaucoup, on adoucit sans retarder.
                val previous = smoothed
                val next = if (previous == null) degrees else normalize(previous + 0.2f * delta(previous, degrees))
                smoothed = next
                val headingError = if (event.values.size > 4) event.values[4] else null
                trySend(Heading(next, CompassQuality.isReliable(magneticAccuracy, headingError)))
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
                if (sensor?.type == Sensor.TYPE_MAGNETIC_FIELD) magneticAccuracy = accuracy
            }
        }
        sensors.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
        if (magnetic != null) sensors.registerListener(listener, magnetic, SensorManager.SENSOR_DELAY_NORMAL)
        awaitClose { sensors.unregisterListener(listener) }
    }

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
