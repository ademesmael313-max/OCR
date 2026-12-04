package com.amharic.ocr.ocr

/**
 * Pure Kotlin Unicode Arabic Contextual Glyph Shaper & BiDi Visual Reorderer for PDF Export.
 *
 * Why this is essential for Arabic PDF generation:
 * `PdfBox-Android` (`PDType0Font.showText`) maps Unicode codepoints 1-to-1 via the TrueType `cmap`
 * table without executing OpenType `GSUB` (`init`/`medi`/`fina`) shaping or Unicode BiDi reordering.
 * Without shaping, Arabic words in exported PDFs appear as disconnected isolated letters written
 * left-to-right!
 *
 * This engine:
 * 1. Resolves Lam-Alef mandatory ligatures (`لا`, `لأ`, `لإ`, `لآ`) in isolated and final forms.
 * 2. Computes contextual joining (`Isolated`, `Initial`, `Medial`, `Final`) across standard Arabic
 *    letters, skipping transparent harakat/tashkeel diacritics (`U+064B..U+065F`, `U+0670`) and
 *    handling kashida/tatweel (`ـ` `U+0640`) as a dual-joining connector.
 * 3. Reorders visual runs right-to-left for RTL paragraphs while keeping embedded English words,
 *    Latin citations, Western digits (`0-9`), and Arabic-Indic digits (`٠-٩`) in natural LTR order
 *    and mirroring paired brackets (`(` <-> `)`, `«` <-> `»`, `[` <-> `]`).
 */
object ArabicPdfBiDiShaper {

    private data class LetterForms(
        val isolated: Char,
        val finalForm: Char,
        val initial: Char? = null, // null => right-joining only (dal, dhal, ra, zay, waw, alef, etc.)
        val medial: Char? = null
    ) {
        val canJoinNext: Boolean get() = initial != null && medial != null
    }

