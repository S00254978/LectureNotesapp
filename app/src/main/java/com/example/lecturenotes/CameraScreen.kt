package com.example.lecturenotes

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.io.File
import kotlinx.coroutines.launch

// Capture a photo into filesDir/photos and monitor ambient light with the light sensor.
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CameraScreen(
    viewModel: MainViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val coroutineScope = rememberCoroutineScope()
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

    // Track camera permission, capture state, and light sensor readings.
    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var cameraError by remember { mutableStateOf("") }
    var isCapturing by remember { mutableStateOf(false) }
    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }
    var hasLightSensor by remember { mutableStateOf(true) }
    var luxValue by remember { mutableFloatStateOf(0f) }

    // Ask for camera permission if not already granted.
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        hasPermission = isGranted
    }

    LaunchedEffect(Unit) {
        if (!hasPermission) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    // Register light sensor in DisposableEffect and unregister in onDispose.
    DisposableEffect(context) {
        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val lightSensor = sensorManager.getDefaultSensor(Sensor.TYPE_LIGHT)

        if (lightSensor == null) {
            hasLightSensor = false
            onDispose { }
        } else {
            hasLightSensor = true
            val listener = object : SensorEventListener {
                override fun onSensorChanged(event: SensorEvent) {
                    luxValue = event.values[0]
                }

                override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) {
                    // No action needed when accuracy changes.
                }
            }
            sensorManager.registerListener(listener, lightSensor, SensorManager.SENSOR_DELAY_UI)
            onDispose {
                sensorManager.unregisterListener(listener)
            }
        }
    }

    // Keep one PreviewView and bind CameraX when permission is granted.
    val previewView = remember { PreviewView(context) }

    DisposableEffect(hasPermission, lifecycleOwner) {
        if (!hasPermission) {
            onDispose { }
        } else {
            val mainExecutor = ContextCompat.getMainExecutor(context)
            val providerFuture = ProcessCameraProvider.getInstance(context)
            var boundProvider: ProcessCameraProvider? = null

            providerFuture.addListener({
                try {
                    val provider = providerFuture.get()
                    val preview = Preview.Builder().build()
                    preview.surfaceProvider = previewView.surfaceProvider

                    // ponytail: back camera only with default resolution and no flash toggle.
                    val capture = ImageCapture.Builder().build()
                    provider.unbindAll()
                    provider.bindToLifecycle(
                        lifecycleOwner,
                        CameraSelector.DEFAULT_BACK_CAMERA,
                        preview,
                        capture
                    )
                    boundProvider = provider
                    imageCapture = capture
                    cameraError = ""
                } catch (_: Exception) {
                    cameraError = "Could not start the camera on this device."
                }
            }, mainExecutor)

            onDispose {
                boundProvider?.unbindAll()
                imageCapture = null
            }
        }
    }

    // Save a JPEG in filesDir/photos and store its path on the ViewModel draft.
    fun takePhoto() {
        val capture = imageCapture
        if (capture == null || isCapturing) {
            return
        }

        val photosDir = File(context.filesDir, "photos")
        if (!photosDir.exists()) {
            photosDir.mkdirs()
        }
        val display = previewView.display
        if (display != null) {
            capture.targetRotation = display.rotation
        }
        val photoFile = File(photosDir, "note_${System.currentTimeMillis()}.jpg")
        val outputOptions = ImageCapture.OutputFileOptions.Builder(photoFile).build()
        val mainExecutor = ContextCompat.getMainExecutor(context)

        isCapturing = true
        cameraError = ""
        capture.takePicture(
            outputOptions,
            mainExecutor,
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                    coroutineScope.launch {
                        viewModel.setDraftPhotoPath(photoFile.absolutePath)
                        isCapturing = false
                        onBack()
                    }
                }

                override fun onError(exception: ImageCaptureException) {
                    if (photoFile.exists()) {
                        photoFile.delete()
                    }
                    isCapturing = false
                    cameraError = "Could not save photo. Please try again."
                }
            }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Camera") },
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
        if (!hasPermission) {
            // Explain why camera permission is needed and let the user retry.
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "Camera permission is required to take a photo.",
                    style = MaterialTheme.typography.bodyLarge
                )
                Button(
                    onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                    modifier = Modifier.padding(top = 12.dp)
                ) {
                    Text("Retry Permission")
                }
            }
        } else if (isLandscape) {
            // Landscape: Camera preview on the left, sensor status and shutter on the right.
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CameraPreviewBox(
                    previewView = previewView,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    LightSensorBanner(hasLightSensor = hasLightSensor, luxValue = luxValue)
                    if (cameraError.isNotEmpty()) {
                        Text(text = cameraError, color = MaterialTheme.colorScheme.error)
                    }
                    ShutterButton(enabled = !isCapturing, onClick = { takePhoto() })
                }
            }
        } else {
            // Portrait: Sensor banner at top, preview box in middle, circular shutter at bottom.
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                LightSensorBanner(hasLightSensor = hasLightSensor, luxValue = luxValue)
                CameraPreviewBox(
                    previewView = previewView,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                )
                if (cameraError.isNotEmpty()) {
                    Text(text = cameraError, color = MaterialTheme.colorScheme.error)
                }
                ShutterButton(enabled = !isCapturing, onClick = { takePhoto() })
            }
        }
    }
}

// Wrap the CameraX PreviewView inside a shaded frame matching the wireframe.
@Composable
private fun CameraPreviewBox(previewView: PreviewView, modifier: Modifier) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(8.dp)
        ) {
            AndroidView(
                factory = { previewView },
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

// Display ambient light lux and warn below 20 lux, or explain if no sensor exists.
@Composable
private fun LightSensorBanner(hasLightSensor: Boolean, luxValue: Float) {
    if (!hasLightSensor) {
        Text(
            text = "No light sensor on this device.",
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        return
    }

    val roundedLux = luxValue.toInt()
    val statusText = if (luxValue < 20f) {
        "Light: $roundedLux lux — Low light warning (below 20 lux)"
    } else {
        "Light: $roundedLux lux"
    }
    val textColor = if (luxValue < 20f) {
        MaterialTheme.colorScheme.error
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    Text(text = statusText, color = textColor)
}

// Circular capture button matching the camera wireframe.
@Composable
private fun ShutterButton(enabled: Boolean, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = CircleShape,
        modifier = Modifier.size(72.dp)
    ) {
        Icon(
            imageVector = Icons.Default.CameraAlt,
            contentDescription = "Take photo"
        )
    }
}
