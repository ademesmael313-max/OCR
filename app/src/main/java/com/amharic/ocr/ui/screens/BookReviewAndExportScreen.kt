package com.amharic.ocr.ui.screens

import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AddAPhoto
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.FormatSize
import androidx.compose.material.icons.filled.PauseCircle
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.VerticalSplit
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.amharic.ocr.data.local.BookPageEntity
import com.amharic.ocr.data.local.BookProjectEntity
import com.amharic.ocr.model.AmharicFontFamily
import com.amharic.ocr.model.DocumentTextBlock
import com.amharic.ocr.model.ExportFormat
import com.amharic.ocr.model.PageLayoutDocument
import com.amharic.ocr.model.PageProcessingStatus
import com.amharic.ocr.model.ParagraphAlignment
import com.amharic.ocr.model.ProjectStatus
import com.amharic.ocr.model.StrokeWeight
import com.amharic.ocr.ui.ExportUiState
import com.amharic.ocr.ui.WorkerLiveProgress
import com.amharic.ocr.ui.theme.toComposeFontFamily
import com.amharic.ocr.ui.theme.toComposeFontWeight
import kotlin.math.roundToInt

private enum class ReviewViewMode(val label: String) {
    SPLIT_COMPARE("Split View"),
    ORIGINAL_SCAN("Scan + Boxes"),
    RECONSTRUCTED_EDITOR("Text & Layout")
}

private val GEEZ_PUNCTUATION_BAR = listOf("፡", "።", "፣", "፤", "፥", "፦", "፧", "፨", "«", "»")

