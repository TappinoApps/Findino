package ch.findino.app

import android.content.Context
import org.json.JSONArray
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/** An age level: how many differences, how many figures and how big, which changes, help and timer. */
class Age(
    val key: String,
    val name: String,
    val sub: String,
    val n: Int,
    val count: Int,
    val scale: ClosedFloatingPointRange<Double>,
    val ops: List<String>,
    val minR: Double,
    /** No longer used: the automatic hint delay is set in the parents' area ([Store.hintDelay]). */
    val auto: Int,
    /** Hints per picture; [Int.MAX_VALUE] means unlimited. */
    val hints: Int,
    val timer: Boolean,
    val color: Int,
    val dot: Int,
    /** Fips speaks after every find (otherwise only in the story and when playing together). */
    val talk: Boolean,
    val start: String,
) {
    val unlimitedHints get() = hints == Int.MAX_VALUE
    /** Painted pictures for the younger ones are the easy ones, the others get the hard ones. */
    val young get() = key == "mini" || key == "kids"
}

class Chapter(val pair: String, val world: String, val title: String, val intro: String, val outro: String)

/** One difference: where it is, how big the circle that counts as a hit, and what changed. */
class Diff(val x: Double, val y: Double, val r: Double, val op: String, val t: String?, val text: String? = null)

/** A painted pair of pictures from assets/levels. */
class PairLevel(val id: String, val name: String, val w: Int, val h: Int, val a: String, val b: String, val ages: List<String>, val diffs: List<Diff>) {
    val easy get() = ages.any { it == "mini" || it == "kids" }
    val hard get() = ages.any { it == "pro" || it == "expert" || it == "profi" }
}

/** A level to play: either generated figures on both sides ([left], [right]) or a painted [pair]. */
class Level(
    val objs: List<Obj>,
    val left: List<Obj>,
    val right: List<Obj>,
    val diffs: List<Diff>,
    val pair: PairLevel? = null,
) {
    /** Height of the pictures in scene units; they are always 400 wide. */
    val height: Double get() = if (pair != null) pair.h * 400.0 / pair.w else 300.0
}

val WORDS = listOf("null", "eins", "zwei", "drei", "vier", "fünf", "sechs", "sieben", "acht", "neun", "zehn", "elf", "zwölf")

fun String.cap() = replaceFirstChar { it.uppercaseChar() }

object Rules {
    val AGES = listOf(
        Age("mini", "Mini", "3 bis 5 Jahre", 3, 6, 1.55..1.85, listOf("remove", "color"), 38.0, 12, Int.MAX_VALUE, false, rgb("#ff8a3d"), 18, true,
            "Schau genau! Auf einem Bild sind drei Sachen anders. Tipp sie an!"),
        Age("kids", "Kinder", "6 bis 8 Jahre", 5, 10, 1.05..1.4, listOf("remove", "color", "flip", "size", "detail"), 26.0, 20, Int.MAX_VALUE, false, rgb("#2fae62"), 14, true,
            "Findest du die fünf Unterschiede?"),
        Age("profi", "Profis", "9 bis 12 Jahre", 7, 16, 0.8..1.12, listOf("remove", "color", "colorSubtle", "flip", "size", "detail", "rotate"), 20.0, 0, 3, false, rgb("#2f7de1"), 11, false,
            "Sieben Unterschiede haben sich versteckt. Viel Glück!"),
        Age("pro", "Eltern", "Experten mit Zeit", 10, 20, 0.66..0.98, listOf("colorSubtle", "detail", "size", "rotate", "remove", "flip"), 18.0, 0, 2, true, rgb("#8b5cf6"), 9, false,
            "Zehn knifflige Unterschiede. Die Zeit läuft!"),
    )

    fun age(key: String): Age = AGES.firstOrNull { it.key == key } ?: AGES[0]

