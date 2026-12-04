package com.amharic.ocr.export

import android.content.Context
import com.amharic.ocr.model.AmharicFontFamily
import com.amharic.ocr.model.BlockRole
import com.amharic.ocr.model.PageLayoutDocument
import com.amharic.ocr.model.ParagraphAlignment
import com.amharic.ocr.model.ScriptType
import com.amharic.ocr.model.StrokeWeight
import com.amharic.ocr.ocr.ArabicPdfBiDiShaper
import com.amharic.ocr.ocr.EthiopicTextNormalizer
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.font.PDFont
import com.tom_roush.pdfbox.pdmodel.font.PDType0Font
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject
import com.tom_roush.pdfbox.pdmodel.graphics.state.RenderingMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.max

/**
 * Layer 3B: Multi-Script Selectable Layout-Matched PDF Book Exporter
 * (`Amharic Ge'ez` + `English Latin` + `Arabic العربية RTL`)
 *
 * Key Multi-Script Capabilities:
 * - Embeds script-matched TrueType fonts (`Abyssinica SIL`, `Noto Serif/Sans Ethiopic`,
 *   `Amiri`, `Noto Naskh/Sans Arabic`, `PT Serif/Sans`).
 * - Runs [ArabicPdfBiDiShaper] on Arabic lines so cursive joining (`init`/`medi`/`fina`/Lam-Alef)
 *   and right-to-left BiDi visual word order (preserving LTR embedded English & numbers) render
 *   accurately in every PDF viewer!
 * - Automatically switches to a fallback script font per run when a single line mixes scripts
 *   (e.g., an Amharic + Arabic + English multilingual dictionary or textbook line), so no glyph
 *   is ever dropped or blank!
 * - Orders multi-column Arabic pages right-to-left (`Column 0` on the right margin) and supports
 *   RTL first-line indents and full justification.
 */
class PdfBookExporter(private val context: Context) {

    init {
        if (!PDFBoxResourceLoader.isInitialized()) {
            PDFBoxResourceLoader.init(context.applicationContext)
        }
    }

    private data class FontRun(
        val font: PDFont,
        val visualText: String
    )

    suspend fun exportBookToPdf(
        bookTitle: String,
        pages: List<PageLayoutDocument>,
        cleanPageImagePaths: Map<Int, String?> = emptyMap(),
        includeBackgroundScan: Boolean = false,
        outputFile: File,
        onPageProgress: ((Int, Int) -> Unit)? = null
    ): File = withContext(Dispatchers.IO) {
        outputFile.parentFile?.mkdirs()

        PDDocument().use { doc ->
            doc.documentInformation.apply {
                title = bookTitle
                creator = "Multi-Script Book OCR Android (Amharic, English, Arabic)"
                producer = "PdfBox-Android Multi-Script TrueType Exporter"
            }

            val fontCache = mutableMapOf<String, PDFont>()

            fun getPdfFont(family: AmharicFontFamily, weight: StrokeWeight): PDFont {
                val assetPath = family.assetPathForWeight(weight)
                return fontCache.getOrPut(assetPath) {
                    context.assets.open(assetPath).use { stream ->
                        PDType0Font.load(doc, stream, true)
                    }
                }
            }

            if (pages.isEmpty()) {
                doc.addPage(PDPage(PDRectangle.A4))
            }

            pages.forEachIndexed { idx, pageDoc ->
                ensureActive()
                onPageProgress?.invoke(idx + 1, pages.size)

                val aspect = if (pageDoc.sourceWidthPx > 0 && pageDoc.sourceHeightPx > 0) {
                    pageDoc.sourceHeightPx.toFloat() / pageDoc.sourceWidthPx.toFloat()
                } else {
                    PDRectangle.A4.height / PDRectangle.A4.width
                }
                val pageWidthPt = PDRectangle.A4.width
                val pageHeightPt = (pageWidthPt * aspect).coerceIn(420f, 1100f)

                val pdPage = PDPage(PDRectangle(pageWidthPt, pageHeightPt))
                doc.addPage(pdPage)

                PDPageContentStream(doc, pdPage).use { stream ->
                    if (includeBackgroundScan) {
                        val scanPath = cleanPageImagePaths[pageDoc.pageIndex]
                        val scanFile = scanPath?.let(::File)
                        if (scanFile != null && scanFile.exists()) {
                            val bgImg = PDImageXObject.createFromFile(scanFile.absolutePath, doc)
                            stream.drawImage(bgImg, 0f, 0f, pageWidthPt, pageHeightPt)
                        }
                        renderInvisibleSearchableLayer(stream, pageDoc, pageWidthPt, pageHeightPt, ::getPdfFont)
                    } else {
                        renderReconstructedVisualPage(doc, stream, pageDoc, pageWidthPt, pageHeightPt, ::getPdfFont)
                    }
                }
            }

            doc.save(outputFile)
        }

        outputFile
    }

