package com.amharic.ocr

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.amharic.ocr.model.ExportFormat
import com.amharic.ocr.model.ExportScope
import com.amharic.ocr.model.PageRangeParser
import com.amharic.ocr.ui.AppScreen
import com.amharic.ocr.ui.MainOcrViewModel
import com.amharic.ocr.ui.screens.BookReviewAndExportScreen
import com.amharic.ocr.ui.screens.CameraBookScannerScreen
import com.amharic.ocr.ui.screens.LibraryHomeScreen
import com.amharic.ocr.ui.theme.AmharicBookOcrTheme

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            AmharicBookOcrTheme {
                val vm: MainOcrViewModel = viewModel()
                val context = LocalContext.current

                val currentScreen by vm.currentScreen.collectAsStateWithLifecycle()
                val projects by vm.allProjects.collectAsStateWithLifecycle()
                val activeProject by vm.activeProject.collectAsStateWithLifecycle()
                val activePages by vm.activeProjectPages.collectAsStateWithLifecycle()
                val selectedPageIndex by vm.selectedPageIndex.collectAsStateWithLifecycle()
                val preprocessingConfig by vm.preprocessingConfig.collectAsStateWithLifecycle()
                val pendingPasswordPdfUri by vm.pendingPasswordPdfUri.collectAsStateWithLifecycle()
                val workerProgress by vm.workerProgress.collectAsStateWithLifecycle()
                val exportState by vm.exportState.collectAsStateWithLifecycle()
                val uiMessage by vm.uiMessage.collectAsStateWithLifecycle()

                val snackbarHostState = remember { SnackbarHostState() }
                var pendingCustomSaveFormat by remember { mutableStateOf<ExportFormat?>(null) }
                var pendingCustomSaveScope by remember { mutableStateOf(ExportScope.ENTIRE_BOOK) }
                var pendingCustomSelectedPages by remember { mutableStateOf<Set<Int>>(emptySet()) }

                LaunchedEffect(uiMessage) {
                    val msg = uiMessage
                    if (msg != null) {
                        snackbarHostState.showSnackbar(msg.text)
                        vm.dismissMessage()
                    }
                }

                // Modern Scoped Storage Photo Picker (multi-image gallery selection, zero storage permissions)
                val pickMultipleImagesLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 50)
                ) { uris ->
                    if (uris.isNotEmpty()) {
                        vm.importGalleryImages(uris)
                    }
                }

                // SAF PDF Book Picker (supports 50–300+ page scanned PDF books)
                val pickPdfBookLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.OpenDocument()
                ) { uri ->
                    if (uri != null) {
                        vm.importPdfBook(uri)
                    }
                }

                // SAF Custom Export Destination (`CreateDocument`)
                val createDocxLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.CreateDocument(ExportFormat.DOCX.mimeType)
                ) { uri ->
                    val fmt = pendingCustomSaveFormat
                    val scope = pendingCustomSaveScope
                    val pagesSel = pendingCustomSelectedPages
                    if (uri != null && fmt != null) {
                        vm.generateAndSaveToCustomSafUri(fmt, scope, pagesSel, uri)
                    }
                    pendingCustomSaveFormat = null
                }

                val createPdfLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.CreateDocument(ExportFormat.PDF_RECONSTRUCTED.mimeType)
                ) { uri ->
                    val fmt = pendingCustomSaveFormat
                    val scope = pendingCustomSaveScope
                    val pagesSel = pendingCustomSelectedPages
                    if (uri != null && fmt != null) {
                        vm.generateAndSaveToCustomSafUri(fmt, scope, pagesSel, uri)
                    }
                    pendingCustomSaveFormat = null
                }

                BackHandler(enabled = currentScreen != AppScreen.LIBRARY_HOME) {
                    if (currentScreen == AppScreen.CAMERA_CAPTURE && activeProject != null) {
                        vm.openProject(activeProject!!.id)
                    } else {
                        vm.navigateHome()
                    }
                }

                Box(modifier = Modifier.fillMaxSize()) {
                    when (currentScreen) {
                        AppScreen.LIBRARY_HOME -> {
                            LibraryHomeScreen(
                                projects = projects,
                                preprocessingConfig = preprocessingConfig,
                                showPasswordDialog = pendingPasswordPdfUri != null,
                                onSubmitPdfPassword = { password ->
                                    val uri = pendingPasswordPdfUri
                                    if (uri != null) {
                                        vm.importPdfBook(uri, password)
                                    }
                                },
                                onDismissPasswordDialog = { vm.dismissPasswordPrompt() },
                                onPickImages = {
                                    pickMultipleImagesLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                onOpenCamera = { vm.openCameraCapture(appendToCurrentProject = false) },
                                onPickPdfBook = {
                                    pickPdfBookLauncher.launch(arrayOf("application/pdf"))
                                },
                                onUpdateConfig = { vm.updatePreprocessingConfig(it) },
                                onOpenProject = { vm.openProject(it) },
                                onDeleteProject = { vm.deleteProject(it) }
                            )
                        }

                        AppScreen.CAMERA_CAPTURE -> {
                            CameraBookScannerScreen(
                                preprocessor = vm.repository.preprocessor,
                                onBack = {
                                    if (activeProject != null) {
                                        vm.openProject(activeProject!!.id)
                                    } else {
                                        vm.navigateHome()
                                    }
                                },
                                onPageConfirmed = { file ->
                                    vm.onCameraPageCaptured(file)
                                }
                            )
                        }

                        AppScreen.BOOK_REVIEW_EDITOR -> {
                            BookReviewAndExportScreen(
                                project = activeProject,
                                pages = activePages,
                                selectedPageIndex = selectedPageIndex,
                                workerProgress = workerProgress,
                                exportState = exportState,
                                decodeLayout = { vm.decodePageLayout(it) },
                                onBack = { vm.navigateHome() },
                                onSelectPage = { vm.selectPage(it) },
                                onAddCameraPage = { vm.openCameraCapture(appendToCurrentProject = true) },
                                onPauseBatch = { vm.pauseOrCancelActiveBatch() },
                                onResumeBatch = { vm.resumeActiveBatch() },
                                onSaveBlockEdit = { pageId, blockId, newText ->
                                    vm.saveBlockTextEdit(pageId, blockId, newText)
                                },
                                onSaveFullPageEdit = { pageId, newText ->
                                    vm.saveFullPageTextEdit(pageId, newText)
                                },
                                onApplyStyleOverride = { pageId, fam, weight, pt, align, spacing, allPages ->
                                    vm.applyPageOrBookStyleOverride(pageId, fam, weight, pt, align, spacing, allPages)
                                },
                                onSaveToDownloads = { fmt, scope, selectedSet ->
                                    vm.generateAndSaveToDownloads(fmt, scope, selectedSet)
                                },
                                onShareExport = { fmt, scope, selectedSet ->
                                    vm.generateAndShare(context, fmt, scope, selectedSet)
                                },
                                onSaveToCustomFolder = { fmt, scope, selectedSet ->
                                    pendingCustomSaveFormat = fmt
                                    pendingCustomSaveScope = scope
                                    pendingCustomSelectedPages = selectedSet
                                    val baseTitle = activeProject?.title ?: "Book_OCR"
                                    val titleWithScope = when (scope) {
                                        ExportScope.ENTIRE_BOOK -> baseTitle
                                        ExportScope.CURRENT_PAGE_ONLY -> "${baseTitle}_Page_${selectedPageIndex + 1}"
                                        ExportScope.SELECTED_PAGES ->
                                            "${baseTitle}_${PageRangeParser.formatZeroBasedIndicesCompact(selectedSet)}"
                                    }
                                    val suggestedName = vm.repository.storageHelper.sanitizeFileName(
                                        titleWithScope,
                                        fmt.extension
                                    )
                                    if (fmt == ExportFormat.DOCX) {
                                        createDocxLauncher.launch(suggestedName)
                                    } else {
                                        createPdfLauncher.launch(suggestedName)
                                    }
                                }
                            )
                        }
                    }

                    SnackbarHost(
                        hostState = snackbarHostState,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 16.dp)
                    )
                }
            }
        }
    }
}
