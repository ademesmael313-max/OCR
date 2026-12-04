package com.amharic.ocr.model

import android.graphics.PointF
import kotlinx.serialization.Serializable

enum class SourceType {
    IMAGE_GALLERY,
    CAMERA_SCAN,
    SCANNED_PDF_BOOK
}

enum class ProjectStatus {
    IDLE,
    QUEUED,
    PROCESSING,
    READY_FOR_REVIEW,
    COMPLETED,
    PAUSED_CANCELLED,
    FAILED
}

enum class PageProcessingStatus {
    PENDING,
    PREPROCESSING,
    RECOGNIZING,
    COMPLETED,
    EDITED,
    ERROR
}

@Serializable
data class PreprocessingConfig(
    val autoCropMargins: Boolean = true,
    val perspectiveQuad: List<NormalizedPoint>? = null,
    val autoDeskew: Boolean = true,
    val adaptiveContrastNorm: Boolean = true,
    val removeBookShadow: Boolean = true,
    val sauvolaBinarizeForOcr: Boolean = true,
    val targetRenderDpi: Int = 300,
    val includeEnglishSecondary: Boolean = true
)

@Serializable
data class NormalizedPoint(
    val x: Float,
    val y: Float
) {
    fun toPointF(width: Float, height: Float): PointF = PointF(x * width, y * height)
}

enum class ExportFormat(val extension: String, val mimeType: String, val label: String) {
    DOCX(
        extension = "docx",
        mimeType = "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
        label = "Word (.docx)"
    ),
    PDF_RECONSTRUCTED(
        extension = "pdf",
        mimeType = "application/pdf",
        label = "Layout-Matched PDF (.pdf)"
    ),
    PDF_SANDWICH_HYBRID(
        extension = "pdf",
        mimeType = "application/pdf",
        label = "Searchable Scan + Text PDF (.pdf)"
    )
}

sealed class OcrAppError(override val message: String, override val cause: Throwable? = null) : Exception(message, cause) {
    class PasswordProtectedPdfException(
        msg: String = "This PDF book is password-protected. Enter the PDF password to unlock and process it."
    ) : OcrAppError(msg)

    class CorruptedDocumentException(
        msg: String = "The selected file appears to be corrupted, truncated, or in an unsupported format.",
        cause: Throwable? = null
    ) : OcrAppError(msg, cause)

    class LowResolutionScanException(
        val widthPx: Int,
        val heightPx: Int,
        msg: String = "Scan resolution (${widthPx}x${heightPx}px) is very low or blurry; Amharic fidel recognition accuracy may be reduced."
    ) : OcrAppError(msg)

    class LowMemoryProcessingException(
        msg: String = "Device memory was constrained while processing a large page. Automatically retried with downsampled safe dimensions.",
        cause: Throwable? = null
    ) : OcrAppError(msg, cause)

    class ModelInitializationException(
        msg: String = "Failed to initialize bundled Amharic OCR language data.",
        cause: Throwable? = null
    ) : OcrAppError(msg, cause)
}
