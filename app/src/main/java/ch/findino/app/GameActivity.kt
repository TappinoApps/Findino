package ch.findino.app

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

/** The game: two pictures, tap the differences. Free play in a world, a painted pair, or a story chapter. */
class GameActivity : Screen() {
    private var mode = FREE
    private var world: World = Worlds.ALL[0]
    private var seed = 1
    private var chapter = -1
    private var pair: PairLevel? = null

    private lateinit var level: Level
    private val found = ArrayList<Int>()
    private val who = ArrayList<Int>()
    private var hints = 0
    private var wrong = 0
    private var t0 = 0L
    private var lastAction = 0L
    private var done = false
    private var turn = 0
    private var coop = false
    private var lastMissSay = 0L

    private lateinit var label: LinearLayout
    private lateinit var titleText: TextView
    private lateinit var subText: TextView
    private lateinit var dots: DotsView
    private lateinit var turnText: TextView
    private lateinit var timerText: TextView
    private lateinit var hintButton: IconButton
    private lateinit var muteButton: IconButton
    private lateinit var newButton: IconButton
    private lateinit var bubble: Bubble
    private lateinit var leftScene: SceneView
    private lateinit var rightScene: SceneView
    private lateinit var stage: Stage
    private val zoom = Zoom()

    private val handler = Handler(Looper.getMainLooper())
    private val ticker = object : Runnable {
        override fun run() {
            tick()
            handler.postDelayed(this, 500)
        }
    }

