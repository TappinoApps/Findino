package ch.findino.app

import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/** "Fips und die Zauberkamera": nine chapters on three worlds, played one after the other. */
class StoryActivity : Screen() {
    private lateinit var chapters: LinearLayout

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
            addView(ComicTitle(context, "Fips und die Zauberkamera", if (narrow) 28f else 44f), lp(0, WRAP, 1f).apply { leftMargin = dp(12) })
        }
        column.addView(bar, lp(MATCH, WRAP))
        chapters = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        column.addView(chapters, lp(MATCH, WRAP).apply { topMargin = dp(6) })
        setContentView(ScrollView(this).apply {
            fitsSystemWindows = true
            isFillViewport = true
            addView(FrameLayout(context).apply { addView(column, FrameLayout.LayoutParams(MATCH, WRAP, Gravity.CENTER_HORIZONTAL)) })
        })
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
        val done = minOf(Store.story, Rules.STORY.size)
        for (w in Worlds.ALL) {
            val band = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                background = ShadowWrap(GradientDrawable().apply {
                    setColor(w.color); cornerRadius = dpf(24f); setStroke(dp(3), Look.line)
                }, Look.line, dpf(4f))
                setPadding(dp(18), dp(14), dp(22), dp(22))
            }
            band.addView(heading(w.name, 24f).apply { setTextColor(Color.WHITE) }, lp(MATCH, WRAP).apply { bottomMargin = dp(10) })
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            Rules.STORY.forEachIndexed { i, c ->
                if (c.world != w.key) return@forEachIndexed
                row.addView(station(i, c, w, done), lp(0, WRAP, 1f).apply { if (row.childCount > 0) leftMargin = dp(12) })
            }
            band.addView(row, lp(MATCH, WRAP))
            chapters.addView(band, lp(MATCH, WRAP).apply { topMargin = dp(14) })
        }
    }

    private fun station(i: Int, c: Chapter, w: World, done: Int): LinearLayout {
        val box = ComicBox(resources.displayMetrics.density, withAlpha(Color.WHITE, 0.95f), 20f, shadow = 4f)
        if (i == done) box.outlineColor = Color.WHITE
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            background = ripple(box, 20f)
            minimumHeight = dp(100)
            setPadding(dp(8), dp(10), dp(12), dp(14))
            val num = TextView(context).apply {
                text = if (i < done) "★" else "${i + 1}"
                textSize = 22f
                typeface = Look.HEAVY
                gravity = Gravity.CENTER
                includeFontPadding = false
                setTextColor(if (i < done) rgb("#2a1a0a") else Color.WHITE)
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(if (i < done) rgb("#ffcc33") else w.color)
                }
            }
            addView(num, lp(dp(42), dp(42)))
            addView(text(c.title, 15f, Look.BOLD, rgb("#2a1a0a")).apply { gravity = Gravity.CENTER }, lp(MATCH, WRAP).apply { topMargin = dp(4) })
            if (i > done) enabledLook(false) else setOnClickListener { intro(i) }
        }
    }

    /** The beginning of a chapter, read out by Fips. */
    private fun intro(i: Int) {
        val c = Rules.STORY[i]
        box {
            foxAndWusel()
            title("Kapitel ${i + 1}: ${c.title}")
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
