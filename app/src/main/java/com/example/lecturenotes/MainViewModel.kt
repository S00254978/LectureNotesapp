package com.example.lecturenotes

import android.app.Application
import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequest
import androidx.work.WorkManager
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

// Keep screen data in one place and talk directly to the note DAO.
class MainViewModel(application: Application) : AndroidViewModel(application) {
    // Use the application context because the ViewModel can outlive an activity.
    private val appContext = application.applicationContext
    private val database = AppDatabase.getDatabase(appContext)
    private val noteDao = database.studyNoteDao()

    // Share these settings with the cleanup worker.
    private val preferences = appContext.getSharedPreferences(
        "lecture_notes_settings",
        Context.MODE_PRIVATE
    )

    // Room updates this list when notes change.
    val notes = noteDao.getAllNotes()

    // Keep the search and form text when changing screens or rotating the phone.
    var searchText by mutableStateOf("")
    var noteTitle by mutableStateOf("")
    var courseTag by mutableStateOf("")
    var transcript by mutableStateOf("")
    var photoPath by mutableStateOf("")
        private set

    // Remember which note is being edited; 0 means a new note.
    var formNoteId by mutableStateOf(0)
        private set
    var formIsOpen by mutableStateOf(false)
        private set

    // Let screens show the selected note, progress, and errors.
    var selectedNote by mutableStateOf<StudyNote?>(null)
        private set
    var isWorking by mutableStateOf(false)
        private set
    var message by mutableStateOf("")
        private set

    // Read the saved appearance and most recent cleanup result.
    var darkMode by mutableStateOf(preferences.getBoolean("dark_mode", false))
        private set
    var lastCleanupDate by mutableStateOf(preferences.getString("last_cleanup_date", "") ?: "")
        private set
    var lastCleanupCount by mutableStateOf(preferences.getInt("last_cleanup_count", 0))
        private set

