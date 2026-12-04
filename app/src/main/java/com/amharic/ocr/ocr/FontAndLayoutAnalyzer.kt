package com.amharic.ocr.ocr

import android.graphics.Bitmap
import android.graphics.Rect
import com.amharic.ocr.model.AmharicFontFamily
import com.amharic.ocr.model.BlockRole
import com.amharic.ocr.model.DetectedFontStyle
import com.amharic.ocr.model.DocumentTextBlock
import com.amharic.ocr.model.EmbeddedFigureBlock
import com.amharic.ocr.model.NormalizedRect
import com.amharic.ocr.model.OcrLineElement
import com.amharic.ocr.model.OcrWordElement
import com.amharic.ocr.model.PageLayoutDocument
import com.amharic.ocr.model.PageMarginsNormalized
import com.amharic.ocr.model.ParagraphAlignment
import com.amharic.ocr.model.ScriptType
import com.amharic.ocr.model.StrokeWeight
import java.io.File
import java.io.FileOutputStream
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

data class RawOcrBlock(
    val bboxPx: Rect,
    val confidence: Float,
    val lines: List<RawOcrLine>
)

data class RawOcrLine(
    val bboxPx: Rect,
    val text: String,
    val confidence: Float,
    val words: List<RawOcrWord>
)

data class RawOcrWord(
    val bboxPx: Rect,
    val text: String,
    val confidence: Float
)

/**
 * Layer 2: Multi-Script Visual Font Detection, Style Matching & Book Layout Reconstruction Analyzer
 *
 * Supports **Amharic (Ge'ez)**, **Arabic (العربية)**, and **English (Latin)** — including mixed-script
 * multilingual pages:
 * 1. **Script & Directionality Detection (`LTR` vs `RTL`):**
 *    Classifies each word, line, paragraph block, and page as `AMHARIC_GEEZ`, `ARABIC`, or `ENGLISH_LATIN`.
 *    Multi-column Arabic pages automatically order columns right-to-left (`Column 0` = rightmost column)!
 * 2. **Stroke Weight** (`LIGHT`, `REGULAR`, `BOLD`):
 *    Computes ink pixel density and horizontal run-length stroke width normalized by line height.
 * 3. **Script-Aware Font Family Matching**:
 *    - **Amharic:** `ABYSSINICA_SIL` (Washra / calligraphic) vs `NOTO_SERIF_ETHIOPIC` (Nyala book serif) vs `NOTO_SANS_ETHIOPIC` (Ebrima sans)
 *    - **Arabic:** `AMIRI_ARABIC` (classical high-modulation Naskh) vs `NOTO_NASKH_ARABIC` (editorial Naskh) vs `NOTO_SANS_ARABIC` (modern low-contrast sans)
 *    - **English:** `PT_SERIF_LATIN` (Times/Georgia book serif) vs `PT_SANS_LATIN` (Calibri/Arial clean sans)
 * 4. **Alignment, First-Line Indents (LTR & RTL), Headings, and Embedded Figures**.
 */
class FontAndLayoutAnalyzer {

    companion object {
        private const val REFERENCE_PAGE_HEIGHT_PT = 810f
    }

