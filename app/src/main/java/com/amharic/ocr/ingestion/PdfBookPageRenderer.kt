package com.amharic.ocr.ingestion

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import com.amharic.ocr.model.OcrAppError
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.rendering.ImageType
import com.tom_roush.pdfbox.rendering.PDFRenderer
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class PdfBookMetadata(
    val localPdfFile: File,
    val pageCount: Int,
    val isPasswordProtected: Boolean
)

data class RenderedPdfPage(
    val bitmap: Bitmap,
    val wasDownsampledForMemory: Boolean
)

/**
 * Layer 1: Scanned / Image-Based PDF Book Renderer
 *
 * Designed for 50–300+ page scanned books:
 * - Copies the selected SAF PDF stream once into a private workspace file so background workers
 *   retain reliable random-access `ParcelFileDescriptor` access across process restarts.
 * - Uses Android's hardware-accelerated `PdfRenderer` at ~300 DPI for unencrypted PDFs.
 * - Automatically detects `SecurityException` / encrypted PDFs and falls back to `PdfBox-Android`
 *   with user-supplied password support and `MemoryUsageSetting.setupTempFileOnly()` so large PDFs
 *   do not exhaust heap memory.
 */
class PdfBookPageRenderer(private val context: Context) {

    init {
        if (!PDFBoxResourceLoader.isInitialized()) {
            PDFBoxResourceLoader.init(context.applicationContext)
        }
    }

    /**
     * Copies a SAF [Uri] into [destPdfFile] and inspects page count & encryption state.
     * Throws [OcrAppError.PasswordProtectedPdfException] if encrypted and [password] is null/invalid,
     * or [OcrAppError.CorruptedDocumentException] if unreadable.
     */
    fun importAndInspectPdf(
        sourceUri: Uri,
        destPdfFile: File,
        password: String? = null
    ): PdfBookMetadata {
        destPdfFile.parentFile?.mkdirs()
        try {
            context.contentResolver.openInputStream(sourceUri)?.use { input ->
                FileOutputStream(destPdfFile).use { output ->
                    input.copyTo(output, bufferSize = 64 * 1024)
                }
            } ?: throw OcrAppError.CorruptedDocumentException("Could not open PDF stream from storage.")
        } catch (e: OcrAppError) {
            throw e
        } catch (e: Exception) {
            throw OcrAppError.CorruptedDocumentException("Failed to copy PDF file into workspace.", e)
        }

        return inspectLocalPdf(destPdfFile, password)
    }

    fun inspectLocalPdf(localPdfFile: File, password: String? = null): PdfBookMetadata {
        if (!localPdfFile.exists() || localPdfFile.length() < 16L) {
            throw OcrAppError.CorruptedDocumentException("Selected PDF file is empty or truncated.")
        }

        // Fast path: Android native PdfRenderer when no password is needed
        if (password.isNullOrEmpty()) {
            try {
                ParcelFileDescriptor.open(localPdfFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                    PdfRenderer(pfd).use { renderer ->
                        val count = renderer.pageCount
                        if (count <= 0) {
                            throw OcrAppError.CorruptedDocumentException("PDF contains 0 pages.")
                        }
                        return PdfBookMetadata(
                            localPdfFile = localPdfFile,
                            pageCount = count,
                            isPasswordProtected = false
                        )
                    }
                }
            } catch (sec: SecurityException) {
                throw OcrAppError.PasswordProtectedPdfException()
            } catch (e: OcrAppError) {
                throw e
            } catch (_: Exception) {
                // Fall through to PdfBox inspection in case PdfRenderer dislikes a non-standard header
            }
        }

        // Encrypted or fallback path via PdfBox-Android with temp-file-backed memory management
        try {
            PDDocument.load(
                localPdfFile,
                password ?: "",
                MemoryUsageSetting.setupTempFileOnly()
            ).use { doc ->
                val count = doc.numberOfPages
                if (count <= 0) {
                    throw OcrAppError.CorruptedDocumentException("PDF contains 0 pages.")
                }
                return PdfBookMetadata(
                    localPdfFile = localPdfFile,
                    pageCount = count,
                    isPasswordProtected = !password.isNullOrEmpty() || doc.isEncrypted
                )
            }
        } catch (inv: InvalidPasswordException) {
            throw OcrAppError.PasswordProtectedPdfException(
                if (password.isNullOrEmpty()) {
                    "This PDF book is password-protected. Please enter the password to unlock it."
                } else {
                    "Incorrect PDF password. Please check the password and try again."
                }
            )
        } catch (e: OcrAppError) {
            throw e
        } catch (e: Exception) {
            throw OcrAppError.CorruptedDocumentException("Corrupted or unsupported PDF structure.", e)
        }
    }

