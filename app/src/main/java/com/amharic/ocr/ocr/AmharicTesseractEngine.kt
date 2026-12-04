package com.amharic.ocr.ocr

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Rect
import com.amharic.ocr.ingestion.PreprocessedPageResult
import com.amharic.ocr.model.OcrAppError
import com.amharic.ocr.model.PageLayoutDocument
import com.googlecode.tesseract.android.TessBaseAPI
import com.googlecode.tesseract.android.TessBaseAPI.PageIteratorLevel
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.io.FileOutputStream

/**
 * Layer 2: Offline Amharic + Mixed English OCR Engine (Tesseract 5.5.1 LSTM OpenMP)
 *
 * - Extracts bundled `amh.traineddata` and `eng.traineddata` from APK assets into private Scoped
 *   Storage (`context.filesDir/tesseract/tessdata`) on first launch.
 * - Initializes `TessBaseAPI` once per batch with `"amh+eng"` (or `"amh"`) in `OEM_LSTM_ONLY` mode
 *   and `PSM_AUTO` automatic multi-column page layout segmentation.
 * - Walks Tesseract's hierarchical `ResultIterator` (`RIL_PARA` -> `RIL_TEXTLINE` -> `RIL_WORD`)
 *   to extract exact word/line/paragraph bounding boxes, confidences, and non-text image regions.
 * - Passes the structured recognition output + binarized glyph bitmap into [FontAndLayoutAnalyzer].
 */
