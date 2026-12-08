package ch.findino.app

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/** The ink of all outlines in the cartoon pictures. */
const val INK = 0xFF121212.toInt()

/** Turns SVG path data ("M0 0L10 10Z", relative commands, arcs, smooth curves) into an Android [Path]. */
object Svg {
    private val cache = HashMap<String, Path>()

    /** A parsed path, shared: never change the result. */
    fun path(d: String): Path = cache.getOrPut(d) { parse(d) }

    fun parse(d: String): Path {
        val p = Path()
        val r = Reader(d)
        var x = 0f
        var y = 0f
        var sx = 0f
        var sy = 0f
        var cx = 0f // last control point, for S and T
        var cy = 0f
        var last = ' '
        var cmd = ' '
        while (true) {
            r.skip()
            if (r.end()) break
            val c = r.peek()
            if (c.isLetter() && c != 'e' && c != 'E') {
                cmd = c
                r.next()
            } else if (cmd == 'M') {
                cmd = 'L'
            } else if (cmd == 'm') {
                cmd = 'l'
            } else if (cmd == ' ' || cmd == 'Z' || cmd == 'z') {
                r.next()
                continue
            }
            val rel = cmd.isLowerCase()
            val ox = if (rel) x else 0f
            val oy = if (rel) y else 0f
            when (cmd.uppercaseChar()) {
                'M' -> {
                    x = ox + r.num(); y = oy + r.num()
                    p.moveTo(x, y); sx = x; sy = y
                }
                'L' -> {
                    x = ox + r.num(); y = oy + r.num()
                    p.lineTo(x, y)
                }
                'H' -> {
                    x = ox + r.num()
                    p.lineTo(x, y)
                }
                'V' -> {
                    y = oy + r.num()
                    p.lineTo(x, y)
                }
                'C' -> {
                    val x1 = ox + r.num(); val y1 = oy + r.num()
                    val x2 = ox + r.num(); val y2 = oy + r.num()
                    x = ox + r.num(); y = oy + r.num()
                    p.cubicTo(x1, y1, x2, y2, x, y)
                    cx = x2; cy = y2
                }
                'S' -> {
                    val x1 = if (last.uppercaseChar() == 'C' || last.uppercaseChar() == 'S') 2 * x - cx else x
                    val y1 = if (last.uppercaseChar() == 'C' || last.uppercaseChar() == 'S') 2 * y - cy else y
                    val x2 = ox + r.num(); val y2 = oy + r.num()
                    x = ox + r.num(); y = oy + r.num()
                    p.cubicTo(x1, y1, x2, y2, x, y)
                    cx = x2; cy = y2
                }
                'Q' -> {
                    val x1 = ox + r.num(); val y1 = oy + r.num()
                    x = ox + r.num(); y = oy + r.num()
                    p.quadTo(x1, y1, x, y)
                    cx = x1; cy = y1
                }
                'T' -> {
                    val smooth = last.uppercaseChar() == 'Q' || last.uppercaseChar() == 'T'
                    val x1 = if (smooth) 2 * x - cx else x
                    val y1 = if (smooth) 2 * y - cy else y
                    x = ox + r.num(); y = oy + r.num()
                    p.quadTo(x1, y1, x, y)
                    cx = x1; cy = y1
                }
                'A' -> {
                    val rx = r.num(); val ry = r.num(); val rot = r.num()
                    val large = r.flag(); val sweep = r.flag()
                    val ex = ox + r.num(); val ey = oy + r.num()
                    arc(p, x, y, ex, ey, rx, ry, rot, large, sweep)
                    x = ex; y = ey
                }
                'Z' -> {
                    p.close(); x = sx; y = sy
                }
                else -> r.next()
            }
            last = cmd
        }
        return p
    }

