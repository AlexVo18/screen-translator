package vn.dichmanhinh

import android.util.LruCache
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.Translator
import com.google.mlkit.nl.translate.TranslatorOptions

/** Gọi từ luồng nền. Ném lỗi nếu gói ngôn ngữ chưa tải. */
class TextTranslator {
    private val clients = HashMap<String, Translator>()
    private val cache = LruCache<String, String>(1000)

    fun translate(text: String, from: String, to: String): String {
        val pair = "$from>$to"
        val key = "$pair|$text"
        cache.get(key)?.let { return it }
        val client = clients.getOrPut(pair) {
            Translation.getClient(TranslatorOptions.Builder().setSourceLanguage(from).setTargetLanguage(to).build())
        }
        return Tasks.await(client.translate(text)).also { cache.put(key, it) }
    }

    fun close() { clients.values.forEach { it.close() }; clients.clear() }
}
