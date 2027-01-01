package ch.findino.app

import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/** The start: two big doors, one to Fips' stories and one to the painted pictures, and a smaller one to «Fips sucht». */
class MainActivity : Screen() {
    private lateinit var column: LinearLayout
    private lateinit var albumButton: TextView
    private lateinit var story: Door
    private lateinit var pictures: Door
    private lateinit var seek: SeekDoor
    private lateinit var page: FitScrollView

    /** Each sets one size of the page for a compactness from 0 (as designed) to 1 (tightest). */
    private val compactors = mutableListOf<(Float) -> Unit>()

    /** What the pictures of the doors give up in height (in pixels) when a compact page is still too tall. */
    private var pictureCut = 0

    private val narrow get() = resources.configuration.screenWidthDp < 600

    /** A phone held sideways: only the doors and one slim row fit. */
    private val low get() = resources.configuration.screenHeightDp < 480

    /** The doors stand one below the other; sideways even a small phone has no room for that. */
    private val stacked get() = narrow && !low

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        column = MaxWidth(this, dp(1120)).apply {
            setPadding(dp(if (narrow) 12 else 24), dp(12), dp(if (narrow) 12 else 24), dp(if (low) 12 else 24))
        }
        compactors += { f -> column.setPadding(column.paddingLeft, dp(shrink(12, f, 0.6f)), column.paddingRight, dp(shrink(if (low) 12 else 24, f, 0.65f))) }
        if (low) {
            column.addView(LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                addView(hero(), lp(0, WRAP, 1f))
                addView(topButtons(), lp(WRAP, WRAP))
            }, lp(MATCH, WRAP).apply { bottomMargin = dp(8) })
        } else {
            column.addView(LinearLayout(this).apply {
                gravity = Gravity.END
                addView(topButtons())
            }, lp(MATCH, WRAP))
            val hero = hero()
            column.addView(hero, lp(MATCH, WRAP).apply { topMargin = dp(6); bottomMargin = dp(10) })
            val question = heading("Was möchtest du spielen?", if (narrow) 21f else 24f)
            column.addView(question, lp(MATCH, WRAP).apply { topMargin = dp(6); bottomMargin = dp(10) })
            compactors += { f ->
                question.textSize = shrink(if (narrow) 21f else 24f, f, 0.12f)
                for (v in listOf(hero, question)) v.setMargins(dp(shrink(6, f, 0.55f)), dp(shrink(10, f, 0.5f)))
            }
        }
        buildDoors()
        page = FitScrollView().apply {
            fitsSystemWindows = true
            isFillViewport = true
            addView(FrameLayout(context).apply {
                addView(column, FrameLayout.LayoutParams(MATCH, WRAP, Gravity.CENTER_HORIZONTAL))
            })
        }
        setContentView(page)
    }

    override fun onResume() {
        super.onResume()
        refresh()
        updates.onResume()
    }

    override fun onPause() {
        super.onPause()
        updates.onPause()
        Voice.hush()
    }

    override fun onBoxClosed() = updates.onBoxClosed()

    private fun refresh() {
        val pairs = Rules.pairs(this)
        albumButton.text = "Sticker-Album (${pairs.count { Store.isSolved(it.id) } + Store.sought.size})"
        val done = Store.chapters.size
        val next = Store.nextChapter()
        story.show(when {
            next == null -> "Geschafft! Du kannst jedes Kapitel nochmals spielen."
            done > 0 -> "Weiter mit Teil ${Rules.STORY[next].part}, Kapitel ${Rules.chapterNo(next)}: ${Rules.STORY[next].title}"
            else -> "${Rules.PARTS.size} Geschichten zum Miträtseln"
        }, done, Rules.STORY.size, "$done von ${Rules.STORY.size} Kapiteln")
        val solved = pairs.count { (Store.stars[it.id] ?: 0) > 0 }
        pictures.show(if (solved > 0) "$solved von ${pairs.size} Bildern gelöst"
            else "${pairs.map { Rules.pairWorld(it.id) }.distinct().size} Welten, ${pairs.size} Bilder",
            solved, pairs.size, "$solved von ${pairs.size} Bildern")
        val all = Seek.pictures(this)
        val sought = all.count { it.id in Store.sought }
        seek.show(if (sought > 0) "$sought von ${all.size} Bildern geschafft" else "Hör zu und tippe! Für die Kleinsten")
        page.fitAgain()
    }

    private fun topButtons() = Flow(this, dp(10), center = false).apply {
        val size = if (narrow || low) 14f else 17f
        albumButton = pill("Sticker-Album", size = size) { albumBox() }
        addView(albumButton)
        addView(pill("Elternbereich", size = size) { gateBox { parentBox() } })
    }

    private fun hero(): LinearLayout {
        val small = narrow || low
        val hero = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val foxSize = if (small) 64 else 170
        val fox = foxView()
        hero.addView(fox, lp(dp(foxSize), dp(foxSize)).apply { rightMargin = dp(if (small) 10 else 24) })
        compactors += { f -> fox.resize(dp(shrink(foxSize, f, 0.2f))) }
        val right = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val title = ComicTitle(this, "Findino", if (small) 46f else 68f)
        right.addView(title)
        compactors += { f -> title.size = shrink(if (small) 46f else 68f, f, 0.16f) }
        if (!small) {
            val bubble = Bubble(this).apply {
                text = "Hallo, ich bin Fips, der Detektiv-Fuchs. Willkommen bei Findino! In meinen Bildern hat sich etwas verändert. Hilfst du mir, die Unterschiede zu finden?"
                typeface = Look.BODY
                maxLines = 6
            }
            compactors += { f -> bubble.textSize = shrink(17f, f, 0.12f) }
            // Up to 540 dp wide, narrower on a small tablet held upright.
            right.addView(MaxWidth(this, dp(540)).apply { addView(bubble, lp(MATCH, WRAP)) }, lp(MATCH, WRAP).apply { topMargin = dp(10) })
        }
        hero.addView(right, lp(0, WRAP, 1f))
        return hero
    }

    // ---------- Fitting the page to the screen ----------

    /** [value] made smaller by up to [by] (a share of it) at compactness [f]. */
    private fun shrink(value: Int, f: Float, by: Float) = Math.round(value * (1f - by * f))
    private fun shrink(value: Float, f: Float, by: Float) = value * (1f - by * f)

    private fun View.resize(size: Int) {
        layoutParams.width = size
        setHeight(size)
    }

    private fun View.setHeight(height: Int) {
        layoutParams = layoutParams.apply { this.height = height }
    }

    private fun View.setMargins(top: Int, bottom: Int) {
        layoutParams = (layoutParams as LinearLayout.LayoutParams).apply { topMargin = top; bottomMargin = bottom }
    }

    /**
     * Scrolls the page, but where it is too tall, it first makes the spacing and the text a bit smaller, step by step,
     * and then the pictures of the doors lower, until the page fits. Only where that is not enough
     * (very large text on a small phone) it stays as designed and scrolls.
     */
    private inner class FitScrollView : ScrollView(this@MainActivity) {
        private var fittedFor = 0L
        private var compactness = 0f

        /** The texts have changed, so the page may need another size. */
        fun fitAgain() {
            fittedFor = 0L
            requestLayout()
        }

        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            val child = if (childCount > 0) getChildAt(0) else null
            val viewport = MeasureSpec.getSize(heightMeasureSpec) - paddingTop - paddingBottom
            val width = MeasureSpec.getSize(widthMeasureSpec) - paddingLeft - paddingRight
            val key = (width.toLong() shl 32) or viewport.toLong()
            // Only fit again when the room changes: the compactors ask for a new layout themselves.
            if (child != null && MeasureSpec.getMode(heightMeasureSpec) != MeasureSpec.UNSPECIFIED && viewport > 0 && width > 0 && key != fittedFor) {
                fittedFor = key
                val childWidth = MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY)
                fun heightAt(f: Float, cut: Int = 0): Int {
                    compact(f, cut)
                    child.measure(childWidth, MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED))
                    return child.measuredHeight
                }
                val full = heightAt(0f)
                if (full > viewport) {
                    var height = full
                    for (step in 1..COMPACT_STEPS) {
                        height = heightAt(step / COMPACT_STEPS.toFloat())
                        if (height <= viewport) break
                    }
                    if (height > viewport) {
                        val rows = if (stacked) 2 else 1
                        val cut = (height - viewport + rows - 1) / rows
                        val fits = story.pictureHeight - cut >= dp(MIN_PICTURE) && heightAt(1f, cut) <= viewport
                        if (!fits) heightAt(0f)
                    }
                }
            }
            super.onMeasure(widthMeasureSpec, heightMeasureSpec)
        }

        private fun compact(f: Float, cut: Int) {
            if (f == compactness && cut == pictureCut) return
            compactness = f
            pictureCut = cut
            compactors.forEach { it(f) }
        }
    }

    private companion object {
        const val COMPACT_STEPS = 4

        /** The pictures of the doors never get lower than this (in dp). */
        const val MIN_PICTURE = 40
    }

    // ---------- The two doors ----------

    /** One below the other on an upright phone, side by side otherwise; sized so that both are in view without scrolling. */
    private fun buildDoors() {
        val h = resources.configuration.screenHeightDp
        val imageH = dp(when {
            stacked -> ((h - 550) / 2).coerceIn(110, 230)
            low -> (h - 230).coerceIn(110, 230)
            else -> (h - 610).coerceIn(160, 340)
        })
        story = Door("Fips' Geschichten", "wolk1", intArrayOf(rgb("#2f7de1"), rgb("#6d4bd8")), imageH) {
            startActivity(Intent(this, StoryActivity::class.java).putExtra(StoryActivity.INTRO, Store.nextChapter() ?: -1))
        }
        pictures = Door("Suchbilder", "hof1", intArrayOf(rgb("#2fae62"), rgb("#1f8a4c")), imageH) {
            startActivity(Intent(this, PicturesActivity::class.java))
        }
        val doors = LinearLayout(this).apply { orientation = if (stacked) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL }
        if (stacked) {
            doors.addView(story, lp(MATCH, WRAP))
            doors.addView(pictures, lp(MATCH, WRAP).apply { topMargin = dp(14) })
            compactors += { f -> pictures.setMargins(dp(shrink(14, f, 0.5f)), 0) }
        } else {
            doors.addView(story, lp(0, MATCH, 1f))
            doors.addView(pictures, lp(0, MATCH, 1f).apply { leftMargin = dp(18) })
        }
        column.addView(doors, lp(MATCH, WRAP))
        seek = SeekDoor()
        if (low) {
            // Sideways on a phone there is no room below the doors.
            doors.addView(seek, lp(0, MATCH, 0.62f).apply { leftMargin = dp(18) })
        } else {
            column.addView(seek, lp(MATCH, WRAP).apply { topMargin = dp(14) })
            compactors += { f -> seek.setMargins(dp(shrink(14, f, 0.5f)), 0) }
        }
    }

    /** The smaller door to «Fips sucht»: a slim row below the two big doors, or a narrow card beside them on a phone held sideways. */
    private inner class SeekDoor : LinearLayout(this@MainActivity) {
        private val line = text("", if (narrow || low) 14f else 17f, Look.BODY, Color.WHITE)

        init {
            orientation = if (low) VERTICAL else HORIZONTAL
            gravity = if (low) Gravity.CENTER else Gravity.CENTER_VERTICAL
            background = ripple(ShadowWrap(GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(rgb("#d9661a"), rgb("#c2431f"))).apply {
                cornerRadius = dpf(26f)
                setStroke(dp(3), Look.line)
            }, Look.line, dpf(4f)), 26f)
            val size = if (narrow || low) 52 else 76
            val sticker = PictureSticker(context)
            Seek.pictures(context).firstOrNull()?.let { loadSeekStickers(listOf(sticker to it)) }
            addView(sticker, lp(dp(size), dp(size)).apply { if (!low) { leftMargin = dp(8); rightMargin = dp(10) } })
            val label = heading("Fips sucht", if (narrow || low) 24f else 32f).apply { setTextColor(Color.WHITE) }
            val words = LinearLayout(context).apply {
                orientation = VERTICAL
                addView(label, lp(MATCH, WRAP))
                addView(line, lp(MATCH, WRAP))
            }
            if (low) for (v in listOf(label, line)) v.gravity = Gravity.CENTER
            addView(words, if (low) lp(MATCH, WRAP) else lp(0, WRAP, 1f))
            setOnClickListener { play(Intent(context, SeekActivity::class.java)) }
            compactors += { f ->
                sticker.resize(dp(shrink(size, f, 0.25f)))
                label.textSize = shrink(if (narrow || low) 24f else 32f, f, 0.17f)
                line.textSize = shrink(if (narrow || low) 14f else 17f, f, 0.12f)
                val v = dp(shrink(10, f, 0.6f))
                setPadding(dp(8), v, dp(12), v + dp(4))
            }
            setPadding(dp(8), dp(10), dp(12), dp(14))
        }

        fun show(value: String) {
            line.text = value
        }
    }

    /** A big picture card with a name, a line of text and a progress bar. */
    private inner class Door(name: String, picture: String, colors: IntArray, imageH: Int, open: () -> Unit) : LinearLayout(this@MainActivity) {
        private val line = text("", if (narrow || low) 14f else 17f, Look.BODY, Color.WHITE)
        private val fill = View(context)
        private val rest = View(context)
        private val bar = LinearLayout(context)
        private val img = ImageView(context)

        /** The height of the picture as it is laid out now, in pixels. */
        val pictureHeight get() = img.layoutParams.height

        init {
            orientation = VERTICAL
            background = ripple(ShadowWrap(GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, colors).apply {
                cornerRadius = dpf(26f)
                setStroke(dp(3), Look.line)
            }, Look.line, dpf(4f)), 26f)
            setPadding(dp(8), dp(8), dp(12), dp(16))
            img.scaleType = ImageView.ScaleType.CENTER_CROP
            roundCornersOf(img, dpf(18f))
            Rules.pairs(context).find { it.id == picture }?.let { p ->
                Thread {
                    val bmp = assetBitmap(p.a, 2)
                    img.post { img.setImageBitmap(bmp) }
                }.start()
            }
            addView(img, lp(MATCH, imageH))
            val label = heading(name, if (narrow || low) 26f else 34f).apply { setTextColor(Color.WHITE) }
            addView(label, lp(MATCH, WRAP).apply { topMargin = dp(6); leftMargin = dp(8) })
            addView(line, lp(MATCH, WRAP).apply { leftMargin = dp(8); rightMargin = dp(8) })
            bar.apply {
                background = GradientDrawable().apply { setColor(0x4DFFFFFF); cornerRadius = dpf(6f) }
                clipToOutline = true
                fill.setBackgroundColor(Look.SUN)
                addView(fill)
                addView(rest)
            }
            addView(bar, lp(MATCH, dp(12)).apply { topMargin = dp(8); leftMargin = dp(8); rightMargin = dp(8) })
            setOnClickListener { open() }
            compactors += { f ->
                img.setHeight(Math.round(shrink(imageH.toFloat(), f, 0.15f)) - pictureCut)
                label.textSize = shrink(if (narrow || low) 26f else 34f, f, 0.17f)
                line.textSize = shrink(if (narrow || low) 14f else 17f, f, 0.12f)
                setPadding(dp(8), dp(8), dp(12), dp(shrink(16, f, 0.4f)))
            }
        }

        fun show(value: String, done: Int, total: Int, spoken: String) {
            line.text = value
            bar.contentDescription = spoken
            fill.layoutParams = lp(0, MATCH, done.toFloat())
            rest.layoutParams = lp(0, MATCH, (total - done).coerceAtLeast(0).toFloat())
        }
    }
}

/** Keeps its child at a fixed aspect ratio (width / height). */
class AspectFrame(context: android.content.Context, private val aspect: Float) : FrameLayout(context) {
    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val h = (w / aspect).toInt()
        super.onMeasure(MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY))
    }
}

fun roundCornersOf(view: View, radius: Float) {
    view.outlineProvider = object : android.view.ViewOutlineProvider() {
        override fun getOutline(v: View, outline: android.graphics.Outline) {
            outline.setRoundRect(0, 0, v.width, v.height, radius)
        }
    }
    view.clipToOutline = true
}

/** Draws [inner] with a hard comic shadow of [offset] to the bottom right, inside the bounds. */
class ShadowWrap(private val inner: GradientDrawable, private val shadowColor: Int, private val offset: Float) : android.graphics.drawable.Drawable() {
    private val shadow = GradientDrawable().apply { setColor(shadowColor) }

    override fun draw(canvas: Canvas) {
        val b = bounds
        val o = offset.toInt()
        shadow.cornerRadius = inner.cornerRadius
        shadow.setBounds(b.left + o, b.top + o, b.right, b.bottom)
        shadow.draw(canvas)
        inner.setBounds(b.left, b.top, b.right - o, b.bottom - o)
        inner.draw(canvas)
    }

    override fun setAlpha(alpha: Int) {}
    override fun setColorFilter(colorFilter: android.graphics.ColorFilter?) {}

    @Deprecated("Deprecated in Java")
    override fun getOpacity() = android.graphics.PixelFormat.TRANSLUCENT
}
