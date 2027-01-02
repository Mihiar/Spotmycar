package app.spotmycar.android.data

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import app.spotmycar.android.bluetooth.ParkingCommitReceiver
import app.spotmycar.android.bluetooth.ParkingDecision
import app.spotmycar.android.bluetooth.ParkingFix
import app.spotmycar.android.notify.Notifier
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Une coupure Bluetooth pas encore transformée en place : on attend quelques minutes
 * (voir [ParkingDecision]) ou on attend la réponse de l'utilisateur.
 * Gardée sur le téléphone, comme la place elle-même.
 */
object PendingParking {

    enum class State {
        /** Coupure notée, vérification programmée. */
        WAITING,

        /** Vérifiée, mais l'utilisateur doit dire si c'est une nouvelle place. */
        ASKING,
    }

    data class Pending(
        val state: State,
        val disconnectedAt: Long,
        val fix: Fix?,
        val pressureHpa: Float?,
    ) {
        /** La place telle qu'elle sera enregistrée si on la garde. */
        fun toSpot(): ParkingSpot {
            val spot = ParkingSpot(savedAt = disconnectedAt, auto = true, pressureHpa = pressureHpa)
            return if (fix != null) spot.withFix(ParkingFix.asParked(fix, disconnectedAt)) else spot
        }
    }

    private const val PREFS = "spotmycar_pending"
    private const val K_STATE = "state"
    private const val K_AT = "at"
    private const val K_LAT = "lat"
    private const val K_LNG = "lng"
    private const val K_ACCURACY = "accuracy"
    private const val K_SOURCE = "source"
    private const val K_TAKEN_AT = "taken_at"
    private const val K_PRESSURE = "pressure"
    private const val REQUEST_COMMIT = 301

    private val state = MutableStateFlow<Pending?>(null)

    /** Pour l'écran : une question « Nouvelle place ? » en attente. */
    val pending: StateFlow<Pending?> = state.asStateFlow()

    private var loaded = false

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    @Synchronized
    fun current(context: Context): Pending? {
        if (!loaded) {
            state.value = read(prefs(context))
            loaded = true
        }
        return state.value
    }

    /**
     * La voiture vient de couper le Bluetooth : on le note et on programme la vérification
     * **avant** de chercher la position. Si le téléphone arrête l'app pendant la recherche, la
     * coupure n'est pas perdue ; si la voiture se reconnecte pendant la recherche, elle est bien annulée.
     */
    @Synchronized
    fun start(context: Context, disconnectedAt: Long) {
        val pending = Pending(State.WAITING, disconnectedAt, fix = null, pressureHpa = null)
        write(prefs(context), pending)
        state.value = pending
        loaded = true
        Notifier.cancelAskNewSpot(context)
        schedule(context, disconnectedAt + confirmDelay(context))
    }

    /**
     * Une position trouvée pour la coupure de [disconnectedAt] : gardée si elle est plus sûre que
     * celle qu'on a. Ignorée si cette coupure a été annulée entre-temps.
     */
    @Synchronized
    fun offer(context: Context, disconnectedAt: Long, fix: Fix?, pressureHpa: Float? = null) {
        val now = current(context)
        if (now != null && now.disconnectedAt == disconnectedAt) {
            val better = now.copy(
                fix = ParkingFix.best(now.fix, fix, disconnectedAt),
                pressureHpa = now.pressureHpa ?: pressureHpa,
            )
            if (better == now) return
            write(prefs(context), better)
            state.value = better
            return
        }
        // Place déjà enregistrée (« Find my car » a confirmé, ou position arrivée plus tard).
        val error = fix?.let { ParkingFix.errorMeters(it, disconnectedAt) } ?: return
        if (error > ParkingFix.MAX_ERROR_METERS) return
        ParkingStore.update(context) { spot ->
            val known = if (spot.hasCoordinates) spot.accuracyMeters ?: 0f else Float.MAX_VALUE
            if (spot.auto && spot.savedAt == disconnectedAt && error < known) {
                spot.withFix(ParkingFix.asParked(fix, disconnectedAt))
            } else {
                spot
            }
        }
    }

