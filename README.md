# Multi-Script Book OCR (አማርኛ • English • العربية) — Android Studio (Kotlin)

An offline-ready Android application (`minSdk = 29` / Android 10–15) built in **Kotlin + Jetpack Compose** that extracts **Amharic (Ge'ez script)**, **English (Latin)**, and **Arabic (العربية — full RTL BiDi)** text—including mixed multi-script documents—from camera captures, gallery photos, and **multi-page scanned/image-based PDF books (50–300+ pages)**, preserves visual layout and font characteristics, and exports both **editable Word (`.docx`)** and **selectable layout-matched PDF (`.pdf`)** books.

---

## 1. Bundled Offline Fonts & OCR Language Models (`41 .ttf Files` Across `24 Font Families`)

Every font and language model is pre-bundled offline inside both `app/src/main/assets/fonts/` (for `.docx` & TrueType `.pdf` embedding) and `app/src/main/res/font/` (for live Compose look-a-like rendering):

### Amharic / Ge'ez Bundled Typefaces (15 Families)
1. **Abyssinica SIL** (`AbyssinicaSIL-Regular.ttf`) — Scholarly & classic Ethiopian book press serif
2. **Ethiopic WashRa** (`EthiopicWashRa-SemiBold.ttf`, `EthiopicWashRa-Bold.ttf`) — Authentic WashRa traditional bold & headline press
3. **GF Zemen Unicode** (`GFZemenUnicode-Regular.ttf`) — Classic Ethiopian newspaper, novel & publishing serif
4. **Noto Serif Ethiopic** (`Light`, `Regular`, `Bold`) — Modern modulated book serif (`Nyala` equivalent)
5. **Noto Sans Ethiopic** (`Light`, `Regular`, `Bold`) — Clean monolinear sans-serif (`Ebrima` equivalent)
6. **Ethiopic Lessan** (`Light`, `Regular`) — Senamirmir editorial humanist sans-serif
7. **Waldba Jiret** (`WaldbaJiret-Regular.ttf`) — Traditional Jiret slanted-pen calligraphic book typeface
8. **Brana Regular** (`Brana-Regular.ttf`) — Parchment / vellum Ge'ez manuscript codex style
9. **Waldba Wookianos** (`WaldbaWookianos-Regular.ttf`) — High-contrast Ethiopian display & chapter serif
10. **Waldba Tint** (`WaldbaTint-Regular.ttf`) — Heritage Addis Ababa letterpress book serif
11. **Waldba Fantuwua** (`WaldbaFantuwua-Regular.ttf`) — Flared literary & poetry book typeface
12. **Waldba Hiwua** (`WaldbaHiwua-Regular.ttf`) — Warm organic scribal book font
13. **Waldba Yebse** (`WaldbaYebse-Regular.ttf`) — Compact print serif for multi-column & dense pages
14. **Waldba Zelan** (`WaldbaZelan-Regular.ttf`) — Contemporary geometric Ethiopic style
15. **Hibur Mono** (`HiburMono-Regular.ttf`) — Monospaced Ethiopic + Latin font for typewritten scans & tables

### Arabic / العربية Bundled Typefaces (4 Families — Full Presentation Forms-B & RTL Support)
16. **Amiri** (`Regular`, `Bold`) — Classical Bulaq press Naskh (`Traditional Arabic` equivalent)
17. **Noto Naskh Arabic** (`Regular`, `Bold`) — Clear editorial book Naskh (`Simplified Arabic` equivalent)
18. **Noto Sans Arabic** (`Light`, `Regular`, `Bold`) — Modern low-contrast Arabic sans-serif (`Arial` equivalent)
19. **Noto Kufi Arabic** (`Regular`, `Bold`) — Structured geometric Kufi for titles, magazines & modern manuals

### English / Latin Bundled Typefaces (5 Families)
20. **Tinos** (`Regular`, `Bold`) — Metric-exact match for `Times New Roman` books & academic papers
21. **Crimson Text** (`Regular`, `Bold`) — Classical `Garamond` old-style literary book press serif
22. **PT Serif** (`Regular`, `Bold`) — Sturdy transitional `Georgia`-style textbook serif
23. **Lato** (`Light`, `Regular`, `Bold`) — Warm modern humanist sans (`Calibri` equivalent)
24. **PT Sans** (`Regular`, `Bold`) — Crisp technical & manual sans-serif (`Arial` equivalent)

---

## 2. Offline Tesseract LSTM Models (`app/src/main/assets/tessdata/`)

- `amh.traineddata` — Amharic / Ge'ez script
- `ara.traineddata` — Arabic / العربية script
- `eng.traineddata` — English / Latin script
- Selectable modes: `amh+eng+ara` (Auto Multi-Script), `amh+eng`, `ara+eng`, `amh+ara`, `amh`, `ara`, `eng`.

---

## 3. Export Formats & Flexible Page Selection

- **Flexible Page Selection (`Pages to Export`):**
  - **All Pages** — Exports the entire recognized book.
  - **Current Page (`P.<N>`)** — Exports only the currently viewed single page.
  - **Select Pages (`1 page, 2 pages, or custom ranges`)** — Tap individual `P.1`, `P.2`, `P.3` filter chips or type any page numbers/ranges (e.g. `1, 2` or `2-5, 8`) to export exact subsets.
- **Export Formats:**
  1. **Word (`.docx`)** — Editable OOXML document with embedded TrueType fonts, columns, headings, figures, and RTL/LTR BiDi paragraphs.
  2. **Layout-Matched PDF (`.pdf`)** — Clean reconstructed selectable-text PDF with matched fonts and Arabic contextual glyph shaping.
  3. **Searchable Scan + Text PDF (`.pdf`)** — Deskewed scan image with an aligned selectable Unicode text layer.

---

## 4. Opening & Building the APK in Android Studio

1. Open **Android Studio Ladybug (2024.2.1+)** or newer and select **Open** $\rightarrow$ choose this repository root.
2. Allow Gradle Sync to complete (JDK 17 is configured automatically).
3. Build the installable APK:
   ```bash
   ./gradlew assembleDebug
   ```
   Output APK: `app/build/outputs/apk/debug/app-debug.apk`
