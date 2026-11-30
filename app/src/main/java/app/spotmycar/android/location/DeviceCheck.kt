package app.spotmycar.android.location

import android.bluetooth.BluetoothManager
import android.content.Context
import android.location.LocationManager
import androidx.core.location.LocationManagerCompat

/**
 * Ce qui est réellement allumé sur le téléphone, au moment où on le demande.
 *
 * Une autorisation accordée ne suffit pas : si le GPS (« Localisation ») ou le
 * Bluetooth sont coupés dans le panneau rapide, l'app ne capte rien. On le
 * vérifie AVANT la détection, pour proposer de les allumer au lieu de passer
 * directement au mode de secours (photo).
 */
object DeviceCheck {
    /** Vrai quand la « Localisation » du téléphone est allumée. */
    fun isLocationOn(context: Context): Boolean {
        val manager = context.getSystemService(LocationManager::class.java) ?: return false
        return LocationManagerCompat.isLocationEnabled(manager)
    }

    /** Vrai quand le Bluetooth du téléphone est allumé. Faux s'il n'y en a pas. */
    fun isBluetoothOn(context: Context): Boolean = try {
        context.getSystemService(BluetoothManager::class.java)?.adapter?.isEnabled == true
    } catch (e: SecurityException) {
        false
    }

    /** Tout ce qu'il faut pour que le GPS puisse répondre. */
    fun canLocate(context: Context): Boolean =
        LocationFetcher.hasForegroundPermission(context) && isLocationOn(context)
}
