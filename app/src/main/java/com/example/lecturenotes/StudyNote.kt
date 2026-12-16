package com.example.lecturenotes

import androidx.room.Entity
import androidx.room.PrimaryKey

// Represents one lecture note row in the Room database
@Entity(tableName = "studynote")
data class StudyNote(
    @PrimaryKey(autoGenerate = true)
    val id: Int = 0,
    val title: String,
    val transcript: String,
    val courseTag: String,
    val imageUri: String,
    val updatedAt: String
)
