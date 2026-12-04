package com.amharic.ocr.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.amharic.ocr.data.local.BookProjectEntity
import com.amharic.ocr.model.OcrLanguageMode
import com.amharic.ocr.model.PreprocessingConfig
import com.amharic.ocr.model.ProjectStatus
import com.amharic.ocr.model.SourceType
import com.amharic.ocr.ui.theme.NotoSerifEthiopicComposeFont

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryHomeScreen(
    projects: List<BookProjectEntity>,
    preprocessingConfig: PreprocessingConfig,
    showPasswordDialog: Boolean,
    onSubmitPdfPassword: (String) -> Unit,
    onDismissPasswordDialog: () -> Unit,
    onPickImages: () -> Unit,
    onOpenCamera: () -> Unit,
    onPickPdfBook: () -> Unit,
    onUpdateConfig: ((PreprocessingConfig) -> PreprocessingConfig) -> Unit,
    onOpenProject: (String) -> Unit,
    onDeleteProject: (String) -> Unit
) {
    var showPreprocessingSheet by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "አማርኛ • English • العربية OCR",
                            fontFamily = NotoSerifEthiopicComposeFont,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "Offline Multi-Script Book OCR • RTL/LTR Layout & Font Matching",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { showPreprocessingSheet = true }) {
                        Icon(Icons.Default.Tune, contentDescription = "Language & Preprocessing Settings")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                IngestionActionHeroCard(
                    currentLanguageMode = preprocessingConfig.languageMode,
                    onSelectLanguageMode = { mode ->
                        onUpdateConfig { it.copy(languageMode = mode) }
                    },
                    onPickPdfBook = onPickPdfBook,
                    onOpenCamera = onOpenCamera,
                    onPickImages = onPickImages,
                    onOpenSettings = { showPreprocessingSheet = true }
                )
            }

            item {
                Text(
                    text = "Recent Books & Scans (${projects.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(top = 6.dp)
                )
            }

            if (projects.isEmpty()) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                Icons.Default.Description,
                                contentDescription = null,
                                modifier = Modifier.size(40.dp),
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = "No scanned books yet",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "Load a scanned PDF book (50–300+ pages), pick page photos from Gallery, or capture curved book pages with the camera in Amharic (Ge'ez), English, Arabic (العربية RTL), or mixed scripts. Export directly to editable Word (.docx) and selectable layout-matched PDF (.pdf).",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(projects, key = { it.id }) { project ->
                    ProjectSummaryCard(
                        project = project,
                        onClick = { onOpenProject(project.id) },
                        onDelete = { onDeleteProject(project.id) }
                    )
                }
            }
        }
    }

    if (showPreprocessingSheet) {
        ModalBottomSheet(onDismissRequest = { showPreprocessingSheet = false }) {
            PreprocessingSettingsSheet(
                config = preprocessingConfig,
                onUpdateConfig = onUpdateConfig
            )
        }
    }

    if (showPasswordDialog) {
        PdfPasswordUnlockDialog(
            onSubmit = onSubmitPdfPassword,
            onDismiss = onDismissPasswordDialog
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun IngestionActionHeroCard(
    currentLanguageMode: OcrLanguageMode,
    onSelectLanguageMode: (OcrLanguageMode) -> Unit,
    onPickPdfBook: () -> Unit,
    onOpenCamera: () -> Unit,
    onPickImages: () -> Unit,
    onOpenSettings: () -> Unit
) {
    ElevatedCard(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer
        )
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Text(
                text = "Import Scanned Book or Page",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Offline recognition for Amharic (፡ ። ፣ ፤), English (Latin), and Arabic (العربية RTL) with script-matched font & column reconstruction.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
            )

            Spacer(Modifier.height(10.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Default.Language,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "Active OCR Script Mode: ${currentLanguageMode.displayName}",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }

            Spacer(Modifier.height(6.dp))

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                OcrLanguageMode.entries.forEach { mode ->
                    FilterChip(
                        selected = currentLanguageMode == mode,
                        onClick = { onSelectLanguageMode(mode) },
                        label = {
                            Text(mode.shortBadge, style = MaterialTheme.typography.labelSmall)
                        }
                    )
                }
            }

            Spacer(Modifier.height(12.dp))

            Button(
                onClick = onPickPdfBook,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.PictureAsPdf, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Load Scanned PDF Book (Batch Queue)")
            }

            Spacer(Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                FilledTonalButton(
                    onClick = onOpenCamera,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.CameraAlt, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Camera Scan")
                }

                FilledTonalButton(
                    onClick = onPickImages,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.PhotoLibrary, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Gallery Pages")
                }
            }

            Spacer(Modifier.height(8.dp))

            AssistChip(
                onClick = onOpenSettings,
                label = { Text("${currentLanguageMode.shortBadge} • Auto-Deskew • Shadow Removal") },
                leadingIcon = {
                    Icon(Icons.Default.AutoFixHigh, contentDescription = null, modifier = Modifier.size(16.dp))
                }
            )
        }
    }
}

