package app.spotmycar.android.util

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import app.spotmycar.android.R
import app.spotmycar.android.data.FindSession
import java.io.File

/**
 * L'image « record » à partager après avoir retrouvé sa voiture (format story 4:5).
 * Elle ne montre QUE des chiffres (temps, pas, durée garée) : jamais l'endroit.
 */
object VictoryCard {
    private const val W = 1080
    private const val H = 1350

    fun share(context: Context, result: FindSession.Result) {
        val file = try {
            render(context, result)
        } catch (e: Exception) {
            null
        }
        val text = context.getString(R.string.victory_share_text, headline(context, result)) +
            "\n" + context.getString(R.string.victory_share_link)

        val send = Intent(Intent.ACTION_SEND).apply {
            putExtra(Intent.EXTRA_TEXT, text)
            if (file != null) {
                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, uri)
                clipData = ClipData.newRawUri(null, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } else {
                type = "text/plain"
            }
        }
        val chooser = Intent.createChooser(send, context.getString(R.string.victory_share))
        if (context !is android.app.Activity) chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(chooser)
        } catch (e: Exception) {
            // Aucune app de partage : rien à faire.
        }
    }

    /** « en 2 min » / « en 140 pas » : la phrase qui donne envie, pour le texte du partage. */
    fun headline(context: Context, result: FindSession.Result): String {
        val search = result.searchMillis
        return if (search != null) {
            context.getString(R.string.victory_in, shortDuration(context, search))
        } else {
            context.getString(R.string.victory_found_again)
        }
    }

    /** « 45 s », « 2 min 10 », « 1 h 05 ». */
    fun shortDuration(context: Context, millis: Long): String {
        val seconds = (millis / 1_000L).coerceAtLeast(1L)
        return when {
            seconds < 60 -> context.getString(R.string.victory_seconds, seconds.toInt())
            seconds < 3_600 -> {
                val m = (seconds / 60).toInt()
                val s = (seconds % 60).toInt()
                if (m >= 10 || s == 0) context.getString(R.string.duration_m, m)
                else context.getString(R.string.victory_min_sec, m, s)
            }
            else -> SpotText.duration(context, millis)
        }
    }

    /** La ligne fierté : record, « plus rapide que… », ou première fois. */
    fun brag(context: Context, result: FindSession.Result): String? = when {
        result.isRecord -> context.getString(R.string.victory_record)
        (result.fasterThanPercent ?: 0) >= 50 ->
            context.getString(R.string.victory_faster_than, result.fasterThanPercent ?: 0)
        result.isFirst -> context.getString(R.string.victory_first)
        else -> null
    }

    private fun render(context: Context, result: FindSession.Result): File {
        val bitmap = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val bold = font(context, R.font.plus_jakarta_sans_extra_bold, Typeface.DEFAULT_BOLD)
        val semi = font(context, R.font.plus_jakarta_sans_semi_bold, Typeface.DEFAULT_BOLD)
        val regular = font(context, R.font.plus_jakarta_sans_regular, Typeface.DEFAULT)

        // Fond : dégradé bleu nuit de l'app.
        val bg = Paint().apply {
            shader = LinearGradient(0f, 0f, W.toFloat(), H.toFloat(), 0xFF1B3D68.toInt(), 0xFF0A1D36.toInt(), Shader.TileMode.CLAMP)
        }
        canvas.drawRect(0f, 0f, W.toFloat(), H.toFloat(), bg)

        // La voiture, phares allumés.
        val cx = W / 2f
        val carTop = 170f
        val carSize = 300f
        val glow = Paint(Paint.ANTI_ALIAS_FLAG)
        for (dx in listOf(-0.229f, 0.229f)) {
            val gx = cx + dx * carSize
            val gy = carTop + carSize * (14.5f / 24f)
            glow.shader = RadialGradient(gx, gy, 150f, 0x99E9B96E.toInt(), 0x00E9B96E, Shader.TileMode.CLAMP)
            canvas.drawCircle(gx, gy, 150f, glow)
        }
        ContextCompat.getDrawable(context, R.drawable.ic_car)?.mutate()?.let { car ->
            car.setTint(0xFFF7F2E8.toInt())
            car.setBounds((cx - carSize / 2).toInt(), carTop.toInt(), (cx + carSize / 2).toInt(), (carTop + carSize).toInt())
            car.draw(canvas)
        }

        val center = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; color = 0xFFF7F2E8.toInt() }

        center.typeface = bold
        center.textSize = 112f
        canvas.drawText(context.getString(R.string.arrived_title), cx, 610f, center)

        center.typeface = regular
        center.textSize = 44f
        center.color = 0xD9F7F2E8.toInt()
        canvas.drawText(headline(context, result), cx, 690f, center)

        // Le bloc des chiffres.
        val box = RectF(80f, 760f, W - 80f, 1080f)
        canvas.drawRoundRect(box, 48f, 48f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x1FF7F2E8 })

        val stats = buildList {
            result.searchMillis?.let { add(shortDuration(context, it) to context.getString(R.string.victory_stat_search)) }
            result.steps?.let { add(it.toString() to context.getString(R.string.victory_stat_steps)) }
            add(SpotText.duration(context, result.parkedMillis) to context.getString(R.string.victory_stat_parked))
        }
        val col = box.width() / stats.size
        stats.forEachIndexed { i, (value, label) ->
            val x = box.left + col * i + col / 2
            center.color = 0xFFF7F2E8.toInt()
            center.typeface = bold
            center.textSize = fitSize(center, value, col - 30f, if (stats.size == 3) 64f else 76f)
            canvas.drawText(value, x, box.top + 140f, center)
            center.typeface = regular
            center.textSize = 34f
            center.color = 0xCCF7F2E8.toInt()
            canvas.drawText(label, x, box.top + 200f, center)
        }
        brag(context, result)?.let { line ->
            center.typeface = semi
            center.color = 0xFFE9B96E.toInt()
            center.textSize = fitSize(center, line, box.width() - 60f, 42f)
            canvas.drawText(line, cx, box.bottom - 45f, center)
        }

        // Signature.
        center.typeface = bold
        center.color = 0xFFF7F2E8.toInt()
        center.textSize = 56f
        // « SpotMy » en ivoire, « Car » en cuivre, l'ensemble centré.
        val start = cx - center.measureText("SpotMyCar") / 2f
        val signature = Paint(center).apply { textAlign = Paint.Align.LEFT }
        canvas.drawText("SpotMy", start, 1200f, signature)
        signature.color = 0xFFD98236.toInt()
        canvas.drawText("Car", start + center.measureText("SpotMy"), 1200f, signature)
        center.typeface = regular
        center.color = 0xCCF7F2E8.toInt()
        center.textSize = 34f
        canvas.drawText(context.getString(R.string.splash_tagline_short), cx, 1255f, center)

        val dir = File(context.filesDir, "share").apply { mkdirs() }
        val file = File(dir, "spotmycar-trouvee.png")
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bitmap.recycle()
        return file
    }

    /** Réduit la taille du texte jusqu'à ce qu'il tienne dans [maxWidth]. */
    private fun fitSize(paint: Paint, text: String, maxWidth: Float, start: Float): Float {
        var size = start
        paint.textSize = size
        while (size > 20f && paint.measureText(text) > maxWidth) {
            size -= 2f
            paint.textSize = size
        }
        return size
    }

    private fun font(context: Context, id: Int, fallback: Typeface): Typeface = try {
        ResourcesCompat.getFont(context, id) ?: fallback
    } catch (e: Exception) {
        fallback
    }
}
