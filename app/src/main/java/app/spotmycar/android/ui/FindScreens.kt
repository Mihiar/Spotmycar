package app.spotmycar.android.ui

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

private val CONFETTI_COLORS = listOf(
    Color(0xFF1F6BFF), Color(0xFF8B6CF6), Color(0xFF60A5FA), Color(0xFFC4B5FD), Color(0xFF1D4ED8),
)

/** Couleur des phares allumés. */
private val HEADLIGHT = Color(0xFFFFF1B8)

/**
 * « Trouvée ! » : le moment fort (règle du pic et de la fin).
 * 1. La voiture fait deux appels de phares et le téléphone vibre « bip-bip », comme une clé.
 * 2. Les confettis partent.
 * 3. La carte « record » : temps de recherche, pas, durée garée, et la ligne fierté.
 * 4. « Partager ma victoire » : une image prête pour WhatsApp / Instagram (sans l'adresse).
 */
@Composable
fun ArrivedScreen(spot: ParkingSpot, onDone: () -> Unit, onParkAnother: () -> Unit) {
    val context = LocalContext.current
    val result = remember(spot.savedAt) { FindSession.finish(context, spot) }
    val brag = remember(result) { VictoryCard.brag(context, result) }

    val lights = remember { Animatable(0f) }
    val burst = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        Haptics.carChirp(context)
        repeat(2) {
            lights.animateTo(1f, tween(durationMillis = 110))
            lights.animateTo(0.1f, tween(durationMillis = 260))
        }
        // Les phares restent doucement allumés, puis les confettis.
        lights.animateTo(0.45f, tween(durationMillis = 300))
    }
    LaunchedEffect(Unit) {
        delay(650L)
        burst.animateTo(1f, tween(durationMillis = 900, easing = FastOutSlowInEasing))
    }
    val pop = rememberPop()
    val garage = SpotText.garageLine(context, spot)
    val placeName = spot.placeName.takeUnless { it.isBlank() || PlaceNamer.isPlusCode(it) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(top = 28.dp, bottom = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(210.dp),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val progress = burst.value
                if (progress > 0f) {
                    val piece = Size(10.dp.toPx(), 5.dp.toPx())
                    for (i in 0 until 16) {
                        val angle = i / 16f * 2f * PI.toFloat() + 0.2f
                        val distance = (60f + (46f + (i % 3) * 12f) * progress).dp.toPx()
                        val x = center.x + cos(angle) * distance
                        val y = center.y + sin(angle) * distance * 0.92f
                        rotate(degrees = angle * 57f + progress * 140f, pivot = Offset(x, y)) {
                            drawRoundRect(
                                color = CONFETTI_COLORS[i % CONFETTI_COLORS.size].copy(alpha = (progress * 4f).coerceIn(0f, 1f)),
                                topLeft = Offset(x - piece.width / 2f, y - piece.height / 2f),
                                size = piece,
                                cornerRadius = CornerRadius(2.dp.toPx()),
                            )
                        }
                    }
                }
            }
            Box(
                modifier = Modifier
                    .scale(pop)
                    .shadow(16.dp, CircleShape, clip = false, ambientColor = Smc.Blue, spotColor = Smc.Blue)
                    .size(140.dp)
                    .clip(CircleShape)
                    .background(Smc.BlueSoft),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_car),
                    contentDescription = null,
                    tint = Smc.Blue,
                    modifier = Modifier.size(80.dp),
                )
            }
            // Les phares : deux halos posés sur les phares de l'icône (x 6,5 et 17,5 sur 24, y 14,5).
            Canvas(modifier = Modifier.scale(pop).size(80.dp)) {
                val glow = lights.value
                if (glow > 0f) {
                    val unit = size.width / 24f
                    val radius = 9f * unit * (0.7f + 0.6f * glow)
                    listOf(6.5f, 17.5f).forEach { hx ->
                        val c = Offset(hx * unit, 14.5f * unit)
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(Color.White.copy(alpha = glow), HEADLIGHT.copy(alpha = 0.9f * glow), Color.Transparent),
                                center = c,
                                radius = radius,
                            ),
                            radius = radius,
                            center = c,
                        )
                    }
                }
            }
        }

        Text(
            text = stringResource(R.string.arrived_title),
            color = Smc.Text,
            fontFamily = Jakarta,
            fontWeight = FontWeight.ExtraBold,
            fontSize = 30.sp,
        )
        Spacer(Modifier.height(4.dp))
        Text(text = stringResource(R.string.arrived_body), color = Smc.Muted, fontSize = 16.sp)

        // La carte « record ».
        Spacer(Modifier.height(18.dp))
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(12.dp, RoundedCornerShape(24.dp), clip = false, ambientColor = Smc.Blue, spotColor = Smc.Blue)
                .clip(RoundedCornerShape(24.dp))
                .background(Smc.BlueGradient)
                .padding(horizontal = 12.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(modifier = Modifier.fillMaxWidth()) {
                result.searchMillis?.let {
                    VictoryStat(VictoryCard.shortDuration(context, it), stringResource(R.string.victory_stat_search), Modifier.weight(1f))
                }
                result.steps?.let {
                    VictoryStat(it.toString(), stringResource(R.string.victory_stat_steps), Modifier.weight(1f))
                }
                VictoryStat(SpotText.duration(context, result.parkedMillis), stringResource(R.string.victory_stat_parked), Modifier.weight(1f))
            }
            if (brag != null) {
                Spacer(Modifier.height(14.dp))
                Text(
                    text = brag,
                    color = HEADLIGHT,
                    fontFamily = Jakarta,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 15.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .clip(SmcPillShape)
                        .background(Color.White.copy(alpha = 0.14f))
                        .padding(horizontal = 14.dp, vertical = 7.dp),
                )
            }
        }

        // L'endroit, en petit : il ne part jamais dans le partage.
        if (placeName != null || garage.isNotBlank()) {
            Spacer(Modifier.height(12.dp))
            SmcCard(modifier = Modifier.fillMaxWidth(), padding = 0.dp) {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                    if (placeName != null) {
                        SummaryRow(icon = painterResource(R.drawable.ic_parking), text = placeName, tile = false)
                    }
                    if (garage.isNotBlank()) {
                        SummaryRow(
                            icon = rememberVectorPainter(Icons.Filled.LocationOn),
                            text = garage,
                            tile = false,
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(22.dp))
        PrimaryButton(
            text = stringResource(R.string.victory_share),
            icon = rememberVectorPainter(Icons.Filled.Share),
            onClick = { VictoryCard.share(context, result) },
        )
        Spacer(Modifier.height(10.dp))
        GhostButton(
            text = stringResource(R.string.action_done),
            onClick = onDone,
            modifier = Modifier.fillMaxWidth(),
            textColor = Smc.Text,
        )
        TextButton(onClick = onParkAnother, modifier = Modifier.padding(top = 4.dp)) {
            Text(
                text = stringResource(R.string.arrived_new),
                color = Smc.Blue,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

/** Un chiffre de la carte record : grand chiffre blanc, petit libellé dessous. */
@Composable
private fun VictoryStat(value: String, label: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            color = Color.White,
            fontFamily = Jakarta,
            fontWeight = FontWeight.ExtraBold,
            fontSize = 22.sp,
            maxLines = 1,
            textAlign = TextAlign.Center,
        )
        Text(
            text = label,
            color = Color.White.copy(alpha = 0.8f),
            fontSize = 12.sp,
            textAlign = TextAlign.Center,
        )
    }
}
