package app.spotmycar.android.data

import android.content.Context
import android.content.SharedPreferences

/** Réglages de l'app (gardés sur le téléphone). */
class AppSettings(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences("spotmycar_settings", Context.MODE_PRIVATE)

    // ── Enregistrement automatique par Bluetooth ────────────────────────────
    var autoSaveEnabled: Boolean
        get() = prefs.getBoolean(K_AUTO_SAVE, false)
        set(value) = prefs.edit().putBoolean(K_AUTO_SAVE, value).apply()

    /** Adresse Bluetooth de la voiture choisie par l'utilisateur. */
    var carAddress: String?
        get() = prefs.getString(K_CAR_ADDRESS, null)
        set(value) = prefs.edit().putString(K_CAR_ADDRESS, value).apply()

    var carName: String?
        get() = prefs.getString(K_CAR_NAME, null)
        set(value) = prefs.edit().putString(K_CAR_NAME, value).apply()

    /**
     * Mode test : une notification à chaque signal Bluetooth (n'importe quel appareil)
     * et une vérification après 30 secondes au lieu de 2 minutes.
     */
    var testMode: Boolean
        get() = prefs.getBoolean(K_TEST_MODE, false)
        set(value) = prefs.edit().putBoolean(K_TEST_MODE, value).apply()

    // ── Introduction ────────────────────────────────────────────────────────
    var onboardingDone: Boolean
        get() = prefs.getBoolean(K_ONBOARDING_DONE, false)
        set(value) = prefs.edit().putBoolean(K_ONBOARDING_DONE, value).apply()

    // ── Alertes ─────────────────────────────────────────────────────────────
    /** « Le parking va fermer » : prévenir 15 minutes avant l'heure de fermeture. */
    var closingAlert: Boolean
        get() = prefs.getBoolean(K_CLOSING_ON, false)
        set(value) = prefs.edit().putBoolean(K_CLOSING_ON, value).apply()

    /** Heure de fermeture, en minutes depuis minuit (23:00 par défaut). */
    var closingMinutes: Int
        get() = prefs.getInt(K_CLOSING_MIN, 23 * 60)
        set(value) = prefs.edit().putInt(K_CLOSING_MIN, value).apply()

    /** « Durée max dépassée » : prévenir après [maxHours] heures de stationnement. */
    var durationAlert: Boolean
        get() = prefs.getBoolean(K_DURATION_ON, false)
        set(value) = prefs.edit().putBoolean(K_DURATION_ON, value).apply()

    var maxHours: Int
        get() = prefs.getInt(K_MAX_HOURS, 3)
        set(value) = prefs.edit().putInt(K_MAX_HOURS, value).apply()

    /** « Stationnement gratuit » : prévenir à l'heure où la rue devient gratuite. */
    var freeAlert: Boolean
        get() = prefs.getBoolean(K_FREE_ON, false)
        set(value) = prefs.edit().putBoolean(K_FREE_ON, value).apply()

    var freeMinutes: Int
        get() = prefs.getInt(K_FREE_MIN, 18 * 60)
        set(value) = prefs.edit().putInt(K_FREE_MIN, value).apply()

    // ── Guidage ─────────────────────────────────────────────────────────────
    /** Longueur du pas de l'utilisateur, mesurée avec le GPS (0,7 m avant la première mesure). */
    var strideMeters: Float
        get() = prefs.getFloat(K_STRIDE, 0.7f)
        set(value) = prefs.edit().putFloat(K_STRIDE, value).apply()

    /** Radar de guidage : bips qui accélèrent en s'approchant de la voiture. */
    var radarSound: Boolean
        get() = prefs.getBoolean(K_RADAR_SOUND, true)
        set(value) = prefs.edit().putBoolean(K_RADAR_SOUND, value).apply()

    /** Radar de guidage : vibrations (pendant l'approche et quand on pointe vers la voiture). */
    var radarVibration: Boolean
        get() = prefs.getBoolean(K_RADAR_VIBRATION, true)
        set(value) = prefs.edit().putBoolean(K_RADAR_VIBRATION, value).apply()

    private companion object {
        const val K_AUTO_SAVE = "auto_save_enabled"
        const val K_CAR_ADDRESS = "car_address"
        const val K_CAR_NAME = "car_name"
        const val K_TEST_MODE = "auto_save_test_mode"
        const val K_ONBOARDING_DONE = "onboarding_done"
        const val K_CLOSING_ON = "alert_closing"
        const val K_CLOSING_MIN = "alert_closing_minutes"
        const val K_DURATION_ON = "alert_duration"
        const val K_MAX_HOURS = "alert_max_hours"
        const val K_FREE_ON = "alert_free"
        const val K_FREE_MIN = "alert_free_minutes"
        const val K_STRIDE = "guide_stride_meters"
        const val K_RADAR_SOUND = "guide_radar_sound"
        const val K_RADAR_VIBRATION = "guide_radar_vibration"
    }
}