    fun analyzePage(
        pageIndex: Int,
        cleanPageBitmap: Bitmap,
        binarizedBitmap: Bitmap,
        rawBlocks: List<RawOcrBlock>,
        nonTextRegionsPx: List<Rect>,
        detectedSkewDegrees: Float,
        meanConfidence: Float,
        figuresOutputDir: File,
        isLowResolution: Boolean,
        wasDownsampledForLowMemory: Boolean
    ): PageLayoutDocument {
        val pageW = binarizedBitmap.width.coerceAtLeast(1)
        val pageH = binarizedBitmap.height.coerceAtLeast(1)

        val validBlocks = rawBlocks.filter { block ->
            block.lines.any { it.text.isNotBlank() } &&
                block.bboxPx.width() >= 6 &&
                block.bboxPx.height() >= 6
        }

        val allRawText = validBlocks.joinToString(" ") { b -> b.lines.joinToString(" ") { it.text } }
        val pageDominantScript = EthiopicTextNormalizer.detectDominantScript(allRawText)
        val isPageRtl = pageDominantScript.isRightToLeft

        // 1. Estimate page margins
        val margins = estimateMargins(validBlocks, nonTextRegionsPx, pageW, pageH)

        // 2. Detect columns; if the page is predominantly Arabic (RTL), order column 0 on the right!
        val ltrColumnRanges = detectColumns(validBlocks, pageW, margins)
        val columnRanges = if (isPageRtl && ltrColumnRanges.size > 1) {
            ltrColumnRanges.asReversed()
        } else {
            ltrColumnRanges
        }
        val columnCount = columnRanges.size.coerceAtLeast(1)

        // 3. Baseline body line height
        val allLineHeights = validBlocks
            .flatMap { it.lines }
            .map { it.bboxPx.height().toFloat() }
            .filter { it > 6f }
            .sorted()

        val medianBodyLineHeightPx = if (allLineHeights.isNotEmpty()) {
            allLineHeights[allLineHeights.size / 2]
        } else {
            pageH * 0.018f
        }

        // 4. Analyze each block
        val analyzedUnsigned = validBlocks.mapIndexed { idx, rawBlock ->
            val colIdx = assignColumn(rawBlock.bboxPx, pageW, columnRanges)
            val colBounds = columnRanges.getOrElse(colIdx) { margins.left..(1f - margins.right) }

            val normBlockRect = rawBlock.bboxPx.toNormalized(pageW, pageH)
            val linesModel = rawBlock.lines.map { line ->
                val normLineText = EthiopicTextNormalizer.normalizeRecognizedText(line.text)
                val lineRtl = EthiopicTextNormalizer.isPredominantlyRtl(normLineText)
                OcrLineElement(
                    text = normLineText,
                    confidence = line.confidence,
                    bbox = line.bboxPx.toNormalized(pageW, pageH),
                    isRtl = lineRtl,
                    words = line.words.map { w ->
                        val normWord = EthiopicTextNormalizer.normalizeWord(w.text)
                        OcrWordElement(
                            text = normWord,
                            confidence = w.confidence,
                            bbox = w.bboxPx.toNormalized(pageW, pageH),
                            containsEthiopic = EthiopicTextNormalizer.containsEthiopicScript(normWord),
                            containsArabic = EthiopicTextNormalizer.containsArabicScript(normWord),
                            containsLatin = EthiopicTextNormalizer.containsLatinScript(normWord)
                        )
                    }
                )
            }.filter { it.text.isNotBlank() }

            val combinedRaw = linesModel.joinToString(" ") { it.text }
            val blockScript = EthiopicTextNormalizer.detectDominantScript(combinedRaw, fallback = pageDominantScript)
            val blockRtl = blockScript.isRightToLeft

            val fontStyle = analyzeBlockTypography(
                binarizedBitmap = binarizedBitmap,
                rawBlock = rawBlock,
                pageHeightPx = pageH,
                dominantScript = blockScript
            )

            val role = classifyBlockRole(
                normRect = normBlockRect,
                lines = rawBlock.lines,
                medianBodyLineHeightPx = medianBodyLineHeightPx,
                fontStyle = fontStyle,
                isFirstTopBlock = idx == 0 && normBlockRect.top < 0.22f
            )

            val alignment = detectParagraphAlignment(
                lines = linesModel,
                colStart = colBounds.start,
                colEnd = colBounds.endInclusive,
                role = role,
                isRtl = blockRtl
            )

            val firstLineIndent = computeFirstLineIndentRatio(linesModel, alignment, colBounds, blockRtl)
            val paragraphText = if (role == BlockRole.TITLE || role == BlockRole.HEADING_1 || role == BlockRole.HEADING_2) {
                linesModel.joinToString("\n") { it.text }
            } else {
                EthiopicTextNormalizer.buildParagraphFromLines(linesModel)
            }

            DocumentTextBlock(
                id = "p${pageIndex}_b${idx}",
                readingOrder = idx,
                columnIndex = colIdx,
                role = role,
                alignment = alignment,
                bbox = normBlockRect,
                text = paragraphText,
                confidence = rawBlock.confidence,
                style = fontStyle,
                dominantScript = blockScript,
                isRtl = blockRtl,
                firstLineIndentRatio = firstLineIndent,
                spaceBeforePt = if (role == BlockRole.HEADING_1 || role == BlockRole.TITLE) 10f else 2f,
                spaceAfterPt = if (role == BlockRole.BODY) 6f else 8f,
                lines = linesModel
            )
        }.filter { it.text.isNotBlank() }

        // 5. Sort blocks in natural book reading order (RTL columns already indexed right-to-left)
        val orderedBlocks = analyzedUnsigned.sortedWith(
            compareBy<DocumentTextBlock>(
                { block ->
                    when {
                        block.role == BlockRole.HEADER_FOOTER && block.bbox.top < 0.12f -> -1
                        block.role == BlockRole.HEADER_FOOTER && block.bbox.bottom > 0.88f -> 999
                        columnCount > 1 && block.bbox.width > 0.62f && block.bbox.top < 0.28f -> 0
                        else -> block.columnIndex + 1
                    }
                },
                { it.bbox.top },
                { if (isPageRtl) -it.bbox.right else it.bbox.left }
            )
        ).mapIndexed { orderIdx, blk ->
            val prev = if (orderIdx > 0) analyzedUnsigned.getOrNull(orderIdx - 1) else null
            val verticalGapNorm = if (prev != null && prev.columnIndex == blk.columnIndex) {
                (blk.bbox.top - prev.bbox.bottom).coerceAtLeast(0f)
            } else {
                0f
            }
            val spaceBefore = (verticalGapNorm * REFERENCE_PAGE_HEIGHT_PT * 0.65f).coerceIn(0f, 28f)
            blk.copy(readingOrder = orderIdx, spaceBeforePt = spaceBefore)
        }

        // 6. Crop embedded figures/illustrations
        val embeddedFigures = extractEmbeddedFigures(
            pageIndex = pageIndex,
            cleanBitmap = cleanPageBitmap,
            candidateRectsPx = nonTextRegionsPx,
            textBlocks = orderedBlocks,
            columnRanges = columnRanges,
            figuresOutputDir = figuresOutputDir
        )

        val dominantStyle = computeDominantStyle(orderedBlocks, pageDominantScript)

        val warning = buildList {
            if (isLowResolution) {
                add("Low scan resolution (${pageW}x${pageH}px); inspect small glyphs carefully.")
            }
            if (wasDownsampledForLowMemory) {
                add("Page was safely downsampled to prevent out-of-memory on a large scan.")
            }
            if (orderedBlocks.isNotEmpty() && meanConfidence in 1f..58f) {
                add("Low OCR confidence (${meanConfidence.roundToInt()}%) — scan may be blurry or heavily shadowed.")
            }
        }.takeIf { it.isNotEmpty() }?.joinToString(" ")

        return PageLayoutDocument(
            pageIndex = pageIndex,
            sourceWidthPx = pageW,
            sourceHeightPx = pageH,
            detectedSkewDegrees = detectedSkewDegrees,
            meanConfidence = meanConfidence,
            columnCount = columnCount,
            dominantScript = pageDominantScript,
            dominantFontStyle = dominantStyle,
            margins = margins,
            textBlocks = orderedBlocks,
            figures = embeddedFigures,
            qualityWarning = warning
        )
    }

