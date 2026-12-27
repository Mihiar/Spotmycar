package app.spotmycar.android.ui

import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import android.Manifest
import android.os.Build
import android.os.PowerManager
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.BorderStroke
import app.spotmycar.android.ui.theme.Smc
import app.spotmycar.android.BuildConfig
import app.spotmycar.android.R
import app.spotmycar.android.bluetooth.BluetoothHelper
import app.spotmycar.android.bluetooth.BluetoothLog
import app.spotmycar.android.data.PendingParking
import app.spotmycar.android.util.SpotText
import app.spotmycar.android.bluetooth.PairedDevice
import app.spotmycar.android.data.AppSettings
import app.spotmycar.android.location.LocationFetcher
import app.spotmycar.android.notify.Notifier
import app.spotmycar.android.util.Actions

/**
 * Réglages : surtout l'enregistrement automatique par Bluetooth, présenté
 * comme une liste d'étapes à cocher, une seule fois.
 */
@Composable
fun SettingsScreen(resumeTick: Int, onOpenAlerts: () -> Unit, onReplayIntro: () -> Unit) {
    val context = LocalContext.current
    val settings = remember { AppSettings(context) }

    // « refresh » augmente après chaque demande d'autorisation, « resumeTick » à chaque
    // retour dans l'app : les deux font revérifier l'état des autorisations.
    var refresh by remember { mutableIntStateOf(0) }
    var autoEnabled by remember { mutableStateOf(settings.autoSaveEnabled) }
    var carAddress by remember { mutableStateOf(settings.carAddress) }
    var showDisclosure by remember { mutableStateOf(false) }
    var testMode by remember { mutableStateOf(settings.testMode) }
    var radarSound by remember { mutableStateOf(settings.radarSound) }
    var radarVibration by remember { mutableStateOf(settings.radarVibration) }

    val bluetoothGranted = remember(resumeTick, refresh) { BluetoothHelper.hasConnectPermission(context) }
    val foregroundGranted = remember(resumeTick, refresh) { LocationFetcher.hasForegroundPermission(context) }
    val backgroundGranted = remember(resumeTick, refresh) { LocationFetcher.hasBackgroundPermission(context) }
    val notificationsGranted = remember(resumeTick, refresh) { Notifier.canNotify(context) }
    val devices = remember(resumeTick, refresh) { BluetoothHelper.pairedDevices(context) }
    val batteryFree = remember(resumeTick, refresh) {
        context.getSystemService(PowerManager::class.java)?.isIgnoringBatteryOptimizations(context.packageName) == true
    }

    // Après un refus définitif, ces demandes ouvrent d'elles-mêmes les paramètres de l'app.
    val bluetoothGate = rememberPermissionGate(Manifest.permission.BLUETOOTH_CONNECT) { refresh += 1 }
    val notificationGate = rememberPermissionGate(Manifest.permission.POST_NOTIFICATIONS) { refresh += 1 }
    val backgroundGate = rememberPermissionGate(Manifest.permission.ACCESS_BACKGROUND_LOCATION) { refresh += 1 }
    // Android impose deux temps : d'abord la position « pendant l'utilisation », puis « toujours ».
    val foregroundGate = rememberPermissionGate(
        Manifest.permission.ACCESS_FINE_LOCATION,
        Manifest.permission.ACCESS_COARSE_LOCATION,
    ) { granted ->
        refresh += 1
        if (granted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) backgroundGate.request()
    }
    val locationGate = if (foregroundGranted) backgroundGate else foregroundGate
    val allowLabel = stringResource(R.string.action_allow)
    val openSettingsLabel = stringResource(R.string.action_open_settings)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(top = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        BarTitle(text = stringResource(R.string.settings_title))

        // ── Alertes (fermeture, durée maximale, gratuité) : un écran à part ────
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = SmcCardShape,
            color = Smc.Surface,
            contentColor = Smc.Text,
            border = BorderStroke(1.dp, Smc.Border),
            onClick = onOpenAlerts,
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.tab_alerts),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = Smc.Muted,
                )
            }
        }

        // ── Enregistrement automatique ────────────────────────────────────────
        SettingsCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    painter = painterResource(R.drawable.ic_bluetooth),
                    contentDescription = null,
                    tint = Smc.Blue,
                    modifier = Modifier.size(24.dp),
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = stringResource(R.string.auto_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
            }
            Text(
                text = stringResource(R.string.auto_description),
                style = MaterialTheme.typography.bodyMedium,
                color = Smc.Muted,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.auto_switch),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(12.dp))
                SmcSwitch(
                    checked = autoEnabled,
                    onCheckedChange = { enabled ->
                        autoEnabled = enabled
                        settings.autoSaveEnabled = enabled
                    },
                )
            }

            if (autoEnabled) {
                val ready = bluetoothGranted && carAddress != null && backgroundGranted
                Text(
                    text = stringResource(if (ready) R.string.auto_active else R.string.auto_incomplete),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (ready) Smc.Success else Smc.Blue,
                )
                HorizontalDivider(color = Smc.Border)

                // Étape 1 : accès au Bluetooth.
                StepRow(
                    done = bluetoothGranted,
                    title = stringResource(R.string.step_bluetooth_title),
                    description = stringResource(R.string.step_bluetooth_desc),
                    actionLabel = if (bluetoothGate.blocked) openSettingsLabel else allowLabel,
                    onAction = bluetoothGate.request,
                )

                // Étape 2 : quelle voiture ?
                StepRow(
                    done = carAddress != null,
                    title = stringResource(R.string.step_car_title),
                    description = stringResource(R.string.step_car_desc),
                )
                if (bluetoothGranted) {
                    if (devices.isEmpty()) {
                        Text(
                            text = stringResource(R.string.step_car_none),
                            style = MaterialTheme.typography.bodyMedium,
                            color = Smc.Muted,
                        )
                        OutlinedButton(onClick = { Actions.openBluetoothSettings(context) }) {
                            Text(text = stringResource(R.string.step_car_open_bluetooth))
                        }
                    } else {
                        DeviceList(
                            devices = devices,
                            selectedAddress = carAddress,
                            onSelect = { device ->
                                carAddress = device.address
                                settings.carAddress = device.address
                                settings.carName = device.name
                            },
                        )
                    }
                }

                // Étape 3 : position « toujours », précédée d'une explication claire.
                StepRow(
                    done = backgroundGranted,
                    title = stringResource(R.string.step_location_title),
                    description = stringResource(R.string.step_location_desc),
                    actionLabel = if (locationGate.blocked) openSettingsLabel else allowLabel,
                    // L'explication a déjà été lue quand Android ne propose plus que les paramètres.
                    onAction = {
                        if (locationGate.blocked) locationGate.request() else showDisclosure = true
                    },
                )

                // Étape 4 (facultative) : notification de confirmation.
                StepRow(
                    done = notificationsGranted,
                    title = stringResource(R.string.step_notifications_title),
                    description = stringResource(R.string.step_notifications_desc),
                    actionLabel = if (notificationGate.blocked) openSettingsLabel else allowLabel,
                    onAction = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            notificationGate.request()
                        } else {
                            Actions.openAppSettings(context)
                        }
                    },
                )

                if (!notificationsGranted) {
                    Text(
                        text = stringResource(R.string.notifications_blocked_warning),
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = Smc.Warn,
                    )
                }

                TextButton(onClick = { Actions.openAppSettings(context) }) {
                    Text(text = stringResource(R.string.action_app_settings))
                }

                HorizontalDivider(color = Smc.Border)
                BluetoothLogBlock(resumeTick = resumeTick)

                // Mode test : pour vérifier le Bluetooth sans attendre 2 minutes.
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.test_mode_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = stringResource(R.string.test_mode_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = Smc.Muted,
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    SmcSwitch(
                        checked = testMode,
                        onCheckedChange = { on ->
                            testMode = on
                            settings.testMode = on
                        },
                    )
                }
            }
        }

        // ── Fiabilité sur les téléphones qui arrêtent les apps en arrière-plan ─
        SettingsCard {
            Text(
                text = stringResource(R.string.reliability_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = stringResource(R.string.reliability_description),
                style = MaterialTheme.typography.bodyMedium,
                color = Smc.Muted,
            )
            OutlinedButton(
                onClick = { Actions.openAutostartSettings(context) },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(text = stringResource(R.string.reliability_autostart))
            }
            if (batteryFree) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Filled.Check,
                        contentDescription = null,
                        tint = Smc.Success,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.reliability_battery_done),
                        style = MaterialTheme.typography.bodyMedium,
                        color = Smc.Success,
                    )
                }
            } else {
                OutlinedButton(
                    onClick = { Actions.openBatterySettings(context) },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(text = stringResource(R.string.reliability_battery))
                }
            }
        }

        // ── Radar de guidage ──────────────────────────────────────────────────
        SettingsCard {
            Text(
                text = stringResource(R.string.radar_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = stringResource(R.string.radar_description),
                style = MaterialTheme.typography.bodyMedium,
                color = Smc.Muted,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.radar_sound),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                )
                SmcSwitch(
                    checked = radarSound,
                    onCheckedChange = { on ->
                        radarSound = on
                        settings.radarSound = on
                    },
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.radar_vibration),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                )
                SmcSwitch(
                    checked = radarVibration,
                    onCheckedChange = { on ->
                        radarVibration = on
                        settings.radarVibration = on
                    },
                )
            }
        }

        // ── À propos ──────────────────────────────────────────────────────────
        SettingsCard {
            Text(
                text = stringResource(R.string.about_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = stringResource(R.string.about_summary),
                style = MaterialTheme.typography.bodyMedium,
                color = Smc.Muted,
            )
            Text(
                text = stringResource(R.string.about_version, BuildConfig.VERSION_NAME),
                style = MaterialTheme.typography.bodyMedium,
                color = Smc.Muted,
            )
            TextButton(onClick = { Actions.openUrl(context, Actions.PRIVACY_POLICY_URL) }) {
                Text(text = stringResource(R.string.about_privacy), color = Smc.Blue)
            }
            TextButton(onClick = onReplayIntro) {
                Text(text = stringResource(R.string.about_replay_intro), color = Smc.Blue)
            }
        }
    }

    // Explication obligatoire AVANT de demander la position en arrière-plan.
    if (showDisclosure) {
        AlertDialog(
            onDismissRequest = { showDisclosure = false },
            title = { Text(text = stringResource(R.string.disclosure_title)) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    Text(text = stringResource(R.string.disclosure_body))
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDisclosure = false
                        if (!foregroundGranted) {
                            foregroundGate.request()
                        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            backgroundGate.request()
                        }
                    },
                ) {
                    Text(text = stringResource(R.string.disclosure_accept))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDisclosure = false }) {
                    Text(text = stringResource(R.string.disclosure_decline))
                }
            },
        )
    }
}

