package app.spotmycar.android.ui

import android.Manifest
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.spotmycar.android.R
import app.spotmycar.android.bluetooth.BluetoothHelper
import app.spotmycar.android.bluetooth.ParkingCommitReceiver
import app.spotmycar.android.data.ParkingStore
import app.spotmycar.android.data.LocationSource
import app.spotmycar.android.data.ParkingSpot
import app.spotmycar.android.data.PastSpot
import app.spotmycar.android.location.LocationFetcher
import app.spotmycar.android.location.Reliability
import app.spotmycar.android.ui.theme.Jakarta
import app.spotmycar.android.ui.theme.Smc
import app.spotmycar.android.util.SpotText
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/** En dessous de cette marge d'erreur, on considère la position comme précise. */
private const val PRECISE_ACCURACY_METERS = 60f

/** Les deux grands titres de l'accueil : ce sont des noms de marque, non traduits. */
private const val PARK_TITLE = "PARK\nMY CAR"
private const val FIND_TITLE = "FIND\nMY CAR"

/** Les petits libellés des barres (même noms de marque, sur une ligne). */
private const val PARK_LABEL = "PARK MY CAR"
private const val FIND_LABEL = "FIND MY CAR"

/** Taille du grand bouton rond de l'accueil. */
private val ROUND_BUTTON = 260.dp

/**
 * Accueil (variante B) : un seul grand rond pour l'action du moment, l'autre en barre dessous.
 * Sans voiture enregistrée, le rond sert à se garer ; avec une voiture, à la retrouver.
 */