    private fun analyzeBlockTypography(
        binarizedBitmap: Bitmap,
        rawBlock: RawOcrBlock,
        pageHeightPx: Int,
        dominantScript: ScriptType
    ): DetectedFontStyle {
        val imgW = binarizedBitmap.width
        val imgH = binarizedBitmap.height

        val lineHeights = rawBlock.lines.map { it.bboxPx.height().toFloat() }.filter { it > 4f }.sorted()
        val medianLineHeightPx = if (lineHeights.isNotEmpty()) {
            lineHeights[lineHeights.size / 2]
        } else {
            rawBlock.bboxPx.height().toFloat().coerceAtLeast(12f)
        }

        // Arabic ascenders/descenders (Alef/Lam/Qaf/Yeh) span a slightly taller bbox per nominal point size
        val scriptScaleFactor = when (dominantScript) {
            ScriptType.ARABIC -> 0.82f
            ScriptType.AMHARIC_GEEZ -> 0.86f
            ScriptType.ENGLISH_LATIN -> 0.84f
        }

        val rawFontSizePt = ((medianLineHeightPx / pageHeightPx.toFloat()) * REFERENCE_PAGE_HEIGHT_PT * scriptScaleFactor)
            .coerceIn(7.5f, 36f)
        val snappedFontSizePt = (rawFontSizePt * 2f).roundToInt() / 2f

        val lineSpacingMultiplier = if (rawBlock.lines.size >= 2) {
            val sortedLines = rawBlock.lines.sortedBy { it.bboxPx.top }
            val pitches = (1 until sortedLines.size).map { i ->
                (sortedLines[i].bboxPx.top - sortedLines[i - 1].bboxPx.top).toFloat()
            }.filter { it > medianLineHeightPx * 0.7f && it < medianLineHeightPx * 3.0f }

            if (pitches.isNotEmpty()) {
                (pitches.average().toFloat() / medianLineHeightPx).coerceIn(1.05f, 2.2f)
            } else {
                if (dominantScript == ScriptType.ARABIC) 1.35f else 1.25f
            }
        } else {
            if (dominantScript == ScriptType.ARABIC) 1.32f else 1.22f
        }

        val sampleWords = rawBlock.lines
            .flatMap { it.words }
            .filter { it.bboxPx.width() >= 8 && it.bboxPx.height() >= 8 }
            .sortedByDescending { it.bboxPx.width() * it.bboxPx.height() }
            .take(8)

        if (sampleWords.isEmpty()) {
            return DetectedFontStyle(
                fontFamily = defaultFontForScript(dominantScript),
                strokeWeight = StrokeWeight.REGULAR,
                estimatedFontSizePt = snappedFontSizePt,
                lineSpacingMultiplier = lineSpacingMultiplier
            )
        }

        var totalInkPixels = 0
        var totalBoxPixels = 0
        val horizontalRunLengths = ArrayList<Int>(256)
        val verticalRunLengths = ArrayList<Int>(256)
        var topBottomTerminalInk = 0
        var midStemInk = 0

        for (word in sampleWords) {
            val left = word.bboxPx.left.coerceIn(0, imgW - 1)
            val top = word.bboxPx.top.coerceIn(0, imgH - 1)
            val right = word.bboxPx.right.coerceIn(left + 1, imgW)
            val bottom = word.bboxPx.bottom.coerceIn(top + 1, imgH)
            val w = right - left
            val h = bottom - top
            if (w < 4 || h < 6) continue

            val pixels = IntArray(w * h)
            binarizedBitmap.getPixels(pixels, 0, w, left, top, w, h)
            totalBoxPixels += w * h

            val topBandEnd = max(1, (h * 0.18f).roundToInt())
            val bottomBandStart = min(h - 1, (h * 0.82f).roundToInt())
            val midBandStart = (h * 0.32f).roundToInt()
            val midBandEnd = (h * 0.68f).roundToInt().coerceAtLeast(midBandStart + 1)

            for (y in 0 until h) {
                var run = 0
                for (x in 0 until w) {
                    val lum = ((pixels[y * w + x] shr 16) and 0xFF)
                    if (lum < 128) {
                        totalInkPixels++
                        run++
                        if (y < topBandEnd || y >= bottomBandStart) {
                            topBottomTerminalInk++
                        } else if (y in midBandStart until midBandEnd) {
                            midStemInk++
                        }
                    } else if (run > 0) {
                        if (run <= max(2, w / 2)) horizontalRunLengths.add(run)
                        run = 0
                    }
                }
                if (run > 0 && run <= max(2, w / 2)) {
                    horizontalRunLengths.add(run)
                }
            }

            for (x in 0 until w step max(1, w / 16)) {
                var vRun = 0
                for (y in 0 until h) {
                    val lum = ((pixels[y * w + x] shr 16) and 0xFF)
                    if (lum < 128) {
                        vRun++
                    } else if (vRun > 0) {
                        if (vRun <= max(2, (h * 0.7f).roundToInt())) verticalRunLengths.add(vRun)
                        vRun = 0
                    }
                }
                if (vRun > 0 && vRun <= max(2, (h * 0.7f).roundToInt())) {
                    verticalRunLengths.add(vRun)
                }
            }
        }

        val strokeDensity = if (totalBoxPixels > 0) {
            (totalInkPixels.toFloat() / totalBoxPixels.toFloat()).coerceIn(0.05f, 0.75f)
        } else {
            0.24f
        }

        val medianHRun = if (horizontalRunLengths.isNotEmpty()) {
            horizontalRunLengths.sorted()[horizontalRunLengths.size / 2].toFloat()
        } else {
            medianLineHeightPx * 0.10f
        }
        val normalizedStrokeRatio = medianHRun / medianLineHeightPx.coerceAtLeast(8f)

        val weightScore = normalizedStrokeRatio * 1.8f + strokeDensity * 0.65f
        val strokeWeight = when {
            weightScore >= 0.42f || (strokeDensity >= 0.33f && normalizedStrokeRatio >= 0.125f) -> StrokeWeight.BOLD
            weightScore <= 0.25f || (strokeDensity <= 0.19f && normalizedStrokeRatio <= 0.085f) -> StrokeWeight.LIGHT
            else -> StrokeWeight.REGULAR
        }

        val hMean = horizontalRunLengths.average().takeIf { !it.isNaN() && it > 0.0 } ?: 2.0
        val hVariance = if (horizontalRunLengths.size > 4) {
            horizontalRunLengths.sumOf { (it - hMean) * (it - hMean) } / horizontalRunLengths.size
        } else {
            0.5
        }
        val hCv = (sqrt(hVariance) / hMean).toFloat()

        val vMean = verticalRunLengths.average().takeIf { !it.isNaN() && it > 0.0 } ?: hMean
        val hvContrast = (abs(hMean - vMean) / max(hMean, vMean)).toFloat()

        val terminalFlareRatio = if (midStemInk > 0) {
            (topBottomTerminalInk.toFloat() / midStemInk.toFloat()).coerceIn(0.3f, 2.0f)
        } else {
            0.85f
        }

        val serifModulationScore = (hCv * 0.45f + hvContrast * 0.30f + (terminalFlareRatio - 0.55f) * 0.35f)
            .coerceIn(0f, 1f)

        val wordHeights = sampleWords.map { it.bboxPx.height().toFloat() }
        val minCoreH = wordHeights.minOrNull() ?: medianLineHeightPx
        val xHeightRatio = (minCoreH / medianLineHeightPx).coerceIn(0.50f, 0.95f)

        val matchedFamily = when (dominantScript) {
            ScriptType.AMHARIC_GEEZ -> when {
                serifModulationScore >= 0.62f && strokeWeight == StrokeWeight.BOLD -> AmharicFontFamily.ETHIOPIC_WASHRA
                serifModulationScore >= 0.60f && xHeightRatio < 0.72f -> AmharicFontFamily.WALDBA_JIRET
                serifModulationScore >= 0.54f -> AmharicFontFamily.ABYSSINICA_SIL
                serifModulationScore >= 0.45f -> AmharicFontFamily.GF_ZEMEN_UNICODE
                serifModulationScore >= 0.37f -> AmharicFontFamily.NOTO_SERIF_ETHIOPIC
                serifModulationScore >= 0.28f -> AmharicFontFamily.ETHIOPIC_LESSAN
                else -> AmharicFontFamily.NOTO_SANS_ETHIOPIC
            }
            ScriptType.ARABIC -> when {
                serifModulationScore >= 0.54f -> AmharicFontFamily.AMIRI_ARABIC
                serifModulationScore >= 0.38f -> AmharicFontFamily.NOTO_NASKH_ARABIC
                strokeWeight == StrokeWeight.BOLD && serifModulationScore < 0.32f -> AmharicFontFamily.NOTO_KUFI_ARABIC
                else -> AmharicFontFamily.NOTO_SANS_ARABIC
            }
            ScriptType.ENGLISH_LATIN -> when {
                serifModulationScore >= 0.55f -> AmharicFontFamily.CRIMSON_TEXT_LATIN
                serifModulationScore >= 0.43f -> AmharicFontFamily.TINOS_SERIF_LATIN
                serifModulationScore >= 0.35f -> AmharicFontFamily.PT_SERIF_LATIN
                strokeWeight == StrokeWeight.LIGHT -> AmharicFontFamily.LATO_SANS_LATIN
                else -> AmharicFontFamily.PT_SANS_LATIN
            }
        }

        return DetectedFontStyle(
            fontFamily = matchedFamily,
            strokeWeight = strokeWeight,
            estimatedFontSizePt = snappedFontSizePt,
            lineSpacingMultiplier = lineSpacingMultiplier,
            strokeDensity = strokeDensity,
            serifModulationScore = serifModulationScore,
            xHeightRatio = xHeightRatio
        )
    }

