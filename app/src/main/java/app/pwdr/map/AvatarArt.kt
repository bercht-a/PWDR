package app.pwdr.map

import app.pwdr.social.Avatar

/**
 * Zeichenfläche für die Figuren, in Einheiten eines 112 × 112 grossen Feldes. Auf dem Gerät zeichnet ein Android-Canvas
 * (AvatarIcons.kt), im Unit-Test Java2D. So lassen sich die Figuren ohne Gerät ansehen und prüfen.
 */
internal interface Pen {
    fun circle(x: Float, y: Float, r: Float, color: Int)
    fun ring(x: Float, y: Float, r: Float, width: Float, color: Int)
    fun oval(l: Float, t: Float, r: Float, b: Float, color: Int)
    fun rect(l: Float, t: Float, r: Float, b: Float, radius: Float, color: Int)
    /** Linie mit runden Enden. */
    fun line(x1: Float, y1: Float, x2: Float, y2: Float, width: Float, color: Int)
    fun fill(path: PathSpec, color: Int)
    /** Pfad als Linie mit runden Enden und Ecken. */
    fun stroke(path: PathSpec, width: Float, color: Int)
    /** Zeichnet [block] nur innerhalb des Kreises. */
    fun clipCircle(x: Float, y: Float, r: Float, block: () -> Unit)
}

/** Ein Pfad aus Strecken und Kurven, unabhängig von Android. */
internal class PathSpec {
    sealed interface Op
    data class Move(val x: Float, val y: Float) : Op
    data class Line(val x: Float, val y: Float) : Op
    data class Quad(val cx: Float, val cy: Float, val x: Float, val y: Float) : Op
    data class Cubic(val c1x: Float, val c1y: Float, val c2x: Float, val c2y: Float, val x: Float, val y: Float) : Op
    data object Close : Op

    val ops = mutableListOf<Op>()
    fun m(x: Float, y: Float) = apply { ops += Move(x, y) }
    fun l(x: Float, y: Float) = apply { ops += Line(x, y) }
    fun q(cx: Float, cy: Float, x: Float, y: Float) = apply { ops += Quad(cx, cy, x, y) }
    fun c(c1x: Float, c1y: Float, c2x: Float, c2y: Float, x: Float, y: Float) = apply { ops += Cubic(c1x, c1y, c2x, c2y, x, y) }
    fun z() = apply { ops += Close }
}

private fun path(block: PathSpec.() -> Unit) = PathSpec().apply(block)

/**
 * Die Figuren: runde Plakette mit Ring in der Profilfarbe, darin die Figur. Jacke, Board oder Schal tragen ebenfalls die
 * Profilfarbe, damit man Freunde auch an der Figur auseinanderhält.
 */
internal object AvatarArt {
    const val SIZE = 112f

    private const val INK = 0xFF14202B.toInt()
    private const val SNOW = 0xFFF4F8FC.toInt()
    private const val PANTS = 0xFF2B3A4E.toInt()
    private const val GOGGLE = 0xFFFFB703.toInt()
    private const val SKIN = 0xFFF2C29B.toInt()
    private const val WHITE = 0xFFFFFFFF.toInt()
    private const val CARROT = 0xFFFF7A1A.toInt()

    /** Farbe heller (f > 0) oder dunkler (f < 0) machen, Alpha bleibt. */
    fun shade(color: Int, f: Float): Int {
        fun ch(v: Int) = if (f >= 0) (v + (255 - v) * f).toInt() else (v * (1 + f)).toInt()
        val a = color ushr 24 and 0xFF
        return (a shl 24) or (ch(color shr 16 and 0xFF) shl 16) or (ch(color shr 8 and 0xFF) shl 8) or ch(color and 0xFF)
    }

    fun draw(pen: Pen, avatar: Avatar, accent: Int) {
        badge(pen, accent)
        when (avatar) {
            Avatar.SKIER -> skier(pen, accent)
            Avatar.RACER -> racer(pen, accent)
            Avatar.BOARDER -> boarder(pen, accent)
            Avatar.FREESTYLE -> freestyle(pen, accent)
            Avatar.TELEMARK -> telemark(pen, accent)
            Avatar.YETI -> yeti(pen, accent)
            Avatar.PENGUIN -> penguin(pen, accent)
            Avatar.SNOWMAN -> snowman(pen, accent)
        }
    }

