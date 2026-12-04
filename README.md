# Amharic Book OCR (የአማርኛ መጽሐፍ OCR) — Android Studio (Kotlin)

An offline-ready Android application (API 29+ / Android 10–15) built in **Kotlin + Jetpack Compose** that extracts **Amharic (Ge'ez script)** and mixed **Amharic/English** text from camera captures, gallery photos, and **multi-page scanned/image-based PDF books (50–300+ pages)**, preserves visual layout and font characteristics, and exports both **editable Word (`.docx`)** and **selectable layout-matched PDF (`.pdf`)** books.

---

## 1. Recommended Tech Stack

| Layer | Technology | Rationale |
|---|---|---|
| **Language & UI** | **Kotlin 2.0.21**, **Jetpack Compose (Material 3)** | Responsive split-view proofreading, pinch-to-zoom scan overlay, live Ge'ez font rendering |
| **Target SDK** | `minSdk = 29` (Android 10), `targetSdk = 35` | Clean Scoped Storage (`PhotoPicker`, SAF `OpenDocument`/`CreateDocument`, `MediaStore.Downloads`) with zero broad storage permission abuse |
| **Camera & Ingestion** | **CameraX 1.4.0** + 8-DOF Homography (`Matrix.setPolyToPoly`) | Live page framing, automatic quadrilateral border detection, interactive 4-corner perspective flattening |
| **Image Preprocessing** | **Leptonica 1.85 JNI** (bundled via `tesseract4android`) | Morphological background normalization (`AdaptiveMap`) for curved book-spine shadows, unsharp contrast enhancement, automatic de-skewing (`Skew.deskew`), and locally-adaptive tiled Sauvola binarization |
| **Amharic OCR Engine** | **Tesseract4Android 4.9.0 (`OpenMP` / Tesseract 5.5.1 LSTM)** + bundled `amh.traineddata` & `eng.traineddata` | Accurate offline Ge'ez fidel, Ethiopic punctuation (`፡`, `።`, `፣`, `፤`, `፥`, `፦`), and mixed Amharic/English recognition with hierarchical `ResultIterator` (`RIL_PARA`, `RIL_TEXTLINE`, `RIL_WORD`) bounding boxes |
| **PDF Book Rendering** | Android **`PdfRenderer`** + **`PdfBox-Android 2.0.27.0`** fallback | Fast 300 DPI bitmap rendering for scanned PDF books + encrypted/password-protected PDF support with temp-file memory management |
| **Batch Queue & Persistence** | **WorkManager** (`CoroutineWorker` + Foreground Service) + **Room SQLite** | Processes 50–300+ page books off the UI thread with live `"Processing page X of Y..."` notifications, pause/cancel/resume support, and aggressive `Bitmap.recycle()` memory safety |
| **Word (`.docx`) Exporter** | Custom **Streaming ECMA-376 OpenXML `.docx` Builder** | Avoids Apache POI's 25MB+ Dalvik overhead while supporting multi-column sections (`w:cols`), margins, headings, paragraph justification, embedded cropped figures (`word/media/`), and embedded TrueType Amharic fonts (`word/fonts/`) |
| **PDF (`.pdf`) Exporter** | **`PdfBox-Android` (`PDType0Font` TrueType Unicode subsetting)** | Generates both clean reconstructed look-a-like selectable PDFs and archival searchable-scan sandwich PDFs using bundled Ge'ez `.ttf` fonts |

---

## 2. Bundled Offline Assets Included in Repository

All required offline OCR models and TrueType fonts are pre-bundled inside the project:

- **`app/src/main/assets/tessdata/`**
  - `amh.traineddata` — Amharic / Ge'ez LSTM model
  - `eng.traineddata` — English secondary model for mixed-script citations & numbers
- **`app/src/main/assets/fonts/` & `app/src/main/res/font/`**
  - `AbyssinicaSIL-Regular.ttf` — Classic Washra / traditional Ethiopian book press serif (`Nyala` fallback)
  - `NotoSerifEthiopic-{Light,Regular,Bold}.ttf` — Modern modulated academic Amharic serif (`Nyala` fallback)
  - `NotoSansEthiopic-{Light,Regular,Bold}.ttf` — Clean monolinear sans-serif (`Ebrima` fallback)

---

## 3. Modular Project Architecture

```text
app/src/main/java/com/amharic/ocr/
├── model/
│   ├── OcrDocumentModels.kt        # NormalizedRect, DetectedFontStyle, DocumentTextBlock, PageLayoutDocument
│   └── IngestionAndErrorModels.kt  # PreprocessingConfig, ExportFormat, typed OcrAppError hierarchy
├── ingestion/                      # [Layer 1: Ingestion & Preprocessing]
│   ├── PageImagePreprocessor.kt    # Safe decoding, quad detection, perspective warp, shadow removal, deskew, Sauvola
│   └── PdfBookPageRenderer.kt      # 300 DPI PdfRenderer + password-aware PdfBox temp-file renderer
├── ocr/                            # [Layer 2: OCR & Layout/Font Analyzer]
│   ├── AmharicTesseractEngine.kt   # Mutex-guarded TessBaseAPI (amh+eng), ResultIterator bounding boxes & figures
│   ├── FontAndLayoutAnalyzer.kt    # Stroke weight, serif/Washra modulation, point size, columns, alignment, headings
│   └── EthiopicTextNormalizer.kt   # Ge'ez punctuation (፡ ። ፣ ፤ ፥ ፦) & mixed-script text normalization
├── export/                         # [Layer 3: Document Builder & Exporter]
│   ├── DocxBookExporter.kt         # OpenXML .docx generator with embedded TTF fonts, columns, headings & figures
│   ├── PdfBookExporter.kt          # Selectable look-a-like PDF & searchable scan PDF generator (PDType0Font)
│   └── ScopedStorageExportHelper.kt# MediaStore.Downloads, SAF CreateDocument, and FileProvider Share Sheet
├── data/
│   ├── local/                      # Room entities & DAOs (BookProjectEntity, BookPageEntity)
│   └── repository/                 # BookOcrRepository coordinating batch queue, edits, style overrides & exports
├── worker/
│   └── BookOcrBatchWorker.kt       # Cancelable foreground WorkManager queue for 50-300+ page PDF books
└── ui/                             # [Layer 4: UI & Review Screen]
    ├── MainOcrViewModel.kt         # Reactive StateFlows for queue progress, active page review, and export state
    ├── theme/Theme.kt              # Compose FontFamily bindings for Abyssinica SIL, Noto Serif & Noto Sans Ethiopic
    └── screens/
        ├── LibraryHomeScreen.kt        # Import hub, preprocessing toggles, PDF password unlock dialog
        ├── CameraBookScannerScreen.kt  # CameraX live guide + draggable 4-corner perspective crop
        └── BookReviewAndExportScreen.kt# Page strip, split scan/text editor, Ge'ez punctuation bar, style overrides & export
```

---

## 4. Opening & Building the APK in Android Studio

1. Open **Android Studio Ladybug (2024.2.1+)** or newer and select **Open** -> choose this repository root.
2. Allow Gradle Sync to complete (JDK 17 is configured automatically via `compileOptions`).
3. Build or install the APK:
   ```bash
   ./gradlew assembleDebug
   ```
   The installable APK will be generated at:
   `app/build/outputs/apk/debug/app-debug.apk`
4. Automated cloud APK builds are also configured in `.github/workflows/android-apk.yml`.
