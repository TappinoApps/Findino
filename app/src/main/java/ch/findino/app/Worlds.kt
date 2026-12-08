package ch.findino.app

import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import kotlin.math.roundToInt

/** A world of the free game: its figures, where they may stand, and its painted background (400 × 300). */
class World(
    val key: String,
    val name: String,
    val color: Int,
    val types: List<String>,
    private val sky: IntRange,
    private val ground: IntRange,
    private val any: IntRange,
    val background: (Ink) -> Unit,
) {
    fun zone(z: Zone): IntRange = when (z) {
        Zone.SKY -> sky
        Zone.GROUND -> ground
        Zone.ANY -> any
    }
}

object Worlds {
    private fun gradient(ink: Ink, top: Int, bottom: Int) {
        val p = Paint().apply { shader = LinearGradient(0f, 0f, 0f, 300f, top, bottom, Shader.TileMode.CLAMP) }
        ink.canvas.drawRect(0f, 0f, 400f, 300f, p)
    }

    private fun tufts(ink: Ink, points: List<Pair<Int, Int>>, color: Int) {
        val d = points.joinToString("") { (x, y) -> "M$x ${y}q-1-5-4-7M$x ${y}q0-6 1-8M$x ${y}q2-4 5-5" }
        ink.line(d, color, 1.4f)
    }

    private fun farm(ink: Ink) {
        gradient(ink, rgb("#4fb8ff"), rgb("#c4ecff"))
        ink.width = 2f
        ink.fill("M-5 150Q100 112 210 142T405 132V305H-5Z", rgb("#a8ea6e"))
        listOf(
            Triple(34, 135, 7), Triple(46, 131, 9), Triple(146, 124, 7), Triple(158, 122, 9),
            Triple(170, 128, 6), Triple(318, 148, 8), Triple(330, 144, 10), Triple(344, 145, 7),
        ).forEach { (x, y, r) ->
            ink.fill("M${x - 1} ${y + r - 1}v5h2v-5Z", rgb("#a0622e"), w = 1f)
            ink.circle(x.toFloat(), y.toFloat(), r.toFloat(), rgb("#4fbf3e"), w = 1.5f)
            ink.line("M${x + r * 0.2} ${y + r * 0.9}a$r $r 0 0 0 ${r * 0.75} ${-r * 0.7}", rgb("#2f9a2a"), 1.6f)
        }
        ink.fill("M232 151V138H252V151Z", rgb("#fff1c9"), w = 1.4f)
        ink.fill("M229 139L242 130L255 139Z", rgb("#ff4b3e"), w = 1.4f)
        ink.fill("M240 151V145H244V151Z", rgb("#2a2a6a"), w = 1f)
        ink.fill("M-5 186Q120 158 240 183T405 173V305H-5Z", rgb("#6fd147"))
        ink.fill("M-5 222Q140 200 260 218T405 210V305H-5Z", rgb("#5cc23f"), stroke = false)
        ink.fill("M172 305Q190 232 226 186L246 186Q222 240 252 305Z", rgb("#ffd27a"))
        ink.fill("M174 303Q191 233 227 187L232 187Q206 238 199 303Z", rgb("#e8b55a"), stroke = false)
        listOf(floatArrayOf(205f, 250f, 3f, 2f), floatArrayOf(220f, 282f, 2.6f, 1.8f), floatArrayOf(236f, 214f, 2f, 1.4f), floatArrayOf(228f, 236f, 1.8f, 1.3f))
            .forEach { (x, y, a, b) -> ink.ellipse(x, y, a, b, rgb("#d9a04a"), w = 0.8f) }
        tufts(ink, listOf(30 to 200, 92 to 232, 140 to 212, 290 to 205, 350 to 226, 380 to 196, 60 to 268, 320 to 276, 150 to 290), rgb("#2f8a2a"))
        listOf(Triple(20, 236, "#fff"), Triple(118, 256, "#ff4fa1"), Triple(272, 248, "#fff"), Triple(368, 262, "#ffd400"), Triple(84, 288, "#ff4fa1"))
            .forEach { (x, y, c) -> ink.circle(x.toFloat(), y.toFloat(), 2.2f, rgb(c), w = 0.8f) }
    }

