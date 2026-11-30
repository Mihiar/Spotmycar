package app.spotmycar.android.ui

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.spotmycar.android.R
import app.spotmycar.android.bluetooth.BluetoothHelper
import app.spotmycar.android.data.LocationSource
import app.spotmycar.android.data.ParkingSpot
import app.spotmycar.android.location.LocationFetcher
import app.spotmycar.android.location.Reliability
import app.spotmycar.android.ui.theme.Jakarta
import app.spotmycar.android.ui.theme.Smc
import app.spotmycar.android.util.SpotText
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import app.spotmycar.android.location.DeviceCheck
import app.spotmycar.android.util.Actions
import com.google.android.gms.common.api.ResolvableApiException
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.LocationSettingsRequest
import com.google.android.gms.location.Priority
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/*
 * Le parcours « Park my car » du prototype v2 :
 * Détection automatique → Voiture localisée (ou Mode de secours) → Voiture enregistrée.
 * Automatique par défaut : aucune saisie. Le mode de secours ne s'affiche que si
 * la fiabilité est trop basse, et ne demande qu'un seul geste.
 */

/** Écran de lancement : la spirale tourne, le nom, la phrase d'accroche. */
@Composable
fun SplashScreen() {
    val transition = rememberInfiniteTransition(label = "splash")
    val angle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(durationMillis = 10_800, easing = LinearEasing), RepeatMode.Restart),
        label = "splash-spin",
    )
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color.White, Color(0xFFEAF1FF), Color(0xFFCFE0FF)))),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Spiral(
            color = Smc.Blue,
            strokeFraction = 0.055f,
            modifier = Modifier
                .size(120.dp)
                .rotate(angle),
        )
        Spacer(Modifier.height(22.dp))
        Wordmark(size = 30.sp)
        Spacer(Modifier.height(10.dp))
        Text(
            text = stringResource(R.string.splash_tagline),
            color = Smc.Dim,
            fontFamily = Jakarta,
            fontSize = 15.sp,
            lineHeight = 22.sp,
            textAlign = TextAlign.Center,
        )
    }
}

/** Les ondes autour de la voiture, avec le titre et le sous-titre au-dessus. */
@Composable
fun RingsHeader(title: String, subtitle: String, color: Color, inward: Boolean) {
    Text(
        text = title,
        color = Smc.Text,
        fontFamily = Jakarta,
        fontWeight = FontWeight.Bold,
        fontSize = 21.sp,
        lineHeight = 27.sp,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth(),
    )
    Spacer(Modifier.height(6.dp))
    Text(
        text = subtitle,
        color = Smc.Dim,
        fontSize = 14.sp,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth(),
    )
    Spacer(Modifier.height(10.dp))
    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        PinRings(inward = inward, color = color, modifier = Modifier.size(220.dp)) {
            CoreSpiral(color = color, converge = inward)
        }
    }
}

/**
 * La spirale au centre (prototype v2) : légère, 1,8 tour. À la détection elle tourne ;
 * à la recherche elle tourne à l'envers et se resserre vers la voiture.
 */
@Composable
private fun CoreSpiral(color: Color, converge: Boolean) {
    val transition = rememberInfiniteTransition(label = "core")
    val spin by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(durationMillis = 10_800, easing = LinearEasing), RepeatMode.Restart),
        label = "core-spin",
    )
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(durationMillis = 2_200, easing = LinearEasing), RepeatMode.Restart),
        label = "core-phase",
    )
    Box(modifier = Modifier.size(132.dp), contentAlignment = Alignment.Center) {
        Spiral(
            color = color,
            modifier = Modifier
                .fillMaxSize()
                .rotate(if (converge) -spin else spin)
                .scale(if (converge) 1f - 0.55f * phase else 1f)
                .alpha(if (converge) 0.25f + 0.55f * (1f - phase) else 0.55f),
            strokeFraction = 0.02f,
            turns = 1.8f,
            innerRadius = 6f,
            outerRadius = 44f,
        )
        Icon(
            painter = painterResource(R.drawable.ic_car),
            contentDescription = null,
            tint = color,
            modifier = Modifier.size(40.dp),
        )
    }
}

