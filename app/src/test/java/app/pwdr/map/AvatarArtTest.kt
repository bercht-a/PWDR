package app.pwdr.map

import app.pwdr.social.Avatar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.awt.BasicStroke
import java.awt.Color
import java.awt.Graphics2D
import java.awt.RenderingHints
import java.awt.geom.Ellipse2D
import java.awt.geom.Line2D
import java.awt.geom.Path2D
import java.awt.geom.RoundRectangle2D
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO

/** Zeichnet die Figuren mit Java2D. Die Bilder landen in build/avatar-preview, zum Ansehen ohne Gerät. */
class AvatarArtTest {
    private class AwtPen(private val g: Graphics2D) : Pen {
        private fun col(c: Int) = Color(c, true)
        override fun circle(x: Float, y: Float, r: Float, color: Int) = oval(x - r, y - r, x + r, y + r, color)
        override fun ring(x: Float, y: Float, r: Float, width: Float, color: Int) {
            g.color = col(color); g.stroke = BasicStroke(width)
            g.draw(Ellipse2D.Float(x - r, y - r, 2 * r, 2 * r))
        }
        override fun oval(l: Float, t: Float, r: Float, b: Float, color: Int) {
            g.color = col(color); g.fill(Ellipse2D.Float(l, t, r - l, b - t))
        }
        override fun rect(l: Float, t: Float, r: Float, b: Float, radius: Float, color: Int) {
            g.color = col(color); g.fill(RoundRectangle2D.Float(l, t, r - l, b - t, 2 * radius, 2 * radius))
        }
        override fun line(x1: Float, y1: Float, x2: Float, y2: Float, width: Float, color: Int) {
            g.color = col(color); g.stroke = BasicStroke(width, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
            g.draw(Line2D.Float(x1, y1, x2, y2))
        }
        private fun shape(p: PathSpec) = Path2D.Float().apply {
            p.ops.forEach {
                when (it) {
                    is PathSpec.Move -> moveTo(it.x, it.y)
                    is PathSpec.Line -> lineTo(it.x, it.y)
                    is PathSpec.Quad -> quadTo(it.cx, it.cy, it.x, it.y)
                    is PathSpec.Cubic -> curveTo(it.c1x, it.c1y, it.c2x, it.c2y, it.x, it.y)
                    PathSpec.Close -> closePath()
                }
            }
        }
        override fun clipCircle(x: Float, y: Float, r: Float, block: () -> Unit) {
            val old = g.clip
            g.clip(Ellipse2D.Float(x - r, y - r, 2 * r, 2 * r))
            block()
            g.clip = old
        }
        override fun fill(path: PathSpec, color: Int) { g.color = col(color); g.fill(shape(path)) }
        override fun stroke(path: PathSpec, width: Float, color: Int) {
            g.color = col(color); g.stroke = BasicStroke(width, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
            g.draw(shape(path))
        }
    }

    private fun render(avatar: Avatar, accent: Int, scale: Float = 2f): BufferedImage {
        val px = (AvatarArt.SIZE * scale).toInt()
        val img = BufferedImage(px, px, BufferedImage.TYPE_INT_ARGB)
        val g = img.createGraphics()
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g.scale(scale.toDouble(), scale.toDouble())
        AvatarArt.draw(AwtPen(g), avatar, accent)
        g.dispose()
        return img
    }

    @Test
    fun everyAvatarDrawsInsideTheBadge() {
        System.setProperty("java.awt.headless", "true")
        val colors = listOf(0xFF4CC9F0.toInt(), 0xFFFF5A5F.toInt(), 0xFFFFD23F.toInt(), 0xFFB388FF.toInt())
        val dir = File("build/avatar-preview").apply { mkdirs() }
        val sheet = BufferedImage(224 * Avatar.entries.size, 224 * colors.size, BufferedImage.TYPE_INT_ARGB)
        val sg = sheet.createGraphics()
        Avatar.entries.forEachIndexed { i, a ->
            colors.forEachIndexed { j, c ->
                val img = render(a, c)
                // Ecken ausserhalb der Plakette bleiben durchsichtig
                assertEquals(0, img.getRGB(2, 2) ushr 24)
                // Die Figur malt mehr als nur die Plakette: Mitte ist nicht nur Schnee
                val distinct = (60..164 step 4).flatMap { x -> (40..180 step 4).map { y -> img.getRGB(x, y) } }.toSet()
                assertTrue("${a.key} hat kaum Inhalt", distinct.size > 12)
                sg.drawImage(img, i * 224, j * 224, null)
            }
        }
        sg.dispose()
        ImageIO.write(sheet, "png", File(dir, "avatars.png"))
    }

    @Test
    fun shadeLightensAndDarkens() {
        assertEquals(0xFFFFFFFF.toInt(), AvatarArt.shade(0xFF000000.toInt(), 1f))
        assertEquals(0xFF000000.toInt(), AvatarArt.shade(0xFFFFFFFF.toInt(), -1f))
        assertEquals(0x80406080.toInt(), AvatarArt.shade(0x80406080.toInt(), 0f))
    }
}
