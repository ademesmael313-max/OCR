package com.amharic.ocr.ocr

import com.amharic.ocr.model.OcrLineElement
import com.amharic.ocr.model.OcrWordElement

/**
 * Normalizes recognized Ge'ez / Amharic text while preserving English mixed segments, numbers,
 * and traditional Ethiopian punctuation:
 * - `፡` (U+1361 ETHIOPIC WORDSPACE)
 * - `።` (U+1362 ETHIOPIC FULL STOP / Arat Netib)
 * - `፣` (U+1363 ETHIOPIC COMMA / Netela Serez)
 * - `፤` (U+1364 ETHIOPIC SEMICOLON / Dirib Serez)
 * - `፥` (U+1365 ETHIOPIC COLON)
 * - `፦` (U+1366 ETHIOPIC PREFACE COLON)
 * - `፧` (U+1367 ETHIOPIC QUESTION MARK)
 * - `፨` (U+1368 ETHIOPIC PARAGRAPH SEPARATOR)
 */
object EthiopicTextNormalizer {

    fun containsEthiopicScript(text: String): Boolean =
        text.any { ch -> isEthiopicChar(ch) }

    fun containsLatinScript(text: String): Boolean =
        text.any { ch -> ch in 'A'..'Z' || ch in 'a'..'z' }

    fun isEthiopicChar(ch: Char): Boolean {
        val code = ch.code
        return (code in 0x1200..0x137F) || // Ethiopic main block (fidels, punctuation, numerals)
            (code in 0x1380..0x139F) ||    // Ethiopic Supplement
            (code in 0x2D80..0x2DDF) ||    // Ethiopic Extended
            (code in 0xAB00..0xAB2F)       // Ethiopic Extended-A
    }

    /**
     * Cleans common OCR confusions in mixed Amharic/English scans:
     * - Converts ASCII `: ` or `::` immediately following an Ethiopic fidel into `፡` or `።`.
     * - Converts `:-` immediately following an Ethiopic fidel into `፦` (Preface Colon).
     * - Collapses stray multi-spaces while keeping line breaks intact.
     */
    fun normalizeRecognizedText(raw: String): String {
        if (raw.isBlank()) return ""

        var cleaned = raw
            .replace("\r\n", "\n")
            .replace('\u00A0', ' ')

        // Replace "::" after Ethiopic characters with Arat Netib (።)
        cleaned = Regex("([\\u1200-\\u137F])\\s*::").replace(cleaned) { match ->
            "${match.groupValues[1]}።"
        }

        // Replace ":-" or "፦-" after Ethiopic characters with Ethiopic Preface Colon (፦)
        cleaned = Regex("([\\u1200-\\u137F])\\s*:-").replace(cleaned) { match ->
            "${match.groupValues[1]}፦"
        }

        // Ensure a clean space follows major Ethiopic sentence/clause punctuation when run together
        cleaned = Regex("([።፣፤፥፦])([\\u1200-\\u135A])").replace(cleaned) { match ->
            "${match.groupValues[1]} ${match.groupValues[2]}"
        }

        // Collapse excessive horizontal spaces on each line
        return cleaned.lines().joinToString("\n") { line ->
            line.replace(Regex("[ \\t]{2,}"), " ").trim()
        }.trim()
    }

    fun normalizeWord(raw: String): String {
        return normalizeRecognizedText(raw)
    }

    fun buildParagraphFromLines(lines: List<OcrLineElement>): String {
        if (lines.isEmpty()) return ""
        val sb = StringBuilder()
        for (i in lines.indices) {
            val lineText = normalizeRecognizedText(lines[i].text)
            if (lineText.isEmpty()) continue
            if (sb.isNotEmpty()) {
                val prevChar = sb.last()
                // Hyphenated Latin word wrap vs normal space join
                if (prevChar == '-' && containsLatinScript(lineText)) {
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