    // Unicode Arabic Presentation Forms-B (U+FE70..U+FEFF) & Forms-A (Persian/Extended letters)
    private val ARABIC_FORMS: Map<Char, LetterForms> = mapOf(
        '\u0621' to LetterForms('\uFE80', '\uFE80'), // Hamza (non-joining)
        '\u0622' to LetterForms('\uFE81', '\uFE82'), // Alef with Madda
        '\u0623' to LetterForms('\uFE83', '\uFE84'), // Alef with Hamza above
        '\u0624' to LetterForms('\uFE85', '\uFE86'), // Waw with Hamza
        '\u0625' to LetterForms('\uFE87', '\uFE88'), // Alef with Hamza below
        '\u0626' to LetterForms('\uFE89', '\uFE8A', '\uFE8B', '\uFE8C'), // Yeh with Hamza
        '\u0627' to LetterForms('\uFE8D', '\uFE8E'), // Alef
        '\u0628' to LetterForms('\uFE8F', '\uFE90', '\uFE91', '\uFE92'), // Beh
        '\u0629' to LetterForms('\uFE93', '\uFE94'), // Teh Marbuta
        '\u062A' to LetterForms('\uFE95', '\uFE96', '\uFE97', '\uFE98'), // Teh
        '\u062B' to LetterForms('\uFE99', '\uFE9A', '\uFE9B', '\uFE9C'), // Theh
        '\u062C' to LetterForms('\uFE9D', '\uFE9E', '\uFE9F', '\uFEA0'), // Jeem
        '\u062D' to LetterForms('\uFEA1', '\uFEA2', '\uFEA3', '\uFEA4'), // Hah
        '\u062E' to LetterForms('\uFEA5', '\uFEA6', '\uFEA7', '\uFEA8'), // Khah
        '\u062F' to LetterForms('\uFEA9', '\uFEAA'), // Dal
        '\u0630' to LetterForms('\uFEAB', '\uFEAC'), // Thal
        '\u0631' to LetterForms('\uFEAD', '\uFEAE'), // Reh
        '\u0632' to LetterForms('\uFEAF', '\uFEB0'), // Zain
        '\u0633' to LetterForms('\uFEB1', '\uFEB2', '\uFEB3', '\uFEB4'), // Seen
        '\u0634' to LetterForms('\uFEB5', '\uFEB6', '\uFEB7', '\uFEB8'), // Sheen
        '\u0635' to LetterForms('\uFEB9', '\uFEBA', '\uFEBB', '\uFEBC'), // Sad
        '\u0636' to LetterForms('\uFEBD', '\uFEBE', '\uFEBF', '\uFEC0'), // Dad
        '\u0637' to LetterForms('\uFEC1', '\uFEC2', '\uFEC3', '\uFEC4'), // Tah
        '\u0638' to LetterForms('\uFEC5', '\uFEC6', '\uFEC7', '\uFEC8'), // Zah
        '\u0639' to LetterForms('\uFEC9', '\uFECA', '\uFECB', '\uFECC'), // Ain
        '\u063A' to LetterForms('\uFECD', '\uFECE', '\uFECF', '\uFED0'), // Ghain
        '\u0641' to LetterForms('\uFED1', '\uFED2', '\uFED3', '\uFED4'), // Feh
        '\u0642' to LetterForms('\uFED5', '\uFED6', '\uFED7', '\uFED8'), // Qaf
        '\u0643' to LetterForms('\uFED9', '\uFEDA', '\uFEDB', '\uFEDC'), // Kaf
        '\u0644' to LetterForms('\uFEDD', '\uFEDE', '\uFEDF', '\uFEE0'), // Lam
        '\u0645' to LetterForms('\uFEE1', '\uFEE2', '\uFEE3', '\uFEE4'), // Meem
        '\u0646' to LetterForms('\uFEE5', '\uFEE6', '\uFEE7', '\uFEE8'), // Noon
        '\u0647' to LetterForms('\uFEE9', '\uFEEA', '\uFEEB', '\uFEEC'), // Heh
        '\u0648' to LetterForms('\uFEED', '\uFEEE'), // Waw
        '\u0649' to LetterForms('\uFEEF', '\uFEF0'), // Alef Maksura
        '\u064A' to LetterForms('\uFEF1', '\uFEF2', '\uFEF3', '\uFEF4'), // Yeh
        // Extended Arabic letters occasionally seen in loanwords
        '\u067E' to LetterForms('\uFB56', '\uFB57', '\uFB58', '\uFB59'), // Peh
        '\u0686' to LetterForms('\uFB7A', '\uFB7B', '\uFB7C', '\uFB7D'), // Tcheh
        '\u0698' to LetterForms('\uFB8A', '\uFB8B'),                     // Jeh
        '\u06A4' to LetterForms('\uFB6A', '\uFB6B', '\uFB6C', '\uFB6D'), // Veh
        '\u06AF' to LetterForms('\uFB92', '\uFB93', '\uFB94', '\uFB95'), // Gaf
        '\u06CC' to LetterForms('\uFBFD', '\uFBFE', '\uFBFF', '\uFBFD')  // Farsi Yeh
    )

    private val LAM_ALEF_LIGATURES: Map<Char, Pair<Char, Char>> = mapOf(
        '\u0622' to ('\uFEF5' to '\uFEF6'), // Lam + Alef Madda (Isolated, Final)
        '\u0623' to ('\uFEF7' to '\uFEF8'), // Lam + Alef Hamza Above
        '\u0625' to ('\uFEF9' to '\uFEFA'), // Lam + Alef Hamza Below
        '\u0627' to ('\uFEFB' to '\uFEFC')  // Lam + Alef
    )

    private fun isTransparentDiacritic(ch: Char): Boolean {
        val c = ch.code
        return (c in 0x064B..0x065F) || c == 0x0670 || (c in 0x06D6..0x06ED)
    }

    private fun canPrevConnectToCurrent(prev: Char?): Boolean {
        if (prev == null) return false
        if (prev == '\u0640') return true // Tatweel
        val forms = ARABIC_FORMS[prev] ?: return false
        return forms.canJoinNext
    }

    private fun canCurrentConnectToNext(next: Char?): Boolean {
        if (next == null) return false
        if (next == '\u0640') return true // Tatweel
        if (next == '\u0621') return false // Standalone Hamza never joins
        return ARABIC_FORMS.containsKey(next)
    }

