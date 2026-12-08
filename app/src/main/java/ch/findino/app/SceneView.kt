package ch.findino.app

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.animation.OvershootInterpolator
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/** Loads a picture from the app's assets, [sample] times smaller on each side. */
fun Context.assetBitmap(path: String, sample: Int = 1): Bitmap? = try {
    assets.open(path).use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) }
} catch (_: Exception) {
    null
}

/**
 * One of the two pictures: generated figures on a world or a painted image, 400 scene units wide.
 * On top it shows the circles of found differences, the pulsing hint ring and the puffs of wrong taps.
 * With [framed] it sits in a white photo frame with an inked border and a hard shadow.
 */
class SceneView(context: Context, private val framed: Boolean = true) : View(context) {
    private class Mark(val x: Float, val y: Float, val r: Float, val color: Int, val born: Long)
    private class Puff(val x: Float, val y: Float, val text: String, val born: Long)

    private var world: World? = null
    private var objs: List<Obj> = emptyList()
    private var image: Bitmap? = null

    /** Height of the scene in scene units (300 for generated worlds). */
    var sceneHeight = 300f
        private set

    private var cache: Bitmap? = null
    private var cacheValid = false
    private val marks = ArrayList<Mark>()
    private val puffs = ArrayList<Puff>()
    private var hintX = 0f
    private var hintY = 0f
    private var hintR = 0f
    private var hintUntil = 0L

    /** Called with the tapped point in scene units. */
    var onTap: ((Float, Float) -> Unit)? = null

    private val density = resources.displayMetrics.density
    private val border = if (framed) 4 * density else 0f
    private val pad = if (framed) 6 * density else 0f
    val shadow = if (framed) 7 * density else 0f
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val rect = RectF()
    private val clip = Path()
    private val pop = OvershootInterpolator(2.2f)

    /** Width plus height taken by the frame around the picture. */
    val decoration: Float get() = 2 * (border + pad) + shadow

    fun showWorld(world: World, objs: List<Obj>) {
        this.world = world
        this.objs = objs
        image = null
        sceneHeight = 300f
        reset()
    }

    fun showImage(bitmap: Bitmap?, height: Float) {
        world = null
        objs = emptyList()
        image = bitmap
        sceneHeight = height
        reset()
    }

    private fun reset() {
        marks.clear()
        puffs.clear()
        hintUntil = 0
        cacheValid = false
        requestLayout()
        invalidate()
    }

    fun setMarks(list: List<Triple<Diff, Int, Boolean>>) {
        val now = SystemClock.uptimeMillis()
        marks.clear()
        for ((d, color, fresh) in list) marks.add(Mark(d.x.toFloat(), d.y.toFloat(), min(d.r, 46.0).toFloat(), color, if (fresh) now else 0L))
        invalidate()
    }

    fun showHint(d: Diff) {
        hintX = d.x.toFloat()
        hintY = d.y.toFloat()
        hintR = min(d.r * 1.7, 70.0).toFloat()
        hintUntil = SystemClock.uptimeMillis() + 2600
        invalidate()
    }

    fun clearHint() {
        hintUntil = 0
        invalidate()
    }

    fun puff(x: Float, y: Float, text: String) {
        puffs.add(Puff(x, y, text, SystemClock.uptimeMillis()))
        invalidate()
    }