    private fun renderReconstructedVisualPage(
        doc: PDDocument,
        stream: PDPageContentStream,
        pageDoc: PageLayoutDocument,
        pageW: Float,
        pageH: Float,
        fontProvider: (AmharicFontFamily, StrokeWeight) -> PDFont
    ) {
        // 1. Draw embedded figures
        for (fig in pageDoc.figures) {
            val figFile = File(fig.croppedImagePath)
            if (!figFile.exists()) continue
            runCatching {
                val xObj = PDImageXObject.createFromFile(figFile.absolutePath, doc)
                val xPt = fig.bbox.left * pageW
                val wPt = (fig.bbox.width * pageW).coerceAtLeast(36f)
                val hPt = (fig.bbox.height * pageH).coerceAtLeast(36f)
                val yPt = pageH - (fig.bbox.bottom * pageH)
                stream.drawImage(xObj, xPt, yPt.coerceAtLeast(12f), wPt, hPt)
            }
        }

        // 2. Column & block layout (supports both LTR and RTL multi-column pages)
        val marginLeftPt = pageDoc.margins.left * pageW
        val marginRightPt = pageDoc.margins.right * pageW
        val marginBottomPt = (pageDoc.margins.bottom * pageH).coerceAtLeast(28f)
        val totalContentWidthPt = (pageW - marginLeftPt - marginRightPt).coerceAtLeast(180f)
        val colCount = pageDoc.columnCount.coerceIn(1, 3)
        val gutterPt = if (colCount > 1) 18f else 0f
        val singleColWidthPt = (totalContentWidthPt - gutterPt * (colCount - 1)) / colCount
        val isPageRtl = pageDoc.dominantScript.isRightToLeft

        val orderedBlocks = pageDoc.textBlocks.sortedBy { it.readingOrder }
        val columnCursorTopFromTopPt = FloatArray(colCount) { pageDoc.margins.top * pageH }

        for (block in orderedBlocks) {
            if (block.text.isBlank()) continue
            val style = pageDoc.effectiveBlockStyle(block)
            val alignment = pageDoc.effectiveBlockAlignment(block)
            val isBlockRtl = block.isRtl || block.dominantScript == ScriptType.ARABIC

            val primaryFont = fontProvider(style.fontFamily, style.strokeWeight)

            val isSpanningBlock = colCount > 1 && (block.bbox.width > 0.62f || block.role == BlockRole.HEADER_FOOTER)
            val colIdx = block.columnIndex.coerceIn(0, colCount - 1)

            val blockLeftPt: Float
            val availableWidthPt: Float
            var currentTopFromPageTopPt: Float

            if (isSpanningBlock) {
                blockLeftPt = marginLeftPt
                availableWidthPt = totalContentWidthPt
                val detectedTopPt = block.bbox.top * pageH
                val maxCursor = columnCursorTopFromTopPt.maxOrNull() ?: detectedTopPt
                currentTopFromPageTopPt = max(detectedTopPt, if (block.bbox.top < 0.25f) detectedTopPt else maxCursor + block.spaceBeforePt)
            } else {
                // On RTL multi-column pages, Column 0 is on the RIGHT side of the page!
                val visualLtrColSlot = if (isPageRtl) (colCount - 1 - colIdx) else colIdx
                blockLeftPt = marginLeftPt + visualLtrColSlot * (singleColWidthPt + gutterPt)
                availableWidthPt = singleColWidthPt
                val detectedTopPt = block.bbox.top * pageH
                currentTopFromPageTopPt = max(detectedTopPt, columnCursorTopFromTopPt[colIdx] + block.spaceBeforePt)
            }

            var fontSizePt = style.estimatedFontSizePt.coerceIn(7.5f, 34f)
            if (currentTopFromPageTopPt > pageH - marginBottomPt - fontSizePt) {
                fontSizePt = max(7.5f, fontSizePt * 0.88f)
            }

            val leadingPt = fontSizePt * style.lineSpacingMultiplier.coerceIn(1.1f, 2.1f)
            val firstLineIndentPt = if (block.firstLineIndentRatio > 0.01f && alignment != ParagraphAlignment.CENTER) {
                (block.firstLineIndentRatio * availableWidthPt).coerceIn(0f, 42f)
            } else {
                0f
            }

            val wrappedLines = wrapParagraphLines(
                logicalText = block.text,
                primaryFamily = style.fontFamily,
                weight = style.strokeWeight,
                fontSizePt = fontSizePt,
                maxWidthPt = availableWidthPt,
                firstLineIndentPt = firstLineIndentPt,
                isRtl = isBlockRtl,
                fontProvider = fontProvider
            )

            if (block.role == BlockRole.HEADER_FOOTER || block.role == BlockRole.CAPTION) {
                stream.setNonStrokingColor(80, 80, 80)
            } else {
                stream.setNonStrokingColor(18, 18, 18)
            }

            wrappedLines.forEachIndexed { lineIdx, wrappedLine ->
                val baselineFromTopPt = currentTopFromPageTopPt + fontSizePt + (lineIdx * leadingPt)
                val pdfBaselineY = pageH - baselineFromTopPt
                if (pdfBaselineY < 14f) return@forEachIndexed

                val lineIndent = if (lineIdx == 0) firstLineIndentPt else 0f
                val lineBoxWidth = (availableWidthPt - lineIndent).coerceAtLeast(40f)
                val visualRuns = buildMultiScriptVisualRuns(
                    logicalLine = wrappedLine.logicalText,
                    baseRtl = isBlockRtl,
                    primaryFamily = style.fontFamily,
                    weight = style.strokeWeight,
                    fontProvider = fontProvider
                )
                val measuredW = measureRunsWidthPt(visualRuns, fontSizePt)
                val isLastParagraphLine = wrappedLine.isLastInHardLine || lineIdx == wrappedLines.lastIndex

                when (alignment) {
                    ParagraphAlignment.CENTER -> {
                        val x = blockLeftPt + max(0f, (availableWidthPt - measuredW) * 0.5f)
                        drawFontRuns(stream, visualRuns, fontSizePt, x, pdfBaselineY)
                    }
                    ParagraphAlignment.RIGHT -> {
                        // In RTL paragraphs, first-line indent insets inward from the RIGHT edge!
                        val rightEdge = blockLeftPt + availableWidthPt - (if (isBlockRtl) lineIndent else 0f)
                        val x = max(blockLeftPt, rightEdge - measuredW)
                        drawFontRuns(stream, visualRuns, fontSizePt, x, pdfBaselineY)
                    }
                    ParagraphAlignment.JUSTIFIED -> {
                        if (!isLastParagraphLine && wrappedLine.logicalText.contains(' ') && measuredW > lineBoxWidth * 0.68f) {
                            val startX = if (isBlockRtl) blockLeftPt else (blockLeftPt + lineIndent)
                            drawJustifiedMultiScriptLine(
                                stream = stream,
                                logicalLine = wrappedLine.logicalText,
                                baseRtl = isBlockRtl,
                                primaryFamily = style.fontFamily,
                                weight = style.strokeWeight,
                                fontProvider = fontProvider,
                                fontSizePt = fontSizePt,
                                startX = startX,
                                baselineY = pdfBaselineY,
                                targetWidthPt = lineBoxWidth
                            )
                        } else {
                            // Last line of a justified paragraph aligns RIGHT for Arabic, LEFT for Amharic/English!
                            if (isBlockRtl) {
                                val rightEdge = blockLeftPt + availableWidthPt - lineIndent
                                val x = max(blockLeftPt, rightEdge - measuredW)
                                drawFontRuns(stream, visualRuns, fontSizePt, x, pdfBaselineY)
                            } else {
                                drawFontRuns(stream, visualRuns, fontSizePt, blockLeftPt + lineIndent, pdfBaselineY)
                            }
                        }
                    }
                    ParagraphAlignment.LEFT -> {
                        val x = blockLeftPt + (if (!isBlockRtl) lineIndent else 0f)
                        drawFontRuns(stream, visualRuns, fontSizePt, x, pdfBaselineY)
                    }
                }
            }

            val consumedHeightPt = wrappedLines.size * leadingPt + block.spaceAfterPt
            val newBottomFromTop = currentTopFromPageTopPt + consumedHeightPt
            if (isSpanningBlock) {
                for (c in 0 until colCount) {
                    columnCursorTopFromTopPt[c] = max(columnCursorTopFromTopPt[c], newBottomFromTop)
                }
            } else {
                columnCursorTopFromTopPt[colIdx] = max(columnCursorTopFromTopPt[colIdx], newBottomFromTop)
            }
        }
    }