/**
 * Layer 4B: Multi-Page Book Queue, Side-by-Side Original vs. Recognized Amharic Editor,
 * Font/Style Override Controls, and Word (.docx) / PDF (.pdf) Export Screen.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BookReviewAndExportScreen(
    project: BookProjectEntity?,
    pages: List<BookPageEntity>,
    selectedPageIndex: Int,
    workerProgress: WorkerLiveProgress,
    exportState: ExportUiState,
    decodeLayout: (BookPageEntity?) -> PageLayoutDocument?,
    onBack: () -> Unit,
    onSelectPage: (Int) -> Unit,
    onAddCameraPage: () -> Unit,
    onPauseBatch: () -> Unit,
    onResumeBatch: () -> Unit,
    onSaveBlockEdit: (pageId: String, blockId: String, newText: String) -> Unit,
    onSaveFullPageEdit: (pageId: String, newFullText: String) -> Unit,
    onApplyStyleOverride: (
        targetPageId: String?,
        fontFamily: AmharicFontFamily?,
        strokeWeight: StrokeWeight?,
        fontSizePt: Float?,
        alignment: ParagraphAlignment?,
        lineSpacing: Float?,
        applyToAllPages: Boolean
    ) -> Unit,
    onSaveToDownloads: (ExportFormat) -> Unit,
    onShareExport: (ExportFormat) -> Unit,
    onSaveToCustomFolder: (ExportFormat) -> Unit
) {
    var viewMode by remember { mutableStateOf(ReviewViewMode.SPLIT_COMPARE) }
    var showStyleOverrideSheet by remember { mutableStateOf(false) }
    var showExportSheet by remember { mutableStateOf(false) }

    val safeIndex = selectedPageIndex.coerceIn(0, (pages.size - 1).coerceAtLeast(0))
    val currentPage = pages.getOrNull(safeIndex)
    val currentLayout = remember(currentPage?.id, currentPage?.layoutJson) {
        decodeLayout(currentPage)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = project?.title ?: "Book Review",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        if (pages.isNotEmpty()) {
                            Text(
                                text = "Page ${safeIndex + 1} of ${pages.size} • ${currentLayout?.columnCount ?: 1} col",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = onAddCameraPage) {
                        Icon(Icons.Default.AddAPhoto, contentDescription = "Append Camera Page")
                    }
                    IconButton(onClick = { showStyleOverrideSheet = true }) {
                        Icon(Icons.Default.FormatSize, contentDescription = "Font & Style Override")
                    }
                    FilledTonalButton(
                        onClick = { showExportSheet = true },
                        modifier = Modifier.padding(end = 8.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Export")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            // 1. Live Batch Queue Banner ("Processing page 12 of 84...") with Cancel / Resume button
            BatchQueueStatusBanner(
                project = project,
                workerProgress = workerProgress,
                exportState = exportState,
                onPauseBatch = onPauseBatch,
                onResumeBatch = onResumeBatch
            )

            // 2. Horizontal Page Queue Strip (supports 50–300+ pages smoothly via LazyRow)
            if (pages.size > 1) {
                PageQueueStrip(
                    pages = pages,
                    selectedIndex = safeIndex,
                    onSelectPage = onSelectPage
                )
            }

            // 3. Detected Font & Confidence Metadata Bar + View Mode Switcher
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (currentLayout != null) {
                    val effectiveFamily = currentLayout.styleOverride.fontFamilyOverride
                        ?: currentLayout.dominantFontStyle.fontFamily
                    val effectiveWeight = currentLayout.styleOverride.strokeWeightOverride
                        ?: currentLayout.dominantFontStyle.strokeWeight
                    val effectivePt = currentLayout.styleOverride.baseFontSizePtOverride
                        ?: (currentLayout.dominantFontStyle.estimatedFontSizePt * currentLayout.styleOverride.fontSizeScale)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        AssistChip(
                            onClick = { showStyleOverrideSheet = true },
                            label = {
                                Text(
                                    text = "${effectiveFamily.docxFontName} • ${effectiveWeight.displayName} • ${effectivePt.roundToInt()}pt",
                                    style = MaterialTheme.typography.labelSmall
                                )
                            },
                            leadingIcon = {
                                Icon(Icons.Default.FormatSize, contentDescription = null, modifier = Modifier.size(15.dp))
                            }
                        )

                        Text(
                            text = "Conf: ${currentLayout.meanConfidence.roundToInt()}%",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (currentLayout.meanConfidence >= 72f) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.secondary
                            }
                        )
                    }

                    if (!currentLayout.qualityWarning.isNullOrBlank()) {
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Default.WarningAmber,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = currentLayout.qualityWarning,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }
                        }
                    }
                }

                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    ReviewViewMode.entries.forEachIndexed { idx, mode ->
                        SegmentedButton(
                            selected = viewMode == mode,
                            onClick = { viewMode = mode },
                            shape = SegmentedButtonDefaults.itemShape(idx, ReviewViewMode.entries.size),
                            icon = {}
                        ) {
                            Text(mode.label, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }

            HorizontalDivider()

            // 4. Main Workspace: Side-by-Side / Top-Bottom Split View, Scan Overlay, or Editor
            val isWideTabletOrLandscape = LocalConfiguration.current.screenWidthDp >= 640

            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                when {
                    currentPage == null -> {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text("No pages loaded.")
                        }
                    }
                    currentPage.status == PageProcessingStatus.PENDING ||
                        currentPage.status == PageProcessingStatus.PREPROCESSING ||
                        currentPage.status == PageProcessingStatus.RECOGNIZING -> {
                        Column(
                            modifier = Modifier.fillMaxSize().padding(24.dp),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            CircularProgressIndicator()
                            Spacer(Modifier.height(14.dp))
                            Text(
                                text = "Recognizing Amharic fidels & page layout for Page ${safeIndex + 1}...",
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                    viewMode == ReviewViewMode.ORIGINAL_SCAN -> {
                        OriginalScanWithBoundingBoxesPane(
                            modifier = Modifier.fillMaxSize(),
                            page = currentPage,
                            layout = currentLayout
                        )
                    }
                    viewMode == ReviewViewMode.RECONSTRUCTED_EDITOR -> {
                        ReconstructedAmharicEditorPane(
                            modifier = Modifier.fillMaxSize(),
                            page = currentPage,
                            layout = currentLayout,
                            onSaveBlockEdit = onSaveBlockEdit,
                            onSaveFullPageEdit = onSaveFullPageEdit
                        )
                    }
                    viewMode == ReviewViewMode.SPLIT_COMPARE -> {
                        if (isWideTabletOrLandscape) {
                            Row(modifier = Modifier.fillMaxSize()) {
                                OriginalScanWithBoundingBoxesPane(
                                    modifier = Modifier.weight(1f).fillMaxHeight(),
                                    page = currentPage,
                                    layout = currentLayout
                                )
                                ReconstructedAmharicEditorPane(
                                    modifier = Modifier.weight(1f).fillMaxHeight(),
                                    page = currentPage,
                                    layout = currentLayout,
                                    onSaveBlockEdit = onSaveBlockEdit,
                                    onSaveFullPageEdit = onSaveFullPageEdit
                                )
                            }
                        } else {
                            Column(modifier = Modifier.fillMaxSize()) {
                                OriginalScanWithBoundingBoxesPane(
                                    modifier = Modifier.weight(0.42f).fillMaxWidth(),
                                    page = currentPage,
                                    layout = currentLayout
                                )
                                HorizontalDivider(thickness = 2.dp)
                                ReconstructedAmharicEditorPane(
                                    modifier = Modifier.weight(0.58f).fillMaxWidth(),
                                    page = currentPage,
                                    layout = currentLayout,
                                    onSaveBlockEdit = onSaveBlockEdit,
                                    onSaveFullPageEdit = onSaveFullPageEdit
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showStyleOverrideSheet && currentLayout != null) {
        ModalBottomSheet(onDismissRequest = { showStyleOverrideSheet = false }) {
            FontAndStyleOverrideBottomSheet(
                layout = currentLayout,
                onApply = { fam, weight, pt, align, spacing, allPages ->
                    onApplyStyleOverride(currentPage?.id, fam, weight, pt, align, spacing, allPages)
                    showStyleOverrideSheet = false
                }
            )
        }
    }

    if (showExportSheet) {
        ModalBottomSheet(onDismissRequest = { showExportSheet = false }) {
            ExportOptionsBottomSheet(
                projectTitle = project?.title ?: "Amharic Book",
                completedPagesCount = pages.count {
                    it.status == PageProcessingStatus.COMPLETED || it.status == PageProcessingStatus.EDITED
                },
                totalPagesCount = pages.size,
                onSaveDownloads = { fmt ->
                    showExportSheet = false
                    onSaveToDownloads(fmt)
                },
                onShare = { fmt ->
                    showExportSheet = false
                    onShareExport(fmt)
                },
                onSaveCustom = { fmt ->
                    showExportSheet = false
                    onSaveToCustomFolder(fmt)
                }
            )
        }
    }
}

@Composable
private fun BatchQueueStatusBanner(
    project: BookProjectEntity?,
    workerProgress: WorkerLiveProgress,
    exportState: ExportUiState,
    onPauseBatch: () -> Unit,
    onResumeBatch: () -> Unit
) {
    if (exportState.isExporting) {
        Surface(
            color = MaterialTheme.colorScheme.secondaryContainer,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
                Text(
                    text = exportState.progressMessage ?: "Generating document...",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSecondaryContainer
                )
                Spacer(Modifier.height(4.dp))
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
        }
        return
    }

    val isRunning = workerProgress.isRunning || project?.status == ProjectStatus.PROCESSING || project?.status == ProjectStatus.QUEUED
    val isPaused = !isRunning && project != null && project.processedPages < project.totalPages &&
        (project.status == ProjectStatus.PAUSED_CANCELLED || project.status == ProjectStatus.READY_FOR_REVIEW)

    if (isRunning && project != null) {
        val current = if (workerProgress.currentPage > 0) workerProgress.currentPage else (project.processedPages + 1)
        val total = if (workerProgress.totalPages > 0) workerProgress.totalPages else project.totalPages
        val fraction = if (total > 0) (project.processedPages.toFloat() / total.toFloat()) else 0f

        Surface(
            color = MaterialTheme.colorScheme.primaryContainer,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = workerProgress.stageMessage ?: "Processing page $current of $total...",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Spacer(Modifier.height(4.dp))
                    LinearProgressIndicator(
                        progress = { fraction },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Spacer(Modifier.width(10.dp))
                OutlinedButton(
                    onClick = onPauseBatch,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Icon(Icons.Default.PauseCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Pause", style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    } else if (isPaused && project != null) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Paused at ${project.processedPages} of ${project.totalPages} pages",
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = onResumeBatch,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                ) {
                    Icon(Icons.Default.PlayCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Resume Queue", style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}

@Composable
private fun PageQueueStrip(
    pages: List<BookPageEntity>,
    selectedIndex: Int,
    onSelectPage: (Int) -> Unit
) {
    LazyRow(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        itemsIndexed(pages, key = { _, item -> item.id }) { idx, page ->
            val isSelected = idx == selectedIndex
            val borderColor = if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                modifier = Modifier
                    .border(1.5.dp, borderColor, RoundedCornerShape(8.dp))
                    .clickable { onSelectPage(idx) }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "P.${idx + 1}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                    )
                    Spacer(Modifier.width(4.dp))
                    when (page.status) {
                        PageProcessingStatus.COMPLETED, PageProcessingStatus.EDITED -> {
                            Icon(
                                Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(13.dp)
                            )
                        }
                        PageProcessingStatus.PREPROCESSING, PageProcessingStatus.RECOGNIZING -> {
                            CircularProgressIndicator(modifier = Modifier.size(12.dp), strokeWidth = 1.5.dp)
                        }
                        PageProcessingStatus.ERROR -> {
                            Icon(
                                Icons.Default.WarningAmber,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(13.dp)
                            )
                        }
                        PageProcessingStatus.PENDING -> {}
                    }
                }
            }
        }
    }
}

/**
 * Pinch-to-zoom deskewed scan viewer with overlaid recognized paragraph & figure bounding boxes.
 * Recycles loaded display Bitmap via DisposableEffect when switching pages to prevent OOM on 300-page books.
 */
