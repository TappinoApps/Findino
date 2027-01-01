package ch.findino.app

import android.app.Activity
import android.app.Dialog
import android.app.Instrumentation
import android.content.Intent
import android.media.MediaPlayer
import android.os.Bundle
import android.os.SystemClock
import android.util.Log
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import org.json.JSONObject

/**
 * Plays the game with real touches: finds every difference of every painted picture and story chapter, and checks
 * that Fips' recordings play. Started by tools/spieltest.sh; [shard] of [shards] plays its share of the pictures.
 */
class Spieltest : Instrumentation() {
    private var shard = 0
    private var shards = 1
    private val errors = ArrayList<String>()
    private val notes = ArrayList<String>()
    private var played = 0
    private var taps = 0

    override fun onCreate(arguments: Bundle) {
        super.onCreate(arguments)
        shard = arguments.getString("shard")?.toInt() ?: 0
        shards = arguments.getString("shards")?.toInt() ?: 1
        start()
    }

    override fun onStart() {
        super.onStart()
        listener.start()
        try {
            if (shard == 0) {
                step("Aufnahmen") { recordings() }
                step("Ansage") { sequence() }
                step("Bedienung") { gestures() }
                step("Fortschritt") { progress() }
            }
            Rules.pairs(targetContext).forEachIndexed { i, p ->
                if (i % shards == shard) step("Bild ${p.id}") { picture(p) }
            }
            Seek.pictures(targetContext).forEachIndexed { i, p ->
                if (i % shards == shard) step("Fips sucht ${p.id}") { seek(p) }
            }
            Rules.STORY.indices.filter { it % shards == shard }.forEach { i -> step("Kapitel $i ${Rules.STORY[i].pair}") { chapter(i) } }
            if (field(Voice, "tts") != null) errors.add("Die Gerätestimme wurde gebraucht, also fehlte irgendwo eine Aufnahme")
        } catch (e: Throwable) {
            errors.add("Abbruch: $e")
        }
        val text = "gespielt=$played getippt=$taps fehler=${errors.size}\n" +
            errors.joinToString("") { "FEHLER $it\n" } + notes.joinToString("") { "HINWEIS $it\n" }
        finish(Activity.RESULT_OK, Bundle().apply { putString(REPORT_KEY_STREAMRESULT, text) })
    }

    private fun step(name: String, run: () -> Unit) {
        try {
            run()
        } catch (e: Throwable) {
            errors.add("$name: ${e.message ?: e}")
            Log.e("Spieltest", name, e)
        }
    }

    // ---------- Sound ----------

    /** Every recording in clips.json can be opened and has a length. */
    private fun recordings() {
        val clips = JSONObject(targetContext.assets.open("audio/clips.json").bufferedReader().use { it.readText() })
        for (id in clips.keys()) step("Aufnahme $id") {
            val mp = MediaPlayer()
            targetContext.assets.openFd("audio/${clips.getString(id)}").use { mp.setDataSource(it.fileDescriptor, it.startOffset, it.length) }
            mp.prepare()
            check(mp.duration > 200) { "nur ${mp.duration} ms lang" }
            mp.release()
        }
        for (i in Rules.STORY.indices) for (k in listOf("story_i$i", "story_o$i")) if (!Voice.has(k)) errors.add("Aufnahme $k fehlt")
        for (k in listOf("seek_go", "seek_miss0", "seek_miss1", "seek_hint", "seek_win")) if (!Voice.has(k)) errors.add("Aufnahme $k fehlt")
        for (p in Seek.pictures(targetContext)) for (t in p.things) {
            if (!Voice.has(Rules.diffClip(t.question))) errors.add("Aufnahme fehlt: ${p.id} «${t.question}»")
        }
        for (p in Rules.pairs(targetContext)) for (d in p.diffs) {
            if (d.text == null || !Voice.has(Rules.diffClip(d.text))) errors.add("Aufnahme fehlt: ${p.id} «${d.text}»")
        }
    }

