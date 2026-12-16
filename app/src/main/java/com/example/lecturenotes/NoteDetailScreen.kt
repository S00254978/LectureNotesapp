package com.example.lecturenotes

import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapFactory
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
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material3.ExperimentalMaterial3Api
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

// Show one saved note, its photo, read-aloud controls, edit, and confirmed delete.
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NoteDetailScreen(
    viewModel: MainViewModel,
    noteId: Int,
    onEditNote: (Int) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

    // Keep speech playback and delete confirmation state on this screen.
    var ttsReady by remember { mutableStateOf(false) }
    var isSpeaking by remember { mutableStateOf(false) }
    var ttsError by remember { mutableStateOf("") }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var textToSpeech by remember { mutableStateOf<TextToSpeech?>(null) }

    // Load or refresh the note whenever this screen opens or returns from editing.
    LaunchedEffect(noteId) {
        viewModel.loadNote(noteId)
    }

    // Create TextToSpeech when entering and shut it down when leaving this screen.
    DisposableEffect(context) {
        val mainHandler = Handler(Looper.getMainLooper())
        lateinit var engine: TextToSpeech

        engine = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val result = engine.setLanguage(Locale.getDefault())
                val isMissing = result == TextToSpeech.LANG_MISSING_DATA
                val isUnsupported = result == TextToSpeech.LANG_NOT_SUPPORTED
                if (isMissing || isUnsupported) {
                    ttsError = "Text to speech language is not supported on this device."
                } else {
                    ttsReady = true
                }
            } else {
                ttsError = "Text to speech is not available on this device."
            }
        }

        // Update speaking state on the main thread when speech starts, finishes, or fails.
        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                mainHandler.post {
                    isSpeaking = true
                }
            }

            override fun onDone(utteranceId: String?) {
                mainHandler.post {
                    isSpeaking = false
                }
            }

            override fun onError(utteranceId: String?, errorCode: Int) {
                mainHandler.post {
                    isSpeaking = false
                    ttsError = "Could not read this note aloud."
                }
            }

            @Deprecated("Required for older Android API levels")
            override fun onError(utteranceId: String?) {
                mainHandler.post {
                    isSpeaking = false
                    ttsError = "Could not read this note aloud."
                }
            }
        })

        textToSpeech = engine

        onDispose {
            engine.stop()
            engine.shutdown()
            textToSpeech = null
            ttsReady = false
            isSpeaking = false
        }
    }

    // Start reading the title and transcript out loud.
    fun startReadingAloud(note: StudyNote) {
        val engine = textToSpeech
        if (engine == null || !ttsReady) {
            ttsError = "Text to speech is not ready yet."
            return
        }
        ttsError = ""
        val spokenText = buildSpokenText(note)
        val params = Bundle()
        engine.speak(spokenText, TextToSpeech.QUEUE_FLUSH, params, "lecture_note_tts")
        isSpeaking = true
    }

    // Stop reading immediately.
    fun stopReadingAloud() {
        val engine = textToSpeech
        if (engine != null) {
            engine.stop()
        }
        isSpeaking = false
    }

    val note = viewModel.selectedNote

    // Ask the user before deleting the note and its photo file.
    if (showDeleteDialog && note != null) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text("Delete Note") },
            text = { Text("Are you sure you want to delete this note and its photo?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteDialog = false
                        stopReadingAloud()
                        viewModel.deleteNote(noteId = note.id, onDeleted = onBack)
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
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        if (note == null) {
            // Show either the error message (if missing) or a loading indicator.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(16.dp),
                contentAlignment = Alignment.Center
            ) {
                if (viewModel.message.isNotEmpty()) {
                    Text(
                        text = viewModel.message,
                        color = MaterialTheme.colorScheme.error
                    )
                } else {
                    CircularProgressIndicator()
                }
            }
        } else if (isLandscape) {
            // Use a side-by-side Row in landscape so photo/heading and transcript fit cleanly.
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                val leftScrollState = rememberScrollState()
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(leftScrollState),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    NoteHeaderSection(note = note)
                    NotePhotoCard(photoPath = note.imageUri)
                }

                val rightScrollState = rememberScrollState()
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rightScrollState),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    NoteTranscriptCard(transcript = note.transcript)
                    DetailActionsSection(
                        isSpeaking = isSpeaking,
                        isWorking = viewModel.isWorking,
                        ttsError = ttsError,
                        viewModelMessage = viewModel.message,
                        onReadAloud = { startReadingAloud(note) },
                        onStopReading = { stopReadingAloud() },
                        onEdit = {
                            stopReadingAloud()
                            onEditNote(note.id)
                        },
                        onDelete = { showDeleteDialog = true }
                    )
                }
            }
        } else {
            // Use a scrollable Column in portrait, matching the wireframe's top-to-bottom layout.
            val scrollState = rememberScrollState()
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .verticalScroll(scrollState)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                NoteHeaderSection(note = note)
                NotePhotoCard(photoPath = note.imageUri)
                NoteTranscriptCard(transcript = note.transcript)
                DetailActionsSection(
                    isSpeaking = isSpeaking,
                    isWorking = viewModel.isWorking,
                    ttsError = ttsError,
                    viewModelMessage = viewModel.message,
                    onReadAloud = { startReadingAloud(note) },
                    onStopReading = { stopReadingAloud() },
                    onEdit = {
                        stopReadingAloud()
                        onEditNote(note.id)
                    },
                    onDelete = { showDeleteDialog = true }
                )
            }
        }
    }
}

