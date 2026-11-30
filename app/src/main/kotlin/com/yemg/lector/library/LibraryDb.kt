package com.yemg.lector.library

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

/** Base de datos local de la biblioteca. Nunca se usa migración destructiva: son datos del usuario. */
@Database(entities = [BookEntity::class, BookmarkEntity::class, NoteEntity::class, HistoryEntity::class],
    version = 1, exportSchema = false)
abstract class LibraryDb : RoomDatabase() {
    abstract fun dao(): LibraryDao

    companion object {
        @Volatile private var inst: LibraryDb? = null
        fun get(context: Context): LibraryDb = inst ?: synchronized(this) {
            inst ?: Room.databaseBuilder(context.applicationContext, LibraryDb::class.java, "library.db")
                .build().also { inst = it }
        }
    }
}
