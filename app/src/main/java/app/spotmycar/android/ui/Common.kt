package app.spotmycar.android.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.spotmycar.android.R
import app.spotmycar.android.ui.theme.Jakarta
import app.spotmycar.android.ui.theme.Smc
import app.spotmycar.android.util.Photos
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/*
 * Les briques visuelles de l'identité marocaine : cartes ivoire arrondies,
 * boutons bleu signal ou cuivre à dégradé très doux, contour fin, ombre légère.
 */

val SmcShape = RoundedCornerShape(16.dp)
val SmcCardShape = RoundedCornerShape(20.dp)
val SmcBigCardShape = RoundedCornerShape(24.dp)
val SmcPillShape = RoundedCornerShape(999.dp)

/** Ombre légère des cartes. */
fun Modifier.softShadow(shape: androidx.compose.ui.graphics.Shape = SmcCardShape, elevation: Dp = 6.dp): Modifier =
    shadow(elevation, shape, clip = false, ambientColor = Color(0x33102B4E), spotColor = Color(0x33102B4E))

/** Petit titre de section : « Étage », « Places précédentes »… */
@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier, color: Color = Smc.Muted) {
    Text(
        text = text,
        modifier = modifier,
        color = color,
        fontFamily = Jakarta,
        fontSize = 14.sp,
        fontWeight = FontWeight.SemiBold,
    )
}

/**
 * Grand titre d'écran. Le nom et les tailles demandées viennent de l'ancien
 * style (police condensée) : Plus Jakarta Sans est plus large, on réduit.
 */
@Composable
fun CondensedTitle(
    text: String,
    modifier: Modifier = Modifier,
    size: TextUnit = 40.sp,
    color: Color = Smc.Text,
    textAlign: TextAlign? = null,
) {
    val shown = (size.value * 0.68f).coerceIn(20f, 30f).sp
    Text(
        text = text,
        modifier = modifier,
        color = color,
        fontFamily = Jakarta,
        fontWeight = FontWeight.ExtraBold,
        fontSize = shown,
        lineHeight = shown * 1.2f,
        textAlign = textAlign,
    )
}

/** Titre de barre d'écran : « Retour à la voiture », « Confirmez l'étage »… */
@Composable
fun BarTitle(text: String, modifier: Modifier = Modifier, color: Color = Smc.Text) {
    Text(
        text = text,
        modifier = modifier,
        color = color,
        fontFamily = Jakarta,
        fontWeight = FontWeight.Bold,
        fontSize = 18.sp,
        maxLines = 1,
    )
}

/** Le logo en toutes lettres : « SpotMy » puis « Car » en cuivre (jamais inversé en arabe). */
@Composable
fun Wordmark(size: TextUnit, modifier: Modifier = Modifier, onNight: Boolean = false) {
    Text(
        text = buildAnnotatedString {
            append("SpotMy")
            withStyle(SpanStyle(color = if (onNight) Smc.Copper else Smc.CopperDeep)) { append("Car") }
        },
        modifier = modifier,
        color = if (onNight) Smc.OnNight else Smc.Text,
        fontFamily = Jakarta,
        fontWeight = FontWeight.ExtraBold,
        fontSize = size,
        maxLines = 1,
    )
}

/** Le symbole : la voiture seule et ses deux ondes de repérage, sur fond bleu nuit. */
@Composable
fun BrandMark(width: Dp, modifier: Modifier = Modifier) {
    Box(modifier = modifier.size(width = width, height = width * (68f / 96f))) {
        Image(painter = painterResource(R.drawable.logo_car), contentDescription = null, modifier = Modifier.fillMaxSize())
        Image(painter = painterResource(R.drawable.logo_signal), contentDescription = null, modifier = Modifier.fillMaxSize())
    }
}

/** Le slogan officiel, le même dans toutes les langues ; toujours secondaire sous le nom. */
@Composable
fun Slogan(modifier: Modifier = Modifier) {
    Text(
        text = stringResource(R.string.splash_tagline),
        modifier = modifier,
        color = Smc.Gold,
        fontFamily = Jakarta,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        textAlign = TextAlign.Center,
        // Le slogan est en anglais partout : en arabe, son point reste à la fin.
        style = TextStyle(textDirection = TextDirection.Ltr),
    )
}

