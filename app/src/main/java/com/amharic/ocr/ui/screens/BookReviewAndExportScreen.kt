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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.amharic.ocr.data.local.BookPageEntity
import com.amharic.ocr.data.local.BookProjectEntity
import com.amharic.ocr.model.AmharicFontFamily
import com.amharic.ocr.model.DocumentTextBlock
import com.amharic.ocr.model.ExportFormat
import com.amharic.ocr.model.ExportScope
import com.amharic.ocr.model.PageLayoutDocument
import com.amharic.ocr.model.PageProcessingStatus
import com.amharic.ocr.model.PageRangeParser
import com.amharic.ocr.model.ParagraphAlignment
import com.amharic.ocr.model.ProjectStatus
import com.amharic.ocr.model.ScriptType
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
private val ARABIC_PUNCTUATION_BAR = listOf("،", "؛", "؟", "ـ", "«", "»", "﴿", "﴾", "٪")
private val ENGLISH_PUNCTUATION_BAR = listOf("—", "–", "“", "”", "‘", "’", "…", "•", "§")

/**
 * Layer 4B: Multi-Script Book Queue, Side-by-Side Original vs. Recognized Editor
 * (Amharic LTR, English LTR, and Arabic RTL BiDi), Font/Style Override Controls,
 * and Word (.docx) / PDF (.pdf) Export Screen.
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
    onSaveToDownloads: (ExportFormat, ExportScope, Set<Int>) -> Unit,
    onShareExport: (ExportFormat, ExportScope, Set<Int>) -> Unit,
    onSaveToCustomFolder: (ExportFormat, ExportScope, Set<Int>) -> Unit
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
                            val dirTag = if (currentLayout?.dominantScript?.isRightToLeft == true) "RTL" else "LTR"
                            Text(
                                text = "Page ${safeIndex + 1} of ${pages.size} • ${currentLayout?.columnCount ?: 1} col ($dirTag)",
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
            BatchQueueStatusBanner(
                project = project,
                workerProgress = workerProgress,
                exportState = exportState,
                onPauseBatch = onPauseBatch,
                onResumeBatch = onResumeBatch
            )

            if (pages.size > 1) {
                PageQueueStrip(
                    pages = pages,
                    selectedIndex = safeIndex,
                    onSelectPage = onSelectPage
                )
            }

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
                            text = "${currentLayout.dominantScript.displayName} • ${currentLayout.meanConfidence.roundToInt()}%",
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
                                text = "Recognizing text, script direction & font style for Page ${safeIndex + 1}...",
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
                        ReconstructedMultiScriptEditorPane(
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
                                ReconstructedMultiScriptEditorPane(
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
                                ReconstructedMultiScriptEditorPane(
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
                projectTitle = project?.title ?: "Scanned Book",
                pages = pages,
                currentPageZeroBased = safeIndex,
                onSaveDownloads = { fmt, scope, selectedSet ->
                    showExportSheet = false
                    onSaveToDownloads(fmt, scope, selectedSet)
                },
                onShare = { fmt, scope, selectedSet ->
                    showExportSheet = false
                    onShareExport(fmt, scope, selectedSet)
                },
                onSaveCustom = { fmt, scope, selectedSet ->
                    showExportSheet = false
                    onSaveToCustomFolder(fmt, scope, selectedSet)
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
        onDispose {}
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
                            val boxColor = when (blk.dominantScript) {
                                ScriptType.ARABIC -> Color(0xAA3498DB)
                                ScriptType.ENGLISH_LATIN -> Color(0xAA9B59B6)
                                ScriptType.AMHARIC_GEEZ -> Color(0xAA17B978)
                            }
                            drawRect(
                                color = boxColor,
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
 * Interactive Multi-Script Look-a-Like Reconstructed Reviewer & Editor.
 * Supports Amharic (LTR), English (LTR), and Arabic (RTL BiDi) with automatic paragraph direction,
 * script-matched fonts, and quick punctuation bars (`፡ ። ፣ ፤` / `، ؛ ؟` / `— “ ”`).
 */