@Composable
private fun ProjectSummaryCard(
    project: BookProjectEntity,
    onClick: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = when (project.sourceType) {
                        SourceType.SCANNED_PDF_BOOK -> Icons.Default.PictureAsPdf
                        SourceType.CAMERA_SCAN -> Icons.Default.CameraAlt
                        SourceType.IMAGE_GALLERY -> Icons.Default.PhotoLibrary
                    },
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(28.dp)
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = project.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${project.processedPages} / ${project.totalPages} pages • ${project.defaultFontFamily.docxFontName}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onDelete) {
                    Icon(
                        Icons.Default.DeleteOutline,
                        contentDescription = "Delete Project",
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }

            if (project.status == ProjectStatus.PROCESSING || project.status == ProjectStatus.QUEUED) {
                Spacer(Modifier.height(8.dp))
                val progress = if (project.totalPages > 0) {
                    project.processedPages.toFloat() / project.totalPages.toFloat()
                } else 0f
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Processing page ${(project.processedPages + 1).coerceAtMost(project.totalPages)} of ${project.totalPages}...",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            } else if (project.status == ProjectStatus.PAUSED_CANCELLED) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Paused at ${project.processedPages}/${project.totalPages} pages • Tap to resume or review",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary
                )
            }
        }
    }
}

@Composable
private fun PreprocessingSettingsSheet(
    config: PreprocessingConfig,
    onUpdateConfig: ((PreprocessingConfig) -> PreprocessingConfig) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Languages & Scan Preprocessing Pipeline",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )

        Text(
            text = "OCR Language Combination (Offline LSTM)",
            style = MaterialTheme.typography.labelLarge
        )
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            OcrLanguageMode.entries.forEach { mode ->
                val selected = config.languageMode == mode
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onUpdateConfig { it.copy(languageMode = mode) } },
                    colors = CardDefaults.cardColors(
                        containerColor = if (selected) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                        }
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = mode.displayName,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = mode.tesseractSpec,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }

        SettingToggleRow(
            title = "Auto-Detect Page Borders & Perspective Warp",
            subtitle = "Flattens angled camera captures before OCR",
            checked = config.autoCropMargins,
            onCheckedChange = { v -> onUpdateConfig { it.copy(autoCropMargins = v) } }
        )

        SettingToggleRow(
            title = "Curved Book Spine Shadow Removal",
            subtitle = "Leptonica morphological illumination normalization",
            checked = config.removeBookShadow,
            onCheckedChange = { v -> onUpdateConfig { it.copy(removeBookShadow = v) } }
        )

        SettingToggleRow(
            title = "Automatic Page De-Skewing",
            subtitle = "Aligns tilted lines within ±30° for accurate column detection",
            checked = config.autoDeskew,
            onCheckedChange = { v -> onUpdateConfig { it.copy(autoDeskew = v) } }
        )

        SettingToggleRow(
            title = "Sauvola Local Adaptive Binarization",
            subtitle = "Preserves thin Ge'ez fidels, Arabic harakat/dots, & Latin serifs on yellowed paper",
            checked = config.sauvolaBinarizeForOcr,
            onCheckedChange = { v -> onUpdateConfig { it.copy(sauvolaBinarizeForOcr = v) } }
        )

        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun SettingToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun PdfPasswordUnlockDialog(
    onSubmit: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var password by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Password-Protected PDF") },
        text = {
            Column {
                Text(
                    "This scanned PDF book is encrypted. Enter its password to render pages for offline OCR:",
                    style = MaterialTheme.typography.bodySmall
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("PDF Password") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSubmit(password) },
                enabled = password.isNotEmpty()
            ) {
                Text("Unlock & Start OCR")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
