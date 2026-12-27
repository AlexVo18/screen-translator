package vn.dichmanhinh

import android.content.Context
import com.google.mlkit.nl.translate.TranslateLanguage

class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    var source: String
        get() = sp.getString("source", AUTO)!!
        set(v) = sp.edit().putString("source", v).apply()
    var target: String
        get() = sp.getString("target", TranslateLanguage.VIETNAMESE)!!
        set(v) = sp.edit().putString("target", v).apply()

    /** Các gói cần có để dịch với lựa chọn hiện tại (tiếng Anh có sẵn). */
    fun neededModels(): Set<String> =
        ((if (source == AUTO) SOURCES else listOf(source)) + target).toSet() - TranslateLanguage.ENGLISH

    companion object {
        const val AUTO = "auto"
        val SOURCES = listOf("ja", "en", "ko", "zh")
    }
}