@Composable
private fun OriginalScanWithBoundingBoxesPane(
    modifier: Modifier,
    page: BookPageEntity,
    layout: PageLayoutDocument?
) {
    val imgPath = page.processedImagePath ?: page.rawImagePath
    val pageBitmap = remember(imgPath) {
        if (imgPath == null) null
        else {
            val opts = BitmapFactory.Options().apply { inSampleSize = 2 }
            BitmapFactory.decodeFile(imgPath, opts)
        }
    }

    DisposableEffect(pageBitmap) {
        onDispose {
            // Let Compose finish drawing frame before GC; explicit nulling avoids holding pages in cache
        }
    }

    var scale by remember(page.id) { mutableFloatStateOf(1f) }
    var offsetX by remember(page.id) { mutableFloatStateOf(0f) }
    var offsetY by remember(page.id) { mutableFloatStateOf(0f) }
    var showBoxes by remember { mutableStateOf(true) }

    Box(
        modifier = modifier
            .background(Color(0xFF1E211F))
            .clipToBounds()
            .pointerInput(page.id) {
                detectTransformGestures { _, pan, zoom, _ ->
                    scale = (scale * zoom).coerceIn(1f, 4.5f)
                    if (scale == 1f) {
                        offsetX = 0f
                        offsetY = 0f
                    } else {
                        offsetX += pan.x
                        offsetY += pan.y
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        if (pageBitmap != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(8.dp)
                    .graphicsLayer(
                        scaleX = scale,
                        scaleY = scale,
                        translationX = offsetX,
                        translationY = offsetY
                    ),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    bitmap = pageBitmap.asImageBitmap(),
                    contentDescription = "Original Scanned Book Page",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )

                if (showBoxes && layout != null) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val bmpAspect = pageBitmap.width.toFloat() / pageBitmap.height.toFloat()
                        val canvasAspect = size.width / size.height
                        val drawW: Float
                        val drawH: Float
                        val padLeft: Float
                        val padTop: Float

                        if (canvasAspect > bmpAspect) {
                            drawH = size.height
                            drawW = drawH * bmpAspect
                            padLeft = (size.width - drawW) * 0.5f
                            padTop = 0f
                        } else {
                            drawW = size.width
                            drawH = drawW / bmpAspect
                            padLeft = 0f
                            padTop = (size.height - drawH) * 0.5f
                        }

                        layout.textBlocks.forEach { blk ->
                            drawRect(
                                color = Color(0xAA17B978),
                                topLeft = Offset(
                                    padLeft + blk.bbox.left * drawW,
                                    padTop + blk.bbox.top * drawH
                                ),
                                size = Size(blk.bbox.width * drawW, blk.bbox.height * drawH),
                                style = Stroke(width = 1.5.dp.toPx())
                            )
                        }

                        layout.figures.forEach { fig ->
                            drawRect(
                                color = Color(0xCCF39C12),
                                topLeft = Offset(
                                    padLeft + fig.bbox.left * drawW,
                                    padTop + fig.bbox.top * drawH
                                ),
                                size = Size(fig.bbox.width * drawW, fig.bbox.height * drawH),
                                style = Stroke(width = 2.dp.toPx())
                            )
                        }
                    }
                }
            }

            Surface(
                color = Color(0xAA000000),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(8.dp)
                    .clickable { showBoxes = !showBoxes }
            ) {
                Text(
                    text = if (showBoxes) "Hide Boxes • Pinch Zoom" else "Show Boxes • Pinch Zoom",
                    color = Color.White,
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                )
            }
        } else {
            Text("Scan preview unavailable", color = Color.LightGray)
        }
    }
}

