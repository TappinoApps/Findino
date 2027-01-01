package ch.findino.app

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

/**
 * «Fips sucht», the game for the smallest children: one picture, Fips asks «Wo ist die Ziege?», the child taps it.
 * Nothing has to be read, nothing can be lost: after two wrong taps or a long pause Fips shows the place.
 */
class SeekActivity : Screen() {
    private lateinit var picture: SeekPicture
    private var image: Bitmap? = null
    private var things: List<SeekThing> = emptyList()
    private var index = 0
    private val marks = ArrayList<Triple<Diff, Int, Boolean>>()

    /** Wrong taps at the current question. */
    private var wrong = 0
    private var lastMiss = 0L

    /** False between an answer and the next question. */
    private var asking = false
    private var explained = false

    /** Fips only speaks while the game is in front. */
    private var front = false

    private lateinit var dots: DotsView
    private lateinit var scene: SceneView
    private lateinit var bubble: Bubble

    private val handler = Handler(Looper.getMainLooper())
    private val nextQuestion = Runnable { ask() }
    private val finished = Runnable { win() }

    /** Nothing happens for a while: Fips first asks again, then shows the place. */
    private var waited = 0
    private val idle = object : Runnable {
        override fun run() {
            if (!asking || boxOpen) return
            waited++
            if (waited == 1) sayQuestion() else hint()
            if (waited < 2) handler.postDelayed(this, IDLE)
        }
    }

