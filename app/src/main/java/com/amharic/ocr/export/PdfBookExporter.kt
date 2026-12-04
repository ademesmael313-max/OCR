package com.amharic.ocr.export

import android.content.Context
import com.amharic.ocr.model.AmharicFontFamily
import com.amharic.ocr.model.BlockRole
import com.amharic.ocr.model.DocumentTextBlock
import com.amharic.ocr.model.PageLayoutDocument
import com.amharic.ocr.model.ParagraphAlignment
import com.amharic.ocr.model.StrokeWeight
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
import kotlin.math.min

/**
 * Layer 3B: Selectable Layout-Matched PDF Book Exporter (`PdfBox-Android` + Embedded TrueType Fonts)
 *
 * Supports two book reconstruction modes:
 * 1. **Clean Look-a-Like Reconstructed Book PDF** (`includeBackgroundScan = false`):
 *    Rebuilds crisp cream/white pages with embedded TrueType Amharic fonts (`Abyssinica SIL`,
 *    `Noto Serif Ethiopic`, `Noto Sans Ethiopic`), preserving columns, margins, headings,
 *    alignment (left, center, right, justified), line spacing, and embedded cropped illustrations.
 *    Every Amharic fidel & English word is 100% selectable, copyable, and searchable!
 *
 * 2. **Searchable Archival Sandwich PDF** (`includeBackgroundScan = true`):
 *    Places the deskewed, shadow-cleaned page image as the visual layer and writes an aligned
 *    invisible (`RenderingMode.NEITHER`) Unicode TrueType text layer at exact block/line coordinates.
 */
class PdfBookExporter(private val context: Context) {

