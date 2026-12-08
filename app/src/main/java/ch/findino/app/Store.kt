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
    var age = "mini"
    var story = 0
    var duo = false
    val names = arrayOf("", "")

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
            best.clear()
            j.optJSONObject("best")?.let { b -> b.keys().forEach { best[it] = b.getLong(it) } }
            age = j.optString("age", "mini").takeIf { k -> Rules.AGES.any { it.key == k } } ?: "mini"
            story = j.optInt("story", 0)
            duo = j.optString("mode") == "duo"
            j.optJSONArray("names")?.let { a -> for (i in 0..1) names[i] = a.optString(i, "") }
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
            .put("age", age)
            .put("story", story)
            .put("mode", if (duo) "duo" else "solo")
            .put("names", JSONArray().put(names[0]).put(names[1]))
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

    val ageLevel: Age get() = Rules.age(age)

    fun playerName(i: Int) = names[i].trim().ifEmpty { PLAYERS[i].name }

    fun addSticker(s: Sticker) {
        stickers.add(s)
        if (stickers.size > 120) stickers.removeAt(0)
    }
}

class Player(val color: Int, val name: String)

val PLAYERS = listOf(Player(rgb("#ff3b6b"), "Rot"), Player(rgb("#2f7de1"), "Blau"))