    private val age get() = Store.ageLevel

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildViews()
        fullscreen()
        val src = savedInstanceState ?: intent.extras ?: Bundle()
        val resume = savedInstanceState?.getIntegerArrayList(FOUND)
        start(
            src.getString(MODE, FREE),
            src.getString(WORLD, "farm"),
            src.getInt(SEED, Random.nextInt(1_000_000)),
            src.getInt(CHAPTER, -1),
            src.getString(PAIR_ID),
            resume,
            checkLimit = false,
        )
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(MODE, mode)
        outState.putString(WORLD, world.key)
        outState.putInt(SEED, seed)
        outState.putInt(CHAPTER, chapter)
        outState.putString(PAIR_ID, pair?.id)
        if (!done) outState.putIntegerArrayList(FOUND, ArrayList(found))
    }

    override fun onResume() {
        super.onResume()
        handler.post(ticker)
    }

    override fun onPause() {
        super.onPause()
        handler.removeCallbacks(ticker)
        if (isFinishing) Voice.hush()
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        label.visibility = if (newConfig.screenWidthDp < 560) View.GONE else View.VISIBLE
    }

    // ---------- Layout ----------

    /** Hides the status and navigation bars while playing; a swipe from the edge brings them back for a moment. */
    @Suppress("DEPRECATION")
    private fun fullscreen() {
        if (android.os.Build.VERSION.SDK_INT >= 30) {
            window.setDecorFitsSystemWindows(false)
            window.insetsController?.let {
                it.hide(android.view.WindowInsets.Type.systemBars())
                it.systemBarsBehavior = android.view.WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
        } else {
            window.decorView.systemUiVisibility = (View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or View.SYSTEM_UI_FLAG_FULLSCREEN
                or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION)
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) fullscreen()
    }

    private fun buildViews() {
        val narrow = resources.configuration.screenWidthDp < 560
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            if (narrow) setPadding(dp(8), dp(6), dp(8), dp(2)) else setPadding(dp(12), dp(10), dp(12), dp(6))
        }
        bar.addView(IconButton.back(this) { finish() })
        label = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(10), 0, dp(6), 0)
            visibility = if (narrow) View.GONE else View.VISIBLE
        }
        titleText = heading("", 19f).apply {
            maxLines = 1; maxWidth = dp(260); ellipsize = android.text.TextUtils.TruncateAt.END
        }
        subText = text("", 14f).apply {
            alpha = 0.8f; maxLines = 1; maxWidth = dp(260); ellipsize = android.text.TextUtils.TruncateAt.END
        }
        label.addView(titleText)
        label.addView(subText)
        bar.addView(label, lp(WRAP, WRAP))
        dots = DotsView(this)
        bar.addView(dots, lp(0, dp(30), 1f).apply { leftMargin = dp(6); rightMargin = dp(6) })
        turnText = text("", 16f, Look.HEAVY, Color.WHITE).apply {
            setPadding(dp(14), dp(6), dp(14), dp(8))
            maxLines = 1
        }
        bar.addView(turnText, lp(WRAP, WRAP).apply { rightMargin = dp(8) })
        timerText = text("0:00", 20f, Look.HEAVY).apply { fontFeatureSettings = "tnum" }
        bar.addView(timerText, lp(WRAP, WRAP).apply { rightMargin = dp(8) })
        hintButton = IconButton(this, "Tipp anzeigen", Icons.hint).apply { setOnClickListener { hint(false) } }
        bar.addView(hintButton, lp(WRAP, WRAP).apply { rightMargin = dp(8) })
        muteButton = IconButton(this, "Ton an oder aus", Icons.sound(Store.mute)).apply {
            setOnClickListener {
                Store.mute = !Store.mute
                Store.save()
                icon = Icons.sound(Store.mute)
                invalidate()
                if (Store.mute) Voice.hush()
            }
        }
        bar.addView(muteButton)

        leftScene = SceneView(this, compact = narrow).apply { onTap = { x, y -> tap(this, x, y) }; zoom = this@GameActivity.zoom }
        rightScene = SceneView(this, compact = narrow).apply { onTap = { x, y -> tap(this, x, y) }; zoom = this@GameActivity.zoom }
        stage = Stage(this, leftScene, rightScene, compact = narrow).apply { if (narrow) setPadding(dp(4), dp(2), dp(4), dp(2)) else setPadding(dp(12), dp(4), dp(12), dp(4)) }

        val foxbar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            if (narrow) setPadding(dp(8), dp(2), dp(8), dp(6)) else setPadding(dp(12), dp(6), dp(12), dp(12))
        }
        foxbar.addView(foxView(), lp(dp(if (narrow) 44 else 58), dp(if (narrow) 44 else 58)))
        bubble = Bubble(this).apply { if (narrow) textSize = 15f }
        foxbar.addView(bubble, lp(0, WRAP, 1f).apply { leftMargin = dp(4); rightMargin = dp(10) })
        newButton = IconButton(this, "Neues Bild", Icons.again).apply {
            setOnClickListener { start(FREE, world.key, seed + 1, -1, null) }
        }
        foxbar.addView(newButton)

        setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            fitsSystemWindows = true
            addView(bar, lp(MATCH, WRAP))
            addView(stage, lp(MATCH, 0, 1f))
            addView(foxbar, lp(MATCH, WRAP))
        })
    }

    // ---------- Starting a picture ----------

    private fun start(mode: String, worldKey: String, seed: Int, chapter: Int, pairId: String?, resume: List<Int>? = null, checkLimit: Boolean = true) {
        if (checkLimit && Store.limitReached) {
            pauseBox { finish() }
            return
        }
        Voice.hush()
        closeBox()
        val a = age
        this.mode = mode
        this.world = Worlds[worldKey]
        this.seed = seed
        this.chapter = chapter
        val pairs = Rules.pairs(this)
        pair = when (mode) {
            PAIR -> pairs.firstOrNull { it.id == pairId }
            STORY -> pairs.firstOrNull { it.id == Rules.STORY.getOrNull(chapter)?.pair }
            else -> null
        }
        if (mode == STORY) world = Worlds[Rules.STORY[chapter].world]
        val p = pair
        level = if (p != null) Rules.buildPair(p) else Rules.build(world, a, if (mode == STORY) 500 + chapter * 17 else seed)

        zoom.reset()
        if (p != null && mode == PAIR && Store.seen.add(p.id)) Store.save()
        found.clear()
        resume?.filter { it in level.diffs.indices }?.let { found.addAll(it) }
        who.clear()
        repeat(found.size) { who.add(0) }
        hints = 0
        wrong = 0
        t0 = SystemClock.elapsedRealtime()
        lastAction = t0
        done = false
        turn = 0
        coop = Store.duo

        if (p != null) {
            leftScene.showImage(null, level.height.toFloat())
            rightScene.showImage(null, level.height.toFloat())
            Thread {
                val a1 = assetBitmap(p.a)
                val b1 = assetBitmap(p.b)
                runOnUiThread {
                    if (pair === p && !isDestroyed) {
                        leftScene.showImage(a1, level.height.toFloat())
                        rightScene.showImage(b1, level.height.toFloat())
                        drawMarks(false)
                    }
                }
            }.start()
        } else {
            leftScene.showWorld(world, level.left)
            rightScene.showWorld(world, level.right)
        }
        stage.requestLayout()

        titleText.text = when {
            mode == STORY -> "Kapitel ${chapter + 1}: ${Rules.STORY[chapter].title}"
            p != null -> p.name
            else -> world.name
        }
        subText.text = "${a.name}, ${a.sub}"
        timerText.visibility = if (a.timer && !coop) View.VISIBLE else View.GONE
        timerText.text = "0:00"
        newButton.visibility = if (mode == FREE) View.VISIBLE else View.GONE
        drawMarks(false)
        updateHint()
        updateTurn()

        val n = level.diffs.size
        val intro = when {
            mode == FREE && p == null -> a.start
            n == 1 -> "Ein Unterschied hat sich versteckt. Findest du ihn?"
            else -> "${(WORDS.getOrNull(n) ?: n.toString()).cap()} Unterschiede haben sich versteckt. Findest du sie?"
        }
        val first = "${Store.playerName(0)} fängt an."
        bubble.text = if (coop) "$intro $first" else intro
        Voice.speak(listOf(phrase(if (mode == FREE) "start_${a.key}" else "start_any", intro)) + if (coop) listOf(phrase("first_0", first)) else emptyList())
    }

    private fun drawMarks(fresh: Boolean) {
        val last = found.lastOrNull()
        val list = found.mapIndexed { k, i ->
            Triple(level.diffs[i], if (coop) PLAYERS[who.getOrElse(k) { 0 }].color else Look.MARK, fresh && i == last)
        }
        leftScene.setMarks(list)
        rightScene.setMarks(list)
        dots.set(level.diffs.size, found.size, if (coop) who.map { PLAYERS[it].color } else null)
    }

    private fun updateHint() {
        val a = age
        val left = a.hints - hints
        hintButton.badge = if (a.unlimitedHints) "" else left.toString()
        hintButton.enabledLook(left > 0)
    }

    private fun updateTurn() {
        turnText.visibility = if (coop) View.VISIBLE else View.GONE
        if (coop) {
            turnText.text = "${Store.playerName(turn)} ist dran"
            turnText.background = GradientDrawable().apply {
                setColor(PLAYERS[turn].color)
                cornerRadius = dpf(999f)
                setStroke(dp(3), Look.line)
            }
        }
    }

    // ---------- Playing ----------

    private val talkNow get() = age.talk || mode == STORY || coop

    private fun tap(view: SceneView, x: Float, y: Float) {
        if (done || boxOpen) return
        var best = -1
        var bd = Double.MAX_VALUE
        level.diffs.forEachIndexed { i, d ->
            if (i in found) return@forEachIndexed
            val q = hypot(d.x - x, d.y - y)
            if (q < d.r && q < bd) {
                bd = q; best = i
            }
        }
        lastAction = SystemClock.elapsedRealtime()
        if (best >= 0) found(best) else miss(view, x, y)
    }

    private fun found(i: Int) {
        val finder = turn
        found.add(i)
        who.add(finder)
        drawMarks(true)
        Sfx.ok()
        leftScene.clearHint()
        rightScene.clearHint()
        val d = level.diffs[i]
        val left = level.diffs.size - found.size
        if (coop) {
            turn = 1 - turn
            updateTurn()
        }
        val pk = Random.nextInt(Rules.PRAISE.size)
        val what = Rules.describe(d)
        var txt = "${Rules.PRAISE[pk]} $what"
        val head = listOf(phrase("p$pk"), phrase("op_${Rules.opKey(d.op)}", what))
        val extra = ArrayList<Line>()
        val learn = Store.learn
        val t = d.t
        if (learn.isNotEmpty() && t != null) {
            extra.add(phrase("learn_$learn"))
            extra.add(phrase("${learn}_$t"))
            txt += " (${if (learn == "fr") "Französisch" else "Englisch"}: ${Figures[t].word(learn)})"
        }
        if (left == 0) {
            bubble.text = txt
            Voice.speak(head + extra)
            done = true
            handler.postDelayed({ if (!isFinishing) win() }, if (extra.isNotEmpty()) 2600L else 1400L)
            return
        }
        val rest = if (left == 1) "Nur noch einer!" else "Noch ${WORDS.getOrNull(left) ?: left.toString()}."
        val turnTxt = if (coop) " Jetzt ist ${Store.playerName(turn)} dran." else ""
        bubble.text = "$txt $rest$turnTxt"
        if (talkNow) {
            Voice.speak(head + extra + phrase(if (left == 1) "left_1" else "left_$left", rest) +
                (if (coop) listOf(phrase("turn_$turn", turnTxt.trim())) else emptyList()))
        }
    }

    private fun miss(view: SceneView, x: Float, y: Float) {
        wrong++
        Sfx.no()
        val penalty = age.timer && !coop
        view.puff(x, y, if (penalty) "+3" else "?")
        if (penalty) t0 -= 3000
        val now = SystemClock.elapsedRealtime()
        if (now - lastMissSay > 4000) {
            lastMissSay = now
            val id = if (penalty) "miss_pen" else "miss${Random.nextInt(3)}"
            bubble.text = Rules.PHRASES[id]
            if (age.key == "mini") Voice.speak(listOf(phrase(id)))
        }
    }

    private fun hint(auto: Boolean) {
        if (done) return
        val a = age
        if (!auto && a.hints - hints <= 0) return
        val i = level.diffs.indices.firstOrNull { it !in found } ?: return
        val d = level.diffs[i]
        if (!auto) {
            hints++
            updateHint()
        }
        Sfx.hint()
        zoom.reset()
        leftScene.showHint(d)
        rightScene.showHint(d)
        val id = if (auto) "hint_auto" else "hint"
        bubble.text = Rules.PHRASES[id]
        if (talkNow) Voice.speak(listOf(phrase(id)))
        lastAction = SystemClock.elapsedRealtime()
    }

    private fun tick() {
        if (done) return
        val a = age
        val now = SystemClock.elapsedRealtime()
        if (a.timer && !coop) timerText.text = clock(now - t0)
        if (Store.hintDelay > 0 && !boxOpen && now - lastAction > Store.hintDelay * 1000L) hint(true)
    }

    /** Fips speaks once the win sound has rung out, so the two do not cover each other. */
    private fun speakAfterFanfare(clips: List<Line>) {
        handler.postDelayed({ if (!isFinishing) Voice.speak(clips) }, 1300L)
    }

    private fun clock(ms: Long): String {
        val s = ms / 1000
        return "${s / 60}:${(s % 60).toString().padStart(2, '0')}"
    }

    // ---------- Solved ----------

    private fun win() {
        done = true
        val a = age
        val ms = SystemClock.elapsedRealtime() - t0
        val stars = if (a.unlimitedHints || coop) 3 else max(1, 3 - (if (hints > 0) 1 else 0) - (if (wrong > 4) 1 else 0))
        val final = mode == STORY && chapter == Rules.STORY.size - 1
        val p = pair
        val sticker = when {
            final -> Sticker("wusel", 205.0, 60.0, 96.0, 0)
            p != null -> {
                val ks = Figures.ALL.keys.filter { it != "wusel" }
                val f = Figures[ks[Random.nextInt(ks.size)]]
                Sticker(f.key, f.hues[0], f.sat, f.light, f.details.first)
            }
            else -> {
                val o = level.objs[Random.nextInt(level.objs.size)]
                Sticker(o.t, Math.round(o.h).toDouble(), o.sa, o.l, o.d)
            }
        }
        if (p != null && mode == PAIR && stars > (Store.stars[p.id] ?: 0)) Store.stars[p.id] = stars
        Store.addSticker(sticker)
        var record = ""
        if (a.timer && !coop && (mode == FREE || mode == PAIR)) {
            val key = if (p != null) "pair_${p.id}" else world.key
            val before = Store.best[key]
            if (before == null || ms < before) Store.best[key] = ms
            record = "Zeit: ${clock(ms)} · Bestzeit: ${clock(Store.best.getValue(key))}${if (before != null && ms < before) " · Neuer Rekord!" else ""}"
        }
        var duo = ""
        if (coop) {
            val c = (0..1).map { pl -> who.count { it == pl } }
            duo = "${Store.playerName(0)}: ${c[0]} · ${Store.playerName(1)}: ${c[1]}"
        }
        if (mode == STORY && chapter + 1 > Store.story) Store.story = chapter + 1
        Store.countPlayed()
        Store.save()
        Sfx.win()

        if (mode == STORY) {
            val c = Rules.STORY[chapter]
            val last = chapter == Rules.STORY.size - 1
            speakAfterFanfare(listOf(phrase("done"), phrase("story_o$chapter")))
            bubble.text = "Geschafft!"
            box {
                foxAndWusel()
                title(if (last) "Ende gut, alles gut!" else "Geschafft!")
                para(c.outro, 19f)
                if (duo.isNotEmpty()) para("Zusammen geschafft! $duo", bold = true)
                art(stickerView(sticker), 110)
                val toMap = pill("Zur Karte") { finish() }
                if (last) buttons(toMap)
                else buttons(toMap, pill("Weiter", go = true) {
                    startActivity(Intent(this@GameActivity, StoryActivity::class.java)
                        .putExtra(StoryActivity.INTRO, chapter + 1)
                        .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP))
                    finish()
                })
            }
            return
        }
        val id = if (coop) "win_duo" else "win"
        bubble.text = Rules.PHRASES[id]
        speakAfterFanfare(listOf(phrase(id)))
        box {
            title(if (coop) "Zusammen geschafft!" else "Alle gefunden!")
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
                for (i in 0 until 3) addView(starView(i < stars), lp(dp(52), dp(52)).apply { leftMargin = dp(2); rightMargin = dp(2) })
            }
            addView(row, lp(MATCH, WRAP))
            if (duo.isNotEmpty()) para(duo, bold = true)
            if (record.isNotEmpty()) para(record, bold = true)
            para("Neuer Sticker für dein Album:")
            art(stickerView(sticker), 150)
            buttons(
                pill("Menü") { finish() },
                pill("Album") { albumBox() },
                pill("Nächstes Bild", go = true) { next() },
            )
        }
    }

    private fun next() {
        val p = pair
        if (mode == PAIR && p != null) {
            val fit = Rules.pairs(this).filter { Rules.pairFits(it, age) }
            val k = fit.indexOfFirst { it.id == p.id }
            val nextPair = if (fit.isEmpty()) p else fit[(k + 1) % fit.size]
            start(PAIR, world.key, seed, -1, nextPair.id)
        } else {
            start(FREE, world.key, seed + 1, -1, null)
        }
    }

    companion object {
        const val MODE = "mode"
        const val WORLD = "world"
        const val SEED = "seed"
        const val CHAPTER = "chapter"
        const val PAIR_ID = "pair"
        private const val FOUND = "found"

        const val FREE = "free"
        const val PAIR = "pair"
        const val STORY = "story"
    }
}