    private fun badge(p: Pen, accent: Int) {
        p.circle(56f, 56f, 54f, INK)
        p.circle(56f, 56f, 51f, accent)
        p.circle(56f, 56f, 44f, SNOW)
        // Leichter Hang im Hintergrund
        p.clipCircle(56f, 56f, 44f) {
            p.fill(path { m(10f, 84f); q(56f, 64f, 102f, 76f); l(102f, 102f); l(10f, 102f); z() }, 0xFFE3ECF4.toInt())
        }
        p.ring(56f, 56f, 44f, 2f, shade(accent, -0.35f))
    }

    private fun speedLines(p: Pen, accent: Int, x: Float, ys: List<Float>, len: Float = 12f) {
        val c = shade(accent, 0.35f)
        ys.forEachIndexed { i, y -> p.line(x + i * 3f, y, x + i * 3f + len - i * 3f, y, 3f, c) }
    }

    /** Helm mit Skibrille, Blick nach rechts. */
    private fun helmet(p: Pen, x: Float, y: Float, r: Float, color: Int) {
        p.circle(x, y, r, INK)
        p.circle(x, y, r - 1.8f, color)
        p.circle(x - r * 0.35f, y - r * 0.4f, r * 0.25f, shade(color, 0.45f))
        p.rect(x - r * 0.1f, y - r * 0.15f, x + r + 1.5f, y + r * 0.45f, r * 0.3f, INK)
        p.rect(x + r * 0.05f, y - r * 0.02f, x + r + 0.2f, y + r * 0.32f, r * 0.2f, GOGGLE)
    }

    private fun skier(p: Pen, a: Int) {
        speedLines(p, a, 14f, listOf(46f, 55f, 64f))
        // Ski mit aufgebogener Spitze
        p.stroke(path { m(20f, 90f); l(82f, 84f); q(92f, 83f, 95f, 76f) }, 5f, INK)
        // Hinteres Bein
        p.stroke(path { m(44f, 62f); l(54f, 74f); l(48f, 85f) }, 9f, shade(PANTS, -0.25f))
        // Hinterer Stock
        p.line(48f, 58f, 26f, 80f, 2.5f, INK)
        p.line(40f, 58f, 50f, 58f, 7f, shade(a, -0.3f))
        // Vorderes Bein
        p.stroke(path { m(46f, 62f); l(62f, 70f); l(60f, 84f) }, 10f, PANTS)
        p.rect(54f, 81f, 66f, 87f, 2f, INK)
        p.rect(42f, 82f, 53f, 88f, 2f, INK)
        // Oberkörper in Profilfarbe
        p.stroke(path { m(44f, 62f); q(48f, 48f, 62f, 44f) }, 15f, a)
        p.line(50f, 54f, 60f, 48f, 2.5f, shade(a, -0.25f))
        // Vorderer Arm und Stock
        p.line(80f, 54f, 92f, 84f, 2.5f, INK)
        p.stroke(path { m(62f, 46f); l(72f, 56f); l(80f, 54f) }, 7f, shade(a, -0.15f))
        p.circle(80f, 54f, 3.5f, INK)
        helmet(p, 68f, 34f, 10f, shade(a, -0.4f))
    }

    private fun racer(p: Pen, a: Int) {
        speedLines(p, a, 12f, listOf(44f, 52f, 60f, 68f), 14f)
        p.stroke(path { m(18f, 88f); l(84f, 86f); q(94f, 86f, 97f, 79f) }, 5f, INK)
        // Hocke: Beine stark gebeugt
        p.stroke(path { m(40f, 66f); l(60f, 72f); l(50f, 86f) }, 10f, a)
        p.rect(44f, 83f, 58f, 89f, 2f, INK)
        // Stöcke unter den Armen nach hinten
        p.line(74f, 64f, 26f, 58f, 2.5f, INK)
        p.line(72f, 66f, 22f, 64f, 2.5f, INK)
        // Rennanzug: flacher Rücken
        p.stroke(path { m(38f, 66f); q(48f, 52f, 68f, 56f) }, 15f, a)
        // Startnummer
        p.rect(46f, 55f, 58f, 64f, 2f, WHITE)
        p.line(52f, 57.5f, 52f, 61.5f, 2.2f, INK)
        // Arme vorne, Hände vor dem Gesicht
        p.stroke(path { m(66f, 58f); l(74f, 66f); l(80f, 62f) }, 7f, shade(a, -0.2f))
        p.circle(80f, 62f, 3.5f, INK)
        // Aero-Helm mit langem Schweif
        p.fill(path { m(64f, 52f); q(66f, 40f, 78f, 42f); q(88f, 44f, 86f, 54f); l(70f, 58f); q(60f, 60f, 56f, 56f); z() }, INK)
        p.fill(path { m(66f, 51f); q(68f, 42f, 78f, 44f); q(86f, 46f, 84f, 53f); l(70f, 56f); q(62f, 57f, 59f, 55f); z() }, shade(a, -0.4f))
        p.rect(76f, 48f, 88f, 54f, 2.5f, INK)
        p.rect(77.5f, 49.2f, 87f, 52.8f, 1.8f, GOGGLE)
    }

