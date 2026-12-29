package ch.findino.app

import android.content.Context
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.min
import kotlin.math.roundToInt

fun Context.dp(value: Int): Int = (value * resources.displayMetrics.density + 0.5f).toInt()
fun Context.dpf(value: Float): Float = value * resources.displayMetrics.density

fun withAlpha(color: Int, alpha: Float): Int = (color and 0xFFFFFF) or ((alpha * 255).roundToInt() shl 24)

/** The comic look: sunny yellow by day, night blue in dark mode (or as chosen in the parents' area), inked outlines and hard shadows. */
object Look {
    var dark = false
        private set
    var bg = 0; private set
    var ink = 0; private set
    var card = 0; private set
    var line = 0; private set
    const val MARK = 0xFFFF3B6B.toInt()
    const val SUN = 0xFFFFD23F.toInt()

    lateinit var BODY: Typeface; private set
    lateinit var BOLD: Typeface; private set
    lateinit var HEAVY: Typeface; private set
    lateinit var COMIC: Typeface; private set

    private var fontsLoaded = false

    fun update(context: Context) {
        // The parents' area can fix the look; otherwise it follows the phone's dark mode.
        dark = when (Store.theme) {
            "light" -> false
            "dark" -> true
            else -> (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        }
        bg = if (dark) rgb("#1d2a4a") else SUN
        ink = if (dark) rgb("#fff6e0") else rgb("#2a1a0a")
        card = if (dark) rgb("#2b3b63") else Color.WHITE
        line = if (dark) rgb("#05070f") else rgb("#1b1208")
        if (!fontsLoaded) {
            fun baloo(weight: Int) = try {
                Typeface.Builder(context.assets, "fonts/Baloo2-Variable.ttf").setFontVariationSettings("'wght' $weight").build()
            } catch (_: Exception) {
                Typeface.create(Typeface.DEFAULT, weight, false)
            }
            BODY = baloo(500)
            BOLD = baloo(700)
            HEAVY = baloo(800)
            COMIC = try {
                Typeface.createFromAsset(context.assets, "fonts/Bangers-Regular.ttf")
            } catch (_: Exception) {
                HEAVY
            }
            fontsLoaded = true
        }
    }
}

/**
 * A comic panel: a rounded shape with an inked border and a hard shadow to the bottom right.
 * The shadow lies inside the bounds, so views keep [shadow] free at their right and bottom.
 */
class ComicBox(
    private val density: Float,
    var fill: Int,
    private val radius: Float,
    private val border: Float = 3f,
    private val shadow: Float = 4f,
    var dashed: Boolean = false,
) : Drawable() {
    var borderColor = Look.line
    var outlineColor: Int? = null
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()

    override fun draw(canvas: Canvas) {
        val b = bounds
        val s = shadow * density
        val bw = border * density
        val r = min(radius * density, (b.height() - s) / 2f)
        rect.set(b.left + bw / 2, b.top + bw / 2, b.right - s - bw / 2, b.bottom - s - bw / 2)
        paint.pathEffect = null
        if (!dashed && s > 0) {
            paint.style = Paint.Style.FILL
            paint.color = Look.line
            rect.offset(s, s)
            canvas.drawRoundRect(rect, r, r, paint)
            rect.offset(-s, -s)
        }
        if (Color.alpha(fill) > 0) {
            paint.style = Paint.Style.FILL
            paint.color = fill
            canvas.drawRoundRect(rect, r, r, paint)
        }
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = bw
        paint.color = borderColor
        if (dashed) paint.pathEffect = android.graphics.DashPathEffect(floatArrayOf(10 * density, 7 * density), 0f)
        canvas.drawRoundRect(rect, r, r, paint)
        outlineColor?.let {
            paint.pathEffect = null
            paint.color = it
            paint.strokeWidth = 4 * density
            rect.inset(-4 * density, -4 * density)
            canvas.drawRoundRect(rect, r + 4 * density, r + 4 * density, paint)
        }
    }

    override fun setAlpha(alpha: Int) {}
    override fun setColorFilter(colorFilter: ColorFilter?) {}

    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}

/** The window background: the comic page with its fine halftone dots. */
class Halftone(private val density: Float) : Drawable() {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun draw(canvas: Canvas) {
        canvas.drawColor(Look.bg)
        paint.color = withAlpha(Look.line, 0.13f)
        val step = 14 * density
        val r = 1.5f * density
        var y = step / 2
        while (y < bounds.height()) {
            var x = step / 2
            while (x < bounds.width()) {
                canvas.drawCircle(x, y, r, paint)
                x += step
            }
            y += step
        }
    }

