package com.amharic.ocr.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.amharic.ocr.R
import com.amharic.ocr.model.AmharicFontFamily
import com.amharic.ocr.model.StrokeWeight

// =============================================================================
// 1. Amharic / Ge'ez Compose Font Families (15 Bundled Typefaces)
// =============================================================================
val AbyssinicaComposeFont = FontFamily(
    Font(R.font.abyssinica_sil_regular, FontWeight.Normal),
    Font(R.font.ethiopic_washra_bold, FontWeight.Bold)
)

val EthiopicWashRaComposeFont = FontFamily(
    Font(R.font.ethiopic_washra_semibold, FontWeight.Normal),
    Font(R.font.ethiopic_washra_bold, FontWeight.Bold)
)

val GfZemenUnicodeComposeFont = FontFamily(
    Font(R.font.gf_zemen_unicode_regular, FontWeight.Normal),
    Font(R.font.noto_serif_ethiopic_bold, FontWeight.Bold)
)

val NotoSerifEthiopicComposeFont = FontFamily(
    Font(R.font.noto_serif_ethiopic_light, FontWeight.Light),
    Font(R.font.noto_serif_ethiopic_regular, FontWeight.Normal),
    Font(R.font.noto_serif_ethiopic_bold, FontWeight.Bold)
)

val NotoSansEthiopicComposeFont = FontFamily(
    Font(R.font.noto_sans_ethiopic_light, FontWeight.Light),
    Font(R.font.noto_sans_ethiopic_regular, FontWeight.Normal),
    Font(R.font.noto_sans_ethiopic_bold, FontWeight.Bold)
)

val EthiopicLessanComposeFont = FontFamily(
    Font(R.font.ethiopic_lessan_light, FontWeight.Light),
    Font(R.font.ethiopic_lessan_regular, FontWeight.Normal),
    Font(R.font.noto_sans_ethiopic_bold, FontWeight.Bold)
)

val WaldbaJiretComposeFont = FontFamily(
    Font(R.font.waldba_jiret_regular, FontWeight.Normal),
    Font(R.font.ethiopic_washra_bold, FontWeight.Bold)
)

val BranaEthiopicComposeFont = FontFamily(
    Font(R.font.brana_regular, FontWeight.Normal),
    Font(R.font.ethiopic_washra_bold, FontWeight.Bold)
)

val WaldbaWookianosComposeFont = FontFamily(
    Font(R.font.waldba_wookianos_regular, FontWeight.Normal),
    Font(R.font.ethiopic_washra_bold, FontWeight.Bold)
)

val WaldbaTintComposeFont = FontFamily(
    Font(R.font.waldba_tint_regular, FontWeight.Normal),
    Font(R.font.noto_serif_ethiopic_bold, FontWeight.Bold)
)

val WaldbaFantuwuaComposeFont = FontFamily(
    Font(R.font.waldba_fantuwua_regular, FontWeight.Normal),
    Font(R.font.ethiopic_washra_bold, FontWeight.Bold)
)

val WaldbaHiwuaComposeFont = FontFamily(
    Font(R.font.waldba_hiwua_regular, FontWeight.Normal),
    Font(R.font.noto_serif_ethiopic_bold, FontWeight.Bold)
)

val WaldbaYebseComposeFont = FontFamily(
    Font(R.font.waldba_yebse_regular, FontWeight.Normal),
    Font(R.font.noto_serif_ethiopic_bold, FontWeight.Bold)
)

val WaldbaZelanComposeFont = FontFamily(
    Font(R.font.waldba_zelan_regular, FontWeight.Normal),
    Font(R.font.noto_sans_ethiopic_bold, FontWeight.Bold)
)

val HiburMonoComposeFont = FontFamily(
    Font(R.font.hibur_mono_regular, FontWeight.Normal),
    Font(R.font.noto_sans_ethiopic_bold, FontWeight.Bold)
)

// =============================================================================
// 2. Arabic (العربية) Compose Font Families (4 Bundled Typefaces)
// =============================================================================
val AmiriArabicComposeFont = FontFamily(
    Font(R.font.amiri_regular, FontWeight.Light),
    Font(R.font.amiri_regular, FontWeight.Normal),
    Font(R.font.amiri_bold, FontWeight.Bold)
)

val NotoNaskhArabicComposeFont = FontFamily(
    Font(R.font.noto_naskh_arabic_regular, FontWeight.Light),
    Font(R.font.noto_naskh_arabic_regular, FontWeight.Normal),
    Font(R.font.noto_naskh_arabic_bold, FontWeight.Bold)
)

val NotoSansArabicComposeFont = FontFamily(
    Font(R.font.noto_sans_arabic_light, FontWeight.Light),
    Font(R.font.noto_sans_arabic_regular, FontWeight.Normal),
    Font(R.font.noto_sans_arabic_bold, FontWeight.Bold)
)

val NotoKufiArabicComposeFont = FontFamily(
    Font(R.font.noto_kufi_arabic_regular, FontWeight.Light),
    Font(R.font.noto_kufi_arabic_regular, FontWeight.Normal),
    Font(R.font.noto_kufi_arabic_bold, FontWeight.Bold)
)

// =============================================================================
// 3. English / Latin Compose Font Families (5 Bundled Typefaces)
// =============================================================================
val TinosSerifLatinComposeFont = FontFamily(
    Font(R.font.tinos_regular, FontWeight.Light),
    Font(R.font.tinos_regular, FontWeight.Normal),
    Font(R.font.tinos_bold, FontWeight.Bold)
)

