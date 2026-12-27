package vn.dichmanhinh

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import vn.dichmanhinh.ScreenTracker.Action.*

class LogicTest {
    @Test fun detectsLanguages() {
        assertEquals("ja", Script.languageOf("何をしている", "zh"))
        assertEquals("zh", Script.languageOf("你在做什么", "zh"))
        assertEquals("ko", Script.languageOf("뭐 하는 거야", "ja"))
        assertEquals("en", Script.languageOf("What are you doing", "ja"))
        assertEquals("vi", Script.languageOf("Bạn đang làm gì", "ja"))
        assertNull(Script.languageOf("12:30 ...", "ja"))
    }

    @Test fun joinsLines() {
        assertEquals("What are you doing? I am here", Script.join(listOf("WHAT ARE", "YOU DO-", "ING? I AM HERE"), "en"))
        assertEquals("何をしている", Script.join(listOf("何を", "して いる"), "ja"))
        assertEquals("NASA launched it", Script.join(listOf("NASA launched it"), "en"))
    }

    @Test fun verticalColumnsReadRightToLeft() {
        val g = Grouper.group(listOf(
            OcrLine("している", Box(100, 100, 130, 250)),
            OcrLine("何を", Box(140, 100, 170, 220))))
        assertEquals(1, g.size)
        assertEquals(listOf("何を", "している"), g[0].lines)
        assertEquals(Box(100, 100, 170, 250), g[0].box)
    }

    @Test fun separateBubblesStaySeparate() {
        val g = Grouper.group(listOf(
            OcrLine("HELLO", Box(0, 0, 200, 30)), OcrLine("THERE", Box(10, 35, 190, 65)),
            OcrLine("OTHER", Box(400, 0, 600, 30)), OcrLine("BELOW", Box(0, 200, 200, 230))))
        assertEquals(3, g.size)
    }

    private fun frame(v: Int) = IntArray(100) { v }

    @Test fun translatesOnlyAfterScrollStops() {
        val t = ScreenTracker()
        assertEquals(WAIT, t.onFrame(frame(0), 0))
        assertEquals(TRANSLATE, t.onFrame(frame(0), 350))
        assertEquals(KEEP, t.onFrame(frame(0), 900))
        assertEquals(HIDE, t.onFrame(frame(100), 1500))
        assertEquals(WAIT, t.onFrame(frame(200), 1850))
        assertEquals(TRANSLATE, t.onFrame(frame(200), 2200))
        assertEquals(KEEP, t.onFrame(frame(200), 2800))
    }

    @Test fun animatedAdDoesNotBlockTranslation() {
        val t = ScreenTracker()
        fun ad(i: Int) = IntArray(100) { if (it < 10) (i % 2) * 200 else 50 }
        val actions = (0..20).map { t.onFrame(ad(it), it * 350L) }
        assertEquals(1, actions.count { it == TRANSLATE })
        assertEquals(KEEP, actions.last())
    }

    private fun line(text: String, top: Int, conf: Float = 0.9f) = ScoredLine(OcrLine(text, Box(0, top, 300, top + 40)), conf)

    @Test fun mixedKoreanAndChineseScreen() {
        val (han, lines) = LineFusion.fuse(
            ja = listOf(line("오二入", 0, 0.4f), line("我們明天早上出発", 200)),
            ko = listOf(line("오늘은 날씨가 좋아요", 0), line("0101", 200, 0.4f)),
            zh = listOf(line("号己", 0, 0.4f), line("我们明天早上出发", 200)))
        assertEquals("zh", han)
        assertEquals(listOf("오늘은 날씨가 좋아요", "我们明天早上出发"), lines.map { it.text })
    }

    @Test fun japaneseScreenKeepsKanjiOnlyLinesJapanese() {
        val (han, lines) = LineFusion.fuse(
            ja = listOf(line("今日はとても寒い", 0), line("危険", 200)),
            ko = listOf(line("스", 0, 0.4f)),
            zh = listOf(line("今日寒", 0), line("危险", 200)))
        assertEquals("ja", han)
        assertEquals(listOf("今日はとても寒い", "危険"), lines.map { it.text })
    }
}
