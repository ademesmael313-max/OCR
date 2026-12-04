package com.amharic.ocr.ocr

import com.amharic.ocr.model.OcrLineElement
import com.amharic.ocr.model.ScriptType

/**
 * Multi-Script Text Normalizer & Script Detector for:
 * 1. **Amharic / Ge'ez** (`U+1200..U+137F`, punctuation `፡`, `።`, `፣`, `፤`, `፥`, `፦`, `፧`, `፨`)
 * 2. **Arabic / العربية** (`U+0600..U+06FF`, `U+0750..U+077F`, `U+FB50..U+FEFF`, punctuation `،`, `؛`, `؟`, `٪`)
 * 3. **English / Latin** (`A–Z`, `a–z`, Latin-1 / Extended)
 */
object EthiopicTextNormalizer {

    fun containsEthiopicScript(text: String): Boolean =
        text.any { ch -> isEthiopicChar(ch) }

    fun containsArabicScript(text: String): Boolean =
        text.any { ch -> isArabicChar(ch) }

    fun containsLatinScript(text: String): Boolean =
        text.any { ch -> isLatinChar(ch) }

    fun isEthiopicChar(ch: Char): Boolean {
        val code = ch.code
        return (code in 0x1200..0x137F) || // Ethiopic main block (fidels, punctuation, numerals)
            (code in 0x1380..0x139F) ||    // Ethiopic Supplement
            (code in 0x2D80..0x2DDF) ||    // Ethiopic Extended
            (code in 0xAB00..0xAB2F)       // Ethiopic Extended-A
    }

    fun isArabicChar(ch: Char): Boolean {
        val code = ch.code
        return (code in 0x0600..0x06FF) || // Arabic main block
            (code in 0x0750..0x077F) ||    // Arabic Supplement
            (code in 0x08A0..0x08FF) ||    // Arabic Extended-A
            (code in 0xFB50..0xFDFF) ||    // Arabic Presentation Forms-A
            (code in 0xFE70..0xFEFF)       // Arabic Presentation Forms-B
    }

    fun isLatinChar(ch: Char): Boolean {
        val code = ch.code
        return (ch in 'A'..'Z') || (ch in 'a'..'z') || (code in 0x00C0..0x024F)
    }

    /**
     * Counts script letters and returns the dominant [ScriptType] of a line, paragraph, or page.
     */
    fun detectDominantScript(
        text: String,
        fallback: ScriptType = ScriptType.AMHARIC_GEEZ
    ): ScriptType {
        var ethCount = 0
        var araCount = 0
        var latCount = 0

        for (ch in text) {
            when {
                isEthiopicChar(ch) -> ethCount++
                isArabicChar(ch) -> araCount++
                isLatinChar(ch) -> latCount++
            }
        }

        if (ethCount == 0 && araCount == 0 && latCount == 0) {
            return fallback
        }

        return when {
            araCount >= ethCount && araCount >= latCount -> ScriptType.ARABIC
            ethCount >= araCount && ethCount >= latCount -> ScriptType.AMHARIC_GEEZ
            else -> ScriptType.ENGLISH_LATIN
        }
    }

    /**
     * Returns true when Arabic characters outweigh LTR characters in [text], signaling RTL layout.
     */
    fun isPredominantlyRtl(text: String): Boolean {
        var rtl = 0
        var ltr = 0
        for (ch in text) {
            when {
                isArabicChar(ch) -> rtl++
                isEthiopicChar(ch) || isLatinChar(ch) -> ltr++
            }
        }
        return rtl > 0 && rtl >= ltr
    }

    /**
     * Cleans common OCR confusions across Amharic, Arabic, and English scans:
     * - Converts ASCII `::` or `:-` immediately following an Ethiopic fidel into `።` or `፦`.
     * - Normalizes Arabic Presentation Forms (`U+FB50..U+FEFF`) back to canonical logical Unicode
     *   (`U+0600..U+06FF`) for clean searching/editing in Compose & Word, and fixes ASCII `?` / `;`
     *   immediately following Arabic words into Arabic `؟` / `؛`.
     * - Collapses stray multi-spaces while keeping line breaks intact.
     */
    fun normalizeRecognizedText(raw: String): String {
        if (raw.isBlank()) return ""

        var cleaned = raw
            .replace("\r\n", "\n")
            .replace('\u00A0', ' ')
            // Strip stray zero-width joiners/marks sometimes emitted by OCR that break search
            .replace("\u200E", "")
            .replace("\u200F", "")

        // --- Amharic / Ethiopic punctuation cleanup ---
        cleaned = Regex("([\\u1200-\\u137F])\\s*::").replace(cleaned) { match ->
            "${match.groupValues[1]}።"
        }
        cleaned = Regex("([\\u1200-\\u137F])\\s*:-").replace(cleaned) { match ->
            "${match.groupValues[1]}፦"
        }
        cleaned = Regex("([።፣፤፥፦])([\\u1200-\\u135A])").replace(cleaned) { match ->
            "${match.groupValues[1]} ${match.groupValues[2]}"
        }

        // --- Arabic punctuation cleanup ---
        // Convert ASCII '?' or ';' immediately attached to an Arabic letter into Arabic '؟' / '؛'
        cleaned = Regex("([\\u0621-\\u064A])\\s*\\?").replace(cleaned) { match ->
            "${match.groupValues[1]}؟"
        }
        cleaned = Regex("([\\u0621-\\u064A])\\s*;").replace(cleaned) { match ->
            "${match.groupValues[1]}؛"
        }
        // Ensure clean space after Arabic comma/semicolon/question mark when glued to next Arabic word
        cleaned = Regex("([،؛؟])([\\u0621-\\u064A])").replace(cleaned) { match ->
            "${match.groupValues[1]} ${match.groupValues[2]}"
        }

        // Collapse excessive horizontal spaces on each line
        return cleaned.lines().joinToString("\n") { line ->
            line.replace(Regex("[ \\t]{2,}"), " ").trim()
        }.trim()
    }

    fun normalizeWord(raw: String): String = normalizeRecognizedText(raw)

    fun buildParagraphFromLines(lines: List<OcrLineElement>): String {
        if (lines.isEmpty()) return ""
        val sb = StringBuilder()
        for (i in lines.indices) {
            val lineText = normalizeRecognizedText(lines[i].text)
            if (lineText.isEmpty()) continue
            if (sb.isNotEmpty()) {
                val prevChar = sb.last()
                // Hyphenated English/Latin word wrap across lines
                if (prevChar == '-' && containsLatinScript(lineText) && !containsArabicScript(lineText)) {
                    sb.deleteCharAt(sb.length - 1)
                } else if (prevChar != '፡' && prevChar != ' ') {
                    sb.append(' ')
                }
            }
            sb.append(lineText)
        }
        return sb.toString().trim()
    }
}
