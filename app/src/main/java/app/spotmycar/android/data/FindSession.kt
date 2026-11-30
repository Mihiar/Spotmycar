package app.spotmycar.android.data

import android.content.Context

/**
 * La recherche en cours (« Find my car » → « Trouvée ! ») : depuis quand on cherche,
 * combien de pas, et comment ce temps se compare aux recherches précédentes.
 *
 * Sert à l'écran « Trouvée ! » et à la carte « record » à partager.
 * Rien de tout ça ne contient la position de la voiture.
 */
object FindSession {
    private const val PREFS = "find_stats"
    private const val KEY_DURATIONS = "durations"
    private const val MAX_KEPT = 50

    /** Au-delà, ce n'est plus une recherche continue (l'app est restée ouverte, oubliée…). */
    private const val MAX_SEARCH_MILLIS = 2L * 60L * 60L * 1_000L

    /** Le résultat montré sur l'écran « Trouvée ! ». */
    data class Result(
        /** Durée de la recherche, ou null si on ne la connaît pas. */
        val searchMillis: Long?,
        /** Nombre de pas pendant la recherche, ou null sans podomètre. */
        val steps: Int?,
        /** Combien de temps la voiture est restée garée. */
        val parkedMillis: Long,
        /** Vrai quand c'est la recherche la plus rapide jamais faite (et pas la première). */
        val isRecord: Boolean,
        /** « Plus rapide que X % de vos recherches », ou null si pas assez d'historique. */
        val fasterThanPercent: Int?,
        /** Vrai à la toute première voiture retrouvée. */
        val isFirst: Boolean,
    )

    private var spotSavedAt: Long? = null
    private var startedAt: Long = 0L
    private var steps: Int = 0
    private var stepsCounted: Boolean = false
    private var finished: Result? = null

    /** Appelé à l'ouverture du guidage. Ne remet pas à zéro si c'est la même recherche (rotation…). */
    @Synchronized
    fun start(spot: ParkingSpot) {
        val now = System.currentTimeMillis()
        val sameSearch = spotSavedAt == spot.savedAt && finished == null &&
            now - startedAt < MAX_SEARCH_MILLIS
        if (sameSearch) return
        spotSavedAt = spot.savedAt
        startedAt = now
        steps = 0
        stepsCounted = false
        finished = null
    }

    @Synchronized
    fun addStep() {
        if (finished != null) return
        steps += 1
        stepsCounted = true
    }

    /** Le podomètre fonctionne : on affichera les pas, même s'il y en a 0. */
    @Synchronized
    fun stepsAvailable() {
        if (finished == null) stepsCounted = true
    }

    /**
     * Termine la recherche et calcule le résultat. Appeler plusieurs fois rend
     * le même résultat (rotation de l'écran) : la recherche n'est comptée qu'une fois.
     */
    @Synchronized
    fun finish(context: Context, spot: ParkingSpot): Result {
        finished?.let { if (spotSavedAt == spot.savedAt) return it }

        val now = System.currentTimeMillis()
        val parked = (now - spot.savedAt).coerceAtLeast(0L)
        val known = spotSavedAt == spot.savedAt && startedAt > 0L
        val search = if (known) (now - startedAt).takeIf { it in 1..MAX_SEARCH_MILLIS } else null

        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val past = prefs.getString(KEY_DURATIONS, "").orEmpty()
            .split(',')
            .mapNotNull { it.toLongOrNull() }

        var isRecord = false
        var percent: Int? = null
        if (search != null) {
            isRecord = past.isNotEmpty() && search < past.min()
            if (past.size >= 2) {
                percent = past.count { it > search } * 100 / past.size
            }
            val kept = (past + search).takeLast(MAX_KEPT)
            prefs.edit().putString(KEY_DURATIONS, kept.joinToString(",")).apply()
        }

        val result = Result(
            searchMillis = search,
            steps = if (known && stepsCounted) steps else null,
            parkedMillis = parked,
            isRecord = isRecord,
            fasterThanPercent = percent,
            isFirst = search != null && past.isEmpty(),
        )
        spotSavedAt = spot.savedAt
        finished = result
        return result
    }
}
