package app.spotmycar.android.ui

import android.Manifest
import android.location.Location
import android.widget.Toast
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.rememberUpdatedState
import app.spotmycar.android.location.ParkingRadar
import kotlinx.coroutines.delay
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.Stroke
import kotlin.math.cos
import androidx.compose.runtime.mutableStateListOf
import org.osmdroid.util.GeoPoint
import app.spotmycar.android.R
import app.spotmycar.android.data.FindSession
import app.spotmycar.android.data.AppSettings
import app.spotmycar.android.data.ParkingSpot
import app.spotmycar.android.location.Barometer
import app.spotmycar.android.location.Guidance
import app.spotmycar.android.location.LocationFetcher
import app.spotmycar.android.location.PositionFusion
import androidx.compose.ui.graphics.Path
import kotlin.math.PI
import androidx.compose.material3.TextButton
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableFloatStateOf
import app.spotmycar.android.location.HeadingFilter
import app.spotmycar.android.location.MotionCheck
import app.spotmycar.android.location.PhonePosture
import app.spotmycar.android.location.DistanceDisplay
import app.spotmycar.android.location.Reliability
import app.spotmycar.android.location.StepCounter
import app.spotmycar.android.ui.theme.Jakarta
import app.spotmycar.android.ui.theme.Smc
import app.spotmycar.android.util.Actions
import app.spotmycar.android.util.SpotText
import java.text.NumberFormat
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

private val DIRECTIONS = listOf(
    R.string.dir_n, R.string.dir_ne, R.string.dir_e, R.string.dir_se,
    R.string.dir_s, R.string.dir_sw, R.string.dir_w, R.string.dir_nw,
)

/** En dessous de cette incertitude, la direction est annoncée comme fiable. */
private const val RELIABLE_METERS = 25f

/** Incertitude ajoutée à chaque mouvement incohérent détecté. */
private const val INCOHERENCE_PENALTY_METERS = 8f

/** Après un changement de prise en main (à plat ↔ debout, rotation), le cap se stabilise. */
private const val ORIENTATION_DOUBT_MILLIS = 2_000L

/** Durée pendant laquelle la direction reste douteuse après un mouvement incohérent. */
private const val MOTION_DOUBT_MILLIS = 15_000L

/**
 * Guidage (prototype v2) : des pas mènent vers la voiture, la distance en gros,
 * et la fiabilité toujours visible. Sans GPS, les repères (niveau, zone, place,
 * photo) prennent le relais. Le baromètre signale un changement d'étage.
 */