    private val thing get() = things[index]

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildViews()
        fullscreen()
        val id = savedInstanceState?.getString(PICTURE) ?: intent.getStringExtra(PICTURE)
        start(Seek.pictures(this).firstOrNull { it.id == id } ?: Seek.next(this))
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(PICTURE, picture.id)
    }

    override fun onResume() {
        super.onResume()
        front = true
        if (asking) {
            sayQuestion()
            restartIdle()
        }
    }

    override fun onPause() {
        super.onPause()
        front = false
        handler.removeCallbacks(idle)
        Voice.hush()
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) fullscreen()
    }

    /** Turning the phone moves Fips to the side or below; the question stays. */
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        val text = bubble.text
        buildViews()
        bubble.text = text
        showPicture()
    }

    private fun buildViews() {
        val conf = resources.configuration
        val narrow = conf.screenWidthDp < 560
        // A phone held sideways: everything stands beside the picture, which gets the whole height.
        val beside = conf.screenHeightDp < 480 && !narrow
        val back = IconButton.back(this) { finish() }
        dots = DotsView(this)
        val mute = IconButton(this, "Ton an oder aus", Icons.sound(Store.mute))
        mute.setOnClickListener {
            Store.mute = !Store.mute
            Store.save()
            mute.icon = Icons.sound(Store.mute)
            mute.invalidate()
            if (Store.mute) Voice.hush() else if (asking) sayQuestion()
        }
        scene = SceneView(this, compact = narrow || beside).apply { onTap = { x, y -> tap(x, y) } }
        val frame = SceneFrame(this, scene).apply { if (narrow || beside) setPadding(dp(4), dp(2), dp(4), dp(2)) else setPadding(dp(12), dp(4), dp(12), dp(4)) }
        // Fips and his bubble repeat the question too.
        val fox = foxView().apply { setOnClickListener { repeat() } }
        bubble = Bubble(this).apply {
            textSize = if (beside) 17f else if (narrow) 20f else 24f
            setOnClickListener { repeat() }
        }
        val again = IconButton(this, "Nochmals hören", Icons.again).apply { setOnClickListener { repeat() } }

        setContentView(LinearLayout(this).apply {
            keepClearOfBars()
            if (beside) {
                orientation = LinearLayout.HORIZONTAL
                addView(LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(10), dp(10), dp(2), dp(10))
                    addView(LinearLayout(context).apply {
                        gravity = Gravity.CENTER_VERTICAL
                        addView(back)
                        addView(dots, lp(0, dp(30), 1f).apply { leftMargin = dp(8) })
                    }, lp(MATCH, WRAP))
                    addView(View(context), lp(MATCH, 0, 1f))
                    addView(bubble, lp(MATCH, WRAP))
                    addView(fox, lp(dp(84), dp(84)).apply { topMargin = dp(6) })
                }, lp(dp(190), MATCH))
                addView(frame, lp(0, MATCH, 1f))
                addView(LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(2), dp(10), dp(10), dp(10))
                    addView(mute, lp(WRAP, WRAP))
                    addView(View(context), lp(0, 0, 1f))
                    addView(again, lp(WRAP, WRAP))
                }, lp(WRAP, MATCH))
                return@apply
            }
            orientation = LinearLayout.VERTICAL
            addView(LinearLayout(context).apply {
                gravity = Gravity.CENTER_VERTICAL
                if (narrow) setPadding(dp(8), dp(6), dp(8), dp(2)) else setPadding(dp(12), dp(10), dp(12), dp(6))
                addView(back)
                addView(dots, lp(0, dp(30), 1f).apply { leftMargin = dp(6); rightMargin = dp(6) })
                addView(mute)
            }, lp(MATCH, WRAP))
            addView(frame, lp(MATCH, 0, 1f))
            addView(LinearLayout(context).apply {
                gravity = Gravity.CENTER_VERTICAL
                if (narrow) setPadding(dp(8), dp(4), dp(8), dp(10)) else setPadding(dp(12), dp(6), dp(12), dp(12))
                addView(fox, lp(dp(80), dp(80)))
                addView(bubble, lp(0, WRAP, 1f).apply { leftMargin = dp(4); rightMargin = dp(10) })
                addView(again)
            }, lp(MATCH, WRAP))
        })
    }

    private fun showPicture() {
        scene.showImage(image, picture.height)
        scene.setMarks(marks)
        dots.set(things.size, index, null)
    }

    // ---------- Playing ----------

    private fun start(p: SeekPicture) {
        handler.removeCallbacksAndMessages(null)
        Voice.hush()
        closeBox()
        picture = p
        things = p.things.shuffled().take(Seek.QUESTIONS)
        index = 0
        marks.clear()
        image = null
        showPicture()
        Thread {
            val b = assetBitmap(p.img)
            runOnUiThread {
                if (picture === p && !isDestroyed) {
                    image = b
                    showPicture()
                }
            }
        }.start()
        ask()
    }

    private fun ask() {
        asking = true
        wrong = 0
        lastMiss = 0L
        waited = 0
        // Only the newest circle stays, so the picture does not fill up.
        marks.clear()
        scene.setMarks(marks)
        scene.clearHint()
        dots.set(things.size, index, null)
        sayQuestion()
        restartIdle()
    }

    private fun restartIdle() {
        handler.removeCallbacks(idle)
        handler.postDelayed(idle, IDLE)
    }

    /** Fips asks, after the fixed sentence [before]. */
    private fun sayQuestion(before: String? = null) {
        val q = thing.question
        bubble.text = q
        if (!front) return
        // The very first question comes with the explanation.
        val first = before ?: if (explained) null else "seek_go"
        explained = true
        Voice.speak(listOfNotNull(first?.let { phrase(it) }, Line(Rules.diffClip(q), q)))
    }

    private fun repeat() {
        if (!asking || boxOpen) return
        sayQuestion()
        waited = 0
        restartIdle()
    }

    private fun tap(x: Float, y: Float) {
        if (!asking || boxOpen) return
        val hit = thing.hit(x.toDouble(), y.toDouble())
        if (hit != null) found(hit) else miss(x, y)
    }

    private fun found(at: SeekBox) {
        asking = false
        handler.removeCallbacks(idle)
        Sfx.ok()
        scene.clearHint()
        marks.clear()
        marks.add(Triple(Diff(at.x, at.y, max(at.r, MIN_CIRCLE), "seek", null), Look.MARK, true))
        scene.setMarks(marks)
        index++
        dots.set(things.size, index, null)
        val k = Random.nextInt(Rules.PRAISE.size)
        bubble.text = Rules.PRAISE[k]
        Voice.speak(listOf(phrase("p$k")))
        handler.postDelayed(if (index < things.size) nextQuestion else finished, PAUSE)
    }

    private fun miss(x: Float, y: Float) {
        scene.puff(x, y, "?")
        // Small children like to tap many times: that counts once and does not cut Fips off.
        val now = SystemClock.elapsedRealtime()
        if (now - lastMiss < 1500) return
        lastMiss = now
        wrong++
        waited = 0
        restartIdle()
        if (wrong % 2 == 0) hint() else {
            Sfx.no()
            sayQuestion("seek_miss${Random.nextInt(2)}")
        }
    }

    private fun hint() {
        val b = thing.at[0]
        Sfx.hint()
        // showHint draws the ring 1.7 times larger than the circle of a difference.
        scene.showHint(Diff(b.x, b.y, max(b.r, MIN_CIRCLE) * 1.25 / 1.7, "seek", null))
        sayQuestion("seek_hint")
    }

    private fun win() {
        val p = picture
        Store.sought.add(p.id)
        Store.countPlayed()
        Store.save()
        Sfx.win()
        bubble.text = Rules.PHRASES["seek_win"]
        handler.postDelayed({ if (front) Voice.speak(listOf(phrase("seek_win"))) }, 1300L)
        box {
            title("Alles gefunden!")
            para("Ein Sticker für dein Album:")
            val ps = PictureSticker(context)
            art(ps, 170)
            loadSeekStickers(listOf(ps to p))
            buttons(
                pill("Menü") { finish() },
                pill("Nächstes Bild", go = true, size = 22f) { next() },
            )
        }
    }

    private fun next() {
        if (Store.limitReached) pauseBox { finish() } else start(Seek.next(this, picture.id))
    }

    /** The box was closed by a tap beside it: go on with the next picture. */
    override fun onBoxClosed() {
        if (!isFinishing && !isDestroyed && !asking && index >= things.size) handler.post { if (!boxOpen && !asking) { if (Store.limitReached) finish() else next() } }
    }

    companion object {
        const val PICTURE = "picture"

        /** From an answer to the next question; Fips praises and the circle shows. */
        private const val PAUSE = 1700L
        private const val IDLE = 12_000L

        /** The smallest circle around a thing, in scene units. */
        private const val MIN_CIRCLE = 16.0
    }
}

/** Shows one picture as large as it fits. */
class SceneFrame(context: Context, private val scene: SceneView) : ViewGroup(context) {
    init {
        addView(scene)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val h = MeasureSpec.getSize(heightMeasureSpec)
        val dec = scene.decoration
        val room = min(w - paddingLeft - paddingRight - dec, (h - paddingTop - paddingBottom - dec) * 400f / scene.sceneHeight)
        scene.measure(MeasureSpec.makeMeasureSpec((max(0f, room) + dec).toInt(), MeasureSpec.EXACTLY), MeasureSpec.UNSPECIFIED)
        setMeasuredDimension(w, h)
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val x = paddingLeft + (r - l - paddingLeft - paddingRight - scene.measuredWidth) / 2
        val y = paddingTop + (b - t - paddingTop - paddingBottom - scene.measuredHeight) / 2
        scene.layout(x, y, x + scene.measuredWidth, y + scene.measuredHeight)
    }
}
