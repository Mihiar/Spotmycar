package app.spotmycar.android.bluetooth

import app.spotmycar.android.bluetooth.ParkingDecision.Verdict
import app.spotmycar.android.data.Fix
import app.spotmycar.android.data.LocationSource
import app.spotmycar.android.location.PositionFusion
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Simulation : les mêmes stationnements, tirés au hasard, passés dans les règles d'avant
 * ([before], recopiées de la version précédente) et dans celles de l'app ([after], le vrai code).
 *
 * Les délais du GPS et les distances sont des hypothèses, pas des mesures : la simulation prouve
 * que l'enchaînement tient dans ces situations, pas le taux de réussite dans la vraie vie.
 */
class ParkingSimulationTest {

    /** Un stationnement. Les distances sont prises depuis la voiture, les temps depuis la coupure. */
    private class Trip(
        /**
         * Secondes que met le GPS à répondre à chaque demande (coupure, vérification),
         * ou null s'il ne répond jamais. Il se rendort entre deux demandes.
         */
        val gpsDelays: List<Double>?,
        /** Âge (s) et écart (m) de la dernière position connue, ou null s'il n'y en a pas. */
        val lastKnownAge: Double?,
        val lastKnownMeters: Double,
        /** Seconde où l'utilisateur ressort à l'air libre (0 = garé dehors). */
        val outsideAt: Double,
        /** Vitesse après la coupure : la marche, ou la voiture si on roule encore. */
        val speed: Double,
        val parked: Boolean,
        val stillConnected: Boolean = false,
        /** La voiture se reconnecte pendant la recherche de position. */
        val reconnectAt: Double? = null,
        val accuracy: Float = 12f,
        /** Android limite l'app fermée à « quelques positions par heure » : ici une toutes les 5 à 15 min. */
        val backgroundAnswers: List<Double> = emptyList(),
    ) {
        fun withBackground(r: Random): Trip {
            var t = 0.0
            val answers = List(4) { t += r.nextDouble(300.0, 900.0); t }
            return Trip(
                gpsDelays, lastKnownAge, lastKnownMeters, outsideAt, speed, parked,
                stillConnected, reconnectAt, accuracy, answers,
            )
        }
    }

    private class Result(val saved: Boolean, val fix: Fix?)

    private val cut = 1_000_000_000L
    private val lat = 33.59
    private val lng = -7.61

    private fun at(meters: Double, seconds: Double, accuracy: Float, source: LocationSource, speed: Double?): Fix {
        val (la, ln) = PositionFusion.offset(lat, lng, meters.toFloat(), 0f)
        return Fix(la, ln, accuracy, source, cut + (seconds * 1000).toLong(), speed?.toFloat())
    }

    /** Une demande de position lancée à [from], qui attend [timeout] secondes. */
    private fun gps(trip: Trip, request: Int, from: Double, timeout: Double, warm: Boolean = false): Fix? {
        val delay = if (warm) 2.0 else (trip.gpsDelays ?: return null)[request]
        // Sous terre, rien ; à la sortie, il faut encore le temps de réponse.
        val answer = maxOf(from, trip.outsideAt) + delay
        if (answer > from + timeout) return null
        return at(trip.speed * answer, answer, trip.accuracy, LocationSource.GPS, trip.speed)
    }

    /** Ce que rend LocationFetcher.fetch lancé à [from] : GPS dans les 4,5 s, sinon dernière position connue. */
    private fun fetch(trip: Trip, request: Int, from: Double, warm: Boolean = false): Fix? {
        gps(trip, request, from, FETCH_SECONDS, warm)?.let { return it }
        val age = trip.lastKnownAge ?: return null
        if (age + from > 20 * 60) return null
        return at(-trip.lastKnownMeters, -age, 15f, LocationSource.LAST_KNOWN, null)
    }

