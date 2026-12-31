package app.spotmycar.android.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Point
import android.graphics.RectF
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import app.spotmycar.android.BuildConfig
import app.spotmycar.android.R
import app.spotmycar.android.ui.theme.Smc
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Overlay
import java.io.File
import kotlin.math.atan2
import kotlin.math.hypot

/**
 * La carte du trajet pendant la recherche : les rues (OpenStreetMap), toi, la voiture,
 * des pas dessinés de toi jusqu'à elle, et les petits points du chemin déjà fait.
 *
 * La carte se cadre toute seule pour montrer toi ET la voiture ; on ne peut pas la
 * déplacer (rien à manipuler en marchant). Sans Internet ou en sous-sol, les rues
 * n'apparaissent pas, mais le trajet et les pas restent dessinés.
 */
@Composable
fun RouteMap(
    me: GeoPoint,
    accuracyMeters: Float,
    car: GeoPoint,
    /** Où pointe le téléphone, en degrés depuis le nord géographique (null sans boussole). */
    headingNorth: Float?,
    /** Le chemin déjà parcouru pendant cette recherche. */
    trail: List<GeoPoint>,
    reliable: Boolean,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val overlay = remember { RouteOverlay(context) }
    val framing = remember { Framing() }
    val mapView = remember {
        configureOsmdroid(context)
        MapView(context).apply {
            setTileSource(TileSourceFactory.MAPNIK)
            setMultiTouchControls(false)
            zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
            isTilesScaledToDpi = true
            minZoomLevel = 3.0
            maxZoomLevel = 19.0
            // Carte fixe : on regarde, on ne manipule pas.
            setOnTouchListener { _, _ -> true }
            overlays.add(overlay)
        }
    }

    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        mapView.onResume()
        onDispose {
            lifecycle.removeObserver(observer)
            mapView.onPause()
            mapView.onDetach()
        }
    }

    Box(modifier = modifier.clip(SmcCardShape)) {
        AndroidView(
            factory = { mapView },
            update = { view ->
                overlay.me = me
                overlay.accuracyMeters = accuracyMeters
                overlay.car = car
                overlay.headingNorth = headingNorth
                overlay.trail = trail
                overlay.reliable = reliable
                framing.frame(view, me, car)
                view.invalidate()
            },
        )
        // Mention obligatoire des données OpenStreetMap.
        Text(
            text = "© OpenStreetMap",
            color = Smc.Muted,
            fontSize = 10.sp,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(6.dp)
                .background(Color.White.copy(alpha = 0.8f))
                .padding(horizontal = 4.dp, vertical = 1.dp),
        )
    }
}

private fun configureOsmdroid(context: Context) {
    val config = Configuration.getInstance()
    config.load(context, context.getSharedPreferences("osmdroid", Context.MODE_PRIVATE))
    // Les serveurs OpenStreetMap demandent que chaque app s'identifie.
    config.userAgentValue = "SpotMyCar/${BuildConfig.VERSION_NAME} (${BuildConfig.APPLICATION_ID})"
    // Cache des images de carte dans le dossier privé de l'app (aucune autorisation de stockage).
    val base = File(context.cacheDir, "osmdroid")
    config.osmdroidBasePath = base
    config.osmdroidTileCache = File(base, "tiles")
}

/**
 * Recadre la carte quand c'est utile : au début, puis quand on s'est assez rapproché
 * pour zoomer davantage (pas à chaque mètre, sinon la carte « danse »).
 */
private class Framing {
    private var framedDistance = -1.0
    private var framedCar: GeoPoint? = null
    private var framedMe: GeoPoint? = null

    fun frame(view: MapView, me: GeoPoint, car: GeoPoint) {
        val distance = me.distanceToAsDouble(car)
        val lastMe = framedMe
        val needed = framedDistance < 0 ||
            framedCar != car ||
            distance < framedDistance * 0.7 ||
            distance > framedDistance * 1.3 ||
            (lastMe != null && lastMe.distanceToAsDouble(me) > maxOf(15.0, framedDistance * 0.25))
        if (!needed) return
        framedDistance = distance
        framedCar = car
        framedMe = me

        // Toujours au moins ~80 m de large, pour voir les rues autour.
        val pad = maxOf(40.0, distance * 0.25)
        val north = maxOf(me.latitude, car.latitude)
        val south = minOf(me.latitude, car.latitude)
        val east = maxOf(me.longitude, car.longitude)
        val west = minOf(me.longitude, car.longitude)
        val box = BoundingBox(
            GeoPoint(north, west).destinationPoint(pad, 0.0).latitude,
            GeoPoint(north, east).destinationPoint(pad, 90.0).longitude,
            GeoPoint(south, west).destinationPoint(pad, 180.0).latitude,
            GeoPoint(south, west).destinationPoint(pad, 270.0).longitude,
        )
        val apply = { view.zoomToBoundingBox(box, false, (24 * view.resources.displayMetrics.density).toInt()) }
        if (view.width > 0 && view.height > 0) {
            apply()
        } else {
            view.addOnFirstLayoutListener { _, _, _, _, _ -> apply() }
        }
    }
}

