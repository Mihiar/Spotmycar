package app.spotmycar.android.ui

import android.app.Activity
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontFamily
import androidx.core.view.WindowCompat
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.spotmycar.android.R
import app.spotmycar.android.data.ParkingSpot
import app.spotmycar.android.ui.theme.Jakarta
import app.spotmycar.android.ui.theme.Smc
import app.spotmycar.android.util.SpotText
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.filled.Share
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.style.TextAlign
import app.spotmycar.android.data.FindSession
import app.spotmycar.android.location.PlaceNamer
import app.spotmycar.android.util.Haptics
import app.spotmycar.android.util.VictoryCard
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/*
 * Le parcours « Find my car » du prototype v2 :
 * Guidage → Trouvée ! (sans écran de recherche intermédiaire)
 */

/** Le bleu de fond de l'écran « Trouvée ! » (reçu). Texte blanc lisible dessus (contraste > 4,5:1). */
val ArrivedBlue = Color(0xFF1D4ED8)

private val PAPER = Color.White
private val INK = Color(0xFF0F172A)
private val INK_SOFT = Color(0xFF475569)
private val DASH = Color(0xFF94A3B8)
private val NOTE = Color(0xFFFDE68A)

/**
 * « Trouvée ! » : le reçu de retrouvailles (maquette B2).
 * 1. Le téléphone vibre « bip-bip », comme une clé de voiture.
 * 2. Le reçu « sort » de la caisse : il glisse et apparaît.
 * 3. Une ligne par information connue : lieu, niveau, zone, place, temps de recherche,
 *    pas (seulement s'il y en a), durée garée. Les lignes vides ne s'affichent pas.
 * 4. « Partager ma victoire » : l'image à partager reste celle d'avant, SANS l'adresse.
 */
