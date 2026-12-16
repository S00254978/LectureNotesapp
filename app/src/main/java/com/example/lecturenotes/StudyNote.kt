package com.example.lecturenotes

import androidx.room.Entity
import androidx.room.PrimaryKey

// Store each note as a row in the studynote table.
@Entity(tableName = "studynote")
data class StudyNote(
    // Room assigns a new number when a note is inserted with id 0.
    @PrimaryKey(autoGenerate = true)
    val id: Int = 0,

    // Store the text that the user writes or records.
    val title: String,
    val transcript: String,
    val courseTag: String,

    // An empty path means that the note has no photo.
    val imageUri: String,

    // Use a sortable date such as 2026-12-16T14:30:00.000Z.
    val updatedAt: String
)