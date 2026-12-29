package ch.findino.app

import android.animation.ObjectAnimator
import android.app.Activity
import android.app.Application
import android.app.Dialog
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import kotlin.math.ceil
import kotlin.math.max
import kotlin.random.Random

class FindinoApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Store.load(this)
        Voice.init(this)
    }
}

/** Lays out children in rows that wrap, centered (or left-aligned with [center] false). */
class Flow(context: Context, private val gap: Int = context.dp(10), private val center: Boolean = true) : ViewGroup(context) {
    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val max = if (MeasureSpec.getMode(widthMeasureSpec) == MeasureSpec.UNSPECIFIED) 0x3FFFFFFF else MeasureSpec.getSize(widthMeasureSpec)
        var x = 0
        var y = 0
        var rowH = 0
        var widest = 0
        for (i in 0 until childCount) {
            val c = getChildAt(i)
            if (c.visibility == GONE) continue
            c.measure(MeasureSpec.makeMeasureSpec(max, MeasureSpec.AT_MOST), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED))
            if (x > 0 && x + c.measuredWidth > max) {
                y += rowH + gap; x = 0; rowH = 0
            }
            x += c.measuredWidth + gap
            widest = max(widest, x - gap)
            rowH = max(rowH, c.measuredHeight)
        }
        val w = if (MeasureSpec.getMode(widthMeasureSpec) == MeasureSpec.EXACTLY) max else widest
        setMeasuredDimension(w, y + rowH)
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val w = r - l
        val rows = ArrayList<MutableList<View>>()
        var x = 0
        var row = ArrayList<View>()
        for (i in 0 until childCount) {
            val c = getChildAt(i)
            if (c.visibility == GONE) continue
            if (x > 0 && x + c.measuredWidth > w) {
                rows.add(row); row = ArrayList(); x = 0
            }
            row.add(c)
            x += c.measuredWidth + gap
        }
        if (row.isNotEmpty()) rows.add(row)
        var y = 0
        for (rw in rows) {
            val total = rw.sumOf { it.measuredWidth } + gap * (rw.size - 1)
            var cx = if (center) (w - total) / 2 else 0
            val rowH = rw.maxOf { it.measuredHeight }
            for (c in rw) {
                val cy = y + (rowH - c.measuredHeight) / 2
                c.layout(cx, cy, cx + c.measuredWidth, cy + c.measuredHeight)
                cx += c.measuredWidth + gap
            }
            y += rowH + gap
        }
    }
}

/** Set when the look changes in the parents' area: the rebuilt screen opens the parents' area again. */
private var reopenParents = false

/** Every screen: the comic page as background, and the pop-up boxes the game shows over it. */
abstract class Screen : Activity() {
    private var dialog: Dialog? = null
    private var builtDark = false

    /** The open box is about an update (or asks for the parents on its behalf). */
    private var updateOpen = false