    private fun renderInvisibleSearchableLayer(
        stream: PDPageContentStream,
        pageDoc: PageLayoutDocument,
        pageW: Float,
        pageH: Float,
        fontProvider: (AmharicFontFamily, StrokeWeight) -> PDFont
    ) {
        stream.setRenderingMode(RenderingMode.NEITHER)
        for (block in pageDoc.textBlocks) {
            val style = pageDoc.effectiveBlockStyle(block)
            val isBlockRtl = block.isRtl || block.dominantScript == ScriptType.ARABIC
            val blockX = block.bbox.left * pageW
            val blockW = (block.bbox.width * pageW).coerceAtLeast(40f)
            val blockTop = block.bbox.top * pageH
            val fontSize = style.estimatedFontSizePt.coerceIn(7f, 32f)

            val wrapped = wrapParagraphLines(
                logicalText = block.text,
                primaryFamily = style.fontFamily,
                weight = style.strokeWeight,
                fontSizePt = fontSize,
                maxWidthPt = blockW,
                firstLineIndentPt = 0f,
                isRtl = isBlockRtl,
                fontProvider = fontProvider
            )
            val stepY = if (wrapped.isNotEmpty()) {
                ((block.bbox.height * pageH) / wrapped.size).coerceAtLeast(fontSize)
            } else {
                fontSize * 1.2f
            }

            wrapped.forEachIndexed { i, wLine ->
                val pdfY = (pageH - (blockTop + fontSize + i * stepY)).coerceAtLeast(10f)
                val runs = buildMultiScriptVisualRuns(
                    logicalLine = wLine.logicalText,
                    baseRtl = isBlockRtl,
                    primaryFamily = style.fontFamily,
                    weight = style.strokeWeight,
                    fontProvider = fontProvider
                )
                drawFontRuns(stream, runs, fontSize, blockX, pdfY)
            }
        }
        stream.setRenderingMode(RenderingMode.FILL)
    }

