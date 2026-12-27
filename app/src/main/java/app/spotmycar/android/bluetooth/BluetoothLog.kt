package app.spotmycar.android.bluetooth

import android.content.Context
import android.content.SharedPreferences
import app.spotmycar.android.data.LocationSource
import app.spotmycar.android.data.PendingParking

/**
 * Le « carnet de bord » du Bluetooth : les derniers signaux reçus et la dernière vérification.
 *
 * Sert à comprendre un test raté sans câble ni ordinateur : l'écran Réglages affiche
 * si le téléphone a bien prévenu l'app, pour quel appareil, et ce que l'app en a fait.
 * Si rien n'apparaît après une coupure, c'est que le téléphone n'a pas réveillé l'app
 * (démarrage automatique ou batterie, typiquement sur Xiaomi).
 */
object BluetoothLog {

    /** Ce que l'app a fait du signal reçu. */
    enum class Outcome {
        /** L'enregistrement automatique est désactivé. */
        AUTO_OFF,

        /** Aucune voiture choisie dans les réglages. */
        NO_CAR,

        /** Un autre appareil que la voiture choisie (écouteurs, montre…). */
        OTHER_DEVICE,

        /** Coupure de la voiture : position notée, vérification programmée. */
        WAITING,

        /** Reconnexion de la voiture : coupure précédente oubliée (ou rien à faire). */
        RECONNECTED,
    }

    /** Résultat de la vérification, quelques minutes après la coupure. */
    enum class Verdict { SAVED, SAME_PLACE, ASKED, DRIVING, STILL_CONNECTED }

    data class Event(
        val at: Long,
        val connected: Boolean,
        val deviceName: String?,
        val outcome: Outcome,
    )

    data class Check(val at: Long, val verdict: Verdict)

    /** La position notée à la coupure. Sans elle : pas de carte ni de flèche au retour. */
    enum class Position { GPS, LAST_KNOWN, NONE_LOCATION_OFF, NONE_NO_BACKGROUND, NONE }

    /**
     * Trois cases, pour qu'un signal n'efface pas l'autre : la dernière coupure de la
     * voiture (celle qui compte), sa dernière reconnexion, et le dernier autre signal
     * (écouteurs, montre, option coupée…).
     */
    enum class Slot { CAR_OFF, CAR_ON, OTHER }

    private const val PREFS = "spotmycar_bt_log"
    private const val K_CHECK_AT = "check_at"
    private const val K_CHECK_VERDICT = "check_verdict"
    private const val K_POSITION = "position"

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun slotOf(outcome: Outcome): Slot = when (outcome) {
        Outcome.WAITING -> Slot.CAR_OFF
        Outcome.RECONNECTED -> Slot.CAR_ON
        else -> Slot.OTHER
    }

    fun recordEvent(context: Context, connected: Boolean, deviceName: String?, outcome: Outcome) {
        val slot = slotOf(outcome).name
        val editor = prefs(context).edit()
            .putLong("${slot}_at", System.currentTimeMillis())
            .putBoolean("${slot}_connected", connected)
            .putString("${slot}_name", deviceName)
            .putString("${slot}_outcome", outcome.name)
        // Nouvelle coupure de la voiture : l'ancienne position et l'ancienne vérification ne valent plus.
        if (outcome == Outcome.WAITING) editor.remove(K_POSITION).remove(K_CHECK_AT).remove(K_CHECK_VERDICT)
        editor.apply()
    }

    fun lastEvent(context: Context, slot: Slot): Event? {
        val p = prefs(context)
        val key = slot.name
        val at = p.getLong("${key}_at", 0L)
        if (at <= 0L) return null
        val outcome = parse<Outcome>(p.getString("${key}_outcome", null)) ?: return null
        return Event(at, p.getBoolean("${key}_connected", false), p.getString("${key}_name", null), outcome)
    }

    fun recordPosition(context: Context, position: Position) {
        prefs(context).edit().putString(K_POSITION, position.name).apply()
    }

    /** Note la qualité de la position gardée pour la coupure de [disconnectedAt], si elle attend toujours. */
    fun recordBestPosition(context: Context, disconnectedAt: Long) {
        val pending = PendingParking.current(context)?.takeIf { it.disconnectedAt == disconnectedAt } ?: return
        val fix = pending.fix ?: return
        val source = ParkingFix.asParked(fix, disconnectedAt).source
        recordPosition(context, if (source == LocationSource.GPS) Position.GPS else Position.LAST_KNOWN)
    }

    /** La position notée à la dernière coupure de la voiture, si on l'a cherchée. */
    fun lastPosition(context: Context): Position? =
        parse<Position>(prefs(context).getString(K_POSITION, null))

    fun recordCheck(context: Context, verdict: Verdict) {
        prefs(context).edit()
            .putLong(K_CHECK_AT, System.currentTimeMillis())
            .putString(K_CHECK_VERDICT, verdict.name)
            .apply()
    }

    /** La vérification de la dernière coupure de la voiture, si elle a eu lieu. */
    fun lastCheck(context: Context): Check? {
        val p = prefs(context)
        val at = p.getLong(K_CHECK_AT, 0L)
        if (at <= 0L) return null
        val verdict = parse<Verdict>(p.getString(K_CHECK_VERDICT, null)) ?: return null
        return Check(at, verdict)
    }

    /**
     * Vrai quand la voiture s'est connectée après [savedAt] sans que sa coupure ait été reçue
     * ensuite : elle a sans doute roulé, et la place affichée est l'ancienne.
     */
    fun missedCut(context: Context, savedAt: Long): Boolean {
        val on = lastEvent(context, Slot.CAR_ON)?.at ?: return false
        val off = lastEvent(context, Slot.CAR_OFF)?.at ?: 0L
        return on > savedAt && on > off
    }

    private inline fun <reified T : Enum<T>> parse(value: String?): T? =
        value?.let { name -> enumValues<T>().firstOrNull { it.name == name } }
}