@Composable
fun GuideScreen(
    spot: ParkingSpot,
    resumeTick: Int,
    onBack: () -> Unit,
    onOpenPhoto: () -> Unit,
    onArrived: () -> Unit,
) {
    val context = LocalContext.current
    var permissionTick by remember { mutableIntStateOf(0) }
    // « resumeTick » : l'autorisation a pu être accordée dans les paramètres entre-temps.
    val hasPermission = remember(permissionTick, resumeTick) { LocationFetcher.hasForegroundPermission(context) }
    val locationGate = rememberPermissionGate(
        Manifest.permission.ACCESS_FINE_LOCATION,
        Manifest.permission.ACCESS_COARSE_LOCATION,
    ) { permissionTick += 1 }

    // Podomètre : disponible sur ce téléphone, et autorisé (« Activité physique ») ?
    val stepsAvailable = remember { StepCounter.isAvailable(context) }
    var stepPermissionTick by remember { mutableIntStateOf(0) }
    val stepsGranted = remember(stepPermissionTick, resumeTick) { StepCounter.hasPermission(context) }
    val stepGate = rememberPermissionGate(Manifest.permission.ACTIVITY_RECOGNITION) { stepPermissionTick += 1 }

    // Pour l'écran « Trouvée ! » : durée de la recherche et nombre de pas.
    LaunchedEffect(spot.savedAt) { FindSession.start(spot) }
    LaunchedEffect(stepsGranted) {
        if (stepsGranted && stepsAvailable) {
            FindSession.stepsAvailable()
            StepCounter.steps(context).collect { FindSession.addStep() }
        }
    }

    /**
     * Où suis-je ? Une cascade du plus sûr au moins sûr (GPS précis, puis les pas,
     * puis une position approximative) : voir [PositionFusion].
     */
    val settings = remember { AppSettings(context) }
    val fusion = remember { PositionFusion(settings.strideMeters) }
    var estimate by remember { mutableStateOf<PositionFusion.Estimate?>(null) }
    /** Cap filtré (sauts ignorés, rotation limitée, lissé), nord magnétique. */
    var heading by remember { mutableStateOf<Float?>(null) }
    /** Dernière mesure brute : calibration et erreur possible de la boussole. */
    var headingReading by remember { mutableStateOf<Guidance.HeadingReading?>(null) }
    /** Vrai quand les dernières mesures de la boussole sont cohérentes entre elles. */
    var headingStable by remember { mutableStateOf(true) }
    var headingSpread by remember { mutableFloatStateOf(0f) }
    val headingFilter = remember { HeadingFilter() }
    /** L'utilisateur a choisi de continuer sans attendre la calibration. */
    var calibrationSkipped by rememberSaveable { mutableStateOf(false) }
    // Mouvements incohérents : chaque détection élargit l'incertitude et repasse aux repères.
    val motion = remember { MotionCheck() }
    var incoherenceTick by remember { mutableIntStateOf(0) }
    var motionDoubt by remember { mutableStateOf(false) }
    // Changement de prise en main (à plat ↔ debout, rotation de l'écran) : le cap change de référence.
    var orientationTick by remember { mutableIntStateOf(0) }
    var orientationDoubt by remember { mutableStateOf(false) }
    /** Niveaux à monter (positif) ou à descendre (négatif), d'après le baromètre. */
    var levels by remember { mutableIntStateOf(0) }

    LaunchedEffect(hasPermission, spot.hasCoordinates) {
        if (hasPermission && spot.hasCoordinates) {
            // Point de départ immédiat, même déjà sous terre : la dernière position connue,
            // si elle est récente. Le GPS la remplace dès qu'il répond.
            Guidance.lastKnown(context)?.let { last ->
                if (fusion.onLastKnown(Guidance.toFusionFix(last))) estimate = fusion.current
            }
            Guidance.liveLocation(context).collect { location ->
                val strideBefore = fusion.stride
                val before = motion.incoherences
                val headingNorth = heading?.let { it + Guidance.declination(location) }
                val coherent = motion.checkFix(
                    lat = location.latitude,
                    lng = location.longitude,
                    accuracy = if (location.hasAccuracy()) location.accuracy else PositionFusion.MAX_USABLE_METERS,
                    atMillis = location.elapsedRealtimeNanos / 1_000_000L,
                    headingNorth = headingNorth?.takeIf { headingStable },
                )
                if (coherent && fusion.onFix(Guidance.toFusionFix(location))) estimate = fusion.current
                if (motion.incoherences > before) {
                    fusion.widen(INCOHERENCE_PENALTY_METERS)
                    estimate = fusion.current
                    incoherenceTick += 1
                }
                // La longueur du pas a été mesurée dehors : on la garde pour les prochaines fois.
                if (fusion.stride != strideBefore) settings.strideMeters = fusion.stride
            }
        }
    }
    LaunchedEffect(spot.hasCoordinates) {
        if (spot.hasCoordinates) {
            Guidance.heading(context).collect { reading ->
                val previous = headingReading
                if (previous != null &&
                    (previous.posture != reading.posture || previous.screenRotation != reading.screenRotation)
                ) {
                    // Nouveau repère de cap : l'ancien lissage n'a plus de sens (sinon le saut serait rejeté).
                    headingFilter.reset()
                    orientationTick += 1
                }
                val filtered = headingFilter.update(reading.degrees, reading.atMillis)
                headingReading = reading
                heading = filtered.degrees
                headingStable = filtered.stable
                headingSpread = filtered.spreadDegrees
            }
        }
    }
    // Chaque pas avance la position dans la direction où pointe le téléphone.
    LaunchedEffect(stepsGranted, spot.hasCoordinates) {
        if (stepsGranted && spot.hasCoordinates) {
            StepCounter.steps(context).collect {
                motion.onStep()
                val compass = heading ?: return@collect
                val start = estimate
                val north = if (start != null) {
                    compass + Guidance.declination(
                        Location("fusion").apply { latitude = start.latitude; longitude = start.longitude },
                    )
                } else {
                    compass
                }
                // Plus la boussole est douteuse, plus l'incertitude grandit à chaque pas.
                val error = maxOf(headingReading?.errorDegrees ?: 0f, headingSpread)
                if (fusion.onStep(north, error)) estimate = fusion.current
            }
        }
    }
    LaunchedEffect(orientationTick) {
        if (orientationTick > 0) {
            orientationDoubt = true
            delay(ORIENTATION_DOUBT_MILLIS)
            orientationDoubt = false
        }
    }
    LaunchedEffect(incoherenceTick) {
        if (incoherenceTick > 0) {
            motionDoubt = true
            delay(MOTION_DOUBT_MILLIS)
            motionDoubt = false
        }
    }

    // Baromètre : comparaison avec la mesure prise près de la voiture, tant qu'elle est récente
    // (au-delà de quelques heures, la météo fausse la comparaison).
    val carPressure = spot.pressureHpa
    LaunchedEffect(carPressure, spot.savedAt) {
        val recent = System.currentTimeMillis() - spot.savedAt <= Barometer.MAX_COMPARE_AGE_MILLIS
        if (carPressure != null && recent) {
            Barometer.live(context).collect { pressure ->
                val raw = (pressure - carPressure) / Barometer.HPA_PER_LEVEL
                // Marge anti-tremblement : on ne change d'avis que si l'écart est net.
                if (abs(raw - levels) > 0.7f) levels = raw.roundToInt()
            }
        }
    }

    // Calculs : distance, direction, angle des pas.
    val target = remember(spot.latitude, spot.longitude) {
        val lat = spot.latitude
        val lng = spot.longitude
        if (lat != null && lng != null) Location("spot").apply { latitude = lat; longitude = lng } else null
    }
    // Trop vague (plus de 60 m) : on n'annonce ni distance ni direction, les repères guident.
    val position = estimate?.takeIf { it.usable }?.let { e ->
        Location("fusion").apply {
            latitude = e.latitude
            longitude = e.longitude
            accuracy = e.accuracy
        }
    }
    val distance = if (target != null && position != null) position.distanceTo(target) else null
    val bearing = if (target != null && position != null) position.bearingTo(target) else null
    // La boussole n'est crue que calibrée (ou si l'utilisateur a choisi de continuer) et stable.
    val compassCalibrated = headingReading?.calibrated == true
    val faceDown = headingReading?.posture == PhonePosture.Posture.FACE_DOWN
    val headingTrusted = heading != null && headingStable && !faceDown && !orientationDoubt &&
        (compassCalibrated || calibrationSkipped)
    val compass = heading?.takeIf { headingTrusted }

    // Le chemin déjà fait pendant cette recherche (un point tous les 4 m), pour la carte.
    val trail = remember { mutableStateListOf<GeoPoint>() }
    LaunchedEffect(position?.latitude, position?.longitude) {
        val now = position ?: return@LaunchedEffect
        val point = GeoPoint(now.latitude, now.longitude)
        val last = trail.lastOrNull()
        if (last == null || last.distanceToAsDouble(point) >= 4.0) {
            trail.add(point)
            if (trail.size > 300) trail.removeAt(0)
        }
    }
    val arrowAngle = when {
        bearing == null -> null
        compass != null && position != null -> bearing - (compass + Guidance.declination(position))
        else -> bearing
    }
    val arrived = distance != null && position != null && Guidance.isClose(distance, position.accuracy)

    // Fiabilité de la direction : celle de la place enregistrée et celle de la position actuelle.
    val uncertainty = if (position != null) maxOf(spot.accuracyMeters ?: 0f, position.accuracy) else null
    // Direction douteuse : boussole pas crue, ou mouvement incohérent récent. On repasse aux repères.
    val doubtful = !arrived && position != null && (!headingTrusted || motionDoubt)
    val reliable = uncertainty != null &&
        uncertainty <= RELIABLE_METERS &&
        Reliability.grade(spot) == Reliability.Grade.HIGH &&
        !doubtful
    val shownDistance = if (distance != null && position != null) {
        DistanceDisplay.of(distance, uncertainty ?: position.accuracy)
    } else {
        null
    }
    /** Repères en premier : direction douteuse, ou plus de position utilisable (ou jamais eu de GPS). */
    val landmarksFirst = !arrived && (doubtful || position == null)
    val showCalibration = spot.hasCoordinates && !arrived && headingReading != null &&
        !compassCalibrated && !calibrationSkipped

    // Radar de recul : des bips (et petites vibrations) qui accélèrent en s'approchant,
    // un long bip à l'arrivée, et un « tac-tac » quand le téléphone pointe vers la voiture.
    val radar = remember { ParkingRadar(context) }
    DisposableEffect(Unit) { onDispose { radar.release() } }
    var radarSound by remember { mutableStateOf(settings.radarSound) }
    val radarVibration = remember(resumeTick) { settings.radarVibration }
    val radarDistance by rememberUpdatedState(if (arrived) null else distance)
    val radarReliable by rememberUpdatedState(reliable)
    val radarSoundNow by rememberUpdatedState(radarSound)
    val radarVibrationNow by rememberUpdatedState(radarVibration)
    LaunchedEffect(Unit) {
        while (true) {
            val d = radarDistance
            if (d == null || (!radarSoundNow && !radarVibrationNow)) {
                delay(400L)
                continue
            }
            radar.beep(radarSoundNow, radarVibrationNow, radarReliable, close = d <= 10f)
            delay(radar.intervalMillis(d, radarReliable))
        }
    }
    LaunchedEffect(arrowAngle, reliable, arrived) {
        radar.onDirection(
            relativeAngle = if (compass != null && !arrived) arrowAngle else null,
            reliable = reliable,
            vibration = radarVibrationNow,
        )
    }

    // Les pas tournent en douceur, toujours par le plus court chemin.
    val arrow = remember { Animatable(0f) }
    LaunchedEffect(arrowAngle) {
        if (arrowAngle != null) {
            val goal = arrow.value + Guidance.delta(arrow.value, arrowAngle)
            arrow.animateTo(goal, tween(durationMillis = 250))
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(top = 8.dp, bottom = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.action_back),
                    tint = Smc.Text,
                )
            }
            Spacer(Modifier.width(4.dp))
            BarTitle(text = stringResource(R.string.guide_title))
            Spacer(Modifier.weight(1f))
            // Couper / remettre les bips du radar (les vibrations restent).
            IconButton(
                onClick = {
                    radarSound = !radarSound
                    settings.radarSound = radarSound
                },
            ) {
                Icon(
                    painter = painterResource(if (radarSound) R.drawable.ic_volume_on else R.drawable.ic_volume_off),
                    contentDescription = stringResource(if (radarSound) R.string.radar_mute else R.string.radar_unmute),
                    tint = if (radarSound) Smc.Blue else Smc.Dim,
                )
            }
        }

        // Ce qu'on sait de la place, puis la fiabilité (toujours visible pendant le guidage).
        val garage = SpotText.garageLine(context, spot)
        if (garage.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = garage,
                color = Smc.Text,
                fontFamily = Jakarta,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
                modifier = Modifier
                    .softShadow(SmcPillShape, 4.dp)
                    .clip(SmcPillShape)
                    .background(Smc.Surface)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }
        // Pas de messages techniques (recherche, GPS, précision estimée) : seulement une bonne nouvelle.
        if (reliable && !arrived) {
            Spacer(Modifier.height(8.dp))
            Pill(
                text = stringResource(R.string.guide_conf_high),
                background = Smc.SuccessSoft,
                color = Smc.OnSuccessSoft,
                dot = Smc.Success,
            )
        }

        if (levels != 0) {
            Spacer(Modifier.height(14.dp))
            FloorCard(levels = levels, carLevel = spot.level)
        }

        // Avant de suivre la boussole : la faire calibrer si le téléphone la dit imprécise.
        if (showCalibration) {
            Spacer(Modifier.height(12.dp))
            CompassCalibrationCard(onSkip = { calibrationSkipped = true })
        }

        // Direction douteuse ou position inutilisable : les repères visuels (et l'étage, juste au-dessus)
        // passent en premier.
        if (doubtful) {
            Spacer(Modifier.height(10.dp))
            Pill(
                text = stringResource(R.string.guide_direction_doubtful),
                background = Smc.WarnSoft,
                color = Smc.OnWarnSoft,
                dot = Smc.Warn,
            )
        }
        if (landmarksFirst) {
            Spacer(Modifier.height(10.dp))
            LandmarksCard(spot)
        }

        // Les pas vers la voiture (ou les ondes, sans GPS).
        Spacer(Modifier.height(10.dp))
        if (arrived) {
            // Tout près : le GPS ne sait plus dire de quel côté. Le sonar le dit honnêtement,
            // et chaque tour du faisceau fait « ping » (et vibre).
            SonarDisk(onPing = { radar.sonarPing(radarSoundNow, radarVibrationNow) })
        } else if (arrowAngle != null && position != null && target != null) {
            // La carte du trajet : les rues, toi, la voiture et les pas entre les deux.
            RouteMap(
                me = GeoPoint(position.latitude, position.longitude),
                accuracyMeters = position.accuracy,
                car = GeoPoint(target.latitude, target.longitude),
                headingNorth = compass?.let { it + Guidance.declination(position) },
                trail = trail.toList(),
                reliable = reliable,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(330.dp),
            )
            Spacer(Modifier.height(8.dp))
        } else if (arrowAngle != null) {
            FootstepTrail(angle = arrow.value, dimmed = !reliable)
        } else {
            PinRings(inward = true, color = Smc.Violet, modifier = Modifier.size(220.dp)) {
                CarBeacon(color = Smc.Violet)
            }
        }

        if (arrived) {
            Spacer(Modifier.height(10.dp))
            Text(
                text = stringResource(R.string.guide_near_title),
                color = Smc.Text,
                fontFamily = Jakarta,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 34.sp,
                lineHeight = 40.sp,
            )
        } else if (shownDistance != null) {
            // Pas de fausse précision : au mètre, « environ », ou seulement « moins de ».
            Spacer(Modifier.height(4.dp))
            val exact = shownDistance.kind == DistanceDisplay.Kind.EXACT
            Text(
                text = formatDistance(shownDistance),
                color = Smc.Text,
                fontFamily = Jakarta,
                fontWeight = FontWeight.ExtraBold,
                fontSize = if (exact) 44.sp else 34.sp,
                lineHeight = if (exact) 48.sp else 40.sp,
                textAlign = TextAlign.Center,
            )
        }
        Text(
            text = if (doubtful) {
                stringResource(R.string.guide_follow_landmarks)
            } else {
                guideStatus(spot, hasPermission, position, bearing, arrived, compass != null)
            },
            color = Smc.Muted,
            fontSize = 16.sp,
            textAlign = TextAlign.Center,
        )

        if (spot.hasCoordinates && !hasPermission) {
            Spacer(Modifier.height(14.dp))
            GhostButton(
                text = stringResource(R.string.guide_allow_location),
                onClick = locationGate.request,
                textColor = Smc.Blue,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        if (spot.hasCoordinates && hasPermission && stepsAvailable && !stepsGranted) {
            Spacer(Modifier.height(14.dp))
            GhostButton(
                text = stringResource(R.string.guide_allow_steps),
                onClick = stepGate.request,
                textColor = Smc.Blue,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        // Les repères, du plus général au plus précis (remontés plus haut quand la direction est douteuse).
        if (!landmarksFirst) {
            Spacer(Modifier.height(18.dp))
            LandmarksCard(spot)
        }

        // Les actions, empilées : la plus utile en premier.
        Spacer(Modifier.height(20.dp))
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (arrived) {
                PrimaryButton(text = stringResource(R.string.guide_found_button), onClick = onArrived)
            } else if (spot.hasCoordinates) {
                PrimaryButton(
                    text = stringResource(R.string.guide_maps),
                    onClick = {
                        if (!Actions.navigateTo(context, spot)) {
                            Toast.makeText(context, R.string.error_no_maps, Toast.LENGTH_LONG).show()
                        }
                    },
                    icon = painterResource(R.drawable.ic_navigation),
                )
            }
            if (spot.photoPath != null) {
                GhostButton(
                    text = stringResource(R.string.guide_photo),
                    onClick = onOpenPhoto,
                    icon = painterResource(R.drawable.ic_camera),
                    textColor = Smc.Text,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (!arrived) {
                if (spot.hasCoordinates) {
                    GhostButton(
                        text = stringResource(R.string.guide_arrived_button),
                        onClick = onArrived,
                        textColor = Smc.Blue,
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    PrimaryButton(text = stringResource(R.string.guide_arrived_button), onClick = onArrived)
                }
            }
        }
    }
}

/** Couleur du faisceau du sonar. */
private val SONAR = Color(0xFF7DD3FC)

/** Durée d'un tour du faisceau (et donc entre deux « ping »). */
private const val SONAR_TURN_MS = 2_400

/**
 * Le sonar « tout près » : un disque bleu nuit, un faisceau qui tourne, une onde qui part
 * du centre et la voiture qui s'illumine. [onPing] est appelé au début de chaque tour,
 * en même temps que l'onde : le son et l'image restent synchronisés.
 */
@Composable
private fun SonarDisk(onPing: () -> Unit) {
    val currentOnPing by rememberUpdatedState(onPing)
    val turn = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        while (true) {
            currentOnPing()
            turn.snapTo(0f)
            turn.animateTo(1f, tween(durationMillis = SONAR_TURN_MS, easing = LinearEasing))
        }
    }
    val progress = turn.value
    Box(
        modifier = Modifier
            .padding(vertical = 6.dp)
            .size(250.dp)
            .shadow(24.dp, CircleShape, clip = false, ambientColor = Smc.Blue, spotColor = Smc.Blue),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val r = size.minDimension / 2f
            val c = center
            // Le fond.
            drawCircle(
                brush = Brush.radialGradient(listOf(Color(0xFF1E40AF), Color(0xFF0B1739)), center = c, radius = r),
                radius = r,
            )
            // La grille : trois cercles et une croix, très discrets.
            listOf(0.34f, 0.67f, 0.98f).forEach { f ->
                drawCircle(color = Color.White.copy(alpha = 0.12f), radius = r * f, style = Stroke(1.dp.toPx()))
            }
            drawLine(Color.White.copy(alpha = 0.07f), Offset(c.x - r, c.y), Offset(c.x + r, c.y), 1.dp.toPx())
            drawLine(Color.White.copy(alpha = 0.07f), Offset(c.x, c.y - r), Offset(c.x, c.y + r), 1.dp.toPx())

            // Le faisceau : une traînée qui s'efface derrière la ligne.
            val head = progress * 360f - 90f
            val trail = 30
            for (k in 0 until trail) {
                drawArc(
                    color = SONAR.copy(alpha = 0.32f * (1f - k / trail.toFloat())),
                    startAngle = head - (k + 1) * 2f,
                    sweepAngle = 2.2f,
                    useCenter = true,
                    topLeft = Offset(c.x - r, c.y - r),
                    size = Size(r * 2f, r * 2f),
                )
            }
            val rad = Math.toRadians(head.toDouble())
            drawLine(
                color = SONAR.copy(alpha = 0.9f),
                start = c,
                end = Offset(c.x + r * cos(rad).toFloat(), c.y + r * sin(rad).toFloat()),
                strokeWidth = 2.dp.toPx(),
            )

            // L'onde du « ping », qui part du centre.
            drawCircle(
                color = SONAR.copy(alpha = 0.55f * (1f - progress)),
                radius = r * progress,
                style = Stroke(2.dp.toPx()),
            )

            // La voiture s'illumine au moment du ping, puis reste doucement éclairée.
            val glow = 0.18f + 0.6f * (1f - progress) * (1f - progress)
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(SONAR.copy(alpha = glow), Color.Transparent),
                    center = c,
                    radius = r * 0.42f,
                ),
                radius = r * 0.42f,
            )
        }
        Icon(
            painter = painterResource(R.drawable.ic_car),
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(58.dp),
        )
    }
}

