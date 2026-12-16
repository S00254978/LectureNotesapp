package com.example.lecturenotes

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.sqrt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun AddEditNoteScreen(
    viewModel: MainViewModel,
    noteId: Int,
    onOpenCamera: () -> Unit,
    onDone: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val noteTitle by viewModel.noteTitle.collectAsState()
    val courseTag by viewModel.courseTag.collectAsState()
    val transcript by viewModel.transcript.collectAsState()
    val photoPath by viewModel.photoPath.collectAsState()
    val isWorking by viewModel.isWorking.collectAsState()
    val viewModelMessage by viewModel.message.collectAsState()

    var isRecording by remember { mutableStateOf(false) }
    var elapsedSeconds by remember { mutableIntStateOf(0) }
    var speechError by remember { mutableStateOf("") }
    var recognizer by remember { mutableStateOf<SpeechRecognizer?>(null) }

    LaunchedEffect(noteId) {
        viewModel.openForm(noteId)
    }

    BackHandler {
        viewModel.cancelForm(onCancelled = onDone)
    }

    LaunchedEffect(isRecording) {
        if (isRecording) {
            elapsedSeconds = 0
            while (isRecording) {
                delay(1000L)
                elapsedSeconds++
            }
        } else {
            elapsedSeconds = 0
        }
    }

    // Detect shakes while recording so the user can mark important moments
    DisposableEffect(isRecording) {
        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val accelerometer = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

        if (!isRecording || accelerometer == null) {
            onDispose { }
        } else {
            var lastShake = 0L
            val listener = object : SensorEventListener {
                override fun onSensorChanged(event: SensorEvent) {
                    val x = event.values[0].toDouble()
                    val y = event.values[1].toDouble()
                    val z = event.values[2].toDouble()
                    val strength = sqrt(x * x + y * y + z * z)
                    val now = System.currentTimeMillis()

                    // Wait 2 seconds between shakes so one shake only adds one tag
                    if (strength > 20.0 && now - lastShake >= 2000L) {
                        lastShake = now
                        val timeText = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
                        viewModel.appendTranscript("[IMPORTANT - $timeText]")
                        Toast.makeText(context, "Marked important!", Toast.LENGTH_SHORT).show()
                    }
                }

                override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) {}
            }

            sensorManager.registerListener(listener, accelerometer, SensorManager.SENSOR_DELAY_NORMAL)
            onDispose {
                sensorManager.unregisterListener(listener)
            }
        }
    }

    // Free SpeechRecognizer when leaving this screen
    DisposableEffect(Unit) {
        onDispose {
            recognizer?.destroy()
            recognizer = null
        }
    }

    fun startSpeech() {
        speechError = ""
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            speechError = "Speech recognition is not available on this device."
            return
        }

        val activeRecognizer = recognizer ?: SpeechRecognizer.createSpeechRecognizer(context).also {
            recognizer = it
        }

        activeRecognizer.setRecognitionListener(
            makeSpeechListener(
                onResultText = { spoken ->
                    viewModel.appendTranscript(spoken)
                    isRecording = false
                },
                onErrorText = { err ->
                    speechError = err
                    isRecording = false
                }
            )
        )

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())

        try {
            isRecording = true
            activeRecognizer.startListening(intent)
        } catch (_: Exception) {
            isRecording = false
            speechError = "Could not start speech recognition."
        }
    }

    val micLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            startSpeech()
        } else {
            speechError = "Microphone permission is needed to record speech."
        }
    }

    fun onRecordClick() {
        if (isRecording) {
            recognizer?.stopListening()
            isRecording = false
            return
        }

        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        if (granted) {
            startSpeech()
        } else {
            micLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    val screenTitle = if (noteId == 0) "Add Note" else "Edit Note"
    val saveLabel = if (noteId == 0) "Save New Note" else "Save Changes"

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(screenTitle) },
                navigationIcon = {
                    IconButton(
                        onClick = { viewModel.cancelForm(onCancelled = onDone) },
                        enabled = !isWorking
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Cancel")
                    }
                },
                actions = {
                    TextButton(
                        onClick = { viewModel.cancelForm(onCancelled = onDone) },
                        enabled = !isWorking
                    ) {
                        Text("Cancel")
                    }
                }
            )
        }
    ) { innerPadding ->
        val fieldColors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surface,
            unfocusedContainerColor = MaterialTheme.colorScheme.surface
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            RecordRow(
                isRecording = isRecording,
                elapsedSeconds = elapsedSeconds,
                speechError = speechError,
                onRecordClick = { onRecordClick() }
            )

            if (viewModelMessage.isNotEmpty()) {
                Text(viewModelMessage, color = MaterialTheme.colorScheme.error)
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedTextField(
                        value = noteTitle,
                        onValueChange = { viewModel.updateNoteTitle(it) },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Title") },
                        singleLine = true,
                        colors = fieldColors
                    )

                    OutlinedTextField(
                        value = courseTag,
                        onValueChange = { viewModel.updateCourseTag(it) },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Course") },
                        singleLine = true,
                        colors = fieldColors
                    )

                    OutlinedTextField(
                        value = transcript,
                        onValueChange = { viewModel.updateTranscript(it) },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Transcript") },
                        minLines = 7,
                        colors = fieldColors
                    )

                    PhotoPicker(
                        photoPath = photoPath,
                        onTakePhoto = onOpenCamera,
                        onRemovePhoto = {
                            scope.launch { viewModel.setDraftPhotoPath("") }
                        }
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = { viewModel.cancelForm(onCancelled = onDone) },
                    modifier = Modifier.weight(1f),
                    enabled = !isWorking
                ) {
                    Text("Cancel")
                }

                Button(
                    onClick = { viewModel.saveNote(onSaved = onDone) },
                    modifier = Modifier.weight(1f),
                    enabled = !isWorking
                ) {
                    Text(saveLabel)
                }
            }
        }
    }
}

