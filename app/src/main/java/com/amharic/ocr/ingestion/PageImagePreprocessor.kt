package com.amharic.ocr.ingestion

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import com.amharic.ocr.model.NormalizedPoint
import com.amharic.ocr.model.OcrAppError
import com.amharic.ocr.model.PreprocessingConfig
import com.googlecode.leptonica.android.AdaptiveMap
import com.googlecode.leptonica.android.Binarize
import com.googlecode.leptonica.android.Convert
import com.googlecode.leptonica.android.Enhance
import com.googlecode.leptonica.android.Pix
import com.googlecode.leptonica.android.ReadFile
import com.googlecode.leptonica.android.Skew
import com.googlecode.leptonica.android.WriteFile
import java.io.File
import java.io.FileOutputStream
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Result of preprocessing a single book page image or rendered PDF page.
 * Holds paths to disk-cached images so multi-page books never retain large Bitmaps in RAM.
 */
data class PreprocessedPageResult(
    val processedImageFile: File,
    val binarizedOcrFile: File,
    val thumbnailFile: File,
    val widthPx: Int,
    val heightPx: Int,
    val detectedSkewDegrees: Float,
    val isLowResolution: Boolean,
    val wasDownsampledForLowMemory: Boolean
)

/**
 * Layer 1: Ingestion & Preprocessing
 *
 * Handles:
 * - EXIF rotation normalization & safe `inSampleSize` decoding
 * - Automatic page boundary / quadrilateral detection & perspective homography warp
 * - Illumination / curved book spine shadow normalization via Leptonica `AdaptiveMap`
 * - Contrast & unsharp enhancement for faded ink
 * - Automatic page de-skewing (`Skew.deskew`)
 * - Locally-adaptive Sauvola binarization (`Binarize.sauvolaBinarizeTiled`) for clean Fidel strokes
 */
class PageImagePreprocessor(private val context: Context) {

    companion object {
        private const val MAX_DIMENSION_PX = 2600
        private const val FALLBACK_LOW_MEM_DIMENSION_PX = 1650
        private const val MIN_RECOMMENDED_SHORT_EDGE_PX = 650
        private const val THUMBNAIL_MAX_EDGE_PX = 360
    }

    /**
     * Loads an image from a [Uri] or local [File], runs perspective correction, shadow removal,
     * deskewing, and Sauvola binarization, saving outputs into [outputDir].
     */
    fun preprocessUriOrFile(
        sourceUri: Uri?,
        sourceFile: File?,
        pageIndex: Int,
        outputDir: File,
        config: PreprocessingConfig
    ): PreprocessedPageResult {
        outputDir.mkdirs()
        var downsampledForMemory = false

        val rawBitmap = try {
            decodeSafeBitmap(sourceUri, sourceFile, MAX_DIMENSION_PX)
        } catch (oom: OutOfMemoryError) {
            System.gc()
            downsampledForMemory = true
            try {
                decodeSafeBitmap(sourceUri, sourceFile, FALLBACK_LOW_MEM_DIMENSION_PX)
            } catch (oom2: OutOfMemoryError) {
                throw OcrAppError.LowMemoryProcessingException(cause = oom2)
            }
        } ?: throw OcrAppError.CorruptedDocumentException("Unable to decode image for page ${pageIndex + 1}.")

        return try {
            processBitmapInternal(
                inputBitmap = rawBitmap,
                pageIndex = pageIndex,
                outputDir = outputDir,
                config = config,
                wasDownsampledForLowMemory = downsampledForMemory
            )
        } finally {
            if (!rawBitmap.isRecycled) {
                rawBitmap.recycle()
            }
        }
    }

    /**
     * Runs the full preprocessing pipeline on an already-rendered [Bitmap] (such as from PDF).
     * Does not recycle [inputBitmap] directly if an intermediate copy wasn't created, though callers
     * should recycle their own reference after this returns.
     */
    fun preprocessRenderedBitmap(
        inputBitmap: Bitmap,
        pageIndex: Int,
        outputDir: File,
        config: PreprocessingConfig,
        wasDownsampledForLowMemory: Boolean = false
    ): PreprocessedPageResult {
        outputDir.mkdirs()
        return processBitmapInternal(
            inputBitmap = inputBitmap,
            pageIndex = pageIndex,
            outputDir = outputDir,
            config = config,
            wasDownsampledForLowMemory = wasDownsampledForLowMemory
        )
    }