    /** An SVG elliptical arc from (x0, y0) to (x1, y1), as cubic curves. */
    private fun arc(p: Path, x0: Float, y0: Float, x1: Float, y1: Float, rxIn: Float, ryIn: Float, angle: Float, large: Boolean, sweep: Boolean) {
        if (x0 == x1 && y0 == y1) return
        var rx = abs(rxIn.toDouble())
        var ry = abs(ryIn.toDouble())
        if (rx == 0.0 || ry == 0.0) {
            p.lineTo(x1, y1); return
        }
        val phi = angle * PI / 180
        val cosP = cos(phi)
        val sinP = sin(phi)
        val dx = (x0 - x1) / 2.0
        val dy = (y0 - y1) / 2.0
        val x1p = cosP * dx + sinP * dy
        val y1p = -sinP * dx + cosP * dy
        val lambda = x1p * x1p / (rx * rx) + y1p * y1p / (ry * ry)
        if (lambda > 1) {
            val s = sqrt(lambda); rx *= s; ry *= s
        }
        val num = rx * rx * ry * ry - rx * rx * y1p * y1p - ry * ry * x1p * x1p
        val den = rx * rx * y1p * y1p + ry * ry * x1p * x1p
        var coef = sqrt(max(0.0, num / den))
        if (large == sweep) coef = -coef
        val cxp = coef * rx * y1p / ry
        val cyp = -coef * ry * x1p / rx
        val ccx = cosP * cxp - sinP * cyp + (x0 + x1) / 2.0
        val ccy = sinP * cxp + cosP * cyp + (y0 + y1) / 2.0
        fun ang(ux: Double, uy: Double, vx: Double, vy: Double): Double {
            val a = atan2(ux * vy - uy * vx, ux * vx + uy * vy)
            return a
        }
        val t1 = ang(1.0, 0.0, (x1p - cxp) / rx, (y1p - cyp) / ry)
        var dt = ang((x1p - cxp) / rx, (y1p - cyp) / ry, (-x1p - cxp) / rx, (-y1p - cyp) / ry)
        if (!sweep && dt > 0) dt -= 2 * PI
        if (sweep && dt < 0) dt += 2 * PI
        val segs = ceil(abs(dt) / (PI / 2)).toInt().coerceAtLeast(1)
        val step = dt / segs
        val k = 4.0 / 3.0 * tan(step / 4)
        var t = t1
        for (i in 0 until segs) {
            val c1 = cos(t); val s1 = sin(t)
            val c2 = cos(t + step); val s2 = sin(t + step)
            val e1x = c1 - k * s1; val e1y = s1 + k * c1
            val e2x = c2 + k * s2; val e2y = s2 - k * c2
            fun mx(px: Double, py: Double) = (cosP * rx * px - sinP * ry * py + ccx).toFloat()
            fun my(px: Double, py: Double) = (sinP * rx * px + cosP * ry * py + ccy).toFloat()
            p.cubicTo(mx(e1x, e1y), my(e1x, e1y), mx(e2x, e2y), my(e2x, e2y), mx(c2, s2), my(c2, s2))
            t += step
        }
    }

    private class Reader(private val s: String) {
        private var i = 0
        fun end() = i >= s.length
        fun peek() = s[i]
        fun next() {
            i++
        }

        fun skip() {
            while (i < s.length && (s[i] == ' ' || s[i] == ',' || s[i] == '\n' || s[i] == '\t' || s[i] == '\r')) i++
        }

        fun num(): Float {
            skip()
            val start = i
            if (i < s.length && (s[i] == '-' || s[i] == '+')) i++
            var dot = false
            while (i < s.length) {
                val c = s[i]
                if (c.isDigit()) i++
                else if (c == '.' && !dot) {
                    dot = true; i++
                } else break
            }
            if (i < s.length && (s[i] == 'e' || s[i] == 'E')) {
                i++
                if (i < s.length && (s[i] == '-' || s[i] == '+')) i++
                while (i < s.length && s[i].isDigit()) i++
            }
            return if (i > start) s.substring(start, i).toFloat() else 0f
        }

        fun flag(): Boolean {
            skip()
            val c = s[i]
            i++
            return c == '1'
        }
    }
}

/** A CSS hsl() color; the lightness is kept between 6 and 97 percent, like the original game does. */
fun hsl(h: Double, s: Double, l: Double): Int {
    val hue = (((h.roundToInt() % 360) + 360) % 360) / 360.0
    val sat = s / 100.0
    val lig = max(6.0, min(97.0, l)) / 100.0
    val q = if (lig < 0.5) lig * (1 + sat) else lig + sat - lig * sat
    val p = 2 * lig - q
    fun ch(tIn: Double): Int {
        var t = tIn
        if (t < 0) t += 1
        if (t > 1) t -= 1
        val v = when {
            t < 1.0 / 6 -> p + (q - p) * 6 * t
            t < 1.0 / 2 -> q
            t < 2.0 / 3 -> p + (q - p) * (2.0 / 3 - t) * 6
            else -> p
        }
        return (v * 255).roundToInt().coerceIn(0, 255)
    }
    return Color.rgb(ch(hue + 1.0 / 3), ch(hue), ch(hue - 1.0 / 3))
}

/** A CSS hex color; the short form "#fff" is widened first, which Color.parseColor doesn't know. */
fun rgb(hex: String): Int = Color.parseColor(
    if (hex.length == 4 && hex[0] == '#') "#" + hex.substring(1).map { "$it$it" }.joinToString("") else hex
)

/** The seeded random numbers of the original game (mulberry32), so the same seed gives the same picture. */
fun seededRandom(seed: Long): () -> Double {
    var a = seed.toInt()
    return {
        a += 0x6D2B79F5
        var t = (a xor (a ushr 15)) * (1 or a)
        t = (t + (t xor (t ushr 7)) * (61 or t)) xor t
        ((t xor (t ushr 14)).toLong() and 0xFFFFFFFFL) / 4294967296.0
    }
}