/** La voiture seule, au centre du guidage (la spirale a été retirée à cette étape). */
@Composable
private fun CarBeacon(color: Color, modifier: Modifier = Modifier, iconRotation: Float = 0f) {
    Box(modifier = modifier.size(96.dp), contentAlignment = Alignment.Center) {
        Icon(
            painter = painterResource(R.drawable.ic_car),
            contentDescription = null,
            tint = color,
            modifier = Modifier
                .size(56.dp)
                .rotate(iconRotation),
        )
    }
}

/**
 * Des empreintes de pas qui partent de vous (en bas) vers la voiture (en haut).
 * L'ensemble tourne de [angle] degrés : 0 = la voiture est droit devant.
 */
@Composable
private fun FootstepTrail(angle: Float, dimmed: Boolean) {
    val transition = rememberInfiniteTransition(label = "steps")
    val wave by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1.35f,
        animationSpec = infiniteRepeatable(tween(durationMillis = 2000, easing = LinearEasing), RepeatMode.Restart),
        label = "steps-wave",
    )
    Box(
        modifier = Modifier
            .size(310.dp)
            .rotate(angle),
        contentAlignment = Alignment.TopCenter,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val count = 8
            val startY = size.height * 0.95f
            val endY = size.height * 0.40f
            for (i in 0 until count) {
                val t = i / (count - 1f)
                val side = if (i % 2 == 0) -1f else 1f
                val footScale = 1.5f + (0.65f - 1.5f) * t
                var opacity = if (t <= wave) maxOf(0.2f, 1f - (wave - t) * 1.3f) else 0.12f
                if (dimmed) opacity *= if (t > 0.55f) 0.45f else 0.8f
                val color = when {
                    t < 0.34f -> Color(0xFF1F5FFF)
                    t < 0.67f -> Color(0xFF4F7BFF)
                    else -> Color(0xFF9AA9FF)
                }
                drawFoot(
                    x = size.width / 2f + side * 12.dp.toPx() * footScale,
                    y = startY + (endY - startY) * t,
                    footScale = footScale,
                    tilt = side * 9f,
                    color = color.copy(alpha = opacity.coerceIn(0f, 1f)),
                )
            }
        }
        // L'icône reste droite, même quand l'ensemble tourne.
        CarBeacon(color = Smc.Blue, iconRotation = -angle, modifier = Modifier.offset(y = 6.dp))
    }
}

