package vn.dichmanhinh

import kotlin.math.max
import kotlin.math.min

data class Box(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val width get() = right - left
    val height get() = bottom - top
    fun union(o: Box) = Box(min(left, o.left), min(top, o.top), max(right, o.right), max(bottom, o.bottom))
}

data class OcrLine(val text: String, val box: Box) {
    val vertical get() = text.count { !it.isWhitespace() } >= 2 && box.height > box.width * 1.5
}

data class Paragraph(val lines: List<String>, val box: Box, val vertical: Boolean, val lineSize: Int)

/** Gom các dòng gần nhau thành một khung thoại, kể cả chữ dọc (đọc từ phải sang trái). */
object Grouper {
    fun group(lines: List<OcrLine>): List<Paragraph> {
        val parent = IntArray(lines.size) { it }
        fun find(i: Int): Int { var x = i; while (parent[x] != x) x = parent[x]; return x }
        for (i in lines.indices) for (j in i + 1 until lines.size)
            if (near(lines[i], lines[j])) parent[find(j)] = find(i)
        return lines.indices.groupBy(::find).values.map { ids ->
            val g = ids.map(lines::get)
            val vertical = g[0].vertical
            val sorted = if (vertical) g.sortedByDescending { it.box.right } else g.sortedBy { it.box.top }
            Paragraph(sorted.map { it.text }, g.map { it.box }.reduce(Box::union), vertical,
                g.minOf { min(it.box.width, it.box.height) })
        }
    }

    private fun near(a: OcrLine, b: OcrLine): Boolean {
        if (a.vertical != b.vertical) return false
        val p = a.box; val q = b.box
        return if (a.vertical) similar(p.width, q.width) &&
            max(p.left, q.left) - min(p.right, q.right) < 0.9 * min(p.width, q.width) &&
            overlap(p.top, p.bottom, q.top, q.bottom) > 0.5
        else similar(p.height, q.height) &&
            max(p.top, q.top) - min(p.bottom, q.bottom) < 0.7 * min(p.height, q.height) &&
            overlap(p.left, p.right, q.left, q.right) > 0.5
    }

    private fun similar(a: Int, b: Int) = max(a, b) <= 1.6 * max(1, min(a, b))

    /** Phần chồng nhau so với đoạn ngắn hơn. */
    private fun overlap(a1: Int, a2: Int, b1: Int, b2: Int) =
        (min(a2, b2) - max(a1, b1)).toDouble() / max(1, min(a2 - a1, b2 - b1))
}