    /**
     * Shapes logical Arabic characters into Presentation Forms-B glyphs while staying in logical order.
     */
    fun shapeLogicalArabic(logicalText: String): String {
        if (logicalText.isEmpty() || !EthiopicTextNormalizer.containsArabicScript(logicalText)) {
            return logicalText
        }

        val chars = logicalText.toCharArray()
        val out = StringBuilder(chars.size)

        fun findPrevNonDiacritic(fromIdx: Int): Char? {
            var k = fromIdx - 1
            while (k >= 0) {
                if (!isTransparentDiacritic(chars[k])) return chars[k]
                k--
            }
            return null
        }

        fun findNextNonDiacriticIndex(fromIdx: Int): Int {
            var k = fromIdx + 1
            while (k < chars.size) {
                if (!isTransparentDiacritic(chars[k])) return k
                k++
            }
            return -1
        }

        var i = 0
        while (i < chars.size) {
            val ch = chars[i]

            if (isTransparentDiacritic(ch)) {
                // Keep diacritics only if needed; for PDF Type0 without GPOS mark positioning,
                // skipping zero-width harakat prevents spacing glitches in PdfBox showText
                i++
                continue
            }

            // Check mandatory Lam + Alef ligature
            if (ch == '\u0644') {
                val nextBaseIdx = findNextNonDiacriticIndex(i)
                if (nextBaseIdx >= 0) {
                    val nextBase = chars[nextBaseIdx]
                    val lig = LAM_ALEF_LIGATURES[nextBase]
                    if (lig != null) {
                        val prevBase = findPrevNonDiacritic(i)
                        val joinPrev = canPrevConnectToCurrent(prevBase)
                        out.append(if (joinPrev) lig.second else lig.first)
                        i = nextBaseIdx + 1
                        continue
                    }
                }
            }

            val forms = ARABIC_FORMS[ch]
            if (forms == null || ch == '\u0621') {
                out.append(ch)
                i++
                continue
            }

            val prevBase = findPrevNonDiacritic(i)
            val nextBaseIdx = findNextNonDiacriticIndex(i)
            val nextBase = if (nextBaseIdx >= 0) chars[nextBaseIdx] else null

            val joinPrev = canPrevConnectToCurrent(prevBase)
            val joinNext = forms.canJoinNext && canCurrentConnectToNext(nextBase)

            val shaped = when {
                joinPrev && joinNext -> forms.medial ?: forms.finalForm
                joinPrev && !joinNext -> forms.finalForm
                !joinPrev && joinNext -> forms.initial ?: forms.isolated
                else -> forms.isolated
            }
            out.append(shaped)
            i++
        }

        return out.toString()
    }

    /**
     * Converts a single wrapped line into visual left-to-right drawing order for `PdfBox` `showText`.
     * - If [baseRtl] is true (Arabic line), tokens flow right-to-left, shaped Arabic words are
     *   reversed to visual order, paired brackets are mirrored, and embedded Latin/Amharic/digits
     *   remain left-to-right!
     * - If [baseRtl] is false (Amharic or English line) and contains an inline Arabic phrase, only
     *   the inline Arabic runs are shaped and reversed in place.
     */
    fun shapeAndOrderLineForPdf(logicalLine: String, baseRtl: Boolean): String {
        if (logicalLine.isEmpty()) return logicalLine
        if (!EthiopicTextNormalizer.containsArabicScript(logicalLine) && !baseRtl) {
            return logicalLine
        }

        val shaped = shapeLogicalArabic(logicalLine)
        val runs = tokenizeBiDiRuns(shaped)

        return if (baseRtl) {
            // In an RTL base line, reverse the sequence of runs and reverse RTL runs internally
            runs.asReversed().joinToString("") { run ->
                if (run.type == RunType.RTL) {
                    reverseWithMirroredBrackets(run.text)
                } else if (run.type == RunType.NEUTRAL) {
                    reverseWithMirroredBrackets(run.text)
                } else {
                    run.text
                }
            }
        } else {
            // In an LTR base line (e.g., English/Amharic with a quoted Arabic word), reverse only RTL runs
            runs.joinToString("") { run ->
                if (run.type == RunType.RTL) {
                    reverseWithMirroredBrackets(run.text)
                } else {
                    run.text
                }
            }
        }
    }