    private fun processBitmapInternal(
        inputBitmap: Bitmap,
        pageIndex: Int,
        outputDir: File,
        config: PreprocessingConfig,
        wasDownsampledForLowMemory: Boolean
    ): PreprocessedPageResult {
        // Step 1: Perspective correction or automatic margin / page border crop
        var workingBitmap = inputBitmap.copy(Bitmap.Config.ARGB_8888, false)
        val quad = config.perspectiveQuad ?: if (config.autoCropMargins) {
            detectDocumentQuadrilateral(workingBitmap)
        } else {
            null
        }

        if (quad != null && quad.size == 4) {
            val warped = warpPerspectiveToFlatPage(workingBitmap, quad)
            if (warped !== workingBitmap) {
                workingBitmap.recycle()
                workingBitmap = warped
            }
        }

        // Step 2: Native Leptonica pipeline (8-bpp grayscale -> shadow removal -> contrast -> deskew -> Sauvola)
        var pixSource: Pix? = null
        var pixGray: Pix? = null
        var pixNormalized: Pix? = null
        var pixDeskewed: Pix? = null
        var pixBinary: Pix? = null

        var skewAngle = 0f
        val processedFile = File(outputDir, "page_${pageIndex}_clean.jpg")
        val binaryFile = File(outputDir, "page_${pageIndex}_bin.png")
        val thumbFile = File(outputDir, "page_${pageIndex}_thumb.jpg")

        var finalWidth = workingBitmap.width
        var finalHeight = workingBitmap.height

        try {
            pixSource = ReadFile.readBitmap(workingBitmap)
            pixGray = if (pixSource.depth == 8) pixSource.clone() else Convert.convertTo8(pixSource)

            // Remove curved spine shadows & uneven camera lighting using morphological background norm
            pixNormalized = if (config.removeBookShadow) {
                runCatching {
                    val bgNorm = AdaptiveMap.backgroundNormMorph(pixGray)
                    if (config.adaptiveContrastNorm) {
                        val contrasted = Enhance.unsharpMasking(bgNorm, 1, 0.35f)
                        bgNorm.recycle()
                        contrasted
                    } else {
                        bgNorm
                    }
                }.getOrElse { pixGray.clone() }
            } else if (config.adaptiveContrastNorm) {
                runCatching { Enhance.unsharpMasking(pixGray, 1, 0.3f) }.getOrElse { pixGray.clone() }
            } else {
                pixGray.clone()
            }

            // Automatic de-skewing with angle tracking
            pixDeskewed = if (config.autoDeskew) {
                val skewInfo = FloatArray(2)
                val d = runCatching { Skew.deskew(pixNormalized, skewInfo) }.getOrNull()
                if (d != null) {
                    skewAngle = skewInfo[0]
                    d
                } else {
                    pixNormalized.clone()
                }
            } else {
                pixNormalized.clone()
            }

            finalWidth = pixDeskewed.width
            finalHeight = pixDeskewed.height

            // Write visually clean, deskewed grayscale page for side-by-side UI review & figure cropping
            val cleanBitmap = WriteFile.writeBitmap(pixDeskewed)
            try {
                FileOutputStream(processedFile).use { out ->
                    cleanBitmap.compress(Bitmap.CompressFormat.JPEG, 90, out)
                }
                writeThumbnail(cleanBitmap, thumbFile)
            } finally {
                cleanBitmap.recycle()
            }

            // Locally-adaptive Sauvola tiled binarization for crisp Ge'ez fidel strokes & stroke-weight analysis
            pixBinary = if (config.sauvolaBinarizeForOcr) {
                val tilesX = max(1, finalWidth / 512)
                val tilesY = max(1, finalHeight / 512)
                runCatching {
                    Binarize.sauvolaBinarizeTiled(pixDeskewed, 11, 0.32f, tilesX, tilesY)
                }.getOrElse {
                    Binarize.otsuAdaptiveThreshold(pixDeskewed)
                }
            } else {
                Binarize.otsuAdaptiveThreshold(pixDeskewed)
            }

            val binBitmap = WriteFile.writeBitmap(pixBinary)
            try {
                FileOutputStream(binaryFile).use { out ->
                    binBitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                }
            } finally {
                binBitmap.recycle()
            }
        } finally {
            pixBinary?.recycle()
            pixDeskewed?.recycle()
            pixNormalized?.recycle()
            pixGray?.recycle()
            pixSource?.recycle()
            if (!workingBitmap.isRecycled) {
                workingBitmap.recycle()
            }
        }

        val shortEdge = min(finalWidth, finalHeight)
        val isLowRes = shortEdge < MIN_RECOMMENDED_SHORT_EDGE_PX

        return PreprocessedPageResult(
            processedImageFile = processedFile,
            binarizedOcrFile = binaryFile,
            thumbnailFile = thumbFile,
            widthPx = finalWidth,
            heightPx = finalHeight,
            detectedSkewDegrees = skewAngle,
            isLowResolution = isLowRes,
            wasDownsampledForLowMemory = wasDownsampledForLowMemory
        )
    }