    private fun defaultFontForScript(script: ScriptType): AmharicFontFamily = when (script) {
        ScriptType.AMHARIC_GEEZ -> AmharicFontFamily.NOTO_SERIF_ETHIOPIC
        ScriptType.ARABIC -> AmharicFontFamily.NOTO_NASKH_ARABIC
        ScriptType.ENGLISH_LATIN -> AmharicFontFamily.PT_SERIF_LATIN
    }

    private fun estimateMargins(
        blocks: List<RawOcrBlock>,
        figures: List<Rect>,
        pageW: Int,
        pageH: Int
    ): PageMarginsNormalized {
        val allRects = blocks.map { it.bboxPx } + figures
        if (allRects.isEmpty()) return PageMarginsNormalized()

        val minLeft = allRects.minOf { it.left }.toFloat() / pageW
        val minTop = allRects.minOf { it.top }.toFloat() / pageH
        val maxRight = allRects.maxOf { it.right }.toFloat() / pageW
        val maxBottom = allRects.maxOf { it.bottom }.toFloat() / pageH

        return PageMarginsNormalized(
            left = minLeft.coerceIn(0.03f, 0.22f),
            top = minTop.coerceIn(0.03f, 0.22f),
            right = (1f - maxRight).coerceIn(0.03f, 0.22f),
            bottom = (1f - maxBottom).coerceIn(0.03f, 0.22f)
        )
    }