/** Une empreinte : un ovale (la plante) et un rond (le talon), dessinés. */
private fun DrawScope.drawFoot(x: Float, y: Float, footScale: Float, tilt: Float, color: Color) {
    val soleWidth = 13.dp.toPx() * footScale
    val soleHeight = 20.dp.toPx() * footScale
    val heel = 5.dp.toPx() * footScale
    val gap = 2.dp.toPx() * footScale
    withTransform({ rotate(degrees = tilt, pivot = Offset(x, y)) }) {
        drawOval(
            color = color,
            topLeft = Offset(x - soleWidth / 2f, y - soleHeight / 2f),
            size = Size(soleWidth, soleHeight),
        )
        drawCircle(color = color, radius = heel, center = Offset(x, y + soleHeight / 2f + gap + heel))
    }
}

/** « Montez de 2 niveaux » : l'écart d'étage estimé par le baromètre. */
@Composable
private fun FloorCard(levels: Int, carLevel: String) {
    val up = levels > 0
    val transition = rememberInfiniteTransition(label = "floor")
    val bob by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * Math.PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(durationMillis = 1760, easing = LinearEasing), RepeatMode.Restart),
        label = "floor-bob",
    )
    val carNumber = carLevel.trim().toIntOrNull()
    SmcCard(modifier = Modifier.fillMaxWidth(), padding = 0.dp) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(Smc.BlueSoft),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_arrow_up),
                        contentDescription = null,
                        tint = Smc.Blue,
                        modifier = Modifier
                            .size(32.dp)
                            .offset(y = (sin(bob) * 3f).dp)
                            .rotate(if (up) 0f else 180f),
                    )
                }
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(if (up) R.string.guide_up else R.string.guide_down, abs(levels)),
                        color = Smc.Text,
                        fontFamily = Jakarta,
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp,
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            painter = painterResource(R.drawable.ic_height),
                            contentDescription = null,
                            tint = Smc.Dim,
                            modifier = Modifier.size(15.dp),
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(text = stringResource(R.string.guide_floor_source), color = Smc.Dim, fontSize = 12.sp)
                    }
                }
            }
            if (carNumber != null) {
                Spacer(Modifier.height(10.dp))
                FloorLine(
                    label = stringResource(R.string.guide_floor_now),
                    value = (carNumber - levels).toString(),
                    color = Smc.Muted,
                )
                HorizontalDivider(color = Smc.Border)
                FloorLine(label = stringResource(R.string.guide_floor_car), value = carNumber.toString(), color = Smc.Blue)
            }
        }
    }
}

