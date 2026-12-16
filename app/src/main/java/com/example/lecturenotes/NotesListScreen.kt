package com.example.lecturenotes

import android.graphics.Bitmap
import android.graphics.BitmapFactory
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
import androidx.compose.material3.ExperimentalMaterial3Api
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

// Hold one day heading and all notes that belong to that day.
private data class DayNoteGroup(
    val dayLabel: String,
    val notes: List<StudyNote>
)

// Show the notes grouped by day, matching the wireframe layout with search, add, and settings.
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotesListScreen(
    viewModel: MainViewModel,
    onAddNote: () -> Unit,
    onOpenNote: (Int) -> Unit,
    onOpenSettings: () -> Unit
) {
    // Collect the latest list whenever Room reports a change.
    val notes by viewModel.notes.collectAsState(initial = emptyList())
    val matchingNotes = findMatchingNotes(notes, viewModel.searchText)
    val dayGroups = groupNotesByDay(matchingNotes)
    val todayLabel = formatHeaderDate()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Lecture Notes") },
                actions = {
                    TextButton(onClick = onAddNote) {
                        Text("New Note")
                    }
                    IconButton(onClick = onOpenSettings) {
                        Icon(
                            imageVector = Icons.Default.Settings,
                            contentDescription = "Settings"
                        )
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = onAddNote) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = "Add note"
                )
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp)
        ) {
            // Show today's date heading with the quick theme switch, matching the wireframe.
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
                        checked = viewModel.darkMode,
                        onCheckedChange = { isDark -> viewModel.updateDarkMode(isDark) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Keep the search text in the ViewModel when the screen changes.
            OutlinedTextField(
                value = viewModel.searchText,
                onValueChange = { newText -> viewModel.searchText = newText },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Search notes") },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = null
                    )
                },
                singleLine = true
            )

            // Show a message from an earlier operation until the user dismisses it.
            if (viewModel.message.isNotEmpty()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = viewModel.message,
                        modifier = Modifier.weight(1f),
                        color = MaterialTheme.colorScheme.error
                    )
                    TextButton(onClick = { viewModel.clearMessage() }) {
                        Text("Dismiss")
                    }
                }
            }

            // Explain an empty result without showing an empty list.
            if (matchingNotes.isEmpty()) {
                val emptyMessage = if (notes.isEmpty()) {
                    "No notes yet"
                } else {
                    "No matching notes"
                }
                Text(
                    text = emptyMessage,
                    modifier = Modifier.padding(top = 24.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                // Show notes grouped under centered day headings like the wireframe.
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(top = 16.dp, bottom = 96.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    for (group in dayGroups) {
                        item(key = "header_${group.dayLabel}") {
                            Text(
                                text = group.dayLabel,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 4.dp)
                            )
                        }

                        items(group.notes, key = { note -> note.id }) { note ->
                            NoteListItem(
                                note = note,
                                onClick = { onOpenNote(note.id) }
                            )
                        }
                    }
                }
            }
        }
    }
}

// Find text in the title, course, or transcript without changing the saved notes.
private fun findMatchingNotes(notes: List<StudyNote>, searchText: String): List<StudyNote> {
    val matchingNotes = mutableListOf<StudyNote>()
    val search = searchText.trim()

    for (note in notes) {
        val titleMatches = note.title.contains(search, ignoreCase = true)
        val courseMatches = note.courseTag.contains(search, ignoreCase = true)
        val transcriptMatches = note.transcript.contains(search, ignoreCase = true)

        if (titleMatches || courseMatches || transcriptMatches) {
            matchingNotes.add(note)
        }
    }

    return matchingNotes
}

// Group notes by their day label while keeping the newest-first order.
private fun groupNotesByDay(notes: List<StudyNote>): List<DayNoteGroup> {
    val groups = mutableListOf<DayNoteGroup>()
    val labels = mutableListOf<String>()
    val groupedNotes = mutableListOf<MutableList<StudyNote>>()

    for (note in notes) {
        val dayLabel = formatDayHeading(note.updatedAt)
        val existingIndex = labels.indexOf(dayLabel)
        if (existingIndex == -1) {
            labels.add(dayLabel)
            val newList = mutableListOf<StudyNote>()
            newList.add(note)
            groupedNotes.add(newList)
        } else {
            groupedNotes[existingIndex].add(note)
        }
    }

    for (index in labels.indices) {
        val group = DayNoteGroup(
            dayLabel = labels[index],
            notes = groupedNotes[index]
        )
        groups.add(group)
    }

    return groups
}

// Format today's short date for the screen heading.
private fun formatHeaderDate(): String {
    val dateFormat = SimpleDateFormat("MMM d", Locale.getDefault())
    return dateFormat.format(Date())
}

// Turn a stored UTC timestamp into a readable day heading like "Wednesday, Dec 16".
private fun formatDayHeading(updatedAt: String): String {
    val inputFormat = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US)
    inputFormat.timeZone = TimeZone.getTimeZone("UTC")
    val parsedDate = try {
        inputFormat.parse(updatedAt)
    } catch (exception: Exception) {
        null
    }
    if (parsedDate == null) {
        return "Notes"
    }
    val dayFormat = SimpleDateFormat("EEEE, MMM d", Locale.getDefault())
    return dayFormat.format(parsedDate)
}

// Show a note inside an outer frame and inner outlined card, echoing the wireframe boxes.
@Composable
private fun NoteListItem(note: StudyNote, onClick: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant
        )
    ) {
        OutlinedCard(
            onClick = onClick,
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            colors = CardDefaults.outlinedCardColors(
                containerColor = MaterialTheme.colorScheme.surface
            ),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Row(
                modifier = Modifier.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                NoteThumbnail(note.imageUri)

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

// Load the photo in the background so reading a file does not freeze the screen.
@Composable
private fun NoteThumbnail(photoPath: String) {
    val bitmap by produceState<Bitmap?>(initialValue = null, key1 = photoPath) {
        value = null
        if (photoPath.isNotEmpty()) {
            value = withContext(Dispatchers.IO) {
                loadThumbnail(photoPath)
            }
        }
    }

    // A missing or unreadable photo gets the standard image icon instead.
    val thumbnail = bitmap
    if (thumbnail == null) {
        Icon(
            imageVector = Icons.Default.Image,
            contentDescription = null,
            modifier = Modifier.size(56.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    } else {
        val image = thumbnail.asImageBitmap()
        Image(
            bitmap = image,
            contentDescription = "Note photo",
            modifier = Modifier.size(56.dp),
            contentScale = ContentScale.Crop
        )
    }
}

// Decode a smaller copy so a large camera photo uses less memory in the list.
private fun loadThumbnail(photoPath: String): Bitmap? {
    val options = BitmapFactory.Options()
    options.inJustDecodeBounds = true
    BitmapFactory.decodeFile(photoPath, options)

    if (options.outWidth <= 0 || options.outHeight <= 0) {
        return null
    }

    // Double the sample size until both dimensions are reasonably small.
    var sampleSize = 1
    while (options.outWidth / sampleSize > 256 || options.outHeight / sampleSize > 256) {
        sampleSize = sampleSize * 2
    }
    options.inSampleSize = sampleSize
    options.inJustDecodeBounds = false
    return BitmapFactory.decodeFile(photoPath, options)
}
