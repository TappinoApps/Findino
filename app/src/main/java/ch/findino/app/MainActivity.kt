package ch.findino.app

import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.Editable
import android.text.InputFilter
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import kotlin.random.Random

/** The free play with generated worlds is hidden for now: the painted pictures and the story replace it. */
private const val SHOW_FREE_WORLDS = false

/** The menu: who plays (age level, alone or together), painted pictures, the generated worlds (hidden) and the story. */
class MainActivity : Screen() {
    private lateinit var column: LinearLayout
    private lateinit var albumButton: TextView
    private lateinit var ages: LinearLayout
    private lateinit var names: LinearLayout
    private lateinit var segment: LinearLayout
    private lateinit var pairSection: LinearLayout
    private lateinit var pairGrid: Grid
    private lateinit var storyText: TextView
    private lateinit var storyProgress: View

    private val narrow get() = resources.configuration.screenWidthDp < 600

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        column = MaxWidth(this, dp(1120)).apply {
            setPadding(dp(if (narrow) 12 else 24), dp(12), dp(if (narrow) 12 else 24), dp(32))
        }
        buildTop()
        buildHero()
        column.addView(h2("Wer spielt?"))
        buildAges()
        buildWho()
        buildPairs()
        if (SHOW_FREE_WORLDS) {
            column.addView(h2("Welt wählen und los"))
            buildWorlds()
        }
        column.addView(h2("Die Geschichte"))
        buildStory()
        if (SHOW_FREE_WORLDS && !narrow) {
            column.addView(text("Jedes Suchbild im freien Spiel wird neu zusammengesetzt, es gibt also unendlich viele Runden.", 14f).apply { alpha = 0.75f },
                lp(MATCH, WRAP).apply { topMargin = dp(22) })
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
        refresh()
    }

    override fun onPause() {
        super.onPause()
        Voice.hush()
    }

    private fun refresh() {
        albumButton.text = "Sticker-Album (${Store.stickers.size})"
        markAges()
        markSegment()
        renderPairs()
        renderStory()
    }

    private fun h2(value: String) = heading(value, if (narrow) 21f else 24f).apply {
        layoutParams = lp(MATCH, WRAP).apply { topMargin = dp(if (narrow) 14 else 24); bottomMargin = dp(if (narrow) 8 else 10) }
    }

    private fun buildTop() {
        val top = Flow(this, dp(10), center = false)
        albumButton = pill("Sticker-Album", size = if (narrow) 14f else 17f) { albumBox() }
        top.addView(albumButton)
        top.addView(pill("Elternbereich", size = if (narrow) 14f else 17f) { gateBox { parentBox() } })
        val row = LinearLayout(this).apply {
            gravity = Gravity.END
            addView(top)
        }
        column.addView(row, lp(MATCH, WRAP))
    }

    private fun buildHero() {
        val hero = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val foxSize = if (narrow) 64 else 170
        hero.addView(foxView(), lp(dp(foxSize), dp(foxSize)).apply { rightMargin = dp(if (narrow) 10 else 24) })
        val right = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        right.addView(ComicTitle(this, "Findino", if (narrow) 46f else 68f))
        if (!narrow) {
            right.addView(Bubble(this).apply {
                text = "Hallo, ich bin Fips, der Detektiv-Fuchs. Willkommen bei Findino! In meinen Bildern hat sich etwas verändert. Hilfst du mir, die Unterschiede zu finden?"
                typeface = Look.BODY
                maxLines = 6
            }, lp(dp(540), WRAP).apply { topMargin = dp(10) })
        }
        hero.addView(right, lp(0, WRAP, 1f))
        column.addView(hero, lp(MATCH, WRAP).apply { topMargin = dp(6); bottomMargin = dp(10) })
    }

    // ---------- Age levels ----------

    private val ageCards = ArrayList<Pair<Age, ComicBox>>()