/** Le bouton principal (un seul par écran) : bleu signal pour garer, cuivre ([find]) pour retrouver. */
@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: Painter? = null,
    find: Boolean = false,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 54.dp)
            .shadow(3.dp, SmcShape, clip = false)
            .clip(SmcShape)
            .background(if (find) Smc.CopperGradient else Smc.BlueGradient)
            .border(1.dp, Smc.Ivory.copy(alpha = 0.16f), SmcShape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(painter = icon, contentDescription = null, tint = Smc.OnBlue, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
        }
        Text(
            text = text,
            color = Smc.OnBlue,
            fontFamily = Jakarta,
            fontWeight = FontWeight.SemiBold,
            fontSize = 16.sp,
            textAlign = TextAlign.Center,
        )
    }
}

/** Bouton secondaire : fond blanc, contour fin. */
@Composable
fun GhostButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: Painter? = null,
    textColor: Color = Smc.Muted,
) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier.heightIn(min = 48.dp),
        shape = SmcShape,
        border = BorderStroke(1.dp, Smc.BorderStrong),
        colors = ButtonDefaults.outlinedButtonColors(containerColor = Smc.Surface, contentColor = textColor),
    ) {
        if (icon != null) {
            Icon(painter = icon, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(10.dp))
        }
        Text(text = text, fontFamily = Jakarta, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
    }
}

/** Bouton de choix (niveau, zone) : bleu quand il est choisi, blanc sinon. */
@Composable
fun ChoiceButton(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        onClick = onClick,
        modifier = modifier.heightIn(min = 50.dp),
        shape = RoundedCornerShape(14.dp),
        color = if (selected) Smc.Blue else Smc.Surface,
        contentColor = if (selected) Smc.OnBlue else Smc.Text,
        border = BorderStroke(1.dp, if (selected) Smc.Blue else Smc.Border),
        shadowElevation = if (selected) 6.dp else 1.dp,
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text(
                text = label,
                fontFamily = Jakarta,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
            )
        }
    }
}

/** Carte blanche arrondie, avec une ombre douce. */
@Composable
fun SmcCard(
    modifier: Modifier = Modifier,
    padding: Dp = 16.dp,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = modifier
            .softShadow()
            .clip(SmcCardShape)
            .background(Smc.Surface)
            .padding(padding),
    ) { content() }
}

/** Une ligne « libellé ... valeur », séparée de la suivante par un trait fin. */
@Composable
fun InfoRow(label: String, value: String, divider: Boolean = true) {
    Column {
        Row(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
            Text(text = label, color = Smc.Muted, fontSize = 13.sp, modifier = Modifier.weight(1f))
            Spacer(Modifier.width(12.dp))
            Text(text = value, color = Smc.Text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.End)
        }
        if (divider) HorizontalDivider(color = Smc.Border, modifier = Modifier.padding(top = 4.dp))
    }
}

/** Interrupteur bleu. */
@Composable
fun SmcSwitch(checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        colors = SwitchDefaults.colors(
            checkedThumbColor = Smc.OnBlue,
            checkedTrackColor = Smc.Blue,
            checkedBorderColor = Smc.Blue,
            uncheckedThumbColor = Smc.Surface,
            uncheckedTrackColor = Smc.Off,
            uncheckedBorderColor = Smc.Off,
        ),
    )
}

/** Petite tuile carrée arrondie avec une icône (lignes de signaux, de récapitulatif). */
@Composable
fun IconTile(
    icon: Painter,
    modifier: Modifier = Modifier,
    background: Color = Smc.SurfaceHigh,
    tint: Color = Smc.Blue,
    size: Dp = 34.dp,
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(10.dp))
            .background(background),
        contentAlignment = Alignment.Center,
    ) {
        Icon(painter = icon, contentDescription = null, tint = tint, modifier = Modifier.size(size * 0.58f))
    }
}

