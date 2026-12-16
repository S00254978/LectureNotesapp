package com.example.lecturenotes

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequest
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.io.File
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

// WorkManager creates this worker when it is time to clean up old photos.
class CleanupWorker(
    context: Context,
    workerParameters: WorkerParameters
) : CoroutineWorker(context, workerParameters) {

    // Run file work away from the main thread and retry if something fails.
    override suspend fun doWork(): Result {
        try {
            return withContext(Dispatchers.IO) {
                cleanPhotos()
            }
        } catch (exception: CancellationException) {
            // Let WorkManager stop the worker when it needs to.
            throw exception
        } catch (exception: Exception) {
            // A later attempt can handle temporary database or file errors.
            return Result.retry()
        }
    }

    // Keep saved and draft photo paths unchanged while files are checked.
    private suspend fun cleanPhotos(): Result {
        return AppDatabase.photoMutex.withLock {
            // Find every photo path that belongs to a saved note.
            val database = AppDatabase.getDatabase(applicationContext)
            val noteDao = database.studyNoteDao()
            val savedPhotoPaths = noteDao.getAllPhotoPaths()

            // The ViewModel will store the current unsaved photo path here.
            val preferences = applicationContext.getSharedPreferences(
                "lecture_notes_settings",
                Context.MODE_PRIVATE
            )
            val draftPhotoPath = preferences.getString("draft_photo_path", "")

            // Only photos older than five minutes can be deleted.
            val currentTime = System.currentTimeMillis()
            val fiveMinutes = TimeUnit.MINUTES.toMillis(5)
            val oldestAllowedTime = currentTime - fiveMinutes
            val photoDirectory = File(applicationContext.filesDir, "photos")
            var deletedCount = 0

            // A missing directory simply means there are no photos to clean.
            if (photoDirectory.exists()) {
                val photos = photoDirectory.listFiles()
                if (photos == null) {
                    throw IOException("Could not read the photos directory")
                }

                // Check each file against both saved notes and the unsaved draft.
                for (photo in photos) {
                    val photoPath = photo.absolutePath
                    val modifiedTime = photo.lastModified()
                    val isSavedPhoto = savedPhotoPaths.contains(photoPath)
                    val isDraftPhoto = photoPath == draftPhotoPath

                    if (photo.isFile && modifiedTime > 0 && modifiedTime < oldestAllowedTime) {
                        if (!isSavedPhoto && !isDraftPhoto) {
                            val wasDeleted = photo.delete()
                            if (!wasDeleted) {
                                throw IOException("Could not delete an unused photo")
                            }
                            deletedCount = deletedCount + 1
                        }
                    }
                }
            }

            // Save the time and number of deleted files for the settings screen.
            val dateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
            val cleanupDate = dateFormat.format(Date())
            val editor = preferences.edit()
            editor.putString("last_cleanup_date", cleanupDate)
            editor.putInt("last_cleanup_count", deletedCount)
            val wasSaved = editor.commit()
            if (!wasSaved) {
                throw IOException("Could not save the cleanup result")
            }

            // WorkManager can now mark this run as complete.
            Result.success()
        }
    }

    companion object {
        // The activity will call this once to keep periodic cleanup scheduled.
        fun scheduleCleanup(context: Context) {
            // Let Android wait until the battery is not low.
            val constraintsBuilder = Constraints.Builder()
            constraintsBuilder.setRequiresBatteryNotLow(true)
            val constraints = constraintsBuilder.build()

            // Ask WorkManager to run the worker roughly every 24 hours.
            val requestBuilder = PeriodicWorkRequest.Builder(
                CleanupWorker::class.java,
                24,
                TimeUnit.HOURS
            )
            requestBuilder.setConstraints(constraints)
            val request = requestBuilder.build()

            // Keep the existing schedule if one has already been created.
            val workManager = WorkManager.getInstance(context.applicationContext)
            workManager.enqueueUniquePeriodicWork(
                "photo_cleanup",
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }
    }
}