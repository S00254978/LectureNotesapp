package com.example.lecturenotes

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class StudyNoteDaoTest {
    private lateinit var database: AppDatabase
    private lateinit var dao: StudyNoteDao

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            AppDatabase::class.java
        ).build()
        dao = database.studyNoteDao()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun noteCanBeCreatedReadUpdatedAndDeleted() = runBlocking {
        val note = StudyNote(
            title = "Biology",
            transcript = "Cell structure",
            courseTag = "Science",
            imageUri = "",
            updatedAt = "2026-01-01"
        )

        val id = dao.insert(note).toInt()
        assertEquals(note.title, dao.getNoteById(id)?.title)
        assertEquals(1, dao.getAllNotes().first().size)

        dao.update(note.copy(id = id, title = "Updated"))
        assertEquals("Updated", dao.getNoteById(id)?.title)

        dao.delete(note.copy(id = id, title = "Updated"))
        assertNull(dao.getNoteById(id))
        assertEquals(0, dao.getAllNotes().first().size)
    }
}