@Composable
private fun ReconstructedMultiScriptEditorPane(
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

    val pageDominantScript = layout?.dominantScript ?: ScriptType.AMHARIC_GEEZ
    val isPageRtl = pageDominantScript.isRightToLeft

    Column(
        modifier = modifier
            .background(Color(0xFFFCFBF7))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (fullPageEditMode) "Full Page Multi-Script Editor" else "Tap any paragraph to edit text",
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
                MultiScriptPunctuationQuickBar(
                    initialScript = pageDominantScript,
                    onInsertSymbol = { sym -> fullPageDraft += sym }
                )
                Spacer(Modifier.height(6.dp))
                val fontFam = (layout?.styleOverride?.fontFamilyOverride
                    ?: layout?.dominantFontStyle?.fontFamily
                    ?: AmharicFontFamily.NOTO_SERIF_ETHIOPIC).toComposeFontFamily()

                CompositionLocalProvider(
                    LocalLayoutDirection provides if (isPageRtl) LayoutDirection.Rtl else LayoutDirection.Ltr
                ) {
                    OutlinedTextField(
                        value = fullPageDraft,
                        onValueChange = { fullPageDraft = it },
                        textStyle = TextStyle(
                            fontFamily = fontFam,
                            fontSize = 16.sp,
                            lineHeight = 25.sp,
                            textDirection = if (isPageRtl) TextDirection.ContentOrRtl else TextDirection.ContentOrLtr,
                            color = Color(0xFF191A18)
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    )
                }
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
                        text = "No Amharic, English, or Arabic text blocks detected on this page.",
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
    val isRtl = block.isRtl || block.dominantScript == ScriptType.ARABIC

    val composeTextAlign = when (effectiveAlign) {
        ParagraphAlignment.LEFT -> TextAlign.Left
        ParagraphAlignment.CENTER -> TextAlign.Center
        ParagraphAlignment.RIGHT -> TextAlign.Right
        ParagraphAlignment.JUSTIFIED -> TextAlign.Justify
    }

    val fontSizeSp = effectiveStyle.estimatedFontSizePt.coerceIn(10f, 28f).sp
    val lineHeightSp = (effectiveStyle.estimatedFontSizePt * effectiveStyle.lineSpacingMultiplier)
        .coerceIn(14f, 42f).sp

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
                val dirLabel = if (isRtl) "RTL" else "LTR"
                Text(
                    text = "${block.role.displayName} • Col ${block.columnIndex + 1} • ${block.dominantScript.displayName} ($dirLabel)",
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
            CompositionLocalProvider(
                LocalLayoutDirection provides if (isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr
            ) {
                Text(
                    text = block.text,
                    fontFamily = composeFont,
                    fontWeight = composeWeight,
                    fontSize = fontSizeSp,
                    lineHeight = lineHeightSp,
                    textAlign = composeTextAlign,
                    style = TextStyle(
                        textDirection = if (isRtl) TextDirection.ContentOrRtl else TextDirection.ContentOrLtr
                    ),
                    color = Color(0xFF151614),
                    modifier = Modifier.fillMaxWidth()
                )
            }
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
                MultiScriptPunctuationQuickBar(
                    initialScript = block.dominantScript,
                    onInsertSymbol = { sym -> draft += sym }
                )
                Spacer(Modifier.height(6.dp))
                CompositionLocalProvider(
                    LocalLayoutDirection provides if (isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr
                ) {
                    OutlinedTextField(
                        value = draft,
                        onValueChange = { draft = it },
                        textStyle = TextStyle(
                            fontFamily = composeFont,
                            fontWeight = composeWeight,
                            fontSize = 16.sp,
                            lineHeight = 25.sp,
                            textDirection = if (isRtl) TextDirection.ContentOrRtl else TextDirection.ContentOrLtr
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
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
private fun MultiScriptPunctuationQuickBar(
    initialScript: ScriptType,
    onInsertSymbol: (String) -> Unit
) {
    var selectedTab by remember(initialScript) { mutableStateOf(initialScript) }
    val symbols = when (selectedTab) {
        ScriptType.AMHARIC_GEEZ -> GEEZ_PUNCTUATION_BAR
        ScriptType.ARABIC -> ARABIC_PUNCTUATION_BAR
        ScriptType.ENGLISH_LATIN -> ENGLISH_PUNCTUATION_BAR
    }

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            ScriptType.entries.forEach { script ->
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = if (selectedTab == script) Color(0xFF0F4C3A) else Color(0xFFE5EAE7),
                    modifier = Modifier.clickable { selectedTab = script }
                ) {
                    Text(
                        text = script.displayName,
                        fontSize = 11.sp,
                        color = if (selectedTab == script) Color.White else Color(0xFF1F2421),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
        }

        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(symbols) { sym ->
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
    var scriptFilter by remember {
        mutableStateOf(selectedFamily.primaryScript)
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
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Font Style & Layout Override",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = "Auto-detected (${layout.dominantScript.displayName}): ${layout.dominantFontStyle.fontFamily.docxFontName} (${layout.dominantFontStyle.strokeWeight.displayName}, ${layout.dominantFontStyle.estimatedFontSizePt}pt).",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Text("Script Font Category", style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ScriptType.entries.forEach { script ->
                FilterChip(
                    selected = scriptFilter == script,
                    onClick = { scriptFilter = script },
                    label = { Text(script.displayName) }
                )
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            AmharicFontFamily.entries
                .filter { it.primaryScript == scriptFilter }
                .forEach { family ->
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
                                text = family.displayName,
                                fontWeight = FontWeight.SemiBold,
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Text(
                                text = family.samplePreviewText,
                                fontFamily = family.toComposeFontFamily(),
                                style = TextStyle(
                                    fontSize = 15.sp,
                                    textDirection = if (family.primaryScript.isRightToLeft) {
                                        TextDirection.ContentOrRtl
                                    } else {
                                        TextDirection.ContentOrLtr
                                    }
                                )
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ExportOptionsBottomSheet(
    projectTitle: String,
    pages: List<BookPageEntity>,
    currentPageZeroBased: Int,
    onSaveDownloads: (ExportFormat, ExportScope, Set<Int>) -> Unit,
    onShare: (ExportFormat, ExportScope, Set<Int>) -> Unit,
    onSaveCustom: (ExportFormat, ExportScope, Set<Int>) -> Unit
) {
    val totalPagesCount = pages.size
    val currentPageNumber = currentPageZeroBased + 1
    val completedIndices = remember(pages) {
        pages.filter {
            it.status == PageProcessingStatus.COMPLETED || it.status == PageProcessingStatus.EDITED
        }.map { it.pageIndex }.toSet()
    }
    val completedPagesCount = completedIndices.size
    val currentActualPageIndex = pages.getOrNull(currentPageZeroBased)?.pageIndex ?: currentPageZeroBased
    val isCurrentPageReady = currentActualPageIndex in completedIndices

    var selectedScope by remember {
        mutableStateOf(
            if (totalPagesCount <= 1) ExportScope.CURRENT_PAGE_ONLY else ExportScope.ENTIRE_BOOK
        )
    }

    // Interactive multi-page selection state (1 page, 2 pages, ranges, etc.)
    var customSelectedIndices by remember {
        mutableStateOf(setOf(currentActualPageIndex))
    }
    var rangeInputText by remember {
        mutableStateOf("$currentPageNumber")
    }

    var selectedFormatIndex by remember { mutableIntStateOf(0) }
    val formats = ExportFormat.entries
    val activeFormat = formats[selectedFormatIndex]

    val readySelectedCount = customSelectedIndices.count { it in completedIndices }
    val canExport = when (selectedScope) {
        ExportScope.ENTIRE_BOOK -> completedPagesCount > 0
        ExportScope.CURRENT_PAGE_ONLY -> isCurrentPageReady
        ExportScope.SELECTED_PAGES -> readySelectedCount > 0
    }

    val buttonSuffix = when (selectedScope) {
        ExportScope.ENTIRE_BOOK -> if (totalPagesCount > 1) "All $completedPagesCount Pages" else "Page 1"
        ExportScope.CURRENT_PAGE_ONLY -> "Page $currentPageNumber"
        ExportScope.SELECTED_PAGES -> {
            if (customSelectedIndices.isEmpty()) "0 Pages"
            else PageRangeParser.formatZeroBasedIndicesCompact(customSelectedIndices).replace('_', ' ')
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Export \"$projectTitle\"",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )

        // =====================================================================
        // 1. PAGES TO EXPORT: All Pages | Current Page (1) | Selected Pages (1, 2, N...)
        // =====================================================================
        Text(
            text = "Pages to Export",
            style = MaterialTheme.typography.labelLarge
        )
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            ExportScope.entries.forEachIndexed { idx, scope ->
                val label = when (scope) {
                    ExportScope.ENTIRE_BOOK -> "All ($completedPagesCount)"
                    ExportScope.CURRENT_PAGE_ONLY -> "Current (P.$currentPageNumber)"
                    ExportScope.SELECTED_PAGES -> "Select Pages"
                }
                SegmentedButton(
                    selected = selectedScope == scope,
                    onClick = { selectedScope = scope },
                    shape = SegmentedButtonDefaults.itemShape(idx, ExportScope.entries.size),
                    icon = {}
                ) {
                    Text(label, style = MaterialTheme.typography.labelMedium, maxLines = 1)
                }
            }
        }

        if (selectedScope == ExportScope.SELECTED_PAGES) {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Tap 1, 2, or more pages (or type e.g. 1, 2 or 1-3):",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f)
                        )
                        Row {
                            TextButton(
                                onClick = {
                                    customSelectedIndices = completedIndices.ifEmpty {
                                        pages.map { it.pageIndex }.toSet()
                                    }
                                    rangeInputText = PageRangeParser
                                        .formatZeroBasedIndicesCompact(customSelectedIndices)
                                        .removePrefix("Page_")
                                        .removePrefix("Pages_")
                                        .replace('_', ',')
                                },
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                            ) {
                                Text("All", style = MaterialTheme.typography.labelSmall)
                            }
                            TextButton(
                                onClick = {
                                    customSelectedIndices = emptySet()
                                    rangeInputText = ""
                                },
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                            ) {
                                Text("Clear", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }

                    OutlinedTextField(
                        value = rangeInputText,
                        onValueChange = { typed ->
                            rangeInputText = typed
                            val parsed = PageRangeParser.parseOneBasedSelection(typed, totalPagesCount.coerceAtLeast(1))
                            if (parsed.isNotEmpty() || typed.isBlank()) {
                                customSelectedIndices = parsed
                            }
                        },
                        singleLine = true,
                        label = { Text("Page numbers / ranges (e.g. 1, 2 or 2-5)") },
                        modifier = Modifier.fillMaxWidth()
                    )

                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        contentPadding = PaddingValues(vertical = 2.dp)
                    ) {
                        itemsIndexed(pages, key = { _, p -> p.id }) { idx, page ->
                            val pIdx = page.pageIndex
                            val isChecked = pIdx in customSelectedIndices
                            val isReady = pIdx in completedIndices
                            FilterChip(
                                selected = isChecked,
                                onClick = {
                                    val updated = if (isChecked) {
                                        customSelectedIndices - pIdx
                                    } else {
                                        customSelectedIndices + pIdx
                                    }
                                    customSelectedIndices = updated
                                    rangeInputText = updated.sorted().joinToString(", ") { "${it + 1}" }
                                },
                                label = {
                                    Text(
                                        text = if (isReady) "P.${idx + 1} ✓" else "P.${idx + 1} …",
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                            )
                        }
                    }

                    Text(
                        text = "${customSelectedIndices.size} page(s) selected ($readySelectedCount OCR-ready).",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (readySelectedCount > 0) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.error
                        }
                    )
                }
            }
        } else {
            Text(
                text = when (selectedScope) {
                    ExportScope.ENTIRE_BOOK ->
                        "$completedPagesCount of $totalPagesCount pages recognized & ready for export."
                    ExportScope.CURRENT_PAGE_ONLY ->
                        if (isCurrentPageReady) {
                            "Exporting current Page $currentPageNumber only (ready)."
                        } else {
                            "Page $currentPageNumber is still waiting for OCR recognition."
                        }
                    ExportScope.SELECTED_PAGES -> ""
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // =====================================================================
        // 2. DOCUMENT FILE FORMATS (.DOCX / .PDF)
        // =====================================================================
        Text(
            text = "Document Format",
            style = MaterialTheme.typography.labelLarge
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
                            "Editable Microsoft Word document with embedded TrueType fonts (Amharic, Arabic RTL BiDi, English), headings, columns, figures, and page breaks."
                        ExportFormat.PDF_RECONSTRUCTED ->
                            "Clean, selectable, copyable PDF mirroring the original book's typography, Arabic cursive shaping & RTL/LTR layout, columns, and matched fonts."
                        ExportFormat.PDF_SANDWICH_HYBRID ->
                            "Archival PDF preserving the exact deskewed scan image with an aligned selectable Unicode text layer."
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
            onClick = { onSaveDownloads(activeFormat, selectedScope, customSelectedIndices) },
            modifier = Modifier.fillMaxWidth(),
            enabled = canExport
        ) {
            Icon(Icons.Default.Download, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Save $buttonSuffix to Downloads")
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            FilledTonalButton(
                onClick = { onShare(activeFormat, selectedScope, customSelectedIndices) },
                modifier = Modifier.weight(1f),
                enabled = canExport
            ) {
                Icon(Icons.Default.Share, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Share ($buttonSuffix)", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }

            OutlinedButton(
                onClick = { onSaveCustom(activeFormat, selectedScope, customSelectedIndices) },
                modifier = Modifier.weight(1f),
                enabled = canExport
            ) {
                Icon(Icons.Default.FolderOpen, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Pick Folder...")
            }
        }

        Spacer(Modifier.height(16.dp))
    }
}
