package app.pwdr.map

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.util.LruCache
import app.pwdr.social.Avatar
import org.maplibre.android.maps.Style

/** Zeichnet [AvatarArt] auf einen Android-Canvas. */
private class CanvasPen(private val c: Canvas) : Pen {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    private fun fillPaint(color: Int) = p.apply { style = Paint.Style.FILL; this.color = color }
    private fun strokePaint(color: Int, width: Float) = p.apply { style = Paint.Style.STROKE; this.color = color; strokeWidth = width }

    override fun circle(x: Float, y: Float, r: Float, color: Int) = c.drawCircle(x, y, r, fillPaint(color))
    override fun ring(x: Float, y: Float, r: Float, width: Float, color: Int) = c.drawCircle(x, y, r, strokePaint(color, width))
    override fun oval(l: Float, t: Float, r: Float, b: Float, color: Int) = c.drawOval(RectF(l, t, r, b), fillPaint(color))
    override fun rect(l: Float, t: Float, r: Float, b: Float, radius: Float, color: Int) =
        c.drawRoundRect(RectF(l, t, r, b), radius, radius, fillPaint(color))
    override fun line(x1: Float, y1: Float, x2: Float, y2: Float, width: Float, color: Int) =
        c.drawLine(x1, y1, x2, y2, strokePaint(color, width))
    override fun fill(path: PathSpec, color: Int) = c.drawPath(path.toPath(), fillPaint(color))
    override fun stroke(path: PathSpec, width: Float, color: Int) = c.drawPath(path.toPath(), strokePaint(color, width))
    override fun clipCircle(x: Float, y: Float, r: Float, block: () -> Unit) {
        c.save()
        c.clipPath(Path().apply { addCircle(x, y, r, Path.Direction.CW) })
        block()
        c.restore()
    }

    private fun PathSpec.toPath() = Path().also { out ->
        ops.forEach {
            when (it) {
                is PathSpec.Move -> out.moveTo(it.x, it.y)
                is PathSpec.Line -> out.lineTo(it.x, it.y)
                is PathSpec.Quad -> out.quadTo(it.cx, it.cy, it.x, it.y)
                is PathSpec.Cubic -> out.cubicTo(it.c1x, it.c1y, it.c2x, it.c2y, it.x, it.y)
                PathSpec.Close -> out.close()
            }
        }
    }
}

internal object AvatarIcons {
    /** Grösse auf der Karte und in Listen, in dp. */
    const val MAP_DP = 40f

    private val cache = LruCache<String, Bitmap>(48)

    private fun parse(color: String): Int = try {
        android.graphics.Color.parseColor(color)
    } catch (e: IllegalArgumentException) {
        0xFF4CC9F0.toInt()
    }

    /** Figur in Profilfarbe, [px] Pixel gross. Wird zwischengespeichert. */
    fun bitmap(avatarKey: String?, color: String, px: Int): Bitmap {
        val key = "${Avatar.imageName(avatarKey, color)}@$px"
        cache.get(key)?.let { return it }
        val bmp = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.scale(px / AvatarArt.SIZE, px / AvatarArt.SIZE)
        AvatarArt.draw(CanvasPen(c), Avatar.of(avatarKey), parse(color))
        cache.put(key, bmp)
        return bmp
    }

    /**
     * Legt das Bild für Figur und Farbe in den Kartenstil, falls es dort noch fehlt, und gibt seinen Namen zurück.
     * Die Bitmap hat die Dichte des Geräts, MapLibre zeigt sie deshalb [MAP_DP] gross.
     */
    fun ensureInStyle(style: Style, avatarKey: String?, color: String, density: Float): String {
        val name = Avatar.imageName(avatarKey, color)
        if (style.getImage(name) == null) style.addImage(name, bitmap(avatarKey, color, (MAP_DP * density).toInt()))
        return name
    }
}