    /**
     * Detects bright rectangular or slightly trapezoidal book page boundaries against a darker
     * tabletop background when capturing via camera. Returns null if the image already fills the frame.
     */
    fun detectDocumentQuadrilateral(bitmap: Bitmap): List<NormalizedPoint>? {
        val sampleW = 180
        val sampleH = max(120, (bitmap.height.toFloat() / bitmap.width * sampleW).roundToInt())
        val small = Bitmap.createScaledBitmap(bitmap, sampleW, sampleH, true)

        try {
            val pixels = IntArray(sampleW * sampleH)
            small.getPixels(pixels, 0, sampleW, 0, 0, sampleW, sampleH)
            val lum = IntArray(pixels.size)
            var sumLum = 0L
            for (i in pixels.indices) {
                val c = pixels[i]
                val r = (c shr 16) and 0xFF
                val g = (c shr 8) and 0xFF
                val b = c and 0xFF
                val y = (r * 77 + g * 150 + b * 29) shr 8
                lum[i] = y
                sumLum += y
            }

            // Check border brightness vs center brightness to see if there's a dark background around the page
            var borderSum = 0L
            var borderCount = 0
            for (x in 0 until sampleW) {
                borderSum += lum[x] + lum[(sampleH - 1) * sampleW + x]
                borderCount += 2
            }
            for (y in 0 until sampleH) {
                borderSum += lum[y * sampleW] + lum[y * sampleW + (sampleW - 1)]
                borderCount += 2
            }
            val borderMean = borderSum.toFloat() / borderCount.coerceAtLeast(1)
            val overallMean = sumLum.toFloat() / pixels.size

            // If border is already bright paper, skip perspective warp so we don't clip marginal text
            if (borderMean > overallMean * 0.86f || overallMean - borderMean < 24f) {
                return null
            }

            val threshold = ((borderMean + overallMean) * 0.52f).roundToInt()

            // Find extreme page corners in the four quadrants using projection distance (x+y, x-y)
            var tlIdx = -1
            var trIdx = -1
            var brIdx = -1
            var blIdx = -1

            var bestTlScore = Int.MAX_VALUE
            var bestTrScore = Int.MIN_VALUE
            var bestBrScore = Int.MIN_VALUE
            var bestBlScore = Int.MIN_VALUE

            for (y in 2 until sampleH - 2) {
                for (x in 2 until sampleW - 2) {
                    val idx = y * sampleW + x
                    if (lum[idx] >= threshold) {
                        val sumXY = x + y
                        val diffXY = x - y
                        if (sumXY < bestTlScore) {
                            bestTlScore = sumXY
                            tlIdx = idx
                        }
                        if (diffXY > bestTrScore) {
                            bestTrScore = diffXY
                            trIdx = idx
                        }
                        if (sumXY > bestBrScore) {
                            bestBrScore = sumXY
                            brIdx = idx
                        }
                        if (-diffXY > bestBlScore) {
                            bestBlScore = -diffXY
                            blIdx = idx
                        }
                    }
                }
            }

            if (tlIdx < 0 || trIdx < 0 || brIdx < 0 || blIdx < 0) return null

            val tl = NormalizedPoint((tlIdx % sampleW).toFloat() / sampleW, (tlIdx / sampleW).toFloat() / sampleH)
            val tr = NormalizedPoint((trIdx % sampleW).toFloat() / sampleW, (trIdx / sampleW).toFloat() / sampleH)
            val br = NormalizedPoint((brIdx % sampleW).toFloat() / sampleW, (brIdx / sampleW).toFloat() / sampleH)
            val bl = NormalizedPoint((blIdx % sampleW).toFloat() / sampleW, (blIdx / sampleW).toFloat() / sampleH)

            val polyWidth = max(tr.x - tl.x, br.x - bl.x)
            val polyHeight = max(bl.y - tl.y, br.y - tr.y)
            if (polyWidth < 0.45f || polyHeight < 0.45f) return null

            return listOf(tl, tr, br, bl)
        } finally {
            small.recycle()
        }
    }

