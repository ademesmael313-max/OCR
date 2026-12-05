package com.amharic.ocr.ui

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.amharic.ocr.AmharicOcrApp
import com.amharic.ocr.data.local.BookPageEntity
import com.amharic.ocr.data.local.BookProjectEntity
import com.amharic.ocr.model.AmharicFontFamily
import com.amharic.ocr.model.ExportFormat
import com.amharic.ocr.model.ExportScope
import com.amharic.ocr.model.OcrAppError
import com.amharic.ocr.model.PageLayoutDocument
import com.amharic.ocr.model.PageRangeParser
import com.amharic.ocr.model.PageStyleOverride
import com.amharic.ocr.model.ParagraphAlignment
import com.amharic.ocr.model.PreprocessingConfig
import com.amharic.ocr.model.SourceType
import com.amharic.ocr.model.StrokeWeight
import com.amharic.ocr.worker.BookOcrBatchWorker
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

enum class AppScreen {
    LIBRARY_HOME,
    CAMERA_CAPTURE,
    BOOK_REVIEW_EDITOR
}

data class WorkerLiveProgress(
    val isRunning: Boolean = false,
    val currentPage: Int = 0,
    val totalPages: Int = 0,
    val stageMessage: String? = null
)

data class ExportUiState(
    val isExporting: Boolean = false,
    val progressMessage: String? = null,
    val lastGeneratedFile: File? = null,
    val lastGeneratedFormat: ExportFormat? = null
)

data class MainUiMessage(
    val text: String,
    val isError: Boolean = false
)