    private fun detectColumns(
        blocks: List<RawOcrBlock>,
        pageW: Int,
        margins: PageMarginsNormalized
    ): List<ClosedFloatingPointRange<Float>> {
        val contentLeft = margins.left
        val contentRight = (1f - margins.right).coerceAtLeast(contentLeft + 0.2f)
        val contentSpan = contentRight - contentLeft

        val columnCandidates = blocks.filter { b ->
            val normW = b.bboxPx.width().toFloat() / pageW
            normW < contentSpan * 0.62f && b.lines.size >= 2
        }

        if (columnCandidates.size < 2) {
            return listOf(contentLeft..contentRight)
        }

        val bins = 200
        val occupancy = IntArray(bins)
        for (b in columnCandidates) {
            val lBin = ((b.bboxPx.left.toFloat() / pageW) * bins).roundToInt().coerceIn(0, bins - 1)
            val rBin = ((b.bboxPx.right.toFloat() / pageW) * bins).roundToInt().coerceIn(lBin, bins - 1)
            for (i in lBin..rBin) {
                occupancy[i]++
            }
        }

        val searchStart = (bins * 0.30f).roundToInt()
        val searchEnd = (bins * 0.70f).roundToInt()
        val gutters = mutableListOf<Float>()

        var runStart = -1
        for (i in searchStart..searchEnd) {
            if (occupancy[i] == 0) {
                if (runStart < 0) runStart = i
            } else if (runStart >= 0) {
                val runLen = i - runStart
                if (runLen >= 3) {
                    gutters.add(((runStart + i) * 0.5f) / bins)
                }
                runStart = -1
            }
        }
        if (runStart >= 0 && (searchEnd - runStart) >= 3) {
            gutters.add(((runStart + searchEnd) * 0.5f) / bins)
        }

        if (gutters.isEmpty()) {
            return listOf(contentLeft..contentRight)
        }

        val splitX = gutters.minByOrNull { abs(it - 0.5f) } ?: return listOf(contentLeft..contentRight)
        val leftSideCount = columnCandidates.count { (it.bboxPx.centerX().toFloat() / pageW) < splitX }
        val rightSideCount = columnCandidates.count { (it.bboxPx.centerX().toFloat() / pageW) > splitX }

        return if (leftSideCount >= 1 && rightSideCount >= 1) {
            listOf(
                contentLeft..(splitX - 0.01f),
                (splitX + 0.01f)..contentRight
            )
        } else {
            listOf(contentLeft..contentRight)
        }
    }