    private data class WrappedLine(
        val logicalText: String,
        val isLastInHardLine: Boolean
    )

    private fun wrapParagraphLines(
        logicalText: String,
        primaryFamily: AmharicFontFamily,
        weight: StrokeWeight,
        fontSizePt: Float,
        maxWidthPt: Float,
        firstLineIndentPt: Float,
        isRtl: Boolean,
        fontProvider: (AmharicFontFamily, StrokeWeight) -> PDFont
    ): List<WrappedLine> {
        val result = mutableListOf<WrappedLine>()
        val hardLines = logicalText.split("\n")

        hardLines.forEachIndexed { hardIdx, hardLine ->
            val trimmed = hardLine.trim()
            if (trimmed.isEmpty()) return@forEachIndexed

            val words = trimmed.split(Regex("\\s+")).filter { it.isNotEmpty() }
            var currentLine = StringBuilder()
            var isFirstVisualLine = hardIdx == 0 && result.isEmpty()

            for (word in words) {
                val limitW = if (isFirstVisualLine) (maxWidthPt - firstLineIndentPt).coerceAtLeast(36f) else maxWidthPt
                val candidate = if (currentLine.isEmpty()) word else "$currentLine $word"
                val candidateRuns = buildMultiScriptVisualRuns(candidate, isRtl, primaryFamily, weight, fontProvider)
                val candidateW = measureRunsWidthPt(candidateRuns, fontSizePt)

                if (candidateW <= limitW || currentLine.isEmpty()) {
                    currentLine.clear()
                    currentLine.append(candidate)
                } else {
                    result.add(WrappedLine(currentLine.toString(), isLastInHardLine = false))
                    isFirstVisualLine = false
                    currentLine = StringBuilder(word)
                }
            }

            if (currentLine.isNotEmpty()) {
                result.add(WrappedLine(currentLine.toString(), isLastInHardLine = true))
            }
        }

        return result
    }

