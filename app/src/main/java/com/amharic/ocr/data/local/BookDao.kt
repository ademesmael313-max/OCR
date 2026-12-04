package com.amharic.ocr.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.TypeConverter
import androidx.room.Update
import com.amharic.ocr.model.AmharicFontFamily
import com.amharic.ocr.model.PageProcessingStatus
import com.amharic.ocr.model.ProjectStatus
import com.amharic.ocr.model.SourceType
import kotlinx.coroutines.flow.Flow

class RoomConverters {
    @TypeConverter
    fun fromSourceType(value: SourceType): String = value.name

    @TypeConverter
    fun toSourceType(value: String): SourceType = SourceType.valueOf(value)

    @TypeConverter
    fun fromProjectStatus(value: ProjectStatus): String = value.name

    @TypeConverter
    fun toProjectStatus(value: String): ProjectStatus = ProjectStatus.valueOf(value)

    @TypeConverter
    fun fromPageStatus(value: PageProcessingStatus): String = value.name

    @TypeConverter
    fun toPageStatus(value: String): PageProcessingStatus = PageProcessingStatus.valueOf(value)

    @TypeConverter
    fun fromFontFamily(value: AmharicFontFamily): String = value.name

    @TypeConverter
    fun toFontFamily(value: String): AmharicFontFamily =
        runCatching { AmharicFontFamily.valueOf(value) }.getOrDefault(AmharicFontFamily.NOTO_SERIF_ETHIOPIC)
}

@Dao
interface BookProjectDao {
    @Query("SELECT * FROM book_projects ORDER BY updatedAtEpochMs DESC")
    fun observeAllProjects(): Flow<List<BookProjectEntity>>

    @Query("SELECT * FROM book_projects WHERE id = :projectId LIMIT 1")
    fun observeProject(projectId: String): Flow<BookProjectEntity?>

    @Query("SELECT * FROM book_projects WHERE id = :projectId LIMIT 1")
    suspend fun getProject(projectId: String): BookProjectEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProject(project: BookProjectEntity)

    @Update
    suspend fun updateProject(project: BookProjectEntity)

    @Query(
        """
        UPDATE book_projects
        SET status = :status,
            processedPages = :processedPages,
            errorMessage = :errorMessage,
            updatedAtEpochMs = :updatedAt
        WHERE id = :projectId
        """
    )
    suspend fun updateProgress(
        projectId: String,
        status: ProjectStatus,
        processedPages: Int,
        errorMessage: String? = null,
        updatedAt: Long = System.currentTimeMillis()
    )

    @Query("DELETE FROM book_projects WHERE id = :projectId")
    suspend fun deleteProject(projectId: String)
}

@Dao
interface BookPageDao {
    @Query("SELECT * FROM book_pages WHERE projectId = :projectId ORDER BY pageIndex ASC")
    fun observePagesForProject(projectId: String): Flow<List<BookPageEntity>>

    @Query("SELECT * FROM book_pages WHERE projectId = :projectId ORDER BY pageIndex ASC")
    suspend fun getPagesForProject(projectId: String): List<BookPageEntity>

    @Query("SELECT * FROM book_pages WHERE id = :pageId LIMIT 1")
    suspend fun getPageById(pageId: String): BookPageEntity?

    @Query("SELECT * FROM book_pages WHERE projectId = :projectId AND pageIndex = :pageIndex LIMIT 1")
    suspend fun getPageByIndex(projectId: String, pageIndex: Int): BookPageEntity?

    @Query(
        """
        SELECT COUNT(*) FROM book_pages
        WHERE projectId = :projectId
          AND (status = 'COMPLETED' OR status = 'EDITED')
        """
    )
    suspend fun countCompletedPages(projectId: String): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPages(pages: List<BookPageEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPage(page: BookPageEntity)

    @Update
    suspend fun updatePage(page: BookPageEntity)
}