    val STORY = listOf(
        Chapter("k1", "farm", "Die Zauberkamera",
            "Fips hat eine Zauberkamera. Sie macht immer zwei Fotos auf einmal. Doch auf dem zweiten Foto ist etwas anders! Wer war das bloss?",
            "Da kichert etwas! Eine kleine Wolke saust davon. Das ist Wusel, der Wolkenwicht. Wusel hat die Fotos verzaubert."),
        Chapter("hof1", "farm", "Auf dem Bauernhof",
            "Wusel ist zum Bauernhof geflogen. Schnell hinterher! Auch auf diesem Foto hat Wusel gezaubert.",
            "Wusel kitzelt ein Huhn an der Nase. Dann fliegt Wusel weiter, über die Hügel."),
        Chapter("k2", "farm", "Am Abend",
            "Bald geht die Sonne unter. Fips sieht Wusel hinter der Scheune. Was hat Wusel diesmal verändert?",
            "Platsch! Wusel springt in den Bach und schwimmt bis zum Meer. Fips setzt seine Taucherbrille auf."),
        Chapter("meer1", "sea", "Unter Wasser",
            "Unter Wasser ist alles blau und still. Aber auch hier hat Wusel gezaubert.",
            "Ein freundlicher Fisch blubbert: Wusel ist dort entlang geschwommen!"),
        Chapter("k3", "sea", "Bei den Krabben",
            "Die Krabben sind ganz aufgeregt. Wusel hat bei ihnen allerlei durcheinandergebracht.",
            "Die Krabben klappern fröhlich mit ihren Scheren. Danke, Fips!"),
        Chapter("k4", "sea", "Die grosse Blase",
            "Wusel versteckt sich in einer Luftblase. Die Blase steigt nach oben, immer höher.",
            "Die Blase fliegt bis zu den Sternen! Fips steigt in eine Rakete. Drei, zwei, eins, los!"),
        Chapter("all1", "space", "Im Weltraum",
            "Im Weltraum funkeln tausend Sterne. Wo ist Wusel nur?",
            "Ein Komet saust vorbei und ruft: Ich habe Wusel gesehen, beim Mond!"),
        Chapter("k5", "space", "Das Marsmännchen",
            "Ein kleines Marsmännchen winkt Fips zu. Auch hier war Wusel schon.",
            "Das Marsmännchen zeigt zum Mond. Dort versteckt sich Wusel!"),
        Chapter("k6", "space", "Hinter dem Mond",
            "Da ist Wusel, hinter dem Mond! Findest du die letzten Unterschiede?",
            "Wusel schaut ganz traurig. Wusel wollte gar nicht frech sein. Wusel war nur allein und wollte mitspielen. Jetzt sind Fips und Wusel Freunde. Und du bekommst einen ganz besonderen Sticker!"),
    )

    val PRAISE = listOf("Super!", "Toll!", "Genau!", "Richtig!", "Gut gesehen!", "Bravo!", "Klasse!")
    val MISS = listOf("Hier ist alles gleich. Schau noch einmal genau!", "Hmm, das sieht auf beiden Bildern gleich aus.", "Knapp daneben. Such weiter!")

    /** The fixed sentences Fips says. Each has an id; a recording in assets/audio is played for it when there is one. */
    val PHRASES: Map<String, String> = buildMap {
        put("start_mini", AGES[0].start)
        put("start_kids", AGES[1].start)
        put("start_profi", AGES[2].start)
        put("start_pro", AGES[3].start)
        put("start_any", "Findest du alle Unterschiede?")
        put("hello", "Hallo, ich bin Fips, der Detektiv-Fuchs. Findest du alle Unterschiede?")
        PRAISE.forEachIndexed { i, p -> put("p$i", p) }
        put("op_remove", "Da fehlt etwas!")
        put("op_color", "Die Farbe ist anders!")
        put("op_flip", "Das ist gespiegelt!")
        put("op_size", "Die Grösse ist anders!")
        put("op_rotate", "Das ist gedreht!")
        put("op_detail", "Zähl mal genau nach!")
        put("left_1", "Nur noch einer!")
        for (n in 2..12) put("left_$n", "Noch ${WORDS[n]}.")
        MISS.forEachIndexed { i, m -> put("miss$i", m) }
        put("miss_pen", "Daneben! Drei Sekunden Strafe.")
        put("hint_auto", "Psst! Schau mal hier hin.")
        put("hint", "Hier versteckt sich ein Unterschied.")
        put("first_0", "Rot fängt an.")
        put("turn_0", "Jetzt ist Rot dran.")
        put("turn_1", "Jetzt ist Blau dran.")
        put("win", "Super gemacht! Du hast alle Unterschiede gefunden.")
        put("win_duo", "Super! Ihr habt zusammen alle Unterschiede gefunden.")
        put("done", "Geschafft!")
        put("pause", "Fips ist müde und macht jetzt Pause. Morgen gibt es neue Suchbilder!")
        put("learn_fr", "Auf Französisch heisst das:")
        put("learn_en", "Auf Englisch heisst das:")
        put("fox_fr", "le renard")
        put("fox_en", "the fox")
        STORY.forEachIndexed { i, c ->
            put("story_i$i", c.intro)
            put("story_o$i", c.outro)
        }
        Figures.ALL.forEach { (k, f) ->
            if (k != "wusel") {
                put("fr_$k", f.fr)
                put("en_$k", f.en)
            }
        }
    }

    fun opKey(op: String) = when {
        op.contains("color", ignoreCase = true) -> "color"
        op.contains("size", ignoreCase = true) || op.contains("big", ignoreCase = true) -> "size"
        else -> op
    }

    // ---------- Painted pairs ----------

    private var pairs: List<PairLevel>? = null

