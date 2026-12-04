# Multi-Script Book OCR (አማርኛ • English • العربية) — Android Studio (Kotlin)

An offline-ready Android application (`minSdk = 29` / Android 10–15) built in **Kotlin + Jetpack Compose** that extracts **Amharic (Ge'ez script)**, **English (Latin)**, and **Arabic (العربية — full RTL BiDi)** text—including mixed multi-script documents—from camera captures, gallery photos, and **multi-page scanned/image-based PDF books (50–300+ pages)**, preserves visual layout and font characteristics, and exports both **editable Word (`.docx`)** and **selectable layout-matched PDF (`.pdf`)** books.

---

## 1. Supported Languages, Scripts & Bundled Fonts

All offline OCR LSTM models (`assets/tessdata/`) and TrueType font families (`assets/fonts/` & `res/font/`) are bundled directly inside the app:

| Script | Offline Tesseract Model | Bundled TrueType Fonts (Matched Automatically) | Direction & Punctuation |
|---|---|---|---|
| **Amharic (Ge'ez)** | `amh.traineddata` | `Abyssinica SIL` (Washra / Classic), `Noto Serif Ethiopic` (`Nyala` style), `Noto Sans Ethiopic` (`Ebrima` style) | LTR • `፡` `።` `፣` `፤` `፥` `፦` `፧` `፨` |
| **Arabic (العربية)** | `ara.traineddata` | `Amiri` (Classic Bulaq Naskh), `Noto Naskh Arabic` (Book Serif), `Noto Sans Arabic` (Modern Sans) | **RTL BiDi** • `،` `؛` `؟` `ـ` `«` `»` |
| **English (Latin)** | `eng.traineddata` | `PT Serif` (Times/Georgia Book Serif), `PT Sans` (Calibri/Arial Sans) | LTR • `—` `–` `“` `”` `…` |

Users can choose any offline language mode before scanning (`amh+eng+ara` Auto Multi-Script, `amh+eng`, `ara+eng`, `amh+ara`, `amh`, `ara`, or `eng`).

---

## 2. Arabic RTL + Multi-Script Layout & Export Architecture

- **Contextual Arabic PDF Shaping & BiDi Reordering (`ArabicPdfBiDiShaper.kt`):**
  Resolves mandatory Lam-Alef ligatures (`لا`, `لأ`, `لإ`, `لآ`), contextual joining (`Isolated`, `Initial`, `Medial`, `Final` Presentation Forms-B), mirrored brackets (`(` $\leftrightarrow$ `)`), and right-to-left visual run ordering while preserving embedded English phrases and numbers (`2026`, `٠-٩`) in natural LTR order.
- **Per-Run Multi-Script Font Switching (`PdfBookExporter.kt`):**
  If a single line mixes Amharic, Arabic, and English words, the PDF exporter automatically switches across the embedded TrueType fonts per script run so no glyph is ever blank or dropped.
- **RTL Word (`.docx`) Sections & Paragraphs (`DocxBookExporter.kt`):**
  Emits OOXML `<w:bidi/>` on RTL sections (right-to-left multi-column ordering), `<w:bidi/>` on Arabic paragraphs, `<w:rtl/>` on Arabic runs, and embeds only the `.ttf` fonts used in the document.
- **In-App BiDi Reviewer (`BookReviewAndExportScreen.kt`):**
  Automatically switches `LayoutDirection.Rtl` / `TextDirection.ContentOrRtl` per paragraph block and provides a 3-tab punctuation quick-bar (**Amharic**, **Arabic**, **English**).

---

## 3. Opening & Building the APK in Android Studio

1. Open **Android Studio Ladybug (2024.2.1+)** or newer and select **Open** $\rightarrow$ choose this repository root.
2. Allow Gradle Sync to complete (JDK 17 is configured automatically).
3. Build the installable APK:
   ```bash
   ./gradlew assembleDebug
   ```
   Output APK: `app/build/outputs/apk/debug/app-debug.apk`