/**
 * « Détection automatique… » : on montre ce que le téléphone capte vraiment
 * (GPS, Bluetooth de la voiture, baromètre).
 *
 * Avant tout, on vérifie que le GPS est autorisé ET allumé. Sinon on propose de
 * l'activer, et on ne passe PAS au mode de secours (photo) tant que l'utilisateur
 * n'a pas activé le GPS ou choisi « Continuer sans GPS ».
 */
@Composable
fun DetectScreen(
    spot: ParkingSpot,
    locating: Boolean,
    measuringPressure: Boolean,
    resumeTick: Int,
    onLocationReady: () -> Unit,
    onFinished: () -> Unit,
) {
    val context = LocalContext.current
    /** Incrémenté au retour d'une fenêtre système (activer le GPS, le Bluetooth…). */
    var recheck by remember { mutableIntStateOf(0) }
    val autoSaveReady = remember(resumeTick, recheck) { BluetoothHelper.isAutoSaveReady(context) }
    val bluetoothOn = remember(resumeTick, recheck) { DeviceCheck.isBluetoothOn(context) }
    val hasPermission = remember(resumeTick, recheck) { LocationFetcher.hasForegroundPermission(context) }
    val locationOn = remember(resumeTick, recheck) { DeviceCheck.isLocationOn(context) }
    var skippedGps by rememberSaveable { mutableStateOf(false) }
    val currentOnFinished by rememberUpdatedState(onFinished)
    val currentOnLocationReady by rememberUpdatedState(onLocationReady)

    val gpsUsable = hasPermission && locationOn
    /** Le GPS manque et l'utilisateur n'a pas encore choisi : on attend. */
    val gpsBlocked = !gpsUsable && !skippedGps

    // Le GPS vient d'être autorisé ou allumé : on lance la recherche.
    LaunchedEffect(gpsUsable) {
        if (gpsUsable) currentOnLocationReady()
    }

    val done = !locating && !measuringPressure && !gpsBlocked
    LaunchedEffect(done) {
        if (done) {
            // On laisse le temps de lire le résultat avant de changer d'écran.
            delay(1_600L)
            currentOnFinished()
        }
    }

    // Les fenêtres système pour allumer le GPS et le Bluetooth.
    val locationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult(),
    ) { recheck++ }
    val bluetoothLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { recheck++ }
    val permissionGate = rememberPermissionGate(
        Manifest.permission.ACCESS_FINE_LOCATION,
        Manifest.permission.ACCESS_COARSE_LOCATION,
    ) { recheck++ }

    val askLocationOn: () -> Unit = {
        val request = LocationSettingsRequest.Builder()
            .addLocationRequest(LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 1_000L).build())
            .setAlwaysShow(true)
            .build()
        LocationServices.getSettingsClient(context)
            .checkLocationSettings(request)
            .addOnSuccessListener { recheck++ }
            .addOnFailureListener { error ->
                // La petite fenêtre « Activer la localisation ? » de Google, en un geste.
                val opened = error is ResolvableApiException && try {
                    locationLauncher.launch(IntentSenderRequest.Builder(error.resolution).build())
                    true
                } catch (e: Exception) {
                    false
                }
                if (!opened) Actions.openLocationSettings(context)
            }
    }

    @SuppressLint("MissingPermission")
    fun askBluetoothOn() {
        val opened = BluetoothHelper.hasConnectPermission(context) && try {
            bluetoothLauncher.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
            true
        } catch (e: Exception) {
            false
        }
        if (!opened) Actions.openBluetoothSettings(context)
    }

    val accuracy = spot.accuracyMeters
    val gpsState: SignalState
    val gpsDetail: String
    when {
        locating && !spot.hasCoordinates -> {
            gpsState = SignalState.PENDING
            gpsDetail = stringResource(R.string.gps_short_searching)
        }
        spot.hasCoordinates && spot.source == LocationSource.LAST_KNOWN -> {
            gpsState = SignalState.WARN
            gpsDetail = stringResource(R.string.signal_gps_entrance)
        }
        spot.hasCoordinates -> {
            gpsState = SignalState.OK
            gpsDetail = stringResource(R.string.signal_gps_ok, (accuracy ?: 0f).roundToInt())
        }
        !hasPermission -> {
            gpsState = SignalState.WARN
            gpsDetail = stringResource(R.string.signal_gps_denied)
        }
        !locationOn -> {
            gpsState = SignalState.WARN
            gpsDetail = stringResource(R.string.signal_gps_off)
        }
        else -> {
            gpsState = SignalState.WARN
            gpsDetail = stringResource(R.string.signal_gps_none)
        }
    }

    // Bluetooth : utile seulement si l'enregistrement automatique est configuré.
    val btNeedsTurningOn = autoSaveReady && !bluetoothOn
    val btState = when {
        btNeedsTurningOn -> SignalState.WARN
        autoSaveReady -> SignalState.OK
        else -> SignalState.NA
    }
    val btDetail = stringResource(
        when {
            btNeedsTurningOn -> R.string.signal_bt_disabled
            autoSaveReady -> R.string.signal_bt_ready
            else -> R.string.signal_bt_off
        },
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(top = 44.dp, bottom = 24.dp),
    ) {
        RingsHeader(
            title = stringResource(R.string.detect_title),
            subtitle = stringResource(R.string.detect_sub),
            color = Smc.Blue,
            inward = false,
        )
        Spacer(Modifier.height(10.dp))

        if (gpsBlocked) {
            SmcCard(modifier = Modifier.fillMaxWidth()) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = stringResource(
                            if (!hasPermission) R.string.signal_gps_denied else R.string.check_gps_off_title,
                        ),
                        color = Smc.Text,
                        fontFamily = Jakarta,
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = stringResource(
                            if (!hasPermission) R.string.check_perm_body else R.string.check_gps_off_body,
                        ),
                        color = Smc.Muted,
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(14.dp))
                    PrimaryButton(
                        text = stringResource(
                            when {
                                !hasPermission && permissionGate.blocked -> R.string.action_open_settings
                                !hasPermission -> R.string.check_perm_action
                                else -> R.string.check_gps_off_action
                            },
                        ),
                        icon = rememberVectorPainter(Icons.Filled.LocationOn),
                        onClick = { if (!hasPermission) permissionGate.request() else askLocationOn() },
                    )
                    TextButton(onClick = { skippedGps = true }) {
                        Text(text = stringResource(R.string.check_skip_gps), color = Smc.Dim, fontSize = 14.sp)
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
        }

        SmcCard(modifier = Modifier.fillMaxWidth(), padding = 0.dp) {
            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)) {
                SignalRow(
                    icon = rememberVectorPainter(Icons.Filled.LocationOn),
                    label = stringResource(R.string.signal_gps),
                    detail = gpsDetail,
                    state = gpsState,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(modifier = Modifier.weight(1f)) {
                        SignalRow(
                            icon = painterResource(R.drawable.ic_bluetooth),
                            label = stringResource(R.string.signal_bt),
                            detail = btDetail,
                            state = btState,
                        )
                    }
                    if (btNeedsTurningOn) {
                        TextButton(onClick = { askBluetoothOn() }) {
                            Text(
                                text = stringResource(R.string.check_bt_action),
                                color = Smc.Blue,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
                SignalRow(
                    icon = painterResource(R.drawable.ic_height),
                    label = stringResource(R.string.signal_baro),
                    detail = stringResource(
                        when {
                            measuringPressure -> R.string.signal_checking
                            spot.pressureHpa != null -> R.string.signal_baro_ok
                            else -> R.string.signal_baro_none
                        },
                    ),
                    state = when {
                        measuringPressure -> SignalState.PENDING
                        spot.pressureHpa != null -> SignalState.OK
                        else -> SignalState.NA
                    },
                )
            }
        }
    }
}

/** « Voiture localisée automatiquement » : la fiabilité, et rien à saisir. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LocatedScreen(spot: ParkingSpot, onConfirm: () -> Unit, onCorrect: () -> Unit) {
    val context = LocalContext.current
    val accuracy = spot.accuracyMeters
    val chips = buildList {
        if (spot.placeName.isNotBlank()) add(spot.placeName)
        if (spot.hasCoordinates && accuracy != null) add(stringResource(R.string.located_gps_chip, accuracy.roundToInt()))
        if (spot.level.isNotBlank()) add(stringResource(R.string.garage_level, spot.level))
        if (spot.zone.isNotBlank()) add(stringResource(R.string.garage_zone, spot.zone))
        add(stringResource(R.string.saved_at, SpotText.clock(context, spot.savedAt)))
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(top = 56.dp, bottom = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        PopBadge(
            icon = rememberVectorPainter(Icons.Filled.Place),
            size = 72.dp,
            brush = SolidColor(Smc.BlueSoft),
            tint = Smc.Blue,
        )
        Spacer(Modifier.height(18.dp))
        PopBadge(
            icon = rememberVectorPainter(Icons.Filled.Check),
            size = 34.dp,
            brush = SolidColor(Smc.Blue),
            tint = Color.White,
        )
        Spacer(Modifier.height(10.dp))
        Text(
            text = stringResource(R.string.located_title),
            color = Smc.Text,
            fontFamily = Jakarta,
            fontWeight = FontWeight.Bold,
            fontSize = 20.sp,
            lineHeight = 26.sp,
            textAlign = TextAlign.Center,
        )

        Spacer(Modifier.height(18.dp))
        SmcCard(modifier = Modifier.fillMaxWidth(), padding = 0.dp) {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                ReliabilityBar(score = Reliability.score(spot))
                Spacer(Modifier.height(10.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    chips.forEach { chip ->
                        Text(
                            text = chip,
                            color = Color(0xFF1D4ED8),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .clip(SmcPillShape)
                                .background(Smc.SurfaceHigh)
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(28.dp))
        PrimaryButton(text = stringResource(R.string.located_ok), onClick = onConfirm)
        TextButton(onClick = onCorrect, modifier = Modifier.padding(top = 4.dp)) {
            Text(
                text = stringResource(R.string.located_fix),
                color = Smc.Blue,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

/** « Position incertaine » : le mode de secours, un seul geste. */
@Composable
fun FallbackScreen(onConfirmLevel: () -> Unit, onTakePhoto: () -> Unit, onSkip: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(top = 64.dp, bottom = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        PopBadge(
            icon = rememberVectorPainter(Icons.Filled.Search),
            size = 72.dp,
            brush = SolidColor(Smc.WarnSoft),
            tint = Smc.Warn,
        )
        Spacer(Modifier.height(18.dp))
        Text(
            text = stringResource(R.string.fallback_title),
            color = Smc.Text,
            fontFamily = Jakarta,
            fontWeight = FontWeight.Bold,
            fontSize = 21.sp,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.fallback_body),
            color = Smc.Muted,
            fontSize = 14.sp,
            lineHeight = 21.sp,
            textAlign = TextAlign.Center,
        )

        Spacer(Modifier.height(20.dp))
        HelpOption(
            icon = painterResource(R.drawable.ic_layers),
            label = stringResource(R.string.fallback_level),
            detail = stringResource(R.string.fallback_level_sub),
            recommended = true,
            onClick = onConfirmLevel,
        )
        Spacer(Modifier.height(10.dp))
        HelpOption(
            icon = painterResource(R.drawable.ic_camera),
            label = stringResource(R.string.fallback_photo),
            detail = stringResource(R.string.fallback_photo_sub),
            recommended = false,
            onClick = onTakePhoto,
        )

        Spacer(Modifier.height(14.dp))
        TextButton(onClick = onSkip) {
            Text(text = stringResource(R.string.fallback_skip), color = Smc.Dim, fontSize = 14.sp)
        }
    }
}