    private fun sea(ink: Ink) {
        val r = seededRandom(7)
        gradient(ink, rgb("#3ccaf4"), rgb("#0a5aa4"))
        ink.fill("M60 0h40L40 300H-20ZM220 0h30L200 300h-60ZM330 0h25L330 300h-50Z", Color.WHITE, stroke = false, alpha = 0.09f)
        ink.fill("M-5 250Q20 196 52 226Q70 200 98 228Q112 214 128 236V260H-5Z", rgb("#0b6aa6"), stroke = false, alpha = 0.6f)
        ink.fill("M290 250Q312 206 340 228Q362 196 405 222V260H290Z", rgb("#0b6aa6"), stroke = false, alpha = 0.6f)
        ink.line("M150 246v-26m0 10l-8-8m8 2l7-9M168 246v-18m0 6l6-6", rgb("#1d7fc0"), 4f, 0.7f)
        val bubble = Paint(Paint.ANTI_ALIAS_FLAG)
        repeat(16) {
            val x = (r() * 400).roundToInt().toFloat()
            val y = (r() * 215).roundToInt().toFloat()
            val rad = (1.5 + r() * 3).toFloat()
            bubble.style = Paint.Style.FILL
            bubble.color = withAlpha(rgb("#bfefff"), 0.25f)
            ink.canvas.drawCircle(x, y, rad, bubble)
            bubble.style = Paint.Style.STROKE
            bubble.strokeWidth = 0.9f
            bubble.color = withAlpha(Color.WHITE, 0.55f)
            ink.canvas.drawCircle(x, y, rad, bubble)
        }
        ink.width = 2f
        ink.fill("M-5 248Q110 232 210 250T405 242V305H-5Z", rgb("#ffe08a"))
        ink.fill("M-5 274Q140 260 260 274T405 270V305H-5Z", rgb("#f2c766"), stroke = false)
        ink.line("M40 262q8-3 16 0M120 280q8-3 16 0M250 262q8-3 16 0M330 284q8-3 16 0M190 292q8-3 16 0", rgb("#d9a94a"), 1.4f)
        listOf(floatArrayOf(70f, 276f, 3f, 2f), floatArrayOf(288f, 286f, 2.6f, 1.8f), floatArrayOf(172f, 262f, 2f, 1.5f), floatArrayOf(360f, 258f, 2.2f, 1.6f))
            .forEach { (x, y, a, b) -> ink.ellipse(x, y, a, b, rgb("#c9a25a"), w = 0.8f) }
    }

    private fun space(ink: Ink) {
        val r = seededRandom(42)
        gradient(ink, rgb("#170e4a"), rgb("#4a2492"))
        ink.ellipse(300f, 90f, 140f, 58f, rgb("#ff5fd2"), stroke = false, alpha = 0.14f)
        ink.ellipse(90f, 170f, 120f, 46f, rgb("#5fd0ff"), stroke = false, alpha = 0.12f)
        repeat(70) {
            val x = (r() * 400).roundToInt().toFloat()
            val y = (r() * 245).roundToInt().toFloat()
            val rad = (0.4 + r() * 1).toFloat()
            val o = (0.35 + r() * 0.6).toFloat()
            ink.circle(x, y, rad, Color.WHITE, stroke = false, alpha = o)
        }
        listOf(60 to 40, 190 to 24, 350 to 150, 120 to 210, 260 to 190).forEach { (x, y) ->
            ink.fill("M$x ${y - 5}L${x + 1.2} ${y - 1.2}L${x + 5} ${y}L${x + 1.2} ${y + 1.2}L$x ${y + 5}L${x - 1.2} ${y + 1.2}L${x - 5} ${y}L${x - 1.2} ${y - 1.2}Z", rgb("#fff8c0"), stroke = false)
        }
        ink.width = 2f
        ink.fill("M-5 262Q200 236 405 262V305H-5Z", rgb("#8a6ad8"))
        ink.fill("M-5 284Q200 268 405 284V305H-5Z", rgb("#7558c8"), stroke = false)
        ink.ellipse(80f, 282f, 18f, 4.5f, rgb("#6a4cc0"), w = 1.5f)
        ink.ellipse(300f, 276f, 24f, 5.5f, rgb("#6a4cc0"), w = 1.5f)
        ink.ellipse(190f, 292f, 10f, 3f, rgb("#6a4cc0"), w = 1.2f)
    }

    val ALL: List<World> = listOf(
        World("farm", "Bauernhof", rgb("#2fae62"), listOf("chicken", "pig", "flower", "tree", "barn", "sun", "cloud", "fence"), 25..115, 168..285, 25..285, ::farm),
        World("sea", "Unterwasser", rgb("#1e8fd0"), listOf("fish", "starfish", "crab", "shell", "seaweed", "jelly"), 25..215, 240..288, 25..215, ::sea),
        World("space", "Weltraum", rgb("#6d4bd8"), listOf("planet", "rocket", "star", "moon", "ufo", "alien", "comet"), 25..240, 252..288, 25..240, ::space),
    )

    operator fun get(key: String): World = ALL.firstOrNull { it.key == key } ?: ALL[0]
}
