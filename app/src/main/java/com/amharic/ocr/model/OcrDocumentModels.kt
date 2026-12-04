package com.amharic.ocr.model

import kotlinx.serialization.Serializable

/**
 * Bundled & system-compatible Amharic / Ge'ez font families used for visual style matching,
 * in-app Compose review rendering, Word (.docx) styling, and TrueType embedded PDF export.
 */
@Serializable
enum class AmharicFontFamily(
    val displayName: String,
    val docxFontName: String,
    val fallbackDocxFont: String,
    val regularAssetPath: String,
    val boldAssetPath: String,
    val lightAssetPath: String,
    val isSerif: Boolean,
    val description: String
) {
    ABYSSINICA_SIL(
        displayName = "Abyssinica SIL (Classic Book / Washra)",
        docxFontName = "Abyssinica SIL",
        fallbackDocxFont = "Nyala",
        regularAssetPath = "fonts/AbyssinicaSIL-Regular.ttf",
        boldAssetPath = "fonts/NotoSerifEthiopic-Bold.ttf",
        lightAssetPath = "fonts/AbyssinicaSIL-Regular.ttf",
        isSerif = true,
        description = "Traditional calligraphic Washra / liturgical & classic Ethiopian book press style"
    ),
    NOTO_SERIF_ETHIOPIC(
        displayName = "Noto Serif Ethiopic (Modern Book Serif)",
        docxFontName = "Noto Serif Ethiopic",
        fallbackDocxFont = "Nyala",
        regularAssetPath = "fonts/NotoSerifEthiopic-Regular.ttf",
        boldAssetPath = "fonts/NotoSerifEthiopic-Bold.ttf",
        lightAssetPath = "fonts/NotoSerifEthiopic-Light.ttf",
        isSerif = true,
        description = "Crisp modulated serif matching Nyala & academic Amharic printed books"
    ),
    NOTO_SANS_ETHIOPIC(
        displayName = "Noto Sans Ethiopic (Clean Sans / Ebrima)",
        docxFontName = "Noto Sans Ethiopic",
        fallbackDocxFont = "Ebrima",
        regularAssetPath = "fonts/NotoSansEthiopic-Regular.ttf",
        boldAssetPath = "fonts/NotoSansEthiopic-Bold.ttf",
        lightAssetPath = "fonts/NotoSansEthiopic-Light.ttf",
        isSerif = false,
        description = "Uniform monolinear stroke matching Ebrima, textbooks, & modern sans-serif prints"
    );

    fun assetPathForWeight(weight: StrokeWeight): String = when (weight) {
        StrokeWeight.LIGHT -> lightAssetPath
        StrokeWeight.REGULAR -> regularAssetPath
        StrokeWeight.BOLD -> boldAssetPath
    }
}

@Serializable
enum class StrokeWeight(val displayName: String, val cssWeight: Int) {
    LIGHT("Light", 300),
    REGULAR("Regular", 400),
    BOLD("Bold", 700)
}

@Serializable
enum class ParagraphAlignment(val displayName: String, val docxVal: String) {
    LEFT("Left", "left"),
    CENTER("Centered", "center"),
    RIGHT("Right", "right"),
    JUSTIFIED("Justified", "both")
}

@Serializable
enum class BlockRole(val displayName: String) {
    TITLE("Book / Chapter Title"),
    HEADING_1("Heading 1"),
    HEADING_2("Heading 2"),
    BODY("Body Paragraph"),
    CAPTION("Caption / Footnote"),
    HEADER_FOOTER("Page Header / Footer")
}

/**
 * Normalized [0f..1f] rectangle relative to the preprocessed page dimensions.
 * Storing normalized coordinates makes layout reconstruction resolution-independent
 * across A4/B5/Letter PDFs and Word (.docx) page sizes.
 */
@Serializable
data class NormalizedRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
) {
    val width: Float get() = (right - left).coerceAtLeast(0f)
    val height: Float get() = (bottom - top).coerceAtLeast(0f)
    val centerX: Float get() = (left + right) * 0.5f
    val centerY: Float get() = (top + bottom) * 0.5f
}

/**
 * Per-block detected typography & font characteristics.
 */
@Serializable
data class DetectedFontStyle(
    val fontFamily: AmharicFontFamily = AmharicFontFamily.NOTO_SERIF_ETHIOPIC,
    val strokeWeight: StrokeWeight = StrokeWeight.REGULAR,
    val estimatedFontSizePt: Float = 11.5f,
    val lineSpacingMultiplier: Float = 1.25f,
    val strokeDensity: Float = 0.24f,
    val serifModulationScore: Float = 0.5f,
    val xHeightRatio: Float = 0.72f
)

