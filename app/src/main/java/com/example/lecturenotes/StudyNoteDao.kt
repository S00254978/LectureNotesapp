package com.example.lecturenotes

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

// Room creates the code that runs these database operations.
@Dao
interface StudyNoteDao {
    // Flow sends an updated list whenever the table changes.
    @Query("SELECT * FROM studynote ORDER BY updatedAt DESC, id DESC")
    fun getAllNotes(): Flow<List<StudyNote>>

    // Return null if this note no longer exists.
    @Query("SELECT * FROM studynote WHERE id = :noteId")
    suspend fun getNoteById(noteId: Int): StudyNote?

    // The cleanup worker needs the paths that belong to saved notes.
    @Query("SELECT imageUri FROM studynote WHERE imageUri != ''")
    suspend fun getAllPhotoPaths(): List<String>

    // Return the new row id so the caller can open the saved note.
    @Insert
    suspend fun insert(note: StudyNote): Long

    // Replace the saved values of an existing note.
    @Update
    suspend fun update(note: StudyNote)

    // Remove an existing note from the table.
    @Delete
    suspend fun delete(note: StudyNote)
}