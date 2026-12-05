package com.amharic.ocr.data.repository

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.amharic.ocr.data.local.AppDatabase
import com.amharic.ocr.data.local.BookPageEntity
import com.amharic.ocr.data.local.BookProjectEntity
import com.amharic.ocr.export.DocxBookExporter
import com.amharic.ocr.export.PdfBookExporter
import com.amharic.ocr.export.ScopedStorageExportHelper
import com.amharic.ocr.ingestion.PageImagePreprocessor
import com.amharic.ocr.ingestion.PdfBookPageRenderer
import com.amharic.ocr.model.DocumentTextBlock
import com.amharic.ocr.model.ExportFormat
import com.amharic.ocr.model.OcrAppError
import com.amharic.ocr.model.PageLayoutDocument
import com.amharic.ocr.model.PageProcessingStatus
import com.amharic.ocr.model.PageRangeParser
import com.amharic.ocr.model.PageStyleOverride
import com.amharic.ocr.model.PreprocessingConfig
import com.amharic.ocr.model.ProjectStatus
import com.amharic.ocr.model.SourceType
import com.amharic.ocr.ocr.AmharicTesseractEngine
import com.amharic.ocr.worker.BookOcrBatchWorker
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

/**
 * Coordinates project creation, page ingestion, batch background OCR execution, user text/font
 * review edits, and Word (`.docx`) / PDF (`.pdf`) exports.
 */
