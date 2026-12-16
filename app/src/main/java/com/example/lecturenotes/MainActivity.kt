package com.example.lecturenotes

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.ViewModelProvider
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument

private val LightColors = lightColorScheme(
    primary = Color(0xFF2E7D32),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFC8E6C9),
    onPrimaryContainer = Color(0xFF1B5E20),
    secondary = Color(0xFF388E3C),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFDCEDC8),
    onSecondaryContainer = Color(0xFF1B5E20)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF81C784),
    onPrimary = Color(0xFF0A3810),
    primaryContainer = Color(0xFF1B5E20),
    onPrimaryContainer = Color(0xFFC8E6C9),
    secondary = Color(0xFFA5D6A7),
    onSecondary = Color(0xFF0A3810),
    secondaryContainer = Color(0xFF2E5D32),
    onSecondaryContainer = Color(0xFFDCEDC8)
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val viewModel = ViewModelProvider(this)[MainViewModel::class.java]
        CleanupWorker.scheduleCleanup(applicationContext)

        setContent {
            val darkMode by viewModel.darkMode.collectAsState()
            val colors = if (darkMode) DarkColors else LightColors
            MaterialTheme(colorScheme = colors) {
                AppNavigation(viewModel)
            }
        }
    }
}

@Composable
fun AppNavigation(viewModel: MainViewModel) {
    val navController = rememberNavController()
    val noteIdArgs = listOf(navArgument("noteId") { type = NavType.IntType })

    NavHost(navController = navController, startDestination = "list") {
        composable("list") {
            NotesListScreen(
                viewModel = viewModel,
                onAddNote = { navController.navigate("add_edit/0") },
                onOpenNote = { noteId -> navController.navigate("detail/$noteId") },
                onOpenSettings = { navController.navigate("settings") }
            )
        }
        composable("add_edit/{noteId}", arguments = noteIdArgs) { backStackEntry ->
            val noteId = backStackEntry.arguments?.getInt("noteId") ?: 0
            AddEditNoteScreen(
                viewModel = viewModel,
                noteId = noteId,
                onOpenCamera = { navController.navigate("camera") },
                onDone = { navController.popBackStack() }
            )
        }
        composable("detail/{noteId}", arguments = noteIdArgs) { backStackEntry ->
            val noteId = backStackEntry.arguments?.getInt("noteId") ?: 0
            NoteDetailScreen(
                viewModel = viewModel,
                noteId = noteId,
                onEditNote = { id -> navController.navigate("add_edit/$id") },
                onBack = { navController.popBackStack() }
            )
        }
        composable("camera") {
            CameraScreen(
                viewModel = viewModel,
                onBack = { navController.popBackStack() }
            )
        }
        composable("settings") {
            SettingsScreen(
                viewModel = viewModel,
                onBack = { navController.popBackStack() }
            )
        }
    }
}

// Loads a downsampled bitmap and rotates it upright using the file's EXIF tag
fun loadPhoto(photoPath: String, maxSize: Int): Bitmap? {
    val options = BitmapFactory.Options()
    options.inJustDecodeBounds = true
    BitmapFactory.decodeFile(photoPath, options)

    if (options.outWidth <= 0 || options.outHeight <= 0) {
        return null
    }

    var sampleSize = 1
    while (options.outWidth / sampleSize > maxSize || options.outHeight / sampleSize > maxSize) {
        sampleSize *= 2
    }
    options.inSampleSize = sampleSize
    options.inJustDecodeBounds = false

    val bmp = BitmapFactory.decodeFile(photoPath, options) ?: return null
    val degrees = getPhotoRotation(photoPath)
    if (degrees == 0f) {
        return bmp
    }

    val matrix = Matrix()
    matrix.postRotate(degrees)
    val rotated = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, matrix, true)
    if (rotated != bmp) {
        bmp.recycle()
    }
    return rotated
}

private fun getPhotoRotation(photoPath: String): Float {
    val orientation = try {
        ExifInterface(photoPath).getAttributeInt(
            ExifInterface.TAG_ORIENTATION,
            ExifInterface.ORIENTATION_NORMAL
        )
    } catch (_: Exception) {
        ExifInterface.ORIENTATION_NORMAL
    }

    if (orientation == ExifInterface.ORIENTATION_ROTATE_90) return 90f
    if (orientation == ExifInterface.ORIENTATION_ROTATE_180) return 180f
    if (orientation == ExifInterface.ORIENTATION_ROTATE_270) return 270f
    return 0f
}