    /** L'ordre et les règles d'avant (CarBluetoothReceiver + ParkingCommitReceiver.commit). */
    private fun before(trip: Trip): Result {
        val first = fetch(trip, 0, 0.0)
        // La coupure n'était notée qu'APRÈS la recherche : une reconnexion pendant celle-ci n'annulait rien.
        val searchEnds = if (first?.source == LocationSource.GPS) trip.gpsDelays!![0] else FETCH_SECONDS
        if (trip.reconnectAt != null && trip.reconnectAt > searchEnds) return Result(false, null)
        val second = fetch(trip, 1, 120.0)
        if (first != null && second != null && second.source == LocationSource.GPS) {
            val moved = PositionFusion.distance(first.latitude, first.longitude, second.latitude, second.longitude)
            if (ParkingDecision.stillDriving(moved, 120_000L)) return Result(false, null)
        }
        return Result(true, first)
    }

    /** L'app aujourd'hui : mêmes étapes que le récepteur, avec les vraies règles. */
    private fun after(trip: Trip, foregroundService: Boolean = true): Result {
        if (trip.reconnectAt != null) return Result(false, null)
        var first = ParkingFix.best(null, fetch(trip, 0, 0.0), cut)
        val serviceFix = if (foregroundService) gps(trip, 0, 0.0, SERVICE_SECONDS) else null
        first = ParkingFix.best(first, serviceFix, cut)
        // Le GPS qui vient de répondre repart vite ; sinon il a dormi entre-temps.
        val second = fetch(trip, 1, 120.0, warm = serviceFix != null)
        val verdict = ParkingDecision.evaluate(first, second, trip.stillConnected, existing = null, disconnectedAt = cut)
        if (verdict != Verdict.SAVE_NEW) return Result(false, null)
        var fix = ParkingFix.best(first, second, cut)
        if (ParkingFix.needsBetter(fix?.let { ParkingFix.errorMeters(it, cut) })) {
            // L'attente en arrière-plan : quelques réponses par heure, seulement à l'air libre.
            val limit = 120.0 + ParkingDecision.AWAIT_POSITION_MILLIS / 1000.0
            val answer = trip.backgroundAnswers.map { 120.0 + it }.firstOrNull { it >= trip.outsideAt && it <= limit }
            if (answer != null && trip.gpsDelays != null) {
                val found = at(trip.speed * answer, answer, trip.accuracy, LocationSource.GPS, trip.speed)
                fix = ParkingFix.best(fix, found, cut)
            }
        }
        return Result(true, fix?.let { ParkingFix.asParked(it, cut) })
    }

    private companion object {
        const val FETCH_SECONDS = 4.5
        const val SERVICE_SECONDS = 30.0
    }

    private class Score(val right: Int, val guided: Int, val lost: Int, val wrong: Int)

    private fun error(fix: Fix) = PositionFusion.distance(lat, lng, fix.latitude, fix.longitude)

    /** right : bonne décision. guided : flèche possible, à moins de 300 m de la voiture. wrong : à plus de 300 m. */
    private fun score(trips: List<Trip>, run: (Trip) -> Result): Score {
        var right = 0; var guided = 0; var lost = 0; var wrong = 0
        trips.forEach { trip ->
            val r = run(trip)
            if (r.saved == trip.parked) right++
            if (trip.parked) {
                val fix = r.fix
                when {
                    fix == null -> lost++
                    error(fix) <= 300f -> guided++
                    else -> wrong++
                }
            }
        }
        val n = trips.size
        return Score(right * 100 / n, guided * 100 / n, lost * 100 / n, wrong * 100 / n)
    }

    private fun Random.between(a: Double, b: Double) = nextDouble(a, b)

    /** En sortant d'un parking on tourne : l'éloignement réel est plus petit que la marche. */
    private fun walk(r: Random) = r.between(0.4, 1.2)

    private fun awake(r: Random) = List(2) { r.between(0.5, 4.0) }

    /** GPS endormi : de 2 à 40 s selon le ciel visible. */
    private fun asleep(r: Random) = List(2) { r.between(2.0, 40.0) }

