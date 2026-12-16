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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

// Holds app state as StateFlows and talks directly to the Room DAO
class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val appContext = application.applicationContext
    private val noteDao = AppDatabase.getDatabase(appContext).studyNoteDao()
    private val prefs = appContext.getSharedPreferences("lecture_notes_settings", Context.MODE_PRIVATE)

    val notes: StateFlow<List<StudyNote>> = noteDao.getAllNotes().stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    // Search and form values stay here so opening the camera doesn't wipe them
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

    // Saved settings
    private val _darkMode = MutableStateFlow(prefs.getBoolean("dark_mode", false))
    val darkMode: StateFlow<Boolean> = _darkMode.asStateFlow()

    private val _lastCleanupDate = MutableStateFlow(prefs.getString("last_cleanup_date", "") ?: "")
    val lastCleanupDate: StateFlow<String> = _lastCleanupDate.asStateFlow()

    private val _lastCleanupCount = MutableStateFlow(prefs.getInt("last_cleanup_count", 0))
    val lastCleanupCount: StateFlow<Int> = _lastCleanupCount.asStateFlow()

    // Refresh cleanup stats when CleanupWorker finishes
    private val prefsListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == "last_cleanup_date") {
            _lastCleanupDate.value = prefs.getString("last_cleanup_date", "") ?: ""
        } else if (key == "last_cleanup_count") {
            _lastCleanupCount.value = prefs.getInt("last_cleanup_count", 0)
        }
    }

    init {
        prefs.registerOnSharedPreferenceChangeListener(prefsListener)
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

    // Load the note into the form once; skip if we are returning from the camera
    fun openForm(noteId: Int) {
        if (formIsOpen && formNoteId == noteId) return
        if (_isWorking.value) return

        _isWorking.value = true
        _message.value = ""
        viewModelScope.launch {
            try {
                AppDatabase.photoMutex.withLock {
                    if (noteId == 0) {
                        _noteTitle.value = ""
                        _courseTag.value = ""
                        _transcript.value = ""
                        _photoPath.value = ""
                    } else {
                        val note = noteDao.getNoteById(noteId)
                        if (note == null) {
                            _message.value = "This note no longer exists."
                            return@withLock
                        }
                        _noteTitle.value = note.title
                        _courseTag.value = note.courseTag
                        _transcript.value = note.transcript
                        _photoPath.value = note.imageUri
                    }
                    saveDraftPath(_photoPath.value)
                    formNoteId = noteId
                    formIsOpen = true
                }
            } catch (_: Exception) {
                _message.value = "Could not open this note."
            } finally {
                _isWorking.value = false
            }
        }
    }

    suspend fun setDraftPhotoPath(newPath: String) {
        AppDatabase.photoMutex.withLock {
            saveDraftPath(newPath)
            _photoPath.value = newPath
        }
    }

    private fun saveDraftPath(path: String) {
        prefs.edit().putString("draft_photo_path", path).apply()
    }

    fun saveNote(onSaved: () -> Unit) {
        if (_isWorking.value || !formIsOpen) return
        if (_noteTitle.value.isBlank()) {
            _message.value = "Please enter a title."
            return
        }

        val format = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US)
        format.timeZone = TimeZone.getTimeZone("UTC")

        val note = StudyNote(
            id = formNoteId,
            title = _noteTitle.value.trim(),
            transcript = _transcript.value,
            courseTag = _courseTag.value.trim(),
            imageUri = _photoPath.value,
            updatedAt = format.format(Date())
        )

        _isWorking.value = true
        _message.value = ""
        viewModelScope.launch {
            try {
                AppDatabase.photoMutex.withLock {
                    if (note.id == 0) {
                        noteDao.insert(note)
                    } else {
                        noteDao.update(note)
                    }
                    saveDraftPath("")
                    formIsOpen = false
                }
                onSaved()
            } catch (_: Exception) {
                _message.value = "Could not save this note. Please try again."
            } finally {
                _isWorking.value = false
            }
        }
    }

    fun cancelForm(onCancelled: () -> Unit) {
        if (_isWorking.value) return
        _isWorking.value = true
        viewModelScope.launch {
            try {
                AppDatabase.photoMutex.withLock {
                    saveDraftPath("")
                    formIsOpen = false
                }
                onCancelled()
            } finally {
                _isWorking.value = false
            }
        }
    }

    fun loadNote(noteId: Int) {
        _selectedNote.value = null
        _message.value = ""
        viewModelScope.launch {
            try {
                val loaded = noteDao.getNoteById(noteId)
                _selectedNote.value = loaded
                if (loaded == null) {
                    _message.value = "This note no longer exists."
                }
            } catch (_: Exception) {
                _message.value = "Could not open this note."
            }
        }
    }

    fun deleteNote(noteId: Int, onDeleted: () -> Unit) {
        if (_isWorking.value) return
        _isWorking.value = true
        _message.value = ""
        viewModelScope.launch {
            try {
                AppDatabase.photoMutex.withLock {
                    val note = noteDao.getNoteById(noteId)
                    if (note != null) {
                        noteDao.delete(note)
                        deleteUnusedPhoto(note.imageUri)
                    }
                }
                _selectedNote.value = null
                onDeleted()
            } catch (_: Exception) {
                _message.value = "Could not delete this note. Please try again."
            } finally {
                _isWorking.value = false
            }
        }
    }

    // Only delete the photo file if no other note or open draft is using it
    private suspend fun deleteUnusedPhoto(path: String) {
        if (path.isEmpty()) return
        val usedPaths = noteDao.getAllPhotoPaths()
        val draftPath = prefs.getString("draft_photo_path", "")
        if (usedPaths.contains(path) || path == draftPath) return

        withContext(Dispatchers.IO) {
            val file = File(path)
            if (file.isFile) {
                file.delete()
            }
        }
    }

    fun updateDarkMode(enabled: Boolean) {
        _darkMode.value = enabled
        prefs.edit().putBoolean("dark_mode", enabled).apply()
    }

    fun runCleanupNow() {
        val request = OneTimeWorkRequest.Builder(CleanupWorker::class.java).build()
        WorkManager.getInstance(appContext).enqueueUniqueWork(
            "manual_photo_cleanup",
            ExistingWorkPolicy.KEEP,
            request
        )
    }

    fun clearMessage() {
        _message.value = ""
    }

    override fun onCleared() {
        prefs.unregisterOnSharedPreferenceChangeListener(prefsListener)
        super.onCleared()
    }
}