    private fun assignColumn(
        rectPx: Rect,
        pageW: Int,
        columnRanges: List<ClosedFloatingPointRange<Float>>
    ): Int {
        if (columnRanges.size <= 1) return 0
        val centerX = rectPx.centerX().toFloat() / pageW
        val idx = columnRanges.indexOfFirst { centerX in it }
        if (idx >= 0) return idx
        return columnRanges.indices.minByOrNull { i ->
            val mid = (columnRanges[i].start + columnRanges[i].endInclusive) * 0.5f
            abs(centerX - mid)
        } ?: 0
    }

    private fun classifyBlockRole(
        normRect: NormalizedRect,
        lines: List<RawOcrLine>,
        medianBodyLineHeightPx: Float,
        fontStyle: DetectedFontStyle,
        isFirstTopBlock: Boolean
    ): BlockRole {
        val blockMedianH = lines.map { it.bboxPx.height().toFloat() }.sorted().let {
            if (it.isNotEmpty()) it[it.size / 2] else medianBodyLineHeightPx
        }
        val sizeRatio = blockMedianH / medianBodyLineHeightPx.coerceAtLeast(1f)
        val combinedText = lines.joinToString(" ") { it.text }.trim()

        if (lines.size == 1 && combinedText.length <= 36) {
            if (normRect.bottom < 0.09f || normRect.top > 0.91f) {
                return BlockRole.HEADER_FOOTER
            }
        }

        return when {
            sizeRatio >= 1.48f || (isFirstTopBlock && sizeRatio >= 1.32f && lines.size <= 3) -> BlockRole.TITLE
            sizeRatio >= 1.24f && lines.size <= 4 -> BlockRole.HEADING_1
            (sizeRatio >= 1.12f || fontStyle.strokeWeight == StrokeWeight.BOLD) && lines.size <= 2 && combinedText.length < 95 -> BlockRole.HEADING_2
            sizeRatio <= 0.84f && normRect.top > 0.72f -> BlockRole.CAPTION
            else -> BlockRole.BODY
        }
    }

