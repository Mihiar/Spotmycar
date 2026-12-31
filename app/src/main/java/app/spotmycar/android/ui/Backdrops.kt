package app.spotmycar.android.ui

import android.app.Activity
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import app.spotmycar.android.R
import app.spotmycar.android.ui.theme.Smc
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.sin

/** Les quatre fonds de l'app, dessinés jusque sous les barres du système. */
enum class Backdrop(val dark: Boolean) {
    /** L'accueil : la médina au crépuscule, sous un voile bleu nuit. */
    MEDINA(true),

    /** Le parcours « garer » : la même médina, très assombrie. */
    MEDINA_DIM(true),

    /** Lancement, guidage, arrivée : bleu nuit et un liseré de zellige à peine visible. */
    NIGHT(true),

    /** Lecture et saisie : ivoire uni. */
    IVORY(false),
}

fun backdropOf(screen: Screen): Backdrop = when (screen) {
    Screen.HOME -> Backdrop.MEDINA
    Screen.DETECT, Screen.LOCATED, Screen.FALLBACK, Screen.SAVED -> Backdrop.MEDINA_DIM
    Screen.SPLASH, Screen.GUIDE, Screen.ARRIVED -> Backdrop.NIGHT
    Screen.ONBOARDING, Screen.SETUP, Screen.SAVE, Screen.HISTORY, Screen.ALERTS, Screen.SETTINGS -> Backdrop.IVORY
}

@Composable
fun BackdropLayer(kind: Backdrop) {
    when (kind) {
        Backdrop.MEDINA -> Medina(
            Brush.verticalGradient(
                0f to Smc.Night.copy(alpha = 0.45f),
                0.35f to Smc.Night.copy(alpha = 0.30f),
                0.60f to Smc.Night.copy(alpha = 0.55f),
                1f to Smc.NightDeep.copy(alpha = 0.80f),
            ),
        )
        Backdrop.MEDINA_DIM -> Medina(
            Brush.verticalGradient(listOf(Smc.Night.copy(alpha = 0.90f), Smc.NightDeep.copy(alpha = 0.90f))),
        )
        Backdrop.NIGHT -> Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(listOf(Smc.Night, Smc.NightDeep)))
                .drawBehind { drawZelligeBand(Smc.Gold.copy(alpha = 0.10f)) },
        )
        Backdrop.IVORY -> Box(modifier = Modifier.fillMaxSize().background(Smc.Background))
    }
}

@Composable
private fun Medina(veil: Brush) {
    Box(modifier = Modifier.fillMaxSize()) {
        Image(
            painter = painterResource(R.drawable.bg_medina),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        Box(modifier = Modifier.fillMaxSize().background(veil))
    }
}

/** Deux rangées d'étoiles à huit branches au trait, tout en bas de l'écran. */
private fun DrawScope.drawZelligeBand(color: Color) {
    val cell = 44.dp.toPx()
    val columns = ceil(size.width / cell).toInt()
    val stroke = Stroke(width = 1.dp.toPx())
    for (row in 0 until 2) {
        val cy = size.height - cell * (row + 0.5f)
        for (column in 0..columns) {
            val center = Offset(cell * (column + 0.5f), cy)
            drawPath(khatam(center, cell * 0.5f), color, style = stroke)
            drawPath(khatam(center, cell * 0.24f), color, style = stroke)
        }
    }
}

/** L'étoile du zellige : deux carrés superposés, tournés de 45°. */
private fun khatam(center: Offset, radius: Float): Path = Path().apply {
    val inner = radius * (cos(PI / 4) / cos(PI / 8)).toFloat()
    for (i in 0 until 16) {
        val angle = PI / 8 * i
        val r = if (i % 2 == 0) radius else inner
        val x = center.x + r * cos(angle).toFloat()
        val y = center.y + r * sin(angle).toFloat()
        if (i == 0) moveTo(x, y) else lineTo(x, y)
    }
    close()
}

/** Icônes des barres du système : claires sur fond sombre, foncées sur ivoire. */
@Composable
fun SystemBarIcons(darkStatusBar: Boolean, darkNavigationBar: Boolean) {
    val view = LocalView.current
    SideEffect {
        val window = (view.context as? Activity)?.window ?: return@SideEffect
        val controller = WindowCompat.getInsetsController(window, view)
        controller.isAppearanceLightStatusBars = !darkStatusBar
        controller.isAppearanceLightNavigationBars = !darkNavigationBar
    }
}