/**
 * Draws the cartoon pictures: filled shapes with a dark outline, lines, highlights and eyes,
 * in the coordinates of the SVG drawings they come from.
 * [width] is the outline width shapes get unless they say otherwise; inside [shade] shapes have no outline.
 */
class Ink(val canvas: Canvas) {
    var width = 2f
    var outline = true

    /** False draws pictures without their clipped shading, as the stickers in the original are drawn. */
    var shading = true

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
    }

    fun shape(path: Path, fill: Int?, stroke: Int?, w: Float = width, alpha: Float = 1f) {
        if (fill != null) {
            fillPaint.color = fill
            if (alpha < 1f) fillPaint.alpha = (Color.alpha(fill) * alpha).roundToInt()
            canvas.drawPath(path, fillPaint)
        }
        if (stroke != null && w > 0f) {
            strokePaint.color = stroke
            if (alpha < 1f) strokePaint.alpha = (Color.alpha(stroke) * alpha).roundToInt()
            strokePaint.strokeWidth = w
            canvas.drawPath(path, strokePaint)
        }
    }

    /** A filled shape, with the outline unless [stroke] is false. */
    fun fill(d: String, color: Int, stroke: Boolean = outline, w: Float = width, alpha: Float = 1f) =
        shape(Svg.path(d), color, if (stroke) INK else null, w, alpha)

    /** Only a line, no fill. */
    fun line(d: String, color: Int = INK, w: Float = 1f, alpha: Float = 1f) = shape(Svg.path(d), null, color, w, alpha)

    fun segment(x1: Float, y1: Float, x2: Float, y2: Float, color: Int, w: Float) {
        strokePaint.color = color
        strokePaint.strokeWidth = w
        canvas.drawLine(x1, y1, x2, y2, strokePaint)
    }

    /** A colored line with a dark border, like a rubber band. */
    fun band(d: String, color: Int, w: Float) {
        line(d, INK, w + 2.6f)
        line(d, color, w)
    }

    fun bandSegment(x1: Float, y1: Float, x2: Float, y2: Float, color: Int, w: Float) {
        segment(x1, y1, x2, y2, INK, w + 2.6f)
        segment(x1, y1, x2, y2, color, w)
    }

    /** A white highlight. */
    fun light(d: String, o: Float = 0.65f) = fill(d, Color.WHITE, stroke = false, alpha = o)

    fun circle(x: Float, y: Float, r: Float, color: Int, stroke: Boolean = outline, w: Float = width, alpha: Float = 1f) {
        fillPaint.color = color
        if (alpha < 1f) fillPaint.alpha = (Color.alpha(color) * alpha).roundToInt()
        canvas.drawCircle(x, y, r, fillPaint)
        if (stroke && w > 0f) {
            strokePaint.color = INK
            if (alpha < 1f) strokePaint.alpha = (255 * alpha).roundToInt()
            strokePaint.strokeWidth = w
            canvas.drawCircle(x, y, r, strokePaint)
        }
    }

    fun ellipse(x: Float, y: Float, rx: Float, ry: Float, color: Int, stroke: Boolean = outline, w: Float = width, alpha: Float = 1f) {
        fillPaint.color = color
        if (alpha < 1f) fillPaint.alpha = (Color.alpha(color) * alpha).roundToInt()
        canvas.drawOval(x - rx, y - ry, x + rx, y + ry, fillPaint)
        if (stroke && w > 0f) {
            strokePaint.color = INK
            strokePaint.strokeWidth = w
            canvas.drawOval(x - rx, y - ry, x + rx, y + ry, strokePaint)
        }
    }

    /** A cartoon eye; [dx] moves the pupil sideways. */
    fun eye(x: Float, y: Float, r: Float, dx: Float = r * 0.3f) {
        val px = x + dx
        circle(x, y, r, Color.WHITE)
        circle(px, y, r * 0.5f, INK, stroke = false)
        circle(px + r * 0.22f, y - r * 0.28f, r * 0.2f, Color.WHITE, stroke = false)
    }

    /** Shading: what [block] draws stays inside the silhouette [key] and has no outline. */
    inline fun shade(key: String, block: () -> Unit) {
        if (!shading) return
        canvas.save()
        canvas.clipPath(Svg.path(Figures.silhouette(key)))
        val was = outline
        outline = false
        block()
        outline = was
        canvas.restore()
    }

    inline fun moved(x: Float, y: Float, degrees: Float = 0f, block: () -> Unit) {
        canvas.save()
        canvas.translate(x, y)
        if (degrees != 0f) canvas.rotate(degrees)
        block()
        canvas.restore()
    }
}
