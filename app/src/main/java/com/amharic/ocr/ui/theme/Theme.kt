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

// Amharic / Ge'ez Compose Font Families
val AbyssinicaComposeFont = FontFamily(
    Font(R.font.abyssinica_sil_regular, FontWeight.Normal),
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

// Arabic (العربية) Compose Font Families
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

// English / Latin Compose Font Families
val PtSerifLatinComposeFont = FontFamily(
    Font(R.font.pt_serif_regular, FontWeight.Light),
    Font(R.font.pt_serif_regular, FontWeight.Normal),
    Font(R.font.pt_serif_bold, FontWeight.Bold)
)

val PtSansLatinComposeFont = FontFamily(
    Font(R.font.pt_sans_regular, FontWeight.Light),
    Font(R.font.pt_sans_regular, FontWeight.Normal),
    Font(R.font.pt_sans_bold, FontWeight.Bold)
)

fun AmharicFontFamily.toComposeFontFamily(): FontFamily = when (this) {
    AmharicFontFamily.ABYSSINICA_SIL -> AbyssinicaComposeFont
    AmharicFontFamily.NOTO_SERIF_ETHIOPIC -> NotoSerifEthiopicComposeFont
    AmharicFontFamily.NOTO_SANS_ETHIOPIC -> NotoSansEthiopicComposeFont
    AmharicFontFamily.AMIRI_ARABIC -> AmiriArabicComposeFont
    AmharicFontFamily.NOTO_NASKH_ARABIC -> NotoNaskhArabicComposeFont
    AmharicFontFamily.NOTO_SANS_ARABIC -> NotoSansArabicComposeFont
    AmharicFontFamily.PT_SERIF_LATIN -> PtSerifLatinComposeFont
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
