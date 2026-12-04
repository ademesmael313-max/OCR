package com.amharic.ocr.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CropFree
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.amharic.ocr.ingestion.PageImagePreprocessor
import com.amharic.ocr.model.NormalizedPoint
import java.io.File
import java.io.FileOutputStream
import kotlin.math.hypot

/**
 * Layer 4A: CameraX Book Page Scanner with Auto-Quadrilateral Detection & Interactive
 * 4-Corner Perspective Crop Confirmation.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CameraBookScannerScreen(
    preprocessor: PageImagePreprocessor,
    onBack: () -> Unit,
    onPageConfirmed: (File) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    var flashEnabled by remember { mutableStateOf(false) }
    var capturedRawFile by remember { mutableStateOf<File?>(null) }

    val imageCapture = remember {
        ImageCapture.Builder()
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
            .build()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Scan Book Page (Amharic • English • Arabic)") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (capturedRawFile == null && hasCameraPermission) {
                        IconButton(
                            onClick = {
                                flashEnabled = !flashEnabled
                                imageCapture.flashMode = if (flashEnabled) {
                                    ImageCapture.FLASH_MODE_ON
                                } else {
                                    ImageCapture.FLASH_MODE_OFF
                                }
                            }
                        ) {
                            Icon(
                                imageVector = if (flashEnabled) Icons.Default.FlashOn else Icons.Default.FlashOff,
                                contentDescription = "Toggle Flash"
                            )
                        }
                    }
                }
            )
        }
    ) { padding ->
        if (!hasCameraPermission) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    "Camera access is used only to photograph Amharic book pages for offline OCR.",
                    style = MaterialTheme.typography.bodyLarge
                )
                Spacer(Modifier.height(16.dp))
                Button(onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) }) {
                    Text("Grant Camera Permission")
                }
            }
        } else if (capturedRawFile != null) {
            PerspectiveCropConfirmView(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                rawFile = capturedRawFile!!,
                preprocessor = preprocessor,
                onRetake = {
                    capturedRawFile?.delete()
                    capturedRawFile = null
                },
                onAcceptCropped = { finalFile ->
                    onPageConfirmed(finalFile)
                }
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .background(Color.Black)
            ) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        val previewView = PreviewView(ctx).apply {
                            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                        }
                        val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)
                        cameraProviderFuture.addListener({
                            val provider = cameraProviderFuture.get()
                            val preview = Preview.Builder().build().also {
                                it.surfaceProvider = previewView.surfaceProvider
                            }
                            runCatching {
                                provider.unbindAll()
                                provider.bindToLifecycle(
                                    lifecycleOwner,
                                    CameraSelector.DEFAULT_BACK_CAMERA,
                                    preview,
                                    imageCapture
                                )
                            }
                        }, ContextCompat.getMainExecutor(ctx))
                        previewView
                    }
                )

                // Alignment guide frame for book page margins & spine
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val padX = size.width * 0.07f
                    val padY = size.height * 0.08f
                    drawRect(
                        color = Color(0xAA7FD7BA),
                        topLeft = Offset(padX, padY),
                        size = androidx.compose.ui.geometry.Size(size.width - 2 * padX, size.height - 2 * padY),
                        style = Stroke(width = 3.dp.toPx())
                    )
                }

                Surface(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 12.dp),
                    color = Color(0xAA000000),
                    shape = CircleShape
                ) {
                    Text(
                        text = "Align book page inside frame • Auto-deskew & shadow removal enabled",
                        color = Color.White,
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                    )
                }

                FloatingActionButton(
                    onClick = {
                        val tempFile = File(context.cacheDir, "cam_scan_${System.currentTimeMillis()}.jpg")
                        val outputOptions = ImageCapture.OutputFileOptions.Builder(tempFile).build()
                        imageCapture.takePicture(
                            outputOptions,
                            ContextCompat.getMainExecutor(context),
                            object : ImageCapture.OnImageSavedCallback {
                                override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                                    capturedRawFile = tempFile
                                }

                                override fun onError(exception: ImageCaptureException) {
                                    tempFile.delete()
                                }
                            }
                        )
                    },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 28.dp)
                        .size(72.dp),
                    shape = CircleShape,
                    containerColor = MaterialTheme.colorScheme.primary
                ) {
                    Icon(
                        Icons.Default.CameraAlt,
                        contentDescription = "Capture Page",
                        modifier = Modifier.size(32.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun PerspectiveCropConfirmView(
    modifier: Modifier,
    rawFile: File,
    preprocessor: PageImagePreprocessor,
    onRetake: () -> Unit,
    onAcceptCropped: (File) -> Unit
) {
    val context = LocalContext.current
    val previewBitmap = remember(rawFile.absolutePath) {
        val opts = BitmapFactory.Options().apply { inSampleSize = 2 }
        BitmapFactory.decodeFile(rawFile.absolutePath, opts)
    }

    // Initialize 4 perspective handles from automatic quadrilateral detection (or clean 4% inset)
    val corners = remember(rawFile.absolutePath) {
        val detected = previewBitmap?.let { preprocessor.detectDocumentQuadrilateral(it) }
        val initList = detected ?: listOf(
            NormalizedPoint(0.05f, 0.05f),
            NormalizedPoint(0.95f, 0.05f),
            NormalizedPoint(0.95f, 0.95f),
            NormalizedPoint(0.05f, 0.95f)
        )
        mutableStateListOf(*initList.toTypedArray())
    }

    var boxSize by remember { mutableStateOf(IntSize.Zero) }
    var draggedIndex by remember { mutableIntStateOf(-1) }

    Column(
        modifier = modifier
            .background(Color(0xFF141615))
            .padding(12.dp)
    ) {
        Text(
            text = "Drag the 4 corners to match curved or angled page edges for perspective flattening:",
            color = Color.White,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(bottom = 8.dp)
        )

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .onSizeChanged { boxSize = it }
                .pointerInput(boxSize) {
                    detectDragGestures(
                        onDragStart = { offset ->
                            if (boxSize.width <= 0 || boxSize.height <= 0) return@detectDragGestures
                            val nearest = corners.indices.minByOrNull { idx ->
                                val cx = corners[idx].x * boxSize.width
                                val cy = corners[idx].y * boxSize.height
                                hypot(offset.x - cx, offset.y - cy)
                            } ?: -1
                            draggedIndex = nearest
                        },
                        onDragEnd = { draggedIndex = -1 },
                        onDragCancel = { draggedIndex = -1 },
                        onDrag = { change, _ ->
                            change.consume()
                            if (draggedIndex in 0..3 && boxSize.width > 0 && boxSize.height > 0) {
                                val nx = (change.position.x / boxSize.width).coerceIn(0.0f, 1.0f)
                                val ny = (change.position.y / boxSize.height).coerceIn(0.0f, 1.0f)
                                corners[draggedIndex] = NormalizedPoint(nx, ny)
                            }
                        }
                    )
                },
            contentAlignment = Alignment.Center
        ) {
            if (previewBitmap != null) {
                Image(
                    bitmap = previewBitmap.asImageBitmap(),
                    contentDescription = "Captured Page",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.FillBounds
                )
            }

            Canvas(modifier = Modifier.fillMaxSize()) {
                if (corners.size == 4) {
                    val pts = corners.map { Offset(it.x * size.width, it.y * size.height) }
                    val path = Path().apply {
                        moveTo(pts[0].x, pts[0].y)
                        lineTo(pts[1].x, pts[1].y)
                        lineTo(pts[2].x, pts[2].y)
                        lineTo(pts[3].x, pts[3].y)
                        close()
                    }
                    drawPath(path, color = Color(0xFF2CE5A7), style = Stroke(width = 3.dp.toPx()))
                    pts.forEach { pt ->
                        drawCircle(color = Color(0xFF0F4C3A), radius = 12.dp.toPx(), center = pt)
                        drawCircle(color = Color(0xFF2CE5A7), radius = 8.dp.toPx(), center = pt)
                    }
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedButton(onClick = onRetake) {
                Icon(Icons.Default.Refresh, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Retake")
            }

            FilledTonalIconButton(
                onClick = {
                    corners[0] = NormalizedPoint(0.01f, 0.01f)
                    corners[1] = NormalizedPoint(0.99f, 0.01f)
                    corners[2] = NormalizedPoint(0.99f, 0.99f)
                    corners[3] = NormalizedPoint(0.01f, 0.99f)
                }
            ) {
                Icon(Icons.Default.CropFree, contentDescription = "Full Frame")
            }

            Button(
                onClick = {
                    val fullBmp = BitmapFactory.decodeFile(rawFile.absolutePath)
                    if (fullBmp != null) {
                        val warped = preprocessor.warpPerspectiveToFlatPage(fullBmp, corners.toList())
                        val outWarpedFile = File(context.cacheDir, "warped_${System.currentTimeMillis()}.jpg")
                        FileOutputStream(outWarpedFile).use { out ->
                            warped.compress(android.graphics.Bitmap.CompressFormat.JPEG, 94, out)
                        }
                        if (warped !== fullBmp) warped.recycle()
                        fullBmp.recycle()
                        rawFile.delete()
                        onAcceptCropped(outWarpedFile)
                    } else {
                        onAcceptCropped(rawFile)
                    }
                }
            ) {
                Icon(Icons.Default.Check, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Deskew & Run OCR")
            }
        }
    }
}
