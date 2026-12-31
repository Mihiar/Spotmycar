package app.spotmycar.android.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import app.spotmycar.android.R

/*
 * Identité marocaine contemporaine (concept du 31 décembre 2026) :
 * bleu nuit pour la structure, bleu signal pour « garer », cuivre pour « retrouver »,
 * or doux pour les petits reflets, ivoire pour lire, vert réservé à la réussite.
 *
 * Le cuivre de la palette (#D98236) est trop clair pour du texte sur ivoire (2,6:1) :
 * les boutons et les textes cuivre utilisent [CopperDeep], le cuivre pur reste pour
 * les accents et le fond bleu nuit.
 */
object Smc {
    // Structure : bleu nuit, et ce qui s'écrit dessus.
    val Night = Color(0xFF102B4E)
    val NightDeep = Color(0xFF0A1D36)
    val NightHigh = Color(0xFF1B3D68)
    val Ivory = Color(0xFFF7F2E8)
    val OnNight = Ivory
    val OnNightSoft = Color(0xFFC9D3E0)
    val Gold = Color(0xFFE9B96E)

    // Surfaces de lecture : ivoire.
    val Background = Ivory
    val Surface = Color(0xFFFFFDF8)
    val SurfaceHigh = Color(0xFFF1E9DB)
    val Border = Color(0xFFE8DFCF)
    val BorderStrong = Color(0xFFCFC3AE)
    val Hatch1 = Color(0xFFF3ECDF)
    val Hatch2 = Color(0xFFEAE0CE)
    val Text = Night
    val TextSoft = Color(0xFF1F3A5C)
    val Muted = Color(0xFF465672)
    val Dim = Color(0xFF5A6880)
    val Faint = Color(0xFF657088)
    val Off = Color(0xFFCFC3AE)

    // Garer, états actifs, éléments interactifs.
    val Blue = Color(0xFF126A9C)
    val BlueLight = Color(0xFF1771A4)
    val BlueDark = Color(0xFF0E5A86)
    val BlueSoft = Color(0xFFE0ECF2)
    val OnBlue = Ivory

    // Retrouver, guidage, accents.
    val Copper = Color(0xFFD98236)
    val CopperLight = Color(0xFFAC5A1B)
    val CopperDeep = Color(0xFF9C5016)
    val CopperSoft = Color(0xFFFBE8D6)

    // Réussite, uniquement.
    val Success = Color(0xFF147E78)
    val SuccessSoft = Color(0xFFDCEFEC)
    val OnSuccessSoft = Color(0xFF0F5F5A)

    val Warn = Color(0xFFA65410)
    val WarnBright = Copper
    val WarnSoft = Color(0xFFFCEBD2)
    val OnWarnSoft = Color(0xFF7A3F0C)

    /** Dégradé très doux des boutons « garer ». */
    val BlueGradient: Brush get() = Brush.verticalGradient(listOf(BlueLight, BlueDark))

    /** Dégradé très doux des boutons « retrouver ». */
    val CopperGradient: Brush get() = Brush.verticalGradient(listOf(CopperLight, CopperDeep))
}

/** Plus Jakarta Sans : une seule famille pour le texte, les titres et les chiffres. */
val Jakarta = FontFamily(
    Font(R.font.plus_jakarta_sans_regular, FontWeight.Normal),
    Font(R.font.plus_jakarta_sans_medium, FontWeight.Medium),
    Font(R.font.plus_jakarta_sans_semi_bold, FontWeight.SemiBold),
    Font(R.font.plus_jakarta_sans_bold, FontWeight.Bold),
    Font(R.font.plus_jakarta_sans_extra_bold, FontWeight.ExtraBold),
)

/**
 * Espacement des lettres des petits titres. En arabe, l'écriture
 * est liée : on n'écarte jamais les lettres.
 */
@Composable
@ReadOnlyComposable
fun tracking(value: Float): TextUnit =
    if (LocalLayoutDirection.current == LayoutDirection.Rtl) 0.sp else value.em

private val LightColors = lightColorScheme(
    primary = Smc.Blue,
    onPrimary = Smc.OnBlue,
    primaryContainer = Smc.BlueSoft,
    onPrimaryContainer = Smc.Text,
    secondary = Smc.CopperDeep,
    onSecondary = Smc.OnBlue,
    secondaryContainer = Smc.CopperSoft,
    onSecondaryContainer = Smc.Text,
    tertiary = Smc.Success,
    onTertiary = Smc.OnBlue,
    background = Smc.Background,
    onBackground = Smc.Text,
    surface = Smc.Surface,
    onSurface = Smc.Text,
    surfaceVariant = Smc.SurfaceHigh,
    onSurfaceVariant = Smc.Muted,
    surfaceContainerLowest = Smc.Surface,
    surfaceContainerLow = Smc.Surface,
    surfaceContainer = Smc.Surface,
    surfaceContainerHigh = Smc.Surface,
    surfaceContainerHighest = Smc.SurfaceHigh,
    outline = Smc.BorderStrong,
    outlineVariant = Smc.Border,
)

private val SmcTypography = Typography().let { base ->
    fun TextStyle.jakarta() = copy(fontFamily = Jakarta)
    base.copy(
        displayLarge = base.displayLarge.jakarta(),
        displayMedium = base.displayMedium.jakarta(),
        displaySmall = base.displaySmall.jakarta(),
        headlineLarge = base.headlineLarge.jakarta(),
        headlineMedium = base.headlineMedium.jakarta(),
        headlineSmall = base.headlineSmall.jakarta(),
        titleLarge = base.titleLarge.jakarta(),
        titleMedium = base.titleMedium.jakarta(),
        titleSmall = base.titleSmall.jakarta(),
        bodyLarge = base.bodyLarge.jakarta().copy(fontSize = 16.sp),
        bodyMedium = base.bodyMedium.jakarta(),
        bodySmall = base.bodySmall.jakarta(),
        labelLarge = base.labelLarge.jakarta(),
        labelMedium = base.labelMedium.jakarta(),
        labelSmall = base.labelSmall.jakarta(),
    )
}

@Composable
fun SpotMyCarTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = LightColors,
        typography = SmcTypography,
        content = content,
    )
}
