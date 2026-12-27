package vn.dichmanhinh

/** Nhận biết hệ chữ và chuẩn hoá văn bản OCR. Không phụ thuộc Android để test được. */
object Script {
    fun isKana(c: Char) = c in '\u3041'..'\u30FF' && c != '\u30FB' || c in '\uFF66'..'\uFF9D'
    fun isHan(c: Char) = c in '\u4E00'..'\u9FFF' || c in '\u3400'..'\u4DBF'
    fun isHangul(c: Char) = c in '\uAC00'..'\uD7A3' || c in '\u3131'..'\u318E'
    fun isLatin(c: Char) = c.isLetter() && c < '\u0250' || c in '\u1E00'..'\u1EFF'

    private const val VIETNAMESE = "ăđơưĂĐƠƯ"
    fun looksVietnamese(s: String) = s.any { it in VIETNAMESE || it in '\u1EA0'..'\u1EF9' }

    /** Mã ngôn ngữ của một đoạn; [hanDefault] quyết định đoạn chỉ có chữ Hán là "ja" hay "zh". */
    fun languageOf(s: String, hanDefault: String): String? {
        val kana = s.count(::isKana)
        val han = s.count(::isHan)
        val hangul = s.count(::isHangul)
        val latin = s.count(::isLatin)
        // Một chữ Hán/kana mang nhiều thông tin hơn một chữ cái Latin.
        val cjk = kana + han + hangul
        return when {
            cjk == 0 && latin < 2 -> null
            cjk * 3 < latin -> if (looksVietnamese(s)) "vi" else "en"
            hangul >= kana + han -> "ko"
            kana > 0 -> "ja"
            else -> hanDefault
        }
    }

    /** Ghép các dòng OCR thành một câu. */
    fun join(lines: List<String>, lang: String): String {
        val spaced = lang != "ja" && lang != "zh"
        val sb = StringBuilder()
        for (raw in lines) {
            val line = raw.trim()
            if (line.isEmpty()) continue
            if (sb.isNotEmpty() && spaced) {
                if (sb.last() == '-' && sb.length > 1 && sb[sb.length - 2].isLetter()) sb.setLength(sb.length - 1)
                else sb.append(' ')
            }
            sb.append(if (spaced) line else line.replace(" ", ""))
        }
        return if (lang == "en") fixCaps(sb.toString()) else sb.toString()
    }

    /** Manga tiếng Anh viết HOA toàn bộ, máy dịch hiểu kém; đưa về kiểu câu thường. */
    fun fixCaps(s: String): String {
        val letters = s.filter(Char::isLetter)
        if (letters.length < 4 || letters.count(Char::isUpperCase) < letters.length * 0.8) return s
        val out = StringBuilder()
        var start = true
        for (c in s.lowercase()) {
            if (start && c.isLetter()) { out.append(c.uppercaseChar()); start = false } else out.append(c)
            if (c == '.' || c == '!' || c == '?') start = true
        }
        return out.replace(Regex("\\bi\\b"), "I")
    }
}