@Composable
private fun FloorLine(label: String, value: String, color: Color) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_parking),
            contentDescription = null,
            tint = color,
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(12.dp))
        Text(text = label, color = Smc.Text, fontSize = 14.sp, modifier = Modifier.weight(1f))
        Text(text = value, color = color, fontFamily = Jakarta, fontWeight = FontWeight.Bold, fontSize = 17.sp)
    }
}

@Composable
private fun StepLine(text: String, lit: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Dot(color = if (lit) Smc.Blue else Smc.BorderStrong)
        Spacer(Modifier.width(12.dp))
        Text(text = text, color = if (lit) Smc.Text else Smc.Muted, fontSize = 15.sp)
    }
}

@Composable
private fun guideSteps(spot: ParkingSpot): List<String> = buildList {
    if (spot.level.isNotBlank()) add(stringResource(R.string.guide_step_level, spot.level))
    if (spot.zone.isNotBlank()) add(stringResource(R.string.guide_step_zone, spot.zone))
    if (spot.place.isNotBlank()) add(stringResource(R.string.guide_step_place, spot.place))
    if (spot.note.isNotBlank()) add(stringResource(R.string.guide_step_note, spot.note))
}

@Composable
private fun guideStatus(
    spot: ParkingSpot,
    hasPermission: Boolean,
    position: Location?,
    bearing: Float?,
    arrived: Boolean,
    hasCompass: Boolean,
): String = when {
    !spot.hasCoordinates -> stringResource(R.string.guide_follow_landmarks)
    !hasPermission -> stringResource(R.string.guide_need_location)
    position == null || bearing == null -> stringResource(R.string.guide_follow_landmarks)
    arrived -> stringResource(R.string.guide_look_around)
    hasCompass -> stringResource(R.string.guide_follow_steps)
    else -> stringResource(R.string.guide_direction_no_compass, stringResource(DIRECTIONS[Guidance.octant(bearing)]))
}