/** Étiquette en pilule : « Voiture enregistrée », « Direction fiable »… */
@Composable
fun Pill(text: String, background: Color, color: Color, modifier: Modifier = Modifier, dot: Color? = null) {
    Row(
        modifier = modifier
            .clip(SmcPillShape)
            .background(background)
            .padding(horizontal = 11.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (dot != null) {
            Dot(color = dot, size = 7.dp)
            Spacer(Modifier.width(6.dp))
        }
        Text(text = text, color = color, fontFamily = Jakarta, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    }
}

/** Fond hachuré du prototype, utilisé quand il n'y a pas encore de photo. */
fun Modifier.hatched(stripe: Dp = 12.dp): Modifier = drawBehind {
    drawRect(Smc.Hatch1)
    val step = stripe.toPx()
    clipRect {
        var x = -size.height
        var odd = false
        while (x < size.width + size.height) {
            if (odd) {
                val path = Path().apply {
                    moveTo(x, 0f)
                    lineTo(x + step, 0f)
                    lineTo(x + step + size.height, size.height)
                    lineTo(x + size.height, size.height)
                    close()
                }
                drawPath(path, Smc.Hatch2)
            }
            odd = !odd
            x += step
        }
    }
}

/** Zone photo vide : hachures, icône appareil photo et une courte légende. */
@Composable
fun PhotoPlaceholder(caption: String, modifier: Modifier = Modifier, dashed: Boolean = false) {
    Column(
        modifier = modifier
            .clip(SmcCardShape)
            .hatched()
            .border(1.dp, if (dashed) Smc.BorderStrong else Smc.Border, SmcCardShape),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_camera),
            contentDescription = null,
            tint = Smc.Faint,
            modifier = Modifier.size(28.dp),
        )
        Spacer(Modifier.height(10.dp))
        SectionLabel(text = caption, color = Smc.Dim)
    }
}

/** Affiche la photo de la place (chargée hors de l'écran pour ne pas le figer). */
@Composable
fun SpotPhoto(
    path: String,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
) {
    val bitmap by produceState<ImageBitmap?>(initialValue = null, key1 = path) {
        value = withContext(Dispatchers.IO) { Photos.load(path, 1600)?.asImageBitmap() }
    }
    val loaded = bitmap
    if (loaded != null) {
        Image(
            bitmap = loaded,
            contentDescription = stringResource(R.string.photo_description),
            modifier = modifier,
            contentScale = contentScale,
        )
    } else {
        Box(modifier = modifier.hatched())
    }
}

/** Pastille ronde de couleur. */
@Composable
fun Dot(color: Color, size: Dp = 8.dp) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(color),
    )
}

/** Barre du haut avec un bouton à gauche, un titre au centre et une place libre à droite. */
@Composable
fun TopBar(
    title: String,
    start: @Composable RowScope.() -> Unit,
    end: @Composable RowScope.() -> Unit = { Spacer(Modifier.width(56.dp)) },
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(modifier = Modifier.width(80.dp), verticalAlignment = Alignment.CenterVertically) { start() }
        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) { BarTitle(title) }
        Row(
            modifier = Modifier.width(80.dp),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) { end() }
    }
}

/**
 * Les ondes de repérage autour de la voiture.
 * [inward] faux : elles partent du centre (on se gare) ; vrai : elles y reviennent (on cherche).
 * [animate] vrai seulement pendant que le téléphone mesure vraiment quelque chose :
 * aucune animation décorative ne tourne en boucle.
 */
@Composable
fun PinRings(
    inward: Boolean,
    modifier: Modifier = Modifier,
    color: Color = Smc.Blue,
    animate: Boolean = false,
    center: @Composable () -> Unit = {},
) {
    val progress = if (animate) ringsProgress() else 0.12f
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawRings(progress = progress, inward = inward, color = color)
        }
        center()
    }
}

@Composable
private fun ringsProgress(): Float {
    val transition = rememberInfiniteTransition(label = "rings")
    val progress by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(durationMillis = 2600, easing = LinearEasing), RepeatMode.Restart),
        label = "rings-progress",
    )
    return progress
}

private fun DrawScope.drawRings(progress: Float, inward: Boolean, color: Color) {
    val outer = size.minDimension / 2f
    val inner = outer * 0.3f
    for (index in 0 until 4) {
        val raw = (progress + index / 4f) % 1f
        val p = if (inward) 1f - raw else raw
        val alpha = if (inward) raw * (1f - raw) * 2.4f else (1f - p) * 0.75f
        drawCircle(
            color = color.copy(alpha = alpha.coerceIn(0f, 1f)),
            radius = inner + (outer - inner) * p,
            center = Offset(size.width / 2f, size.height / 2f),
            style = Stroke(width = 2.dp.toPx()),
        )
    }
}