    private val scenarios: Map<String, (Random) -> Trip> = linkedMapOf(
        "Rue, GPS deja actif (navigation)" to { r ->
            Trip(awake(r), r.between(1.0, 5.0), r.between(0.0, 20.0), 0.0, walk(r), true)
        },
        "Rue, GPS endormi, vieille position" to { r ->
            val age = r.between(60.0, 1_100.0)
            Trip(asleep(r), age, age * r.between(3.0, 9.0), 0.0, walk(r), true)
        },
        "Rue, GPS endormi, aucune position" to { r ->
            Trip(asleep(r), null, 0.0, 0.0, walk(r), true)
        },
        "Sous-sol, navigation avant l'entree" to { r ->
            Trip(asleep(r), r.between(40.0, 180.0), r.between(30.0, 150.0), r.between(150.0, 600.0), walk(r) / 3, true)
        },
        "Sous-sol, aucune position" to { r ->
            Trip(asleep(r), null, 0.0, r.between(150.0, 600.0), walk(r) / 3, true)
        },
        "Sous-sol, on ne ressort pas (bureau)" to { r ->
            Trip(null, null, 0.0, 0.0, walk(r) / 3, true)
        },
        "Radio qui coupe en roulant" to { r ->
            Trip(asleep(r), null, 0.0, 0.0, r.between(5.0, 25.0), false)
        },
        "Une liaison coupe, bouchon" to { r ->
            Trip(awake(r), 3.0, 5.0, 0.0, r.between(0.0, 1.0), false, stillConnected = true)
        },
        "Reconnexion pendant la recherche" to { r ->
            Trip(asleep(r), null, 0.0, 0.0, r.between(0.0, 1.0), false, reconnectAt = r.between(1.0, 4.4))
        },
    )

    @Test
    fun `avant et apres, 2000 trajets par situation`() {
        val line = "%-38s | %5s %5s %5s %5s | %5s %5s %5s %5s | %5s"
        println(line.format("", "bon", "guide", "rien", "faux", "bon", "guide", "rien", "faux", "sans*"))
        scenarios.forEach { (name, make) ->
            val random = Random(name.hashCode())
            val trips = List(2_000) { make(random).withBackground(random) }
            val a = score(trips, ::before)
            val b = score(trips) { after(it) }
            val c = score(trips) { after(it, foregroundService = false) }
            println(
                line.format(
                    Locale.ROOT, name, a.right, a.guided, a.lost, a.wrong, b.right, b.guided, b.lost, b.wrong, c.guided,
                ),
            )
            assertTrue("$name : la décision ne doit pas régresser", b.right >= a.right)
            assertTrue("$name : le guidage ne doit pas régresser", b.guided >= a.guided)
        }
        println("bon = bonne decision, guide = position a moins de 300 m, rien = aucune position, faux = a plus de 300 m (%)")
        println("sans* = guide, si le telephone refuse le service de 30 s")
    }

    /** Le retour : on marche vers la voiture avec un GPS moyen en ville, sans podomètre. */
    @Test
    fun `retour a pied en ville avec un GPS a 80 m - la distance baisse au lieu de rester figee`() {
        fun walkBack(stepsTracked: Boolean): Pair<Int, Float> {
            val fusion = PositionFusion().apply { this.stepsTracked = stepsTracked }
            val random = Random(7)
            var shown = 0
            var last = 0f
            for (second in 0..700 step 2) {
                val left = 1_000f - second * 1.4f
                val accuracy = if (second == 0) 12f else 80f
                val noise = (random.nextDouble(-1.0, 1.0) * accuracy / sqrt(2.0)).toFloat()
                val (la, ln) = PositionFusion.offset(lat, lng, left + noise, 180f)
                fusion.onFix(PositionFusion.Fix(la, ln, accuracy), second * 1000L)
                val e = fusion.current!!
                last = PositionFusion.distance(e.latitude, e.longitude, lat, lng)
                if (PositionFusion.canGuide(e.accuracy, last)) shown++
            }
            return shown to last
        }
        // Avant : la première position précise bloquait les suivantes.
        assertTrue(walkBack(stepsTracked = true).second > 900f)
        val (shown, last) = walkBack(stepsTracked = false)
        println("retour a pied : ecran utile $shown fois sur 351, distance finale annoncee ${last.toInt()} m")
        assertTrue(last < 100f)
        assertTrue(shown > 250)
    }

    @Test
    fun `position a 100 m pres - utile a 2 km, pas a 50 m`() {
        assertTrue(PositionFusion.canGuide(100f, 2_000f))
        assertTrue(!PositionFusion.canGuide(100f, 50f))
    }
}
