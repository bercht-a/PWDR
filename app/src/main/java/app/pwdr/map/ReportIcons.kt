package app.pwdr.map

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF

internal const val APRES_ICON = "apres-icon"
internal const val LUNCH_ICON = "lunch-icon"

/** Runde Plakette in warmem Weiss mit dunklem Rand, wie die Punkte der anderen Meldungen. Gibt den Massstab zurück. */
private fun badge(c: Canvas, size: Int, p: Paint): Float {
    val u = size / 112f
    p.style = Paint.Style.FILL
    p.color = 0xFFFFF1DC.toInt()
    c.drawCircle(56f * u, 56f * u, 52f * u, p)
    p.style = Paint.Style.STROKE
    p.strokeWidth = 5f * u
    p.color = 0xFF0E1317.toInt()
    c.drawCircle(56f * u, 56f * u, 52f * u, p)
    return u
}

/**
 * Bierglas mit Schaumkrone als Kartensymbol für Après-Ski: Plakette, Glas mit Henkel, Bier mit Bläschen und Schaum.
 * Wird einmal gezeichnet und als Bild in den Kartenstil gelegt.
 */
internal fun apresIcon(size: Int = 112): Bitmap {
    val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    val p = Paint(Paint.ANTI_ALIAS_FLAG)
    val u = badge(c, size, p)

    // Henkel rechts
    p.style = Paint.Style.STROKE
    p.strokeWidth = 7f * u
    p.strokeCap = Paint.Cap.ROUND
    p.color = 0xFFB0BEC5.toInt()
    c.drawRoundRect(RectF(64f * u, 46f * u, 84f * u, 76f * u), 9f * u, 9f * u, p)

    // Glas (leicht konisch) mit Bier
    p.style = Paint.Style.FILL
    p.color = 0xFFF4A300.toInt()
    val glass = Path().apply {
        moveTo(34f * u, 38f * u)
        lineTo(70f * u, 38f * u)
        lineTo(67f * u, 84f * u)
        quadTo(66.5f * u, 88f * u, 62f * u, 88f * u)
        lineTo(42f * u, 88f * u)
        quadTo(37.5f * u, 88f * u, 37f * u, 84f * u)
        close()
    }
    c.drawPath(glass, p)
    // Glanz links
    p.color = 0x66FFFFFF
    c.drawRoundRect(RectF(40f * u, 46f * u, 45f * u, 80f * u), 2.5f * u, 2.5f * u, p)
    // Bläschen
    p.color = 0xCCFFE8A3.toInt()
    c.drawCircle(55f * u, 72f * u, 2.6f * u, p)
    c.drawCircle(61f * u, 62f * u, 2.0f * u, p)
    c.drawCircle(52f * u, 56f * u, 1.8f * u, p)
    // Glasrand
    p.style = Paint.Style.STROKE
    p.strokeWidth = 3f * u
    p.color = 0xFF8A6200.toInt()
    c.drawPath(glass, p)

    // Schaumkrone über den Rand hinaus
    p.style = Paint.Style.FILL
    p.color = 0xFFFFFFFF.toInt()
    c.drawOval(RectF(30f * u, 30f * u, 50f * u, 46f * u), p)
    c.drawOval(RectF(44f * u, 24f * u, 64f * u, 42f * u), p)
    c.drawOval(RectF(56f * u, 30f * u, 74f * u, 46f * u), p)
    c.drawRect(RectF(36f * u, 38f * u, 68f * u, 46f * u), p)
    p.style = Paint.Style.STROKE
    p.strokeWidth = 2f * u
    p.color = 0xFFD9C6AE.toInt()
    c.drawArc(RectF(30f * u, 30f * u, 74f * u, 50f * u), 20f, 140f, false, p)

    return bmp
}

/** Burger als Kartensymbol für Mittagessen: Brötchen mit Sesam, Salat, Käse, Fleisch, Boden. */
internal fun lunchIcon(size: Int = 112): Bitmap {
    val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    val p = Paint(Paint.ANTI_ALIAS_FLAG)
    val u = badge(c, size, p)
    p.style = Paint.Style.FILL

    // Oberes Brötchen (Kuppel)
    p.color = 0xFFE09A3E.toInt()
    c.drawArc(RectF(24f * u, 24f * u, 88f * u, 72f * u), 180f, 180f, true, p)
    // Sesam
    p.color = 0xFFFFF4D6.toInt()
    for ((x, y) in listOf(42f to 36f, 56f to 31f, 70f to 36f, 49f to 43f, 63f to 43f)) {
        c.drawOval(RectF((x - 3f) * u, (y - 1.8f) * u, (x + 3f) * u, (y + 1.8f) * u), p)
    }
    // Salat: gewellte grüne Kante
    p.color = 0xFF4CAF50.toInt()
    val lettuce = Path().apply {
        moveTo(22f * u, 50f * u)
        var x = 22f
        var up = true
        while (x < 90f) {
            quadTo((x + 4f) * u, (if (up) 58f else 52f) * u, (x + 8f) * u, 54f * u)
            x += 8f
            up = !up
        }
        lineTo(90f * u, 50f * u)
        close()
    }
    c.drawPath(lettuce, p)
    // Käse mit Ecke, die herunterhängt
    p.color = 0xFFFFC93C.toInt()
    val cheese = Path().apply {
        moveTo(26f * u, 54f * u)
        lineTo(86f * u, 54f * u)
        lineTo(86f * u, 58f * u)
        lineTo(70f * u, 58f * u)
        lineTo(64f * u, 66f * u)
        lineTo(58f * u, 58f * u)
        lineTo(26f * u, 58f * u)
        close()
    }
    c.drawPath(cheese, p)
    // Fleisch
    p.color = 0xFF6D3B1F.toInt()
    c.drawRoundRect(RectF(24f * u, 58f * u, 88f * u, 70f * u), 6f * u, 6f * u, p)
    // Unteres Brötchen
    p.color = 0xFFD08A34.toInt()
    c.drawRoundRect(RectF(26f * u, 72f * u, 86f * u, 84f * u), 6f * u, 6f * u, p)

    return bmp
}
