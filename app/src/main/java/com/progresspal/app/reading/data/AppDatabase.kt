package com.progresspal.app.reading.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters

@Database(entities = [Book::class, PageVisit::class], version = 1, exportSchema = false)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun bookDao(): BookDao

    companion object {
        fun build(context: Context, name: String = "reading_tracker.db"): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, name).build()
    }
}