    /**
     * Opens a reusable batch session for rendering sequential pages without re-parsing the PDF
     * catalog on every single page.
     */
    fun openSession(localPdfFile: File, password: String? = null): PdfRenderSession {
        if (password.isNullOrEmpty()) {
            try {
                val pfd = ParcelFileDescriptor.open(localPdfFile, ParcelFileDescriptor.MODE_READ_ONLY)
                val nativeRenderer = PdfRenderer(pfd)
                return NativePdfRenderSession(pfd, nativeRenderer)
            } catch (sec: SecurityException) {
                throw OcrAppError.PasswordProtectedPdfException()
            } catch (_: Exception) {
                // Fall back to PdfBox session
            }
        }

        try {
            val pdDoc = PDDocument.load(
                localPdfFile,
                password ?: "",
                MemoryUsageSetting.setupTempFileOnly()
            )
            return PdfBoxRenderSession(pdDoc)
        } catch (inv: InvalidPasswordException) {
            throw OcrAppError.PasswordProtectedPdfException()
        } catch (e: Exception) {
            throw OcrAppError.CorruptedDocumentException("Unable to open PDF book for rendering.", e)
        }
    }

    interface PdfRenderSession : AutoCloseable {
        val pageCount: Int
        fun renderPage(pageIndex: Int, targetDpi: Int = 300): RenderedPdfPage
    }

    private class NativePdfRenderSession(
        private val pfd: ParcelFileDescriptor,
        private val renderer: PdfRenderer
    ) : PdfRenderSession {

        override val pageCount: Int get() = renderer.pageCount

        override fun renderPage(pageIndex: Int, targetDpi: Int): RenderedPdfPage {
            renderer.openPage(pageIndex).use { page ->
                // PdfRenderer page.width / height are in PostScript points (1/72 inch)
                val scale = targetDpi / 72f
                val rawW = max(1, (page.width * scale).roundToInt())
                val rawH = max(1, (page.height * scale).roundToInt())

                return allocateAndRender(rawW, rawH) { w, h ->
                    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                    // Fill opaque white background first because scanned PDFs with transparency masks
                    // otherwise render black behind transparent margins
                    Canvas(bmp).drawColor(Color.WHITE)
                    page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
                    bmp
                }
            }
        }

        override fun close() {
            runCatching { renderer.close() }
            runCatching { pfd.close() }
        }
    }

    private class PdfBoxRenderSession(
        private val document: PDDocument
    ) : PdfRenderSession {

        private val pdfRenderer = PDFRenderer(document)
        override val pageCount: Int get() = document.numberOfPages

        override fun renderPage(pageIndex: Int, targetDpi: Int): RenderedPdfPage {
            val cappedDpi = targetDpi.coerceIn(150, 300).toFloat()
            return try {
                val bmp = pdfRenderer.renderImageWithDPI(pageIndex, cappedDpi, ImageType.RGB)
                RenderedPdfPage(bmp, wasDownsampledForMemory = false)
            } catch (oom: OutOfMemoryError) {
                System.gc()
                try {
                    val bmp = pdfRenderer.renderImageWithDPI(pageIndex, 165f, ImageType.RGB)
                    RenderedPdfPage(bmp, wasDownsampledForMemory = true)
                } catch (oom2: OutOfMemoryError) {
                    throw OcrAppError.LowMemoryProcessingException(cause = oom2)
                }
            }
        }

        override fun close() {
            runCatching { document.close() }
        }
    }

    companion object {
        private const val MAX_BITMAP_EDGE_PX = 2550
        private const val LOW_MEM_BITMAP_EDGE_PX = 1600

        private inline fun allocateAndRender(
            desiredW: Int,
            desiredH: Int,
            renderBlock: (Int, Int) -> Bitmap
        ): RenderedPdfPage {
            val clampScale = min(
                1f,
                MAX_BITMAP_EDGE_PX.toFloat() / max(desiredW, desiredH).coerceAtLeast(1)
            )
            val targetW = max(1, (desiredW * clampScale).roundToInt())
            val targetH = max(1, (desiredH * clampScale).roundToInt())

            return try {
                RenderedPdfPage(renderBlock(targetW, targetH), wasDownsampledForMemory = false)
            } catch (oom: OutOfMemoryError) {
                System.gc()
                val fallbackScale = min(
                    1f,
                    LOW_MEM_BITMAP_EDGE_PX.toFloat() / max(desiredW, desiredH).coerceAtLeast(1)
                )
                val safeW = max(1, (desiredW * fallbackScale).roundToInt())
                val safeH = max(1, (desiredH * fallbackScale).roundToInt())
                try {
                    RenderedPdfPage(renderBlock(safeW, safeH), wasDownsampledForMemory = true)
                } catch (oom2: OutOfMemoryError) {
                    throw OcrAppError.LowMemoryProcessingException(cause = oom2)
                }
            }
        }
    }
}
