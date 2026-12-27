package vn.dichmanhinh

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.view.View

/** Toạ độ [box] tính theo màn hình. */
data class Bubble(val box: Box, val text: String, val background: Int, val lineSize: Int)

class OverlayView(context: Context) : View(context) {
    private class Placed(val rect: RectF, val layout: StaticLayout, val background: Int)

    private val density = resources.displayMetrics.density
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val origin = IntArray(2)
    private var placed = emptyList<Placed>()

    fun show(bubbles: List<Bubble>) {
        val screen = resources.displayMetrics.widthPixels.toFloat()
        placed = bubbles.map { place(it, screen) }
        invalidate()
    }

    fun clear() { if (placed.isNotEmpty()) { placed = emptyList(); invalidate() } }

    private fun place(b: Bubble, screen: Float): Placed {
        // Khung OCR hay cắt sát nét chữ; nới theo cỡ chữ để chữ gốc không lòi ra.
        val pad = maxOf(3 * density, b.lineSize * 0.3f)
        var w = b.box.width + 2 * pad
        var h = b.box.height + 2 * pad
        // Khung chữ dọc thường hẹp, chữ Việt cần bề ngang.
        w = maxOf(w, minOf(h * 0.75f, 150 * density), 44 * density).coerceAtMost(screen)
        val dark = Color.luminance(b.background) < 0.4f
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = if (dark) Color.WHITE else Color.BLACK }
        val inner = (w - 2 * pad).toInt().coerceAtLeast(1)
        var size = minOf(b.box.height * 0.85f, 20 * density)
        val min = 11 * density
        var layout = build(b.text, paint, size, inner)
        while (size > min && (layout.height > h - 2 * pad || splitsWord(b.text, paint, inner))) {
            size = maxOf(min, size - density)
            layout = build(b.text, paint, size, inner)
        }
        h = maxOf(h, layout.height + 2 * pad)
        val cx = (b.box.left + b.box.right) / 2f
        val cy = (b.box.top + b.box.bottom) / 2f
        val left = (cx - w / 2).coerceIn(0f, screen - w)
        return Placed(RectF(left, cy - h / 2, left + w, cy + h / 2), layout, b.background)
    }

    private fun splitsWord(text: String, paint: TextPaint, width: Int) =
        text.split(' ').any { paint.measureText(it) > width }

    private fun build(text: String, paint: TextPaint, size: Float, width: Int): StaticLayout {
        paint.textSize = size
        return StaticLayout.Builder.obtain(text, 0, text.length, paint, width)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setIncludePad(false)
            .build()
    }

    override fun onDraw(canvas: Canvas) {
        getLocationOnScreen(origin)
        canvas.translate(-origin[0].toFloat(), -origin[1].toFloat())
        for (p in placed) {
            fill.color = p.background
            canvas.drawRoundRect(p.rect, 4 * density, 4 * density, fill)
        }
        for (p in placed) {
            canvas.save()
            canvas.translate(p.rect.centerX() - p.layout.width / 2f, p.rect.centerY() - p.layout.height / 2f)
            p.layout.draw(canvas)
            canvas.restore()
        }
    }
}