val CrimsonTextLatinComposeFont = FontFamily(
    Font(R.font.crimson_text_regular, FontWeight.Light),
    Font(R.font.crimson_text_regular, FontWeight.Normal),
    Font(R.font.crimson_text_bold, FontWeight.Bold)
)

val PtSerifLatinComposeFont = FontFamily(
    Font(R.font.pt_serif_regular, FontWeight.Light),
    Font(R.font.pt_serif_regular, FontWeight.Normal),
    Font(R.font.pt_serif_bold, FontWeight.Bold)
)

val LatoSansLatinComposeFont = FontFamily(
    Font(R.font.lato_light, FontWeight.Light),
    Font(R.font.lato_regular, FontWeight.Normal),
    Font(R.font.lato_bold, FontWeight.Bold)
)

val PtSansLatinComposeFont = FontFamily(
    Font(R.font.pt_sans_regular, FontWeight.Light),
    Font(R.font.pt_sans_regular, FontWeight.Normal),
    Font(R.font.pt_sans_bold, FontWeight.Bold)
)

fun AmharicFontFamily.toComposeFontFamily(): FontFamily = when (this) {
    AmharicFontFamily.ABYSSINICA_SIL -> AbyssinicaComposeFont
    AmharicFontFamily.ETHIOPIC_WASHRA -> EthiopicWashRaComposeFont
    AmharicFontFamily.GF_ZEMEN_UNICODE -> GfZemenUnicodeComposeFont
    AmharicFontFamily.NOTO_SERIF_ETHIOPIC -> NotoSerifEthiopicComposeFont
    AmharicFontFamily.NOTO_SANS_ETHIOPIC -> NotoSansEthiopicComposeFont
    AmharicFontFamily.ETHIOPIC_LESSAN -> EthiopicLessanComposeFont
    AmharicFontFamily.WALDBA_JIRET -> WaldbaJiretComposeFont
    AmharicFontFamily.BRANA_ETHIOPIC -> BranaEthiopicComposeFont
    AmharicFontFamily.WALDBA_WOOKIANOS -> WaldbaWookianosComposeFont
    AmharicFontFamily.WALDBA_TINT -> WaldbaTintComposeFont
    AmharicFontFamily.WALDBA_FANTUWUA -> WaldbaFantuwuaComposeFont
    AmharicFontFamily.WALDBA_HIWUA -> WaldbaHiwuaComposeFont
    AmharicFontFamily.WALDBA_YEBSE -> WaldbaYebseComposeFont
    AmharicFontFamily.WALDBA_ZELAN -> WaldbaZelanComposeFont
    AmharicFontFamily.HIBUR_MONO_ETHIOPIC -> HiburMonoComposeFont
    AmharicFontFamily.AMIRI_ARABIC -> AmiriArabicComposeFont
    AmharicFontFamily.NOTO_NASKH_ARABIC -> NotoNaskhArabicComposeFont
    AmharicFontFamily.NOTO_SANS_ARABIC -> NotoSansArabicComposeFont
    AmharicFontFamily.NOTO_KUFI_ARABIC -> NotoKufiArabicComposeFont
    AmharicFontFamily.TINOS_SERIF_LATIN -> TinosSerifLatinComposeFont
    AmharicFontFamily.CRIMSON_TEXT_LATIN -> CrimsonTextLatinComposeFont
    AmharicFontFamily.PT_SERIF_LATIN -> PtSerifLatinComposeFont
    AmharicFontFamily.LATO_SANS_LATIN -> LatoSansLatinComposeFont
    AmharicFontFamily.PT_SANS_LATIN -> PtSansLatinComposeFont
}

fun StrokeWeight.toComposeFontWeight(): FontWeight = when (this) {
    StrokeWeight.LIGHT -> FontWeight.Light
    StrokeWeight.REGULAR -> FontWeight.Normal
    StrokeWeight.BOLD -> FontWeight.Bold
}

private val LightColors = lightColorScheme(
    primary = Color(0xFF0F4C3A),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD2EFE4),
    onPrimaryContainer = Color(0xFF05291E),
    secondary = Color(0xFF9C6B14),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFFFE5B8),
    onSecondaryContainer = Color(0xFF332000),
    background = Color(0xFFF8F6F1),
    onBackground = Color(0xFF1B1C1A),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF1B1C1A),
    surfaceVariant = Color(0xFFECEAE2),
    onSurfaceVariant = Color(0xFF454843)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF7FD7BA),
    onPrimary = Color(0xFF003829),
    primaryContainer = Color(0xFF0B523E),
    onPrimaryContainer = Color(0xFF9CF4D5),
    secondary = Color(0xFFF3BF65),
    onSecondary = Color(0xFF472D00),
    secondaryContainer = Color(0xFF654200),
    onSecondaryContainer = Color(0xFFFFDEA5),
    background = Color(0xFF131513),
    onBackground = Color(0xFFE3E3DF),
    surface = Color(0xFF1B1E1B),
    onSurface = Color(0xFFE3E3DF),
    surfaceVariant = Color(0xFF2B2F2B),
    onSurfaceVariant = Color(0xFFC4C8C1)
)

@Composable
fun AmharicBookOcrTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colors = if (darkTheme) DarkColors else LightColors
    MaterialTheme(
        colorScheme = colors,
        content = content
    )
}
