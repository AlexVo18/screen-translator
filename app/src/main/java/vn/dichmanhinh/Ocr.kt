package vn.dichmanhinh

import android.graphics.Bitmap
import com.google.android.gms.tasks.Task
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions
import com.google.mlkit.vision.text.japanese.JapaneseTextRecognizerOptions
import com.google.mlkit.vision.text.korean.KoreanTextRecognizerOptions
import com.google.mlkit.vision.text.latin.TextRecognizerOptions

/** Gọi từ luồng nền. */
class Ocr {
    private val recognizers = HashMap<String, TextRecognizer>()

    /** Trả về cách hiểu đoạn chỉ có chữ Hán ("ja"/"zh") và các dòng chữ. */
    fun read(bitmap: Bitmap, source: String): Pair<String, List<OcrLine>> {
        val image = InputImage.fromBitmap(bitmap, 0)
        if (source != Prefs.AUTO)
            return (if (source == "zh") "zh" else "ja") to lines(start(image, source)).map { it.line }
        val ja = start(image, "ja"); val ko = start(image, "ko"); val zh = start(image, "zh")
        return LineFusion.fuse(lines(ja), lines(ko), lines(zh))
    }

    private fun start(image: InputImage, lang: String): Task<Text> = recognizers.getOrPut(lang) {
        TextRecognition.getClient(when (lang) {
            "ja" -> JapaneseTextRecognizerOptions.Builder().build()
            "ko" -> KoreanTextRecognizerOptions.Builder().build()
            "zh" -> ChineseTextRecognizerOptions.Builder().build()
            else -> TextRecognizerOptions.DEFAULT_OPTIONS
        })
    }.process(image)

    private fun lines(task: Task<Text>): List<ScoredLine> =
        Tasks.await(task).textBlocks.flatMap { it.lines }.mapNotNull { l ->
            val b = l.boundingBox ?: return@mapNotNull null
            ScoredLine(OcrLine(l.text, Box(b.left, b.top, b.right, b.bottom)), l.confidence)
        }.filter { it.confidence > 0.3f }

    fun close() { recognizers.values.forEach { it.close() }; recognizers.clear() }
}