/** « 38 m », « environ 50 m », « moins de 100 m » ou « 1,2 km ». */
@Composable
private fun formatDistance(shown: DistanceDisplay.Shown): String {
    val m = shown.meters
    if (shown.kind == DistanceDisplay.Kind.EXACT && m >= 1000) {
        val format = NumberFormat.getNumberInstance().apply { maximumFractionDigits = 1 }
        return stringResource(R.string.distance_km, format.format(m / 1000f))
    }
    return when (shown.kind) {
        DistanceDisplay.Kind.EXACT -> stringResource(R.string.distance_m, m)
        DistanceDisplay.Kind.ABOUT -> stringResource(R.string.distance_about, m)
        DistanceDisplay.Kind.LESS_THAN -> stringResource(R.string.distance_less_than, m)
    }
}

/** Les repères enregistrés (niveau, zone, place, note), du plus général au plus précis. */
@Composable
private fun LandmarksCard(spot: ParkingSpot) {
    SmcCard(modifier = Modifier.fillMaxWidth(), padding = 0.dp) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            val steps = guideSteps(spot)
            if (steps.isEmpty()) {
                StepLine(text = stringResource(R.string.guide_no_landmarks), lit = false)
            } else {
                steps.forEach { StepLine(text = it, lit = true) }
            }
        }
    }
}