    /** Plays a picture of «Fips sucht»: a wrong tap first, then every thing he asks for. */
    private fun seek(p: SeekPicture) {
        heard = false
        val a = startActivitySync(Intent(targetContext, SeekActivity::class.java).putExtra(SeekActivity.PICTURE, p.id).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) as SeekActivity
        try {
            val v = field(a, "scene") as SceneView
            waitFor("Bild geladen", 10_000) { field(v, "image") != null && v.width > 0 && v.isShown && !v.isLayoutRequested && a.hasWindowFocus() }
            speaking("Frage")
            val things = field(a, "things") as List<*>
            check(things.size == Seek.QUESTIONS) { "${things.size} Fragen" }
            for ((i, t) in things.withIndex()) {
                val thing = t as SeekThing
                waitFor("Frage ${i + 1}", 6000) { field(a, "asking") == true && field(a, "index") == i }
                if (i == 0) {
                    val (x, y) = (5 until 395 step 10).flatMap { x -> (5 until v.sceneHeight.toInt() - 5 step 10).map { x.toDouble() to it.toDouble() } }
                        .first { (x, y) -> thing.hit(x, y) == null }
                    tap(screen(v, x, y))
                    check(field(a, "index") == 0 && field(a, "wrong") == 1) { "Falsches Tippen wird nicht erkannt" }
                }
                val at = thing.at.last()
                tap(screen(v, at.x, at.y))
                check(field(a, "index") == i + 1) { "«${thing.question}» ist nicht antippbar" }
            }
            waitFor("Gewonnen-Fenster", 6000) { boxText(a) != null }
            check("Alles gefunden!" in boxText(a)!!) { "falsches Fenster: ${boxText(a)}" }
            check(p.id in Store.sought) { "nicht gespeichert" }
            heard = false
            speaking("Lob")
            press(a, "Nächstes Bild")
            waitFor("nächstes Bild", 5000) { (field(a, "picture") as SeekPicture).id != p.id && field(a, "asking") == true }
            played++
        } finally {
            close(a)
        }
    }

    /** Three sentences in a row play one after the other, to the end. */
    private fun sequence() {
        val t = SystemClock.elapsedRealtime()
        runOnMainSync { Voice.speak(listOf(phrase("p0"), phrase("op_remove"), phrase("left_3"))) }
        val seen = LinkedHashSet<Any>()
        var moved = 0
        var quietSince = 0L
        waitFor("Ansage endet", 20_000) {
            val p = field(Voice, "player") as MediaPlayer?
            if (p != null) {
                seen.add(p)
                try { if (p.isPlaying && p.currentPosition > 0) moved++ } catch (_: IllegalStateException) {}
            }
            // Between two sentences there is no player for a moment.
            val now = SystemClock.elapsedRealtime()
            if (p != null || seen.isEmpty()) quietSince = now
            now - quietSince > 1000
        }
        check(seen.size == 3) { "${seen.size} von 3 Aufnahmen abgespielt" }
        check(moved > 5) { "Die Wiedergabe läuft nicht" }
        notes.add("Drei Sätze nacheinander in ${SystemClock.elapsedRealtime() - t} ms abgespielt")
    }

    /** Whether Fips was heard since it was last set to false; [listener] listens all the time. */
    @Volatile private var heard = false

    private fun listen() {
        val p = field(Voice, "player") as MediaPlayer? ?: return
        try { if (p.isPlaying) heard = true } catch (_: IllegalStateException) {}
    }

    private val listener = Thread {
        while (true) {
            listen()
            SystemClock.sleep(30)
        }
    }.apply { isDaemon = true }

    private fun speaking(what: String) = waitFor("$what: Fips spricht", 8000) { heard }

    // ---------- Playing ----------

