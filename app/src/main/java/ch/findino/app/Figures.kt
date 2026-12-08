package ch.findino.app

import android.graphics.Color
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/** Where in a world a figure may stand. */
enum class Zone { SKY, GROUND, ANY }

/**
 * One kind of figure, drawn around 0,0 with a radius of about 20.
 * [mirrorable]: can be flipped (only figures that are not symmetric); [animal]: it looks somewhere,
 * so a flip "looks the other way". [details] is the range of its countable detail (petals, apples, legs…),
 * [max] how often it may appear in one picture (0: any number).
 */
class Figure(
    val key: String,
    val zone: Zone,
    val mirrorable: Boolean,
    val animal: Boolean,
    val details: IntRange,
    val hues: DoubleArray,
    val sat: Double,
    val light: Double,
    val de: String,
    val fr: String,
    val en: String,
    val detailText: String,
    val max: Int = 0,
    val draw: Ink.(o: Obj, c: Int, d: Int, l: Int) -> Unit,
) {
    fun word(lang: String) = if (lang == "fr") fr else en
}

/** A figure placed in a picture. Copies of it are changed to make the differences. */
data class Obj(
    val t: String,
    var x: Double,
    var y: Double,
    var s: Double,
    var radius: Double,
    var h: Double,
    var sa: Double,
    var l: Double,
    var f: Boolean,
    var r: Double,
    var d: Int,
    var hide: Boolean = false,
)

private val WHITE = Color.WHITE

object Figures {
    private fun star(n: Int, outer: Double, inner: Double): String {
        val sb = StringBuilder()
        for (i in 0 until n * 2) {
            val a = (-90 + i * 180.0 / n) * PI / 180
            val q = if (i % 2 == 1) inner else outer
            sb.append(if (i == 0) 'M' else 'L')
                .append("%.1f".format(java.util.Locale.ROOT, cos(a) * q)).append(' ')
                .append("%.1f".format(java.util.Locale.ROOT, sin(a) * q))
        }
        return sb.append('Z').toString()
    }

    fun starPath(n: Int, outer: Double, inner: Double) = star(n, outer, inner)

    /** Outlines the shading of each figure is clipped to. */
    private val SIL = hashMapOf(
        "hen" to "M-15 2C-16-10-5-14 4-11C7-20 21-21 22-10C23-2 18 6 10 10C2 14-13 12-15 2Z",
        "pig" to "M-18 1C-19-9-7-14 6-13C16-12 21-6 20 2C19 9 7 12-3 11C-13 10-18 7-18 1Z",
        "pigh" to "M10-10C13-18 26-17 27-8C28 0 19 4 14 1C9-1 8-6 10-10Z",
        "crown" to "M-14-4C-19-10-15-19-8-18C-7-26 6-28 9-21C16-23 21-15 18-9C23-5 19 3 12 1C9 6-1 6-3 2C-9 5-17 1-14-4Z",
        "sun" to "M-11 0a11 11 0 1 0 22 0a11 11 0 1 0-22 0Z",
        "cloud" to "M-20 6C-24 6-24-2-18-2C-18-10-8-13-4-7C-1-15 12-15 13-6C19-7 23 0 19 6Z",
        "fish" to "M-16 0C-16-8-6-11 2-11C11-11 17-5 17 0C17 5 11 11 2 11C-6 11-16 8-16 0Z",
        "crab" to "M-14 2C-14-6-6-8 0-8C6-8 14-6 14 2C14 8 6 10 0 10C-6 10-14 8-14 2Z",
        "shell" to "M-18 8A18 18 0 0 1 18 8L0 14Z",
        "jelly" to "M-15 3A15 15 0 0 1 15 3Q8 6 0 4Q-8 6-15 3Z",
        "planet" to "M-14 0a14 14 0 1 0 28 0a14 14 0 1 0-28 0Z",
        "rocket" to "M0-22C9-12 9 6 7 16H-7C-9 6-9-12 0-22Z",
        "moon" to "M4-16A16 16 0 0 0 4 16A18 18 0 0 1 4-16Z",
        "ufo" to "M-22 0a22 7 0 1 0 44 0a22 7 0 1 0-44 0Z",
        "alien" to "M-13 18C-16 0-12-15 0-15S16 0 13 18Z",
        "cometh" to "M-2 0a8 8 0 1 0 16 0a8 8 0 1 0-16 0Z",
        "barn" to "M-16-6L0-16L16-6L16 20L-16 20Z",
        "wusel" to "M-20 9C-26 9-25 0-19 0C-21-8-12-12-7-8C-5-17 8-18 10-9C16-11 22-5 18 1C24 2 23 10 17 10Z",
        "star5" to star(5, 19.0, 8.0),
        "st4" to star(4, 17.0, 7.5),
        "st5" to star(5, 17.0, 7.5),
        "st6" to star(6, 17.0, 7.5),
    )