/** One dot per difference; found ones are filled (in the finder's color when playing together). */
/** Green of a found difference in the progress dots. */
private val DOT_FOUND = 0xFF2FBF5B.toInt()

class DotsView(context: Context) : View(context) {
    private var total = 0
    private var filled = 0
    private var colors: List<Int>? = null
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val tick = Path()

    fun set(total: Int, filled: Int, colors: List<Int>?) {
        this.total = total
        this.filled = filled
        this.colors = colors
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        if (total == 0) return
        val d = resources.displayMetrics.density
        val narrow = resources.configuration.screenWidthDp < 560
        val gap = (if (narrow) 3 else 5) * d
        val size = min((if (narrow) 11 else 18) * d, (width - gap * (total - 1)) / total / 1.15f)
        val bw = (if (narrow) 2 else 3) * d
        var x = (width - total * size - (total - 1) * gap) / 2f + size / 2
        val cy = height / 2f
        for (i in 0 until total) {
            val on = i < filled
            val c = colors?.getOrNull(i) ?: DOT_FOUND
            val r = (if (on) size * 1.2f else size) / 2f
            if (on) {
                // Found: solid colour with a white rim and a white tick, so it reads as "done" at a glance.
                paint.style = Paint.Style.FILL
                paint.color = c
                canvas.drawCircle(x, cy, r, paint)
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = bw * 0.8f
                paint.color = Color.WHITE
                canvas.drawCircle(x, cy, r - bw * 0.4f, paint)
                paint.strokeWidth = bw * 0.9f
                paint.strokeCap = Paint.Cap.ROUND
                tick.reset()
                tick.moveTo(x - r * 0.42f, cy + r * 0.02f)
                tick.lineTo(x - r * 0.1f, cy + r * 0.34f)
                tick.lineTo(x + r * 0.45f, cy - r * 0.3f)
                canvas.drawPath(tick, paint)
            } else {
                // Still to find: a light, clearly visible slot on the dark bar.
                paint.style = Paint.Style.FILL
                paint.color = withAlpha(Color.WHITE, 0.16f)
                canvas.drawCircle(x, cy, r, paint)
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = bw
                paint.color = withAlpha(Color.WHITE, 0.75f)
                canvas.drawCircle(x, cy, r - bw / 2, paint)
            }
            x += size + gap
        }
    }
}
