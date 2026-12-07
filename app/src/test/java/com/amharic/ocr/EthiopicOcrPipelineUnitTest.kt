package com.amharic.ocr

import com.amharic.ocr.export.DocxBookExporter
import com.amharic.ocr.model.AmharicFontFamily
import com.amharic.ocr.model.BlockRole
import com.amharic.ocr.model.DetectedFontStyle
import com.amharic.ocr.model.DocumentTextBlock
import com.amharic.ocr.model.ExportFormat
import com.amharic.ocr.model.ExportScope
import com.amharic.ocr.model.NormalizedRect
import com.amharic.ocr.model.OcrLanguageMode
import com.amharic.ocr.model.PageLayoutDocument
import com.amharic.ocr.model.PageRangeParser
import com.amharic.ocr.model.PageStyleOverride
import com.amharic.ocr.model.ParagraphAlignment
import com.amharic.ocr.model.ScriptType
import com.amharic.ocr.model.StrokeWeight
import com.amharic.ocr.ocr.ArabicPdfBiDiShaper
import com.amharic.ocr.ocr.EthiopicTextNormalizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EthiopicOcrPipelineUnitTest {

    @Test
    fun normalizesEthiopicPunctuationAndMixedScriptText() {
        val raw = "ምዕራፍ 1:- የኢትዮጵያ ታሪክ::  Chapter 1   Introduction"
        val normalized = EthiopicTextNormalizer.normalizeRecognizedText(raw)

        assertTrue(EthiopicTextNormalizer.containsEthiopicScript(normalized))
        assertTrue(EthiopicTextNormalizer.containsLatinScript(normalized))
        assertEquals("ምዕራፍ 1:- የኢትዮጵያ ታሪክ። Chapter 1 Introduction", normalized)
    }

    @Test
    fun convertsDoubleAsciiColonImmediatelyAfterFidelToAratNetib() {
        val raw = "ሰላም ለሁላችሁ ይሁን::እንኳን ደህና መጡ:-ሰላም"
        val normalized = EthiopicTextNormalizer.normalizeRecognizedText(raw)
        assertEquals("ሰላም ለሁላችሁ ይሁን። እንኳን ደህና መጡ፦ ሰላም", normalized)
    }

    @Test
    fun detectsArabicEnglishAndAmharicScriptsAndRtlDirection() {
        val arabicText = "القراءة مفتاح المعرفة والعلوم الحديثة؟"
        val englishText = "Modern Optical Character Recognition for Scanned Books."
        val amharicText = "የኢትዮጵያ ታሪክና ሥነ ጽሑፍ።"

        assertEquals(ScriptType.ARABIC, EthiopicTextNormalizer.detectDominantScript(arabicText))
        assertTrue(EthiopicTextNormalizer.isPredominantlyRtl(arabicText))

        assertEquals(ScriptType.ENGLISH_LATIN, EthiopicTextNormalizer.detectDominantScript(englishText))
        assertFalse(EthiopicTextNormalizer.isPredominantlyRtl(englishText))

        assertEquals(ScriptType.AMHARIC_GEEZ, EthiopicTextNormalizer.detectDominantScript(amharicText))
        assertFalse(EthiopicTextNormalizer.isPredominantlyRtl(amharicText))
    }

    @Test
    fun shapesArabicLigaturesAndContextualFormsAndPreservesLtrNumbersForPdf() {
        // "سلام" = Seen(init \uFEB3) + Lam+Alef(fina \uFEFC) + Meem(iso \uFEE1)
        val shapedLogical = ArabicPdfBiDiShaper.shapeLogicalArabic("سلام")
        assertEquals("\uFEB3\uFEFC\uFEE1", shapedLogical)

        // Visual order for RTL PDF showText reverses RTL glyph sequence while keeping "2026" LTR!
        val visualMixed = ArabicPdfBiDiShaper.shapeAndOrderLineForPdf("عام 2026", baseRtl = true)
        assertTrue(visualMixed.startsWith("2026 "))
    }

    @Test
    fun languageModesIncludeAmharicEnglishAndArabicCombinations() {
        assertEquals("amh+eng+ara", OcrLanguageMode.ALL_THREE_MIXED.tesseractSpec)
        assertEquals("ara+eng", OcrLanguageMode.ARABIC_ENGLISH.tesseractSpec)
        assertEquals("ara", OcrLanguageMode.ARABIC_ONLY.tesseractSpec)
        assertEquals("eng", OcrLanguageMode.ENGLISH_ONLY.tesseractSpec)
    }

    @Test
    fun pageStyleOverrideScalesHeadingsAndPreservesMultiScriptFontSafety() {
        val titleBlock = DocumentTextBlock(
            id = "b0",
            readingOrder = 0,
            columnIndex = 0,
            role = BlockRole.TITLE,
            alignment = ParagraphAlignment.CENTER,
            bbox = NormalizedRect(0.1f, 0.08f, 0.9f, 0.14f),
            text = "መግቢያ",
            confidence = 92f,
            style = DetectedFontStyle(
                fontFamily = AmharicFontFamily.NOTO_SERIF_ETHIOPIC,
                strokeWeight = StrokeWeight.REGULAR,
                estimatedFontSizePt = 18f
            ),
            dominantScript = ScriptType.AMHARIC_GEEZ
        )
        val arabicQuoteBlock = DocumentTextBlock(
            id = "b1",
            readingOrder = 1,
            columnIndex = 0,
            role = BlockRole.BODY,
            alignment = ParagraphAlignment.RIGHT,
            bbox = NormalizedRect(0.1f, 0.18f, 0.9f, 0.35f),
            text = "بِسْمِ اللَّهِ الرَّحْمَٰنِ الرَّحِيمِ",
            confidence = 90f,
            style = DetectedFontStyle(
                fontFamily = AmharicFontFamily.AMIRI_ARABIC,
                strokeWeight = StrokeWeight.REGULAR,
                estimatedFontSizePt = 12f
            ),
            dominantScript = ScriptType.ARABIC,
            isRtl = true
        )

        val doc = PageLayoutDocument(
            pageIndex = 0,
            sourceWidthPx = 1800,
            sourceHeightPx = 2500,
            dominantScript = ScriptType.AMHARIC_GEEZ,
            textBlocks = listOf(titleBlock, arabicQuoteBlock),
            styleOverride = PageStyleOverride(
                fontFamilyOverride = AmharicFontFamily.ABYSSINICA_SIL,
                baseFontSizePtOverride = 12f
            )
        )

        val effectiveTitle = doc.effectiveBlockStyle(titleBlock)
        val effectiveArabic = doc.effectiveBlockStyle(arabicQuoteBlock)

        // Amharic block adopts Abyssinica SIL override, while inline Arabic block safely keeps Amiri!
        assertEquals(AmharicFontFamily.ABYSSINICA_SIL, effectiveTitle.fontFamily)
        assertEquals(AmharicFontFamily.AMIRI_ARABIC, effectiveArabic.fontFamily)
        assertEquals(StrokeWeight.BOLD, effectiveTitle.strokeWeight)
        assertTrue(effectiveTitle.estimatedFontSizePt > effectiveArabic.estimatedFontSizePt)
    }

    @Test
    fun bundledFontCatalogCoversAmharicArabicAndEnglishTypefaces() {
        val allFamilies = AmharicFontFamily.entries
        assertEquals(24, allFamilies.size)

        val amharicFamilies = allFamilies.filter { it.primaryScript == ScriptType.AMHARIC_GEEZ }
        val arabicFamilies = allFamilies.filter { it.primaryScript == ScriptType.ARABIC }
        val englishFamilies = allFamilies.filter { it.primaryScript == ScriptType.ENGLISH_LATIN }

        assertEquals(15, amharicFamilies.size)
        assertEquals(4, arabicFamilies.size)
        assertEquals(5, englishFamilies.size)

        assertTrue(allFamilies.all { it.regularAssetPath.startsWith("fonts/") && it.regularAssetPath.endsWith(".ttf") })
        assertTrue(allFamilies.all { it.boldAssetPath.startsWith("fonts/") && it.boldAssetPath.endsWith(".ttf") })
        assertTrue(allFamilies.all { it.lightAssetPath.startsWith("fonts/") && it.lightAssetPath.endsWith(".ttf") })
    }

    @Test
    fun exportScopesAndPageRangeParserSupportOneTwoOrCustomSelectedPages() {
        assertEquals(
            listOf(ExportScope.ENTIRE_BOOK, ExportScope.CURRENT_PAGE_ONLY, ExportScope.SELECTED_PAGES),
            ExportScope.entries
        )

        // Single page ("2"), two pages ("1, 3"), and range ("2-4") parsing -> 0-based indices
        assertEquals(setOf(1), PageRangeParser.parseOneBasedSelection("2", maxPages = 10))
        assertEquals(setOf(0, 2), PageRangeParser.parseOneBasedSelection("1, 3", maxPages = 10))
        assertEquals(setOf(0, 1, 4), PageRangeParser.parseOneBasedSelection("1-2, 5", maxPages = 10))
        assertEquals("Page_2", PageRangeParser.formatZeroBasedIndicesCompact(setOf(1)))
        assertEquals("Pages_1-2_5", PageRangeParser.formatZeroBasedIndicesCompact(setOf(0, 1, 4)))

        assertEquals(3, ExportFormat.entries.size)
        assertEquals("docx", ExportFormat.DOCX.extension)
        assertEquals("pdf", ExportFormat.PDF_RECONSTRUCTED.extension)
        assertEquals("pdf", ExportFormat.PDF_SANDWICH_HYBRID.extension)
    }

    @Test
    fun docxOdttfFontObfuscationAndMixedScriptRunSegmentationAreSpecCompliant() {
        // 1. ECMA-376 §17.8.1 ODTTF XOR key reversal & roundtrip de-obfuscation
        val guid = "{00112233-4455-6677-8899-AABBCCDDEEFF}"
        val key = DocxBookExporter.guidToOdttfKeyBytes(guid)
        assertEquals(0xFF.toByte(), key[0])
        assertEquals(0x00.toByte(), key[15])

        val fakeTtf = ByteArray(64) { i -> (i + 1).toByte() }
        val out = java.io.ByteArrayOutputStream()
        DocxBookExporter.writeOdttfObfuscatedFont(java.io.ByteArrayInputStream(fakeTtf), out, key)
        val obfuscated = out.toByteArray()
        assertEquals(64, obfuscated.size)
        // Bytes 32..63 remain untouched; XORing obfuscated again restores original TTF bytes
        val restored = java.io.ByteArrayOutputStream()
        DocxBookExporter.writeOdttfObfuscatedFont(java.io.ByteArrayInputStream(obfuscated), restored, key)
        assertTrue(fakeTtf.contentEquals(restored.toByteArray()))

        // 2. Mixed Arabic + ASCII numbers + English + Amharic run segmentation
        val runs = DocxBookExporter.segmentLineRunsByScript(
            line = "عام 2026 Chapter 1 ምዕራፍ ፩",
            blockPrimaryFont = AmharicFontFamily.AMIRI_ARABIC,
            blockDominantScript = ScriptType.ARABIC,
            isParagraphRtl = true
        )
        assertEquals(3, runs.size)
        assertEquals(ScriptType.ARABIC, runs[0].script)
        assertTrue(runs[0].isRtlRun)

        assertEquals(ScriptType.ENGLISH_LATIN, runs[1].script)
        assertFalse(runs[1].isRtlRun) // Digits & English inside Arabic paragraph must NOT have <w:rtl/>!

        assertEquals(ScriptType.AMHARIC_GEEZ, runs[2].script)
        assertFalse(runs[2].isRtlRun)
    }
}
