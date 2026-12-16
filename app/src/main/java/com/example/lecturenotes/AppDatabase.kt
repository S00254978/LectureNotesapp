package com.example.lecturenotes

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.sync.Mutex

// This database currently has one table and starts at version 1.
@Database(entities = [StudyNote::class], version = 1, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    // Room supplies the DAO for reading and changing notes.
    abstract fun studyNoteDao(): StudyNoteDao

    companion object {
        // Share one database instance throughout the app.
        private var instance: AppDatabase? = null

        // Coordinate photo changes with the cleanup worker.
        val photoMutex = Mutex()

        // Only one thread may create the database at a time.
        @Synchronized
        fun getDatabase(context: Context): AppDatabase {
            // Return the existing database when it has already been created.
            val existingDatabase = instance
            if (existingDatabase != null) {
                return existingDatabase
            }

            // Use the application context so the database does not keep an activity alive.
            val appContext = context.applicationContext
            val builder = Room.databaseBuilder(
                appContext,
                AppDatabase::class.java,
                "lecture_notes_database"
            )
            val newDatabase = builder.build()

            // Remember the database for future calls.
            instance = newDatabase
            return newDatabase
        }
    }
}