    private fun boarder(p: Pen, a: Int) {
        // Board quer, leicht gekantet, in Profilfarbe mit dunklem Rand
        p.line(20f, 88f, 92f, 76f, 9f, INK)
        p.line(21f, 87.5f, 91f, 76f, 5.5f, a)
        p.line(30f, 85f, 82f, 77f, 1.5f, shade(a, 0.5f))
        // Beine
        p.stroke(path { m(56f, 62f); l(42f, 70f); l(40f, 84f) }, 9f, PANTS)
        p.stroke(path { m(56f, 62f); l(70f, 66f); l(72f, 79f) }, 9f, PANTS)
        p.rect(34f, 81f, 46f, 87f, 2f, INK)
        p.rect(66f, 76f, 78f, 82f, 2f, INK)
        // Hoodie
        p.stroke(path { m(56f, 62f); l(56f, 44f) }, 16f, a)
        p.line(53f, 50f, 59f, 50f, 2f, shade(a, -0.3f))
        // Arme zum Ausbalancieren
        p.stroke(path { m(52f, 46f); l(38f, 44f); l(26f, 52f) }, 7f, shade(a, -0.15f))
        p.stroke(path { m(60f, 46f); l(74f, 40f); l(86f, 32f) }, 7f, shade(a, -0.15f))
        p.circle(26f, 52f, 3.5f, SKIN)
        p.circle(86f, 32f, 3.5f, SKIN)
        // Kopf mit Mütze und Bommel
        p.circle(56f, 33f, 9f, INK)
        p.circle(56f, 33f, 7.5f, SKIN)
        p.fill(path { m(46.5f, 32f); q(47f, 21f, 56f, 21f); q(65f, 21f, 65.5f, 32f); z() }, shade(a, -0.35f))
        p.rect(46f, 29f, 66f, 33f, 1.5f, shade(a, -0.55f))
        p.circle(56f, 19f, 3.5f, WHITE)
        p.rect(49f, 34f, 63f, 38f, 2f, INK)
        p.rect(50f, 34.8f, 62f, 37.2f, 1.2f, GOGGLE)
    }

    private fun freestyle(p: Pen, a: Int) {
        // Glitzer und Bewegung
        val sparkle = shade(a, 0.2f)
        for ((x, y, s) in listOf(Triple(24f, 30f, 5f), Triple(88f, 26f, 4f), Triple(90f, 54f, 3f))) {
            p.line(x - s, y, x + s, y, 2f, sparkle)
            p.line(x, y - s, x, y + s, 2f, sparkle)
        }
        // Gekreuzte Ski (Iron Cross)
        p.line(26f, 70f, 86f, 94f, 5f, INK)
        p.line(26f, 94f, 86f, 70f, 5f, INK)
        // Beine angezogen
        p.stroke(path { m(52f, 62f); l(44f, 72f); l(50f, 82f) }, 9f, PANTS)
        p.stroke(path { m(60f, 62f); l(68f, 72f); l(62f, 82f) }, 9f, PANTS)
        p.circle(50f, 82f, 4.5f, INK)
        p.circle(62f, 82f, 4.5f, INK)
        // Oberkörper und Arme hoch
        p.stroke(path { m(56f, 62f); l(56f, 48f) }, 15f, a)
        p.stroke(path { m(52f, 47f); l(42f, 38f); l(36f, 26f) }, 7f, shade(a, -0.15f))
        p.stroke(path { m(60f, 47f); l(70f, 38f); l(76f, 26f) }, 7f, shade(a, -0.15f))
        p.circle(36f, 25f, 3.5f, INK)
        p.circle(76f, 25f, 3.5f, INK)
        // Kopf frontal mit Helm und Brille
        p.circle(56f, 36f, 9.5f, INK)
        p.circle(56f, 36f, 8f, shade(a, -0.4f))
        p.circle(53f, 32f, 2.2f, shade(a, 0.2f))
        p.rect(47f, 35f, 65f, 41f, 2.5f, INK)
        p.rect(48.2f, 36f, 63.8f, 40f, 1.8f, GOGGLE)
    }