    /**
     * Shapes Arabic glyphs, reorders visual BiDi runs, and assigns each character to a PDF font
     * capable of encoding it (primary font first, then automatic Amharic / Arabic / Latin fallback
     * so mixed-script lines never drop characters!).
     */
    private fun buildMultiScriptVisualRuns(
        logicalLine: String,
        baseRtl: Boolean,
        primaryFamily: AmharicFontFamily,
        weight: StrokeWeight,
        fontProvider: (AmharicFontFamily, StrokeWeight) -> PDFont
    ): List<FontRun> {
        val visualString = ArabicPdfBiDiShaper.shapeAndOrderLineForPdf(logicalLine, baseRtl)
        if (visualString.isEmpty()) return emptyList()

        val primaryFont = fontProvider(primaryFamily, weight)
        val fallbackSerif = primaryFamily.isSerif

        fun selectFontForChar(ch: Char): PDFont? {
            if (ch.code < 0x20) return null
            if (canEncode(primaryFont, ch)) return primaryFont

            // Pick script-specific fallback font
            val fallbackFam = when {
                EthiopicTextNormalizer.isEthiopicChar(ch) ->
                    if (fallbackSerif) AmharicFontFamily.NOTO_SERIF_ETHIOPIC else AmharicFontFamily.NOTO_SANS_ETHIOPIC
                EthiopicTextNormalizer.isArabicChar(ch) ->
                    if (fallbackSerif) AmharicFontFamily.AMIRI_ARABIC else AmharicFontFamily.NOTO_SANS_ARABIC
                else ->
                    if (fallbackSerif) AmharicFontFamily.PT_SERIF_LATIN else AmharicFontFamily.PT_SANS_LATIN
            }
            val fbFont = fontProvider(fallbackFam, weight)
            if (canEncode(fbFont, ch)) return fbFont

            // Last-resort check across remaining script families for shared punctuation (e.g. « »)
            for (alt in listOf(AmharicFontFamily.PT_SERIF_LATIN, AmharicFontFamily.AMIRI_ARABIC, AmharicFontFamily.NOTO_SERIF_ETHIOPIC)) {
                val altF = fontProvider(alt, StrokeWeight.REGULAR)
                if (canEncode(altF, ch)) return altF
            }
            return null
        }

        val runs = mutableListOf<FontRun>()
        var activeFont: PDFont? = null
        val sb = StringBuilder()

        for (ch in visualString) {
            val resolvedFont = selectFontForChar(ch)
            if (resolvedFont == null) {
                if (ch.isWhitespace() && activeFont != null && canEncode(activeFont, ' ')) {
                    sb.append(' ')
                }
                continue
            }

            if (activeFont == null) {
                activeFont = resolvedFont
                sb.append(ch)
            } else if (activeFont === resolvedFont) {
                sb.append(ch)
            } else {
                runs.add(FontRun(activeFont, sb.toString()))
                activeFont = resolvedFont
                sb.clear().append(ch)
            }
        }

        if (activeFont != null && sb.isNotEmpty()) {
            runs.add(FontRun(activeFont, sb.toString()))
        }

        return runs
    }

    private fun drawFontRuns(
        stream: PDPageContentStream,
        runs: List<FontRun>,
        fontSizePt: Float,
        startX: Float,
        baselineY: Float
    ) {
        var cursorX = startX
        for (run in runs) {
            if (run.visualText.isEmpty()) continue
            runCatching {
                stream.beginText()
                stream.setFont(run.font, fontSizePt)
                stream.newLineAtOffset(cursorX, baselineY)
                stream.showText(run.visualText)
                stream.endText()
            }
            cursorX += safeRunWidthPt(run, fontSizePt)
        }
    }