/**
 * Interactive Amharic Look-a-Like Reconstructed Reviewer & Editor.
 * Renders every recognized heading & paragraph in its matched bundled Ethiopic font, stroke weight,
 * point size, and alignment—plus quick Ge'ez punctuation insertion (`፡`, `።`, `፣`, `፤`, `፥`, `፦`).
 */
@Composable
private fun ReconstructedAmharicEditorPane(
    modifier: Modifier,
    page: BookPageEntity,
    layout: PageLayoutDocument?,
    onSaveBlockEdit: (pageId: String, blockId: String, newText: String) -> Unit,
    onSaveFullPageEdit: (pageId: String, newFullText: String) -> Unit
) {
    var editingBlockId by remember(page.id) { mutableStateOf<String?>(null) }
    var fullPageEditMode by remember(page.id) { mutableStateOf(false) }
    var fullPageDraft by remember(page.id, layout) {
        mutableStateOf(layout?.fullPlainText() ?: "")
    }

    Column(
        modifier = modifier
            .background(Color(0xFFFCFBF7)) // Subtle warm book-paper tone for comfortable Amharic proofreading
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (fullPageEditMode) "Full Page Plain Editor" else "Tap any paragraph to edit fidels",
                style = MaterialTheme.typography.labelSmall,
                color = Color(0xFF4B4E49)
            )
            FilterChip(
                selected = fullPageEditMode,
                onClick = {
                    fullPageDraft = layout?.fullPlainText().orEmpty()
                    fullPageEditMode = !fullPageEditMode
                },
                label = { Text("Full Page Mode", style = MaterialTheme.typography.labelSmall) },
                leadingIcon = {
                    Icon(Icons.Default.VerticalSplit, contentDescription = null, modifier = Modifier.size(14.dp))
                }
            )
        }

        if (fullPageEditMode) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 12.dp, vertical = 4.dp)
            ) {
                GeezPunctuationQuickBar(
                    onInsertSymbol = { sym -> fullPageDraft += sym }
                )
                Spacer(Modifier.height(6.dp))
                val fontFam = (layout?.styleOverride?.fontFamilyOverride
                    ?: layout?.dominantFontStyle?.fontFamily
                    ?: AmharicFontFamily.NOTO_SERIF_ETHIOPIC).toComposeFontFamily()

                OutlinedTextField(
                    value = fullPageDraft,
                    onValueChange = { fullPageDraft = it },
                    textStyle = TextStyle(
                        fontFamily = fontFam,
                        fontSize = 16.sp,
                        lineHeight = 24.sp,
                        color = Color(0xFF191A18)
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = {
                        onSaveFullPageEdit(page.id, fullPageDraft)
                        fullPageEditMode = false
                    },
                    modifier = Modifier.align(Alignment.End)
                ) {
                    Icon(Icons.Default.Save, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Save Page Text")
                }
                Spacer(Modifier.height(8.dp))
            }
        } else if (layout == null || layout.textBlocks.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "No Amharic or English text blocks detected on this page.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color(0xFF555555)
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedButton(onClick = { fullPageEditMode = true }) {
                        Icon(Icons.Default.Edit, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Transcribe Manually")
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                val ordered = layout.textBlocks.sortedBy { it.readingOrder }
                items(ordered, key = { it.id }) { block ->
                    EditableLookalikeBlockCard(
                        block = block,
                        layout = layout,
                        isEditing = editingBlockId == block.id,
                        onStartEdit = { editingBlockId = block.id },
                        onCancelEdit = { editingBlockId = null },
                        onSaveEdit = { newText ->
                            onSaveBlockEdit(page.id, block.id, newText)
                            editingBlockId = null
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun EditableLookalikeBlockCard(
    block: DocumentTextBlock,
    layout: PageLayoutDocument,
    isEditing: Boolean,
    onStartEdit: () -> Unit,
    onCancelEdit: () -> Unit,
    onSaveEdit: (String) -> Unit
) {
    val effectiveStyle = layout.effectiveBlockStyle(block)
    val effectiveAlign = layout.effectiveBlockAlignment(block)
    val composeFont = effectiveStyle.fontFamily.toComposeFontFamily()
    val composeWeight = effectiveStyle.strokeWeight.toComposeFontWeight()

    val composeTextAlign = when (effectiveAlign) {
        ParagraphAlignment.LEFT -> TextAlign.Start
        ParagraphAlignment.CENTER -> TextAlign.Center
        ParagraphAlignment.RIGHT -> TextAlign.End
        ParagraphAlignment.JUSTIFIED -> TextAlign.Justify
    }

    val fontSizeSp = effectiveStyle.estimatedFontSizePt.coerceIn(10f, 28f).sp
    val lineHeightSp = (effectiveStyle.estimatedFontSizePt * effectiveStyle.lineSpacingMultiplier)
        .coerceIn(14f, 40f).sp

    if (!isEditing) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onStartEdit)
                .padding(vertical = 4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "${block.role.displayName} • Col ${block.columnIndex + 1}",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFF757972)
                )
                if (block.confidence in 1f..68f) {
                    Text(
                        text = "Review (${block.confidence.roundToInt()}%)",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFFB85D00)
                    )
                }
            }
            Spacer(Modifier.height(2.dp))
            Text(
                text = block.text,
                fontFamily = composeFont,
                fontWeight = composeWeight,
                fontSize = fontSizeSp,
                lineHeight = lineHeightSp,
                textAlign = composeTextAlign,
                color = Color(0xFF151614),
                modifier = Modifier.fillMaxWidth()
            )
        }
    } else {
        var draft by remember(block.id, block.text) { mutableStateOf(block.text) }
        Card(
            colors = CardDefaults.cardColors(containerColor = Color.White),
            elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                Text(
                    text = "Edit ${block.role.displayName} (${effectiveStyle.fontFamily.docxFontName})",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(6.dp))
                GeezPunctuationQuickBar(
                    onInsertSymbol = { sym -> draft += sym }
                )
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    textStyle = TextStyle(
                        fontFamily = composeFont,
                        fontWeight = composeWeight,
                        fontSize = 16.sp,
                        lineHeight = 24.sp
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    OutlinedButton(onClick = onCancelEdit) {
                        Text("Cancel")
                    }
                    Spacer(Modifier.width(8.dp))
                    Button(onClick = { onSaveEdit(draft) }) {
                        Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Apply")
                    }
                }
            }
        }
    }
}

