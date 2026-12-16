package com.example.lecturenotes

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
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
import androidx.compose.material3.ExperimentalMaterial3Api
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

// Let the user create a new note or edit an existing one, matching the wireframe layout.
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddEditNoteScreen(
    viewModel: MainViewModel,
    noteId: Int,
    onOpenCamera: () -> Unit,
    onDone: () -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    // Keep speech recording state local to this screen.
    var isRecording by remember { mutableStateOf(false) }
    var elapsedSeconds by remember { mutableIntStateOf(0) }
    var speechError by remember { mutableStateOf("") }
    var speechRecognizer by remember { mutableStateOf<SpeechRecognizer?>(null) }

    // Load the note once when opening this screen; keeps edits when returning from camera.
    LaunchedEffect(noteId) {
        viewModel.openForm(noteId)
    }

    // Cancel cleanly if the user presses the phone's back button.
    BackHandler {
        viewModel.cancelForm(onCancelled = onDone)
    }

    // Count seconds in MM:SS while speech recording is active.
    LaunchedEffect(isRecording) {
        if (isRecording) {
            elapsedSeconds = 0
            while (isRecording) {
                delay(1000L)
                elapsedSeconds = elapsedSeconds + 1
            }
        } else {
            elapsedSeconds = 0
        }
    }

    // Listen for shakes only while recording; do nothing if the phone has no accelerometer.
    DisposableEffect(isRecording) {
        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val accelerometer = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

        if (!isRecording || accelerometer == null) {
            onDispose { }
        } else {
            var lastShakeTime = 0L
            val listener = object : SensorEventListener {
                override fun onSensorChanged(event: SensorEvent) {
                    val x = event.values[0].toDouble()
                    val y = event.values[1].toDouble()
                    val z = event.values[2].toDouble()
                    val strength = sqrt(x * x + y * y + z * z)
                    val now = System.currentTimeMillis()

                    // Wait at least 2 seconds between shake tags so one shake does not repeat.
                    if (strength > 20.0 && now - lastShakeTime >= 2000L) {
                        lastShakeTime = now
                        val timeFormat = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
                        val currentTime = timeFormat.format(Date())
                        val importantTag = "[IMPORTANT - $currentTime]"
                        viewModel.transcript = appendToTranscript(viewModel.transcript, importantTag)
                        Toast.makeText(context, "Marked important!", Toast.LENGTH_SHORT).show()
                    }
                }

                override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) {
                    // Nothing needed when sensor accuracy changes.
                }
            }

            sensorManager.registerListener(
                listener,
                accelerometer,
                SensorManager.SENSOR_DELAY_NORMAL
            )

            // Always unregister the sensor when recording stops or the screen closes.
            onDispose {
                sensorManager.unregisterListener(listener)
            }
        }
    }

    // Destroy the speech recognizer when leaving this screen so resources are freed.
    DisposableEffect(Unit) {
        onDispose {
            val recognizer = speechRecognizer
            if (recognizer != null) {
                recognizer.destroy()
            }
            speechRecognizer = null
        }
    }

    // Start listening with Android's speech recognizer and handle errors as text.
    fun startSpeechRecording() {
        speechError = ""
        val isAvailable = SpeechRecognizer.isRecognitionAvailable(context)
        if (!isAvailable) {
            speechError = "Speech recognition is not available on this device."
            return
        }

        // Reuse one recognizer or create a new one on the main thread.
        var recognizer = speechRecognizer
        if (recognizer == null) {
            recognizer = SpeechRecognizer.createSpeechRecognizer(context)
            speechRecognizer = recognizer
        }

        val listener = createSpeechListener(
            onResultText = { spokenText ->
                viewModel.transcript = appendToTranscript(viewModel.transcript, spokenText)
                isRecording = false
            },
            onErrorText = { errorMessage ->
                speechError = errorMessage
                isRecording = false
            }
        )
        recognizer.setRecognitionListener(listener)

        // Ask Android to recognize free-form spoken words in the device language.
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
        intent.putExtra(
            RecognizerIntent.EXTRA_LANGUAGE_MODEL,
            RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
        )
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())

        try {
            isRecording = true
            recognizer.startListening(intent)
        } catch (_: Exception) {
            isRecording = false
            speechError = "Could not start speech recognition."
        }
    }

    // Ask for microphone permission when the user taps Record without permission.
    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            startSpeechRecording()
        } else {
            speechError = "Microphone permission is needed to record speech."
        }
    }

    // Start or stop speech recording when the button is tapped.
    fun onRecordButtonClick() {
        if (isRecording) {
            val recognizer = speechRecognizer
            if (recognizer != null) {
                recognizer.stopListening()
            }
            isRecording = false
            return
        }

        val permissionStatus = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        )
        if (permissionStatus == PackageManager.PERMISSION_GRANTED) {
            startSpeechRecording()
        } else {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    // Choose clear labels for creating vs editing a note.
    val screenTitle = if (noteId == 0) {
        "Add Note"
    } else {
        "Edit Note"
    }
    val saveButtonLabel = if (noteId == 0) {
        "Save New Note"
    } else {
        "Save Changes"
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(screenTitle) },
                navigationIcon = {
                    IconButton(
                        onClick = { viewModel.cancelForm(onCancelled = onDone) },
                        enabled = !viewModel.isWorking
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Cancel"
                        )
                    }
                },
                actions = {
                    TextButton(
                        onClick = { viewModel.cancelForm(onCancelled = onDone) },
                        enabled = !viewModel.isWorking
                    ) {
                        Text("Cancel")
                    }
                }
            )
        }
    ) { innerPadding ->
        val scrollState = rememberScrollState()
        val fieldColors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surface,
            unfocusedContainerColor = MaterialTheme.colorScheme.surface
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(scrollState)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Top recording bar, matching the wireframe's button and "click to start recording" label.
            SpeechControlsRow(
                isRecording = isRecording,
                elapsedSeconds = elapsedSeconds,
                speechError = speechError,
                onRecordClick = { onRecordButtonClick() }
            )

            // Show ViewModel errors such as a missing title.
            if (viewModel.message.isNotEmpty()) {
                Text(
                    text = viewModel.message,
                    color = MaterialTheme.colorScheme.error
                )
            }

            // Large shaded note box containing the fields and photo, matching the wireframe.
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant
                )
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Note title field.
                    OutlinedTextField(
                        value = viewModel.noteTitle,
                        onValueChange = { newTitle -> viewModel.noteTitle = newTitle },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Title") },
                        singleLine = true,
                        colors = fieldColors
                    )

                    // Course tag field.
                    OutlinedTextField(
                        value = viewModel.courseTag,
                        onValueChange = { newCourse -> viewModel.courseTag = newCourse },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Course") },
                        singleLine = true,
                        colors = fieldColors
                    )

                    // Transcript box inside the shaded container.
                    OutlinedTextField(
                        value = viewModel.transcript,
                        onValueChange = { newTranscript -> viewModel.transcript = newTranscript },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Transcript") },
                        minLines = 7,
                        colors = fieldColors
                    )

                    // Photo preview plus Take Photo and Remove Photo buttons.
                    PhotoFormSection(
                        photoPath = viewModel.photoPath,
                        onTakePhoto = onOpenCamera,
                        onRemovePhoto = {
                            coroutineScope.launch {
                                viewModel.setDraftPhotoPath("")
                            }
                        }
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            // Save and Cancel buttons side by side at the bottom of the screen.
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = { viewModel.cancelForm(onCancelled = onDone) },
                    modifier = Modifier.weight(1f),
                    enabled = !viewModel.isWorking
                ) {
                    Text("Cancel")
                }

                Button(
                    onClick = { viewModel.saveNote(onSaved = onDone) },
                    modifier = Modifier.weight(1f),
                    enabled = !viewModel.isWorking
                ) {
                    Text(saveButtonLabel)
                }
            }
        }
    }
}

