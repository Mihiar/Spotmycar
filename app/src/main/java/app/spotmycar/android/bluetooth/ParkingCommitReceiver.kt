package app.spotmycar.android.bluetooth

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import app.spotmycar.android.data.AppSettings
import app.spotmycar.android.data.Fix
import app.spotmycar.android.data.LocationSource
import app.spotmycar.android.data.ParkingSpot
import app.spotmycar.android.data.ParkingStore
import app.spotmycar.android.data.PendingParking
import app.spotmycar.android.location.LocationFetcher
import app.spotmycar.android.location.LocationFetcher.toFix
import app.spotmycar.android.notify.Notifier
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority

/**
 * Deuxième temps de la sauvegarde automatique :
 * - [ACTION_COMMIT] : quelques minutes après la coupure, on vérifie et on décide ;
 * - [ACTION_ACCEPT_NEW] / [ACTION_KEEP_OLD] : réponse à la question « Nouvelle place ? ».
 */
class ParkingCommitReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val appContext = context.applicationContext
        when (intent.action) {
            ACTION_COMMIT -> {
                val waiting = PendingParking.current(appContext) ?: return
                if (waiting.state != PendingParking.State.WAITING) return
                val result = goAsync()
                // Une deuxième position : si elle est loin de la première, on roulait encore.
                LocationFetcher.fetch(appContext, FETCH_TIMEOUT_MILLIS) { second ->
                    try {
                        commitChecked(appContext, waiting, second, result::finish)
                    } catch (e: RuntimeException) {
                        result.finish()
                        throw e
                    }
                }
            }

            ACTION_POSITION_FOUND -> positionFound(appContext, intent)

            ACTION_ACCEPT_NEW -> acceptNew(appContext)
            ACTION_KEEP_OLD -> PendingParking.clear(appContext)
        }
    }

    companion object {
        const val ACTION_COMMIT = "app.spotmycar.android.ACTION_PARKING_COMMIT"
        const val ACTION_ACCEPT_NEW = "app.spotmycar.android.ACTION_PARKING_ACCEPT_NEW"
        const val ACTION_KEEP_OLD = "app.spotmycar.android.ACTION_PARKING_KEEP_OLD"

        private const val ACTION_POSITION_FOUND = "app.spotmycar.android.ACTION_PARKING_POSITION_FOUND"
        private const val EXTRA_SAVED_AT = "saved_at"
        private const val REQUEST_POSITION = 302

        private const val FETCH_TIMEOUT_MILLIS = 4_500L

        private fun commitChecked(context: Context, waiting: PendingParking.Pending, second: Fix?, onDone: () -> Unit) {
            CarLink.check(context, AppSettings(context).carAddress) { connected ->
                try {
                    commit(context, waiting, second, connected)
                } finally {
                    onDone()
                }
            }
        }

        /**
         * Garé sans position, ou avec une position trop vague (sous-sol, GPS endormi) : on demande au téléphone de nous réveiller à la
         * première qu'il trouve. L'utilisateur est alors souvent à la sortie du parking : c'est
         * mieux que rien pour y revenir. L'app n'a pas besoin de tourner pendant l'attente.
         */
        @SuppressLint("MissingPermission")
        private fun awaitPosition(context: Context, savedAt: Long) {
            if (!LocationFetcher.hasBackgroundPermission(context)) return
            val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 60_000L)
                .setDurationMillis(ParkingDecision.AWAIT_POSITION_MILLIS)
                .build()
            try {
                LocationServices.getFusedLocationProviderClient(context)
                    .requestLocationUpdates(request, positionIntent(context, savedAt))
            } catch (e: SecurityException) {
                // Autorisation retirée entre-temps : la place reste sans position.
            }
        }

        private fun positionFound(context: Context, intent: Intent) {
            val location = LocationResult.extractResult(intent)?.lastLocation ?: return
            val savedAt = intent.getLongExtra(EXTRA_SAVED_AT, 0L)
            PendingParking.offer(context, savedAt, location.toFix(LocationSource.GPS))
            // Trouvée, ou la place a changé entre-temps : on n'écoute plus.
            val spot = ParkingStore.current(context)
            if (spot == null || spot.savedAt != savedAt || !needsBetter(spot)) {
                LocationServices.getFusedLocationProviderClient(context)
                    .removeLocationUpdates(positionIntent(context, savedAt))
            }
        }

        private fun positionIntent(context: Context, savedAt: Long): PendingIntent = PendingIntent.getBroadcast(
            context.applicationContext,
            REQUEST_POSITION,
            Intent(context, ParkingCommitReceiver::class.java)
                .setAction(ACTION_POSITION_FOUND)
                .putExtra(EXTRA_SAVED_AT, savedAt),
            // Modifiable : c'est le téléphone qui y dépose la position trouvée.
            PendingIntent.FLAG_UPDATE_CURRENT or
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0,
        )

        private fun commit(context: Context, waiting: PendingParking.Pending, second: Fix?, carConnected: Boolean) {
            // La coupure a pu être annulée (reconnexion) pendant qu'on cherchait la position.
            val still = PendingParking.current(context)
            if (still == null || still.disconnectedAt != waiting.disconnectedAt) return

            val existing = ParkingStore.current(context)
            val verdict = ParkingDecision.evaluate(
                first = still.fix,
                second = second,
                carConnected = carConnected,
                existing = existing?.let {
                    ParkingDecision.Existing(it.savedAt, it.hasDetails, it.latitude, it.longitude, it.accuracyMeters)
                },
                disconnectedAt = still.disconnectedAt,
            )
            // La plus sûre des deux positions est celle qu'on enregistre.
            PendingParking.offer(context, still.disconnectedAt, second)
            val parked = PendingParking.current(context) ?: return
            val spot = parked.toSpot()
            when (verdict) {
                ParkingDecision.Verdict.DRIVING, ParkingDecision.Verdict.STILL_CONNECTED -> {
                    BluetoothLog.recordCheck(
                        context,
                        if (carConnected) BluetoothLog.Verdict.STILL_CONNECTED else BluetoothLog.Verdict.DRIVING,
                    )
                    PendingParking.clear(context)
                }

                ParkingDecision.Verdict.SAVE_NEW -> {
                    BluetoothLog.recordCheck(context, BluetoothLog.Verdict.SAVED)
                    BluetoothLog.recordBestPosition(context, parked.disconnectedAt)
                    ParkingStore.replace(context, spot)
                    PendingParking.clear(context)
                    Notifier.showAutoSaved(context, hasPosition = spot.hasCoordinates)
                    if (needsBetter(spot)) awaitPosition(context, spot.savedAt)
                }

                ParkingDecision.Verdict.SAME_PLACE -> {
                    // Contact remis, coffre… : on garde la place, avec la meilleure position.
                    BluetoothLog.recordCheck(context, BluetoothLog.Verdict.SAME_PLACE)
                    val fix = parked.fix?.let { ParkingFix.asParked(it, parked.disconnectedAt) }
                    if (existing != null && fix != null && isBetter(fix.accuracyMeters, existing.accuracyMeters, existing.hasCoordinates)) {
                        ParkingStore.update(context) { it.withFix(fix) }
                    }
                    PendingParking.clear(context)
                }

                ParkingDecision.Verdict.ASK_USER -> {
                    BluetoothLog.recordCheck(context, BluetoothLog.Verdict.ASKED)
                    PendingParking.markAsking(context)
                    Notifier.showAskNewSpot(context)
                }
            }
        }

        private fun needsBetter(spot: ParkingSpot): Boolean =
            ParkingFix.needsBetter(if (spot.hasCoordinates) spot.accuracyMeters else null)

        private fun isBetter(newAccuracy: Float?, oldAccuracy: Float?, oldHasCoordinates: Boolean): Boolean {
            if (!oldHasCoordinates) return true
            if (newAccuracy == null) return false
            return oldAccuracy == null || newAccuracy < oldAccuracy
        }

        /**
         * « Find my car » alors que la coupure attend encore sa vérification (retour à la
         * voiture en moins de 2 minutes, ou alarme retardée par le téléphone) : chercher sa
         * voiture prouve qu'on s'est garé, on confirme tout de suite.
         *
         * @return vrai s'il y avait une coupure en attente.
         */
        fun confirmNow(context: Context): Boolean {
            val waiting = PendingParking.current(context) ?: return false
            if (waiting.state != PendingParking.State.WAITING) return false
            commit(context, waiting, second = null, carConnected = false)
            return true
        }

        /** « Oui, nouvelle place » : depuis la notification ou depuis l'app. */
        fun acceptNew(context: Context) {
            val asking = PendingParking.current(context) ?: return
            ParkingStore.replace(context, asking.toSpot())
            PendingParking.clear(context)
            Notifier.showAutoSaved(context, hasPosition = asking.fix != null)
            if (needsBetter(asking.toSpot())) awaitPosition(context, asking.disconnectedAt)
        }
    }
}
