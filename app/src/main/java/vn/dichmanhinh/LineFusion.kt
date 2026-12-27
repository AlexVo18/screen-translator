package vn.dichmanhinh

import kotlin.math.max
import kotlin.math.min

data class ScoredLine(val line: OcrLine, val confidence: Float)

/** Chọn, cho từng dòng, bộ nhận diện đọc đúng nhất. Nhờ vậy một màn hình có thể trộn nhiều ngôn ngữ. */
object LineFusion {
    /** Trả về cách hiểu đoạn chỉ có chữ Hán ("ja"/"zh") và các dòng đã chọn. */
    fun fuse(ja: List<ScoredLine>, ko: List<ScoredLine>, zh: List<ScoredLine>): Pair<String, List<OcrLine>> {
        val korean = ko.filter { k ->
            val s = weigh(k, Script::isHangul)
            s >= 1 && s > rival(k, ja) && s > rival(k, zh)
        }
        val restJa = ja.filter { l -> korean.none { covers(it, l) } }
        val restZh = zh.filter { l -> korean.none { covers(it, l) } }
        val kana = restJa.sumOf { weigh(it, Script::isKana) }
        val han = restJa.sumOf { weigh(it, Script::isHan) }
        val japanese = kana > 0.15 * (kana + han) && kana >= 2
        return (if (japanese) "ja" else "zh") to (korean + if (japanese) restJa else restZh).map { it.line }
    }

    private fun weigh(l: ScoredLine, test: (Char) -> Boolean) = l.confidence.toDouble() * l.line.text.count(test)

    /** Điểm của các dòng khác nằm trong cùng chỗ; chữ Latin tính nhẹ hơn vì mỗi chữ mang ít nghĩa hơn. */
    private fun rival(k: ScoredLine, others: List<ScoredLine>) = others.filter { covers(k, it) }.sumOf { o ->
        weigh(o) { Script.isKana(it) || Script.isHan(it) } + weigh(o, Script::isLatin) / 2.5
    }

    private fun covers(a: ScoredLine, b: ScoredLine): Boolean {
        val p = a.line.box; val q = b.line.box
        val w = min(p.right, q.right) - max(p.left, q.left)
        val h = min(p.bottom, q.bottom) - max(p.top, q.top)
        if (w <= 0 || h <= 0) return false
        return w.toLong() * h > 0.4 * min(p.width.toLong() * p.height, q.width.toLong() * q.height)
    }
}