// Show the record/stop button, status prompt, MM:SS timer, and any speech error text.
@Composable
private fun SpeechControlsRow(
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
            val buttonLabel = if (isRecording) {
                "Stop"
            } else {
                "Record"
            }
            val buttonIcon = if (isRecording) {
                Icons.Default.Stop
            } else {
                Icons.Default.Mic
            }

            FilledTonalButton(onClick = onRecordClick) {
                Icon(
                    imageVector = buttonIcon,
                    contentDescription = null
                )
                Text(
                    text = buttonLabel,
                    modifier = Modifier.padding(start = 6.dp)
                )
            }

            // Show a clear prompt before recording and the MM:SS timer while recording.
            val formattedTime = formatTimer(elapsedSeconds)
            val statusText = if (isRecording) {
                "Recording • $formattedTime"
            } else {
                "Click to start recording ($formattedTime)"
            }
            Text(
                text = statusText,
                style = MaterialTheme.typography.bodyMedium
            )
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

// Show the current note photo (if any) and buttons to take or remove it.
@Composable
private fun PhotoFormSection(
    photoPath: String,
    onTakePhoto: () -> Unit,
    onRemovePhoto: () -> Unit
) {
    // Load the photo off the main thread so the UI stays smooth.
    val bitmap by produceState<Bitmap?>(initialValue = null, key1 = photoPath) {
        value = null
        if (photoPath.isNotEmpty()) {
            value = withContext(Dispatchers.IO) {
                loadPreviewBitmap(photoPath)
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val loadedBitmap = bitmap
        if (loadedBitmap != null) {
            val image = loadedBitmap.asImageBitmap()
            Image(
                bitmap = image,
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
            val cameraButtonLabel = if (photoPath.isEmpty()) {
                "Take Photo"
            } else {
                "Retake Photo"
            }
            OutlinedButton(
                onClick = onTakePhoto,
                modifier = Modifier.weight(1f)
            ) {
                Text(cameraButtonLabel)
            }

            if (photoPath.isNotEmpty()) {
                OutlinedButton(
                    onClick = onRemovePhoto,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Remove Photo")
                }
            }
        }
    }
}

// Add new spoken words or shake tags cleanly onto the end of the transcript.
private fun appendToTranscript(currentText: String, newText: String): String {
    val cleanNewText = newText.trim()
    if (cleanNewText.isEmpty()) {
        return currentText
    }
    if (currentText.isBlank()) {
        return cleanNewText
    }
    return "$currentText\n$cleanNewText"
}

// Convert a number of seconds into MM:SS format, such as 01:05.
private fun formatTimer(totalSeconds: Int): String {
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return String.format(Locale.getDefault(), "%02d:%02d", minutes, seconds)
}

// Build a listener that reports spoken text or plain-English error messages.
private fun createSpeechListener(
    onResultText: (String) -> Unit,
    onErrorText: (String) -> Unit
): RecognitionListener {
    return object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {
            // Ready for the user to speak.
        }

        override fun onBeginningOfSpeech() {
            // The user started speaking.
        }

        override fun onRmsChanged(rmsdB: Float) {
            // Sound volume changed.
        }

        override fun onBufferReceived(buffer: ByteArray?) {
            // Raw audio chunk received.
        }

        override fun onEndOfSpeech() {
            // The user finished speaking; results or an error will follow next.
        }

        override fun onError(error: Int) {
            val message = speechErrorMessage(error)
            onErrorText(message)
        }

        override fun onResults(results: Bundle?) {
            if (results == null) {
                onErrorText("No speech result received.")
                return
            }
            val matches = results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            if (matches == null || matches.isEmpty()) {
                onErrorText("Could not understand any speech.")
                return
            }
            val bestMatch = matches[0]
            onResultText(bestMatch)
        }

        override fun onPartialResults(partialResults: Bundle?) {
            // Partial results are not needed here.
        }

        override fun onEvent(eventType: Int, params: Bundle?) {
            // Extra events are not needed here.
        }
    }
}

// Turn Android's numeric speech error codes into clear messages for the user.
private fun speechErrorMessage(errorCode: Int): String {
    if (errorCode == SpeechRecognizer.ERROR_AUDIO) {
        return "Audio recording error."
    }
    if (errorCode == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) {
        return "Microphone permission is missing."
    }
    if (errorCode == SpeechRecognizer.ERROR_NETWORK || errorCode == SpeechRecognizer.ERROR_NETWORK_TIMEOUT) {
        return "Network error during speech recognition."
    }
    if (errorCode == SpeechRecognizer.ERROR_NO_MATCH) {
        return "No speech matched. Please try again."
    }
    if (errorCode == SpeechRecognizer.ERROR_RECOGNIZER_BUSY) {
        return "Speech recognizer is busy. Try again."
    }
    if (errorCode == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) {
        return "No speech heard."
    }
    return "Speech recognition error (code $errorCode)."
}

// Decode a scaled-down photo so large camera images do not use too much memory.
private fun loadPreviewBitmap(photoPath: String): Bitmap? {
    val options = BitmapFactory.Options()
    options.inJustDecodeBounds = true
    BitmapFactory.decodeFile(photoPath, options)

    if (options.outWidth <= 0 || options.outHeight <= 0) {
        return null
    }

    var sampleSize = 1
    while (options.outWidth / sampleSize > 1024 || options.outHeight / sampleSize > 1024) {
        sampleSize = sampleSize * 2
    }
    options.inSampleSize = sampleSize
    options.inJustDecodeBounds = false
    return BitmapFactory.decodeFile(photoPath, options)
}
