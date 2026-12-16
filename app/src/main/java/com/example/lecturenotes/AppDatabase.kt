package com.example.lecturenotes

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.sync.Mutex

@Database(entities = [StudyNote::class], version = 1, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun studyNoteDao(): StudyNoteDao

    companion object {
        private var instance: AppDatabase? = null

        // Stops cleanup and form saving from editing photo paths at the same time
        val photoMutex = Mutex()

        @Synchronized
        fun getDatabase(context: Context): AppDatabase {
            val current = instance
            if (current != null) {
                return current
            }

            val db = Room.databaseBuilder(
                context.applicationContext,
                AppDatabase::class.java,
                "lecture_notes_database"
            ).build()
            instance = db
            return db
        }
    }
}