/**
 * « Calibrez la boussole » : un 8 animé à reproduire avec le téléphone.
 * Disparaît tout seul dès qu'Android annonce la boussole calibrée.
 */
@Composable
private fun CompassCalibrationCard(onSkip: () -> Unit) {
    val transition = rememberInfiniteTransition(label = "calibration")
    val t by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(durationMillis = 2_400, easing = LinearEasing)),
        label = "eight",
    )
    SmcCard(modifier = Modifier.fillMaxWidth()) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Canvas(modifier = Modifier.size(width = 84.dp, height = 56.dp)) {
                    // Lemniscate de Bernoulli : le « 8 » couché.
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    val a = size.width / 2.3f
                    fun point(u: Float): Offset {
                        val angle = u * 2f * PI.toFloat()
                        val d = 1f + sin(angle) * sin(angle)
                        return Offset(cx + a * cos(angle) / d, cy + a * sin(angle) * cos(angle) / d)
                    }
                    val path = Path().apply {
                        val first = point(0f)
                        moveTo(first.x, first.y)
                        for (i in 1..60) {
                            val p = point(i / 60f)
                            lineTo(p.x, p.y)
                        }
                        close()
                    }
                    drawPath(path, color = Smc.BorderStrong, style = Stroke(width = 3.dp.toPx()))
                    drawCircle(color = Smc.Blue, radius = 6.dp.toPx(), center = point(t))
                }
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.guide_calibrate_title),
                        color = Smc.Text,
                        fontFamily = Jakarta,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(text = stringResource(R.string.guide_calibrate_body), color = Smc.Muted, fontSize = 14.sp)
                }
            }
            TextButton(onClick = onSkip, modifier = Modifier.align(Alignment.End)) {
                Text(
                    text = stringResource(R.string.guide_calibrate_skip),
                    color = Smc.Blue,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp,
                )
            }
        }
    }
}