    override fun setAlpha(alpha: Int) {}
    override fun setColorFilter(colorFilter: ColorFilter?) {}

    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.OPAQUE
}

fun Context.ripple(content: Drawable, radius: Float): Drawable {
    val mask = GradientDrawable().apply {
        setColor(Color.WHITE)
        cornerRadius = dpf(radius)
    }
    return RippleDrawable(ColorStateList.valueOf(0x33000000), content, mask)
}

fun Context.comic(fill: Int = Look.card, radius: Float = 999f, shadow: Float = 4f) =
    ComicBox(resources.displayMetrics.density, fill, radius, shadow = shadow)

/** Text in the game's round font. */
fun Context.text(value: CharSequence, size: Float = 17f, face: Typeface = Look.BODY, color: Int = Look.ink): TextView =
    TextView(this).apply {
        text = value
        textSize = size
        typeface = face
        setTextColor(color)
        includeFontPadding = false
        setLineSpacing(0f, 1.1f)
    }

/** A heading in the comic font. */
fun Context.heading(value: CharSequence, size: Float = 24f): TextView = text(value, size, Look.COMIC).apply {
    letterSpacing = 0.03f
    setPadding(0, (textSize * 0.12f).toInt(), 0, 0) // The dots of Ä, Ö and Ü reach above the font's own top.
}

/** A rounded comic button with a label; [go] makes it the coral main action. */
fun Context.pill(label: CharSequence, go: Boolean = false, size: Float = 17f, onClick: () -> Unit): TextView =
    text(label, size, Look.BOLD, if (go) Color.WHITE else Look.ink).apply {
        gravity = Gravity.CENTER
        minHeight = dp(48)
        setPadding(dp(18), dp(6), dp(22), dp(10))
        background = ripple(comic(if (go) Look.MARK else Look.card), 999f)
        setOnClickListener { onClick() }
    }

fun View.enabledLook(enabled: Boolean) {
    isEnabled = enabled
    alpha = if (enabled) 1f else 0.45f
}

/** A round icon button; [icon] draws in a 24 × 24 box, in the color it is given. A [badge] shows a small number in its corner. */
class IconButton(context: Context, description: String, var icon: Ink.(Int) -> Unit) : View(context) {
    var badge: String = ""
        set(value) {
            field = value; invalidate()
        }

    /** Coral while Fips is talking, like the original's sound button. */
    var active = false
        set(value) {
            field = value
            box.fill = if (value) Look.MARK else Look.card
            invalidate()
        }
    private val box = context.comic(Look.card, 999f, 3f)
    private val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG)

    init {
        background = context.ripple(box, 999f)
        contentDescription = description
        isClickable = true
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val size = context.dp(if (resources.configuration.screenWidthDp < 560) 44 else 50)
        setMeasuredDimension(size, size)
    }

    override fun onDraw(canvas: Canvas) {
        val inner = width - context.dpf(3f)
        canvas.save()
        val k = inner * 0.52f / 24f
        canvas.translate(inner / 2f - 12 * k, inner / 2f - 12 * k)
        canvas.scale(k, k)
        val ink = Ink(canvas)
        ink.width = 2.4f
        ink.icon(if (active) Color.WHITE else Look.ink)
        canvas.restore()
        if (badge.isNotEmpty()) {
            val r = context.dpf(10f)
            badgePaint.color = Look.MARK
            canvas.drawCircle(width - r, r, r, badgePaint)
            badgePaint.color = Color.WHITE
            badgePaint.textSize = context.dpf(13f)
            badgePaint.typeface = Look.HEAVY
            badgePaint.textAlign = Paint.Align.CENTER
            canvas.drawText(badge, width - r, r + badgePaint.textSize * 0.36f, badgePaint)
        }
    }

    companion object {
        fun back(context: Context, onClick: () -> Unit) =
            IconButton(context, "Zurück") { c -> line("M15 5l-7 7 7 7", c, 3f) }.apply { setOnClickListener { onClick() } }
    }
}

/** A speech bubble for Fips, with its little tail pointing left at him. */
class Bubble(context: Context) : TextView(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val box = context.comic(Look.card, 18f)
    private val tail = Path()

    init {
        textSize = 17f
        typeface = Look.BOLD
        setTextColor(Look.ink)
        gravity = Gravity.CENTER_VERTICAL
        minHeight = context.dp(50)
        setPadding(context.dp(30), context.dp(8), context.dp(18), context.dp(12))
        includeFontPadding = false
        maxLines = 4
        ellipsize = TextUtils.TruncateAt.END
    }

    override fun onDraw(canvas: Canvas) {
        val t = context.dpf(16f)
        val s = context.dpf(4f)
        box.setBounds(t.toInt(), 0, width, height)
        box.draw(canvas)
        val cy = (height - s) / 2f
        val bw = context.dpf(3f)
        tail.reset()
        tail.moveTo(0f, cy)
        tail.lineTo(t + bw, cy - context.dpf(10f))
        tail.lineTo(t + bw, cy + context.dpf(10f))
        tail.close()
        paint.color = Look.line
        canvas.drawPath(tail, paint)
        tail.reset()
        tail.moveTo(context.dpf(7f), cy)
        tail.lineTo(t + bw * 1.6f, cy - context.dpf(6f))
        tail.lineTo(t + bw * 1.6f, cy + context.dpf(6f))
        tail.close()
        paint.color = Look.card
        canvas.drawPath(tail, paint)
        super.onDraw(canvas)
    }
}