    fun pairs(context: Context): List<PairLevel> {
        pairs?.let { return it }
        val list = try {
            val json = context.assets.open("levels/levels.json").bufferedReader().use { it.readText() }
            val arr = JSONArray(json)
            List(arr.length()) { i ->
                val p = arr.getJSONObject(i)
                val k = 400.0 / p.getInt("w")
                val ds = p.getJSONArray("diffs")
                val ages = p.optJSONArray("ages")
                PairLevel(
                    p.getString("id"), p.getString("name"), p.getInt("w"), p.getInt("h"),
                    p.getString("a"), p.getString("b"),
                    if (ages == null) emptyList() else List(ages.length()) { ages.getString(it) },
                    List(ds.length()) {
                        val d = ds.getJSONObject(it)
                        Diff(d.getDouble("x") * k, d.getDouble("y") * k, d.getDouble("r") * k, d.optString("op"), null, d.optString("text").ifEmpty { null })
                    },
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
        pairs = list
        return list
    }

    fun pairFits(p: PairLevel, age: Age) = if (age.young) p.easy else p.hard

    fun buildPair(p: PairLevel) = Level(emptyList(), emptyList(), emptyList(), p.diffs, p)

    // ---------- Generated levels ----------

    /** A new picture: figures scattered over [world] for [age], then some of them changed on one side. */
    fun build(world: World, age: Age, seed: Int): Level {
        val r = seededRandom(seed.toLong() * 7919 + age.key.length * 131 + world.key.length)
        fun <T> pick(a: List<T>): T = a[floor(r() * a.size).toInt()]
        val objs = ArrayList<Obj>()
        val cnt = HashMap<String, Int>()
        var tries = 0
        while (objs.size < age.count && tries < 5000) {
            tries++
            val t = pick(world.types)
            val ty = Figures[t]
            if (ty.max > 0 && (cnt[t] ?: 0) >= ty.max) continue
            val s = (age.scale.start + r() * (age.scale.endInclusive - age.scale.start)) * (if (tries > 2500) 0.75 else 1.0)
            val rad = 22 * s
            val z = world.zone(ty.zone)
            val lo = max(z.first.toDouble(), rad + 2)
            val hi = min(z.last.toDouble(), 300 - rad - 2)
            val x = rad + 4 + r() * (400 - 2 * rad - 8)
            val y = if (lo < hi) lo + r() * (hi - lo) else (lo + hi) / 2
            if (objs.any { hypot(it.x - x, it.y - y) < (it.radius + rad) * 0.9 }) continue
            val h = pick(ty.hues.toList()) + r() * 14 - 7
            val f = ty.mirrorable && r() < 0.5
            val d = ty.details.first + floor(r() * (ty.details.last - ty.details.first + 1)).toInt()
            objs.add(Obj(t, x, y, s, rad, h, ty.sat, ty.light, f, 0.0, d))
            cnt[t] = (cnt[t] ?: 0) + 1
        }
        val idx = objs.indices.toMutableList()
        for (i in idx.size - 1 downTo 1) {
            val j = floor(r() * (i + 1)).toInt()
            val tmp = idx[i]; idx[i] = idx[j]; idx[j] = tmp
        }
        val left = objs.map { it.copy() }
        val right = objs.map { it.copy() }
        val diffs = ArrayList<Diff>()
        for (i in idx) {
            if (diffs.size >= age.n) break
            val o = objs[i]
            val ty = Figures[o.t]
            val ops = age.ops.filter {
                when (it) {
                    "flip" -> ty.mirrorable
                    "detail" -> ty.details.last > ty.details.first
                    "size" -> o.radius >= 20
                    else -> true
                }
            }
            val op = pick(ops)
            val m = (if (r() < 0.5) left else right)[i]
            applyOp(m, o, op, r)
            diffs.add(Diff(o.x, o.y, max(o.radius * 1.1, age.minR), op, o.t))
        }
        return Level(objs, left, right, diffs)
    }

    fun applyOp(m: Obj, o: Obj, op: String, r: () -> Double) {
        val ty = Figures[o.t]
        when (op) {
            "remove" -> m.hide = true
            "color" -> {
                m.h = o.h + 120 + r() * 120; m.sa = max(o.sa, 70.0); m.l = min(max(o.l, 45.0), 62.0)
            }
            "colorSubtle" -> if (o.sa < 45 || o.l > 85) m.l = o.l - 18 else m.h = o.h + (if (r() < 0.5) -1 else 1) * (32 + r() * 14)
            "flip" -> m.f = !o.f
            "size" -> m.s = o.s * (if (r() < 0.5) 1.55 else 0.6)
            "big" -> m.s = o.s * 1.4
            "sizeSubtle" -> m.s = o.s * (if (r() < 0.5) 1.25 else 0.78)
            "rotate" -> m.r = (if (r() < 0.5) -1 else 1) * (25 + r() * 15)
            "detail" -> {
                var d: Int
                do d = ty.details.first + floor(r() * (ty.details.last - ty.details.first + 1)).toInt() while (d == o.d)
                m.d = d
            }
        }
    }

    /** What changed, in a sentence for Fips. */
    fun describe(d: Diff): String {
        if (d.text != null) return d.text
        val ty = Figures[d.t ?: return ""]
        val n = ty.de.cap()
        return when (d.op) {
            "remove" -> "$n fehlt auf einem Bild."
            "color", "colorSubtle" -> "$n hat eine andere Farbe."
            "flip" -> if (ty.animal) "$n schaut in die andere Richtung." else "$n ist gespiegelt."
            "size", "sizeSubtle", "big" -> "$n ist auf einem Bild grösser."
            "rotate" -> "$n ist gedreht."
            "detail" -> ty.detailText
            else -> ""
        }
    }
}
