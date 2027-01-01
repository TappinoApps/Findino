package ch.findino.app

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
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
 * Zoom and magnifier shared by the two pictures, so both always show the same part.
 * [z] is the zoom factor (1 = whole picture), [ox]/[oy] the top left corner of the visible part in scene units.
 */
class Zoom {
    var z = 1f
    var ox = 0f
    var oy = 0f
    var lensOn = false
    var lensX = 0f
    var lensY = 0f
    val views = ArrayList<SceneView>()

    fun clamp(height: Float) {
        z = z.coerceIn(1f, MAX)
        ox = ox.coerceIn(0f, 400f - 400f / z)
        oy = oy.coerceIn(0f, height - height / z)
    }

    fun reset() {
        z = 1f; ox = 0f; oy = 0f; lensOn = false
        changed()
    }

    fun changed() = views.forEach { it.invalidate() }

    companion object {
        const val MAX = 4f
        const val LENS = 2.5f
    }
}

/** How long a hint stays on the picture. */
private const val HINT_MS = 4000L
private const val HINT_YELLOW = 0xFFFFD23F.toInt()
private const val HINT_INK = 0xFF1F2433.toInt()

/**
 * One of the two pictures: generated figures on a world or a painted image, 400 scene units wide.
 * On top it shows the circles of found differences, the pulsing hint ring and the puffs of wrong taps.
 * With [framed] it sits in a white photo frame with an inked border and a hard shadow.
 */
class SceneView(context: Context, private val framed: Boolean = true, compact: Boolean = false) : View(context) {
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
    private val hintPath = Path()

    /** Called with the tapped point in scene units. */
    var onTap: ((Float, Float) -> Unit)? = null

    private val density = resources.displayMetrics.density
    private val border = if (framed) (if (compact) 3 else 4) * density else 0f
    private val pad = if (framed) (if (compact) 2 else 6) * density else 0f
    val shadow = if (framed) (if (compact) 4 else 7) * density else 0f