@Serializable
data class OcrWordElement(
    val text: String,
    val confidence: Float,
    val bbox: NormalizedRect,
    val containsEthiopic: Boolean,
    val containsLatin: Boolean
)

@Serializable
data class OcrLineElement(
    val text: String,
    val confidence: Float,
    val bbox: NormalizedRect,
    val words: List<OcrWordElement> = emptyList()
)

@Serializable
data class DocumentTextBlock(
    val id: String,
    val readingOrder: Int,
    val columnIndex: Int,
    val role: BlockRole,
    val alignment: ParagraphAlignment,
    val bbox: NormalizedRect,
    val text: String,
    val confidence: Float,
    val style: DetectedFontStyle,
    val firstLineIndentRatio: Float = 0f,
    val spaceBeforePt: Float = 0f,
    val spaceAfterPt: Float = 6f,
    val lines: List<OcrLineElement> = emptyList()
)

/**
 * Represents a non-text embedded figure, illustration, diagram, or ornament detected on the page.
 */
@Serializable
data class EmbeddedFigureBlock(
    val id: String,
    val columnIndex: Int,
    val bbox: NormalizedRect,
    val croppedImagePath: String,
    val captionText: String? = null
)

@Serializable
data class PageMarginsNormalized(
    val left: Float = 0.08f,
    val top: Float = 0.08f,
    val right: Float = 0.08f,
    val bottom: Float = 0.08f
)

/**
 * User-editable style override applied per page or across the entire book before export.
 */
@Serializable
data class PageStyleOverride(
    val fontFamilyOverride: AmharicFontFamily? = null,
    val strokeWeightOverride: StrokeWeight? = null,
    val fontSizeScale: Float = 1.0f,
    val baseFontSizePtOverride: Float? = null,
    val alignmentOverride: ParagraphAlignment? = null,
    val lineSpacingOverride: Float? = null
)

/**
 * Complete structured layout, font profile, and editable text of a single recognized page.
 */
@Serializable
data class PageLayoutDocument(
    val pageIndex: Int,
    val sourceWidthPx: Int,
    val sourceHeightPx: Int,
    val detectedSkewDegrees: Float = 0f,
    val meanConfidence: Float = 0f,
    val columnCount: Int = 1,
    val dominantFontStyle: DetectedFontStyle = DetectedFontStyle(),
    val margins: PageMarginsNormalized = PageMarginsNormalized(),
    val textBlocks: List<DocumentTextBlock> = emptyList(),
    val figures: List<EmbeddedFigureBlock> = emptyList(),
    val styleOverride: PageStyleOverride = PageStyleOverride(),
    val qualityWarning: String? = null
) {
    fun fullPlainText(): String =
        textBlocks.sortedBy { it.readingOrder }.joinToString("\n\n") { it.text }

    fun effectiveBlockStyle(block: DocumentTextBlock): DetectedFontStyle {
        val base = block.style
        val scaledSize = styleOverride.baseFontSizePtOverride?.let { overrideBase ->
            when (block.role) {
                BlockRole.TITLE -> overrideBase * 1.55f
                BlockRole.HEADING_1 -> overrideBase * 1.35f
                BlockRole.HEADING_2 -> overrideBase * 1.18f
                BlockRole.CAPTION, BlockRole.HEADER_FOOTER -> overrideBase * 0.85f
                BlockRole.BODY -> overrideBase
            }
        } ?: (base.estimatedFontSizePt * styleOverride.fontSizeScale)

        return base.copy(
            fontFamily = styleOverride.fontFamilyOverride ?: base.fontFamily,
            strokeWeight = styleOverride.strokeWeightOverride
                ?: if (block.role == BlockRole.TITLE || block.role == BlockRole.HEADING_1 || block.role == BlockRole.HEADING_2) {
                    StrokeWeight.BOLD
                } else {
                    base.strokeWeight
                },
            estimatedFontSizePt = scaledSize.coerceIn(7f, 42f),
            lineSpacingMultiplier = styleOverride.lineSpacingOverride ?: base.lineSpacingMultiplier
        )
    }

    fun effectiveBlockAlignment(block: DocumentTextBlock): ParagraphAlignment =
        styleOverride.alignmentOverride ?: block.alignment
}
