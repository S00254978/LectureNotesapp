package com.example.lecturenotes

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequest
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

// Background worker that deletes old unused photos from filesDir/photos
class CleanupWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        return try {
            withContext(Dispatchers.IO) {
                cleanPhotos()
            }
            Result.success()
        } catch (_: Exception) {
            Result.retry()
        }
    }

    private suspend fun cleanPhotos() {
        AppDatabase.photoMutex.withLock {
            val dao = AppDatabase.getDatabase(applicationContext).studyNoteDao()
            val usedPaths = dao.getAllPhotoPaths()

            val prefs = applicationContext.getSharedPreferences(
                "lecture_notes_settings",
                Context.MODE_PRIVATE
            )
            val draftPath = prefs.getString("draft_photo_path", "")

            // Only delete files older than 5 minutes
            val cutoff = System.currentTimeMillis() - TimeUnit.MINUTES.toMillis(5)
            val photoDir = File(applicationContext.filesDir, "photos")
            var deletedCount = 0

            if (photoDir.exists()) {
                val files = photoDir.listFiles()
                if (files != null) {
                    for (file in files) {
                        val path = file.absolutePath
                        val isUsed = usedPaths.contains(path) || path == draftPath
                        val isOld = file.lastModified() in 1 until cutoff

                        if (file.isFile && isOld && !isUsed) {
                            if (file.delete()) {
                                deletedCount++
                            }
                        }
                    }
                }
            }

            // Save cleanup stats for the settings screen
            val nowText = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date())
            prefs.edit()
                .putString("last_cleanup_date", nowText)
                .putInt("last_cleanup_count", deletedCount)
                .commit()
        }
    }

    companion object {
        // Schedule automatic cleanup once every 24 hours when battery is not low
        fun scheduleCleanup(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiresBatteryNotLow(true)
                .build()

            val request = PeriodicWorkRequest.Builder(
                CleanupWorker::class.java,
                24,
                TimeUnit.HOURS
            )
                .setConstraints(constraints)
                .build()

            WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
                "photo_cleanup",
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }
    }
}