    private fun drawJustifiedMultiScriptLine(
        stream: PDPageContentStream,
        logicalLine: String,
        baseRtl: Boolean,
        primaryFamily: AmharicFontFamily,
        weight: StrokeWeight,
        fontProvider: (AmharicFontFamily, StrokeWeight) -> PDFont,
        fontSizePt: Float,
        startX: Float,
        baselineY: Float,
        targetWidthPt: Float
    ) {
        val visualLine = ArabicPdfBiDiShaper.shapeAndOrderLineForPdf(logicalLine, baseRtl)
        val visualWords = visualLine.split(' ').filter { it.isNotEmpty() }
        if (visualWords.size <= 1) {
            val runs = buildMultiScriptVisualRuns(logicalLine, baseRtl, primaryFamily, weight, fontProvider)
            drawFontRuns(stream, runs, fontSizePt, startX, baselineY)
            return
        }

        // Each visualWord is already shaped & BiDi-ordered! Build font runs directly per word:
        val wordRunLists = visualWords.map { vWord ->
            buildAlreadyVisualRuns(vWord, primaryFamily, weight, fontProvider)
        }
        val wordsWidth = wordRunLists.sumOf { measureRunsWidthPt(it, fontSizePt).toDouble() }.toFloat()
        val extraGap = ((targetWidthPt - wordsWidth) / (visualWords.size - 1)).coerceIn(1.5f, fontSizePt * 1.6f)

        var cursorX = startX
        for (wRuns in wordRunLists) {
            drawFontRuns(stream, wRuns, fontSizePt, cursorX, baselineY)
            cursorX += measureRunsWidthPt(wRuns, fontSizePt) + extraGap
        }
    }

    private fun buildAlreadyVisualRuns(
        alreadyVisualWord: String,
        primaryFamily: AmharicFontFamily,
        weight: StrokeWeight,
        fontProvider: (AmharicFontFamily, StrokeWeight) -> PDFont
    ): List<FontRun> {
        val primaryFont = fontProvider(primaryFamily, weight)
        val fallbackSerif = primaryFamily.isSerif
        val runs = mutableListOf<FontRun>()
        var activeFont: PDFont? = null
        val sb = StringBuilder()

        for (ch in alreadyVisualWord) {
            val f = when {
                canEncode(primaryFont, ch) -> primaryFont
                EthiopicTextNormalizer.isEthiopicChar(ch) -> fontProvider(
                    if (fallbackSerif) AmharicFontFamily.NOTO_SERIF_ETHIOPIC else AmharicFontFamily.NOTO_SANS_ETHIOPIC,
                    weight
                )
                EthiopicTextNormalizer.isArabicChar(ch) -> fontProvider(
                    if (fallbackSerif) AmharicFontFamily.AMIRI_ARABIC else AmharicFontFamily.NOTO_SANS_ARABIC,
                    weight
                )
                else -> fontProvider(
                    if (fallbackSerif) AmharicFontFamily.PT_SERIF_LATIN else AmharicFontFamily.PT_SANS_LATIN,
                    weight
                )
            }
            if (!canEncode(f, ch)) continue
            if (activeFont == null) {
                activeFont = f
                sb.append(ch)
            } else if (activeFont === f) {
                sb.append(ch)
            } else {
                runs.add(FontRun(activeFont, sb.toString()))
                activeFont = f
                sb.clear().append(ch)
            }
        }
        if (activeFont != null && sb.isNotEmpty()) {
            runs.add(FontRun(activeFont, sb.toString()))
        }
        return runs
    }

    private fun measureRunsWidthPt(runs: List<FontRun>, fontSizePt: Float): Float =
        runs.sumOf { safeRunWidthPt(it, fontSizePt).toDouble() }.toFloat()

    private fun safeRunWidthPt(run: FontRun, fontSizePt: Float): Float {
        if (run.visualText.isEmpty()) return 0f
        return runCatching {
            (run.font.getStringWidth(run.visualText) / 1000f) * fontSizePt
        }.getOrElse {
            run.visualText.length * fontSizePt * 0.52f
        }
    }

    private fun canEncode(font: PDFont, ch: Char): Boolean =
        runCatching {
            font.encode(ch.toString())
            true
        }.getOrDefault(false)
}