class AmharicTesseractEngine(
    private val context: Context,
    private val fontAndLayoutAnalyzer: FontAndLayoutAnalyzer = FontAndLayoutAnalyzer()
) {

    private val engineMutex = Mutex()
    private var tessApi: TessBaseAPI? = null
    private var initializedLangSpec: String? = null

    @Volatile
    private var lastWordProgressPercent: Int = 0

    val currentWordProgressPercent: Int get() = lastWordProgressPercent

    /**
     * Copies `amh.traineddata` and `eng.traineddata` from `assets/tessdata` into internal storage
     * if missing or truncated. Safe to call repeatedly.
     */
    fun ensureLanguageModelsInstalled(): File {
        val rootDir = File(context.filesDir, "tesseract")
        val tessdataDir = File(rootDir, "tessdata")
        if (!tessdataDir.exists()) {
            tessdataDir.mkdirs()
        }

        val requiredModels = listOf("amh.traineddata", "eng.traineddata")
        for (modelName in requiredModels) {
            val destFile = File(tessdataDir, modelName)
            if (!destFile.exists() || destFile.length() < 100_000L) {
                try {
                    context.assets.open("tessdata/$modelName").use { input ->
                        FileOutputStream(destFile).use { output ->
                            input.copyTo(output, bufferSize = 64 * 1024)
                        }
                    }
                } catch (e: Exception) {
                    throw OcrAppError.ModelInitializationException(
                        "Could not unpack $modelName from bundled app assets.",
                        e
                    )
                }
            }
        }
        return rootDir
    }

    /**
     * Requests immediate native cancellation if a page recognition is currently in progress.
     */
    fun requestStopCurrentPage() {
        runCatching { tessApi?.stop() }
    }

    /**
     * Runs Amharic + English OCR and full visual layout/font style analysis on a preprocessed page.
     */
    suspend fun recognizeAndAnalyzePage(
        preprocessed: PreprocessedPageResult,
        pageIndex: Int,
        includeEnglish: Boolean,
        figuresOutputDir: File,
        onIntraPageProgress: ((Int) -> Unit)? = null
    ): PageLayoutDocument = engineMutex.withLock {
        val dataRoot = ensureLanguageModelsInstalled()
        val langSpec = if (includeEnglish) "amh+eng" else "amh"

        val api = getOrInitApi(dataRoot.absolutePath, langSpec, onIntraPageProgress)

        val cleanBitmap = BitmapFactory.decodeFile(preprocessed.processedImageFile.absolutePath)
            ?: throw OcrAppError.CorruptedDocumentException("Missing preprocessed page image.")
        val binaryBitmap = BitmapFactory.decodeFile(preprocessed.binarizedOcrFile.absolutePath)
            ?: cleanBitmap

        try {
            lastWordProgressPercent = 0
            api.setPageSegMode(TessBaseAPI.PageSegMode.PSM_AUTO)
            // Preserve inter-word spaces & Ethiopic wordspaces accurately
            api.setVariable("preserve_interword_spaces", "1")

            api.setImage(binaryBitmap)

            // Trigger full recognition pass (getUTF8Text populates ResultIterator)
            val fallbackFullText = api.utF8Text ?: ""
            val meanConfidence = api.meanConfidence().toFloat()

            val nonTextRects = extractCandidateNonTextRegions(api, fallbackFullText, binaryBitmap.width, binaryBitmap.height)
            val rawBlocks = extractStructuredBlocks(api, fallbackFullText, binaryBitmap.width, binaryBitmap.height)

            api.clear()

            fontAndLayoutAnalyzer.analyzePage(
                pageIndex = pageIndex,
                cleanPageBitmap = cleanBitmap,
                binarizedBitmap = binaryBitmap,
                rawBlocks = rawBlocks,
                nonTextRegionsPx = nonTextRects,
                detectedSkewDegrees = preprocessed.detectedSkewDegrees,
                meanConfidence = meanConfidence,
                figuresOutputDir = figuresOutputDir,
                isLowResolution = preprocessed.isLowResolution,
                wasDownsampledForLowMemory = preprocessed.wasDownsampledForLowMemory
            )
        } finally {
            if (binaryBitmap !== cleanBitmap && !binaryBitmap.isRecycled) {
                binaryBitmap.recycle()
            }
            if (!cleanBitmap.isRecycled) {
                cleanBitmap.recycle()
            }
        }
    }

    suspend fun release() = engineMutex.withLock {
        runCatching { tessApi?.recycle() }
        tessApi = null
        initializedLangSpec = null
    }

    private fun getOrInitApi(
        dataPath: String,
        langSpec: String,
        onProgress: ((Int) -> Unit)?
    ): TessBaseAPI {
        val existing = tessApi
        if (existing != null && initializedLangSpec == langSpec) {
            return existing
        }

        existing?.recycle()
        val newApi = TessBaseAPI { progressValues ->
            val pct = progressValues?.percent ?: 0
            lastWordProgressPercent = pct
            onProgress?.invoke(pct)
        }

        val ok = newApi.init(dataPath, langSpec, TessBaseAPI.OEM_LSTM_ONLY)
        if (!ok) {
            newApi.recycle()
            throw OcrAppError.ModelInitializationException(
                "Tesseract failed to initialize language '$langSpec' at $dataPath"
            )
        }
        tessApi = newApi
        initializedLangSpec = langSpec
        return newApi
    }

    /**
     * Walks Tesseract's `ResultIterator` at `RIL_WORD` level while tracking `RIL_PARA` and
     * `RIL_TEXTLINE` boundaries so every paragraph, line, and word carries exact pixel coordinates.
     */
    private fun extractStructuredBlocks(
        api: TessBaseAPI,
        fallbackFullText: String,
        pageW: Int,
        pageH: Int
    ): List<RawOcrBlock> {
        val iterator = api.resultIterator ?: return buildFallbackSingleBlock(fallbackFullText, pageW, pageH)
        val blocks = mutableListOf<RawOcrBlock>()

        try {
            iterator.begin()

            var currentParaRect: Rect? = null
            var currentParaConfSum = 0f
            var currentParaWordCount = 0
            var currentLines = mutableListOf<RawOcrLine>()

            var currentLineRect: Rect? = null
            var currentLineWords = mutableListOf<RawOcrWord>()
            var currentLineConfSum = 0f

            fun flushLine() {
                if (currentLineWords.isNotEmpty() && currentLineRect != null) {
                    val joinedLine = joinWordsWithEthiopicSpacing(currentLineWords)
                    val avgConf = currentLineConfSum / currentLineWords.size
                    currentLines.add(
                        RawOcrLine(
                            bboxPx = Rect(currentLineRect!!),
                            text = joinedLine,
                            confidence = avgConf,
                            words = currentLineWords.toList()
                        )
                    )
                }
                currentLineRect = null
                currentLineWords = mutableListOf()
                currentLineConfSum = 0f
            }

            fun flushPara() {
                flushLine()
                if (currentLines.isNotEmpty() && currentParaRect != null) {
                    val avgConf = if (currentParaWordCount > 0) {
                        currentParaConfSum / currentParaWordCount
                    } else {
                        currentLines.map { it.confidence }.average().toFloat()
                    }
                    blocks.add(
                        RawOcrBlock(
                            bboxPx = Rect(currentParaRect!!),
                            confidence = avgConf,
                            lines = currentLines.toList()
                        )
                    )
                }
                currentParaRect = null
                currentParaConfSum = 0f
                currentParaWordCount = 0
                currentLines = mutableListOf()
            }

            var hasMore = true
            var isFirstIteration = true

            while (hasMore) {
                if (!isFirstIteration) {
                    hasMore = iterator.next(PageIteratorLevel.RIL_WORD)
                    if (!hasMore) break
                }
                isFirstIteration = false

                if (iterator.isAtBeginningOf(PageIteratorLevel.RIL_PARA) && currentLines.isNotEmpty()) {
                    flushPara()
                } else if (iterator.isAtBeginningOf(PageIteratorLevel.RIL_TEXTLINE) && currentLineWords.isNotEmpty()) {
                    flushLine()
                }

                val wordText = iterator.getUTF8Text(PageIteratorLevel.RIL_WORD)?.trim().orEmpty()
                if (wordText.isNotEmpty()) {
                    val wordBox = safeRect(iterator.getBoundingBox(PageIteratorLevel.RIL_WORD), pageW, pageH)
                    val wordConf = iterator.confidence(PageIteratorLevel.RIL_WORD).coerceIn(0f, 100f)

                    if (currentParaRect == null) {
                        currentParaRect = safeRect(iterator.getBoundingBox(PageIteratorLevel.RIL_PARA), pageW, pageH)
                    } else {
                        currentParaRect?.union(wordBox)
                    }

                    if (currentLineRect == null) {
                        currentLineRect = safeRect(iterator.getBoundingBox(PageIteratorLevel.RIL_TEXTLINE), pageW, pageH)
                    } else {
                        currentLineRect?.union(wordBox)
                    }

                    currentLineWords.add(
                        RawOcrWord(
                            bboxPx = wordBox,
                            text = wordText,
                            confidence = wordConf
                        )
                    )
                    currentLineConfSum += wordConf
                    currentParaConfSum += wordConf
                    currentParaWordCount++
                }
            }

            flushPara()
        } finally {
            runCatching { iterator.delete() }
        }

        if (blocks.isEmpty() && fallbackFullText.isNotBlank()) {
            return buildFallbackSingleBlock(fallbackFullText, pageW, pageH)
        }
        return blocks
    }

    /**
     * Inspects `api.regions` (Leptonica `Pixa` layout regions) to find large graphical / figure boxes
     * that are not covered by recognized text blocks.
     */
    private fun extractCandidateNonTextRegions(
        api: TessBaseAPI,
        fullText: String,
        pageW: Int,
        pageH: Int
    ): List<Rect> {
        val rects = mutableListOf<Rect>()
        val regions = runCatching { api.regions }.getOrNull() ?: return rects
        try {
            val boxRects = runCatching { regions.boxRects }.getOrNull()
            if (boxRects != null) {
                for (r in boxRects) {
                    if (r.width() > pageW * 0.14f && r.height() > pageH * 0.10f) {
                        rects.add(Rect(r))
                    }
                }
            }
        } finally {
            runCatching { regions.recycle() }
        }
        return rects
    }

    private fun joinWordsWithEthiopicSpacing(words: List<RawOcrWord>): String {
        if (words.isEmpty()) return ""
        val sb = StringBuilder()
        for (i in words.indices) {
            val w = words[i].text
            if (w.isEmpty()) continue
            if (sb.isNotEmpty()) {
                val prevChar = sb.last()
                val firstChar = w.first()
                // Avoid double spaces around Ethiopic wordspace `፡` when a book uses explicit `፡`
                if (prevChar != '፡' && firstChar != '፡' && firstChar != '።' && firstChar != '፣' && firstChar != '፤') {
                    sb.append(' ')
                }
            }
            sb.append(w)
        }
        return sb.toString()
    }

    private fun safeRect(box: IntArray?, pageW: Int, pageH: Int): Rect {
        if (box == null || box.size < 4) {
            return Rect(0, 0, pageW, pageH)
        }
        val l = box[0].coerceIn(0, pageW - 1)
        val t = box[1].coerceIn(0, pageH - 1)
        val r = box[2].coerceIn(l + 1, pageW)
        val b = box[3].coerceIn(t + 1, pageH)
        return Rect(l, t, r, b)
    }

    private fun buildFallbackSingleBlock(text: String, pageW: Int, pageH: Int): List<RawOcrBlock> {
        val cleaned = EthiopicTextNormalizer.normalizeRecognizedText(text)
        if (cleaned.isBlank()) return emptyList()
        val padX = (pageW * 0.08f).toInt()
        val padY = (pageH * 0.08f).toInt()
        val rawLines = cleaned.lines().filter { it.isNotBlank() }
        val stepH = ((pageH - 2 * padY) / rawLines.size.coerceAtLeast(1)).coerceAtLeast(18)

        val lines = rawLines.mapIndexed { idx, lineStr ->
            val top = (padY + idx * stepH).coerceAtMost(pageH - 10)
            val bottom = (top + (stepH * 0.78f).toInt()).coerceAtMost(pageH)
            val rect = Rect(padX, top, pageW - padX, bottom)
            RawOcrLine(
                bboxPx = rect,
                text = lineStr,
                confidence = 75f,
                words = listOf(RawOcrWord(rect, lineStr, 75f))
            )
        }
        return listOf(
            RawOcrBlock(
                bboxPx = Rect(padX, padY, pageW - padX, pageH - padY),
                confidence = 75f,
                lines = lines
            )
        )
    }
}
