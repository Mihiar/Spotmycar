package app.spotmycar.android.bluetooth

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.IntentCompat
import app.spotmycar.android.data.AppSettings
import app.spotmycar.android.data.LocationSource
import app.spotmycar.android.data.PendingParking
import app.spotmycar.android.location.Barometer
import app.spotmycar.android.location.DeviceCheck
import app.spotmycar.android.location.LocationFetcher
import app.spotmycar.android.notify.Notifier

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
        val connected = action == BluetoothDevice.ACTION_ACL_CONNECTED

        val appContext = context.applicationContext
        val settings = AppSettings(appContext)
        val device = IntentCompat.getParcelableExtra(
            intent,
            BluetoothDevice.EXTRA_DEVICE,
            BluetoothDevice::class.java,
        ) ?: return
        val name = deviceName(device)
        val carAddress = settings.carAddress
        val isCar = carAddress != null && device.address.equals(carAddress, ignoreCase = true)

        // Le carnet de bord et le mode test : on note TOUS les signaux, même ceux qu'on ignore,
        // pour qu'un test raté dise où ça bloque (mauvais appareil, option coupée…).
        val outcome = when {
            !settings.autoSaveEnabled -> BluetoothLog.Outcome.AUTO_OFF
            carAddress == null -> BluetoothLog.Outcome.NO_CAR
            !isCar -> BluetoothLog.Outcome.OTHER_DEVICE
            connected -> BluetoothLog.Outcome.RECONNECTED
            else -> BluetoothLog.Outcome.WAITING
        }
        BluetoothLog.recordEvent(appContext, connected, name, outcome)
        if (settings.testMode) Notifier.showTestEvent(appContext, connected, name, outcome)

        if (outcome == BluetoothLog.Outcome.RECONNECTED) {
            // De retour dans la voiture : la coupure précédente n'était pas un stationnement
            // (ou on repart). Une place déjà enregistrée n'est pas touchée.
            if (PendingParking.current(appContext) != null) PendingParking.clear(appContext)
            return
        }
        if (outcome != BluetoothLog.Outcome.WAITING) return

        val disconnectedAt = System.currentTimeMillis()
        // Obtenir la position prend quelques secondes : on demande au système de patienter.
        val pending = goAsync()
        val locationOn = DeviceCheck.isLocationOn(appContext)
        LocationFetcher.fetch(appContext, FETCH_TIMEOUT_MILLIS) { fix ->
            BluetoothLog.recordPosition(
                appContext,
                when {
                    fix?.source == LocationSource.GPS -> BluetoothLog.Position.GPS
                    fix != null -> BluetoothLog.Position.LAST_KNOWN
                    !locationOn -> BluetoothLog.Position.NONE_LOCATION_OFF
                    else -> BluetoothLog.Position.NONE
                },
            )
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

    /** Le nom affiché de l'appareil ; Android peut le refuser sans l'autorisation Bluetooth. */
    @SuppressLint("MissingPermission")
    private fun deviceName(device: BluetoothDevice): String? = try {
        device.name
    } catch (e: SecurityException) {
        null
    }

    private companion object {
        /** Un récepteur doit répondre en une dizaine de secondes : on reste en dessous. */
        const val FETCH_TIMEOUT_MILLIS = 4_500L
        const val PRESSURE_TIMEOUT_MILLIS = 700L
    }
}
