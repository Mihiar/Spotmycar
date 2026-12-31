package app.spotmycar.android.ui

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.painter.Painter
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
import androidx.compose.animation.core.Animatable
import androidx.compose.ui.graphics.graphicsLayer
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

/** Écran de lancement : la voiture seule, le nom, le slogan. Une apparition courte, puis plus rien ne bouge. */
@Composable
fun SplashScreen() {
    val shown = remember { Animatable(0f) }
    LaunchedEffect(Unit) { shown.animateTo(1f, tween(durationMillis = 450)) }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = shown.value },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        BrandMark(width = 148.dp)
        Spacer(Modifier.height(18.dp))
        Wordmark(size = 34.sp, onNight = true)
        Spacer(Modifier.height(6.dp))
        Slogan()
    }
}

/** La voiture et ses ondes, avec le titre et le sous-titre au-dessus (sur fond bleu nuit). */
@Composable
fun RingsHeader(title: String, subtitle: String, animate: Boolean) {
    Text(
        text = title,
        color = Smc.OnNight,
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
        color = Smc.OnNightSoft,
        fontSize = 14.sp,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth(),
    )
    Spacer(Modifier.height(10.dp))
    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        PinRings(inward = false, color = Smc.Gold, animate = animate, modifier = Modifier.size(200.dp)) {
            Icon(
                painter = painterResource(R.drawable.ic_car),
                contentDescription = null,
                tint = Smc.OnNight,
                modifier = Modifier.size(52.dp),
            )
        }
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
            animate = !done,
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
                        icon = painterResource(R.drawable.ic_pin),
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
                    icon = painterResource(R.drawable.ic_pin),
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
            icon = painterResource(R.drawable.ic_pin),
            size = 72.dp,
            brush = SolidColor(Smc.BlueSoft),
            tint = Smc.Blue,
        )
        Spacer(Modifier.height(18.dp))
        PopBadge(
            icon = painterResource(R.drawable.ic_check),
            size = 34.dp,
            brush = SolidColor(Smc.Success),
            tint = Smc.Ivory,
        )
        Spacer(Modifier.height(10.dp))
        Text(
            text = stringResource(R.string.located_title),
            color = Smc.OnNight,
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
                            color = Smc.BlueDark,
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
                color = Smc.Gold,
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
            icon = painterResource(R.drawable.ic_search),
            size = 72.dp,
            brush = SolidColor(Smc.WarnSoft),
            tint = Smc.Warn,
        )
        Spacer(Modifier.height(18.dp))
        Text(
            text = stringResource(R.string.fallback_title),
            color = Smc.OnNight,
            fontFamily = Jakarta,
            fontWeight = FontWeight.Bold,
            fontSize = 21.sp,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.fallback_body),
            color = Smc.OnNightSoft,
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
            Text(text = stringResource(R.string.fallback_skip), color = Smc.OnNightSoft, fontSize = 14.sp)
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
            Pill(text = stringResource(R.string.fallback_quick), background = Smc.Blue, color = Smc.Ivory)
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
            icon = painterResource(R.drawable.ic_check),
            size = 84.dp,
            brush = SolidColor(Smc.Success),
            tint = Smc.Ivory,
        )
        Spacer(Modifier.height(22.dp))
        Text(
            text = stringResource(R.string.saved_title),
            color = Smc.OnNight,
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
                        icon = painterResource(R.drawable.ic_pin),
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
            color = Smc.OnNightSoft,
            fontSize = 12.sp,
            textAlign = TextAlign.Center,
        )

        Spacer(Modifier.height(28.dp))
        PrimaryButton(text = stringResource(R.string.action_done), onClick = onDone)
    }
}
