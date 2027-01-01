package ch.findino.app

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar

/** A sticker in the album: a figure in the colors it had when the picture was solved. */
class Sticker(val t: String, val h: Double, val sa: Double, val l: Double, val d: Int) {
    fun toJson() = JSONObject().put("t", t).put("h", h).put("sa", sa).put("l", l).put("d", d)

    companion object {
        fun from(j: JSONObject) = Sticker(j.optString("t", "chicken"), j.optDouble("h", 0.0), j.optDouble("sa", 60.0), j.optDouble("l", 60.0), j.optInt("d", 1))
    }
}

/** Everything the game remembers between visits, kept as JSON in the app's preferences. */
object Store {
    private const val PREFS = "findino"
    private const val KEY = "state"
    private lateinit var appContext: Context

    val stickers = ArrayList<Sticker>()
    val best = HashMap<String, Long>()

    /** Stars (1 to 3) of every solved painted picture, and the pictures already opened once (for the «Neu» mark). */
    val stars = HashMap<String, Int>()
    val seen = HashSet<String>()
    /** Painted pictures solved in any mode, for the album. */
    val solved = HashSet<String>()
    /** Pictures of «Fips sucht» in which everything was found. */
    val sought = HashSet<String>()
    /** Finished story chapters (indices in Rules.STORY) and the part played last. */
    val chapters = HashSet<Int>()
    var part = 1

    /** The first chapter of [part] not finished yet, or null when the part is complete. */
    fun nextIn(part: Int): Int? = Rules.partRange(part).firstOrNull { it !in chapters }

    private fun firstUnfinished(): Int? = Rules.STORY.indices.firstOrNull { it !in chapters }

    /** Within a part the chapters open one after the other; finished ones stay open. */
    fun isOpen(i: Int) = i in chapters || i == if (Rules.FREE_STORIES) nextIn(Rules.STORY[i].part) else firstUnfinished()

    /** Where the story goes on: in the part played last, otherwise in the first part that is not complete. */
    fun nextChapter(): Int? = (if (Rules.FREE_STORIES) nextIn(part) else null) ?: firstUnfinished()

    fun finishChapter(i: Int) {
        chapters.add(i)
        part = Rules.STORY[i].part
    }

    fun resetStory() {
        chapters.clear()
        part = 1
    }

    fun isSolved(id: String) = id in solved || (stars[id] ?: 0) > 0

    // Settings of the parents' area
    var voice = true
    /** Seconds without a find until Fips shows a hint by himself; 0 = never (default). */
    var hintDelay = 0
    var limit = 0
    var mute = false
    var rate = 0.95f
    var learn = ""
    var theme = "" // "" follows the phone, "light" or "dark"

    private var dayDate = ""
    private var dayCount = 0
    private var dayUnlocked = false

    fun load(context: Context) {
        appContext = context.applicationContext
        val raw = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null) ?: return
        try {
            val j = JSONObject(raw)
            stickers.clear()
            j.optJSONArray("stickers")?.let { a -> for (i in 0 until a.length()) stickers.add(Sticker.from(a.getJSONObject(i))) }
            stars.clear()
            j.optJSONObject("stars")?.let { b -> b.keys().forEach { stars[it] = b.getInt(it) } }
            seen.clear()
            j.optJSONArray("seen")?.let { a -> for (i in 0 until a.length()) seen.add(a.getString(i)) }
            solved.clear()
            j.optJSONArray("solved")?.let { a -> for (i in 0 until a.length()) solved.add(a.getString(i)) }
            sought.clear()
            j.optJSONArray("sought")?.let { a -> for (i in 0 until a.length()) sought.add(a.getString(i)) }
            best.clear()
            j.optJSONObject("best")?.let { b -> b.keys().forEach { best[it] = b.getLong(it) } }
            chapters.clear()
            val a = j.optJSONArray("chapters")
            if (a != null) for (i in 0 until a.length()) chapters.add(a.getInt(i))
            else chapters.addAll(0 until j.optInt("story", 0)) // up to test-65 only the number of finished chapters was stored
            chapters.retainAll { it in Rules.STORY.indices }
            part = j.optInt("part", chapters.maxOrNull()?.let { Rules.STORY[it].part } ?: 1)
            j.optJSONObject("set")?.let { s ->
                voice = s.optBoolean("voice", true)
                hintDelay = s.optInt("hintDelay", 0).coerceAtLeast(0)
                limit = s.optInt("limit", 0)
                mute = s.optBoolean("mute", false)
                rate = s.optDouble("rate", 0.95).toFloat()
                learn = s.optString("learn", "")
                theme = s.optString("theme", "").takeIf { it == "light" || it == "dark" } ?: ""
            }
            j.optJSONObject("day")?.let { d ->
                dayDate = d.optString("d")
                dayCount = d.optInt("n")
                dayUnlocked = d.optBoolean("u")
            }
        } catch (_: Exception) {
        }
    }

    fun save() {
        val j = JSONObject()
            .put("stickers", JSONArray().apply { stickers.forEach { put(it.toJson()) } })
            .put("best", JSONObject().apply { best.forEach { (k, v) -> put(k, v) } })
            .put("stars", JSONObject().apply { stars.forEach { (k, v) -> put(k, v) } })
            .put("seen", JSONArray().apply { seen.forEach { put(it) } })
            .put("solved", JSONArray().apply { solved.forEach { put(it) } })
            .put("sought", JSONArray().apply { sought.forEach { put(it) } })
            .put("chapters", JSONArray().apply { chapters.forEach { put(it) } })
            .put("part", part)
            .put("set", JSONObject().put("voice", voice).put("hintDelay", hintDelay).put("limit", limit).put("mute", mute).put("rate", rate.toDouble()).put("learn", learn).put("theme", theme))
            .put("day", JSONObject().put("d", dayDate).put("n", dayCount).put("u", dayUnlocked))
        appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, j.toString()).apply()
    }

    private fun today(): String {
        val c = Calendar.getInstance()
        return "${c.get(Calendar.YEAR)}-${c.get(Calendar.MONTH) + 1}-${c.get(Calendar.DAY_OF_MONTH)}"
    }

    private fun day() {
        if (dayDate != today()) {
            dayDate = today(); dayCount = 0; dayUnlocked = false
        }
    }

    val playedToday: Int get() = day().let { dayCount }

    fun countPlayed() {
        day(); dayCount++
    }

    fun unlockToday() {
        day(); dayUnlocked = true; save()
    }

    /** True when the daily limit set by the parents is reached and they have not unlocked more. */
    val limitReached: Boolean get() = day().let { limit > 0 && dayCount >= limit && !dayUnlocked }

    fun addSticker(s: Sticker) {
        stickers.add(s)
        if (stickers.size > 120) stickers.removeAt(0)
    }
}