@Composable
fun ArrivedScreen(spot: ParkingSpot, onDone: () -> Unit, onParkAnother: () -> Unit) {
    val context = LocalContext.current
    val result = remember(spot.savedAt) { FindSession.finish(context, spot) }
    val brag = remember(result) { VictoryCard.brag(context, result) }

    // Icônes claires dans la barre d'état et la barre de navigation, sur le fond bleu.
    val view = LocalView.current
    DisposableEffect(view) {
        val window = (view.context as? Activity)?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        val lightStatus = controller?.isAppearanceLightStatusBars
        val lightNav = controller?.isAppearanceLightNavigationBars
        controller?.isAppearanceLightStatusBars = false
        controller?.isAppearanceLightNavigationBars = false
        onDispose {
            if (lightStatus != null) controller?.isAppearanceLightStatusBars = lightStatus
            if (lightNav != null) controller?.isAppearanceLightNavigationBars = lightNav
        }
    }

    val printed = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        Haptics.carChirp(context)
        delay(150L)
        printed.animateTo(1f, tween(durationMillis = 650, easing = FastOutSlowInEasing))
    }

    val placeName = spot.placeName.takeUnless { it.isBlank() || PlaceNamer.isPlusCode(it) }
    val labelLocation = stringResource(R.string.receipt_location)
    val labelLevel = stringResource(R.string.receipt_level)
    val labelZone = stringResource(R.string.receipt_zone)
    val labelSpot = stringResource(R.string.receipt_spot)
    val labelSearch = stringResource(R.string.receipt_search)
    val labelSteps = stringResource(R.string.receipt_steps)
    val labelParked = stringResource(R.string.receipt_parked)
    val rows = remember(spot, result) {
        buildList {
            if (placeName != null) add(labelLocation to placeName)
            if (spot.level.isNotBlank()) add(labelLevel to spot.level)
            if (spot.zone.isNotBlank()) add(labelZone to spot.zone)
            if (spot.place.isNotBlank()) add(labelSpot to spot.place)
            result.searchMillis?.let { add(labelSearch to VictoryCard.shortDuration(context, it)) }
            // « 0 pas » ressemble à un bug : la ligne n'apparaît que s'il y a des pas.
            result.steps?.takeIf { it > 0 }?.let { add(labelSteps to it.toString()) }
            add(labelParked to SpotText.duration(context, result.parkedMillis))
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ArrivedBlue)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp)
            .padding(top = 28.dp, bottom = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = stringResource(R.string.arrived_title),
            color = Color.White,
            fontFamily = Jakarta,
            fontWeight = FontWeight.ExtraBold,
            fontSize = 34.sp,
        )

        Spacer(Modifier.height(22.dp))
        Column(
            modifier = Modifier
                .widthIn(max = 320.dp)
                .fillMaxWidth()
                .graphicsLayer {
                    alpha = printed.value
                    translationY = (1f - printed.value) * -48.dp.toPx()
                    rotationZ = -1.5f * printed.value
                },
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                    .background(PAPER)
                    .padding(start = 22.dp, end = 22.dp, top = 22.dp, bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = stringResource(R.string.receipt_brand),
                        color = INK,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        letterSpacing = 2.sp,
                    )
                    Text(
                        text = stringResource(R.string.receipt_subtitle),
                        color = INK_SOFT,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp,
                    )
                }
                ReceiptDivider()
                rows.forEach { (label, value) -> ReceiptRow(label, value) }
                ReceiptDivider()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.receipt_status),
                        color = INK,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                    )
                    Text(
                        text = stringResource(R.string.receipt_found),
                        color = ArrivedBlue,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 20.sp,
                    )
                }
                ReceiptDivider()
                Text(
                    text = stringResource(R.string.receipt_thanks),
                    color = INK_SOFT,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            // Le bord dentelé du ticket.
            Canvas(modifier = Modifier.fillMaxWidth().height(10.dp)) {
                val tooth = 14.dp.toPx()
                val count = (size.width / tooth).toInt().coerceAtLeast(1)
                val step = size.width / count
                val path = Path().apply {
                    moveTo(0f, 0f)
                    for (i in 0 until count) {
                        lineTo(i * step + step / 2f, size.height)
                        lineTo((i + 1) * step, 0f)
                    }
                    close()
                }
                drawPath(path, PAPER)
            }
        }

        if (brag != null) {
            Spacer(Modifier.height(20.dp))
            Text(
                text = brag,
                color = NOTE,
                fontFamily = Jakarta,
                fontWeight = FontWeight.SemiBold,
                fontSize = 15.sp,
                textAlign = TextAlign.Center,
            )
        }

        Spacer(Modifier.height(32.dp))
        ReceiptButton(
            text = stringResource(R.string.action_done),
            onClick = onDone,
            container = Color.White,
            content = ArrivedBlue,
        )
        Spacer(Modifier.height(12.dp))
        ReceiptButton(
            text = stringResource(R.string.victory_share),
            onClick = { VictoryCard.share(context, result) },
            container = Color.Transparent,
            content = Color.White,
            border = Color(0xFF93C5FD),
            icon = rememberVectorPainter(Icons.Filled.Share),
        )
        TextButton(onClick = onParkAnother, modifier = Modifier.padding(top = 6.dp)) {
            Text(
                text = stringResource(R.string.arrived_new),
                color = Color.White,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

/** Une ligne du reçu : libellé à gauche, valeur en gras à droite (inversé en arabe). */
@Composable
private fun ReceiptRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            color = INK,
            fontFamily = FontFamily.Monospace,
            fontSize = 14.sp,
            modifier = Modifier.weight(1f, fill = false),
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = value,
            color = INK,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp,
            textAlign = TextAlign.End,
            maxLines = 2,
        )
    }
}

/** Les pointillés qui séparent les blocs du reçu. */
@Composable
private fun ReceiptDivider() {
    Canvas(modifier = Modifier.fillMaxWidth().height(2.dp)) {
        drawLine(
            color = DASH,
            start = Offset(0f, size.height / 2f),
            end = Offset(size.width, size.height / 2f),
            strokeWidth = 1.5.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx())),
        )
    }
}

/** Bouton plein écran de l'écran « Trouvée ! » (fond bleu : couleurs propres à cet écran). */
@Composable
private fun ReceiptButton(
    text: String,
    onClick: () -> Unit,
    container: Color,
    content: Color,
    border: Color? = null,
    icon: Painter? = null,
) {
    Button(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 54.dp),
        shape = RoundedCornerShape(16.dp),
        border = border?.let { BorderStroke(1.5.dp, it) },
        colors = ButtonDefaults.buttonColors(containerColor = container, contentColor = content),
    ) {
        if (icon != null) {
            Icon(painter = icon, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(text = text, fontFamily = Jakarta, fontWeight = FontWeight.Bold, fontSize = 17.sp)
    }
}
