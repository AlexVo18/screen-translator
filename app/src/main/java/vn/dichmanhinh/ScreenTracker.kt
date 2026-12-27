package vn.dichmanhinh

import kotlin.math.abs

/** So các khung hình thu nhỏ để biết lúc nào đang cuộn, lúc nào đã dừng và cần dịch lại. */
class ScreenTracker {
    enum class Action { WAIT, HIDE, TRANSLATE, KEEP }

    private var prev: IntArray? = null
    private var shown: IntArray? = null
    private var noisy: BooleanArray? = null      // vùng luôn động (quảng cáo, video nhỏ)
    private var candidate: BooleanArray? = null
    private var movingSince = -1L

    fun reset() { prev = null; shown = null; noisy = null; candidate = null; movingSince = -1 }

    fun onFrame(sig: IntArray, now: Long): Action {
        val before = prev
        prev = sig
        if (before == null || before.size != sig.size) {
            shown = null; noisy = null; candidate = null; movingSince = now
            return Action.WAIT
        }
        if (changed(before, sig)) {
            if (movingSince < 0) movingSince = now
            val c = candidate ?: BooleanArray(sig.size).also { candidate = it }
            for (i in sig.indices) if (differs(before[i], sig[i])) c[i] = true
            if (now - movingSince >= MAX_WAIT_MS) {
                // Mãi không đứng yên: coi vùng động nhỏ là nhiễu rồi vẫn dịch.
                if (c.count { it } < sig.size / 2) {
                    val n = noisy ?: BooleanArray(sig.size).also { noisy = it }
                    for (i in c.indices) if (c[i]) n[i] = true
                }
                candidate = null; movingSince = -1; shown = sig
                return Action.TRANSLATE
            }
            if (shown != null) { shown = null; return Action.HIDE }
            return Action.WAIT
        }
        movingSince = -1; candidate = null
        val s = shown
        if (s == null || changed(s, sig)) { shown = sig; return Action.TRANSLATE }
        return Action.KEEP
    }

    private fun differs(a: Int, b: Int) = abs(a - b) > 24
    private fun changed(a: IntArray, b: IntArray): Boolean {
        var n = 0
        for (i in a.indices) if (noisy?.get(i) != true && differs(a[i], b[i])) n++
        return n > a.size * 0.02
    }

    companion object { const val MAX_WAIT_MS = 2500L }
}