/** The big title: coral comic letters with an inked outline and a hard shadow. */
class ComicTitle(context: Context, private val value: String, size: Float) : View(context) {
    private val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = context.dpf(size)
        typeface = Look.COMIC
        letterSpacing = 0.03f
        strokeJoin = Paint.Join.ROUND
    }
    private val offset = context.dpf(if (size > 50) 5f else 3f)
    private var layout: StaticLayout? = null

    /** The text size in dp; changing it lays the title out again. */
    var size: Float = size
        set(value) {
            if (field == value) return
            field = value
            paint.textSize = context.dpf(value)
            requestLayout()
            invalidate()
        }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val max = if (MeasureSpec.getMode(widthMeasureSpec) == MeasureSpec.UNSPECIFIED) Int.MAX_VALUE / 2 else MeasureSpec.getSize(widthMeasureSpec)
        val pad = (offset + context.dpf(4f)).toInt()
        val want = paint.measureText(value).toInt() + 1
        var w = minOf(want, max - pad).coerceAtLeast(1)
        fun build() = StaticLayout.Builder.obtain(value, 0, value.length, paint, w).setIncludePad(false).build()
        var l = build()
        // The measured width can come out a little short for StaticLayout, which then wraps the last letter: widen while there is room.
        val lines = if (want <= max - pad) 1 else Int.MAX_VALUE
        while (l.lineCount > lines && w < max - pad) {
            w = minOf(w + context.dp(4), max - pad)
            l = build()
        }
        layout = l
        setMeasuredDimension(w + pad, l.height + pad)
    }

    override fun onDraw(canvas: Canvas) {
        val l = layout ?: return
        val inset = context.dpf(2f)
        canvas.save()
        canvas.translate(inset + offset, inset + offset)
        paint.style = Paint.Style.FILL_AND_STROKE
        paint.strokeWidth = context.dpf(3f)
        paint.color = Look.line
        l.draw(canvas)
        canvas.restore()
        canvas.save()
        canvas.translate(inset, inset)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = context.dpf(6f)
        l.draw(canvas)
        paint.style = Paint.Style.FILL
        paint.color = Look.MARK
        l.draw(canvas)
        canvas.restore()
    }
}

/** Draws a picture made for a fixed box ([vx], [vy], [vw], [vh]), scaled to fit the view and centered. */
class ArtView(context: Context, private val vx: Float, private val vy: Float, private val vw: Float, private val vh: Float, var art: Ink.() -> Unit) : View(context) {
    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val wm = MeasureSpec.getMode(widthMeasureSpec)
        val h = MeasureSpec.getSize(heightMeasureSpec)
        val hm = MeasureSpec.getMode(heightMeasureSpec)
        when {
            wm == MeasureSpec.EXACTLY && hm == MeasureSpec.EXACTLY -> setMeasuredDimension(w, h)
            wm != MeasureSpec.UNSPECIFIED -> setMeasuredDimension(w, if (hm == MeasureSpec.EXACTLY) h else (w * vh / vw).roundToInt())
            else -> setMeasuredDimension(context.dp(64), context.dp(64))
        }
    }

    override fun onDraw(canvas: Canvas) {
        val k = min(width / vw, height / vh)
        canvas.save()
        canvas.translate((width - vw * k) / 2f, (height - vh * k) / 2f)
        canvas.scale(k, k)
        canvas.translate(-vx, -vy)
        art(Ink(canvas))
        canvas.restore()
    }
}

/** A grid of equally wide cells; the number of columns follows the width, or [narrowColumns] on phones. */
class Grid(context: Context, private val minCell: Int, private val narrowColumns: Int, private val gap: Int = context.dp(12)) : ViewGroup(context) {
    var columnsFor: ((Int) -> Int)? = null

    private fun columns(width: Int): Int {
        columnsFor?.let { return it(width) }
        if (resources.configuration.screenWidthDp < 600) return narrowColumns
        return ((width + gap) / (context.dp(minCell) + gap)).coerceAtLeast(1)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val cols = columns(w)
        val cell = (w - gap * (cols - 1)) / cols
        var h = 0
        var rowH = 0
        for (i in 0 until childCount) {
            val c = getChildAt(i)
            c.measure(MeasureSpec.makeMeasureSpec(cell, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED))
            rowH = maxOf(rowH, c.measuredHeight)
            if (i % cols == cols - 1 || i == childCount - 1) {
                h += rowH + if (i == childCount - 1) 0 else gap
                rowH = 0
            }
        }
        setMeasuredDimension(w, h)
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val w = r - l
        val cols = columns(w)
        val cell = (w - gap * (cols - 1)) / cols
        var y = 0
        var i = 0
        while (i < childCount) {
            var rowH = 0
            for (k in i until minOf(i + cols, childCount)) rowH = maxOf(rowH, getChildAt(k).measuredHeight)
            for (k in i until minOf(i + cols, childCount)) {
                val c = getChildAt(k)
                val x = (k - i) * (cell + gap)
                c.layout(x, y, x + cell, y + rowH)
            }
            y += rowH + gap
            i += cols
        }
    }
}

fun lp(w: Int, h: Int, weight: Float = 0f) = LinearLayout.LayoutParams(w, h, weight)
const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT
