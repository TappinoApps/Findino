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

/** The start: two big doors, one to Fips' stories and one to the painted pictures. */
class MainActivity : Screen() {
    private lateinit var column: LinearLayout
    private lateinit var albumButton: TextView
    private lateinit var story: Door
    private lateinit var pictures: Door

    private val narrow get() = resources.configuration.screenWidthDp < 600

    /** A phone held sideways: only the doors and one slim row fit. */
    private val low get() = resources.configuration.screenHeightDp < 480

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        column = MaxWidth(this, dp(1120)).apply {
            setPadding(dp(if (narrow) 12 else 24), dp(12), dp(if (narrow) 12 else 24), dp(if (low) 12 else 24))
        }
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
            column.addView(hero(), lp(MATCH, WRAP).apply { topMargin = dp(6); bottomMargin = dp(10) })
            column.addView(heading("Was möchtest du spielen?", if (narrow) 21f else 24f), lp(MATCH, WRAP).apply { topMargin = dp(6); bottomMargin = dp(10) })
        }
        buildDoors()
        setContentView(ScrollView(this).apply {
            fitsSystemWindows = true
            isFillViewport = true
            addView(FrameLayout(context).apply {
                addView(column, FrameLayout.LayoutParams(MATCH, WRAP, Gravity.CENTER_HORIZONTAL))
            })
        })
    }

    override fun onResume() {
        super.onResume()
        refresh()
        if (!Updater.checkedThisRun && Updater.enabled(this)) {
            Updater.checkedThisRun = true
            Updater.check(this, { r -> if (r != null && !isFinishing && !boxOpen) updateBox(r) })
        }
    }

    override fun onPause() {
        super.onPause()
        Voice.hush()
    }

    private fun refresh() {
        val pairs = Rules.pairs(this)
        albumButton.text = "Sticker-Album (${pairs.count { Store.isSolved(it.id) }})"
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
        hero.addView(foxView(), lp(dp(foxSize), dp(foxSize)).apply { rightMargin = dp(if (small) 10 else 24) })
        val right = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        right.addView(ComicTitle(this, "Findino", if (small) 46f else 68f))
        if (!small) {
            right.addView(Bubble(this).apply {
                text = "Hallo, ich bin Fips, der Detektiv-Fuchs. Willkommen bei Findino! In meinen Bildern hat sich etwas verändert. Hilfst du mir, die Unterschiede zu finden?"
                typeface = Look.BODY
                maxLines = 6
            }, lp(dp(540), WRAP).apply { topMargin = dp(10) })
        }
        hero.addView(right, lp(0, WRAP, 1f))
        return hero
    }

    // ---------- The two doors ----------

    /** One below the other on an upright phone, side by side otherwise; sized so that both are in view without scrolling. */
    private fun buildDoors() {
        val h = resources.configuration.screenHeightDp
        val imageH = dp(when {
            narrow -> ((h - 470) / 2).coerceIn(110, 230)
            low -> (h - 230).coerceIn(110, 230)
            else -> (h - 520).coerceIn(160, 340)
        })
        story = Door("Fips' Geschichten", "wolk1", intArrayOf(rgb("#2f7de1"), rgb("#6d4bd8")), imageH) {
            startActivity(Intent(this, StoryActivity::class.java).putExtra(StoryActivity.INTRO, Store.nextChapter() ?: -1))
        }
        pictures = Door("Suchbilder", "hof1", intArrayOf(rgb("#2fae62"), rgb("#1f8a4c")), imageH) {
            startActivity(Intent(this, PicturesActivity::class.java))
        }
        val doors = LinearLayout(this).apply { orientation = if (narrow) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL }
        if (narrow) {
            doors.addView(story, lp(MATCH, WRAP))
            doors.addView(pictures, lp(MATCH, WRAP).apply { topMargin = dp(14) })
        } else {
            doors.addView(story, lp(0, MATCH, 1f))
            doors.addView(pictures, lp(0, MATCH, 1f).apply { leftMargin = dp(18) })
        }
        column.addView(doors, lp(MATCH, WRAP))
    }

    /** A big picture card with a name, a line of text and a progress bar. */
    private inner class Door(name: String, picture: String, colors: IntArray, imageH: Int, open: () -> Unit) : LinearLayout(this@MainActivity) {
        private val line = text("", if (narrow || low) 14f else 17f, Look.BODY, Color.WHITE)
        private val fill = View(context)
        private val rest = View(context)
        private val bar = LinearLayout(context)

        init {
            orientation = VERTICAL
            background = ripple(ShadowWrap(GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, colors).apply {
                cornerRadius = dpf(26f)
                setStroke(dp(3), Look.line)
            }, Look.line, dpf(4f)), 26f)
            setPadding(dp(8), dp(8), dp(12), dp(16))
            val img = ImageView(context).apply {
                scaleType = ImageView.ScaleType.CENTER_CROP
                roundCornersOf(this, dpf(18f))
            }
            Rules.pairs(context).find { it.id == picture }?.let { p ->
                Thread {
                    val bmp = assetBitmap(p.a, 2)
                    img.post { img.setImageBitmap(bmp) }
                }.start()
            }
            addView(img, lp(MATCH, imageH))
            addView(heading(name, if (narrow || low) 26f else 34f).apply { setTextColor(Color.WHITE) }, lp(MATCH, WRAP).apply { topMargin = dp(6); leftMargin = dp(8) })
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