    init {
        if (!PDFBoxResourceLoader.isInitialized()) {
            PDFBoxResourceLoader.init(context.applicationContext)
        }
    }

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
                creator = "Amharic Book OCR Android"
                producer = "PdfBox-Android TrueType Ge'ez Exporter"
            }

            // Cache loaded PDType0Font instances per asset path so fonts are subset-embedded once per PDF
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

                // Match source page aspect ratio while anchoring width to A4 (595.28 pt)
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

    /**
     * Reconstructs the visual page layout: embedded figures, multi-column or single-column flow,
     * matched Amharic font styles, word-wrapped lines, alignment, and justification.
     */
    private fun renderReconstructedVisualPage(
        doc: PDDocument,
        stream: PDPageContentStream,
        pageDoc: PageLayoutDocument,
        pageW: Float,
        pageH: Float,
        fontProvider: (AmharicFontFamily, StrokeWeight) -> PDFont
    ) {
        // 1. Draw embedded cropped figures at their detected normalized bounding boxes
        for (fig in pageDoc.figures) {
            val figFile = File(fig.croppedImagePath)
            if (!figFile.exists()) continue
            runCatching {
                val xObj = PDImageXObject.createFromFile(figFile.absolutePath, doc)
                val xPt = fig.bbox.left * pageW
                val wPt = (fig.bbox.width * pageW).coerceAtLeast(36f)
                val hPt = (fig.bbox.height * pageH).coerceAtLeast(36f)
                // PDF Y-origin is bottom-left
                val yPt = pageH - (fig.bbox.bottom * pageH)
                stream.drawImage(xObj, xPt, yPt.coerceAtLeast(12f), wPt, hPt)
            }
        }

        // 2. Group text blocks by column and flow top-to-bottom while respecting original vertical anchors
        val marginLeftPt = pageDoc.margins.left * pageW
        val marginRightPt = pageDoc.margins.right * pageW
        val marginBottomPt = (pageDoc.margins.bottom * pageH).coerceAtLeast(28f)
        val totalContentWidthPt = (pageW - marginLeftPt - marginRightPt).coerceAtLeast(180f)
        val colCount = pageDoc.columnCount.coerceIn(1, 3)
        val gutterPt = if (colCount > 1) 18f else 0f
        val singleColWidthPt = (totalContentWidthPt - gutterPt * (colCount - 1)) / colCount

        // Separate spanning header/title blocks vs column blocks
        val orderedBlocks = pageDoc.textBlocks.sortedBy { it.readingOrder }
        val columnCursorTopFromTopPt = FloatArray(colCount) { pageDoc.margins.top * pageH }

        for (block in orderedBlocks) {
            if (block.text.isBlank()) continue
            val style = pageDoc.effectiveBlockStyle(block)
            val alignment = pageDoc.effectiveBlockAlignment(block)
            val font = fontProvider(style.fontFamily, style.strokeWeight)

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
                blockLeftPt = marginLeftPt + colIdx * (singleColWidthPt + gutterPt)
                availableWidthPt = singleColWidthPt
                val detectedTopPt = block.bbox.top * pageH
                // Anchor near detected vertical position, never overlapping previous flowed block in same column
                currentTopFromPageTopPt = max(detectedTopPt, columnCursorTopFromTopPt[colIdx] + block.spaceBeforePt)
            }

            var fontSizePt = style.estimatedFontSizePt.coerceIn(7.5f, 34f)
            // Slightly shrink font if user edited text to be much longer near bottom of page
            if (currentTopFromPageTopPt > pageH - marginBottomPt - fontSizePt) {
                fontSizePt = max(7.5f, fontSizePt * 0.88f)
            }

            val leadingPt = fontSizePt * style.lineSpacingMultiplier.coerceIn(1.1f, 2.0f)
            val firstLineIndentPt = if (block.firstLineIndentRatio > 0.01f && alignment != ParagraphAlignment.CENTER) {
                (block.firstLineIndentRatio * availableWidthPt).coerceIn(0f, 42f)
            } else {
                0f
            }

            val wrappedLines = wrapParagraphLines(
                text = block.text,
                font = font,
                fontSizePt = fontSizePt,
                maxWidthPt = availableWidthPt,
                firstLineIndentPt = firstLineIndentPt
            )

            // Subtle dark gray for headers/footers/captions, rich book ink black for body & headings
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
                val measuredW = safeStringWidthPt(font, wrappedLine.text, fontSizePt)

                val isLastParagraphLine = wrappedLine.isLastInHardLine || lineIdx == wrappedLines.lastIndex

                when (alignment) {
                    ParagraphAlignment.CENTER -> {
                        val x = blockLeftPt + max(0f, (availableWidthPt - measuredW) * 0.5f)
                        drawCleanUnicodeLine(stream, font, fontSizePt, x, pdfBaselineY, wrappedLine.text)
                    }
                    ParagraphAlignment.RIGHT -> {
                        val x = blockLeftPt + max(0f, availableWidthPt - measuredW)
                        drawCleanUnicodeLine(stream, font, fontSizePt, x, pdfBaselineY, wrappedLine.text)
                    }
                    ParagraphAlignment.JUSTIFIED -> {
                        if (!isLastParagraphLine && wrappedLine.text.contains(' ') && measuredW > lineBoxWidth * 0.68f) {
                            drawJustifiedUnicodeLine(
                                stream = stream,
                                font = font,
                                fontSizePt = fontSizePt,
                                startX = blockLeftPt + lineIndent,
                                baselineY = pdfBaselineY,
                                targetWidthPt = lineBoxWidth,
                                lineText = wrappedLine.text
                            )
                        } else {
                            drawCleanUnicodeLine(stream, font, fontSizePt, blockLeftPt + lineIndent, pdfBaselineY, wrappedLine.text)
                        }
                    }
                    ParagraphAlignment.LEFT -> {
                        drawCleanUnicodeLine(stream, font, fontSizePt, blockLeftPt + lineIndent, pdfBaselineY, wrappedLine.text)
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

    /**
     * Writes an invisible selectable Unicode text layer directly over the original scan coordinates.
     */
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
            val font = fontProvider(style.fontFamily, style.strokeWeight)

            val blockX = block.bbox.left * pageW
            val blockW = (block.bbox.width * pageW).coerceAtLeast(40f)
            val blockTop = block.bbox.top * pageH
            val fontSize = style.estimatedFontSizePt.coerceIn(7f, 32f)
            val wrapped = wrapParagraphLines(block.text, font, fontSize, blockW, 0f)
            val stepY = if (wrapped.isNotEmpty()) {
                ((block.bbox.height * pageH) / wrapped.size).coerceAtLeast(fontSize)
            } else {
                fontSize * 1.2f
            }

            wrapped.forEachIndexed { i, wLine ->
                val pdfY = (pageH - (blockTop + fontSize + i * stepY)).coerceAtLeast(10f)
                drawCleanUnicodeLine(stream, font, fontSize, blockX, pdfY, wLine.text)
            }
        }
        stream.setRenderingMode(RenderingMode.FILL)
    }

    private data class WrappedLine(
        val text: String,
        val isLastInHardLine: Boolean
    )

    private fun wrapParagraphLines(
        text: String,
        font: PDFont,
        fontSizePt: Float,
        maxWidthPt: Float,
        firstLineIndentPt: Float
    ): List<WrappedLine> {
        val result = mutableListOf<WrappedLine>()
        val hardLines = text.split("\n")

        hardLines.forEachIndexed { hardIdx, hardLine ->
            val sanitized = filterSupportedGlyphs(font, hardLine.trim())
            if (sanitized.isEmpty()) {
                return@forEachIndexed
            }

            // Tokenize on spaces while also allowing breaks after Ethiopic wordspace `፡` if needed
            val words = sanitized.split(Regex("\\s+")).filter { it.isNotEmpty() }
            var currentLine = StringBuilder()
            var isFirstVisualLine = hardIdx == 0 && result.isEmpty()

            for (word in words) {
                val limitW = if (isFirstVisualLine) (maxWidthPt - firstLineIndentPt).coerceAtLeast(36f) else maxWidthPt
                val candidate = if (currentLine.isEmpty()) word else "$currentLine $word"
                val candidateW = safeStringWidthPt(font, candidate, fontSizePt)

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

    private fun drawCleanUnicodeLine(
        stream: PDPageContentStream,
        font: PDFont,
        fontSizePt: Float,
        x: Float,
        y: Float,
        text: String
    ) {
        val safeText = filterSupportedGlyphs(font, text)
        if (safeText.isEmpty()) return
        runCatching {
            stream.beginText()
            stream.setFont(font, fontSizePt)
            stream.newLineAtOffset(x, y)
            stream.showText(safeText)
            stream.endText()
        }
    }

    private fun drawJustifiedUnicodeLine(
        stream: PDPageContentStream,
        font: PDFont,
        fontSizePt: Float,
        startX: Float,
        baselineY: Float,
        targetWidthPt: Float,
        lineText: String
    ) {
        val words = filterSupportedGlyphs(font, lineText).split(' ').filter { it.isNotEmpty() }
        if (words.size <= 1) {
            drawCleanUnicodeLine(stream, font, fontSizePt, startX, baselineY, lineText)
            return
        }

        val wordsWidth = words.sumOf { safeStringWidthPt(font, it, fontSizePt).toDouble() }.toFloat()
        val extraSpacePerGap = ((targetWidthPt - wordsWidth) / (words.size - 1)).coerceIn(1.5f, fontSizePt * 1.6f)

        var cursorX = startX
        for (w in words) {
            drawCleanUnicodeLine(stream, font, fontSizePt, cursorX, baselineY, w)
            cursorX += safeStringWidthPt(font, w, fontSizePt) + extraSpacePerGap
        }
    }

    private fun safeStringWidthPt(font: PDFont, text: String, fontSizePt: Float): Float {
        val safe = filterSupportedGlyphs(font, text)
        if (safe.isEmpty()) return 0f
        return runCatching {
            (font.getStringWidth(safe) / 1000f) * fontSizePt
        }.getOrElse {
            safe.length * fontSizePt * 0.54f
        }
    }

    /**
     * Ensures PdfBox `PDType0Font.encode` never throws `IllegalArgumentException` if a user types
     * an emoji or control character not present in the bundled Ethiopic/Latin TrueType table.
     */
    private fun filterSupportedGlyphs(font: PDFont, text: String): String {
        val sb = StringBuilder(text.length)
        for (ch in text) {
            if (ch.code < 0x20) continue
            val supported = runCatching {
                font.encode(ch.toString())
                true
            }.getOrDefault(false)
            if (supported) {
                sb.append(ch)
            } else if (ch.isWhitespace()) {
                sb.append(' ')
            }
        }
        return sb.toString()
    }
}
