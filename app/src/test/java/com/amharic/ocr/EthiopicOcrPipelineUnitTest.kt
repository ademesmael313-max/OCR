package com.amharic.ocr

import com.amharic.ocr.model.AmharicFontFamily
import com.amharic.ocr.model.BlockRole
import com.amharic.ocr.model.DetectedFontStyle
import com.amharic.ocr.model.DocumentTextBlock
import com.amharic.ocr.model.NormalizedRect
import com.amharic.ocr.model.PageLayoutDocument
import com.amharic.ocr.model.PageStyleOverride
import com.amharic.ocr.model.ParagraphAlignment
import com.amharic.ocr.model.StrokeWeight
import com.amharic.ocr.ocr.EthiopicTextNormalizer
import org.junit.Assert.assertEquals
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
    fun pageStyleOverrideScalesHeadingsAndPreservesHierarchy() {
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
            )
        )
        val bodyBlock = DocumentTextBlock(
            id = "b1",
            readingOrder = 1,
            columnIndex = 0,
            role = BlockRole.BODY,
            alignment = ParagraphAlignment.JUSTIFIED,
            bbox = NormalizedRect(0.1f, 0.18f, 0.9f, 0.55f),
            text = "ይህ የሙከራ አንቀጽ ነው።",
            confidence = 89f,
            style = DetectedFontStyle(
                fontFamily = AmharicFontFamily.NOTO_SERIF_ETHIOPIC,
                strokeWeight = StrokeWeight.REGULAR,
                estimatedFontSizePt = 11.5f
            )
        )

        val doc = PageLayoutDocument(
            pageIndex = 0,
            sourceWidthPx = 1800,
            sourceHeightPx = 2500,
            textBlocks = listOf(titleBlock, bodyBlock),
            styleOverride = PageStyleOverride(
                fontFamilyOverride = AmharicFontFamily.ABYSSINICA_SIL,
                baseFontSizePtOverride = 12f
            )
        )

        val effectiveTitle = doc.effectiveBlockStyle(titleBlock)
        val effectiveBody = doc.effectiveBlockStyle(bodyBlock)

        assertEquals(AmharicFontFamily.ABYSSINICA_SIL, effectiveTitle.fontFamily)
        assertEquals(StrokeWeight.BOLD, effectiveTitle.strokeWeight)
        assertTrue(effectiveTitle.estimatedFontSizePt > effectiveBody.estimatedFontSizePt)
        assertEquals(12f, effectiveBody.estimatedFontSizePt, 0.01f)
    }
}
