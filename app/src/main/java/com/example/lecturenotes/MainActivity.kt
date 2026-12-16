package com.example.lecturenotes

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.ViewModelProvider
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument

// Android starts this activity when the user opens the app.
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Keep one ViewModel for all of the activity's screens.
        val provider = ViewModelProvider(this)
        val mainViewModel = provider[MainViewModel::class.java]

        // Keep one battery-aware cleanup schedule for the app.
        CleanupWorker.scheduleCleanup(applicationContext)

        // Display the navigation and the saved light or dark theme.
        setContent {
            val colors = if (mainViewModel.darkMode) {
                darkColorScheme()
            } else {
                lightColorScheme()
            }
            MaterialTheme(colorScheme = colors) {
                LectureNotesNavigation(mainViewModel)
            }
        }
    }
}

// Define the routes now; each screen will be connected in its own step.
@Composable
fun LectureNotesNavigation(mainViewModel: MainViewModel) {
    val navController = rememberNavController()

    // Both note routes use a whole-number note id.
    val noteIdArgument = navArgument("noteId") {
        type = NavType.IntType
    }
    val noteIdArguments = listOf(noteIdArgument)

    NavHost(navController = navController, startDestination = "list") {
        composable("list") {
            NotesListScreen(
                viewModel = mainViewModel,
                onAddNote = { navController.navigate("add_edit/0") },
                onOpenNote = { noteId -> navController.navigate("detail/$noteId") },
                onOpenSettings = { navController.navigate("settings") }
            )
        }
        composable(
            route = "add_edit/{noteId}",
            arguments = noteIdArguments
        ) { backStackEntry ->
            val arguments = backStackEntry.arguments
            val noteId = if (arguments != null) {
                arguments.getInt("noteId", 0)
            } else {
                0
            }
            AddEditNoteScreen(
                viewModel = mainViewModel,
                noteId = noteId,
                onOpenCamera = { navController.navigate("camera") },
                onDone = { navController.popBackStack() }
            )
        }
        composable(
            route = "detail/{noteId}",
            arguments = noteIdArguments
        ) { backStackEntry ->
            val arguments = backStackEntry.arguments
            val noteId = if (arguments != null) {
                arguments.getInt("noteId", 0)
            } else {
                0
            }
            NoteDetailScreen(
                viewModel = mainViewModel,
                noteId = noteId,
                onEditNote = { id -> navController.navigate("add_edit/$id") },
                onBack = { navController.popBackStack() }
            )
        }
        composable("camera") {
            CameraScreen(
                viewModel = mainViewModel,
                onBack = { navController.popBackStack() }
            )
        }
        composable("settings") {
            ScreenPending("Settings")
        }
    }
}

// Show a simple screen until its implementation is added in a later step.
@Composable
private fun ScreenPending(screenName: String) {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Text(text = screenName)
    }
}

// Decode a downsampled photo and rotate it upright using its EXIF orientation tag.
fun loadPhotoBitmap(photoPath: String, maxSize: Int): Bitmap? {
    val options = BitmapFactory.Options()
    options.inJustDecodeBounds = true
    BitmapFactory.decodeFile(photoPath, options)

    if (options.outWidth <= 0 || options.outHeight <= 0) {
        return null
    }

    var sampleSize = 1
    while (options.outWidth / sampleSize > maxSize || options.outHeight / sampleSize > maxSize) {
        sampleSize = sampleSize * 2
    }
    options.inSampleSize = sampleSize
    options.inJustDecodeBounds = false

    val bitmap = BitmapFactory.decodeFile(photoPath, options) ?: return null
    val rotationDegrees = readExifRotation(photoPath)
    if (rotationDegrees == 0f) {
        return bitmap
    }

    val matrix = Matrix()
    matrix.postRotate(rotationDegrees)
    val rotatedBitmap = Bitmap.createBitmap(
        bitmap,
        0,
        0,
        bitmap.width,
        bitmap.height,
        matrix,
        true
    )
    if (rotatedBitmap != bitmap) {
        bitmap.recycle()
    }
    return rotatedBitmap
}

// Read how many degrees the camera rotated the image file.
private fun readExifRotation(photoPath: String): Float {
    val orientation = try {
        val exif = ExifInterface(photoPath)
        exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
    } catch (_: Exception) {
        ExifInterface.ORIENTATION_NORMAL
    }

    if (orientation == ExifInterface.ORIENTATION_ROTATE_90) {
        return 90f
    }
    if (orientation == ExifInterface.ORIENTATION_ROTATE_180) {
        return 180f
    }
    if (orientation == ExifInterface.ORIENTATION_ROTATE_270) {
        return 270f
    }
    return 0f
}