/**
 * Le dernier signal Bluetooth reçu et ce qu'il est devenu. Pour un test raté, c'est ici
 * qu'on voit où ça bloque : rien reçu (téléphone qui bloque l'app), mauvais appareil,
 * pas de position (localisation coupée), vérification jamais faite (alarme bloquée).
 */
@Composable
private fun BluetoothLogBlock(resumeTick: Int) {
    val context = LocalContext.current
    val carOff = remember(resumeTick) { BluetoothLog.lastEvent(context, BluetoothLog.Slot.CAR_OFF) }
    val carOn = remember(resumeTick) { BluetoothLog.lastEvent(context, BluetoothLog.Slot.CAR_ON) }
    val other = remember(resumeTick) { BluetoothLog.lastEvent(context, BluetoothLog.Slot.OTHER) }
    val position = remember(resumeTick) { BluetoothLog.lastPosition(context) }
    val check = remember(resumeTick) { BluetoothLog.lastCheck(context) }
    val waitingCheck = remember(resumeTick) {
        PendingParking.current(context)?.state == PendingParking.State.WAITING
    }
    val newestCar = maxOf(carOff?.at ?: 0L, carOn?.at ?: 0L)

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = stringResource(R.string.bt_log_title),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
        )
        if (carOff == null && carOn == null && other == null) {
            Text(
                text = stringResource(R.string.bt_log_none),
                style = MaterialTheme.typography.bodySmall,
                color = Smc.Muted,
            )
        }
        if (carOff != null) {
            EventLines(carOff)
            if (position != null) {
                Text(
                    text = stringResource(
                        when (position) {
                            BluetoothLog.Position.GPS -> R.string.bt_log_position_gps
                            BluetoothLog.Position.LAST_KNOWN -> R.string.bt_log_position_entrance
                            BluetoothLog.Position.NONE_LOCATION_OFF -> R.string.bt_log_position_off
                            BluetoothLog.Position.NONE_NO_BACKGROUND -> R.string.bt_log_position_no_background
                            BluetoothLog.Position.NONE -> R.string.bt_log_position_none
                        },
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (position == BluetoothLog.Position.GPS) Smc.Muted else Smc.Warn,
                )
            }
            if (check != null) {
                Text(
                    text = stringResource(
                        when (check.verdict) {
                            BluetoothLog.Verdict.SAVED -> R.string.bt_log_check_saved
                            BluetoothLog.Verdict.SAME_PLACE -> R.string.bt_log_check_same
                            BluetoothLog.Verdict.ASKED -> R.string.bt_log_check_asked
                            BluetoothLog.Verdict.DRIVING -> R.string.bt_log_check_driving
                            BluetoothLog.Verdict.STILL_CONNECTED -> R.string.bt_log_check_connected
                        },
                        SpotText.clock(context, check.at),
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = Smc.Muted,
                )
            } else if (waitingCheck) {
                Text(
                    text = stringResource(R.string.bt_log_check_late),
                    style = MaterialTheme.typography.bodySmall,
                    color = Smc.Muted,
                )
            }
        }
        // La reconnexion, seulement si elle suit la coupure (sinon elle est déjà dépassée).
        if (carOn != null && carOn.at > (carOff?.at ?: 0L)) {
            Spacer(Modifier.height(4.dp))
            EventLines(carOn)
        }
        // Un autre appareil : utile surtout pour voir qu'on a testé avec le mauvais.
        if (other != null && other.at > newestCar) {
            Spacer(Modifier.height(4.dp))
            EventLines(other)
        }
    }
}

