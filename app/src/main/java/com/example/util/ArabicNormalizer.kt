package com.example.util

object ArabicNormalizer {
    private val tashkeelRegex = Regex("[\u0610-\u061A\u064B-\u065F\u0670\u06D6-\u06ED\u0640]")

    fun stripDiacritics(input: String): String {
        return input
            .replace(tashkeelRegex, "")
            .replace('أ', 'ا')
            .replace('إ', 'ا')
            .replace('آ', 'ا')
            .replace('ٱ', 'ا')
            .replace('ى', 'ي')
            .replace('ة', 'ه')
            .trim()
    }

    fun toArabicDigits(number: Int): String {
        val arabicDigits = charArrayOf('٠', '١', '٢', '٣', '٤', '٥', '٦', '٧', '٨', '٩')
        return number.toString().map { ch ->
            if (ch in '0'..'9') arabicDigits[ch - '0'] else ch
        }.joinToString("")
    }

    /**
     * Converts standard Unicode Quran Uthmani marks (Tanzil / alquran.cloud) to the codepoints
     * expected by KFGQPC UthmanicHafs1Ver18.ttf:
     * - U+0652 (standard Sukun) -> U+06E1 (Madani Mushaf head-of-khah Sukun)
     * - U+06DF (small high rounded zero) -> U+0652 (in Ver18, U+06DF is a large sunburst glyph)
     * - U+06E3 (small low seen) -> U+06DC (in Ver18, U+06E3 is a large sunburst glyph)
     * - U+06EB (empty centre high stop) -> U+06EC (in Ver18, U+06EB is a large sunburst glyph)
     * - U+FEFF (BOM) -> removed
     */
    fun formatForUthmanicHafsFont(text: String): String {
        if (text.isEmpty()) return text
        var needsTransform = false
        for (i in 0 until text.length) {
            when (text[i]) {
                '\u0652', '\u06DF', '\u06E3', '\u06EB', '\uFEFF' -> {
                    needsTransform = true
                    break
                }
            }
        }
        if (!needsTransform) return text
        return buildString(text.length) {
            for (i in 0 until text.length) {
                when (val ch = text[i]) {
                    '\u0652' -> append('\u06E1')
                    '\u06DF' -> append('\u0652')
                    '\u06E3' -> append('\u06DC')
                    '\u06EB' -> append('\u06EC')
                    '\uFEFF' -> Unit
                    else -> append(ch)
                }
            }
        }
    }
}