    private fun detectParagraphAlignment(
        lines: List<OcrLineElement>,
        colStart: Float,
        colEnd: Float,
        role: BlockRole,
        isRtl: Boolean
    ): ParagraphAlignment {
        if (lines.isEmpty()) return if (isRtl) ParagraphAlignment.RIGHT else ParagraphAlignment.LEFT
        val colWidth = (colEnd - colStart).coerceAtLeast(0.15f)
        val colCenter = (colStart + colEnd) * 0.5f

        val avgCenterOffset = lines.map { abs(it.bbox.centerX - colCenter) }.average().toFloat()
        val avgLeftGap = lines.map { (it.bbox.left - colStart).coerceAtLeast(0f) }.average().toFloat()
        val avgRightGap = lines.map { (colEnd - it.bbox.right).coerceAtLeast(0f) }.average().toFloat()

        if (avgCenterOffset < colWidth * 0.055f && avgLeftGap > colWidth * 0.06f && avgRightGap > colWidth * 0.06f) {
            return ParagraphAlignment.CENTER
        }

        if (lines.size >= 3 && role == BlockRole.BODY) {
            val fullLines = lines.dropLast(1)
            val leftAlignedCount = fullLines.count { (it.bbox.left - colStart) < colWidth * 0.075f }
            val rightAlignedCount = fullLines.count { (colEnd - it.bbox.right) < colWidth * 0.075f }
            val thresholdCount = (fullLines.size * 0.7f).roundToInt()
            if (leftAlignedCount >= thresholdCount && rightAlignedCount >= thresholdCount) {
                return ParagraphAlignment.JUSTIFIED
            }
        }

        // Arabic paragraphs naturally align to the RIGHT margin unless centered or justified
        if (isRtl) {
            if (avgLeftGap < colWidth * 0.04f && avgRightGap > colWidth * 0.14f) {
                return ParagraphAlignment.LEFT
            }
            return ParagraphAlignment.RIGHT
        }

        if (avgRightGap < colWidth * 0.04f && avgLeftGap > colWidth * 0.14f) {
            return ParagraphAlignment.RIGHT
        }

        return ParagraphAlignment.LEFT
    }

    private fun computeFirstLineIndentRatio(
        lines: List<OcrLineElement>,
        alignment: ParagraphAlignment,
        colBounds: ClosedFloatingPointRange<Float>,
        isRtl: Boolean
    ): Float {
        if (lines.size < 2 || alignment == ParagraphAlignment.CENTER) return 0f
        val colWidth = (colBounds.endInclusive - colBounds.start).coerceAtLeast(0.2f)

        return if (isRtl) {
            // RTL first-line indent is inset inward from the RIGHT margin
            val restRight = lines.drop(1).maxOf { it.bbox.right }
            val indentDiff = restRight - lines.first().bbox.right
            if (indentDiff > colWidth * 0.03f && indentDiff < colWidth * 0.20f) indentDiff / colWidth else 0f
        } else {
            val restLeft = lines.drop(1).minOf { it.bbox.left }
            val indentDiff = lines.first().bbox.left - restLeft
            if (indentDiff > colWidth * 0.03f && indentDiff < colWidth * 0.20f) indentDiff / colWidth else 0f
        }
    }

