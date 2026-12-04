package com.amharic.ocr

import android.app.Application
import com.amharic.ocr.data.local.AppDatabase
import com.amharic.ocr.data.repository.BookOcrRepository
import com.amharic.ocr.export.DocxBookExporter
import com.amharic.ocr.export.PdfBookExporter
import com.amharic.ocr.export.ScopedStorageExportHelper
import com.amharic.ocr.ingestion.PageImagePreprocessor
import com.amharic.ocr.ingestion.PdfBookPageRenderer
import com.amharic.ocr.ocr.AmharicTesseractEngine
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader

class AmharicOcrApp : Application() {

    lateinit var repository: BookOcrRepository
        private set

    override fun onCreate() {
        super.onCreate()
        PDFBoxResourceLoader.init(applicationContext)

        val database = AppDatabase.getInstance(this)
        val preprocessor = PageImagePreprocessor(this)
        val pdfRenderer = PdfBookPageRenderer(this)
        val ocrEngine = AmharicTesseractEngine(this)
        val docxExporter = DocxBookExporter(this)
        val pdfExporter = PdfBookExporter(this)
        val storageHelper = ScopedStorageExportHelper(this)

        repository = BookOcrRepository(
            context = this,
            database = database,
            preprocessor = preprocessor,
            pdfRenderer = pdfRenderer,
            ocrEngine = ocrEngine,
            docxExporter = docxExporter,
            pdfExporter = pdfExporter,
            storageHelper = storageHelper
        )
    }
}