    fun silhouette(key: String): String = SIL.getValue(key)

    private fun sil(key: String) = SIL.getValue(key)

    private fun dbl(vararg v: Double) = v

    val ALL: Map<String, Figure> = listOf(
        Figure("chicken", Zone.GROUND, true, true, 1..3, dbl(40.0, 30.0), 60.0, 97.0, "das Huhn", "la poule", "the hen", "Das Huhn hat einen anderen Kamm.") { o, c, d, _ ->
            fill("M-13-2C-22-8-25-18-19-22C-17-15-13-11-9-8Z", rgb("#ff9f1c"))
            fill("M-14 2C-25 0-28-10-24-14C-20-8-16-5-11-3Z", rgb("#e07a10"))
            line("M-3 12v9m-3 2l3-2 3 2M6 11v10m-3 2l3-2 3 2", rgb("#ffb000"), 2.2f)
            for (i in 0 until o.d) circle(9.5f + i * 3.8f, -19.5f, 3.1f, rgb("#ff2e4d"))
            fill(sil("hen"), c)
            shade("hen") { fill("M-18 4C-10 14 8 14 24-6L24 18L-18 18Z", d) }
            light("M-10-6C-6-10 0-11 3-10C-2-8-6-6-9-3Z")
            fill("M-8-1C-4-8 7-7 8 1C6 6-3 7-8-1Z", d)
            line("M-4 0C0 3 4 3 6 0M-2-4C1-2 4-2 6-4", INK, 0.9f)
            fill("M21-12L28-9L21-6Z", rgb("#ffb000"))
            fill("M21-6C24-3 21-1 19-4Z", rgb("#ff2e4d"))
            eye(15f, -12f, 3.4f)
        },
        Figure("pig", Zone.GROUND, true, true, 0..3, dbl(335.0, 345.0), 90.0, 80.0, "das Schwein", "le cochon", "the pig", "Das Schwein hat andere Flecken.") { o, c, d, _ ->
            line("M-17-1c-5-1-5-6-2-6c3 0 2 4-1 4", d, 2f)
            fill("M-12 8h5v10h-5Z", d)
            fill("M7 8h5v10h-5Z", d)
            fill("M-12 16h5v2h-5ZM7 16h5v2h-5Z", rgb("#8a3a5a"), stroke = false)
            fill(sil("pig"), c)
            shade("pig") {
                fill("M-20 3C-10 12 10 12 22 2L22 16L-20 16Z", d)
                listOf(-8f to -3f, 0f to 4f, -12f to 4f).take(o.d).forEach { (x, y) -> ellipse(x, y, 3.4f, 2.5f, d) }
            }
            light("M-13-6C-9-11 0-12 5-11C-1-10-7-8-11-4Z")
            fill(sil("pigh"), c)
            shade("pigh") { fill("M8-2C14 4 22 4 30-4L30 8L8 8Z", d) }
            fill("M13-14L10-23L19-16Z", d)
            fill("M23-9C28-10 30-4 27-1C25 1 22-1 22-4Z", d)
            circle(25.4f, -5f, 0.9f, INK, stroke = false)
            circle(27.6f, -4f, 0.9f, INK, stroke = false)
            eye(17.5f, -9f, 2.9f)
            line("M16-1q3 2 6 0", INK, 1f)
        },
        Figure("flower", Zone.GROUND, true, false, 5..7, dbl(0.0, 330.0, 280.0, 200.0, 45.0, 15.0), 90.0, 62.0, "die Blume", "la fleur", "the flower", "Zähl mal die Blütenblätter der Blume!") { o, c, d, _ ->
            band("M0-2C-1 6 1 14 0 22", rgb("#2aa63e"), 2f)
            fill("M0 12C4 6 10 7 11 10C7 13 3 13 0 12Z", rgb("#33c24d"))
            fill("M0 17C-4 12-9 13-10 15C-6 18-3 18 0 17Z", rgb("#33c24d"))
            moved(0f, -7f) {
                for (i in 0 until o.d) moved(0f, 0f, i * 360f / o.d) {
                    ellipse(0f, -7.5f, 4.6f, 7f, c)
                    ellipse(0f, -5f, 2.2f, 3.4f, d, stroke = false)
                }
                circle(0f, 0f, 5f, rgb("#ffd400"))
                fill("M1-5a5 5 0 0 1 0 10a5.6 5.6 0 0 0 0-10Z", rgb("#e0a800"), stroke = false)
                circle(-1.5f, -1.5f, 0.8f, rgb("#a06a00"), stroke = false)
                circle(1.6f, -0.4f, 0.8f, rgb("#a06a00"), stroke = false)
                circle(-0.2f, 1.8f, 0.8f, rgb("#a06a00"), stroke = false)
            }
        },
        Figure("tree", Zone.GROUND, false, false, 2..4, dbl(125.0, 135.0), 62.0, 48.0, "der Baum", "l'arbre", "the tree", "Zähl mal die Äpfel am Baum!") { o, c, d, _ ->
            fill("M-4 22C-2 12-3 6-5 0L5 0C3 6 2 12 4 22Z", rgb("#a0622e"))
            fill("M1.5 0L5 0C3 6 2 12 4 22L1.5 22Z", rgb("#7a4520"), stroke = false)
            line("M-1 8l1.5 1.5M0 15l-1.5 1", INK, 0.8f)
            fill(sil("crown"), c)
            shade("crown") { fill("M-22-2C-10 4 10 4 24-8L24 8L-22 8Z", d) }
            light("M-11-13C-9-18-2-20 2-19C-3-17-7-15-9-11Z", 0.55f)
            line("M-7-9q3-2 6 0M4-14q3-2 6 0M1-3q3-2 6 0M-13-2q2-2 5 0", INK, 0.9f)
            listOf(-8f to -12f, 7f to -8f, 0f to -19f, -10f to -1f).take(o.d).forEach { (x, y) ->
                circle(x, y, 2.7f, rgb("#ff3b3b"))
                circle(x - 0.8f, y - 0.9f, 0.7f, WHITE, stroke = false)
            }
        },
        Figure("barn", Zone.GROUND, false, false, 1..2, dbl(3.0), 85.0, 56.0, "die Scheune", "la grange", "the barn", "Die Scheune hat andere Fenster.", max = 1) { o, c, d, _ ->
            fill(sil("barn"), c)
            shade("barn") { fill("M7-11L16-6L16 20L7 20Z", d) }
            line("M-11-3V20M-6-8V20M11-3V20M-16 0H16", d, 0.9f)
            fill("M-19-5L0-18L19-5L17-3L0-14L-17-3Z", rgb("#2f6fe0"))
            line("M0-18V-23M-2.4-21.5H2.4", INK, 1f)
            fill("M-6 20V8H6V20Z", rgb("#fff1c9"))
            line("M-6 8L6 20M6 8L-6 20M0 8V20", rgb("#2f6fe0"), 1.3f)
            if (o.d > 1) {
                fill("M-13-1h5v5h-5ZM8-1h5v5h-5Z", rgb("#2a2a6a"))
                light("M-12.5-.5h2v2h-2ZM8.5-.5h2v2h-2Z", 0.5f)
            } else {
                circle(0f, -7f, 3.4f, rgb("#2a2a6a"))
                fill("M-2.6-5.4q2.6-2.4 5.2 0Z", rgb("#ffe066"), stroke = false)
            }
        },
        Figure("sun", Zone.SKY, false, false, 6..10, dbl(48.0), 100.0, 55.0, "die Sonne", "le soleil", "the sun", "Zähl mal die Sonnenstrahlen!", max = 1) { o, c, d, _ ->
            for (i in 0 until o.d) moved(0f, 0f, i * 360f / o.d) { fill("M-2.6-14L0-22L2.6-14Z", c) }
            fill(sil("sun"), c)
            shade("sun") {
                fill("M-14-14h28v28h-28Z", d)
                circle(-2.5f, -2.5f, 11f, c)
            }
            light("M-7-4a4 4 0 0 1 4-4", 0.8f)
            circle(-3.6f, -1.5f, 1.4f, INK, stroke = false)
            circle(3.6f, -1.5f, 1.4f, INK, stroke = false)
            line("M-4 3q4 3 8 0", INK, 1.2f)
            circle(-6.8f, 2f, 1.7f, rgb("#ff8a5a"), stroke = false)
            circle(6.8f, 2f, 1.7f, rgb("#ff8a5a"), stroke = false)
        },
        Figure("cloud", Zone.SKY, true, false, 2..4, dbl(215.0), 60.0, 99.0, "die Wolke", "le nuage", "the cloud", "Die Wolke hat eine andere Form.", max = 3) { o, c, d, _ ->
            listOf(Triple(-10f, -6f, 6f), Triple(6f, -9f, 6f), Triple(14f, -3f, 4.8f), Triple(-17f, -1f, 4.2f)).take(o.d)
                .forEach { (x, y, r) -> circle(x, y, r, c) }
            fill(sil("cloud"), c)
            shade("cloud") { fill("M-26 3H26V12H-26Z", d) }
        },
        Figure("fence", Zone.GROUND, false, false, 3..5, dbl(28.0), 60.0, 58.0, "der Zaun", "la clôture", "the fence", "Zähl mal die Latten am Zaun!") { o, c, d, _ ->
            fill("M-21-3H21V2H-21ZM-21 9H21V14H-21Z", d)
            for (i in 0 until o.d) {
                val x = -18f + i * 36f / (o.d - 1)
                moved(x, 0f) {
                    fill("M-3.2 20V-8l3.2-4.5 3.2 4.5V20Z", c)
                    fill("M.8 -11.3l2.4 3.3V20h-2.4Z", d, stroke = false)
                    line("M-1.4 0v5M-.6 10v4", INK, 0.7f)
                }
            }
        },
        Figure("fish", Zone.ANY, true, true, 0..3, dbl(25.0, 48.0, 200.0, 330.0, 280.0, 165.0), 95.0, 58.0, "der Fisch", "le poisson", "the fish", "Der Fisch hat andere Streifen.") { o, c, d, _ ->
            fill("M-13 0L-24-10C-22-4-22 4-24 10Z", d)
            line("M-21-5l4 2M-21 5l4-2", INK, 0.7f)
            fill("M-4-9C0-16 8-14 9-8Z", d)
            fill("M-2 8C1 13 6 12 6 8Z", d)
            fill(sil("fish"), c)
            shade("fish") {
                fill("M-20 4C-6 10 10 10 20 2L20 14L-20 14Z", d)
                for (i in 0 until o.d) moved(-7f + i * 5f, 0f) { line("M0-12q3 12 0 24", d, 2.6f) }
            }
            light("M-8-6C-3-9 4-9 8-7C2-6-3-5-7-3Z", 0.6f)
            line("M6-5q-3 5 0 10", INK, 1f)
            eye(10f, -3f, 3.8f)
            line("M16 3q-2 1-3 0", INK, 1f)
        },
        Figure("starfish", Zone.GROUND, false, false, 0..3, dbl(12.0, 345.0, 30.0), 90.0, 62.0, "der Seestern", "l'étoile de mer", "the starfish", "Der Seestern hat andere Punkte.") { o, c, d, _ ->
            fill(sil("star5"), c)
            shade("star5") { fill("M-22 22L22-8L22 22Z", d) }
            listOf(0f to -10.5f, 9.5f to 3f, -9.5f to 3f).take(o.d).forEach { (x, y) -> circle(x, y, 1.7f, WHITE, stroke = false, alpha = 0.85f) }
            circle(-3f, -2f, 1.4f, INK, stroke = false)
            circle(3f, -2f, 1.4f, INK, stroke = false)
            line("M-2.5 2q2.5 2 5 0", INK, 1f)
            circle(-5f, 1f, 1.3f, rgb("#ff8aa0"), stroke = false)
            circle(5f, 1f, 1.3f, rgb("#ff8aa0"), stroke = false)
        },
        Figure("crab", Zone.GROUND, false, true, 2..3, dbl(5.0, 14.0), 90.0, 57.0, "die Krabbe", "le crabe", "the crab", "Zähl mal die Beine der Krabbe!") { o, c, d, _ ->
            for (i in 0 until o.d) moved(0f, i * 4f) { band("M-11 2l-8 4M11 2l8 4", d, 1.8f) }
            band("M-9-4L-15-11M9-4L15-11", d, 2.2f)
            fill("M-21-12C-23-19-14-21-12-15L-16-14L-13-10C-17-7-20-9-21-12Z", c)
            fill("M21-12C23-19 14-21 12-15L16-14L13-10C17-7 20-9 21-12Z", c)
            fill(sil("crab"), c)
            shade("crab") { fill("M-16 5C-6 11 6 11 16 5L16 14L-16 14Z", d) }
            light("M-9-3C-6-6-1-7 2-7C-2-5-5-4-8-1Z")
            line("M-4-7v-6M4-7v-6", INK, 1.6f)
            eye(-4f, -13.5f, 2.8f, 0f)
            eye(4f, -13.5f, 2.8f, 0f)
            line("M-3 3q3 2 6 0", INK, 1f)
        },
        Figure("shell", Zone.GROUND, false, false, 3..6, dbl(25.0, 340.0, 40.0), 80.0, 82.0, "die Muschel", "le coquillage", "the shell", "Die Muschel hat andere Rillen.") { o, c, d, _ ->
            fill(sil("shell"), c)
            shade("shell") { fill("M-20 5H20V16H-20Z", d) }
            for (i in 0 until o.d) {
                val a = (-160 + i * 140.0 / (o.d - 1)) * PI / 180
                segment(0f, 10f, (cos(a) * 17).toFloat(), (8 + sin(a) * 17).toFloat(), d, 1.5f)
            }
            line("M-12-2A14 14 0 0 1 0-8", WHITE, 1.6f, 0.75f)
            fill("M-5 12h10l-2 5h-6Z", d)
        },
        Figure("seaweed", Zone.GROUND, true, false, 2..4, dbl(135.0, 155.0), 65.0, 45.0, "das Seegras", "les algues", "the seaweed", "Das Seegras hat andere Halme.") { o, c, d, _ ->
            for (i in 0 until o.d) {
                val x = -10f + i * 20f / max(1, o.d - 1)
                moved(x, 0f) { band("M0 22q-6-8 0-16t0-16t0-14", if (i % 2 == 1) d else c, 4.2f) }
            }
            circle(6f, -22f, 1.8f, rgb("#dff6ff"), w = 0.8f)
            circle(9f, -27f, 1.2f, rgb("#dff6ff"), w = 0.7f)
        },
        Figure("jelly", Zone.ANY, false, false, 3..5, dbl(300.0, 320.0, 190.0), 85.0, 76.0, "die Qualle", "la méduse", "the jellyfish", "Zähl mal die Arme der Qualle!") { o, c, d, _ ->
            for (i in 0 until o.d) moved(-10f + i * 20f / (o.d - 1), 0f) { band("M0 3q-4 6 0 10t0 10", d, 1.8f) }
            fill(sil("jelly"), c)
            shade("jelly") { fill("M5-20H20V8H5Z", d) }
            light("M-9-6C-8-10-4-12 0-12C-4-10-6-8-7-5Z", 0.7f)
            circle(-9f, -1f, 1.2f, WHITE, stroke = false, alpha = 0.6f)
            circle(8f, -9f, 1f, WHITE, stroke = false, alpha = 0.6f)
            eye(-5f, -4f, 2.6f)
            eye(5f, -4f, 2.6f)
            line("M-2 1q2 1.6 4 0", INK, 1f)
            circle(-8.5f, 0f, 1.3f, rgb("#ff8aa0"), stroke = false)
            circle(8.5f, 0f, 1.3f, rgb("#ff8aa0"), stroke = false)
        },
        Figure("planet", Zone.ANY, true, false, 0..3, dbl(22.0, 200.0, 280.0, 140.0, 48.0), 75.0, 60.0, "der Planet", "la planète", "the planet", "Der Planet hat andere Krater.") { o, c, d, l ->
            moved(0f, 0f, -20f) { band("M-24 0A24 6 0 0 1 24 0", l, 2.6f) }
            fill(sil("planet"), c)
            shade("planet") {
                fill("M-15-15H15V15H-15Z", d)
                circle(-3f, -3f, 14f, c)
                line("M-16-3q16 4 32 0M-16 6q16 4 32 0", l, 2f, 0.7f)
            }
            listOf(Triple(-5f, -4f, 3.4f), Triple(5f, 5f, 2.4f), Triple(5f, -7f, 1.9f)).take(o.d)
                .forEach { (x, y, r) -> circle(x, y, r, d, w = 0.9f) }
            light("M-9-5a6 6 0 0 1 5-5", 0.8f)
            moved(0f, 0f, -20f) { band("M-24 0A24 6 0 0 0 24 0", l, 2.6f) }
        },
        Figure("rocket", Zone.ANY, false, false, 1..3, dbl(0.0, 215.0, 140.0), 85.0, 56.0, "die Rakete", "la fusée", "the rocket", "Die Rakete hat andere Fenster.") { o, c, d, _ ->
            fill("M-5 16C-6 22-2 26 0 30C2 26 6 22 5 16Z", rgb("#ff9f1c"))
            fill("M-2.5 16C-3 20-1 23 0 26C1 23 3 20 2.5 16Z", rgb("#ffe14d"), stroke = false)
            fill("M-8 6L-15 18L-8 16ZM8 6L15 18L8 16Z", c)
            fill(sil("rocket"), rgb("#f4f6fb"))
            shade("rocket") {
                fill("M2.5-24H12V18H2.5Z", rgb("#c9cfe0"))
                fill("M-12-24H12V-11H-12Z", c)
                fill("M2.5-24H12V-11H2.5Z", d)
                fill("M-12 9H12V12H-12Z", c)
            }
            light("M-4-8C-4-14-2-17 0-19C-1-15-2-11-2-6Z", 0.8f)
            line("M-7-11H7", INK, 1f)
            for (i in 0 until o.d) {
                val y = -4f + i * 6.5f
                circle(0f, y, 2.9f, rgb("#7fd1ff"), w = 1.2f)
                circle(-0.9f, y - 0.9f, 0.8f, WHITE, stroke = false)
            }
        },
        Figure("star", Zone.SKY, false, false, 4..6, dbl(50.0), 100.0, 60.0, "der Stern", "l'étoile", "the star", "Zähl mal die Zacken vom Stern!") { o, c, d, _ ->
            fill(sil("st${o.d}"), c)
            shade("st${o.d}") { fill("M-20 20L20-6L20 20Z", d) }
            light("M-3-7l2.5-4 1 2.5Z", 0.85f)
            circle(-2.6f, -0.5f, 1.1f, INK, stroke = false)
            circle(2.6f, -0.5f, 1.1f, INK, stroke = false)
            line("M-2 2.5q2 1.5 4 0", INK, 0.9f)
        },
        Figure("moon", Zone.SKY, true, false, 0..2, dbl(52.0), 70.0, 85.0, "der Mond", "la lune", "the moon", "Der Mond hat andere Krater.", max = 1) { o, c, d, _ ->
            fill(sil("moon"), c)
            shade("moon") { fill("M-20 6H20V20H-20Z", d) }
            listOf(Triple(-8.5f, -6f, 2.2f), Triple(-7.8f, 9f, 1.8f)).take(o.d).forEach { (x, y, r) -> circle(x, y, r, d, w = 0.8f) }
            line("M-10 0q2 1.6 4 0", INK, 1f)
            circle(-6f, 4f, 1.3f, rgb("#ff9a8a"), stroke = false)
        },
        Figure("ufo", Zone.ANY, false, false, 3..5, dbl(180.0, 300.0, 95.0), 75.0, 55.0, "das Ufo", "la soucoupe volante", "the flying saucer", "Das Ufo hat andere Lichter.") { o, c, d, _ ->
            fill("M-9-3A9 10 0 0 1 9-3Z", rgb("#bff0ff"))
            circle(0f, -6f, 3.2f, rgb("#6fd147"), w = 0.8f)
            circle(-1.1f, -6.4f, 0.7f, INK, stroke = false)
            circle(1.1f, -6.4f, 0.7f, INK, stroke = false)
            light("M-6-5a6 6 0 0 1 4-4", 0.8f)
            fill(sil("ufo"), c)
            shade("ufo") { fill("M-24 2H24V8H-24Z", d) }
            ellipse(0f, -1.5f, 13f, 3f, d, w = 1f)
            for (i in 0 until o.d) {
                val x = -15f + i * 30f / (o.d - 1)
                circle(x, 2f, 3.4f, rgb("#fff6a0"), stroke = false, alpha = 0.55f)
                circle(x, 2f, 1.9f, rgb("#ffe14d"), w = 0.8f)
            }
        },
        Figure("alien", Zone.GROUND, false, true, 1..3, dbl(100.0, 165.0, 80.0), 70.0, 55.0, "das Marsmännchen", "le martien", "the alien", "Das Marsmännchen hat andere Augen.") { o, c, d, l ->
            line("M-6-14L-10-22M6-14L10-22", d, 1.8f)
            circle(-10f, -22f, 2.6f, rgb("#ffd400"))
            circle(10f, -22f, 2.6f, rgb("#ffd400"))
            line("M-13 6q-5 2-6-3M13 6q5 2 6-3", INK, 1.8f)
            fill(sil("alien"), c)
            shade("alien") { fill("M5-20H20V20H5Z", d) }
            ellipse(0f, 10f, 6f, 5f, l, stroke = false)
            light("M-8-8C-6-12-2-13 1-13C-3-11-5-9-6-6Z", 0.6f)
            val eyes = when (o.d) {
                1 -> listOf(0f)
                2 -> listOf(-5f, 5f)
                else -> listOf(-7f, 0f, 7f)
            }
            eyes.forEach { eye(it, -4f, 3.6f, 0f) }
            line("M-4 5q4 3 8 0", INK, 1.2f)
        },
        Figure("comet", Zone.SKY, true, false, 2..4, dbl(195.0, 42.0), 95.0, 72.0, "der Komet", "la comète", "the comet", "Der Komet hat einen anderen Schweif.") { o, c, d, _ ->
            for (i in 0 until o.d) {
                val y = -5f + i * 10f / (o.d - 1)
                bandSegment(0f, y, -24f, y * 1.9f, if (i % 2 == 1) d else c, 2.2f)
            }
            fill(sil("cometh"), c)
            shade("cometh") { fill("M-4 3H16V10H-4Z", d) }
            light("M2-4a5 5 0 0 1 5-3", 0.85f)
        },
        Figure("wusel", Zone.ANY, false, false, 0..0, dbl(210.0), 70.0, 97.0, "Wusel", "Wusel", "Wusel", "") { _, c, d, _ ->
            fill(sil("wusel"), c)
            shade("wusel") { fill("M-26 4H26V14H-26Z", d) }
            eye(-5f, -2f, 3.2f, 0f)
            eye(5f, -2f, 3.2f, 0f)
            circle(-10f, 3f, 2.4f, rgb("#ff9fb4"), stroke = false)
            circle(10f, 3f, 2.4f, rgb("#ff9fb4"), stroke = false)
            line("M-3 4q3 3 6 0", INK, 1.3f)
        },
    ).associateBy { it.key }

