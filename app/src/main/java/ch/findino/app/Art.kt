package ch.findino.app

import android.view.View

import android.content.Context
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint

/** Fips, the detective fox, with his cap and magnifying glass; [sleepy] closes his eyes. */
fun Ink.fox(sleepy: Boolean = false) {
    ellipse(62f, 116f, 36f, 6f, Color.BLACK, stroke = false, alpha = 0.15f)
    width = 3.2f
    outline = true
    val orange = rgb("#ff7a1a")
    fill("M24 52L17 12L52 32Z", orange)
    fill("M96 52L103 12L68 32Z", orange)
    fill("M27 44L23 21L42 33Z", rgb("#fff1e0"))
    fill("M93 44L97 21L78 33Z", rgb("#fff1e0"))
    fill("M18 50Q60 18 102 50Q100 86 60 108Q20 86 18 50Z", orange)
    fill("M60 108Q100 86 102 50Q94 43 82 38Q86 72 60 108Z", rgb("#e05a00"), stroke = false)
    fill("M30 48Q44 34 60 31Q46 40 36 54Z", Color.WHITE, stroke = false, alpha = 0.55f)
    fill("M24 64Q44 70 60 108Q32 94 24 64Z", Color.WHITE)
    fill("M96 64Q76 70 60 108Q88 94 96 64Z", Color.WHITE)
    fill("M28 36Q60 0 92 36Z", rgb("#8b4fd8"))
    fill("M76 22.5Q84 27 92 36H76Z", rgb("#6a37b8"), stroke = false)
    line("M33 31Q60 22 87 31", rgb("#ffd400"), 5f)
    ellipse(60f, 37f, 40f, 7f, rgb("#6a37b8"))
    val brown = rgb("#2a1a0a")
    if (sleepy) {
        line("M40 60q6 5 12 0M68 60q6 5 12 0", brown, 3.5f)
    } else {
        circle(46f, 59f, 5.5f, brown)
        circle(74f, 59f, 5.5f, brown)
        circle(48f, 57f, 1.8f, Color.WHITE, stroke = false)
        circle(76f, 57f, 1.8f, Color.WHITE, stroke = false)
    }
    ellipse(60f, 80f, 7f, 5f, brown)
    line("M52 89q8 6 16 0", brown, 2.5f)
    line("M92 102L80 118", rgb("#6b4a2b"), 8f)
    circle(101f, 90f, 14f, rgb("#bfe6ff"), stroke = false, alpha = 0.75f)
    line("M87 90a14 14 0 1 0 28 0a14 14 0 1 0-28 0", rgb("#6b4a2b"), 5f)
    line("M95 84q4-3 8-1", Color.WHITE, 2.5f)
}

/** Wusel, the little cloud sprite. */
fun Ink.wusel() {
    width = 2f
    outline = true
    shading = true
    Figures["wusel"].draw(this, Obj("wusel", 0.0, 0.0, 1.0, 22.0, 210.0, 70.0, 97.0, false, 0.0, 0), hsl(210.0, 70.0, 97.0), hsl(225.0, 60.0, 84.0), 0)
}

/** A sticker: the figure on a round white label, a golden one for Wusel. */
fun Ink.sticker(s: Sticker?) {
    val p = Paint(Paint.ANTI_ALIAS_FLAG)
    if (s == null) {
        p.style = Paint.Style.STROKE
        p.strokeWidth = 2.5f
        p.color = withAlpha(Look.ink, 0.3f)
        p.pathEffect = DashPathEffect(floatArrayOf(5f, 5f), 0f)
        canvas.drawCircle(0f, 0f, 26f, p)
        return
    }
    val gold = s.t == "wusel"
    p.color = rgb(if (gold) "#fff3c4" else "#ffffff")
    canvas.drawCircle(0f, 0f, 27f, p)
    p.style = Paint.Style.STROKE
    p.strokeWidth = if (gold) 5f else 3.5f
    p.color = rgb(if (gold) "#e0a800" else "#ffcc33")
    canvas.drawCircle(0f, 0f, 27f, p)
    shading = false
    Figures.draw(this, Obj(s.t, 0.0, 2.0, 0.95, 20.9, s.h, s.sa, s.l, false, 0.0, s.d), shadow = false)
    shading = true
}

/** One of the three stars of a solved picture. */
fun Ink.winStar(gold: Boolean) {
    width = 2f
    shape(Svg.path(Figures.starPath(5, 18.0, 8.0)), rgb(if (gold) "#ffcc33" else "#cccccc"), rgb(if (gold) "#e09a00" else "#aaaaaa"), 2f)
}

/** Fips' head, painted in the same watercolor style as the pictures; the sleepy one stays drawn. */
fun Context.foxView(sleepy: Boolean = false): View =
    if (sleepy) ArtView(this, -4f, -4f, 132f, 132f) { fox(true) }
    else FipsView(this)

private var fipsBitmap: android.graphics.Bitmap? = null

class FipsView(context: Context) : View(context) {
    private val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG or android.graphics.Paint.FILTER_BITMAP_FLAG)
    private val dst = android.graphics.RectF()

    init {
        contentDescription = "Fips"
        if (fipsBitmap == null) fipsBitmap = context.assetBitmap("art/fips.png")
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = if (MeasureSpec.getMode(widthMeasureSpec) == MeasureSpec.UNSPECIFIED) context.dp(64) else MeasureSpec.getSize(widthMeasureSpec)
        val h = if (MeasureSpec.getMode(heightMeasureSpec) == MeasureSpec.UNSPECIFIED) w else MeasureSpec.getSize(heightMeasureSpec)
        setMeasuredDimension(w, h)
    }

    override fun onDraw(canvas: android.graphics.Canvas) {
        val b = fipsBitmap ?: return
        val s = kotlin.math.min(width, height).toFloat()
        dst.set((width - s) / 2, (height - s) / 2, (width + s) / 2, (height + s) / 2)
        canvas.drawBitmap(b, null, dst, paint)
    }
}
fun Context.wuselView() = ArtView(this, -28f, -24f, 56f, 46f) { wusel() }
fun Context.stickerView(s: Sticker?) = ArtView(this, -30f, -30f, 60f, 60f) { sticker(s) }
fun Context.starView(gold: Boolean) = ArtView(this, -20f, -20f, 40f, 40f) { winStar(gold) }

/** The icons of the game bar, drawn in a 24 × 24 box. */
object Icons {
    val hint: Ink.(Int) -> Unit = { c ->
        shape(Svg.path("M9 18h6M10 21h4M12 3a6 6 0 0 0-3.5 10.9c.6.5 1 1.2 1 2.1h5c0-.9.4-1.6 1-2.1A6 6 0 0 0 12 3z"), Look.SUN, c, 2.4f)
    }

    fun sound(muted: Boolean): Ink.(Int) -> Unit = { c ->
        shape(Svg.path("M4 9v6h4l5 4V5L8 9Z"), c, c, 2.4f)
        line(if (muted) "M17 9l5 6M22 9l-5 6" else "M16.5 8.5a5 5 0 0 1 0 7M19 6a8.5 8.5 0 0 1 0 12", c, 2.4f)
    }

    val again: Ink.(Int) -> Unit = { c ->
        line("M20 11a8 8 0 1 0-2.3 5.7", c, 2.6f)
        line("M20 4v7h-7", c, 2.6f)
    }
}
