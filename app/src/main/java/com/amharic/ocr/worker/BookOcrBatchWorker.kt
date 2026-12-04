package com.amharic.ocr.worker

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.amharic.ocr.AmharicOcrApp
import com.amharic.ocr.R
import kotlinx.coroutines.CancellationException

/**
 * Background CoroutineWorker that processes multi-page scanned PDF books (50–300+ pages) and
 * multi-image camera batches off the UI thread.
 *
 * - Updates both `WorkManager` progress (`setProgress`) and an Android Foreground Notification
 *   (e.g., `"Processing page 12 of 84..."`) so long book conversions survive screen lock or app switching.
 * - Cleanly supports user cancellation (`WorkManager.cancelUniqueWork`) and resumable continuation.
 */
class BookOcrBatchWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    companion object {
        const val KEY_PROJECT_ID = "project_id"
        const val KEY_CURRENT_PAGE = "current_page"
        const val KEY_TOTAL_PAGES = "total_pages"
        const val KEY_STAGE_MESSAGE = "stage_message"

        private const val NOTIFICATION_CHANNEL_ID = "amharic_book_ocr_queue"
        private const val NOTIFICATION_ID = 4201

        fun uniqueWorkName(projectId: String): String = "book_ocr_batch_$projectId"

        fun enqueue(context: Context, projectId: String) {
            val request = OneTimeWorkRequestBuilder<BookOcrBatchWorker>()
                .setInputData(workDataOf(KEY_PROJECT_ID to projectId))
                .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                .addTag(projectId)
                .build()

            WorkManager.getInstance(context).enqueueUniqueWork(
                uniqueWorkName(projectId),
                ExistingWorkPolicy.REPLACE,
                request
            )
        }

        fun cancel(context: Context, projectId: String) {
            WorkManager.getInstance(context).cancelUniqueWork(uniqueWorkName(projectId))
        }
    }

    override suspend fun doWork(): Result {
        val projectId = inputData.getString(KEY_PROJECT_ID) ?: return Result.failure()
        val app = applicationContext as? AmharicOcrApp ?: return Result.failure()
        val repository = app.repository

        ensureNotificationChannel()

        return try {
            runCatching {
                setForeground(createForegroundInfo(1, 1, "Initializing Multi-Script OCR engine..."))
            }

            repository.processPendingPagesForProject(projectId) { currentPage, totalPages, stageLabel ->
                setProgress(
                    workDataOf(
                        KEY_PROJECT_ID to projectId,
                        KEY_CURRENT_PAGE to currentPage,
                        KEY_TOTAL_PAGES to totalPages,
                        KEY_STAGE_MESSAGE to stageLabel
                    )
                )
                runCatching {
                    setForeground(createForegroundInfo(currentPage, totalPages, stageLabel))
                }
            }
            Result.success()
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Result.failure(
                workDataOf(KEY_STAGE_MESSAGE to (e.message ?: "Batch book OCR failed."))
            )
        }
    }

    private fun createForegroundInfo(current: Int, total: Int, statusText: String): ForegroundInfo {
        val cancelIntent = WorkManager.getInstance(applicationContext).createCancelPendingIntent(id)
        val notification = NotificationCompat.Builder(applicationContext, NOTIFICATION_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_sort_alphabetically)
            .setContentTitle(applicationContext.getString(R.string.app_name))
            .setContentText(statusText)
            .setSubText("Page $current of $total")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setProgress(total.coerceAtLeast(1), current.coerceIn(0, total.coerceAtLeast(1)), false)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Pause", cancelIntent)
            .build()

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            ForegroundInfo(NOTIFICATION_ID, notification)
        }
    }

    private fun ensureNotificationChannel() {
        val nm = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (nm.getNotificationChannel(NOTIFICATION_CHANNEL_ID) == null) {
            val channel = NotificationChannel(
                NOTIFICATION_CHANNEL_ID,
                applicationContext.getString(R.string.channel_ocr_progress),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = applicationContext.getString(R.string.channel_ocr_description)
            }
            nm.createNotificationChannel(channel)
        }
    }
}
