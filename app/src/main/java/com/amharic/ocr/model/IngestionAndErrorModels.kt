package com.amharic.ocr.model

import android.graphics.PointF
import kotlinx.serialization.Serializable

/**
 * Supported offline Tesseract LSTM language combinations for Amharic (Ge'ez), English (Latin),
 * and Arabic (العربية) — either single-language or multi-script mixed books!
 */
@Serializable
enum class OcrLanguageMode(
    val displayName: String,
    val shortBadge: String,
    val tesseractSpec: String,
    val includesAmharic: Boolean,
    val includesEnglish: Boolean,
    val includesArabic: Boolean
) {
    ALL_THREE_MIXED(
        displayName = "Amharic + English + Arabic (Auto Multi-Script)",
        shortBadge = "AMH+ENG+ARA",
        tesseractSpec = "amh+eng+ara",
        includesAmharic = true,
        includesEnglish = true,
        includesArabic = true
    ),
    AMHARIC_ENGLISH(
        displayName = "Amharic + English (አማርኛ + English)",
        shortBadge = "AMH+ENG",
        tesseractSpec = "amh+eng",
        includesAmharic = true,
        includesEnglish = true,
        includesArabic = false
    ),
    ARABIC_ENGLISH(
        displayName = "Arabic + English (العربية + English)",
        shortBadge = "ARA+ENG",
        tesseractSpec = "ara+eng",
        includesAmharic = false,
        includesEnglish = true,
        includesArabic = true
    ),
    AMHARIC_ARABIC(
        displayName = "Amharic + Arabic (አማርኛ + العربية)",
        shortBadge = "AMH+ARA",
        tesseractSpec = "amh+ara",
        includesAmharic = true,
        includesEnglish = false,
        includesArabic = true
    ),
    AMHARIC_ONLY(
        displayName = "Amharic Only (አማርኛ ብቻ)",
        shortBadge = "AMH",
        tesseractSpec = "amh",
        includesAmharic = true,
        includesEnglish = false,
        includesArabic = false
    ),
    ARABIC_ONLY(
        displayName = "Arabic Only (العربية فقط)",
        shortBadge = "ARA",
        tesseractSpec = "ara",
        includesAmharic = false,
        includesEnglish = false,
        includesArabic = true
    ),
    ENGLISH_ONLY(
        displayName = "English Only",
        shortBadge = "ENG",
        tesseractSpec = "eng",
        includesAmharic = false,
        includesEnglish = true,
        includesArabic = false
    )
}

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
    val languageMode: OcrLanguageMode = OcrLanguageMode.ALL_THREE_MIXED,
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

enum class ExportScope(val label: String) {
    ENTIRE_BOOK("All Pages"),
    CURRENT_PAGE_ONLY("Current Page"),
    SELECTED_PAGES("Selected Pages")
}

object PageRangeParser {
    /**
     * Parses a human page-selection string (1-based, e.g. `"1, 3, 5-8"`) into a sorted
     * list of 0-based `pageIndex` values clamped to `[0, maxPages - 1]`.
     */
    fun parseOneBasedSelection(spec: String, maxPages: Int): Set<Int> {
        if (maxPages <= 0 || spec.isBlank()) return emptySet()
        val result = sortedSetOf<Int>()
        val tokens = spec.split(',', ';', ' ').map { it.trim() }.filter { it.isNotEmpty() }
        for (tok in tokens) {
            if ('-' in tok) {
                val parts = tok.split('-', limit = 2)
                val startOne = parts[0].trim().toIntOrNull()
                val endOne = parts[1].trim().toIntOrNull()
                if (startOne != null && endOne != null) {
                    val lo = minOf(startOne, endOne).coerceAtLeast(1)
                    val hi = maxOf(startOne, endOne).coerceAtMost(maxPages)
                    for (p in lo..hi) {
                        result.add(p - 1)
                    }
                }
            } else {
                val single = tok.toIntOrNull()
                if (single != null && single in 1..maxPages) {
                    result.add(single - 1)
                }
            }
        }
        return result
    }

    /**
     * Formats a sorted set of 0-based page indices into a compact 1-based label (e.g. `"P.1-2, 5"`).
     */
    fun formatZeroBasedIndicesCompact(indices: Collection<Int>): String {
        val sorted = indices.distinct().sorted()
        if (sorted.isEmpty()) return "None"
        if (sorted.size == 1) return "Page_${sorted[0] + 1}"
        val ranges = mutableListOf<String>()
        var rangeStart = sorted[0]
        var prev = sorted[0]
        for (i in 1 until sorted.size) {
            val cur = sorted[i]
            if (cur == prev + 1) {
                prev = cur
            } else {
                ranges.add(if (rangeStart == prev) "${rangeStart + 1}" else "${rangeStart + 1}-${prev + 1}")
                rangeStart = cur
                prev = cur
            }
        }
        ranges.add(if (rangeStart == prev) "${rangeStart + 1}" else "${rangeStart + 1}-${prev + 1}")
        return "Pages_" + ranges.joinToString("_")
    }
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
        msg: String = "Scan resolution (${widthPx}x${heightPx}px) is very low or blurry; character recognition accuracy may be reduced."
    ) : OcrAppError(msg)

    class LowMemoryProcessingException(
        msg: String = "Device memory was constrained while processing a large page. Automatically retried with downsampled safe dimensions.",
        cause: Throwable? = null
    ) : OcrAppError(msg, cause)

    class ModelInitializationException(
        msg: String = "Failed to initialize bundled offline OCR language data (Amharic / English / Arabic).",
        cause: Throwable? = null
    ) : OcrAppError(msg, cause)
}