    /** The open box says that an update is loading. */
    private var loadingOpen = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Look.update(this)
        builtDark = Look.dark
        window.setBackgroundDrawable(Halftone(resources.displayMetrics.density))
        // Dark icons on the yellow page, light ones on the night blue, whatever the phone's mode is.
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility = if (Look.dark) 0 else View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
    }

    override fun onPostCreate(savedInstanceState: Bundle?) {
        super.onPostCreate(savedInstanceState)
        if (reopenParents) {
            reopenParents = false
            parentBox()
        }
    }

    override fun onResume() {
        super.onResume()
        // The look was changed in the parents' area while this screen was in the background.
        Look.update(this)
        if (Look.dark != builtDark) recreate()
    }

    override fun onDestroy() {
        // Turning the device rebuilds the screen: the update box comes back there.
        if (isChangingConfigurations && boxOpen && updateOpen) Updater.quiet = false
        dialog?.dismiss()
        dialog = null
        super.onDestroy()
    }

    val boxOpen get() = dialog?.isShowing == true

    open fun onBoxClosed() {}

    /** Shows a box in the middle of the screen, replacing the one that is open. Tapping beside it closes it. */
    fun box(build: LinearLayout.() -> Unit) {
        updateOpen = false
        loadingOpen = false
        dialog?.setOnDismissListener(null)
        dialog?.dismiss()
        val d = Dialog(this, android.R.style.Theme_Translucent_NoTitleBar)
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            background = comic(Look.card, 26f, 8f)
            setPadding(dp(22), dp(20), dp(30), dp(30))
            isClickable = true
        }
        card.build()
        val column = MaxWidth(this, dp(480)).apply { addView(card) }
        val scroll = ScrollView(this).apply {
            isFillViewport = true
            addView(FrameLayout(context).apply {
                setPadding(dp(16), dp(16), dp(16), dp(16))
                addView(column, FrameLayout.LayoutParams(MATCH, WRAP, Gravity.CENTER))
                setOnClickListener { closeBox() }
            })
        }
        val root = FrameLayout(this).apply {
            setBackgroundColor(0x80190C00.toInt())
            fitsSystemWindows = true
            addView(scroll)
        }
        d.setContentView(root)
        d.setOnDismissListener {
            if (dialog === d) dialog = null
            onBoxClosed()
        }
        dialog = d
        d.show()
    }

    fun closeBox() {
        val d = dialog ?: return
        dialog = null
        d.dismiss()
    }

    // ---------- Building blocks of boxes ----------

    fun LinearLayout.title(value: String) {
        // As wide as the box: in a view of just the text's width, the last slanted letter would be cut off.
        addView(heading(value, 30f).apply { gravity = Gravity.CENTER }, lp(MATCH, WRAP).apply {
            topMargin = dp(4); bottomMargin = dp(8)
        })
    }

    fun LinearLayout.para(value: CharSequence, size: Float = 17f, bold: Boolean = false): TextView {
        val t = text(value, size, if (bold) Look.BOLD else Look.BODY).apply { gravity = Gravity.CENTER }
        addView(t, lp(MATCH, WRAP).apply { topMargin = dp(6); bottomMargin = dp(6) })
        return t
    }

    fun LinearLayout.buttons(vararg views: View) {
        val row = Flow(context)
        views.forEach { row.addView(it) }
        addView(row, lp(MATCH, WRAP).apply { topMargin = dp(16) })
    }

    fun LinearLayout.art(view: View, size: Int) {
        addView(view, lp(dp(size), dp(size)).apply { topMargin = dp(6); bottomMargin = dp(6) })
    }

    /** Fips and Wusel side by side, as in the story. */
    fun LinearLayout.foxAndWusel() {
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            addView(foxView(), lp(dp(120), dp(120)))
            addView(wuselView(), lp(dp(84), dp(70)).apply { bottomMargin = dp(50); leftMargin = dp(4) })
        }
        addView(row, lp(MATCH, WRAP))
    }

    // ---------- Shared boxes ----------

    /** The album: a golden sticker for each finished story, and one sticker for each solved painted picture, by world. */
    fun albumBox() {
        box {
            val pairs = Rules.pairs(context)
            val byId = pairs.associateBy { it.id }
            val n = pairs.count { Store.isSolved(it.id) }
            title("Sticker-Album")
            para(if (n > 0) "Du hast $n von ${pairs.size} Bildern gelöst." else "Noch leer. Löse ein Suchbild, dann klebt Fips hier deinen ersten Sticker ein.")
            val jobs = ArrayList<Pair<PictureSticker, String>>()
            fun section(name: String) {
                addView(heading(name, 20f), lp(MATCH, WRAP).apply { topMargin = dp(14) })
            }
            fun grid() = Grid(context, 64, 0, dp(8)).apply { columnsFor = { w -> max(1, (w + dp(8)) / (dp(64) + dp(8))) } }

            section("Geschichten")
            val stories = grid()
            Rules.PARTS.forEachIndexed { pi, part ->
                val range = Rules.partRange(pi + 1)
                val done = range.first >= 0 && Store.nextIn(pi + 1) == null
                val lastPair = byId[Rules.STORY[range.last].pair]
                val cell = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL }
                if (lastPair == null) {
                    cell.addView(if (done) stickerView(Sticker("wusel", 205.0, 60.0, 96.0, 0)) else PictureSticker(context, gold = true), lp(MATCH, dp(64)))
                } else {
                    val ps = PictureSticker(context, gold = true)
                    if (done) jobs.add(ps to lastPair.a)
                    cell.addView(ps, lp(MATCH, WRAP))
                }
                cell.addView(text("Teil ${pi + 1}", 12f, Look.HEAVY).apply { gravity = Gravity.CENTER; contentDescription = part.title }, lp(MATCH, WRAP))
                stories.addView(cell)
            }
            addView(stories, lp(MATCH, WRAP).apply { topMargin = dp(6) })

            for ((world, group) in pairs.groupBy { Rules.pairWorld(it.id) }) {
                section("$world  ·  ${group.count { Store.isSolved(it.id) }} von ${group.size}")
                val g = grid()
                for (p in group.sortedBy { !Store.isSolved(it.id) }) {
                    val ps = PictureSticker(context)
                    ps.contentDescription = if (Store.isSolved(p.id)) p.name else "Noch nicht gelöst"
                    if (Store.isSolved(p.id)) jobs.add(ps to p.a)
                    g.addView(ps)
                }
                addView(g, lp(MATCH, WRAP).apply { topMargin = dp(6) })
            }
            context.loadStickers(jobs)
            buttons(pill("Schliessen", go = true) { closeBox() })
        }
    }

    /** A small sum only grown-ups can solve, before the parents' area or unlocking more play. */
    fun gateBox(then: () -> Unit) {
        val a = 6 + Random.nextInt(4)
        val b = 5 + Random.nextInt(5)
        box {
            title("Nur für Eltern")
            para("Bitte rechne: $a × $b")
            val input = EditText(context).apply {
                inputType = InputType.TYPE_CLASS_NUMBER
                textSize = 22f
                typeface = Look.BOLD
                setTextColor(Look.ink)
                gravity = Gravity.CENTER
                contentDescription = "Ergebnis"
                background = comic(Look.card, 12f, 0f)
                setPadding(dp(10), dp(6), dp(10), dp(6))
                imeOptions = EditorInfo.IME_ACTION_DONE
            }
            val wrap = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                addView(input, lp(dp(130), WRAP))
            }
            addView(wrap, lp(MATCH, WRAP).apply { topMargin = dp(8) })
            val check = {
                if (input.text.toString().trim().toIntOrNull() == a * b) {
                    (getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).hideSoftInputFromWindow(input.windowToken, 0)
                    then()
                } else {
                    input.setText("")
                    ObjectAnimator.ofFloat(wrap, View.TRANSLATION_X, 0f, -dpf(8f), dpf(8f), -dpf(8f), dpf(8f), 0f).setDuration(350).start()
                }
            }
            input.setOnEditorActionListener { _, id, ev ->
                if (id == EditorInfo.IME_ACTION_DONE || ev?.keyCode == KeyEvent.KEYCODE_ENTER) {
                    check(); true
                } else false
            }
            buttons(pill("Abbrechen") { closeBox() }, pill("OK", go = true) { check() })
            input.requestFocus()
            input.postDelayed({
                (getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).showSoftInput(input, 0)
            }, 200)
        }
    }

    private fun LinearLayout.setting(label: String, control: View) {
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(text(label, 17f, Look.BOLD), lp(0, WRAP, 1f))
            addView(control)
        }
        addView(row, lp(MATCH, WRAP).apply { topMargin = dp(8) })
    }

    private fun LinearLayout.switch(label: String, on: Boolean, changed: (Boolean) -> Unit) {
        @Suppress("UseSwitchCompatOrMaterialCode")
        val s = Switch(context).apply {
            isChecked = on
            contentDescription = label
            setOnCheckedChangeListener { _, v -> changed(v) }
        }
        setting(label, s)
    }

    /** A row of choices; the chosen one is filled. */
    private fun LinearLayout.choice(label: String, options: List<Pair<String, String>>, current: String, picked: (String) -> Unit) {
        addView(text(label, 17f, Look.BOLD), lp(MATCH, WRAP).apply { topMargin = dp(10) })
        val flow = Flow(context, dp(8), center = false)
        val views = ArrayList<TextView>()
        fun mark(v: String) = options.forEachIndexed { i, (value, _) ->
            val on = value == v
            views[i].setTextColor(if (on) Look.bg else Look.ink)
            (views[i].tag as ComicBox).fill = if (on) Look.ink else Look.card
            views[i].invalidate()
            views[i].background.invalidateSelf()
        }
        for ((value, text) in options) {
            val box = comic(Look.card, 999f, 3f)
            val t = text(text, 15f, Look.BOLD).apply {
                gravity = Gravity.CENTER
                minHeight = dp(42)
                setPadding(dp(14), dp(4), dp(17), dp(7))
                tag = box
                background = ripple(box, 999f)
                setOnClickListener {
                    picked(value)
                    mark(value)
                }
            }
            views.add(t)
            flow.addView(t)
        }
        mark(current)
        addView(flow, lp(MATCH, WRAP).apply { topMargin = dp(6) })
    }

    private fun LinearLayout.section(value: String) {
        addView(heading(value, 21f), lp(MATCH, WRAP).apply { topMargin = dp(16) })
    }

    private fun LinearLayout.note(value: String): TextView {
        val t = text(value, 15f).apply { alpha = 0.8f }
        addView(t, lp(MATCH, WRAP).apply { topMargin = dp(6) })
        return t
    }

    private fun confirmButton(label: String, action: () -> Unit): TextView {
        var sure = false
        lateinit var b: TextView
        b = pill(label) {
            if (sure) {
                action()
                Store.save()
                b.text = "Erledigt"
                b.enabledLook(false)
            } else {
                sure = true
                b.text = "Wirklich? Nochmals tippen"
            }
        }
        return b
    }

    fun parentBox() {
        box {
            gravity = Gravity.START
            title("Elternbereich")
            section("Stimme")
            switch("Vorlesen", Store.voice) { Store.voice = it; Store.save() }
            choice("Sprechtempo", listOf("0.85" to "Ruhig", "0.95" to "Normal", "1.05" to "Flott"),
                when {
                    Store.rate < 0.9f -> "0.85"
                    Store.rate < 1f -> "0.95"
                    else -> "1.05"
                }) { Store.rate = it.toFloat(); Store.save() }
            note(if (Voice.hasRecordings) "Fips spricht mit aufgenommener Stimme. Wo eine Aufnahme fehlt, liest die Sprachausgabe von Android vor; das Sprechtempo gilt für sie."
            else "Fips liest mit der Sprachausgabe von Android vor.")
            val status = note("Sprachausgabe von Android: wird geprüft …")
            Voice.germanStatus { status.text = it }
            val testRow = Flow(context, dp(10), center = false)
            testRow.addView(pill("Probe hören") {
                Voice.speak(listOf(phrase("hello")) + if (Store.learn.isNotEmpty()) listOf(phrase("learn_${Store.learn}"), phrase("fox_${Store.learn}")) else emptyList(), force = true)
            })
            testRow.addView(pill("Deutsche Stimme installieren") { Voice.installVoice(context) })
            addView(testRow, lp(MATCH, WRAP).apply { topMargin = dp(10) })

            section("Lernen")
            choice("Wörter in einer Fremdsprache", listOf("" to "Aus", "fr" to "Französisch", "en" to "Englisch"), Store.learn) { Store.learn = it; Store.save() }
            note("Nach jedem Fund sagt Fips, wie das Ding auf Französisch oder Englisch heisst.")

            section("Aussehen")
            choice("Farben", listOf("" to "Wie das Handy", "light" to "Hell", "dark" to "Dunkel"), Store.theme) {
                Store.theme = it
                Store.save()
                Look.update(context)
                if (Look.dark != builtDark) {
                    reopenParents = true
                    recreate()
                }
            }
            note("«Wie das Handy» ist gelb am Tag und dunkelblau, wenn das Handy im dunklen Modus ist.")

            section("Spielzeit")
            choice("Automatischer Tipp nach", listOf("0" to "Aus", "30" to "30 s", "60" to "1 Min", "120" to "2 Min", "180" to "3 Min"), Store.hintDelay.toString()) { Store.hintDelay = it.toInt(); Store.save() }
            note("Zeigt Fips von selbst, wo der nächste Unterschied ist, wenn so lange nichts gefunden wurde. Den Tipp-Knopf gibt es immer.")
            choice("Suchbilder pro Tag", listOf("0" to "Unbegrenzt", "3" to "3", "5" to "5", "10" to "10"), Store.limit.toString()) { Store.limit = it.toInt(); Store.save() }
            val n = Store.playedToday
            addView(text("Heute gespielt: $n ${if (n == 1) "Suchbild" else "Suchbilder"}", 17f, Look.BOLD), lp(MATCH, WRAP).apply { topMargin = dp(10) })

            if (Updater.enabled) {
                section("Version")
                val installed = "Installiert: test-${Updater.current(context)}."
                val ver = note(when (val st = Updater.state(context)) {
                    is Updater.State.Loading -> "$installed ${st.release.tag} wird geladen (${st.percent} %)."
                    is Updater.State.Ready -> "$installed ${st.release.tag} ist geladen."
                    else -> installed
                })
                val upRow = Flow(context, dp(10), center = false)
                upRow.addView(pill("Nach Update suchen") {
                    val loading = Updater.state(context) as? Updater.State.Loading
                    if (loading != null) {
                        ver.text = "$installed ${loading.release.tag} wird geladen (${loading.percent} %)."
                        return@pill
                    }
                    ver.text = "$installed Suche läuft …"
                    fun show(r: Updater.Release?, otherwise: String) {
                        if (!ver.isAttachedToWindow) return
                        val ready = (Updater.state(context) as? Updater.State.Ready)?.release
                        when {
                            ready != null && (r == null || r.number <= ready.number) -> readyBox(ready, gate = false)
                            r != null -> updateBox(r, gate = false)
                            else -> ver.text = otherwise
                        }
                    }
                    Updater.check(context, { show(it, "$installed Das ist die neueste Version.") },
                        { show(null, "Keine Verbindung zu GitHub. Bitte später nochmals versuchen.") })
                })
                addView(upRow, lp(MATCH, WRAP).apply { topMargin = dp(10) })
            }

            section("Daten")
            val data = Flow(context, dp(10), center = false)
            data.addView(confirmButton("Sticker-Album leeren") { Store.stickers.clear() })
            data.addView(confirmButton("Geschichte neu beginnen") { Store.resetStory() })
            addView(data, lp(MATCH, WRAP).apply { topMargin = dp(10) })
            buttons(pill("Fertig", go = true) { closeBox() })
        }
    }

    // ---------- Update of the test version ----------

    /** Shows what there is to say about an update, once; [ended]: a download has just come to its end. */
    fun offerUpdate(ended: Boolean = false) {
        if (!Updater.enabled || isFinishing || isDestroyed) return
        val state = Updater.state(this)
        if (ended && state is Updater.State.Ready) {
            if (updateOpen) closeBox()
            if (!Updater.install(this)) failedBox(state.release)
            return
        }
        // The download came to its end while the app was away: what comes next replaces the box that says it is loading.
        if (boxOpen && loadingOpen && state !is Updater.State.Loading) {
            closeBox()
            Updater.quiet = false
        }
        if (boxOpen && !(ended && updateOpen)) return
        Updater.autoCheck(this)
        if (Updater.quiet) return
        val found = Updater.found
        when (state) {
            is Updater.State.Loading -> loadingBox()
            is Updater.State.Failed -> failedBox(state.release)
            is Updater.State.Ready -> if (found != null && found.number > state.release.number) updateBox(found) else readyBox(state.release)
            Updater.State.None -> if (found != null) updateBox(found)
        }
    }

    private fun updateDialog(build: LinearLayout.() -> Unit) {
        box(build)
        updateOpen = true
        Updater.quiet = true
    }

    /** Children do not install anything: asks for the parents first, unless they are already in their area. */
    private fun forParents(gate: Boolean, then: () -> Unit) {
        if (!gate) return then()
        gateBox(then)
        updateOpen = true
    }

    /** A newer version is on GitHub: offers to download and install it. */
    private fun updateBox(r: Updater.Release, gate: Boolean = true) = updateDialog {
        title("Neue Version")
        para("Findino ${r.tag} ist da. Du hast test-${Updater.current(context)}.")
        buttons(
            pill("Später") { closeBox() },
            pill("Herunterladen", go = true) { forParents(gate) { startDownload(r) } },
        )
    }

    private fun startDownload(r: Updater.Release) = if (Updater.download(this, r)) loadingBox() else failedBox(r)

    private fun loadingBox() {
        updateDialog {
            title("Wird geladen")
            para("Die neue Version wird heruntergeladen. Danach öffnet Android die Installation. Wenn du Findino vorher verlässt, geht es beim nächsten Öffnen weiter. Beim ersten Mal fragt Android, ob Findino Apps installieren darf: bitte erlauben.")
            buttons(pill("OK", go = true) { closeBox() })
        }
        loadingOpen = true
    }

    /** The new version was downloaded while the app was not in front, or its installation was cancelled. */
    private fun readyBox(r: Updater.Release, gate: Boolean = true) = updateDialog {
        Updater.offered(this@Screen)
        title("Neue Version")
        para("Findino ${r.tag} ist geladen und kann installiert werden.")
        buttons(
            pill("Später") { closeBox() },
            pill("Jetzt installieren", go = true) {
                forParents(gate) {
                    closeBox()
                    if (!Updater.install(this@Screen)) failedBox(r)
                }
            },
        )
    }

    private fun failedBox(r: Updater.Release) {
        Updater.forget(this)
        updateDialog {
            title("Hat nicht geklappt")
            para("Findino ${r.tag} konnte nicht geladen werden.")
            buttons(
                pill("Später") { closeBox() },
                pill("Nochmals versuchen", go = true) { forParents(true) { startDownload(r) } },
            )
        }
    }

    /** The daily limit is reached: Fips sleeps. Parents can unlock more for today. */
    fun pauseBox(onMenu: () -> Unit) {
        box {
            art(foxView(sleepy = true), 150)
            title("Fips macht Pause")
            para("Für heute sind alle Suchbilder gespielt. Morgen gibt es neue!")
            buttons(
                pill("Eltern: freischalten") { gateBox { Store.unlockToday(); closeBox() } },
                pill("Zum Menü", go = true) { closeBox(); onMenu() },
            )
        }
        Voice.speak(listOf(phrase("pause")))
    }

    /** Starts a picture, unless the daily limit is reached. */
    fun play(intent: Intent) {
        if (Store.limitReached) {
            pauseBox {}
            return
        }
        startActivity(intent)
    }
}