    private fun telemark(p: Pen, a: Int) {
        speedLines(p, a, 12f, listOf(40f, 49f))
        // Zwei Ski versetzt: vorne und hinten
        p.stroke(path { m(52f, 86f); l(88f, 84f); q(96f, 84f, 98f, 78f) }, 4.5f, INK)
        p.stroke(path { m(18f, 90f); l(56f, 91f); q(62f, 91f, 64f, 87f) }, 4.5f, INK)
        // Ausfallschritt: vorderes Knie gebeugt, hinteres tief
        p.stroke(path { m(52f, 60f); l(66f, 70f); l(68f, 83f) }, 9f, PANTS)
        p.stroke(path { m(50f, 60f); l(42f, 78f); l(32f, 88f) }, 9f, shade(PANTS, -0.25f))
        // Rote Kniestrümpfe wie früher
        p.line(67f, 76f, 68f, 81f, 8f, shade(a, -0.1f))
        p.rect(62f, 81f, 74f, 87f, 2f, INK)
        p.rect(26f, 86f, 37f, 91f, 2f, INK)
        // Oberkörper aufrecht
        p.stroke(path { m(51f, 60f); l(54f, 44f) }, 14f, a)
        // Arme weit, Stöcke
        p.stroke(path { m(52f, 46f); l(40f, 50f); l(30f, 58f) }, 6.5f, shade(a, -0.15f))
        p.stroke(path { m(56f, 46f); l(68f, 50f); l(80f, 52f) }, 6.5f, shade(a, -0.15f))
        p.line(30f, 58f, 22f, 84f, 2.5f, INK)
        p.line(80f, 52f, 90f, 80f, 2.5f, INK)
        p.circle(30f, 58f, 3.2f, INK)
        p.circle(80f, 52f, 3.2f, INK)
        // Kopf mit Zipfelmütze
        p.circle(55f, 34f, 8.5f, INK)
        p.circle(55f, 34f, 7f, SKIN)
        p.fill(path { m(46f, 32f); q(48f, 22f, 58f, 23f); q(66f, 22f, 72f, 30f); q(66f, 27f, 64f, 32f); z() }, shade(a, -0.35f))
        p.circle(72f, 30f, 3f, WHITE)
        p.circle(58.5f, 34f, 1.3f, INK)
        p.stroke(path { m(55f, 38f); q(58f, 40f, 61f, 38f) }, 1.4f, INK)
    }

    private fun yeti(p: Pen, a: Int) {
        // Ski unter den Füssen
        p.line(22f, 92f, 90f, 92f, 5f, INK)
        // Fell: viele Kreise ergeben eine zottelige Kontur
        val fur = WHITE
        val outline = 0xFFB9C7D3.toInt()
        val tufts = listOf(
            30f to 62f, 32f to 50f, 38f to 40f, 46f to 32f, 56f to 29f, 66f to 32f, 74f to 40f, 80f to 50f, 82f to 62f,
            80f to 74f, 72f to 82f, 62f to 86f, 50f to 86f, 40f to 82f, 32f to 74f,
        )
        tufts.forEach { (x, y) -> p.circle(x, y, 9.5f, outline) }
        tufts.forEach { (x, y) -> p.circle(x, y, 8f, fur) }
        p.circle(56f, 60f, 24f, fur)
        // Füsse
        p.oval(36f, 84f, 52f, 92f, outline)
        p.oval(60f, 84f, 76f, 92f, outline)
        // Gesicht
        p.oval(40f, 40f, 72f, 70f, 0xFFCFDCE6.toInt())
        // Skibrille auf der Stirn in Profilfarbe
        p.rect(36f, 30f, 76f, 34f, 2f, shade(a, -0.3f))
        p.rect(42f, 27f, 70f, 38f, 4f, INK)
        p.rect(44f, 28.5f, 55f, 36.5f, 3f, GOGGLE)
        p.rect(57f, 28.5f, 68f, 36.5f, 3f, GOGGLE)
        // Augen
        p.circle(49f, 47f, 3.5f, WHITE)
        p.circle(63f, 47f, 3.5f, WHITE)
        p.circle(50f, 47.5f, 2f, INK)
        p.circle(64f, 47.5f, 2f, INK)
        // Breites Grinsen mit Zähnen
        p.fill(path { m(44f, 56f); q(56f, 70f, 68f, 56f); q(56f, 60f, 44f, 56f); z() }, INK)
        p.fill(path { m(49f, 58.2f); l(52f, 58.6f); l(50.5f, 61.5f); z() }, WHITE)
        p.fill(path { m(60f, 58.6f); l(63f, 58.2f); l(61.5f, 61.5f); z() }, WHITE)
        // Schal in Profilfarbe
        p.rect(36f, 70f, 76f, 77f, 3.5f, a)
        p.rect(64f, 72f, 71f, 88f, 3f, shade(a, -0.2f))
    }

