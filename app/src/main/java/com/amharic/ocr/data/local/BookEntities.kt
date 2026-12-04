package com.amharic.ocr.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.amharic.ocr.model.AmharicFontFamily
import com.amharic.ocr.model.PageProcessingStatus
import com.amharic.ocr.model.ProjectStatus
import com.amharic.ocr.model.SourceType

@Entity(tableName = "book_projects")
data class BookProjectEntity(
    @PrimaryKey
    val id: String,
    val title: String,
    val sourceType: SourceType,
    val sourceUriString: String?,
    val localPdfPath: String? = null,
    val pdfPassword: String? = null,
    val totalPages: Int,
    val processedPages: Int = 0,
    val status: ProjectStatus = ProjectStatus.IDLE,
    val defaultFontFamily: AmharicFontFamily = AmharicFontFamily.NOTO_SERIF_ETHIOPIC,
    val globalStyleOverrideJson: String? = null,
    val preprocessingConfigJson: String? = null,
    val lastExportedDocxPath: String? = null,
    val lastExportedPdfPath: String? = null,
    val errorMessage: String? = null,
    val createdAtEpochMs: Long = System.currentTimeMillis(),
    val updatedAtEpochMs: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "book_pages",
    foreignKeys = [
        ForeignKey(
            entity = BookProjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["projectId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["projectId"]),
        Index(value = ["projectId", "pageIndex"], unique = true)
    ]
)
data class BookPageEntity(
    @PrimaryKey
    val id: String,
    val projectId: String,
    val pageIndex: Int, // 0-based page index
    val status: PageProcessingStatus = PageProcessingStatus.PENDING,
    val rawImagePath: String? = null,
    val processedImagePath: String? = null,
    val binarizedImagePath: String? = null,
    val thumbnailPath: String? = null,
    val widthPx: Int = 0,
    val heightPx: Int = 0,
    val detectedSkewDeg: Float = 0f,
    val confidence: Float = 0f,
    val detectedFontFamily: AmharicFontFamily = AmharicFontFamily.NOTO_SERIF_ETHIOPIC,
    val estimatedFontSizePt: Float = 11.5f,
    val plainTextPreview: String = "",
    val layoutJson: String? = null, // Serialized PageLayoutDocument
    val warningMessage: String? = null,
    val errorMessage: String? = null,
    val updatedAtEpochMs: Long = System.currentTimeMillis()
)
