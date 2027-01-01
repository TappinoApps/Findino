package ch.findino.app

import android.content.Context
import android.graphics.Bitmap
import org.json.JSONArray
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/** A rectangle around a thing, in scene units (the pictures are 400 wide). */
class SeekBox(val x0: Double, val y0: Double, val x1: Double, val y1: Double) {
    val x get() = (x0 + x1) / 2
    val y get() = (y0 + y1) / 2

    /** Half the longer side: the radius of the circle around the thing. */
    val r get() = max(x1 - x0, y1 - y0) / 2

    /** How far a tap is from the rectangle; 0 inside. */
    fun distance(px: Double, py: Double) = hypot(max(0.0, max(x0 - px, px - x1)), max(0.0, max(y0 - py, py - y1)))
}

/** A thing Fips asks for («Wo ist die Ziege?») and every place in the picture where it is. */
class SeekThing(val question: String, val at: List<SeekBox>) {
    /** The place hit by a tap, or null. The edge is forgiving, so small things can be hit with a small child's finger. */
    fun hit(px: Double, py: Double): SeekBox? = at.minBy { it.distance(px, py) }.takeIf { it.distance(px, py) <= SLACK }

    private companion object {
        const val SLACK = 9.0
    }
}

class SeekPicture(val id: String, val name: String, val w: Int, val h: Int, val img: String, val things: List<SeekThing>) {
    /** Height in scene units. */
    val height get() = h * 400f / w
}

/** The pictures of the game «Fips sucht», from assets/levels/sucht.json. */
object Seek {
    /** How many things Fips asks for in one picture. */
    const val QUESTIONS = 5

    private var list: List<SeekPicture>? = null

    fun pictures(context: Context): List<SeekPicture> {
        list?.let { return it }
        val arr = JSONArray(context.assets.open("levels/sucht.json").bufferedReader().use { it.readText() })
        return List(arr.length()) { i ->
            val p = arr.getJSONObject(i)
            val k = 400.0 / p.getInt("w")
            val things = p.getJSONArray("things")
            SeekPicture(p.getString("id"), p.getString("name"), p.getInt("w"), p.getInt("h"), p.getString("img"), List(things.length()) { n ->
                val t = things.getJSONObject(n)
                val at = t.getJSONArray("at")
                SeekThing(t.getString("q"), List(at.length()) { b ->
                    at.getJSONArray(b).let { SeekBox(it.getDouble(0) * k, it.getDouble(1) * k, it.getDouble(2) * k, it.getDouble(3) * k) }
                })
            })
        }.also { list = it }
    }

    /** The first picture not finished yet, in the order of the file (easy ones first); all finished: any other than [not]. */
    fun next(context: Context, not: String? = null): SeekPicture {
        val all = pictures(context)
        return all.firstOrNull { it.id !in Store.sought && it.id != not } ?: all.filter { it.id != not }.random()
    }
}

/** The sticker of a picture of «Fips sucht» shows the first thing of its list, close up. */
private fun Context.seekSticker(p: SeekPicture): Bitmap? {
    val b = assetBitmap(p.img, 2) ?: return null
    val box = p.things[0].at[0]
    val k = b.width / 400.0
    val size = min((box.r * 2.3 * k).toInt(), min(b.width, b.height))
    val x = (box.x * k - size / 2.0).toInt().coerceIn(0, b.width - size)
    val y = (box.y * k - size / 2.0).toInt().coerceIn(0, b.height - size)
    return Bitmap.createBitmap(b, x, y, size, size).also { if (it !== b) b.recycle() }
}

/** Like [loadStickers], for the pictures of «Fips sucht». */
fun Context.loadSeekStickers(jobs: List<Pair<PictureSticker, SeekPicture>>) {
    if (jobs.isEmpty()) return
    Thread {
        for ((view, p) in jobs) {
            val b = seekSticker(p)
            view.post { view.setPicture(b) }
        }
    }.start()
}
