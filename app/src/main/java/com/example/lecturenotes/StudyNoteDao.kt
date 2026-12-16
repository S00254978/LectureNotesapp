package com.example.lecturenotes

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

// Database queries for the studynote table
@Dao
interface StudyNoteDao {
    // Live list of notes, newest first
    @Query("SELECT * FROM studynote ORDER BY updatedAt DESC, id DESC")
    fun getAllNotes(): Flow<List<StudyNote>>

    @Query("SELECT * FROM studynote WHERE id = :noteId")
    suspend fun getNoteById(noteId: Int): StudyNote?

    // Used by CleanupWorker to see which photos are still linked to notes
    @Query("SELECT imageUri FROM studynote WHERE imageUri != ''")
    suspend fun getAllPhotoPaths(): List<String>

    @Insert
    suspend fun insert(note: StudyNote): Long

    @Update
    suspend fun update(note: StudyNote)

    @Delete
    suspend fun delete(note: StudyNote)
}
