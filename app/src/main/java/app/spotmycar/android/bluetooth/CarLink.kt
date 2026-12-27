package app.spotmycar.android.bluetooth

import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * La voiture est-elle connectée au téléphone, là, maintenant ?
 *
 * Une voiture a souvent plusieurs liaisons Bluetooth (appels, musique, clé numérique, Android Auto
 * sans fil). Android annonce une coupure pour chacune : l'une peut tomber alors que la voiture est
 * toujours là. On demande donc aux deux profils qui comptent, appels et musique.
 */
object CarLink {
    private val PROFILES = listOf(BluetoothProfile.HEADSET, BluetoothProfile.A2DP)
    private const val TIMEOUT_MILLIS = 1_500L

    private val state = MutableStateFlow(false)

    /** Vrai tant que le Bluetooth de la voiture est capté : elle est à quelques dizaines de mètres. */
    val near: StateFlow<Boolean> = state.asStateFlow()

    /** Appelé par le récepteur à chaque signal de la voiture. */
    fun onSignal(connected: Boolean) {
        state.value = connected
    }

    /** Demande l'état réel au téléphone. [onResult] est appelé une seule fois, sur le fil principal. */
    @SuppressLint("MissingPermission")
    fun check(context: Context, carAddress: String?, onResult: (connected: Boolean) -> Unit) {
        val appContext = context.applicationContext
        val adapter = appContext.getSystemService(BluetoothManager::class.java)?.adapter
        val handler = Handler(Looper.getMainLooper())
        var waiting = PROFILES.size
        var done = false

        fun finish(connected: Boolean) {
            if (done) return
            done = true
            handler.removeCallbacksAndMessages(null)
            state.value = connected
            onResult(connected)
        }

        fun answer(connected: Boolean) {
            waiting -= 1
            if (connected) finish(true) else if (waiting <= 0) finish(false)
        }

        if (adapter == null || carAddress == null || !BluetoothHelper.hasConnectPermission(appContext)) {
            finish(false)
            return
        }
        // Un téléphone qui ne répond pas ne doit pas bloquer la vérification.
        handler.postDelayed({ finish(false) }, TIMEOUT_MILLIS)
        PROFILES.forEach { profile ->
            val listener = object : BluetoothProfile.ServiceListener {
                override fun onServiceConnected(id: Int, proxy: BluetoothProfile) {
                    val connected = try {
                        proxy.connectedDevices.any { it.address.equals(carAddress, ignoreCase = true) }
                    } catch (e: SecurityException) {
                        false
                    }
                    adapter.closeProfileProxy(id, proxy)
                    handler.post { answer(connected) }
                }

                override fun onServiceDisconnected(id: Int) = Unit
            }
            val asked = try {
                adapter.isEnabled && adapter.getProfileProxy(appContext, listener, profile)
            } catch (e: SecurityException) {
                false
            }
            if (!asked) handler.post { answer(false) }
        }
    }
}
