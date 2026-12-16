package com.example.lecturenotes

import android.app.Application
import android.content.Context
import android.content.SharedPreferences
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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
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
    val notes: StateFlow<List<StudyNote>> = noteDao.getAllNotes().stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyList()
    )

    // Keep the search and form text when changing screens or rotating the phone.
    private val _searchText = MutableStateFlow("")
    val searchText: StateFlow<String> = _searchText.asStateFlow()

    private val _noteTitle = MutableStateFlow("")
    val noteTitle: StateFlow<String> = _noteTitle.asStateFlow()

    private val _courseTag = MutableStateFlow("")
    val courseTag: StateFlow<String> = _courseTag.asStateFlow()

    private val _transcript = MutableStateFlow("")
    val transcript: StateFlow<String> = _transcript.asStateFlow()

    private val _photoPath = MutableStateFlow("")
    val photoPath: StateFlow<String> = _photoPath.asStateFlow()

    private var formNoteId = 0
    private var formIsOpen = false

    private val _selectedNote = MutableStateFlow<StudyNote?>(null)
    val selectedNote: StateFlow<StudyNote?> = _selectedNote.asStateFlow()

    private val _isWorking = MutableStateFlow(false)
    val isWorking: StateFlow<Boolean> = _isWorking.asStateFlow()

    private val _message = MutableStateFlow("")
    val message: StateFlow<String> = _message.asStateFlow()

    private val _darkMode = MutableStateFlow(preferences.getBoolean("dark_mode", false))
    val darkMode: StateFlow<Boolean> = _darkMode.asStateFlow()

    private val _lastCleanupDate =
        MutableStateFlow(preferences.getString("last_cleanup_date", "") ?: "")
    val lastCleanupDate: StateFlow<String> = _lastCleanupDate.asStateFlow()

    private val _lastCleanupCount = MutableStateFlow(preferences.getInt("last_cleanup_count", 0))
    val lastCleanupCount: StateFlow<Int> = _lastCleanupCount.asStateFlow()

    // Update the settings screen when the worker saves a cleanup result.
    private val settingsListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == "last_cleanup_date") {
            _lastCleanupDate.value = preferences.getString("last_cleanup_date", "") ?: ""
        }
        if (key == "last_cleanup_count") {
            _lastCleanupCount.value = preferences.getInt("last_cleanup_count", 0)
        }
    }

    init {
        // Keep listening for as long as this ViewModel exists.
        preferences.registerOnSharedPreferenceChangeListener(settingsListener)
    }

    fun updateSearchText(text: String) {
        _searchText.value = text
    }

    fun updateNoteTitle(title: String) {
        _noteTitle.value = title
    }

    fun updateCourseTag(course: String) {
        _courseTag.value = course
    }

    fun updateTranscript(text: String) {
        _transcript.value = text
    }

    fun appendTranscript(newText: String) {
        val clean = newText.trim()
        if (clean.isEmpty()) return
        val current = _transcript.value
        _transcript.value = if (current.isBlank()) clean else "$current\n$clean"
    }

    // Load a form once so returning from the camera does not erase its contents.
    fun openForm(noteId: Int) {
        if (formIsOpen && formNoteId == noteId) return
        runTask("Could not open this note.") {
            AppDatabase.photoMutex.withLock {
                val note = if (noteId == 0) null else noteDao.getNoteById(noteId)
                if (noteId != 0 && note == null) {
                    _message.value = "This note no longer exists."
                    return@withLock
                }

                _noteTitle.value = note?.title.orEmpty()
                _courseTag.value = note?.courseTag.orEmpty()
                _transcript.value = note?.transcript.orEmpty()
                _photoPath.value = note?.imageUri.orEmpty()
                saveDraftPhotoPath(_photoPath.value)
                formNoteId = noteId
                formIsOpen = true
            }
        }
    }

    // Save the draft path while holding the same lock as the cleanup worker.
    suspend fun setDraftPhotoPath(newPhotoPath: String) {
        AppDatabase.photoMutex.withLock {
            saveDraftPhotoPath(newPhotoPath)
            _photoPath.value = newPhotoPath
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
        if (!formIsOpen) return
        if (_noteTitle.value.isBlank()) {
            _message.value = "Please enter a title."
            return
        }

        // Make one note from the current form values.
        val dateFormat = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US)
        dateFormat.timeZone = TimeZone.getTimeZone("UTC")
        val updatedAt = dateFormat.format(Date())
        val note = StudyNote(
            id = formNoteId,
            title = _noteTitle.value.trim(),
            transcript = _transcript.value,
            courseTag = _courseTag.value.trim(),
            imageUri = _photoPath.value,
            updatedAt = updatedAt
        )

        runTask("Could not save this note. Please try again.") {
            AppDatabase.photoMutex.withLock {
                if (note.id == 0) {
                    noteDao.insert(note)
                } else {
                    checkNotNull(noteDao.getNoteById(note.id)) { "Note does not exist" }
                    noteDao.update(note)
                }
                saveDraftPhotoPath("")
                formIsOpen = false
            }
            onSaved()
        }
    }

    // Release the draft photo when the user cancels the form.
    fun cancelForm(onCancelled: () -> Unit) {
        runTask("Could not cancel this note.") {
            AppDatabase.photoMutex.withLock {
                saveDraftPhotoPath("")
                formIsOpen = false
            }
            onCancelled()
        }
    }

    // Load a note for the detail screen.
    fun loadNote(noteId: Int) {
        _selectedNote.value = null
        _message.value = ""
        viewModelScope.launch {
            try {
                _selectedNote.value = noteDao.getNoteById(noteId)
                if (_selectedNote.value == null) {
                    _message.value = "This note no longer exists."
                }
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: Exception) {
                _message.value = "Could not open this note."
            }
        }
    }

    // Delete the note first, then delete its photo if nothing else uses it.
    fun deleteNote(noteId: Int, onDeleted: () -> Unit) {
        runTask("Could not delete this note. Please try again.") {
            AppDatabase.photoMutex.withLock {
                noteDao.getNoteById(noteId)?.let { note ->
                    noteDao.delete(note)
                    try {
                        deleteUnusedPhoto(note.imageUri)
                    } catch (exception: CancellationException) {
                        throw exception
                    } catch (_: Exception) {
                        _message.value = "The note was deleted, but its photo could not be removed."
                    }
                }
            }
            _selectedNote.value = null
            onDeleted()
        }
    }

    private fun runTask(errorMessage: String, task: suspend () -> Unit) {
        if (_isWorking.value) return
        _isWorking.value = true
        _message.value = ""
        viewModelScope.launch {
            try {
                task()
            } catch (exception: CancellationException) {
                throw exception
            } catch (_: Exception) {
                _message.value = errorMessage
            } finally {
                _isWorking.value = false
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
        _darkMode.value = enabled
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
        _message.value = ""
    }

    override fun onCleared() {
        // Stop listening when Android no longer needs this ViewModel.
        preferences.unregisterOnSharedPreferenceChangeListener(settingsListener)
        super.onCleared()
    }
}