/** A vertical column that never gets wider than [maxWidth], so tablets keep a compact layout. */
class MaxWidth(context: Context, private val maxWidth: Int) : LinearLayout(context) {
    init {
        orientation = VERTICAL
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        val spec = if (width > maxWidth) MeasureSpec.makeMeasureSpec(maxWidth, MeasureSpec.EXACTLY) else widthMeasureSpec
        super.onMeasure(spec, heightMeasureSpec)
    }
}

/** A colored card of the menu with a title and an optional "Los!" badge. */
fun Context.card(content: View, label: String, badge: String?, onClick: () -> Unit): LinearLayout =
    LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = ripple(comic(Look.card, 22f, 4f), 22f)
        setPadding(dp(8), dp(8), dp(12), dp(14))
        addView(content, lp(MATCH, WRAP))
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(4), dp(6), dp(2), 0)
            addView(heading(label, 20f), lp(0, WRAP, 1f))
            if (badge != null && resources.configuration.screenWidthDp >= 600) {
                addView(text(badge, 15f, Look.BOLD, Color.WHITE).apply {
                    background = android.graphics.drawable.GradientDrawable().apply {
                        setColor(Look.MARK); cornerRadius = dpf(999f)
                    }
                    setPadding(dp(12), dp(2), dp(12), dp(4))
                })
            }
        }
        addView(row, lp(MATCH, WRAP))
        setOnClickListener { onClick() }
    }