    /** Zoom shared with the other picture; null for pictures that do not zoom (menus, story map). */
    var zoom: Zoom? = null
        set(v) {
            field?.views?.remove(this)
            field = v
            v?.views?.add(this)
        }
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
        hintUntil = SystemClock.uptimeMillis() + HINT_MS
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
        val zm = zoom
        val z = zm?.z ?: 1f
        val k = scale
        var animating: Boolean
        if (z <= 1.001f) {
            cache?.let { canvas.drawBitmap(it, 0f, 0f, paint) }
            canvas.scale(k, k)
            animating = drawOverlays(canvas)
        } else {
            canvas.scale(k * z, k * z)
            canvas.translate(-zm!!.ox, -zm.oy)
            drawPicture(canvas)
            animating = drawOverlays(canvas)
        }
        canvas.restore()
        if (zm != null && zm.lensOn) drawLens(canvas, zm)
        if (animating) postInvalidateOnAnimation()
    }

    private val sceneRect = RectF()

    /** The picture itself in scene units: the painted image at full resolution, or the rendered world. */
    private fun drawPicture(canvas: Canvas) {
        sceneRect.set(0f, 0f, 400f, sceneHeight)
        val img = image
        if (img != null) canvas.drawBitmap(img, null, sceneRect, paint)
        else cache?.let { canvas.drawBitmap(it, null, sceneRect, paint) }
    }

    /** Screen position (inside this view) of a point given in scene units. */
    private fun toScreenX(x: Float): Float { val zm = zoom; val z = zm?.z ?: 1f; return border + pad + (x - (zm?.ox ?: 0f)) * scale * z }
    private fun toScreenY(y: Float): Float { val zm = zoom; val z = zm?.z ?: 1f; return border + pad + (y - (zm?.oy ?: 0f)) * scale * z }
    private fun toSceneX(x: Float): Float { val zm = zoom; val z = zm?.z ?: 1f; return (zm?.ox ?: 0f) + (x - border - pad) / (scale * z) }
    private fun toSceneY(y: Float): Float { val zm = zoom; val z = zm?.z ?: 1f; return (zm?.oy ?: 0f) + (y - border - pad) / (scale * z) }

    private val lensPath = Path()

    /** Fips' magnifier: a round window above the finger that shows the picture larger. */
    private fun drawLens(canvas: Canvas, zm: Zoom) {
        val r = 62 * density
        val fx = toScreenX(zm.lensX)
        val fy = toScreenY(zm.lensY)
        val cx = fx.coerceIn(r, width - r)
        val cy = (fy - r - 26 * density).let { if (it < r) fy + r + 26 * density else it }.coerceAtMost(height - r)
        val m = scale * zm.z * Zoom.LENS
        canvas.save()
        lensPath.reset()
        lensPath.addCircle(cx, cy, r, Path.Direction.CW)
        canvas.clipPath(lensPath)
        paint.style = Paint.Style.FILL
        paint.color = Color.WHITE
        canvas.drawCircle(cx, cy, r, paint)
        canvas.translate(cx, cy)
        canvas.scale(m, m)
        canvas.translate(-zm.lensX, -zm.lensY)
        drawPicture(canvas)
        drawOverlays(canvas)
        canvas.restore()
        paint.style = Paint.Style.STROKE
        paint.color = Look.line
        paint.strokeWidth = 5 * density
        canvas.drawCircle(cx, cy, r, paint)
        paint.color = Color.WHITE
        paint.strokeWidth = 2 * density
        canvas.drawCircle(cx, cy, r - 3.5f * density, paint)
        paint.style = Paint.Style.FILL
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
            // Visible on every picture: the rest of the picture gets darker (spotlight), around the place
            // a thick dark ring with a bright yellow ring inside, and a wave running outwards.
            val left = hintUntil - now
            val age = HINT_MS - left
            val fade = (min(age / 300f, left / 500f)).coerceIn(0f, 1f)
            val phase = (age % 1100) / 1100f
            hintPath.reset()
            hintPath.addCircle(hintX, hintY, hintR, Path.Direction.CW)
            canvas.save()
            canvas.clipOutPath(hintPath)
            paint.style = Paint.Style.FILL
            paint.color = withAlpha(Color.BLACK, 0.45f * fade)
            canvas.drawRect(0f, 0f, 400f, sceneHeight, paint)
            canvas.restore()
            paint.style = Paint.Style.STROKE
            val wave = hintR * (1f + 0.6f * phase)
            paint.strokeWidth = 5f
            paint.color = withAlpha(HINT_YELLOW, 0.9f * (1f - phase) * fade)
            canvas.drawCircle(hintX, hintY, wave, paint)
            val pulse = 1f + 0.06f * sin(phase * 2 * Math.PI).toFloat()
            paint.strokeWidth = 11f
            paint.color = withAlpha(HINT_INK, 0.85f * fade)
            canvas.drawCircle(hintX, hintY, hintR * pulse, paint)
            paint.strokeWidth = 5.5f
            paint.color = withAlpha(HINT_YELLOW, fade)
            canvas.drawCircle(hintX, hintY, hintR * pulse, paint)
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

    // Touch: a short tap answers, two fingers zoom both pictures, one finger moves a zoomed picture,
    // holding the finger still shows Fips' magnifier.
    private enum class Gesture { NONE, TAP, PAN, PINCH, LENS }
    private var gesture = Gesture.NONE
    private var downX = 0f
    private var downY = 0f
    private var lastX = 0f
    private var lastY = 0f
    private var pinchDist = 0f
    private var pinchZ = 1f
    private var pinchSceneX = 0f
    private var pinchSceneY = 0f
    private val slop = android.view.ViewConfiguration.get(context).scaledTouchSlop.toFloat()
    private val longPress = Runnable {
        val zm = zoom
        if (gesture == Gesture.TAP && zm != null) {
            gesture = Gesture.LENS
            zm.lensOn = true
            zm.lensX = toSceneX(lastX).coerceIn(0f, 400f)
            zm.lensY = toSceneY(lastY).coerceIn(0f, sceneHeight)
            performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
            zm.changed()
        }
    }

    private fun dist(e: MotionEvent) = kotlin.math.hypot(e.getX(0) - e.getX(1), e.getY(0) - e.getY(1))

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        val tap = onTap ?: return false
        val zm = zoom
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                gesture = Gesture.TAP
                downX = event.x; downY = event.y; lastX = event.x; lastY = event.y
                if (zm != null) postDelayed(longPress, 380)
            }
            MotionEvent.ACTION_POINTER_DOWN -> if (zm != null && event.pointerCount == 2) {
                removeCallbacks(longPress)
                zm.lensOn = false
                gesture = Gesture.PINCH
                pinchDist = max(1f, dist(event))
                pinchZ = zm.z
                val fx = (event.getX(0) + event.getX(1)) / 2
                val fy = (event.getY(0) + event.getY(1)) / 2
                pinchSceneX = toSceneX(fx); pinchSceneY = toSceneY(fy)
            }
            MotionEvent.ACTION_MOVE -> when (gesture) {
                Gesture.PINCH -> if (zm != null && event.pointerCount >= 2) {
                    zm.z = (pinchZ * dist(event) / pinchDist).coerceIn(1f, Zoom.MAX)
                    val fx = (event.getX(0) + event.getX(1)) / 2
                    val fy = (event.getY(0) + event.getY(1)) / 2
                    zm.ox = pinchSceneX - (fx - border - pad) / (scale * zm.z)
                    zm.oy = pinchSceneY - (fy - border - pad) / (scale * zm.z)
                    zm.clamp(sceneHeight)
                    zm.changed()
                }
                // Without zoom nothing else can be meant, so a small child's finger may slide a little.
                Gesture.TAP -> if (kotlin.math.hypot(event.x - downX, event.y - downY) > (if (zm == null) 4 * slop else slop)) {
                    removeCallbacks(longPress)
                    gesture = if (zm != null && zm.z > 1.001f) Gesture.PAN else Gesture.NONE
                    lastX = event.x; lastY = event.y
                }
                Gesture.PAN -> if (zm != null) {
                    zm.ox -= (event.x - lastX) / (scale * zm.z)
                    zm.oy -= (event.y - lastY) / (scale * zm.z)
                    zm.clamp(sceneHeight)
                    lastX = event.x; lastY = event.y
                    zm.changed()
                }
                Gesture.LENS -> if (zm != null) {
                    zm.lensX = toSceneX(event.x).coerceIn(0f, 400f)
                    zm.lensY = toSceneY(event.y).coerceIn(0f, sceneHeight)
                    zm.changed()
                }
                Gesture.NONE -> {}
            }
            MotionEvent.ACTION_UP -> {
                removeCallbacks(longPress)
                if (gesture == Gesture.TAP && scale > 0) tap(toSceneX(event.x), toSceneY(event.y))
                if (gesture == Gesture.LENS && zm != null) { zm.lensOn = false; zm.changed() }
                gesture = Gesture.NONE
            }
            MotionEvent.ACTION_CANCEL -> {
                removeCallbacks(longPress)
                if (zm != null && zm.lensOn) { zm.lensOn = false; zm.changed() }
                gesture = Gesture.NONE
            }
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
class Stage(context: Context, private val left: SceneView, private val right: SceneView, compact: Boolean = false) : ViewGroup(context) {
    private val gap = context.dp(if (compact) 6 else 14)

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