@Composable
private fun HelpOption(icon: Painter, label: String, detail: String, recommended: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .softShadow(shape, if (recommended) 8.dp else 4.dp)
            .clip(shape)
            .background(Smc.Surface)
            .border(BorderStroke(2.dp, if (recommended) Smc.Blue else Color.Transparent), shape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconTile(icon = icon, size = 42.dp)
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(text = label, color = Smc.Text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Text(text = detail, color = Smc.Dim, fontSize = 12.sp)
        }
        if (recommended) {
            Spacer(Modifier.width(8.dp))
            Pill(text = stringResource(R.string.fallback_quick), background = Smc.Blue, color = Color.White)
        }
    }
}

/** « Votre voiture est enregistrée ! » : le récapitulatif et les sources utilisées. */
@Composable
fun SavedScreen(spot: ParkingSpot, onDone: () -> Unit) {
    val context = LocalContext.current
    val sources = buildList {
        if (spot.hasCoordinates) add(stringResource(R.string.signal_gps))
        if (spot.auto) add(stringResource(R.string.source_bt))
        if (spot.pressureHpa != null) add(stringResource(R.string.signal_baro))
        if (spot.hasGarageInfo) add(stringResource(R.string.source_you))
        if (spot.photoPath != null) add(stringResource(R.string.source_photo))
        if (isEmpty()) add(stringResource(R.string.source_time))
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(top = 72.dp, bottom = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        PopBadge(
            icon = rememberVectorPainter(Icons.Filled.Check),
            size = 84.dp,
            brush = Smc.BlueGradient,
            tint = Color.White,
            glow = Smc.Blue,
        )
        Spacer(Modifier.height(22.dp))
        Text(
            text = stringResource(R.string.saved_title),
            color = Smc.Text,
            fontFamily = Jakarta,
            fontWeight = FontWeight.Bold,
            fontSize = 21.sp,
            lineHeight = 28.sp,
            textAlign = TextAlign.Center,
        )

        Spacer(Modifier.height(22.dp))
        SmcCard(modifier = Modifier.fillMaxWidth(), padding = 0.dp) {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                SummaryRow(
                    icon = painterResource(R.drawable.ic_parking),
                    text = spot.placeName.ifBlank {
                        stringResource(R.string.saved_at, SpotText.clock(context, spot.savedAt))
                    },
                )
                if (spot.level.isNotBlank()) {
                    SummaryRow(
                        icon = painterResource(R.drawable.ic_layers),
                        text = stringResource(R.string.garage_level, spot.level),
                    )
                }
                if (spot.zone.isNotBlank()) {
                    SummaryRow(
                        icon = rememberVectorPainter(Icons.Filled.LocationOn),
                        text = stringResource(R.string.garage_zone, spot.zone),
                    )
                }
                SummaryRow(
                    icon = painterResource(R.drawable.ic_car),
                    text = if (spot.place.isNotBlank()) {
                        stringResource(R.string.garage_place, spot.place)
                    } else {
                        stringResource(R.string.saved_no_place)
                    },
                )
            }
        }

        Spacer(Modifier.height(14.dp))
        Text(
            text = stringResource(R.string.saved_sources, sources.joinToString(" · ")),
            color = Smc.Dim,
            fontSize = 12.sp,
            textAlign = TextAlign.Center,
        )

        Spacer(Modifier.height(28.dp))
        PrimaryButton(text = stringResource(R.string.action_done), onClick = onDone)
    }
}