// Display the note's heading, course tag, and last updated date.
@Composable
private fun NoteHeaderSection(note: StudyNote) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = note.title,
            style = MaterialTheme.typography.headlineSmall
        )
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

// Show the note's saved photo if one exists.
@Composable
private fun NotePhotoCard(photoPath: String) {
    if (photoPath.isEmpty()) {
        return
    }

    val bitmap by produceState<Bitmap?>(initialValue = null, key1 = photoPath) {
        value = null
        value = withContext(Dispatchers.IO) {
            loadDetailBitmap(photoPath)
        }
    }

    val loadedBitmap = bitmap
    if (loadedBitmap != null) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant
            )
        ) {
            val image = loadedBitmap.asImageBitmap()
            Image(
                bitmap = image,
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

// Show the transcript inside a white box inside a shaded panel, matching the wireframe.
@Composable
private fun NoteTranscriptCard(transcript: String) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant
        )
    ) {
        OutlinedCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            colors = CardDefaults.outlinedCardColors(
                containerColor = MaterialTheme.colorScheme.surface
            ),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            val displayTranscript = if (transcript.isBlank()) {
                "No transcript saved for this note."
            } else {
                transcript
            }
            Text(
                text = displayTranscript,
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.padding(14.dp)
            )
        }
    }
}

// Show Read Aloud / Stop, Edit Note, and Delete buttons plus any errors.
@Composable
private fun DetailActionsSection(
    isSpeaking: Boolean,
    isWorking: Boolean,
    ttsError: String,
    viewModelMessage: String,
    onReadAloud: () -> Unit,
    onStopReading: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (ttsError.isNotEmpty()) {
            Text(
                text = ttsError,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall
            )
        }

        if (viewModelMessage.isNotEmpty()) {
            Text(
                text = viewModelMessage,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall
            )
        }

        // Read Aloud and Stop buttons for TextToSpeech.
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            FilledTonalButton(
                onClick = onReadAloud,
                modifier = Modifier.weight(1f),
                enabled = !isSpeaking
            ) {
                Icon(
                    imageVector = Icons.Default.PlayArrow,
                    contentDescription = null
                )
                Text(
                    text = "Read Aloud",
                    modifier = Modifier.padding(start = 6.dp)
                )
            }

            OutlinedButton(
                onClick = onStopReading,
                modifier = Modifier.weight(1f),
                enabled = isSpeaking
            ) {
                Icon(
                    imageVector = Icons.Default.Stop,
                    contentDescription = null
                )
                Text(
                    text = "Stop",
                    modifier = Modifier.padding(start = 6.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(2.dp))

        // Edit Note and Delete buttons at the bottom.
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Button(
                onClick = onEdit,
                modifier = Modifier.weight(1f),
                enabled = !isWorking
            ) {
                Icon(
                    imageVector = Icons.Default.Edit,
                    contentDescription = null
                )
                Text(
                    text = "Edit Note",
                    modifier = Modifier.padding(start = 6.dp)
                )
            }

            OutlinedButton(
                onClick = onDelete,
                modifier = Modifier.weight(1f),
                enabled = !isWorking,
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = MaterialTheme.colorScheme.error
                )
            ) {
                Icon(
                    imageVector = Icons.Default.Delete,
                    contentDescription = null
                )
                Text(
                    text = "Delete",
                    modifier = Modifier.padding(start = 6.dp)
                )
            }
        }
    }
}

// Combine the title and transcript into one spoken string.
private fun buildSpokenText(note: StudyNote): String {
    if (note.transcript.isBlank()) {
        return note.title
    }
    return "${note.title}. ${note.transcript}"
}

// Decode a scaled-down photo so large camera images fit safely in memory.
private fun loadDetailBitmap(photoPath: String): Bitmap? {
    val options = BitmapFactory.Options()
    options.inJustDecodeBounds = true
    BitmapFactory.decodeFile(photoPath, options)

    if (options.outWidth <= 0 || options.outHeight <= 0) {
        return null
    }

    var sampleSize = 1
    while (options.outWidth / sampleSize > 1280 || options.outHeight / sampleSize > 1280) {
        sampleSize = sampleSize * 2
    }
    options.inSampleSize = sampleSize
    options.inJustDecodeBounds = false
    return BitmapFactory.decodeFile(photoPath, options)
}