    private fun penguin(p: Pen, a: Int) {
        p.stroke(path { m(18f, 90f); l(86f, 90f); q(95f, 90f, 96f, 83f) }, 5f, INK)
        // Körper
        p.oval(34f, 30f, 78f, 88f, INK)
        p.oval(42f, 44f, 70f, 86f, WHITE)
        // Flügel mit Stöcken
        p.fill(path { m(36f, 56f); q(26f, 64f, 26f, 76f); q(32f, 72f, 38f, 68f); z() }, INK)
        p.fill(path { m(76f, 56f); q(86f, 62f, 88f, 72f); q(82f, 70f, 74f, 68f); z() }, INK)
        p.line(27f, 74f, 20f, 88f, 2.5f, INK)
        p.line(87f, 70f, 92f, 86f, 2.5f, INK)
        // Augen und Schnabel
        p.circle(50f, 46f, 4f, WHITE)
        p.circle(62f, 46f, 4f, WHITE)
        p.circle(51f, 46.5f, 2.2f, INK)
        p.circle(63f, 46.5f, 2.2f, INK)
        p.fill(path { m(50f, 52f); q(56f, 49f, 62f, 52f); q(56f, 60f, 50f, 52f); z() }, CARROT)
        // Wangen
        p.circle(45f, 53f, 2.5f, 0x66FF7A9A)
        p.circle(67f, 53f, 2.5f, 0x66FF7A9A)
        // Mütze mit Bommel in Profilfarbe
        p.fill(path { m(38f, 40f); q(40f, 22f, 56f, 22f); q(72f, 22f, 74f, 40f); z() }, a)
        p.rect(36f, 36f, 76f, 42f, 3f, shade(a, -0.35f))
        p.circle(56f, 20f, 4.5f, WHITE)
        // Füsse
        p.oval(42f, 84f, 54f, 90f, CARROT)
        p.oval(58f, 84f, 70f, 90f, CARROT)
    }

    private fun snowman(p: Pen, a: Int) {
        p.line(22f, 92f, 90f, 92f, 5f, INK)
        val edge = 0xFFB9C7D3.toInt()
        // Drei Kugeln
        p.circle(56f, 74f, 17f, edge)
        p.circle(56f, 74f, 15.5f, WHITE)
        p.circle(56f, 50f, 12.5f, edge)
        p.circle(56f, 50f, 11f, WHITE)
        p.circle(56f, 31f, 10f, edge)
        p.circle(56f, 31f, 8.5f, WHITE)
        // Knöpfe
        p.circle(56f, 48f, 1.8f, INK)
        p.circle(56f, 55f, 1.8f, INK)
        p.circle(56f, 70f, 2f, INK)
        p.circle(56f, 78f, 2f, INK)
        // Ast-Arme mit Stöcken
        val wood = 0xFF6D4C33.toInt()
        p.stroke(path { m(45f, 48f); l(32f, 42f); l(28f, 36f) }, 2.5f, wood)
        p.line(32f, 42f, 28f, 44f, 2f, wood)
        p.stroke(path { m(67f, 48f); l(80f, 42f); l(84f, 36f) }, 2.5f, wood)
        p.line(28f, 36f, 22f, 86f, 2.2f, INK)
        p.line(84f, 36f, 90f, 86f, 2.2f, INK)
        // Gesicht und Karotte
        p.circle(53f, 29f, 1.6f, INK)
        p.circle(60f, 29f, 1.6f, INK)
        p.fill(path { m(56f, 31f); l(70f, 34f); l(56f, 34.5f); z() }, CARROT)
        // Mütze und Schal in Profilfarbe
        p.fill(path { m(47f, 26f); q(48f, 15f, 56f, 15f); q(64f, 15f, 65f, 26f); z() }, a)
        p.rect(45.5f, 23.5f, 66.5f, 27.5f, 2f, shade(a, -0.35f))
        p.circle(56f, 13f, 3.2f, WHITE)
        p.rect(44f, 38.5f, 68f, 43.5f, 2.5f, shade(a, -0.1f))
        p.rect(60f, 40f, 66f, 54f, 2.5f, shade(a, -0.3f))
    }
}
