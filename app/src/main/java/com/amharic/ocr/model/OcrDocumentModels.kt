package com.amharic.ocr.model

import kotlinx.serialization.Serializable

/**
 * Primary script classification for per-block / per-page layout direction (LTR vs RTL)
 * and script-matched typography.
 */
@Serializable
enum class ScriptType(
    val displayName: String,
    val isRightToLeft: Boolean,
    val docxLangTag: String
) {
    AMHARIC_GEEZ("Amharic (Ge'ez)", isRightToLeft = false, docxLangTag = "am-ET"),
    ARABIC("Arabic (العربية)", isRightToLeft = true, docxLangTag = "ar-SA"),
    ENGLISH_LATIN("English (Latin)", isRightToLeft = false, docxLangTag = "en-US")
}

/**
 * Bundled & system-compatible Amharic (Ge'ez), Arabic (Naskh/Kufi-Sans), and English (Latin)
 * font families used for visual style matching, Compose review rendering, Word (.docx) styling,
 * and TrueType embedded PDF export.
 *
 * (Named `AmharicFontFamily` for Room/JSON backwards compatibility; supports all 3 scripts via `OcrFontFamily` alias.)
 */
@Serializable
enum class AmharicFontFamily(
    val displayName: String,
    val primaryScript: ScriptType,
    val docxFontName: String,
    val fallbackDocxFont: String,
    val regularAssetPath: String,
    val boldAssetPath: String,
    val lightAssetPath: String,
    val isSerif: Boolean,
    val samplePreviewText: String,
    val description: String
) {
    // --- Amharic / Ge'ez Fonts ---
    ABYSSINICA_SIL(
        displayName = "Abyssinica SIL (Amharic Classic / Washra)",
        primaryScript = ScriptType.AMHARIC_GEEZ,
        docxFontName = "Abyssinica SIL",
        fallbackDocxFont = "Nyala",
        regularAssetPath = "fonts/AbyssinicaSIL-Regular.ttf",
        boldAssetPath = "fonts/NotoSerifEthiopic-Bold.ttf",
        lightAssetPath = "fonts/AbyssinicaSIL-Regular.ttf",
        isSerif = true,
        samplePreviewText = "ሰላም ለሁላችሁ ይሁን።",
        description = "Traditional calligraphic Washra / classic Ethiopian book press style"
    ),
    NOTO_SERIF_ETHIOPIC(
        displayName = "Noto Serif Ethiopic (Amharic Book Serif)",
        primaryScript = ScriptType.AMHARIC_GEEZ,
        docxFontName = "Noto Serif Ethiopic",
        fallbackDocxFont = "Nyala",
        regularAssetPath = "fonts/NotoSerifEthiopic-Regular.ttf",
        boldAssetPath = "fonts/NotoSerifEthiopic-Bold.ttf",
        lightAssetPath = "fonts/NotoSerifEthiopic-Light.ttf",
        isSerif = true,
        samplePreviewText = "የኢትዮጵያ ታሪክና ሥነ ጽሑፍ።",
        description = "Crisp modulated serif matching Nyala & academic Amharic printed books"
    ),
    NOTO_SANS_ETHIOPIC(
        displayName = "Noto Sans Ethiopic (Amharic Sans / Ebrima)",
        primaryScript = ScriptType.AMHARIC_GEEZ,
        docxFontName = "Noto Sans Ethiopic",
        fallbackDocxFont = "Ebrima",
        regularAssetPath = "fonts/NotoSansEthiopic-Regular.ttf",
        boldAssetPath = "fonts/NotoSansEthiopic-Bold.ttf",
        lightAssetPath = "fonts/NotoSansEthiopic-Light.ttf",
        isSerif = false,
        samplePreviewText = "ዘመናዊ የአማርኛ ፊደል አጻጻፍ።",
        description = "Uniform monolinear stroke matching Ebrima & modern textbooks"
    ),

    // --- Arabic (العربية) Fonts ---
    AMIRI_ARABIC(
        displayName = "Amiri (Arabic Classic Naskh / أميري)",
        primaryScript = ScriptType.ARABIC,
        docxFontName = "Amiri",
        fallbackDocxFont = "Traditional Arabic",
        regularAssetPath = "fonts/Amiri-Regular.ttf",
        boldAssetPath = "fonts/Amiri-Bold.ttf",
        lightAssetPath = "fonts/Amiri-Regular.ttf",
        isSerif = true,
        samplePreviewText = "بِسْمِ اللَّهِ الرَّحْمَٰنِ الرَّحِيمِ ، كتابة عربية أصيلة.",
        description = "Classical Bulaq press Naskh typeface for traditional Arabic books & literature"
    ),
    NOTO_NASKH_ARABIC(
        displayName = "Noto Naskh Arabic (Arabic Book Serif / نسخ)",
        primaryScript = ScriptType.ARABIC,
        docxFontName = "Noto Naskh Arabic",
        fallbackDocxFont = "Simplified Arabic",
        regularAssetPath = "fonts/NotoNaskhArabic-Regular.ttf",
        boldAssetPath = "fonts/NotoNaskhArabic-Bold.ttf",
        lightAssetPath = "fonts/NotoNaskhArabic-Regular.ttf",
        isSerif = true,
        samplePreviewText = "القراءة مفتاح المعرفة والعلوم الحديثة.",
        description = "Clear editorial Naskh serif matching Simplified Arabic & printed Arabic books"
    ),
    NOTO_SANS_ARABIC(
        displayName = "Noto Sans Arabic (Arabic Modern Sans / حديث)",
        primaryScript = ScriptType.ARABIC,
        docxFontName = "Noto Sans Arabic",
        fallbackDocxFont = "Arial",
        regularAssetPath = "fonts/NotoSansArabic-Regular.ttf",
        boldAssetPath = "fonts/NotoSansArabic-Bold.ttf",
        lightAssetPath = "fonts/NotoSansArabic-Light.ttf",
        isSerif = false,
        samplePreviewText = "تصميم عربي عصري واضح وسهل القراءة.",
        description = "Clean low-contrast sans-serif matching modern Arabic textbooks & reports"
    ),

    // --- English / Latin Fonts ---
    PT_SERIF_LATIN(
        displayName = "PT Serif (English Book Serif / Times-style)",
        primaryScript = ScriptType.ENGLISH_LATIN,
        docxFontName = "PT Serif",
        fallbackDocxFont = "Times New Roman",
        regularAssetPath = "fonts/PTSerif-Regular.ttf",
        boldAssetPath = "fonts/PTSerif-Bold.ttf",
        lightAssetPath = "fonts/PTSerif-Regular.ttf",
        isSerif = true,
        samplePreviewText = "Chapter 1: Classical Book Typography & Layout.",
        description = "Transitional academic & literary book serif matching Times / Georgia prints"
    ),
    PT_SANS_LATIN(
        displayName = "PT Sans (English Clean Sans / Calibri-style)",
        primaryScript = ScriptType.ENGLISH_LATIN,
        docxFontName = "PT Sans",
        fallbackDocxFont = "Calibri",
        regularAssetPath = "fonts/PTSans-Regular.ttf",
        boldAssetPath = "fonts/PTSans-Bold.ttf",
        lightAssetPath = "fonts/PTSans-Regular.ttf",
        isSerif = false,
        samplePreviewText = "Modern Technical & Educational Document Layout.",
        description = "Humanist sans-serif matching Calibri, Arial, and modern English manuals"
    );

    fun assetPathForWeight(weight: StrokeWeight): String = when (weight) {
        StrokeWeight.LIGHT -> lightAssetPath
        StrokeWeight.REGULAR -> regularAssetPath
        StrokeWeight.BOLD -> boldAssetPath
    }
}

