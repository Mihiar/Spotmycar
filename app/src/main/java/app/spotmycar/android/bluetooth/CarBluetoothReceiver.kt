package app.spotmycar.android.bluetooth

import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.IntentCompat
import app.spotmycar.android.data.AppSettings
import app.spotmycar.android.data.PendingParking
import app.spotmycar.android.location.Barometer
import app.spotmycar.android.location.LocationFetcher

/**
 * Le cœur de SpotMyCar : le Bluetooth de la voiture.
 *
 * - Coupure : on note tout de suite la position et la pression (c'est là que la voiture
 *   s'arrête), mais la place n'est enregistrée qu'après vérification, quelques minutes
 *   plus tard ([ParkingCommitReceiver], règles dans [ParkingDecision]).
 * - Reconnexion avant la vérification : coupure courte, on oublie tout.
 */
class CarBluetoothReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        if (action != BluetoothDevice.ACTION_ACL_DISCONNECTED && action != BluetoothDevice.ACTION_ACL_CONNECTED) return

        val settings = AppSettings(context)
        if (!settings.autoSaveEnabled) return
        val carAddress = settings.carAddress ?: return

        val device = IntentCompat.getParcelableExtra(
            intent,
            BluetoothDevice.EXTRA_DEVICE,
            BluetoothDevice::class.java,
        ) ?: return
        if (!device.address.equals(carAddress, ignoreCase = true)) return

        val appContext = context.applicationContext
        if (action == BluetoothDevice.ACTION_ACL_CONNECTED) {
            // De retour dans la voiture : la coupure précédente n'était pas un stationnement
            // (ou on repart). Une place déjà enregistrée n'est pas touchée.
            if (PendingParking.current(appContext) != null) PendingParking.clear(appContext)
            return
        }

        val disconnectedAt = System.currentTimeMillis()
        // Obtenir la position prend quelques secondes : on demande au système de patienter.
        val pending = goAsync()
        LocationFetcher.fetch(appContext, FETCH_TIMEOUT_MILLIS) { fix ->
            // Le baromètre (s'il existe) : une seconde de plus, pour estimer l'étage au retour.
            Barometer.readOnce(appContext, PRESSURE_TIMEOUT_MILLIS) { pressure ->
                try {
                    PendingParking.start(appContext, disconnectedAt, fix, pressure)
                } finally {
                    pending.finish()
                }
            }
        }
    }

    private companion object {
        /** Un récepteur doit répondre en une dizaine de secondes : on reste en dessous. */
        const val FETCH_TIMEOUT_MILLIS = 4_500L
        const val PRESSURE_TIMEOUT_MILLIS = 700L
    }
}