    private enum class RunType { RTL, LTR, NEUTRAL }
    private data class BiDiRun(val text: String, val type: RunType)

    private fun classifyChar(ch: Char): RunType {
        val c = ch.code
        return when {
            // Arabic letters & Presentation Forms A/B
            (c in 0x0600..0x065F) || (c in 0x066A..0x06FF) ||
                (c in 0x0750..0x077F) || (c in 0x08A0..0x08FF) ||
                (c in 0xFB50..0xFDFF) || (c in 0xFE70..0xFEFF) -> RunType.RTL
            // Arabic-Indic digits (٠-٩) and ASCII digits (0-9) are rendered LTR inside Arabic!
            (c in 0x0660..0x0669) || (c in 0x06F0..0x06F9) || ch.isDigit() -> RunType.LTR
            // Latin or Ethiopic letters
            (ch in 'A'..'Z') || (ch in 'a'..'z') || EthiopicTextNormalizer.isEthiopicChar(ch) -> RunType.LTR
            else -> RunType.NEUTRAL
        }
    }

    private fun tokenizeBiDiRuns(text: String): List<BiDiRun> {
        if (text.isEmpty()) return emptyList()
        val rawRuns = mutableListOf<BiDiRun>()
        var currentType = classifyChar(text[0])
        val sb = StringBuilder().append(text[0])

        for (i in 1 until text.length) {
            val ch = text[i]
            val t = classifyChar(ch)
            // Keep decimal points / commas / hyphens inside numeric/LTR runs (e.g. "2026-12" or "3.14")
            val effectiveType = if (
                t == RunType.NEUTRAL &&
                (ch == '.' || ch == ',' || ch == '-' || ch == '/') &&
                currentType == RunType.LTR &&
                i + 1 < text.length &&
                classifyChar(text[i + 1]) == RunType.LTR
            ) {
                RunType.LTR
            } else {
                t
            }

            if (effectiveType == currentType) {
                sb.append(ch)
            } else {
                rawRuns.add(BiDiRun(sb.toString(), currentType))
                sb.clear().append(ch)
                currentType = effectiveType
            }
        }
        rawRuns.add(BiDiRun(sb.toString(), currentType))

        // Coalesce spaces between two LTR runs (e.g., "New York") so English phrases stay in natural word order!
        val merged = mutableListOf<BiDiRun>()
        var idx = 0
        while (idx < rawRuns.size) {
            val cur = rawRuns[idx]
            if (
                cur.type == RunType.LTR &&
                idx + 2 < rawRuns.size &&
                rawRuns[idx + 1].type == RunType.NEUTRAL &&
                rawRuns[idx + 1].text.all { it == ' ' } &&
                rawRuns[idx + 2].type == RunType.LTR
            ) {
                val combined = StringBuilder(cur.text)
                while (
                    idx + 2 < rawRuns.size &&
                    rawRuns[idx + 1].type == RunType.NEUTRAL &&
                    rawRuns[idx + 1].text.all { it == ' ' } &&
                    rawRuns[idx + 2].type == RunType.LTR
                ) {
                    combined.append(rawRuns[idx + 1].text).append(rawRuns[idx + 2].text)
                    idx += 2
                }
                merged.add(BiDiRun(combined.toString(), RunType.LTR))
            } else {
                merged.add(cur)
            }
            idx++
        }

        return merged
    }

    private fun reverseWithMirroredBrackets(s: String): String {
        val sb = StringBuilder(s.length)
        for (i in s.length - 1 downTo 0) {
            val ch = when (val c = s[i]) {
                '(' -> ')'
                ')' -> '('
                '[' -> ']'
                ']' -> '['
                '{' -> '}'
                '}' -> '{'
                '«' -> '»'
                '»' -> '«'
                '<' -> '>'
                '>' -> '<'
                else -> c
            }
            sb.append(ch)
        }
        return sb.toString()
    }
}
