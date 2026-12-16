package com.example.lecturenotes

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun NotesListScreen(
    viewModel: MainViewModel,
    onAddNote: () -> Unit,
    onOpenNote: (Int) -> Unit,
    onOpenSettings: () -> Unit
) {
    val notes by viewModel.notes.collectAsState()
    val searchText by viewModel.searchText.collectAsState()
    val darkMode by viewModel.darkMode.collectAsState()
    val message by viewModel.message.collectAsState()
    val filteredNotes = filterNotes(notes, searchText)
    val dayGroups = groupByDay(filteredNotes)
    val todayLabel = getTodayLabel()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Lecture Notes") },
                actions = {
                    TextButton(onClick = onAddNote) {
                        Text("New Note")
                    }
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Default.Settings, contentDescription = "Settings")
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = onAddNote) {
                Icon(Icons.Default.Add, contentDescription = "Add note")
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "$todayLabel — This week's notes",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f)
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Dark",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Switch(
                        checked = darkMode,
                        onCheckedChange = { viewModel.updateDarkMode(it) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            OutlinedTextField(
                value = searchText,
                onValueChange = { viewModel.updateSearchText(it) },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Search notes") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true
            )

            if (message.isNotEmpty()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = message,
                        modifier = Modifier.weight(1f),
                        color = MaterialTheme.colorScheme.error
                    )
                    TextButton(onClick = { viewModel.clearMessage() }) {
                        Text("Dismiss")
                    }
                }
            }

            if (filteredNotes.isEmpty()) {
                val emptyText = if (notes.isEmpty()) "No notes yet" else "No matching notes"
                Text(
                    text = emptyText,
                    modifier = Modifier.padding(top = 24.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(top = 16.dp, bottom = 96.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    for ((dayLabel, dayNotes) in dayGroups) {
                        item(key = "header_$dayLabel") {
                            Text(
                                text = dayLabel,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 4.dp)
                            )
                        }

                        items(dayNotes, key = { it.id }) { note ->
                            NoteRow(note = note, onClick = { onOpenNote(note.id) })
                        }
                    }
                }
            }
        }
    }
}

private fun filterNotes(notes: List<StudyNote>, searchText: String): List<StudyNote> {
    val search = searchText.trim()
    val result = mutableListOf<StudyNote>()

    for (note in notes) {
        val hit = note.title.contains(search, ignoreCase = true) ||
            note.courseTag.contains(search, ignoreCase = true) ||
            note.transcript.contains(search, ignoreCase = true)
        if (hit) {
            result.add(note)
        }
    }
    return result
}

private fun groupByDay(notes: List<StudyNote>): Map<String, List<StudyNote>> {
    val days = linkedMapOf<String, MutableList<StudyNote>>()
    for (note in notes) {
        val label = getDayLabel(note.updatedAt)
        val dayList = days.getOrPut(label) { mutableListOf() }
        dayList.add(note)
    }
    return days
}

private fun getTodayLabel(): String {
    return SimpleDateFormat("MMM d", Locale.getDefault()).format(Date())
}

private fun getDayLabel(updatedAt: String): String {
    val parser = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US)
    parser.timeZone = TimeZone.getTimeZone("UTC")
    val date = try {
        parser.parse(updatedAt)
    } catch (_: Exception) {
        null
    }
    if (date == null) return "Notes"
    return SimpleDateFormat("EEEE, MMM d", Locale.getDefault()).format(date)
}

@Composable
private fun NoteRow(note: StudyNote, onClick: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        OutlinedCard(
            onClick = onClick,
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Row(
                modifier = Modifier.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Thumbnail(note.imageUri)

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = note.title,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (note.courseTag.isNotBlank()) {
                        Text(
                            text = note.courseTag,
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (note.transcript.isNotBlank()) {
                        Text(
                            text = note.transcript,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = note.updatedAt.take(10),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun Thumbnail(photoPath: String) {
    val bmp by produceState<Bitmap?>(initialValue = null, key1 = photoPath) {
        value = if (photoPath.isNotEmpty()) {
            withContext(Dispatchers.IO) { loadPhoto(photoPath, 256) }
        } else {
            null
        }
    }

    val image = bmp
    if (image == null) {
        Icon(
            imageVector = Icons.Default.Image,
            contentDescription = null,
            modifier = Modifier.size(56.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    } else {
        Image(
            bitmap = image.asImageBitmap(),
            contentDescription = "Note photo",
            modifier = Modifier.size(56.dp),
            contentScale = ContentScale.Crop
        )
    }
}