    private val scale: Float get() = (width - decoration) / 400f

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val content = w - decoration
        setMeasuredDimension(w, (content * sceneHeight / 400f + decoration).roundToInt())
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        cacheValid = false
    }

    private fun renderCache() {
        val cw = (width - decoration).roundToInt()
        val ch = (cw * sceneHeight / 400f).roundToInt()
        if (cw <= 0 || ch <= 0) return
        var bmp = cache
        if (bmp == null || bmp.width != cw || bmp.height != ch) {
            bmp?.recycle()
            bmp = Bitmap.createBitmap(cw, ch, Bitmap.Config.ARGB_8888)
            cache = bmp
        }
        bmp.eraseColor(Color.TRANSPARENT)
        val c = Canvas(bmp)
        val k = cw / 400f
        c.scale(k, k)
        c.clipRect(0f, 0f, 400f, sceneHeight)
        val w = world
        if (w != null) {
            val ink = Ink(c)
            w.background(ink)
            for (o in objs.sortedBy { it.y }) Figures.draw(ink, o, shadow = true)
        } else {
            image?.let {
                val src = android.graphics.Rect(0, 0, it.width, it.height)
                c.drawBitmap(it, src, RectF(0f, 0f, 400f, sceneHeight), paint)
            }
        }
        cacheValid = true
    }

    override fun onDraw(canvas: Canvas) {
        if (width <= 0) return
        val inner = border + pad
        val cw = width - decoration
        val ch = cw * sceneHeight / 400f
        if (framed) {
            val r = 10 * density
            rect.set(border / 2, border / 2, width - shadow - border / 2, height - shadow - border / 2)
            paint.style = Paint.Style.FILL
            paint.color = Look.line
            rect.offset(shadow, shadow)
            canvas.drawRoundRect(rect, r, r, paint)
            rect.offset(-shadow, -shadow)
            paint.color = Color.WHITE
            canvas.drawRoundRect(rect, r, r, paint)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = border
            paint.color = Look.line
            canvas.drawRoundRect(rect, r, r, paint)
            paint.style = Paint.Style.FILL
        }
        if (!cacheValid) renderCache()
        canvas.save()
        canvas.translate(inner, inner)
        val cr = (if (framed) 4 else 12) * density
        clip.reset()
        clip.addRoundRect(0f, 0f, cw, ch, cr, cr, Path.Direction.CW)
        canvas.clipPath(clip)
        cache?.let { canvas.drawBitmap(it, 0f, 0f, paint) }
        val k = scale
        canvas.scale(k, k)
        val animating = drawOverlays(canvas)
        canvas.restore()
        if (animating) postInvalidateOnAnimation()
    }

    /** Draws marks, hint and puffs in scene units; true while something still moves. */
    private fun drawOverlays(canvas: Canvas): Boolean {
        val now = SystemClock.uptimeMillis()
        var moving = false
        paint.pathEffect = null
        for (m in marks) {
            val t = if (m.born == 0L) 1f else ((now - m.born) / 450f).coerceIn(0f, 1f)
            if (t < 1f) moving = true
            val s = 0.2f + 0.8f * pop.getInterpolation(t)
            paint.style = Paint.Style.STROKE
            paint.color = Color.WHITE
            paint.strokeWidth = 9f
            canvas.drawCircle(m.x, m.y, m.r * s, paint)
            paint.color = m.color
            paint.strokeWidth = 4f
            canvas.drawCircle(m.x, m.y, m.r * s, paint)
        }
        if (now < hintUntil) {
            moving = true
            val phase = ((hintUntil - now) % 1200) / 1200.0
            val a = (0.35 + 0.65 * (0.5 + 0.5 * sin(phase * 2 * Math.PI))).toFloat()
            paint.style = Paint.Style.FILL
            paint.color = withAlpha(Color.WHITE, 0.2f * a)
            canvas.drawCircle(hintX, hintY, hintR, paint)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 4f
            paint.color = withAlpha(Color.WHITE, a)
            paint.pathEffect = DashPathEffect(floatArrayOf(9f, 6f), 0f)
            canvas.drawCircle(hintX, hintY, hintR, paint)
            paint.pathEffect = null
        } else if (hintUntil != 0L) {
            hintUntil = 0
        }
        val it = puffs.iterator()
        while (it.hasNext()) {
            val p = it.next()
            val t = (now - p.born) / 900f
            if (t >= 1f) {
                it.remove(); continue
            }
            moving = true
            val a = 1f - t
            paint.style = Paint.Style.FILL
            paint.color = withAlpha(Color.WHITE, 0.85f * a)
            canvas.drawCircle(p.x, p.y, 13f, paint)
            paint.color = withAlpha(rgb("#555555"), a)
            paint.textSize = 20f
            paint.typeface = Look.HEAVY
            paint.textAlign = Paint.Align.CENTER
            canvas.drawText(p.text, p.x, p.y + 7f, paint)
        }
        return moving
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        val tap = onTap ?: return false
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            val inner = border + pad
            val k = scale
            if (k > 0) tap((event.x - inner) / k, (event.y - inner) / k)
        }
        return true
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        cache?.recycle()
        cache = null
        cacheValid = false
    }
}

/**
 * Lays out the two pictures as large as they fit: side by side, or one above the other
 * when that leaves them bigger (on a phone held upright).
 */
class Stage(context: Context, private val left: SceneView, private val right: SceneView) : ViewGroup(context) {
    private val gap = context.dp(14)

    init {
        addView(left)
        addView(right)
    }

    private fun contentWidth(boxW: Int, boxH: Int): Float {
        val dec = left.decoration
        val aspect = 400f / left.sceneHeight
        return max(0f, min(boxW - dec, (boxH - dec) * aspect))
    }

    private var sideBySide = true
    private var frameW = 0

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        // The pictures go inside the padding: the stage clips to it, which cut off the frames' outer edges.
        val w = MeasureSpec.getSize(widthMeasureSpec) - paddingLeft - paddingRight
        val h = MeasureSpec.getSize(heightMeasureSpec) - paddingTop - paddingBottom
        val a = contentWidth((w - gap) / 2, h)
        val b = contentWidth(w, (h - gap) / 2)
        sideBySide = a >= b
        frameW = ((if (sideBySide) a else b) + left.decoration).toInt()
        val spec = MeasureSpec.makeMeasureSpec(frameW, MeasureSpec.EXACTLY)
        left.measure(spec, MeasureSpec.UNSPECIFIED)
        right.measure(spec, MeasureSpec.UNSPECIFIED)
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), MeasureSpec.getSize(heightMeasureSpec))
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val w = r - l - paddingLeft - paddingRight
        val h = b - t - paddingTop - paddingBottom
        val fh = left.measuredHeight
        if (sideBySide) {
            val x0 = paddingLeft + (w - 2 * frameW - gap) / 2
            val y0 = paddingTop + (h - fh) / 2
            left.layout(x0, y0, x0 + frameW, y0 + fh)
            right.layout(x0 + frameW + gap, y0, x0 + 2 * frameW + gap, y0 + fh)
        } else {
            val x0 = paddingLeft + (w - frameW) / 2
            val y0 = paddingTop + (h - 2 * fh - gap) / 2
            left.layout(x0, y0, x0 + frameW, y0 + fh)
            right.layout(x0, y0 + fh + gap, x0 + frameW, y0 + 2 * fh + gap)
        }
    }
}