    /** La vérification a besoin de l'utilisateur. */
    @Synchronized
    fun markAsking(context: Context) {
        val now = current(context) ?: return
        val asking = now.copy(state = State.ASKING)
        write(prefs(context), asking)
        state.value = asking
    }

    /** Plus rien en attente (place enregistrée, coupure annulée, réponse donnée). */
    @Synchronized
    fun clear(context: Context) {
        cancelAlarm(context)
        Notifier.cancelAskNewSpot(context)
        prefs(context).edit().clear().apply()
        state.value = null
        loaded = true
    }

    /**
     * Au démarrage du téléphone ou de l'app : Android a pu oublier l'alarme
     * (redémarrage, arrêt forcé). On la reprogramme, au plus tôt dans quelques secondes.
     */
    fun ensureScheduled(context: Context) {
        val now = current(context) ?: return
        if (now.state != State.WAITING) return
        val due = now.disconnectedAt + confirmDelay(context)
        schedule(context, maxOf(due, System.currentTimeMillis() + 5_000L))
    }

    private fun confirmDelay(context: Context): Long =
        ParkingDecision.confirmDelay(AppSettings(context).testMode)

    private fun schedule(context: Context, atMillis: Long) {
        val alarms = context.getSystemService(AlarmManager::class.java) ?: return
        // Alarme inexacte : aucune autorisation spéciale, quelques minutes de retard possibles.
        alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis, commitIntent(context))
    }

    private fun cancelAlarm(context: Context) {
        context.getSystemService(AlarmManager::class.java)?.cancel(commitIntent(context))
    }

    private fun commitIntent(context: Context): PendingIntent {
        val intent = Intent(context, ParkingCommitReceiver::class.java)
            .setAction(ParkingCommitReceiver.ACTION_COMMIT)
        return PendingIntent.getBroadcast(
            context.applicationContext,
            REQUEST_COMMIT,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun read(prefs: SharedPreferences): Pending? {
        val at = prefs.getLong(K_AT, 0L)
        if (at <= 0L) return null
        val pendingState = try {
            State.valueOf(prefs.getString(K_STATE, null) ?: return null)
        } catch (e: IllegalArgumentException) {
            return null
        }
        val lat = prefs.getString(K_LAT, null)?.toDoubleOrNull()
        val lng = prefs.getString(K_LNG, null)?.toDoubleOrNull()
        val source = try {
            LocationSource.valueOf(prefs.getString(K_SOURCE, null) ?: LocationSource.GPS.name)
        } catch (e: IllegalArgumentException) {
            LocationSource.GPS
        }
        val fix = if (lat != null && lng != null) {
            Fix(
                lat,
                lng,
                prefs.getString(K_ACCURACY, null)?.toFloatOrNull(),
                source,
                takenAt = prefs.getLong(K_TAKEN_AT, 0L).takeIf { it > 0L },
            )
        } else {
            null
        }
        return Pending(pendingState, at, fix, prefs.getString(K_PRESSURE, null)?.toFloatOrNull())
    }

    private fun write(prefs: SharedPreferences, pending: Pending) {
        prefs.edit()
            .clear()
            .putString(K_STATE, pending.state.name)
            .putLong(K_AT, pending.disconnectedAt)
            .putString(K_LAT, pending.fix?.latitude?.toString())
            .putString(K_LNG, pending.fix?.longitude?.toString())
            .putString(K_ACCURACY, pending.fix?.accuracyMeters?.toString())
            .putString(K_SOURCE, pending.fix?.source?.name)
            .putLong(K_TAKEN_AT, pending.fix?.takenAt ?: 0L)
            .putString(K_PRESSURE, pending.pressureHpa?.toString())
            .apply()
    }
}
