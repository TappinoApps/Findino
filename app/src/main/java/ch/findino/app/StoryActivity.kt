package ch.findino.app

import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.Layout
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.util.Locale

/** Fips' stories (Rules.PARTS), each free to choose (Rules.FREE_STORIES); within a part the chapters are played one after the other. */
class StoryActivity : Screen() {
    private lateinit var chapters: LinearLayout
    private lateinit var scroller: ScrollView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val narrow = resources.configuration.screenWidthDp < 600
        val column = MaxWidth(this, dp(1120)).apply {
            setPadding(dp(if (narrow) 12 else 24), dp(12), dp(if (narrow) 12 else 24), dp(32))
        }
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(IconButton.back(context) { finish() })
            addView(ComicTitle(context, "Fips' Geschichten", if (narrow) 28f else 44f), lp(0, WRAP, 1f).apply { leftMargin = dp(12) })
        }
        column.addView(bar, lp(MATCH, WRAP))
        chapters = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        column.addView(chapters, lp(MATCH, WRAP).apply { topMargin = dp(6) })
        scroller = ScrollView(this).apply {
            fitsSystemWindows = true
            isFillViewport = true
            addView(FrameLayout(context).apply { addView(column, FrameLayout.LayoutParams(MATCH, WRAP, Gravity.CENTER_HORIZONTAL)) })
        }
        setContentView(scroller)
        if (savedInstanceState == null) showIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        showIntent(intent)
    }

    private fun showIntent(intent: Intent) {
        val i = intent.getIntExtra(INTRO, -1)
        if (i in Rules.STORY.indices) intro(i)
    }

    override fun onResume() {
        super.onResume()
        render()
    }

    override fun onPause() {
        super.onPause()
        if (isFinishing) Voice.hush()
    }

    override fun onBoxClosed() {
        Voice.hush()
    }

    private fun render() {
        chapters.removeAllViews()
        Rules.PARTS.forEachIndexed { pi, part ->
            val range = Rules.partRange(pi + 1)
            if (range.first < 0) return@forEachIndexed
            val title = heading("Teil ${pi + 1}: ${part.title}", 26f)
            // The map opens at the part played last.
            if (pi > 0 && pi + 1 == Store.part) title.addOnLayoutChangeListener(object : View.OnLayoutChangeListener {
                override fun onLayoutChange(v: View, l: Int, t: Int, r: Int, b: Int, ol: Int, ot: Int, or: Int, ob: Int) {
                    v.removeOnLayoutChangeListener(this)
                    scroller.post { scroller.scrollTo(0, chapters.top + v.top - dp(10)) }
                }
            })
            chapters.addView(title, lp(MATCH, WRAP).apply { topMargin = dp(if (pi == 0) 6 else 26) })
            chapters.addView(text(if (Rules.FREE_STORIES || range.first in Store.chapters || Store.isOpen(range.first)) part.teaser else "Spiel zuerst Teil $pi zu Ende, dann geht es hier weiter.", 16f), lp(MATCH, WRAP).apply { topMargin = dp(4) })
            // One coloured band for each place the part visits, in the order of the chapters.
            var i = range.first
            while (i <= range.last) {
                val key = Rules.STORY[i].world
                val (name, color) = Rules.PLACES[key] ?: (key to Look.SUN)
                val band = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    background = ShadowWrap(GradientDrawable().apply {
                        setColor(color); cornerRadius = dpf(24f); setStroke(dp(3), Look.line)
                    }, Look.line, dpf(4f))
                    setPadding(dp(18), dp(14), dp(22), dp(22))
                }
                band.addView(heading(name, 24f).apply { setTextColor(Color.WHITE) }, lp(MATCH, WRAP).apply { bottomMargin = dp(10) })
                // At most three chapters side by side on a phone, so that their titles stay readable.
                val cols = if (resources.configuration.screenWidthDp < 560) 3 else 5
                val first = i
                while (i <= range.last && Rules.STORY[i].world == key) i++
                (first until i).chunked(cols).forEachIndexed { r, line ->
                    val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                    for (k in 0 until if (i - first > cols) cols else line.size) {
                        val cell = line.getOrNull(k)?.let { station(it, Rules.STORY[it], color) } ?: View(this)
                        row.addView(cell, lp(0, WRAP, 1f).apply { if (k > 0) leftMargin = dp(12) })
                    }
                    band.addView(row, lp(MATCH, WRAP).apply { if (r > 0) topMargin = dp(12) })
                }
                chapters.addView(band, lp(MATCH, WRAP).apply { topMargin = dp(14) })
            }
        }
    }

    private fun station(i: Int, c: Chapter, color: Int): LinearLayout {
        val finished = i in Store.chapters
        val box = ComicBox(resources.displayMetrics.density, withAlpha(Color.WHITE, 0.95f), 20f, shadow = 4f)
        if (!finished && Store.isOpen(i)) box.outlineColor = Color.WHITE
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            background = ripple(box, 20f)
            minimumHeight = dp(100)
            setPadding(dp(8), dp(10), dp(12), dp(14))
            val num = TextView(context).apply {
                text = if (finished) "★" else "${Rules.chapterNo(i)}"
                textSize = 22f
                typeface = Look.HEAVY
                gravity = Gravity.CENTER
                includeFontPadding = false
                setTextColor(if (finished) rgb("#2a1a0a") else Color.WHITE)
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(if (finished) rgb("#ffcc33") else color)
                }
            }
            addView(num, lp(dp(42), dp(42)))
            addView(text(c.title, 15f, Look.BOLD, rgb("#2a1a0a")).apply {
                gravity = Gravity.CENTER
                textLocale = Locale.GERMAN
                hyphenationFrequency = Layout.HYPHENATION_FREQUENCY_FULL
            }, lp(MATCH, WRAP).apply { topMargin = dp(4) })
            if (!Store.isOpen(i)) enabledLook(false) else setOnClickListener { intro(i) }
        }
    }

    /** The beginning of a chapter, read out by Fips. */
    private fun intro(i: Int) {
        val c = Rules.STORY[i]
        box {
            foxAndWusel()
            title("Kapitel ${Rules.chapterNo(i)}: ${c.title}")
            para(c.intro, 19f)
            buttons(
                pill("Zur Karte") { closeBox() },
                pill("Los geht's!", go = true) {
                    closeBox()
                    play(Intent(this@StoryActivity, GameActivity::class.java).putExtra(GameActivity.MODE, GameActivity.STORY).putExtra(GameActivity.CHAPTER, i))
                },
            )
        }
        Voice.speak(listOf(phrase("story_i$i")))
    }

    companion object {
        const val INTRO = "intro"
    }
}