class BookOcrRepository(
    private val context: Context,
    private val database: AppDatabase,
    val preprocessor: PageImagePreprocessor,
    val pdfRenderer: PdfBookPageRenderer,
    val ocrEngine: AmharicTesseractEngine,
    val docxExporter: DocxBookExporter,
    val pdfExporter: PdfBookExporter,
    val storageHelper: ScopedStorageExportHelper
) {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun observeProjects(): Flow<List<BookProjectEntity>> = database.projectDao().observeAllProjects()

    fun observeProject(projectId: String): Flow<BookProjectEntity?> = database.projectDao().observeProject(projectId)

    fun observePages(projectId: String): Flow<List<BookPageEntity>> = database.pageDao().observePagesForProject(projectId)

    suspend fun getProject(projectId: String): BookProjectEntity? = database.projectDao().getProject(projectId)

    suspend fun getPages(projectId: String): List<BookPageEntity> = database.pageDao().getPagesForProject(projectId)

    fun decodeLayout(layoutJson: String?): PageLayoutDocument? {
        if (layoutJson.isNullOrBlank()) return null
        return runCatching { json.decodeFromString<PageLayoutDocument>(layoutJson) }.getOrNull()
    }

    fun encodeLayout(doc: PageLayoutDocument): String = json.encodeToString(doc)

    fun decodePreprocessingConfig(configJson: String?): PreprocessingConfig {
        if (configJson.isNullOrBlank()) return PreprocessingConfig()
        return runCatching { json.decodeFromString<PreprocessingConfig>(configJson) }.getOrDefault(PreprocessingConfig())
    }

    /**
     * Creates a new Book OCR project from one or more gallery/camera image URIs or local files.
     */
    suspend fun createImageProject(
        title: String?,
        imageUris: List<Uri>,
        sourceType: SourceType,
        config: PreprocessingConfig = PreprocessingConfig()
    ): BookProjectEntity = withContext(Dispatchers.IO) {
        if (imageUris.isEmpty()) {
            throw OcrAppError.CorruptedDocumentException("No images were selected.")
        }

        val projectId = UUID.randomUUID().toString()
        val projectDir = getProjectDir(projectId)
        val rawDir = File(projectDir, "raw").apply { mkdirs() }

        val resolvedTitle = title?.takeIf { it.isNotBlank() }
            ?: resolveDisplayName(imageUris.first())?.substringBeforeLast('.')
            ?: "Amharic Scan"

        val pages = imageUris.mapIndexed { idx, uri ->
            val destFile = File(rawDir, "raw_page_${idx}.jpg")
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(destFile).use { output ->
                    input.copyTo(output, bufferSize = 64 * 1024)
                }
            } ?: throw OcrAppError.CorruptedDocumentException("Unable to read selected image #${idx + 1}.")

            BookPageEntity(
                id = "${projectId}_p$idx",
                projectId = projectId,
                pageIndex = idx,
                status = PageProcessingStatus.PENDING,
                rawImagePath = destFile.absolutePath
            )
        }

        val project = BookProjectEntity(
            id = projectId,
            title = resolvedTitle,
            sourceType = sourceType,
            sourceUriString = imageUris.first().toString(),
            totalPages = pages.size,
            processedPages = 0,
            status = ProjectStatus.QUEUED,
            preprocessingConfigJson = json.encodeToString(config)
        )

        database.projectDao().upsertProject(project)
        database.pageDao().upsertPages(pages)
        BookOcrBatchWorker.enqueue(context, projectId)
        project
    }

    /**
     * Appends newly captured camera pages to an existing project and queues them for OCR.
     */
    suspend fun appendCapturedImageFile(
        projectId: String?,
        capturedFile: File,
        config: PreprocessingConfig = PreprocessingConfig()
    ): BookProjectEntity = withContext(Dispatchers.IO) {
        val existing = projectId?.let { database.projectDao().getProject(it) }
        if (existing == null) {
            val newProjectId = UUID.randomUUID().toString()
            val rawDir = File(getProjectDir(newProjectId), "raw").apply { mkdirs() }
            val savedRaw = File(rawDir, "raw_page_0.jpg")
            capturedFile.copyTo(savedRaw, overwrite = true)

            val project = BookProjectEntity(
                id = newProjectId,
                title = "Camera Book Scan",
                sourceType = SourceType.CAMERA_SCAN,
                sourceUriString = null,
                totalPages = 1,
                processedPages = 0,
                status = ProjectStatus.QUEUED,
                preprocessingConfigJson = json.encodeToString(config)
            )
            val page = BookPageEntity(
                id = "${newProjectId}_p0",
                projectId = newProjectId,
                pageIndex = 0,
                status = PageProcessingStatus.PENDING,
                rawImagePath = savedRaw.absolutePath
            )
            database.projectDao().upsertProject(project)
            database.pageDao().upsertPage(page)
            BookOcrBatchWorker.enqueue(context, newProjectId)
            return@withContext project
        } else {
            val currentPages = database.pageDao().getPagesForProject(existing.id)
            val nextIdx = currentPages.size
            val rawDir = File(getProjectDir(existing.id), "raw").apply { mkdirs() }
            val savedRaw = File(rawDir, "raw_page_$nextIdx.jpg")
            capturedFile.copyTo(savedRaw, overwrite = true)

            val page = BookPageEntity(
                id = "${existing.id}_p$nextIdx",
                projectId = existing.id,
                pageIndex = nextIdx,
                status = PageProcessingStatus.PENDING,
                rawImagePath = savedRaw.absolutePath
            )
            val updatedProject = existing.copy(
                totalPages = nextIdx + 1,
                status = ProjectStatus.QUEUED,
                updatedAtEpochMs = System.currentTimeMillis()
            )
            database.pageDao().upsertPage(page)
            database.projectDao().updateProject(updatedProject)
            BookOcrBatchWorker.enqueue(context, existing.id)
            return@withContext updatedProject
        }
    }

    /**
     * Imports a scanned / image-based PDF book (50–300+ pages), verifies password/integrity,
     * pre-populates the page queue, and starts background batch processing.
     */
    suspend fun createPdfBookProject(
        pdfUri: Uri,
        password: String? = null,
        config: PreprocessingConfig = PreprocessingConfig()
    ): BookProjectEntity = withContext(Dispatchers.IO) {
        val projectId = UUID.randomUUID().toString()
        val projectDir = getProjectDir(projectId)
        val localPdf = File(projectDir, "source_book.pdf")

        try {
            val metadata = pdfRenderer.importAndInspectPdf(pdfUri, localPdf, password)
            val bookTitle = resolveDisplayName(pdfUri)?.substringBeforeLast('.')
                ?.takeIf { it.isNotBlank() }
                ?: "Scanned Amharic Book"

            val pages = (0 until metadata.pageCount).map { idx ->
                BookPageEntity(
                    id = "${projectId}_p$idx",
                    projectId = projectId,
                    pageIndex = idx,
                    status = PageProcessingStatus.PENDING
                )
            }

            val project = BookProjectEntity(
                id = projectId,
                title = bookTitle,
                sourceType = SourceType.SCANNED_PDF_BOOK,
                sourceUriString = pdfUri.toString(),
                localPdfPath = localPdf.absolutePath,
                pdfPassword = password,
                totalPages = metadata.pageCount,
                processedPages = 0,
                status = ProjectStatus.QUEUED,
                preprocessingConfigJson = json.encodeToString(config)
            )

            database.projectDao().upsertProject(project)
            // Insert in chunks of 100 so even 500-page PDFs insert smoothly
            pages.chunked(100).forEach { chunk ->
                database.pageDao().upsertPages(chunk)
            }

            BookOcrBatchWorker.enqueue(context, projectId)
            project
        } catch (e: Exception) {
            projectDir.deleteRecursively()
            throw e
        }
    }

    /**
     * Executes page-by-page PDF rendering, preprocessing, Amharic OCR, and font/layout analysis
     * for all pending/error pages in [projectId]. Safe to resume after pause/cancellation!
     */
    suspend fun processPendingPagesForProject(
        projectId: String,
        onProgress: suspend (currentPageOneBased: Int, totalPages: Int, stageLabel: String) -> Unit
    ) = withContext(Dispatchers.IO) {
        val project = database.projectDao().getProject(projectId) ?: return@withContext
        val config = decodePreprocessingConfig(project.preprocessingConfigJson)
        val pages = database.pageDao().getPagesForProject(projectId)
        val total = pages.size.coerceAtLeast(1)

        val projectDir = getProjectDir(projectId)
        val pagesOutDir = File(projectDir, "pages").apply { mkdirs() }
        val figuresOutDir = File(projectDir, "figures").apply { mkdirs() }

        database.projectDao().updateProgress(
            projectId = projectId,
            status = ProjectStatus.PROCESSING,
            processedPages = database.pageDao().countCompletedPages(projectId),
            errorMessage = null
        )

        val pdfSession = if (project.sourceType == SourceType.SCANNED_PDF_BOOK && project.localPdfPath != null) {
            pdfRenderer.openSession(File(project.localPdfPath), project.pdfPassword)
        } else {
            null
        }

        try {
            for (page in pages) {
                ensureActive()

                if (page.status == PageProcessingStatus.COMPLETED || page.status == PageProcessingStatus.EDITED) {
                    continue
                }

                val oneBased = page.pageIndex + 1
                onProgress(oneBased, total, "Preprocessing page $oneBased of $total...")

                database.pageDao().updatePage(
                    page.copy(
                        status = PageProcessingStatus.PREPROCESSING,
                        errorMessage = null,
                        updatedAtEpochMs = System.currentTimeMillis()
                    )
                )

                try {
                    val pageSubDir = File(pagesOutDir, "p_${page.pageIndex}").apply { mkdirs() }

                    val preprocessed = if (pdfSession != null) {
                        val rendered = pdfSession.renderPage(page.pageIndex, config.targetRenderDpi)
                        try {
                            preprocessor.preprocessRenderedBitmap(
                                inputBitmap = rendered.bitmap,
                                pageIndex = page.pageIndex,
                                outputDir = pageSubDir,
                                config = config,
                                wasDownsampledForLowMemory = rendered.wasDownsampledForMemory
                            )
                        } finally {
                            // Explicitly recycle PDF bitmap right away to keep memory flat across 300+ pages
                            if (!rendered.bitmap.isRecycled) {
                                rendered.bitmap.recycle()
                            }
                        }
                    } else {
                        val rawFile = page.rawImagePath?.let(::File)
                        preprocessor.preprocessUriOrFile(
                            sourceUri = null,
                            sourceFile = rawFile,
                            pageIndex = page.pageIndex,
                            outputDir = pageSubDir,
                            config = config
                        )
                    }

                    ensureActive()
                    onProgress(
                        oneBased,
                        total,
                        "Recognizing ${config.languageMode.shortBadge} text — page $oneBased of $total..."
                    )

                    database.pageDao().updatePage(
                        page.copy(
                            status = PageProcessingStatus.RECOGNIZING,
                            processedImagePath = preprocessed.processedImageFile.absolutePath,
                            binarizedImagePath = preprocessed.binarizedOcrFile.absolutePath,
                            thumbnailPath = preprocessed.thumbnailFile.absolutePath,
                            widthPx = preprocessed.widthPx,
                            heightPx = preprocessed.heightPx,
                            detectedSkewDeg = preprocessed.detectedSkewDegrees
                        )
                    )

                    val layoutDoc = ocrEngine.recognizeAndAnalyzePage(
                        preprocessed = preprocessed,
                        pageIndex = page.pageIndex,
                        languageMode = config.languageMode,
                        figuresOutputDir = figuresOutDir
                    )

                    val completedPage = page.copy(
                        status = PageProcessingStatus.COMPLETED,
                        processedImagePath = preprocessed.processedImageFile.absolutePath,
                        binarizedImagePath = preprocessed.binarizedOcrFile.absolutePath,
                        thumbnailPath = preprocessed.thumbnailFile.absolutePath,
                        widthPx = preprocessed.widthPx,
                        heightPx = preprocessed.heightPx,
                        detectedSkewDeg = preprocessed.detectedSkewDegrees,
                        confidence = layoutDoc.meanConfidence,
                        detectedFontFamily = layoutDoc.dominantFontStyle.fontFamily,
                        estimatedFontSizePt = layoutDoc.dominantFontStyle.estimatedFontSizePt,
                        plainTextPreview = layoutDoc.fullPlainText().take(300),
                        layoutJson = encodeLayout(layoutDoc),
                        warningMessage = layoutDoc.qualityWarning,
                        errorMessage = null,
                        updatedAtEpochMs = System.currentTimeMillis()
                    )
                    database.pageDao().updatePage(completedPage)

                    val doneCount = database.pageDao().countCompletedPages(projectId)
                    database.projectDao().updateProgress(
                        projectId = projectId,
                        status = ProjectStatus.PROCESSING,
                        processedPages = doneCount
                    )
                } catch (ce: CancellationException) {
                    ocrEngine.requestStopCurrentPage()
                    throw ce
                } catch (pageErr: Exception) {
                    database.pageDao().updatePage(
                        page.copy(
                            status = PageProcessingStatus.ERROR,
                            errorMessage = pageErr.message ?: "Failed to recognize page $oneBased",
                            updatedAtEpochMs = System.currentTimeMillis()
                        )
                    )
                }
            }

            val finalDone = database.pageDao().countCompletedPages(projectId)
            val finalStatus = if (finalDone > 0) ProjectStatus.READY_FOR_REVIEW else ProjectStatus.FAILED
            val currentProj = database.projectDao().getProject(projectId)
            if (currentProj != null) {
                val allLayouts = database.pageDao().getPagesForProject(projectId).mapNotNull { decodeLayout(it.layoutJson) }
                val bookDominantFont = allLayouts
                    .groupingBy { it.dominantFontStyle.fontFamily }
                    .eachCount()
                    .maxByOrNull { it.value }?.key ?: currentProj.defaultFontFamily

                database.projectDao().updateProject(
                    currentProj.copy(
                        processedPages = finalDone,
                        status = finalStatus,
                        defaultFontFamily = bookDominantFont,
                        updatedAtEpochMs = System.currentTimeMillis()
                    )
                )
            }
        } catch (ce: CancellationException) {
            val doneCount = database.pageDao().countCompletedPages(projectId)
            database.projectDao().updateProgress(
                projectId = projectId,
                status = ProjectStatus.PAUSED_CANCELLED,
                processedPages = doneCount,
                errorMessage = "Batch processing paused at page ${doneCount + 1} of $total."
            )
            throw ce
        } finally {
            runCatching { pdfSession?.close() }
        }
    }

    /**
     * Saves user text edits for a specific paragraph block on a page during in-app review.
     */
    suspend fun updateBlockText(
        pageId: String,
        blockId: String,
        updatedText: String
    ) = withContext(Dispatchers.IO) {
        val page = database.pageDao().getPageById(pageId) ?: return@withContext
        val layout = decodeLayout(page.layoutJson) ?: return@withContext

        val updatedBlocks = layout.textBlocks.map { block ->
            if (block.id == blockId) {
                val newScript = com.amharic.ocr.ocr.EthiopicTextNormalizer.detectDominantScript(
                    updatedText,
                    fallback = block.dominantScript
                )
                val newRtl = com.amharic.ocr.ocr.EthiopicTextNormalizer.isPredominantlyRtl(updatedText)
                block.copy(text = updatedText, dominantScript = newScript, isRtl = newRtl)
            } else {
                block
            }
        }
        val updatedLayout = layout.copy(textBlocks = updatedBlocks)
        database.pageDao().updatePage(
            page.copy(
                status = PageProcessingStatus.EDITED,
                plainTextPreview = updatedLayout.fullPlainText().take(300),
                layoutJson = encodeLayout(updatedLayout),
                updatedAtEpochMs = System.currentTimeMillis()
            )
        )
    }

    /**
     * Updates the entire plain text of a page when the user edits in "Full Page Text" mode,
     * preserving existing paragraph styling or creating a styled body block if previously empty.
     */
    suspend fun updateFullPageText(
        pageId: String,
        fullPageText: String
    ) = withContext(Dispatchers.IO) {
        val page = database.pageDao().getPageById(pageId) ?: return@withContext
        val layout = decodeLayout(page.layoutJson) ?: PageLayoutDocument(
            pageIndex = page.pageIndex,
            sourceWidthPx = page.widthPx.coerceAtLeast(1200),
            sourceHeightPx = page.heightPx.coerceAtLeast(1600)
        )

        val paragraphs = fullPageText.split(Regex("\\n\\s*\\n")).map { it.trim() }.filter { it.isNotEmpty() }
        val existingOrdered = layout.textBlocks.sortedBy { it.readingOrder }

        val rebuiltBlocks = if (paragraphs.size == existingOrdered.size && existingOrdered.isNotEmpty()) {
            existingOrdered.mapIndexed { idx, blk -> blk.copy(text = paragraphs[idx]) }
        } else {
            val templateStyle = layout.dominantFontStyle
            paragraphs.mapIndexed { idx, paraText ->
                val detectedScript = com.amharic.ocr.ocr.EthiopicTextNormalizer.detectDominantScript(
                    paraText,
                    fallback = layout.dominantScript
                )
                val isRtlPara = com.amharic.ocr.ocr.EthiopicTextNormalizer.isPredominantlyRtl(paraText)
                val existingMatch = existingOrdered.getOrNull(idx)
                existingMatch?.copy(
                    readingOrder = idx,
                    text = paraText,
                    dominantScript = detectedScript,
                    isRtl = isRtlPara
                ) ?: DocumentTextBlock(
                    id = "p${page.pageIndex}_edit_$idx",
                    readingOrder = idx,
                    columnIndex = 0,
                    role = com.amharic.ocr.model.BlockRole.BODY,
                    alignment = if (isRtlPara) {
                        com.amharic.ocr.model.ParagraphAlignment.RIGHT
                    } else {
                        com.amharic.ocr.model.ParagraphAlignment.JUSTIFIED
                    },
                    bbox = com.amharic.ocr.model.NormalizedRect(
                        left = layout.margins.left,
                        top = (layout.margins.top + idx * 0.12f).coerceAtMost(0.85f),
                        right = 1f - layout.margins.right,
                        bottom = (layout.margins.top + (idx + 1) * 0.12f).coerceAtMost(0.92f)
                    ),
                    text = paraText,
                    confidence = 100f,
                    style = templateStyle,
                    dominantScript = detectedScript,
                    isRtl = isRtlPara
                )
            }
        }

        val updatedLayout = layout.copy(textBlocks = rebuiltBlocks)
        database.pageDao().updatePage(
            page.copy(
                status = PageProcessingStatus.EDITED,
                plainTextPreview = updatedLayout.fullPlainText().take(300),
                layoutJson = encodeLayout(updatedLayout),
                updatedAtEpochMs = System.currentTimeMillis()
            )
        )
    }

    /**
     * Applies manual font family, stroke weight, font size, alignment, or line-spacing overrides
     * either to a single page or across every page in the book.
     */
    suspend fun applyStyleOverride(
        projectId: String,
        targetPageId: String?,
        override: PageStyleOverride,
        applyToAllPages: Boolean
    ) = withContext(Dispatchers.IO) {
        val pagesToUpdate = if (applyToAllPages || targetPageId == null) {
            database.pageDao().getPagesForProject(projectId)
        } else {
            listOfNotNull(database.pageDao().getPageById(targetPageId))
        }

        val modified = pagesToUpdate.mapNotNull { page ->
            val layout = decodeLayout(page.layoutJson) ?: return@mapNotNull null
            val newLayout = layout.copy(styleOverride = override)
            page.copy(
                detectedFontFamily = override.fontFamilyOverride ?: layout.dominantFontStyle.fontFamily,
                estimatedFontSizePt = override.baseFontSizePtOverride
                    ?: (layout.dominantFontStyle.estimatedFontSizePt * override.fontSizeScale),
                layoutJson = encodeLayout(newLayout),
                updatedAtEpochMs = System.currentTimeMillis()
            )
        }

        if (modified.isNotEmpty()) {
            database.pageDao().upsertPages(modified)
        }

        if (applyToAllPages) {
            val proj = database.projectDao().getProject(projectId)
            if (proj != null) {
                database.projectDao().updateProject(
                    proj.copy(
                        defaultFontFamily = override.fontFamilyOverride ?: proj.defaultFontFamily,
                        globalStyleOverrideJson = json.encodeToString(override),
                        updatedAtEpochMs = System.currentTimeMillis()
                    )
                )
            }
        }
    }

    /**
     * Generates the requested `.docx` or `.pdf` document in private storage (`files/exports/`)
     * for either the entire book (`selectedPageIndices == null`) or an explicit set of 1, 2, or N
     * selected pages (`selectedPageIndices != null`), and updates the project's last-exported path.
     */
    suspend fun exportProject(
        projectId: String,
        format: ExportFormat,
        selectedPageIndices: Set<Int>? = null,
        onPageProgress: ((Int, Int) -> Unit)? = null
    ): File = withContext(Dispatchers.IO) {
        val project = database.projectDao().getProject(projectId)
            ?: throw OcrAppError.CorruptedDocumentException("Project not found.")
        val allPages = database.pageDao().getPagesForProject(projectId)
        val filteredPages = if (selectedPageIndices != null) {
            allPages.filter { it.pageIndex in selectedPageIndices }
        } else {
            allPages
        }
        val layouts = filteredPages.mapNotNull { decodeLayout(it.layoutJson) }

        if (layouts.isEmpty()) {
            val msg = if (selectedPageIndices != null) {
                "None of the selected page(s) have finished OCR recognition yet."
            } else {
                "No recognized pages available to export yet."
            }
            throw OcrAppError.CorruptedDocumentException(msg)
        }

        val exportsDir = File(context.filesDir, "exports").apply { mkdirs() }
        val baseSafeTitle = storageHelper.sanitizeFileName(project.title, format.extension)
            .substringBeforeLast('.')
        val pageTag = if (selectedPageIndices != null && selectedPageIndices.isNotEmpty()) {
            "_" + PageRangeParser.formatZeroBasedIndicesCompact(selectedPageIndices)
        } else {
            ""
        }
        val suffix = when (format) {
            ExportFormat.DOCX -> ""
            ExportFormat.PDF_RECONSTRUCTED -> "_Reconstructed"
            ExportFormat.PDF_SANDWICH_HYBRID -> "_SearchableScan"
        }
        val outFile = File(exportsDir, "${baseSafeTitle}${pageTag}${suffix}.${format.extension}")
        val exportTitle = if (selectedPageIndices != null && selectedPageIndices.isNotEmpty()) {
            "${project.title} — ${PageRangeParser.formatZeroBasedIndicesCompact(selectedPageIndices).replace('_', ' ')}"
        } else {
            project.title
        }

        when (format) {
            ExportFormat.DOCX -> {
                docxExporter.exportBookToDocx(
                    bookTitle = exportTitle,
                    pages = layouts,
                    outputFile = outFile,
                    embedTrueTypeFonts = true,
                    onPageProgress = onPageProgress
                )
                database.projectDao().updateProject(
                    project.copy(
                        lastExportedDocxPath = outFile.absolutePath,
                        updatedAtEpochMs = System.currentTimeMillis()
                    )
                )
            }
            ExportFormat.PDF_RECONSTRUCTED -> {
                pdfExporter.exportBookToPdf(
                    bookTitle = exportTitle,
                    pages = layouts,
                    includeBackgroundScan = false,
                    outputFile = outFile,
                    onPageProgress = onPageProgress
                )
                database.projectDao().updateProject(
                    project.copy(
                        lastExportedPdfPath = outFile.absolutePath,
                        updatedAtEpochMs = System.currentTimeMillis()
                    )
                )
            }
            ExportFormat.PDF_SANDWICH_HYBRID -> {
                val scanMap = filteredPages.associate { it.pageIndex to it.processedImagePath }
                pdfExporter.exportBookToPdf(
                    bookTitle = exportTitle,
                    pages = layouts,
                    cleanPageImagePaths = scanMap,
                    includeBackgroundScan = true,
                    outputFile = outFile,
                    onPageProgress = onPageProgress
                )
                database.projectDao().updateProject(
                    project.copy(
                        lastExportedPdfPath = outFile.absolutePath,
                        updatedAtEpochMs = System.currentTimeMillis()
                    )
                )
            }
        }

        outFile
    }

    suspend fun deleteProject(projectId: String) = withContext(Dispatchers.IO) {
        database.projectDao().deleteProject(projectId)
        getProjectDir(projectId).deleteRecursively()
    }

    fun cancelBatchQueue(projectId: String) {
        ocrEngine.requestStopCurrentPage()
        BookOcrBatchWorker.cancel(context, projectId)
    }

    fun resumeBatchQueue(projectId: String) {
        BookOcrBatchWorker.enqueue(context, projectId)
    }

    fun getProjectDir(projectId: String): File =
        File(File(context.filesDir, "projects"), projectId).apply { mkdirs() }

    private fun resolveDisplayName(uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                }
        }.getOrNull()
    }
}