@OptIn(ExperimentalCoroutinesApi::class)
class MainOcrViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as AmharicOcrApp
    val repository = app.repository

    private val _currentScreen = MutableStateFlow(AppScreen.LIBRARY_HOME)
    val currentScreen: StateFlow<AppScreen> = _currentScreen.asStateFlow()

    private val _activeProjectId = MutableStateFlow<String?>(null)
    val activeProjectId: StateFlow<String?> = _activeProjectId.asStateFlow()

    private val _selectedPageIndex = MutableStateFlow(0)
    val selectedPageIndex: StateFlow<Int> = _selectedPageIndex.asStateFlow()

    private val _preprocessingConfig = MutableStateFlow(PreprocessingConfig())
    val preprocessingConfig: StateFlow<PreprocessingConfig> = _preprocessingConfig.asStateFlow()

    private val _pendingPasswordPdfUri = MutableStateFlow<Uri?>(null)
    val pendingPasswordPdfUri: StateFlow<Uri?> = _pendingPasswordPdfUri.asStateFlow()

    private val _exportState = MutableStateFlow(ExportUiState())
    val exportState: StateFlow<ExportUiState> = _exportState.asStateFlow()

    private val _uiMessage = MutableStateFlow<MainUiMessage?>(null)
    val uiMessage: StateFlow<MainUiMessage?> = _uiMessage.asStateFlow()

    val allProjects: StateFlow<List<BookProjectEntity>> = repository.observeProjects()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val activeProject: StateFlow<BookProjectEntity?> = _activeProjectId
        .flatMapLatest { id -> if (id != null) repository.observeProject(id) else flowOf(null) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val activeProjectPages: StateFlow<List<BookPageEntity>> = _activeProjectId
        .flatMapLatest { id -> if (id != null) repository.observePages(id) else flowOf(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val workerProgress: StateFlow<WorkerLiveProgress> = _activeProjectId
        .flatMapLatest { id ->
            if (id == null) {
                flowOf(emptyList())
            } else {
                WorkManager.getInstance(application)
                    .getWorkInfosForUniqueWorkFlow(BookOcrBatchWorker.uniqueWorkName(id))
            }
        }
        .let { flow ->
            val mapped = MutableStateFlow(WorkerLiveProgress())
            viewModelScope.launch {
                flow.collect { infos ->
                    val runningInfo = infos.firstOrNull {
                        it.state == WorkInfo.State.RUNNING || it.state == WorkInfo.State.ENQUEUED
                    }
                    if (runningInfo != null) {
                        val prog = runningInfo.progress
                        mapped.value = WorkerLiveProgress(
                            isRunning = true,
                            currentPage = prog.getInt(BookOcrBatchWorker.KEY_CURRENT_PAGE, 0),
                            totalPages = prog.getInt(BookOcrBatchWorker.KEY_TOTAL_PAGES, 0),
                            stageMessage = prog.getString(BookOcrBatchWorker.KEY_STAGE_MESSAGE)
                        )
                    } else {
                        mapped.value = WorkerLiveProgress(isRunning = false)
                    }
                }
            }
            mapped.asStateFlow()
        }

    fun updatePreprocessingConfig(transform: (PreprocessingConfig) -> PreprocessingConfig) {
        _preprocessingConfig.update(transform)
    }

    fun dismissMessage() {
        _uiMessage.value = null
    }

    fun dismissPasswordPrompt() {
        _pendingPasswordPdfUri.value = null
    }

    fun navigateHome() {
        _currentScreen.value = AppScreen.LIBRARY_HOME
    }

    fun openCameraCapture(appendToCurrentProject: Boolean = false) {
        if (!appendToCurrentProject) {
            _activeProjectId.value = null
        }
        _currentScreen.value = AppScreen.CAMERA_CAPTURE
    }

    fun openProject(projectId: String) {
        _activeProjectId.value = projectId
        _selectedPageIndex.value = 0
        _currentScreen.value = AppScreen.BOOK_REVIEW_EDITOR
    }

    fun selectPage(index: Int) {
        _selectedPageIndex.value = index.coerceAtLeast(0)
    }

    fun importGalleryImages(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            try {
                val proj = repository.createImageProject(
                    title = null,
                    imageUris = uris,
                    sourceType = SourceType.IMAGE_GALLERY,
                    config = _preprocessingConfig.value
                )
                openProject(proj.id)
            } catch (e: Exception) {
                _uiMessage.value = MainUiMessage(e.message ?: "Failed to import images.", isError = true)
            }
        }
    }

    fun onCameraPageCaptured(file: File) {
        viewModelScope.launch {
            try {
                val proj = repository.appendCapturedImageFile(
                    projectId = _activeProjectId.value,
                    capturedFile = file,
                    config = _preprocessingConfig.value
                )
                _activeProjectId.value = proj.id
                _selectedPageIndex.value = (proj.totalPages - 1).coerceAtLeast(0)
                _currentScreen.value = AppScreen.BOOK_REVIEW_EDITOR
            } catch (e: Exception) {
                _uiMessage.value = MainUiMessage(e.message ?: "Failed to save captured page.", isError = true)
            }
        }
    }

    fun importPdfBook(uri: Uri, password: String? = null) {
        viewModelScope.launch {
            try {
                val proj = repository.createPdfBookProject(
                    pdfUri = uri,
                    password = password,
                    config = _preprocessingConfig.value
                )
                _pendingPasswordPdfUri.value = null
                openProject(proj.id)
            } catch (pwdErr: OcrAppError.PasswordProtectedPdfException) {
                _pendingPasswordPdfUri.value = uri
                _uiMessage.value = MainUiMessage(pwdErr.message, isError = true)
            } catch (e: Exception) {
                _uiMessage.value = MainUiMessage(e.message ?: "Failed to open PDF book.", isError = true)
            }
        }
    }

    fun pauseOrCancelActiveBatch() {
        val id = _activeProjectId.value ?: return
        repository.cancelBatchQueue(id)
        _uiMessage.value = MainUiMessage("Paused batch OCR queue. You can resume anytime.")
    }

    fun resumeActiveBatch() {
        val id = _activeProjectId.value ?: return
        repository.resumeBatchQueue(id)
        _uiMessage.value = MainUiMessage("Resumed page-by-page OCR processing.")
    }

    fun deleteProject(projectId: String) {
        viewModelScope.launch {
            if (_activeProjectId.value == projectId) {
                _activeProjectId.value = null
                _currentScreen.value = AppScreen.LIBRARY_HOME
            }
            repository.deleteProject(projectId)
            _uiMessage.value = MainUiMessage("Deleted book project.")
        }
    }

    fun decodePageLayout(page: BookPageEntity?): PageLayoutDocument? =
        repository.decodeLayout(page?.layoutJson)

    fun saveBlockTextEdit(pageId: String, blockId: String, updatedText: String) {
        viewModelScope.launch {
            repository.updateBlockText(pageId, blockId, updatedText)
            _uiMessage.value = MainUiMessage("Saved text correction.")
        }
    }

    fun saveFullPageTextEdit(pageId: String, updatedFullText: String) {
        viewModelScope.launch {
            repository.updateFullPageText(pageId, updatedFullText)
            _uiMessage.value = MainUiMessage("Updated page text.")
        }
    }

    fun applyPageOrBookStyleOverride(
        targetPageId: String?,
        fontFamily: AmharicFontFamily?,
        strokeWeight: StrokeWeight?,
        fontSizePt: Float?,
        alignment: ParagraphAlignment?,
        lineSpacing: Float?,
        applyToAllPages: Boolean
    ) {
        val projId = _activeProjectId.value ?: return
        viewModelScope.launch {
            val override = PageStyleOverride(
                fontFamilyOverride = fontFamily,
                strokeWeightOverride = strokeWeight,
                baseFontSizePtOverride = fontSizePt,
                alignmentOverride = alignment,
                lineSpacingOverride = lineSpacing
            )
            repository.applyStyleOverride(
                projectId = projId,
                targetPageId = targetPageId,
                override = override,
                applyToAllPages = applyToAllPages
            )
            _uiMessage.value = MainUiMessage(
                if (applyToAllPages) "Applied font & layout style across entire book."
                else "Applied font & layout style to current page."
            )
        }
    }

    private fun resolveTargetPageIndices(
        scope: ExportScope,
        explicitPageIndices: Set<Int>
    ): Set<Int>? {
        return when (scope) {
            ExportScope.ENTIRE_BOOK -> null
            ExportScope.CURRENT_PAGE_ONLY -> {
                val pages = activeProjectPages.value
                val safeIdx = _selectedPageIndex.value.coerceIn(0, (pages.size - 1).coerceAtLeast(0))
                val pageIdx = pages.getOrNull(safeIdx)?.pageIndex ?: safeIdx
                setOf(pageIdx)
            }
            ExportScope.SELECTED_PAGES -> explicitPageIndices
        }
    }

    private fun formatScopeLabel(targetIndices: Set<Int>?): String {
        return if (targetIndices == null) {
            "all pages"
        } else {
            PageRangeParser.formatZeroBasedIndicesCompact(targetIndices).replace('_', ' ')
        }
    }

    fun generateAndSaveToDownloads(
        format: ExportFormat,
        scope: ExportScope = ExportScope.ENTIRE_BOOK,
        selectedPageIndices: Set<Int> = emptySet()
    ) {
        val projId = _activeProjectId.value ?: return
        val targetIndices = resolveTargetPageIndices(scope, selectedPageIndices)
        val scopeLabel = formatScopeLabel(targetIndices)
        viewModelScope.launch {
            _exportState.value = ExportUiState(
                isExporting = true,
                progressMessage = "Building ${format.label} ($scopeLabel)..."
            )
            try {
                val exported = repository.exportProject(projId, format, targetIndices) { cur, tot ->
                    _exportState.update {
                        it.copy(progressMessage = "Formatting ${format.label}: page $cur of $tot...")
                    }
                }
                repository.storageHelper.saveToDownloadsFolder(exported, exported.name, format)
                _exportState.value = ExportUiState(
                    isExporting = false,
                    lastGeneratedFile = exported,
                    lastGeneratedFormat = format
                )
                _uiMessage.value = MainUiMessage("Saved '${exported.name}' to Downloads/AmharicOCR/")
            } catch (e: Exception) {
                _exportState.value = ExportUiState(isExporting = false)
                _uiMessage.value = MainUiMessage(e.message ?: "Export failed.", isError = true)
            }
        }
    }

    fun generateAndShare(
        activityContext: Context,
        format: ExportFormat,
        scope: ExportScope = ExportScope.ENTIRE_BOOK,
        selectedPageIndices: Set<Int> = emptySet()
    ) {
        val projId = _activeProjectId.value ?: return
        val targetIndices = resolveTargetPageIndices(scope, selectedPageIndices)
        val scopeLabel = formatScopeLabel(targetIndices)
        viewModelScope.launch {
            _exportState.value = ExportUiState(
                isExporting = true,
                progressMessage = "Preparing ${format.label} ($scopeLabel) for sharing..."
            )
            try {
                val exported = repository.exportProject(projId, format, targetIndices) { cur, tot ->
                    _exportState.update {
                        it.copy(progressMessage = "Building ${format.label}: page $cur of $tot...")
                    }
                }
                _exportState.value = ExportUiState(
                    isExporting = false,
                    lastGeneratedFile = exported,
                    lastGeneratedFormat = format
                )
                repository.storageHelper.shareExportedFile(activityContext, exported, format)
            } catch (e: Exception) {
                _exportState.value = ExportUiState(isExporting = false)
                _uiMessage.value = MainUiMessage(e.message ?: "Unable to share exported file.", isError = true)
            }
        }
    }

    fun generateAndSaveToCustomSafUri(
        format: ExportFormat,
        scope: ExportScope,
        selectedPageIndices: Set<Int>,
        destinationUri: Uri
    ) {
        val projId = _activeProjectId.value ?: return
        val targetIndices = resolveTargetPageIndices(scope, selectedPageIndices)
        val scopeLabel = formatScopeLabel(targetIndices)
        viewModelScope.launch {
            _exportState.value = ExportUiState(
                isExporting = true,
                progressMessage = "Writing ${format.label} ($scopeLabel)..."
            )
            try {
                val exported = repository.exportProject(projId, format, targetIndices) { cur, tot ->
                    _exportState.update {
                        it.copy(progressMessage = "Building ${format.label}: page $cur of $tot...")
                    }
                }
                repository.storageHelper.copyToSafUri(exported, destinationUri)
                _exportState.value = ExportUiState(
                    isExporting = false,
                    lastGeneratedFile = exported,
                    lastGeneratedFormat = format
                )
                _uiMessage.value = MainUiMessage("Saved ${format.label} ($scopeLabel) to selected folder.")
            } catch (e: Exception) {
                _exportState.value = ExportUiState(isExporting = false)
                _uiMessage.value = MainUiMessage(e.message ?: "Failed to save to custom location.", isError = true)
            }
        }
    }
}
