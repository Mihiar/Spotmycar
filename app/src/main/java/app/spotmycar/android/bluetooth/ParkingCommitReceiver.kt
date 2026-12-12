package app.spotmycar.android.bluetooth

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import app.spotmycar.android.data.Fix
import app.spotmycar.android.data.LocationSource
import app.spotmycar.android.data.ParkingStore
import app.spotmycar.android.data.PendingParking
import app.spotmycar.android.location.LocationFetcher
import app.spotmycar.android.notify.Notifier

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
                        commit(appContext, waiting, second)
                    } finally {
                        result.finish()
                    }
                }
            }

            ACTION_ACCEPT_NEW -> acceptNew(appContext)
            ACTION_KEEP_OLD -> PendingParking.clear(appContext)
        }
    }

    companion object {
        const val ACTION_COMMIT = "app.spotmycar.android.ACTION_PARKING_COMMIT"
        const val ACTION_ACCEPT_NEW = "app.spotmycar.android.ACTION_PARKING_ACCEPT_NEW"
        const val ACTION_KEEP_OLD = "app.spotmycar.android.ACTION_PARKING_KEEP_OLD"

        private const val FETCH_TIMEOUT_MILLIS = 4_500L

        private fun commit(context: Context, waiting: PendingParking.Pending, second: Fix?) {
            // La coupure a pu être annulée (reconnexion) pendant qu'on cherchait la position.
            val still = PendingParking.current(context)
            if (still == null || still.disconnectedAt != waiting.disconnectedAt) return

            val first = waiting.fix
            if (first != null && second != null && second.source == LocationSource.GPS) {
                val moved = LocationFetcher.distanceMeters(first.latitude, first.longitude, second.latitude, second.longitude)
                val elapsed = System.currentTimeMillis() - waiting.disconnectedAt
                if (ParkingDecision.stillDriving(moved, elapsed)) {
                    // Coupure en roulant : ce n'est pas un stationnement.
                    BluetoothLog.recordCheck(context, BluetoothLog.Verdict.DRIVING)
                    PendingParking.clear(context)
                    return
                }
            }

            val existing = ParkingStore.current(context)
            val distance = if (existing != null && first != null && existing.latitude != null && existing.longitude != null) {
                LocationFetcher.distanceMeters(existing.latitude, existing.longitude, first.latitude, first.longitude)
            } else {
                null
            }
            val verdict = ParkingDecision.decide(
                hasExisting = existing != null,
                existingHasDetails = existing?.hasDetails == true,
                existingSavedAt = existing?.savedAt ?: 0L,
                distanceMeters = distance,
                disconnectedAt = waiting.disconnectedAt,
            )
            when (verdict) {
                ParkingDecision.Verdict.SAVE_NEW -> {
                    BluetoothLog.recordCheck(context, BluetoothLog.Verdict.SAVED)
                    ParkingStore.replace(context, waiting.toSpot())
                    PendingParking.clear(context)
                    Notifier.showAutoSaved(context, hasPosition = first != null)
                }

                ParkingDecision.Verdict.SAME_PLACE -> {
                    // Contact remis, coffre… : on garde la place, avec la meilleure position.
                    BluetoothLog.recordCheck(context, BluetoothLog.Verdict.SAME_PLACE)
                    if (existing != null && first != null && isBetter(first.accuracyMeters, existing.accuracyMeters, existing.hasCoordinates)) {
                        ParkingStore.update(context) { it.withFix(first) }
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
            commit(context, waiting, second = null)
            return true
        }

        /** « Oui, nouvelle place » : depuis la notification ou depuis l'app. */
        fun acceptNew(context: Context) {
            val asking = PendingParking.current(context) ?: return
            ParkingStore.replace(context, asking.toSpot())
            PendingParking.clear(context)
            Notifier.showAutoSaved(context, hasPosition = asking.fix != null)
        }
    }
}
