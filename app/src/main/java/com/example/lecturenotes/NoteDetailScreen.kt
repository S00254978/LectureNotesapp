package com.example.lecturenotes

import android.content.res.Configuration
import android.graphics.Bitmap
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun NoteDetailScreen(
    viewModel: MainViewModel,
    noteId: Int,
    onEditNote: (Int) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE

    var ttsReady by remember { mutableStateOf(false) }
    var isSpeaking by remember { mutableStateOf(false) }
    var ttsError by remember { mutableStateOf("") }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var tts by remember { mutableStateOf<TextToSpeech?>(null) }

    LaunchedEffect(noteId) {
        viewModel.loadNote(noteId)
    }

    // Set up TextToSpeech and shut it down when leaving the screen
    DisposableEffect(context) {
        val mainHandler = Handler(Looper.getMainLooper())
        lateinit var engine: TextToSpeech

        engine = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val langResult = engine.setLanguage(Locale.getDefault())
                if (langResult == TextToSpeech.LANG_MISSING_DATA || langResult == TextToSpeech.LANG_NOT_SUPPORTED) {
                    ttsError = "Text to speech language is not supported on this device."
                } else {
                    ttsReady = true
                }
            } else {
                ttsError = "Text to speech is not available on this device."
            }
        }

        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                mainHandler.post { isSpeaking = true }
            }

            override fun onDone(utteranceId: String?) {
                mainHandler.post { isSpeaking = false }
            }

            override fun onError(utteranceId: String?, errorCode: Int) {
                mainHandler.post {
                    isSpeaking = false
                    ttsError = "Could not read this note aloud."
                }
            }

            @Deprecated("Required for older Android versions")
            override fun onError(utteranceId: String?) {
                mainHandler.post {
                    isSpeaking = false
                    ttsError = "Could not read this note aloud."
                }
            }
        })

        tts = engine
        onDispose {
            engine.stop()
            engine.shutdown()
            tts = null
            ttsReady = false
            isSpeaking = false
        }
    }

    fun startReading(note: StudyNote) {
        val engine = tts
        if (engine == null || !ttsReady) {
            ttsError = "Text to speech is not ready yet."
            return
        }
        ttsError = ""
        engine.speak(getTextToRead(note), TextToSpeech.QUEUE_FLUSH, Bundle(), "note_tts")
        isSpeaking = true
    }

    fun stopReading() {
        tts?.stop()
        isSpeaking = false
    }

    val note by viewModel.selectedNote.collectAsState()
    val isWorking by viewModel.isWorking.collectAsState()
    val viewModelMessage by viewModel.message.collectAsState()

    val currentNote = note
    if (showDeleteDialog && currentNote != null) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text("Delete Note") },
            text = { Text("Are you sure you want to delete this note and its photo?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteDialog = false
                        stopReading()
                        viewModel.deleteNote(currentNote.id, onDeleted = onBack)
                    }
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Note Detail") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { innerPadding ->
        if (currentNote == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(16.dp),
                contentAlignment = Alignment.Center
            ) {
                if (viewModelMessage.isNotEmpty()) {
                    Text(viewModelMessage, color = MaterialTheme.colorScheme.error)
                } else {
                    CircularProgressIndicator()
                }
            }
        } else {
            if (isLandscape) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        NoteHeader(currentNote)
                        NotePhoto(currentNote.imageUri)
                    }

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        TranscriptBox(currentNote.transcript)
                        DetailButtons(
                            isSpeaking = isSpeaking,
                            isWorking = isWorking,
                            ttsError = ttsError,
                            viewModelMessage = viewModelMessage,
                            onRead = { startReading(currentNote) },
                            onStop = { stopReading() },
                            onEdit = {
                                stopReading()
                                onEditNote(currentNote.id)
                            },
                            onDelete = { showDeleteDialog = true }
                        )
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    NoteHeader(currentNote)
                    NotePhoto(currentNote.imageUri)
                    TranscriptBox(currentNote.transcript)
                    DetailButtons(
                        isSpeaking = isSpeaking,
                        isWorking = isWorking,
                        ttsError = ttsError,
                        viewModelMessage = viewModelMessage,
                        onRead = { startReading(currentNote) },
                        onStop = { stopReading() },
                        onEdit = {
                            stopReading()
                            onEditNote(currentNote.id)
                        },
                        onDelete = { showDeleteDialog = true }
                    )
                }
            }
        }
    }
}

@Composable
private fun NoteHeader(note: StudyNote) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(note.title, style = MaterialTheme.typography.headlineSmall)
        if (note.courseTag.isNotBlank()) {
            Text(
                text = note.courseTag,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary
            )
        }
        Text(
            text = "Updated ${note.updatedAt.take(10)}",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun NotePhoto(photoPath: String) {
    if (photoPath.isEmpty()) return

    val bmp by produceState<Bitmap?>(initialValue = null, key1 = photoPath) {
        value = withContext(Dispatchers.IO) { loadPhoto(photoPath, 1280) }
    }

    val image = bmp
    if (image != null) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Image(
                bitmap = image.asImageBitmap(),
                contentDescription = "Photo for note",
                modifier = Modifier
                    .fillMaxWidth()
                    .height(220.dp)
                    .padding(10.dp),
                contentScale = ContentScale.Crop
            )
        }
    }
}

@Composable
private fun TranscriptBox(transcript: String) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        OutlinedCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            val text = transcript.ifBlank { "No transcript saved for this note." }
            Text(
                text = text,
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.padding(14.dp)
            )
        }
    }
}

@Composable
private fun DetailButtons(
    isSpeaking: Boolean,
    isWorking: Boolean,
    ttsError: String,
    viewModelMessage: String,
    onRead: () -> Unit,
    onStop: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (ttsError.isNotEmpty()) {
            Text(ttsError, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }
        if (viewModelMessage.isNotEmpty()) {
            Text(viewModelMessage, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            FilledTonalButton(
                onClick = onRead,
                modifier = Modifier.weight(1f),
                enabled = !isSpeaking
            ) {
                Icon(Icons.Default.PlayArrow, contentDescription = null)
                Text("Read Aloud", modifier = Modifier.padding(start = 6.dp))
            }

            OutlinedButton(
                onClick = onStop,
                modifier = Modifier.weight(1f),
                enabled = isSpeaking
            ) {
                Icon(Icons.Default.Stop, contentDescription = null)
                Text("Stop", modifier = Modifier.padding(start = 6.dp))
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Button(
                onClick = onEdit,
                modifier = Modifier.weight(1f),
                enabled = !isWorking
            ) {
                Icon(Icons.Default.Edit, contentDescription = null)
                Text("Edit Note", modifier = Modifier.padding(start = 6.dp))
            }

            OutlinedButton(
                onClick = onDelete,
                modifier = Modifier.weight(1f),
                enabled = !isWorking,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
            ) {
                Icon(Icons.Default.Delete, contentDescription = null)
                Text("Delete", modifier = Modifier.padding(start = 6.dp))
            }
        }
    }
}

private fun getTextToRead(note: StudyNote): String {
    if (note.transcript.isBlank()) return note.title
    return "${note.title}. ${note.transcript}"
}