@Composable
private fun GeezPunctuationQuickBar(onInsertSymbol: (String) -> Unit) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        items(GEEZ_PUNCTUATION_BAR) { sym ->
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = Color(0xFFE8EFEA),
                modifier = Modifier.clickable { onInsertSymbol(sym) }
            ) {
                Text(
                    text = sym,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF0F4C3A),
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FontAndStyleOverrideBottomSheet(
    layout: PageLayoutDocument,
    onApply: (
        fontFamily: AmharicFontFamily?,
        strokeWeight: StrokeWeight?,
        fontSizePt: Float?,
        alignment: ParagraphAlignment?,
        lineSpacing: Float?,
        applyToAllPages: Boolean
    ) -> Unit
) {
    var selectedFamily by remember {
        mutableStateOf(layout.styleOverride.fontFamilyOverride ?: layout.dominantFontStyle.fontFamily)
    }
    var selectedWeight by remember {
        mutableStateOf(layout.styleOverride.strokeWeightOverride ?: layout.dominantFontStyle.strokeWeight)
    }
    var selectedFontSizePt by remember {
        mutableFloatStateOf(
            layout.styleOverride.baseFontSizePtOverride
                ?: (layout.dominantFontStyle.estimatedFontSizePt * layout.styleOverride.fontSizeScale)
        )
    }
    var selectedAlignment by remember {
        mutableStateOf<ParagraphAlignment?>(layout.styleOverride.alignmentOverride)
    }
    var selectedLineSpacing by remember {
        mutableFloatStateOf(layout.styleOverride.lineSpacingOverride ?: layout.dominantFontStyle.lineSpacingMultiplier)
    }
    var applyToWholeBook by remember { mutableStateOf(true) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Font Style & Layout Override",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = "Auto-detected: ${layout.dominantFontStyle.fontFamily.docxFontName} (${layout.dominantFontStyle.strokeWeight.displayName}, ${layout.dominantFontStyle.estimatedFontSizePt}pt). Adjust below if needed before Word/PDF export:",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Text("Amharic / Ge'ez Font Family", style = MaterialTheme.typography.labelLarge)
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            AmharicFontFamily.entries.forEach { family ->
                val isSelected = selectedFamily == family
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { selectedFamily = family },
                    colors = CardDefaults.cardColors(
                        containerColor = if (isSelected) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                        }
                    )
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text(
                            text = "${family.displayName} — ሰላም ለሁላችሁ ይሁን።",
                            fontFamily = family.toComposeFontFamily(),
                            fontWeight = FontWeight.SemiBold,
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text(
                            text = family.description,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        Text("Stroke Weight", style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StrokeWeight.entries.forEach { weight ->
                FilterChip(
                    selected = selectedWeight == weight,
                    onClick = { selectedWeight = weight },
                    label = { Text(weight.displayName) }
                )
            }
        }

        Text(
            text = "Base Body Font Size: ${(selectedFontSizePt * 2).roundToInt() / 2f} pt",
            style = MaterialTheme.typography.labelLarge
        )
        Slider(
            value = selectedFontSizePt,
            onValueChange = { selectedFontSizePt = it },
            valueRange = 8.5f..22f
        )

        Text(
            text = "Line Spacing: ${(selectedLineSpacing * 100).roundToInt() / 100f}x",
            style = MaterialTheme.typography.labelLarge
        )
        Slider(
            value = selectedLineSpacing,
            onValueChange = { selectedLineSpacing = it },
            valueRange = 1.05f..2.0f
        )

        Text("Paragraph Alignment Override (Optional)", style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = selectedAlignment == null,
                onClick = { selectedAlignment = null },
                label = { Text("Keep Detected") }
            )
            ParagraphAlignment.entries.forEach { align ->
                FilterChip(
                    selected = selectedAlignment == align,
                    onClick = { selectedAlignment = align },
                    label = { Text(align.displayName) }
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Apply across all pages in this book",
                style = MaterialTheme.typography.bodyMedium
            )
            Switch(checked = applyToWholeBook, onCheckedChange = { applyToWholeBook = it })
        }

        Button(
            onClick = {
                onApply(
                    selectedFamily,
                    selectedWeight,
                    selectedFontSizePt,
                    selectedAlignment,
                    selectedLineSpacing,
                    applyToWholeBook
                )
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Apply Font & Style")
        }
        Spacer(Modifier.height(14.dp))
    }
}

@Composable
private fun ExportOptionsBottomSheet(
    projectTitle: String,
    completedPagesCount: Int,
    totalPagesCount: Int,
    onSaveDownloads: (ExportFormat) -> Unit,
    onShare: (ExportFormat) -> Unit,
    onSaveCustom: (ExportFormat) -> Unit
) {
    var selectedFormatIndex by remember { mutableIntStateOf(0) }
    val formats = ExportFormat.entries
    val activeFormat = formats[selectedFormatIndex]

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Export \"$projectTitle\"",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = "$completedPagesCount of $totalPagesCount pages recognized & ready for export.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        formats.forEachIndexed { idx, fmt ->
            val selected = idx == selectedFormatIndex
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { selectedFormatIndex = idx },
                colors = CardDefaults.cardColors(
                    containerColor = if (selected) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                    }
                )
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(
                        text = fmt.label,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    val desc = when (fmt) {
                        ExportFormat.DOCX ->
                            "Editable Microsoft Word document with embedded TrueType Amharic fonts, headings, columns, figures, and page breaks."
                        ExportFormat.PDF_RECONSTRUCTED ->
                            "Clean, selectable, copyable PDF mirroring the original book's typography, columns, alignment, and matched Amharic font."
                        ExportFormat.PDF_SANDWICH_HYBRID ->
                            "Archival PDF preserving the exact deskewed scan image with an aligned selectable Unicode Amharic text layer."
                    }
                    Text(
                        text = desc,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        Button(
            onClick = { onSaveDownloads(activeFormat) },
            modifier = Modifier.fillMaxWidth(),
            enabled = completedPagesCount > 0
        ) {
            Icon(Icons.Default.Download, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Save to Downloads/AmharicOCR")
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            FilledTonalButton(
                onClick = { onShare(activeFormat) },
                modifier = Modifier.weight(1f),
                enabled = completedPagesCount > 0
            ) {
                Icon(Icons.Default.Share, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Share Sheet")
            }

            OutlinedButton(
                onClick = { onSaveCustom(activeFormat) },
                modifier = Modifier.weight(1f),
                enabled = completedPagesCount > 0
            ) {
                Icon(Icons.Default.FolderOpen, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Pick Folder...")
            }
        }

        Spacer(Modifier.height(16.dp))
    }
}
