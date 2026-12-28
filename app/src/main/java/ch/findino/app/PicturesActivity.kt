package ch.findino.app

import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import java.util.concurrent.PriorityBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import kotlin.random.Random

/** The free play with generated worlds is hidden for now: the painted pictures and the story replace it. */
private const val SHOW_FREE_WORLDS = false

/** All painted pictures by world (each marked «Leicht» or «Knifflig»), and the generated worlds (hidden). */
class PicturesActivity : Screen() {
    private lateinit var column: LinearLayout
    private lateinit var pairSection: LinearLayout

    private val narrow get() = resources.configuration.screenWidthDp < 600

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        column = MaxWidth(this, dp(1120)).apply {
            setPadding(dp(if (narrow) 12 else 24), dp(12), dp(if (narrow) 12 else 24), dp(32))
        }
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(IconButton.back(context) { finish() })
            addView(ComicTitle(context, "Suchbilder", if (narrow) 28f else 44f), lp(0, WRAP, 1f).apply { leftMargin = dp(12) })
        }
        column.addView(bar, lp(MATCH, WRAP).apply { bottomMargin = dp(6) })
        buildPairs()
        if (SHOW_FREE_WORLDS) {
            column.addView(heading("Welt wählen und los", if (narrow) 21f else 24f), lp(MATCH, WRAP).apply { topMargin = dp(14); bottomMargin = dp(8) })
            buildWorlds()
        }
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
        renderPairs()
    }

    override fun onPause() {
        super.onPause()
        Voice.hush()
    }

    // ---------- Painted pictures ----------

    private fun buildPairs() {
        pairSection = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        column.addView(pairSection, lp(MATCH, WRAP))
    }

    /** Few at a time, so that 200 pictures do not hold up the page while it opens; the front of every row comes first. */
    private val loader = ThreadPoolExecutor(3, 3, 0L, TimeUnit.SECONDS, PriorityBlockingQueue<Runnable>())

    private class Load(val place: Int, val job: () -> Unit) : Runnable, Comparable<Load> {
        override fun run() = job()
        override fun compareTo(other: Load) = place.compareTo(other.place)
    }

    override fun onDestroy() {
        loader.shutdownNow()
        super.onDestroy()
    }

    /** What each world's row shows now; only rows that changed are built again. */
    private val shown = HashMap<String, String>()

    private fun renderPairs() {
        val worlds = Rules.pairs(this).groupBy { Rules.pairWorld(it.id) }.toList()
        if (pairSection.childCount == 0) worlds.forEach { _ ->
            pairSection.addView(LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }, lp(MATCH, WRAP))
        }
        renderFrom(worlds, 0)
    }

    /** Builds the rows one after the other, each in its own frame: the page shows at once and fills from the top. */
    private fun renderFrom(worlds: List<Pair<String, List<PairLevel>>>, first: Int) {
        if (isDestroyed) return
        for (i in first until worlds.size) {
            val (name, group) = worlds[i]
            val state = group.joinToString { "${it.id}:${Store.stars[it.id] ?: 0}:${it.id in Store.seen}" }
            if (shown[name] == state) continue
            shown[name] = state
            buildWorld(pairSection.getChildAt(i) as LinearLayout, name, group)
            pairSection.postOnAnimation { renderFrom(worlds, i + 1) }
            return
        }
    }

    private fun buildWorld(section: LinearLayout, worldName: String, group: List<PairLevel>) {
        section.removeAllViews()
        val cardW = dp(if (narrow) 170 else 230)
        val solved = group.count { (Store.stars[it.id] ?: 0) > 0 }
        section.addView(text("$worldName  ·  $solved von ${group.size} gelöst", if (narrow) 15f else 17f, Look.HEAVY).apply {
            setPadding(dp(4), dp(10), 0, dp(4))
        })
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, 0, dp(8), dp(6)) }
        // Unsolved first, new ones at the very front, easy before tricky, so the next picture is always in view.
        val ordered = group.sortedWith(compareBy({ (Store.stars[it.id] ?: 0) > 0 }, { it.id in Store.seen }, { !it.easy }))
        for ((place, p) in ordered.withIndex()) {
            val img = ImageView(this).apply {
                scaleType = ImageView.ScaleType.CENTER_CROP
                adjustViewBounds = false
                roundCornersOf(this, dpf(if (narrow) 10f else 15f))
            }
            loader.execute(Load(place) {
                val bmp = assetBitmap(p.a, 4)
                img.post { img.setImageBitmap(bmp) }
            })
            val holder = AspectFrame(this, 4f / 3f).apply { addView(img) }
            val c = card(holder, p.name, "Los!") {
                play(Intent(this, GameActivity::class.java).putExtra(GameActivity.MODE, GameActivity.PAIR).putExtra(GameActivity.PAIR_ID, p.id))
            }
            val st = Store.stars[p.id] ?: 0
            val info = when {
                st > 0 -> "★".repeat(st) + "☆".repeat(3 - st)
                p.id !in Store.seen -> "Neu!"
                else -> "${p.diffs.size} Unterschiede"
            }
            val lvl = Rules.pairAge(p)
            val line = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            line.addView(text(lvl.name, if (narrow) 12f else 14f, Look.HEAVY, Color.WHITE).apply {
                background = GradientDrawable().apply { setColor(lvl.color); cornerRadius = dpf(999f) }
                setPadding(dp(10), dp(2), dp(10), dp(4))
            })
            line.addView(text(info, if (narrow) 13f else 15f, Look.HEAVY, if (st > 0) rgb("#e8a200") else if (p.id !in Store.seen) Look.MARK else Look.ink).apply {
                alpha = if (st > 0 || p.id !in Store.seen) 1f else 0.7f
                setPadding(dp(8), 0, 0, 0)
            })
            c.addView(line, lp(MATCH, WRAP).apply { leftMargin = dp(4) })
            row.addView(c, lp(cardW, WRAP).apply { rightMargin = dp(if (narrow) 8 else 14) })
        }
        section.addView(android.widget.HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            clipToPadding = false
            addView(row)
        }, lp(MATCH, WRAP))
    }

    // ---------- Worlds ----------

    private fun buildWorlds() {
        val grid = Grid(this, 210, 3, dp(if (narrow) 8 else 14))
        for (w in Worlds.ALL) {
            val scene = SceneView(this, framed = false)
            scene.showWorld(w, Rules.build(w, Rules.age("kids"), 3).left)
            grid.addView(card(scene, w.name, "Los!") {
                play(Intent(this, GameActivity::class.java).putExtra(GameActivity.MODE, GameActivity.FREE)
                    .putExtra(GameActivity.WORLD, w.key).putExtra(GameActivity.SEED, Random.nextInt(1_000_000)))
            })
        }
        column.addView(grid, lp(MATCH, WRAP))
    }
}
