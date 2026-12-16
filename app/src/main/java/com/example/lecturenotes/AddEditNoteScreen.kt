package com.example.lecturenotes

import android.content.Context
import android.graphics.Bitmap
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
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
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.sqrt
import kotlinx.coroutines.Dispatchers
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

    LaunchedEffect(noteId) {
        viewModel.openForm(noteId)
    }

    BackHandler {
        viewModel.cancelForm(onCancelled = onDone)
    }

    DisposableEffect(context) {
        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val accelerometer = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        if (accelerometer == null) {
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
                        Toast.makeText(context, "Important moment marked", Toast.LENGTH_SHORT).show()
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
            Text(
                "Shake your device to mark an important moment.",
                style = MaterialTheme.typography.bodyMedium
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
