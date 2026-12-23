package ch.findino.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.Typeface
import android.view.View
import kotlin.math.max
import kotlin.math.min

/**
 * A round sticker of a painted picture: the picture cut out in a circle with a white rim, a golden rim for
 * story stickers. Without a picture (not solved yet) it shows a grey circle with a question mark.
 */
class PictureSticker(context: Context, private val gold: Boolean = false) : View(context) {
    private var bmp: Bitmap? = null
    var locked = true
        set(v) { field = v; invalidate() }
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val shaderMatrix = Matrix()

    fun setPicture(b: Bitmap?) {
        bmp = b
        locked = b == null
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        setMeasuredDimension(w, w)
    }

    override fun onDraw(canvas: Canvas) {
        val s = min(width, height).toFloat()
        val cx = width / 2f
        val cy = height / 2f
        val r = s / 2f - s * 0.04f
        val ring = s * 0.07f
        paint.shader = null
        paint.style = Paint.Style.FILL
        // Shadow, outline, rim
        paint.color = 0x33000000
        canvas.drawCircle(cx + s * 0.02f, cy + s * 0.03f, r, paint)
        paint.color = Look.line
        canvas.drawCircle(cx, cy, r, paint)
        paint.color = if (gold) Look.SUN else 0xFFFFFFFF.toInt()
        canvas.drawCircle(cx, cy, r - s * 0.025f, paint)
        val inner = r - s * 0.025f - ring
        val b = bmp
        if (locked || b == null) {
            paint.color = if (Look.dark) 0xFF3A3F5C.toInt() else 0xFFE6E0D0.toInt()
            canvas.drawCircle(cx, cy, inner, paint)
            paint.color = if (Look.dark) 0xFF8A90B0.toInt() else 0xFFA89F88.toInt()
            paint.textAlign = Paint.Align.CENTER
            paint.textSize = inner * 1.1f
            paint.typeface = Typeface.DEFAULT_BOLD
            canvas.drawText("?", cx, cy + inner * 0.38f, paint)
            return
        }
        // Centre crop of the picture into the circle.
        val sc = max(2 * inner / b.width, 2 * inner / b.height)
        shaderMatrix.reset()
        shaderMatrix.setScale(sc, sc)
        shaderMatrix.postTranslate(cx - b.width * sc / 2, cy - b.height * sc / 2)
        paint.shader = BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply { setLocalMatrix(shaderMatrix) }
        canvas.drawCircle(cx, cy, inner, paint)
        paint.shader = null
    }
}

/** Loads small copies of pictures one after the other in the background and hands each to its sticker. */
fun Context.loadStickers(jobs: List<Pair<PictureSticker, String>>) {
    if (jobs.isEmpty()) return
    Thread {
        for ((view, path) in jobs) {
            val b = assetBitmap(path, 8)
            view.post { view.setPicture(b) }
        }
    }.start()
}