/** Ce qui est dessiné par-dessus les rues. */
private class RouteOverlay(context: Context) : Overlay() {
    var me: GeoPoint? = null
    var accuracyMeters: Float = 0f
    var car: GeoPoint? = null
    var headingNorth: Float? = null
    var trail: List<GeoPoint> = emptyList()
    var reliable: Boolean = true

    private val density = context.resources.displayMetrics.density
    /** Bleu signal pour vous, cuivre pour le chemin et la voiture. */
    private val blue = 0xFF126A9C.toInt()
    private val copper = 0xFF9C5016.toInt()
    private val carIcon = ContextCompat.getDrawable(context, R.drawable.ic_car)?.mutate()?.apply { setTint(0xFFFFFFFF.toInt()) }

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val a = Point()
    private val b = Point()

    override fun draw(canvas: Canvas, mapView: MapView, shadow: Boolean) {
        if (shadow) return
        val me = me ?: return
        val car = car ?: return
        val projection = mapView.projection

        // 1. Le chemin déjà fait : de petits points discrets.
        fill.color = 0x66465672
        trail.forEach { point ->
            projection.toPixels(point, a)
            canvas.drawCircle(a.x.toFloat(), a.y.toFloat(), 2.5f * density, fill)
        }

        projection.toPixels(me, a)
        projection.toPixels(car, b)
        val ax = a.x.toFloat()
        val ay = a.y.toFloat()
        val bx = b.x.toFloat()
        val by = b.y.toFloat()

        // 2. Les pas, de toi jusqu'à la voiture : cuivre franc près de toi, plus clair vers la voiture.
        val dx = bx - ax
        val dy = by - ay
        val length = hypot(dx, dy)
        val spacing = 20f * density
        val count = (length / spacing).toInt().coerceAtMost(60)
        if (count >= 2) {
            val ux = dx / length
            val uy = dy / length
            val angle = Math.toDegrees(atan2(dy, dx).toDouble()).toFloat() + 90f
            for (i in 1 until count) {
                val t = i / count.toFloat()
                // On s'arrête avant le marqueur de la voiture.
                if (length * (1f - t) < 22f * density) break
                val side = if (i % 2 == 0) -1f else 1f
                val x = ax + dx * t - uy * side * 4f * density
                val y = ay + dy * t + ux * side * 4f * density
                val alpha = ((1f - 0.55f * t) * (if (reliable) 1f else 0.6f) * 255).toInt()
                fill.color = (alpha shl 24) or (copper and 0x00FFFFFF)
                drawFoot(canvas, x, y, angle + side * 8f)
            }
        }

        // 3. Toi : la zone d'incertitude, le cône de direction, puis le point bleu.
        val edge = Point()
        projection.toPixels(me.destinationPoint(accuracyMeters.toDouble(), 0.0), edge)
        val radius = hypot((edge.x - a.x).toFloat(), (edge.y - a.y).toFloat())
        if (radius > 10f * density) {
            fill.color = 0x22126A9C
            canvas.drawCircle(ax, ay, radius, fill)
        }
        headingNorth?.let { heading ->
            fill.color = 0x55126A9C
            val r = 34f * density
            // Carte orientée nord en haut : 0° (nord) = -90° pour Android.
            canvas.drawArc(RectF(ax - r, ay - r, ax + r, ay + r), heading - 90f - 25f, 50f, true, fill)
        }
        fill.color = 0xFFFFFFFF.toInt()
        canvas.drawCircle(ax, ay, 9f * density, fill)
        fill.color = blue
        canvas.drawCircle(ax, ay, 6.5f * density, fill)

        // 4. La voiture : un rond cuivre avec une voiture blanche.
        val carRadius = 17f * density
        fill.color = copper
        canvas.drawCircle(bx, by, carRadius, fill)
        stroke.color = 0xFFFFFFFF.toInt()
        stroke.strokeWidth = 3f * density
        canvas.drawCircle(bx, by, carRadius, stroke)
        carIcon?.let { icon ->
            val half = (11f * density).toInt()
            icon.setBounds(b.x - half, b.y - half, b.x + half, b.y + half)
            icon.draw(canvas)
        }
    }

    /** Une empreinte (plante + talon), tournée vers la voiture. */
    private fun drawFoot(canvas: Canvas, x: Float, y: Float, degrees: Float) {
        val w = 6f * density
        val h = 9.5f * density
        val heel = 2.6f * density
        canvas.save()
        canvas.rotate(degrees, x, y)
        canvas.drawOval(RectF(x - w / 2f, y - h / 2f, x + w / 2f, y + h / 2f), fill)
        canvas.drawCircle(x, y + h / 2f + heel + 1f * density, heel, fill)
        canvas.restore()
    }
}