    private fun extractEmbeddedFigures(
        pageIndex: Int,
        cleanBitmap: Bitmap,
        candidateRectsPx: List<Rect>,
        textBlocks: List<DocumentTextBlock>,
        columnRanges: List<ClosedFloatingPointRange<Float>>,
        figuresOutputDir: File
    ): List<EmbeddedFigureBlock> {
        if (candidateRectsPx.isEmpty()) return emptyList()
        val pageW = cleanBitmap.width
        val pageH = cleanBitmap.height
        val pageArea = (pageW * pageH).toFloat()
        figuresOutputDir.mkdirs()

        val results = mutableListOf<EmbeddedFigureBlock>()
        var figCounter = 0

        for (rect in candidateRectsPx) {
            val areaRatio = (rect.width().toFloat() * rect.height().toFloat()) / pageArea
            if (areaRatio < 0.025f || areaRatio > 0.82f) continue

            val normRect = rect.toNormalized(pageW, pageH)
            val overlapsText = textBlocks.any { tb -> overlapRatio(normRect, tb.bbox) > 0.35f }
            if (overlapsText) continue

            val safeLeft = rect.left.coerceIn(0, pageW - 2)
            val safeTop = rect.top.coerceIn(0, pageH - 2)
            val safeW = rect.width().coerceIn(1, pageW - safeLeft)
            val safeH = rect.height().coerceIn(1, pageH - safeTop)

            val figFile = File(figuresOutputDir, "page_${pageIndex}_fig_${figCounter}.jpg")
            runCatching {
                val cropped = Bitmap.createBitmap(cleanBitmap, safeLeft, safeTop, safeW, safeH)
                try {
                    FileOutputStream(figFile).use { out ->
                        cropped.compress(Bitmap.CompressFormat.JPEG, 88, out)
                    }
                    results.add(
                        EmbeddedFigureBlock(
                            id = "p${pageIndex}_fig_${figCounter}",
                            columnIndex = assignColumn(rect, pageW, columnRanges),
                            bbox = normRect,
                            croppedImagePath = figFile.absolutePath
                        )
                    )
                    figCounter++
                } finally {
                    cropped.recycle()
                }
            }
        }
        return results
    }

    private fun overlapRatio(a: NormalizedRect, b: NormalizedRect): Float {
        val interLeft = max(a.left, b.left)
        val interTop = max(a.top, b.top)
        val interRight = min(a.right, b.right)
        val interBottom = min(a.bottom, b.bottom)
        if (interRight <= interLeft || interBottom <= interTop) return 0f
        val interArea = (interRight - interLeft) * (interBottom - interTop)
        val minArea = min(a.width * a.height, b.width * b.height).coerceAtLeast(0.0001f)
        return interArea / minArea
    }

    private fun computeDominantStyle(blocks: List<DocumentTextBlock>, pageScript: ScriptType): DetectedFontStyle {
        val bodyBlocks = blocks.filter { it.role == BlockRole.BODY }.ifEmpty { blocks }
        if (bodyBlocks.isEmpty()) {
            return DetectedFontStyle(fontFamily = defaultFontForScript(pageScript))
        }

        val familyScores = mutableMapOf<AmharicFontFamily, Int>()
        val weightScores = mutableMapOf<StrokeWeight, Int>()
        var weightedFontSize = 0f
        var weightedLineSpacing = 0f
        var totalChars = 0

        for (b in bodyBlocks) {
            val weight = b.text.length.coerceAtLeast(1)
            familyScores[b.style.fontFamily] = (familyScores[b.style.fontFamily] ?: 0) + weight
            weightScores[b.style.strokeWeight] = (weightScores[b.style.strokeWeight] ?: 0) + weight
            weightedFontSize += b.style.estimatedFontSizePt * weight
            weightedLineSpacing += b.style.lineSpacingMultiplier * weight
            totalChars += weight
        }

        val dominantFamily = familyScores.maxByOrNull { it.value }?.key ?: defaultFontForScript(pageScript)
        val dominantWeight = weightScores.maxByOrNull { it.value }?.key ?: StrokeWeight.REGULAR
        val avgSize = if (totalChars > 0) weightedFontSize / totalChars else 11.5f
        val avgSpacing = if (totalChars > 0) weightedLineSpacing / totalChars else 1.25f

        return DetectedFontStyle(
            fontFamily = dominantFamily,
            strokeWeight = dominantWeight,
            estimatedFontSizePt = ((avgSize * 2f).roundToInt() / 2f).coerceIn(8f, 24f),
            lineSpacingMultiplier = avgSpacing
        )
    }

    private fun Rect.toNormalized(pageW: Int, pageH: Int): NormalizedRect = NormalizedRect(
        left = (left.toFloat() / pageW).coerceIn(0f, 1f),
        top = (top.toFloat() / pageH).coerceIn(0f, 1f),
        right = (right.toFloat() / pageW).coerceIn(0f, 1f),
        bottom = (bottom.toFloat() / pageH).coerceIn(0f, 1f)
    )
}