@Composable
fun HomeScreen(
    spot: ParkingSpot?,
    locating: Boolean,
    history: List<PastSpot>,
    resumeTick: Int,
    onParked: () -> Unit,
    onFind: () -> Unit,
    onEdit: () -> Unit,
    onOpenPhoto: () -> Unit,
    onShare: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenHistory: () -> Unit,
) {
    val context = LocalContext.current
    val autoSaveReady = remember(resumeTick) { BluetoothHelper.isAutoSaveReady(context) }
    var confirmReplace by remember { mutableStateOf(false) }

    // L'heure affichée (« il y a 2 heures ») se met à jour toute seule.
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            delay(30_000L)
        }
    }

    // Qu'on accepte ou non la position, la détection démarre : sans GPS, le mode de secours prend le relais.
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { onParked() }

    val startPark: () -> Unit = {
        if (LocationFetcher.hasForegroundPermission(context)) {
            onParked()
        } else {
            permissionLauncher.launch(
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
            )
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp)
            .padding(top = 8.dp, bottom = 24.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
            contentAlignment = Alignment.Center,
        ) {
            Wordmark(size = 19.sp)
        }

        Spacer(Modifier.height(4.dp))
        DetectionChip(
            ready = autoSaveReady,
            onOpenSettings = onOpenSettings,
            modifier = Modifier.align(Alignment.CenterHorizontally),
        )
        Spacer(Modifier.height(32.dp))

        if (spot == null) {
            // Pas de voiture : le grand rond sert à se garer ; « Find » attend en dessous.
            RoundAction(
                title = PARK_TITLE,
                subtitle = stringResource(R.string.home_park_action),
                look = ParkLook,
                onClick = startPark,
                modifier = Modifier.align(Alignment.CenterHorizontally),
            )
            Spacer(Modifier.height(28.dp))
            Text(
                text = stringResource(R.string.home_already_parked),
                color = Smc.Dim,
                fontFamily = Jakarta,
                fontWeight = FontWeight.Medium,
                fontSize = 13.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))
            WideAction(
                label = FIND_LABEL,
                title = stringResource(R.string.home_find_action),
                accent = Smc.Violet,
                tile = Smc.VioletSoft,
                iconTint = Color(0xFFA78BFA),
                onClick = {
                    if (ParkingCommitReceiver.confirmNow(context) && ParkingStore.current(context) != null) {
                        // La coupure Bluetooth attendait encore sa vérification : confirmée à l'instant.
                        onFind()
                    } else {
                        Toast.makeText(context, R.string.home_no_car, Toast.LENGTH_SHORT).show()
                    }
                },
            )
        } else {
            // Voiture garée : le grand rond sert à la retrouver ; « Park » devient une barre.
            RoundAction(
                title = FIND_TITLE,
                subtitle = stringResource(R.string.home_find_action),
                look = FindLook,
                onClick = onFind,
                modifier = Modifier.align(Alignment.CenterHorizontally),
            )
            Spacer(Modifier.height(18.dp))
            val garage = SpotText.garageLine(context, spot).ifBlank { stringResource(R.string.home_saved_title) }
            Pill(
                text = garage + " · " + SpotText.ago(context, spot.savedAt, now),
                background = Smc.SuccessSoft,
                color = Smc.OnSuccessSoft,
                modifier = Modifier.align(Alignment.CenterHorizontally),
            )
            Spacer(Modifier.height(22.dp))
            WideAction(
                label = PARK_LABEL,
                title = stringResource(R.string.home_park_again),
                accent = Smc.Blue,
                tile = Smc.BlueSoft,
                iconTint = Smc.Blue,
                onClick = { confirmReplace = true },
            )
            Spacer(Modifier.height(22.dp))
            SpotSummary(
                spot = spot,
                locating = locating,
                now = now,
                onEdit = onEdit,
                onOpenPhoto = onOpenPhoto,
                onShare = onShare,
            )
        }
        // Sur l'accueil, seulement le dernier stationnement ; tous les autres sont dans l'onglet Historique.
        val last = history.firstOrNull()
        if (spot == null && last != null) {
            Spacer(Modifier.height(18.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.home_last_parking),
                    color = Smc.Text,
                    fontFamily = Jakarta,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    modifier = Modifier.weight(1f),
                )
                if (history.size > 1) {
                    TextButton(onClick = onOpenHistory) {
                        Text(
                            text = stringResource(R.string.home_see_all),
                            color = Smc.Blue,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            HistoryRow(past = last, compact = true)
        }
    }

    if (confirmReplace) {
        AlertDialog(
            onDismissRequest = { confirmReplace = false },
            containerColor = Smc.Surface,
            title = { Text(text = stringResource(R.string.home_replace_title), fontWeight = FontWeight.Bold, fontSize = 18.sp) },
            text = { Text(text = stringResource(R.string.home_replace_body), color = Smc.Muted, fontSize = 14.sp) },
            confirmButton = {
                TextButton(onClick = {
                    confirmReplace = false
                    startPark()
                }) {
                    Text(text = stringResource(R.string.home_replace_confirm), color = Smc.Blue, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmReplace = false }) {
                    Text(text = stringResource(R.string.action_cancel), color = Smc.Muted)
                }
            },
        )
    }
}

/** L'habillage du grand rond : dégradé et halo. */
private class RoundLook(val brush: Brush, val glow: Color)

private val ParkLook = RoundLook(Brush.linearGradient(listOf(Smc.BlueLight, Smc.BlueDark)), Smc.Blue)
private val FindLook = RoundLook(Brush.linearGradient(listOf(Smc.VioletLight, Color(0xFF8B5CF6))), Smc.Violet)

/** La pastille du haut : détection active, ou un lien vers les Réglages pour l'activer. */
@Composable
private fun DetectionChip(ready: Boolean, onOpenSettings: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .clip(SmcPillShape)
            .background(Smc.Surface)
            .border(1.dp, Smc.Border, SmcPillShape)
            .then(if (ready) Modifier else Modifier.clickable(role = Role.Button, onClick = onOpenSettings))
            .padding(horizontal = 14.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_bolt),
            contentDescription = null,
            tint = if (ready) Smc.Success else Smc.Blue,
            modifier = Modifier.size(16.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = stringResource(if (ready) R.string.home_auto_on else R.string.home_auto_off),
            color = if (ready) Smc.Muted else Smc.Blue,
            fontFamily = Jakarta,
            fontWeight = FontWeight.SemiBold,
            fontSize = 12.sp,
        )
    }
}