@Composable
private fun RecordRow(
    isRecording: Boolean,
    elapsedSeconds: Int,
    speechError: String,
    onRecordClick: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            val btnLabel = if (isRecording) "Stop" else "Record"
            val btnIcon = if (isRecording) Icons.Default.Stop else Icons.Default.Mic

            FilledTonalButton(onClick = onRecordClick) {
                Icon(btnIcon, contentDescription = null)
                Text(btnLabel, modifier = Modifier.padding(start = 6.dp))
            }

            val timerText = formatTimer(elapsedSeconds)
            val statusText = if (isRecording) {
                "Recording • $timerText"
            } else {
                "Click to start recording ($timerText)"
            }
            Text(statusText, style = MaterialTheme.typography.bodyMedium)
        }

        if (speechError.isNotEmpty()) {
            Text(
                text = speechError,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}

@Composable
private fun PhotoPicker(
    photoPath: String,
    onTakePhoto: () -> Unit,
    onRemovePhoto: () -> Unit
) {
    val bmp by produceState<Bitmap?>(initialValue = null, key1 = photoPath) {
        value = if (photoPath.isNotEmpty()) {
            withContext(Dispatchers.IO) { loadPhoto(photoPath, 1024) }
        } else {
            null
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val image = bmp
        if (image != null) {
            Image(
                bitmap = image.asImageBitmap(),
                contentDescription = "Note photo",
                modifier = Modifier
                    .fillMaxWidth()
                    .height(200.dp),
                contentScale = ContentScale.Crop
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            val btnText = if (photoPath.isEmpty()) "Take Photo" else "Retake Photo"
            OutlinedButton(onClick = onTakePhoto, modifier = Modifier.weight(1f)) {
                Text(btnText)
            }

            if (photoPath.isNotEmpty()) {
                OutlinedButton(onClick = onRemovePhoto, modifier = Modifier.weight(1f)) {
                    Text("Remove Photo")
                }
            }
        }
    }
}

private fun addToTranscript(current: String, newText: String): String {
    val clean = newText.trim()
    if (clean.isEmpty()) return current
    if (current.isBlank()) return clean
    return "$current\n$clean"
}

private fun formatTimer(totalSeconds: Int): String {
    val mins = totalSeconds / 60
    val secs = totalSeconds % 60
    return String.format(Locale.getDefault(), "%02d:%02d", mins, secs)
}

private fun makeSpeechListener(
    onResultText: (String) -> Unit,
    onErrorText: (String) -> Unit
): RecognitionListener {
    return object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {}
        override fun onBeginningOfSpeech() {}
        override fun onRmsChanged(rmsdB: Float) {}
        override fun onBufferReceived(buffer: ByteArray?) {}
        override fun onEndOfSpeech() {}
        override fun onPartialResults(partialResults: Bundle?) {}
        override fun onEvent(eventType: Int, params: Bundle?) {}

        override fun onError(error: Int) {
            onErrorText(getSpeechError(error))
        }

        override fun onResults(results: Bundle?) {
            val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            if (matches.isNullOrEmpty()) {
                onErrorText("Could not understand any speech.")
                return
            }
            onResultText(matches[0])
        }
    }
}

private fun getSpeechError(code: Int): String {
    if (code == SpeechRecognizer.ERROR_AUDIO) return "Audio recording error."
    if (code == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) return "Microphone permission is missing."
    if (code == SpeechRecognizer.ERROR_NETWORK || code == SpeechRecognizer.ERROR_NETWORK_TIMEOUT) {
        return "Network error during speech recognition."
    }
    if (code == SpeechRecognizer.ERROR_NO_MATCH) return "No speech matched. Please try again."
    if (code == SpeechRecognizer.ERROR_RECOGNIZER_BUSY) return "Speech recognizer is busy. Try again."
    if (code == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) return "No speech heard."
    return "Speech recognition error (code $code)."
}