    private fun open(intent: Intent): GameActivity {
        heard = false
        val a = startActivitySync(intent.setClass(targetContext, GameActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) as GameActivity
        ready(a)
        return a
    }

    private fun ready(a: GameActivity) {
        waitFor("Bilder geladen", 10_000) {
            scenes(a).all { field(it, "image") != null && it.width > 0 && it.isShown && !it.isLayoutRequested } && a.hasWindowFocus()
        }
        waitForIdleSync()
    }

    private fun scenes(a: GameActivity) = listOf(field(a, "leftScene") as SceneView, field(a, "rightScene") as SceneView)

    @Suppress("UNCHECKED_CAST")
    private fun found(a: GameActivity): List<Int> {
        var l: List<Int> = emptyList()
        runOnMainSync { l = ArrayList(field(a, "found") as ArrayList<Int>) }
        return l
    }

    private fun screen(v: SceneView, x: Double, y: Double): Pair<Float, Float> {
        val at = IntArray(2)
        v.getLocationOnScreen(at)
        return at[0] + (call(v, "toScreenX", x.toFloat()) as Float) to at[1] + (call(v, "toScreenY", y.toFloat()) as Float)
    }

    private fun touch(action: Int, down: Long, vararg pts: Pair<Float, Float>) {
        val props = Array(pts.size) { i -> MotionEvent.PointerProperties().apply { id = i; toolType = MotionEvent.TOOL_TYPE_FINGER } }
        val coords = Array(pts.size) { i -> MotionEvent.PointerCoords().apply { x = pts[i].first; y = pts[i].second; pressure = 1f; size = 1f } }
        val e = MotionEvent.obtain(down, SystemClock.uptimeMillis(), action, pts.size, props, coords, 0, 0, 1f, 1f, 0, 0, android.view.InputDevice.SOURCE_TOUCHSCREEN, 0)
        sendPointerSync(e)
        e.recycle()
    }

    private fun tap(at: Pair<Float, Float>) {
        val t = SystemClock.uptimeMillis()
        touch(MotionEvent.ACTION_DOWN, t, at)
        touch(MotionEvent.ACTION_UP, t, at)
        waitForIdleSync()
        taps++
    }

    /** Taps every difference where it is drawn, alternating between the two pictures. */
    private fun solve(a: GameActivity, name: String) {
        val level = field(a, "level") as Level
        val n = level.diffs.size
        var round = 0
        while (found(a).size < n && round < 3) {
            for (i in 0 until n) {
                val before = found(a)
                if (i in before) continue
                val d = level.diffs[i]
                // In later rounds try the other places of the change: another difference lay in front of the first one.
                val (x, y) = if (round == 0) d.x to d.y else d.spots.getOrNull(d.spots.size * (round - 1) / 2) ?: (d.x to d.y)
                tap(screen(scenes(a)[i % 2], x, y))
                val now = found(a)
                if (round == 0 && i !in now) notes.add("$name: Mitte von «${d.text}» trifft ${if (now.size > before.size) "«${level.diffs[now.last()].text}»" else "nichts"}")
            }
            round++
        }
        val missing = level.diffs.indices - found(a).toSet()
        check(missing.isEmpty()) { "nicht antippbar: ${missing.map { level.diffs[it].text }}" }
        waitFor("Gewonnen-Fenster", 20_000) { boxText(a) != null }
        heard = false
        played++
    }

    private fun picture(p: PairLevel) {
        val a = open(Intent().putExtra(GameActivity.MODE, GameActivity.PAIR).putExtra(GameActivity.PAIR_ID, p.id))
        try {
            speaking("Begrüssung")
            solve(a, p.id)
            check("Alle gefunden!" in boxText(a)!!) { "falsches Fenster: ${boxText(a)}" }
            check(p.id in Store.solved) { "nicht als gelöst gespeichert" }
            press(a, "Nächstes Bild")
            waitFor("nächstes Bild", 5000) { (field(a, "pair") as PairLevel).id != p.id && found(a).isEmpty() }
        } finally {
            close(a)
        }
    }

    private fun chapter(i: Int) {
        val c = Rules.STORY[i]
        val a = open(Intent().putExtra(GameActivity.MODE, GameActivity.STORY).putExtra(GameActivity.CHAPTER, i))
        var map: Activity? = null
        try {
            solve(a, "Kapitel $i")
            check(c.outro in boxText(a)!!) { "Schlusstext fehlt" }
            speaking("Schlusstext")
            check(i in Store.chapters) { "Fortschritt nicht gespeichert" }
            if (i < Rules.STORY.size - 1) {
                heard = false
                val m = addMonitor(StoryActivity::class.java.name, null, false)
                press(a, if (Rules.lastOfPart(i)) "Teil ${c.part + 1}" else "Weiter")
                map = waitForMonitorWithTimeout(m, 5000)
                removeMonitor(m)
                val next = map ?: error("Die Karte öffnet sich nicht")
                waitFor("nächstes Kapitel", 5000) { boxText(next)?.contains(Rules.STORY[i + 1].intro) == true }
                speaking("Kapitelanfang")
            }
        } finally {
            map?.let { close(it) }
            close(a)
        }
    }

    /** Which chapters are open, and where the story goes on. */
    private fun progress() {
        val saved = Store.chapters.toSet()
        val part = Store.part
        try {
            Store.resetStory()
            check(Store.nextChapter() == 0) { "Neu beginnt nicht bei Kapitel 0" }
            val open = Rules.STORY.indices.filter { Store.isOpen(it) }
            val want = if (Rules.FREE_STORIES) Rules.PARTS.indices.map { Rules.partRange(it + 1).first } else listOf(0)
            check(open == want) { "Offen sind $open statt $want" }
            if (Rules.FREE_STORIES) {
                val r = Rules.partRange(3)
                Store.finishChapter(r.first)
                check(Store.nextChapter() == r.first + 1 && Store.isOpen(r.first)) { "Teil 3 geht nicht weiter" }
                r.forEach { Store.finishChapter(it) }
                check(Store.nextIn(3) == null && Store.nextChapter() == 0) { "Teil 3 gilt nicht als fertig" }
            }
            // Up to test-65 only the number of finished chapters was stored.
            val prefs = targetContext.getSharedPreferences("findino", 0)
            Store.save()
            val raw = prefs.getString("state", null)
            prefs.edit().putString("state", """{"story":12}""").commit()
            Store.load(targetContext)
            val old = Store.chapters.toSet()
            prefs.edit().putString("state", raw).commit()
            Store.load(targetContext)
            check(old == (0 until 12).toSet()) { "Alter Spielstand wird zu $old" }
        } finally {
            Store.resetStory()
            Store.chapters.addAll(saved)
            Store.part = part
        }
    }

    /** Zoom with two fingers, magnifier, hint button, wrong tap and mute. */
    private fun gestures() {
        val p = Rules.pairs(targetContext).first { it.hard }
        val a = open(Intent().putExtra(GameActivity.MODE, GameActivity.PAIR).putExtra(GameActivity.PAIR_ID, p.id))
        try {
            val v = scenes(a)[0]
            val zoom = field(a, "zoom") as Zoom
            val (cx, cy) = screen(v, 200.0, v.sceneHeight / 2.0)
            var t = SystemClock.uptimeMillis()
            touch(MotionEvent.ACTION_DOWN, t, cx - 40 to cy)
            touch(MotionEvent.ACTION_POINTER_DOWN or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT), t, cx - 40 to cy, cx + 40 to cy)
            for (s in 1..6) touch(MotionEvent.ACTION_MOVE, t, cx - 40 - 10 * s to cy, cx + 40 + 10 * s to cy)
            touch(MotionEvent.ACTION_POINTER_UP or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT), t, cx - 100 to cy, cx + 100 to cy)
            touch(MotionEvent.ACTION_UP, t, cx - 100 to cy)
            waitForIdleSync()
            check(zoom.z > 2f) { "Zoom geht nicht: ${zoom.z}" }
            check(found(a).isEmpty() && field(a, "wrong") == 0) { "Zoomen zählt als Tippen" }

            // A difference inside the enlarged part still answers at its place.
            val level = field(a, "level") as Level
            level.diffs.firstOrNull { it.x > zoom.ox + 10 && it.x < zoom.ox + 400 / zoom.z - 10 && it.y > zoom.oy + 10 && it.y < zoom.oy + v.sceneHeight / zoom.z - 10 }?.let {
                tap(screen(v, it.x, it.y))
                check(found(a).size == 1) { "Tippen im vergrösserten Bild trifft nicht" }
            } ?: notes.add("Bedienung: kein Unterschied im vergrösserten Ausschnitt")
            runOnMainSync { zoom.reset() }

            t = SystemClock.uptimeMillis()
            touch(MotionEvent.ACTION_DOWN, t, cx to cy)
            SystemClock.sleep(600)
            check(zoom.lensOn) { "Die Lupe erscheint nicht" }
            touch(MotionEvent.ACTION_UP, t, cx to cy)
            waitForIdleSync()
            check(!zoom.lensOn) { "Die Lupe bleibt stehen" }

            // The first place that belongs to no difference.
            val free = (10 until 390 step 10).flatMap { x -> (10 until v.sceneHeight.toInt() - 10 step 10).map { x.toDouble() to it.toDouble() } }
                .first { (x, y) -> level.diffs.all { it.fit(x, y) == null } }
            val n = found(a).size
            tap(screen(v, free.first, free.second))
            check(field(a, "wrong") == 1 && found(a).size == n) { "Falsches Tippen wird nicht gezählt" }

            tap(centre(field(a, "hintButton") as View))
            check(field(a, "hints") == 1) { "Der Tipp-Knopf reagiert nicht" }
        } finally {
            val mute = field(a, "muteButton") as View
            tap(centre(mute))
            if (!Store.mute) errors.add("Bedienung: Der Ton-Knopf schaltet nicht aus")
            SystemClock.sleep(300)
            if (field(Voice, "player") != null) errors.add("Bedienung: Fips spricht trotz Ton aus")
            tap(centre(mute))
            if (Store.mute) errors.add("Bedienung: Der Ton-Knopf schaltet nicht ein")
            close(a)
        }
    }

    // ---------- Boxes ----------

    private fun centre(v: View): Pair<Float, Float> {
        val at = IntArray(2)
        v.getLocationOnScreen(at)
        return at[0] + v.width / 2f to at[1] + v.height / 2f
    }

    private fun texts(v: View): List<TextView> = when (v) {
        is TextView -> listOf(v)
        is ViewGroup -> (0 until v.childCount).flatMap { texts(v.getChildAt(it)) }
        else -> emptyList()
    }

    private fun boxTexts(a: Activity): List<TextView> =
        (field(a, "dialog") as Dialog?)?.takeIf { it.isShowing }?.window?.decorView?.let { texts(it) } ?: emptyList()

    /** All text of the open box, or null. */
    private fun boxText(a: Activity): String? {
        var s: String? = null
        runOnMainSync { s = boxTexts(a).joinToString("\n") { it.text }.ifEmpty { null } }
        return s
    }

    private fun press(a: Activity, label: String) {
        val b = boxTexts(a).firstOrNull { it.text.toString() == label } ?: error("Knopf «$label» fehlt")
        waitFor("Fenster bereit", 3000) { b.width > 0 && b.hasWindowFocus() }
        SystemClock.sleep(250)
        val screenH = targetContext.resources.displayMetrics.heightPixels
        if (centre(b).second > screenH) {
            runOnMainSync { b.requestRectangleOnScreen(android.graphics.Rect(0, 0, b.width, b.height), true) }
            waitForIdleSync()
        }
        tap(centre(b))
    }

    // ---------- Help ----------

    private fun close(a: Activity) {
        runOnMainSync { a.finish() }
        waitForIdleSync()
    }

    private fun waitFor(what: String, ms: Long, test: () -> Boolean) {
        val end = SystemClock.elapsedRealtime() + ms
        while (SystemClock.elapsedRealtime() < end) {
            if (test()) return
            SystemClock.sleep(20)
        }
        error("$what: nicht geschehen")
    }

    private fun field(o: Any, name: String): Any? {
        var c: Class<*>? = o.javaClass
        while (c != null) {
            try {
                return c.getDeclaredField(name).apply { isAccessible = true }.get(o)
            } catch (_: NoSuchFieldException) {
                c = c.superclass
            }
        }
        error("Feld $name fehlt")
    }

    private fun call(o: Any, name: String, x: Float) =
        o.javaClass.getDeclaredMethod(name, Float::class.javaPrimitiveType).apply { isAccessible = true }.invoke(o, x)

    private companion object {
        /** The key `am instrument -w` prints without -r. */
        const val REPORT_KEY_STREAMRESULT = "stream"
    }
}