    /**
     * Applies an 8-DOF perspective homography transform (`Matrix.setPolyToPoly`) to flatten
     * a skewed/angled camera shot of a book page into a rectilinear bitmap.
     */
    fun warpPerspectiveToFlatPage(source: Bitmap, quad: List<NormalizedPoint>): Bitmap {
        if (quad.size != 4) return source
        val w = source.width.toFloat()
        val h = source.height.toFloat()

        val tl = quad[0].toPointF(w, h)
        val tr = quad[1].toPointF(w, h)
        val br = quad[2].toPointF(w, h)
        val bl = quad[3].toPointF(w, h)

        val topWidth = hypot(tr.x - tl.x, tr.y - tl.y)
        val bottomWidth = hypot(br.x - bl.x, br.y - bl.y)
        val targetW = max(topWidth, bottomWidth).roundToInt().coerceIn(300, MAX_DIMENSION_PX)

        val leftHeight = hypot(bl.x - tl.x, bl.y - tl.y)
        val rightHeight = hypot(br.x - tr.x, br.y - tr.y)
        val targetH = max(leftHeight, rightHeight).roundToInt().coerceIn(300, MAX_DIMENSION_PX)

        // Android's Matrix.setPolyToPoly maps src -> dst. To render dst by sampling src,
        // we draw onto a Canvas with that homography matrix.
        val srcPts = floatArrayOf(
            tl.x, tl.y,
            tr.x, tr.y,
            br.x, br.y,
            bl.x, bl.y
        )
        val dstPts = floatArrayOf(
            0f, 0f,
            targetW.toFloat(), 0f,
            targetW.toFloat(), targetH.toFloat(),
            0f, targetH.toFloat()
        )

        val matrix = Matrix()
        if (!matrix.setPolyToPoly(srcPts, 0, dstPts, 0, 4)) {
            return source
        }

        val output = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(output)
        canvas.drawColor(android.graphics.Color.WHITE)
        val paint = android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG or android.graphics.Paint.ANTI_ALIAS_FLAG)
        canvas.drawBitmap(source, matrix, paint)
        return output
    }

    private fun writeThumbnail(source: Bitmap, dest: File) {
        val ratio = min(
            THUMBNAIL_MAX_EDGE_PX.toFloat() / source.width,
            THUMBNAIL_MAX_EDGE_PX.toFloat() / source.height
        ).coerceAtMost(1f)
        val tw = max(1, (source.width * ratio).roundToInt())
        val th = max(1, (source.height * ratio).roundToInt())
        val thumb = Bitmap.createScaledBitmap(source, tw, th, true)
        try {
            FileOutputStream(dest).use { out ->
                thumb.compress(Bitmap.CompressFormat.JPEG, 80, out)
            }
        } finally {
            if (thumb !== source) thumb.recycle()
        }
    }

    private fun decodeSafeBitmap(uri: Uri?, file: File?, maxEdge: Int): Bitmap? {
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        when {
            file != null -> BitmapFactory.decodeFile(file.absolutePath, boundsOpts)
            uri != null -> context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, boundsOpts)
            }
            else -> return null
        }

        if (boundsOpts.outWidth <= 0 || boundsOpts.outHeight <= 0) return null

        var sampleSize = 1
        while (boundsOpts.outWidth / sampleSize > maxEdge || boundsOpts.outHeight / sampleSize > maxEdge) {
            sampleSize *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }

        val decoded = when {
            file != null -> BitmapFactory.decodeFile(file.absolutePath, decodeOpts)
            uri != null -> context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, decodeOpts)
            }
            else -> null
        } ?: return null

        val rotation = readExifRotation(uri, file)
        if (rotation == 0f) return decoded

        val matrix = Matrix().apply { postRotate(rotation) }
        val rotated = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
        if (rotated !== decoded) decoded.recycle()
        return rotated
    }

    private fun readExifRotation(uri: Uri?, file: File?): Float {
        val exif = runCatching {
            when {
                file != null -> ExifInterface(file.absolutePath)
                uri != null -> context.contentResolver.openInputStream(uri)?.use { ExifInterface(it) }
                else -> null
            }
        }.getOrNull() ?: return 0f

        return when (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
    }
}