typealias OcrFontFamily = AmharicFontFamily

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
 * Per-block detected typography & font characteristics across Amharic, English, and Arabic.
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
    val containsEthiopic: Boolean = false,
    val containsArabic: Boolean = false,
    val containsLatin: Boolean = false
)

@Serializable
data class OcrLineElement(
    val text: String,
    val confidence: Float,
    val bbox: NormalizedRect,
    val isRtl: Boolean = false,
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
    val dominantScript: ScriptType = ScriptType.AMHARIC_GEEZ,
    val isRtl: Boolean = false,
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
 * Complete structured layout, script/directionality profile, font profile, and editable text of a page.
 */
@Serializable
data class PageLayoutDocument(
    val pageIndex: Int,
    val sourceWidthPx: Int,
    val sourceHeightPx: Int,
    val detectedSkewDegrees: Float = 0f,
    val meanConfidence: Float = 0f,
    val columnCount: Int = 1,
    val dominantScript: ScriptType = ScriptType.AMHARIC_GEEZ,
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

        // Only apply a font family override if its script matches the block's script, or if the user
        // explicitly picked a font for the page's primary script; otherwise preserve script-safe font
        // so e.g. an Arabic quote inside an Amharic book still renders with Arabic glyphs!
        val resolvedFamily = styleOverride.fontFamilyOverride?.let { userFont ->
            if (userFont.primaryScript == block.dominantScript || block.dominantScript == dominantScript) {
                userFont
            } else {
                base.fontFamily
            }
        } ?: base.fontFamily

        return base.copy(
            fontFamily = resolvedFamily,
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
