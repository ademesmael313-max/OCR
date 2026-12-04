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
 * Comprehensive bundled TrueType (`.ttf`) font catalog across **Amharic (Ge'ez)**,
 * **Arabic (العربية)**, and **English (Latin)** — pre-installed inside both
 * `app/src/main/assets/fonts/` (for Word `.docx` & TrueType PDF `.pdf` embedding)
 * and `app/src/main/res/font/` (for live Jetpack Compose look-a-like rendering).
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
    // =========================================================================
    // 1. AMHARIC / GE'EZ BUNDLED FONTS (15 Families)
    // =========================================================================
    ABYSSINICA_SIL(
        displayName = "Abyssinica SIL (Classic Book / SIL)",
        primaryScript = ScriptType.AMHARIC_GEEZ,
        docxFontName = "Abyssinica SIL",
        fallbackDocxFont = "Nyala",
        regularAssetPath = "fonts/AbyssinicaSIL-Regular.ttf",
        boldAssetPath = "fonts/EthiopicWashRa-Bold.ttf",
        lightAssetPath = "fonts/AbyssinicaSIL-Regular.ttf",
        isSerif = true,
        samplePreviewText = "ሰላም ለሁላችሁ ይሁን። የኢትዮጵያ መጻሕፍት።",
        description = "SIL scholarly & classic Ethiopian book press serif"
    ),
    ETHIOPIC_WASHRA(
        displayName = "Ethiopic WashRa (ዋሽራ — Traditional Bold Press)",
        primaryScript = ScriptType.AMHARIC_GEEZ,
        docxFontName = "Ethiopic WashRa SemiBold",
        fallbackDocxFont = "Nyala",
        regularAssetPath = "fonts/EthiopicWashRa-SemiBold.ttf",
        boldAssetPath = "fonts/EthiopicWashRa-Bold.ttf",
        lightAssetPath = "fonts/EthiopicWashRa-SemiBold.ttf",
        isSerif = true,
        samplePreviewText = "ምዕራፍ ፩፦ የጥበብ መጀመሪያ እግዚአብሔርን መፍራት ነው።",
        description = "Authentic WashRa calligraphic headline & religious book typeface"
    ),
    GF_ZEMEN_UNICODE(
        displayName = "GF Zemen Unicode (ዘመን — Classic Amharic Print)",
        primaryScript = ScriptType.AMHARIC_GEEZ,
        docxFontName = "GF Zemen Unicode",
        fallbackDocxFont = "Nyala",
        regularAssetPath = "fonts/GFZemenUnicode-Regular.ttf",
        boldAssetPath = "fonts/NotoSerifEthiopic-Bold.ttf",
        lightAssetPath = "fonts/GFZemenUnicode-Regular.ttf",
        isSerif = true,
        samplePreviewText = "አዲስ ዘመን ጋዜጣና የመጽሐፍ ኅትመት ፊደል።",
        description = "Widely used Ethiopian newspaper, novel, and desktop publishing serif"
    ),
    NOTO_SERIF_ETHIOPIC(
        displayName = "Noto Serif Ethiopic (Modern Book Serif / Nyala)",
        primaryScript = ScriptType.AMHARIC_GEEZ,
        docxFontName = "Noto Serif Ethiopic",
        fallbackDocxFont = "Nyala",
        regularAssetPath = "fonts/NotoSerifEthiopic-Regular.ttf",
        boldAssetPath = "fonts/NotoSerifEthiopic-Bold.ttf",
        lightAssetPath = "fonts/NotoSerifEthiopic-Light.ttf",
        isSerif = true,
        samplePreviewText = "የኢትዮጵያ ታሪክና ሥነ ጽሑፍ ጥናት።",
        description = "Crisp modulated serif matching Nyala & academic Amharic books"
    ),
    NOTO_SANS_ETHIOPIC(
        displayName = "Noto Sans Ethiopic (Modern Sans / Ebrima)",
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
    ETHIOPIC_LESSAN(
        displayName = "Ethiopic Lessan (ልሳን — Clean Editorial Sans)",
        primaryScript = ScriptType.AMHARIC_GEEZ,
        docxFontName = "Ethiopic Lessan",
        fallbackDocxFont = "Ebrima",
        regularAssetPath = "fonts/EthiopicLessan-Regular.ttf",
        boldAssetPath = "fonts/NotoSansEthiopic-Bold.ttf",
        lightAssetPath = "fonts/EthiopicLessan-Light.ttf",
        isSerif = false,
        samplePreviewText = "ቀላልና ግልጽ የንባብ ፊደል ለዘመናዊ ሰነዶች።",
        description = "Senamirmir clean humanist sans-serif with Light & Regular weights"
    ),
    WALDBA_JIRET(
        displayName = "Waldba Jiret (ዋልድባ ጅረት — Calligraphic Book)",
        primaryScript = ScriptType.AMHARIC_GEEZ,
        docxFontName = "Waldba Jiret",
        fallbackDocxFont = "Nyala",
        regularAssetPath = "fonts/WaldbaJiret-Regular.ttf",
        boldAssetPath = "fonts/EthiopicWashRa-Bold.ttf",
        lightAssetPath = "fonts/WaldbaJiret-Regular.ttf",
        isSerif = true,
        samplePreviewText = "ዋልድባ ጅረት፦ ባህላዊ የብራናና የመጽሐፍ ቅርጽ።",
        description = "Traditional Jiret slanted-pen Ethiopian book & manuscript style"
    ),
    BRANA_ETHIOPIC(
        displayName = "Brana Regular (ብራና — Parchment Manuscript)",
        primaryScript = ScriptType.AMHARIC_GEEZ,
        docxFontName = "Brana",
        fallbackDocxFont = "Nyala",
        regularAssetPath = "fonts/Brana-Regular.ttf",
        boldAssetPath = "fonts/EthiopicWashRa-Bold.ttf",
        lightAssetPath = "fonts/Brana-Regular.ttf",
        isSerif = true,
        samplePreviewText = "የብራና መጻሕፍት ቅርስና ጥንታዊ ፊደላት።",
        description = "Inspired by classical Ge'ez vellum/parchment codices"
    ),
    WALDBA_WOOKIANOS(
        displayName = "Waldba Wookianos (ውቅያኖስ — Classic Display Serif)",
        primaryScript = ScriptType.AMHARIC_GEEZ,
        docxFontName = "Waldba Wookianos",
        fallbackDocxFont = "Nyala",
        regularAssetPath = "fonts/WaldbaWookianos-Regular.ttf",
        boldAssetPath = "fonts/EthiopicWashRa-Bold.ttf",
        lightAssetPath = "fonts/WaldbaWookianos-Regular.ttf",
        isSerif = true,
        samplePreviewText = "ውቅያኖስ የመጽሐፍ ርዕስና አንቀጽ ፊደል።",
        description = "High-contrast Ethiopian book & chapter title serif"
    ),
    WALDBA_TINT(
        displayName = "Waldba Tint (ጥንት — Heritage Press)",
        primaryScript = ScriptType.AMHARIC_GEEZ,
        docxFontName = "Waldba Tint",
        fallbackDocxFont = "Nyala",
        regularAssetPath = "fonts/WaldbaTint-Regular.ttf",
        boldAssetPath = "fonts/NotoSerifEthiopic-Bold.ttf",
        lightAssetPath = "fonts/WaldbaTint-Regular.ttf",
        isSerif = true,
        samplePreviewText = "ጥንታዊ የኅትመት ቤት ፊደል ቅርጽ።",
        description = "Early 20th-century Addis Ababa letterpress book typography"
    ),
    WALDBA_FANTUWUA(
        displayName = "Waldba Fantuwua (ፋንቱዋ — Artistic Book)",
        primaryScript = ScriptType.AMHARIC_GEEZ,
        docxFontName = "Waldba Fantuwua",
        fallbackDocxFont = "Nyala",
        regularAssetPath = "fonts/WaldbaFantuwua-Regular.ttf",
        boldAssetPath = "fonts/EthiopicWashRa-Bold.ttf",
        lightAssetPath = "fonts/WaldbaFantuwua-Regular.ttf",
        isSerif = true,
        samplePreviewText = "ፋንቱዋ የሥነ ጽሑፍና የግጥም መጽሐፍ ፊደል።",
        description = "Distinctive flared literary & poetry book typeface"
    ),
    WALDBA_HIWUA(
        displayName = "Waldba Hiwua (ሕይወት/ሂዋ — Rounded Scribal)",
        primaryScript = ScriptType.AMHARIC_GEEZ,
        docxFontName = "Waldba Hiwua",
        fallbackDocxFont = "Nyala",
        regularAssetPath = "fonts/WaldbaHiwua-Regular.ttf",
        boldAssetPath = "fonts/NotoSerifEthiopic-Bold.ttf",
        lightAssetPath = "fonts/WaldbaHiwua-Regular.ttf",
        isSerif = true,
        samplePreviewText = "ለስላሳ የእጅ ጽሑፍና የመጽሐፍ ፊደል።",
        description = "Warm organic scribal style for narrative & cultural books"
    ),
    WALDBA_YEBSE(
        displayName = "Waldba Yebse (የብሰ — Compact Print)",
        primaryScript = ScriptType.AMHARIC_GEEZ,
        docxFontName = "Waldba Yebse",
        fallbackDocxFont = "Nyala",
        regularAssetPath = "fonts/WaldbaYebse-Regular.ttf",
        boldAssetPath = "fonts/NotoSerifEthiopic-Bold.ttf",
        lightAssetPath = "fonts/WaldbaYebse-Regular.ttf",
        isSerif = true,
        samplePreviewText = "ለብዙ ገጽ መጻሕፍት ተስማሚ የሆነ ፊደል።",
        description = "Space-efficient book serif ideal for multi-column & dense pages"
    ),
    WALDBA_ZELAN(
        displayName = "Waldba Zelan (ዘላን — Modern Geometric)",
        primaryScript = ScriptType.AMHARIC_GEEZ,
        docxFontName = "Waldba Zelan",
        fallbackDocxFont = "Ebrima",
        regularAssetPath = "fonts/WaldbaZelan-Regular.ttf",
        boldAssetPath = "fonts/NotoSansEthiopic-Bold.ttf",
        lightAssetPath = "fonts/WaldbaZelan-Regular.ttf",
        isSerif = false,
        samplePreviewText = "ዘላን ዘመናዊና ንጹሕ የፊደል አቀራረብ።",
        description = "Clean contemporary geometric Ethiopic style"
    ),
    HIBUR_MONO_ETHIOPIC(
        displayName = "Hibur Mono (ኅቡር ሞኖ — Tabular / Typewriter)",
        primaryScript = ScriptType.AMHARIC_GEEZ,
        docxFontName = "Hibur Mono",
        fallbackDocxFont = "Consolas",
        regularAssetPath = "fonts/HiburMono-Regular.ttf",
        boldAssetPath = "fonts/NotoSansEthiopic-Bold.ttf",
        lightAssetPath = "fonts/HiburMono-Regular.ttf",
        isSerif = false,
        samplePreviewText = "ኅቡር ሞኖ 1234 — ለሰንጠረዥና ቴክኒካል ጽሑፍ።",
        description = "Monospaced Ethiopic + Latin font for typewritten scans, tables & code"
    ),

    // =========================================================================
    // 2. ARABIC / العربية BUNDLED FONTS (4 Families)
    // =========================================================================
    AMIRI_ARABIC(
        displayName = "Amiri (أميري — Classical Bulaq Naskh)",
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
        displayName = "Noto Naskh Arabic (نسخ — Editorial Book Serif)",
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
        displayName = "Noto Sans Arabic (حديث — Modern Clean Sans)",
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
    NOTO_KUFI_ARABIC(
        displayName = "Noto Kufi Arabic (كوفي — Geometric Headings & Print)",
        primaryScript = ScriptType.ARABIC,
        docxFontName = "Noto Kufi Arabic",
        fallbackDocxFont = "Tahoma",
        regularAssetPath = "fonts/NotoKufiArabic-Regular.ttf",
        boldAssetPath = "fonts/NotoKufiArabic-Bold.ttf",
        lightAssetPath = "fonts/NotoKufiArabic-Regular.ttf",
        isSerif = false,
        samplePreviewText = "الخط الكوفي الهندسي للعناوين والكتب الحديثة.",
        description = "Structured geometric Kufi style common in Arabic book titles, magazines & manuals"
    ),

    // =========================================================================
    // 3. ENGLISH / LATIN BUNDLED FONTS (5 Families)
    // =========================================================================
    TINOS_SERIF_LATIN(
        displayName = "Tinos (Times New Roman Metric-Compatible Serif)",
        primaryScript = ScriptType.ENGLISH_LATIN,
        docxFontName = "Tinos",
        fallbackDocxFont = "Times New Roman",
        regularAssetPath = "fonts/Tinos-Regular.ttf",
        boldAssetPath = "fonts/Tinos-Bold.ttf",
        lightAssetPath = "fonts/Tinos-Regular.ttf",
        isSerif = true,
        samplePreviewText = "Chapter I: Metric-exact match for Times New Roman books.",
        description = "Exact metric match for Times New Roman academic papers & classic English books"
    ),
    CRIMSON_TEXT_LATIN(
        displayName = "Crimson Text (Garamond / Old-Style Book Serif)",
        primaryScript = ScriptType.ENGLISH_LATIN,
        docxFontName = "Crimson Text",
        fallbackDocxFont = "Garamond",
        regularAssetPath = "fonts/CrimsonText-Regular.ttf",
        boldAssetPath = "fonts/CrimsonText-Bold.ttf",
        lightAssetPath = "fonts/CrimsonText-Regular.ttf",
        isSerif = true,
        samplePreviewText = "Classical Garamond-inspired old-style literary book typography.",
        description = "High-contrast old-style book press serif for novels, history & philosophy"
    ),
    PT_SERIF_LATIN(
        displayName = "PT Serif (Transitional Georgia-style Book Serif)",
        primaryScript = ScriptType.ENGLISH_LATIN,
        docxFontName = "PT Serif",
        fallbackDocxFont = "Georgia",
        regularAssetPath = "fonts/PTSerif-Regular.ttf",
        boldAssetPath = "fonts/PTSerif-Bold.ttf",
        lightAssetPath = "fonts/PTSerif-Regular.ttf",
        isSerif = true,
        samplePreviewText = "Crisp transitional serif for textbooks and reference works.",
        description = "Sturdy transitional serif matching Georgia & academic textbooks"
    ),
    LATO_SANS_LATIN(
        displayName = "Lato (Modern Humanist Sans — Light / Regular / Bold)",
        primaryScript = ScriptType.ENGLISH_LATIN,
        docxFontName = "Lato",
        fallbackDocxFont = "Calibri",
        regularAssetPath = "fonts/Lato-Regular.ttf",
        boldAssetPath = "fonts/Lato-Bold.ttf",
        lightAssetPath = "fonts/Lato-Light.ttf",
        isSerif = false,
        samplePreviewText = "Clean modern sans-serif with Light, Regular, and Bold weights.",
        description = "Warm contemporary sans-serif matching Calibri & modern English publications"
    ),
    PT_SANS_LATIN(
        displayName = "PT Sans (Clean Technical & Manual Sans)",
        primaryScript = ScriptType.ENGLISH_LATIN,
        docxFontName = "PT Sans",
        fallbackDocxFont = "Arial",
        regularAssetPath = "fonts/PTSans-Regular.ttf",
        boldAssetPath = "fonts/PTSans-Bold.ttf",
        lightAssetPath = "fonts/PTSans-Regular.ttf",
        isSerif = false,
        samplePreviewText = "Modern Technical & Educational Document Layout.",
        description = "Crisp sans-serif matching Arial & technical manuals"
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

@Serializable
data class PageStyleOverride(
    val fontFamilyOverride: AmharicFontFamily? = null,
    val strokeWeightOverride: StrokeWeight? = null,
    val fontSizeScale: Float = 1.0f,
    val baseFontSizePtOverride: Float? = null,
    val alignmentOverride: ParagraphAlignment? = null,
    val lineSpacingOverride: Float? = null
)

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