/** Un signal reçu : « Ma voiture déconnecté à 14:32 » et ce que l'app en a fait. */
@Composable
private fun EventLines(event: BluetoothLog.Event) {
    val context = LocalContext.current
    val name = event.deviceName ?: stringResource(R.string.bt_device_unknown)
    Text(
        text = stringResource(
            if (event.connected) R.string.bt_log_connected else R.string.bt_log_disconnected,
            name,
            SpotText.clock(context, event.at),
        ),
        style = MaterialTheme.typography.bodyMedium,
    )
    Text(
        text = stringResource(Notifier.outcomeText(event.outcome)),
        style = MaterialTheme.typography.bodySmall,
        color = Smc.Muted,
    )
}

@Composable
private fun SettingsCard(content: @Composable ColumnScope.() -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = SmcCardShape,
        color = Smc.Surface,
        contentColor = Smc.Text,
        border = BorderStroke(1.dp, Smc.Border),
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content,
        )
    }
}

/** Une étape de la mise en route : pastille cochée ou bouton « Autoriser ». */
@Composable
private fun StepRow(
    done: Boolean,
    title: String,
    description: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(CircleShape)
                .background(
                    if (done) Smc.Success else Smc.SurfaceHigh,
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (done) {
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = null,
                    tint = Smc.OnBlue,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = Smc.Muted,
            )
        }
        if (!done && actionLabel != null && onAction != null) {
            Spacer(Modifier.width(8.dp))
            FilledTonalButton(onClick = onAction) {
                Text(text = actionLabel)
            }
        }
    }
}

/** Liste des appareils Bluetooth associés : on choisit celui de la voiture. */
@Composable
private fun DeviceList(
    devices: List<PairedDevice>,
    selectedAddress: String?,
    onSelect: (PairedDevice) -> Unit,
) {
    Column {
        devices.forEach { device ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onSelect(device) }
                    .padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(
                    selected = device.address == selectedAddress,
                    onClick = { onSelect(device) },
                )
                Text(text = device.name, style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}