    operator fun get(key: String): Figure = ALL.getValue(key)

    /**
     * Draws a placed figure: a soft ground shadow (when [shadow] and it stands on the ground),
     * then the figure itself, moved, turned, flipped and scaled.
     */
    fun draw(ink: Ink, o: Obj, shadow: Boolean) {
        if (o.hide) return
        val fig = this[o.t]
        val c = hsl(o.h, o.sa, o.l)
        val d = hsl(o.h, o.sa, o.l - 16)
        val l = hsl(o.h, o.sa, o.l + 14)
        val cv = ink.canvas
        if (shadow && fig.zone == Zone.GROUND) {
            ink.ellipse(o.x.toFloat(), (o.y + 21 * o.s).toFloat(), (15 * o.s).toFloat(), (3.5 * o.s).toFloat(), Color.BLACK, stroke = false, alpha = 0.13f)
        }
        cv.save()
        cv.translate(o.x.toFloat(), o.y.toFloat())
        cv.rotate(o.r.toFloat())
        cv.scale((if (o.f) -o.s else o.s).toFloat(), o.s.toFloat())
        val w = ink.width
        val out = ink.outline
        ink.width = (2.4 / o.s).toFloat()
        ink.outline = true
        fig.draw(ink, o, c, d, l)
        ink.width = w
        ink.outline = out
        cv.restore()
    }
}