    private fun buildAges() {
        ages = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            clipChildren = false
            clipToPadding = false
            setPadding(dp(4), dp(8), 0, 0)
        }
        column.clipChildren = false
        val gap = dp(if (narrow) 7 else 14)
        Rules.AGES.forEachIndexed { i, a ->
            val box = comic(Look.card, if (narrow) 16f else 22f, 4f)
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                background = ripple(box, 22f)
                setPadding(0, 0, dp(4), dp(if (narrow) 10 else 16))
                clipToOutline = false
                contentDescription = "${a.name}, ${a.sub}"
                setOnClickListener {
                    Store.age = a.key
                    Store.save()
                    markAges()
                    renderPairs()
                }
            }
            card.addView(AgeBand(this, a), lp(MATCH, dp(if (narrow) 26 else 54)))
            card.addView(heading(a.name, if (narrow) 19f else 24f).apply { setPadding(dp(if (narrow) 8 else 14), dp(6), dp(4), 0) })
            card.addView(text(a.sub, if (narrow) 12f else 15f).apply {
                alpha = 0.8f
                setPadding(dp(if (narrow) 8 else 14), dp(2), dp(4), 0)
            })
            if (!narrow) card.addView(text("${a.n} Unterschiede${if (a.timer) ", mit Stoppuhr" else ""}", 15f).apply {
                alpha = 0.8f
                setPadding(dp(14), dp(2), dp(4), 0)
            })
            ageCards.add(a to box)
            ages.addView(card, lp(0, WRAP, 1f).apply { if (i > 0) leftMargin = gap })
        }
        column.addView(ages, lp(MATCH, WRAP).apply { topMargin = dp(4) })
    }

    private fun markAges() {
        for (i in 0 until ages.childCount) {
            val (a, box) = ageCards[i]
            val on = a.key == Store.age
            // The chosen card gets a border in its own color (inside the card, so nothing is cut off),
            // is lifted a little, and the others step back.
            box.outlineColor = null
            box.borderColor = if (on) a.color else Look.line
            val v = ages.getChildAt(i)
            v.translationY = if (on) -dpf(4f) else 0f
            v.alpha = if (on) 1f else 0.8f
            v.background.invalidateSelf()
            v.invalidate()
        }
    }

    /** The colored band of an age card, with as many dots as there are differences to find. */
    private class AgeBand(context: android.content.Context, private val age: Age) : View(context) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        override fun onDraw(canvas: Canvas) {
            val d = context.resources.displayMetrics.density
            val inset = 3 * d
            paint.style = Paint.Style.FILL
            paint.color = age.color
            val r = 16 * d
            canvas.save()
            canvas.clipRect(inset, inset, width.toFloat(), height.toFloat())
            canvas.drawRoundRect(inset, inset, width.toFloat(), height + r, r, r, paint)
            canvas.restore()
            val narrow = context.resources.configuration.screenWidthDp < 600
            val dot = (if (narrow) minOf(7f, (width - 12 * d) / age.n - 2 * d) else age.dot.toFloat()) * d
            val gap = (if (narrow) 2 else 5) * d
            var x = (if (narrow) 6 else 14) * d + dot / 2
            val cy = inset + (height - inset) / 2f
            for (i in 0 until age.n) {
                if (x + dot / 2 > width) break
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = (if (narrow) 1.5f else 3f) * d
                paint.color = Color.WHITE
                canvas.drawCircle(x, cy, dot / 2 - paint.strokeWidth / 2, paint)
                x += dot + gap
            }
        }
    }

    // ---------- Alone or together ----------

    private val segButtons = ArrayList<TextView>()

    private fun buildWho() {
        val who = Flow(this, dp(12), center = false)
        segment = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            background = comic(Look.card, 999f, 4f)
            setPadding(dp(6), dp(6), dp(10), dp(10))
        }
        listOf(false to "Allein", true to "Zu zweit").forEach { (duo, label) ->
            val b = text(label, 17f, Look.BOLD).apply {
                gravity = Gravity.CENTER
                minHeight = dp(40)
                setPadding(dp(18), dp(4), dp(18), dp(6))
                setOnClickListener {
                    Store.duo = duo
                    Store.save()
                    markSegment()
                }
            }
            segButtons.add(b)
            segment.addView(b)
        }
        who.addView(segment)
        names = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        PLAYERS.forEachIndexed { i, p ->
            val input = EditText(this).apply {
                setText(Store.names[i])
                hint = p.name
                textSize = 17f
                typeface = Look.BOLD
                setTextColor(Look.ink)
                setHintTextColor(withAlpha(Look.ink, 0.5f))
                filters = arrayOf(InputFilter.LengthFilter(12))
                isSingleLine = true
                contentDescription = "Name von Spieler ${i + 1}"
                background = GradientDrawable().apply {
                    setColor(Look.card)
                    cornerRadius = dpf(999f)
                    setStroke(dp(3), p.color)
                }
                setPadding(dp(16), dp(6), dp(16), dp(8))
                addTextChangedListener(object : TextWatcher {
                    override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                    override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
                    override fun afterTextChanged(s: Editable?) {
                        Store.names[i] = s.toString()
                        Store.save()
                    }
                })
            }
            names.addView(input, lp(dp(150), WRAP).apply { if (i > 0) leftMargin = dp(10) })
        }
        who.addView(names)
        column.addView(who, lp(MATCH, WRAP).apply { topMargin = dp(14) })
    }

    private fun markSegment() {
        segButtons.forEachIndexed { i, b ->
            val on = (i == 1) == Store.duo
            b.setTextColor(if (on) Look.bg else Look.ink)
            b.background = if (on) GradientDrawable().apply {
                setColor(Look.ink); cornerRadius = dpf(999f)
            } else null
        }
        names.visibility = if (Store.duo) View.VISIBLE else View.GONE
    }

    // ---------- Painted pictures ----------

    private fun buildPairs() {
        pairSection = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        pairSection.addView(h2("Gemalte Suchbilder"))
        pairGrid = Grid(this, 210, 3, dp(if (narrow) 8 else 14))
        column.addView(pairSection, lp(MATCH, WRAP))
    }

    /** Painted pictures by world, from the id prefix (hof/alp = Bauernhof & Alpen, meer = Meer, all = Weltraum, dsch = Dschungel). */
    private fun pairWorld(id: String) = when {
        id.startsWith("meer") -> "Meer"
        id.startsWith("dsch") -> "Dschungel"
        id.startsWith("all") -> "Weltraum"
        else -> "Bauernhof & Alpen"
    }

    private var shownPairs: List<PairLevel>? = null
    private var shownState = ""

    private fun renderPairs() {
        val age = Store.ageLevel
        val all = Rules.pairs(this)
        val list = all.filter { Rules.pairFits(it, age) }
        pairSection.visibility = if (list.isEmpty()) View.GONE else View.VISIBLE
        val state = list.joinToString { "${it.id}:${Store.stars[it.id] ?: 0}:${it.id in Store.seen}" }
        if (list == shownPairs && state == shownState) return
        shownPairs = list
        shownState = state
        while (pairSection.childCount > 1) pairSection.removeViewAt(1)
        val cardW = dp(if (narrow) 170 else 230)
        for ((worldName, group) in list.groupBy { pairWorld(it.id) }) {
            val solved = group.count { (Store.stars[it.id] ?: 0) > 0 }
            pairSection.addView(text("$worldName  ·  $solved von ${group.size} gelöst", if (narrow) 15f else 17f, Look.HEAVY).apply {
                setPadding(dp(4), dp(10), 0, dp(4))
            })
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, 0, dp(8), dp(6)) }
            // Unsolved first, new ones at the very front, so the next picture is always in view.
            val ordered = group.sortedWith(compareBy({ (Store.stars[it.id] ?: 0) > 0 }, { it.id in Store.seen }))
            for (p in ordered) {
                val img = ImageView(this).apply {
                    scaleType = ImageView.ScaleType.CENTER_CROP
                    adjustViewBounds = false
                    roundCornersOf(this, dpf(if (narrow) 10f else 15f))
                }
                Thread {
                    val bmp = assetBitmap(p.a, 4)
                    img.post { img.setImageBitmap(bmp) }
                }.start()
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
                c.addView(text(info, if (narrow) 13f else 15f, Look.HEAVY, if (st > 0) rgb("#e8a200") else if (p.id !in Store.seen) Look.MARK else Look.ink).apply {
                    alpha = if (st > 0 || p.id !in Store.seen) 1f else 0.7f
                    setPadding(dp(4), 0, 0, 0)
                })
                row.addView(c, lp(cardW, WRAP).apply { rightMargin = dp(if (narrow) 8 else 14) })
            }
            pairSection.addView(android.widget.HorizontalScrollView(this).apply {
                isHorizontalScrollBarEnabled = false
                clipToPadding = false
                addView(row)
            }, lp(MATCH, WRAP))
        }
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

    // ---------- Story ----------

    private fun buildStory() {
        val button = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            val grad = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(rgb("#2fae62"), rgb("#2f7de1"), rgb("#6d4bd8"))).apply {
                cornerRadius = dpf(26f)
                setStroke(dp(3), Look.line)
            }
            background = ripple(ShadowWrap(grad, Look.line, dpf(4f)), 26f)
            setPadding(dp(if (narrow) 14 else 22), dp(if (narrow) 10 else 16), dp(if (narrow) 18 else 26), dp(if (narrow) 14 else 20))
            setOnClickListener {
                startActivity(Intent(this@MainActivity, StoryActivity::class.java).putExtra(StoryActivity.INTRO, minOf(Store.story, Rules.STORY.size - 1)))
            }
        }
        val art = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.BOTTOM
            addView(foxView(), lp(dp(if (narrow) 52 else 96), dp(if (narrow) 52 else 96)))
            addView(wuselView(), lp(dp(if (narrow) 38 else 70), dp(if (narrow) 32 else 58)).apply { bottomMargin = dp(if (narrow) 26 else 46) })
        }
        button.addView(art)
        val right = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(if (narrow) 10 else 18), 0, 0, 0)
        }
        right.addView(heading("Fips und die Zauberkamera", if (narrow) 22f else 34f).apply { setTextColor(Color.WHITE) })
        storyText = text("", if (narrow) 14f else 17f, Look.BODY, Color.WHITE)
        right.addView(storyText, lp(MATCH, WRAP).apply { topMargin = dp(4); bottomMargin = dp(10) })
        val bar = FrameLayout(this).apply {
            background = GradientDrawable().apply { setColor(0x4DFFFFFF); cornerRadius = dpf(7f) }
            clipToOutline = true
        }
        storyProgress = View(this).apply {
            background = GradientDrawable().apply { setColor(Look.SUN); cornerRadius = dpf(7f) }
        }
        bar.addView(storyProgress, FrameLayout.LayoutParams(0, MATCH))
        right.addView(bar, lp(MATCH, dp(14)).apply { rightMargin = dp(if (narrow) 0 else 120) })
        button.addView(right, lp(0, WRAP, 1f))
        column.addView(button, lp(MATCH, WRAP))
    }

    private fun renderStory() {
        val total = Rules.STORY.size
        val done = minOf(Store.story, total)
        storyText.text = when {
            done >= total -> "Geschafft! Du kannst jedes Kapitel nochmals spielen."
            done > 0 -> "Weiter mit Kapitel ${done + 1}: ${Rules.STORY[done].title}"
            else -> "Eine Geschichte in neun Suchbildern. Wer verzaubert nur Fips' Fotos?"
        }
        val bar = storyProgress.parent as View
        bar.contentDescription = "$done von $total Kapiteln"
        bar.post {
            storyProgress.layoutParams = (storyProgress.layoutParams as FrameLayout.LayoutParams).apply { width = bar.width * done / total }
            storyProgress.requestLayout()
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