    // Update the settings screen when the worker saves a cleanup result.
    private val settingsListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == "last_cleanup_date") {
            lastCleanupDate = preferences.getString("last_cleanup_date", "") ?: ""
        }
        if (key == "last_cleanup_count") {
            lastCleanupCount = preferences.getInt("last_cleanup_count", 0)
        }
    }

    init {
        // Keep listening for as long as this ViewModel exists.
        preferences.registerOnSharedPreferenceChangeListener(settingsListener)
    }

    // Load a form once so returning from the camera does not erase its contents.
    fun openForm(noteId: Int) {
        if (formIsOpen && formNoteId == noteId) {
            return
        }
        if (isWorking) {
            return
        }

        // Show progress before starting the database work.
        isWorking = true
        message = ""
        viewModelScope.launch {
            try {
                AppDatabase.photoMutex.withLock {
                    // A new note starts with empty fields.
                    var note: StudyNote? = null
                    if (noteId != 0) {
                        note = noteDao.getNoteById(noteId)
                        if (note == null) {
                            message = "This note no longer exists."
                            return@withLock
                        }
                    }

                    // Fill the form and protect its photo from cleanup.
                    if (note == null) {
                        noteTitle = ""
                        courseTag = ""
                        transcript = ""
                        photoPath = ""
                    } else {
                        noteTitle = note.title
                        courseTag = note.courseTag
                        transcript = note.transcript
                        photoPath = note.imageUri
                    }
                    saveDraftPhotoPath(photoPath)
                    formNoteId = noteId
                    formIsOpen = true
                }
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: Exception) {
                message = "Could not open this note."
            } finally {
                isWorking = false
            }
        }
    }

    // Save the draft path while holding the same lock as the cleanup worker.
    suspend fun setDraftPhotoPath(newPhotoPath: String) {
        AppDatabase.photoMutex.withLock {
            saveDraftPhotoPath(newPhotoPath)
            photoPath = newPhotoPath
        }
    }

    // SharedPreferences changes are visible in memory before apply returns.
    private fun saveDraftPhotoPath(newPhotoPath: String) {
        val editor = preferences.edit()
        editor.putString("draft_photo_path", newPhotoPath)
        editor.apply()
    }

    // Save the form, then tell the screen when it can leave.
    fun saveNote(onSaved: () -> Unit) {
        if (isWorking || !formIsOpen) {
            return
        }
        if (noteTitle.isBlank()) {
            message = "Please enter a title."
            return
        }

        // Make one note from the current form values.
        val dateFormat = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US)
        dateFormat.timeZone = TimeZone.getTimeZone("UTC")
        val updatedAt = dateFormat.format(Date())
        val note = StudyNote(
            id = formNoteId,
            title = noteTitle.trim(),
            transcript = transcript,
            courseTag = courseTag.trim(),
            imageUri = photoPath,
            updatedAt = updatedAt
        )

        // Prevent another button press while this save is running.
        isWorking = true
        message = ""
        viewModelScope.launch {
            try {
                AppDatabase.photoMutex.withLock {
                    if (note.id == 0) {
                        noteDao.insert(note)
                    } else {
                        val existingNote = noteDao.getNoteById(note.id)
                        if (existingNote == null) {
                            throw IllegalStateException("Note does not exist")
                        }
                        noteDao.update(note)
                    }

                    // The saved database row now protects the photo.
                    saveDraftPhotoPath("")
                    formIsOpen = false
                }
                onSaved()
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: Exception) {
                message = "Could not save this note. Please try again."
            } finally {
                isWorking = false
            }
        }
    }

    // Release the draft photo when the user cancels the form.
    fun cancelForm(onCancelled: () -> Unit) {
        if (isWorking) {
            return
        }
        isWorking = true
        viewModelScope.launch {
            try {
                AppDatabase.photoMutex.withLock {
                    saveDraftPhotoPath("")
                    formIsOpen = false
                }
                onCancelled()
            } finally {
                isWorking = false
            }
        }
    }

    // Load a note for the detail screen.
    fun loadNote(noteId: Int) {
        selectedNote = null
        message = ""
        viewModelScope.launch {
            try {
                selectedNote = noteDao.getNoteById(noteId)
                if (selectedNote == null) {
                    message = "This note no longer exists."
                }
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: Exception) {
                message = "Could not open this note."
            }
        }
    }

    // Delete the note first, then delete its photo if nothing else uses it.
    fun deleteNote(noteId: Int, onDeleted: () -> Unit) {
        if (isWorking) {
            return
        }
        isWorking = true
        message = ""
        viewModelScope.launch {
            try {
                var photoDeleteFailed = false
                AppDatabase.photoMutex.withLock {
                    val note = noteDao.getNoteById(noteId)
                    if (note != null) {
                        noteDao.delete(note)
                        try {
                            deleteUnusedPhoto(note.imageUri)
                        } catch (exception: CancellationException) {
                            throw exception
                        } catch (exception: Exception) {
                            photoDeleteFailed = true
                        }
                    }
                }
                selectedNote = null
                if (photoDeleteFailed) {
                    message = "The note was deleted, but its photo could not be removed."
                }
                onDeleted()
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: Exception) {
                message = "Could not delete this note. Please try again."
            } finally {
                isWorking = false
            }
        }
    }

    // Keep photos that still belong to another note or the open form.
    private suspend fun deleteUnusedPhoto(path: String) {
        if (path.isEmpty()) {
            return
        }
        val savedPaths = noteDao.getAllPhotoPaths()
        val draftPath = preferences.getString("draft_photo_path", "")
        if (savedPaths.contains(path) || path == draftPath) {
            return
        }

        // File operations run on a background thread.
        withContext(Dispatchers.IO) {
            val photo = File(path)
            if (photo.isFile) {
                val wasDeleted = photo.delete()
                if (!wasDeleted) {
                    throw IllegalStateException("Could not delete photo")
                }
            }
        }
    }

    // Save the chosen theme for the next time the app opens.
    fun updateDarkMode(enabled: Boolean) {
        darkMode = enabled
        val editor = preferences.edit()
        editor.putBoolean("dark_mode", enabled)
        editor.apply()
    }

    // Let the settings screen request one cleanup without changing the schedule.
    fun runCleanupNow() {
        val builder = OneTimeWorkRequest.Builder(CleanupWorker::class.java)
        val request = builder.build()
        val workManager = WorkManager.getInstance(appContext)
        workManager.enqueueUniqueWork("manual_photo_cleanup", ExistingWorkPolicy.KEEP, request)
    }

    // Let a screen dismiss a message after showing it.
    fun clearMessage() {
        message = ""
    }

    override fun onCleared() {
        // Stop listening when Android no longer needs this ViewModel.
        preferences.unregisterOnSharedPreferenceChangeListener(settingsListener)
        super.onCleared()
    }
}