/** Le grand bouton rond : l'action du moment (« Park my car » ou « Find my car »). */
@Composable
private fun RoundAction(
    title: String,
    subtitle: String,
    look: RoundLook,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .size(ROUND_BUTTON)
            .shadow(14.dp, CircleShape, clip = false, ambientColor = look.glow, spotColor = look.glow)
            .clip(CircleShape)
            .background(look.brush)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        // La spirale du logo, en filigrane derrière le texte.
        Spiral(
            color = Color.White.copy(alpha = 0.2f),
            modifier = Modifier
                .fillMaxSize()
                .padding(10.dp),
            strokeFraction = 0.03f,
        )
        Column(
            modifier = Modifier.padding(horizontal = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_car),
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(44.dp),
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = title,
                color = Color.White,
                fontFamily = Jakarta,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 27.sp,
                lineHeight = 30.sp,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = subtitle,
                color = Color.White.copy(alpha = 0.92f),
                fontFamily = Jakarta,
                fontWeight = FontWeight.SemiBold,
                fontSize = 15.sp,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/** La barre large sous le rond : l'autre action, toujours à portée de pouce. */
@Composable
private fun WideAction(
    label: String,
    title: String,
    accent: Color,
    tile: Color,
    iconTint: Color,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(76.dp)
            .softShadow(SmcPillShape)
            .clip(SmcPillShape)
            .background(Smc.Surface)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(CircleShape)
                .background(tile),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_car),
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(26.dp),
            )
        }
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                color = accent,
                fontFamily = Jakarta,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 11.sp,
                letterSpacing = 1.2.sp,
            )
            Text(
                text = title,
                color = Smc.Text,
                fontFamily = Jakarta,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 17.sp,
                maxLines = 1,
            )
        }
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(tile),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = accent,
            )
        }
        Spacer(Modifier.width(8.dp))
    }
}

/** Le résumé de la voiture enregistrée : repères, fiabilité, photo, modifier, partager. */
@Composable
private fun SpotSummary(
    spot: ParkingSpot,
    locating: Boolean,
    now: Long,
    onEdit: () -> Unit,
    onOpenPhoto: () -> Unit,
    onShare: () -> Unit,
) {
    val context = LocalContext.current
    val parked = stringResource(R.string.find_parked, SpotText.ago(context, spot.savedAt, now))
    val subtitle = listOf(spot.placeName, parked).filter { it.isNotBlank() }.joinToString(" · ")
    val garage = SpotText.garageLine(context, spot).ifBlank { stringResource(R.string.saved_no_place) }

    SmcCard(modifier = Modifier.fillMaxWidth()) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconTile(icon = painterResource(R.drawable.ic_parking))
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = garage,
                        color = Smc.Text,
                        fontFamily = Jakarta,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                    )
                    Text(text = subtitle, color = Smc.Dim, fontSize = 12.sp)
                }
            }

            Spacer(Modifier.height(12.dp))
            ReliabilityBar(score = Reliability.score(spot))

            val photoPath = spot.photoPath
            if (photoPath != null) {
                Spacer(Modifier.height(12.dp))
                SpotPhoto(
                    path = photoPath,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(130.dp)
                        .clip(SmcShape)
                        .clickable(onClick = onOpenPhoto),
                )
            }

            Spacer(Modifier.height(10.dp))
            InfoRow(label = stringResource(R.string.home_gps_label), value = gpsText(spot, locating))
            InfoRow(
                label = stringResource(R.string.home_saving_label),
                value = stringResource(
                    if (spot.auto) R.string.home_saving_auto else R.string.home_saving_manual,
                    SpotText.clock(context, spot.savedAt),
                ),
            )
            InfoRow(
                label = stringResource(R.string.home_note_label),
                value = spot.note.ifBlank { stringResource(R.string.home_note_none) },
                divider = false,
            )

            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GhostButton(
                    text = stringResource(R.string.home_edit),
                    onClick = onEdit,
                    modifier = Modifier.weight(1f),
                )
                OutlinedIconButton(
                    onClick = onShare,
                    shape = SmcShape,
                    border = BorderStroke(1.dp, Smc.BorderStrong),
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Share,
                        contentDescription = stringResource(R.string.share_title),
                        tint = Smc.Muted,
                    )
                }
            }
        }
    }
}

@Composable
private fun gpsText(spot: ParkingSpot, locating: Boolean): String {
    val accuracy = spot.accuracyMeters
    return when {
        !spot.hasCoordinates && locating -> stringResource(R.string.gps_short_searching)
        !spot.hasCoordinates -> stringResource(R.string.gps_short_none)
        spot.source == LocationSource.LAST_KNOWN -> stringResource(R.string.gps_short_entrance)
        accuracy != null && accuracy > PRECISE_ACCURACY_METERS ->
            stringResource(R.string.gps_short_rough, accuracy.roundToInt())
        else -> stringResource(R.string.gps_short_precise, (accuracy ?: 0f).roundToInt())
    }
}
