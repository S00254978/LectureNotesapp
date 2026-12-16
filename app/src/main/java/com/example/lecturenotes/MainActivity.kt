package com.example.lecturenotes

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
        ) {
            ScreenPending("Add or edit note")
        }
        composable(
            route = "detail/{noteId}",
            arguments = noteIdArguments
        ) {
            ScreenPending("Note detail")
        }
        composable("camera") {
            ScreenPending("Camera")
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