package app.spotmycar.android.bluetooth

import android.annotation.SuppressLint
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import app.spotmycar.android.data.LocationSource
import app.spotmycar.android.data.PendingParking
import app.spotmycar.android.location.DeviceCheck
import app.spotmycar.android.location.LocationFetcher
import app.spotmycar.android.location.LocationFetcher.toFix
import app.spotmycar.android.notify.Notifier
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority

/**
 * Trente secondes de GPS juste après la coupure.
 *
 * App fermée, Android limite la position à quelques réponses par heure, et un récepteur n'a
 * qu'une dizaine de secondes : trop court pour un GPS qui se réveille. Ce service, visible par
 * une notification discrète, lève les deux limites, puis s'arrête tout seul.
 */
class ParkingFixService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    private var disconnectedAt = 0L

    private val callback = object : LocationCallback() {
        override fun onLocationResult(result: LocationResult) {
            val fix = result.lastLocation?.toFix(LocationSource.GPS) ?: return
            PendingParking.offer(applicationContext, disconnectedAt, fix)
            BluetoothLog.recordBestPosition(applicationContext, disconnectedAt)
            if (ParkingFix.errorMeters(fix, disconnectedAt) <= GOOD_ENOUGH_METERS) stopSelf()
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    @SuppressLint("MissingPermission")
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        try {
            ServiceCompat.startForeground(
                this,
                Notifier.NOTIFICATION_LOCATING,
                Notifier.locating(this),
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION else 0,
            )
            disconnectedAt = intent?.getLongExtra(EXTRA_DISCONNECTED_AT, 0L) ?: 0L
            val client = LocationServices.getFusedLocationProviderClient(this)
            client.removeLocationUpdates(callback)
            client.requestLocationUpdates(
                LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 1_000L).build(),
                callback,
                Looper.getMainLooper(),
            )
        } catch (e: RuntimeException) {
            // Refusé par le téléphone : la recherche courte du récepteur reste en place.
            stopSelf()
            return START_NOT_STICKY
        }
        handler.removeCallbacksAndMessages(null)
        handler.postDelayed({ stopSelf() }, DURATION_MILLIS)
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        LocationServices.getFusedLocationProviderClient(this).removeLocationUpdates(callback)
        super.onDestroy()
    }

    companion object {
        private const val EXTRA_DISCONNECTED_AT = "disconnected_at"
        private const val DURATION_MILLIS = 30_000L
        private const val GOOD_ENOUGH_METERS = 20f

        /**
         * Démarre la recherche. Permis app fermée parce qu'elle répond à un signal Bluetooth et que
         * la position « toujours » est accordée ; sinon on ne tente rien.
         */
        fun start(context: Context, disconnectedAt: Long) {
            if (!LocationFetcher.hasBackgroundPermission(context) || !DeviceCheck.isLocationOn(context)) return
            try {
                ContextCompat.startForegroundService(
                    context,
                    Intent(context, ParkingFixService::class.java).putExtra(EXTRA_DISCONNECTED_AT, disconnectedAt),
                )
            } catch (e: RuntimeException) {
                // Certains téléphones le refusent : la recherche courte du récepteur suffit alors.
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, ParkingFixService::class.java))
        }
    }
}
