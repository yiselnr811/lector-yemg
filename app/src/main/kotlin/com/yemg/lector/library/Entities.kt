package com.yemg.lector.library

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

// Ojo: no usar OFFSET / TEXT / ACTION como nombres de columna (palabras SQL).

@Entity(tableName = "books")
data class BookEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val author: String = "",
    val createdAt: Long,
    val lastOpenedAt: Long = 0,
    val pageCount: Int = 0,
    val textLength: Int = 0,
    val favorite: Boolean = false,
    val progress: Int = 0,          // posición de lectura (carácter)
    val coverPath: String? = null
)

@Entity(
    tableName = "bookmarks",
    foreignKeys = [ForeignKey(BookEntity::class, ["id"], ["bookId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("bookId")]
)
data class BookmarkEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val bookId: Long, val charOffset: Int, val label: String, val createdAt: Long
)

@Entity(
    tableName = "notes",
    foreignKeys = [ForeignKey(BookEntity::class, ["id"], ["bookId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("bookId")]
)
data class NoteEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val bookId: Long, val charOffset: Int, val body: String, val createdAt: Long
)

@Entity(
    tableName = "history",
    foreignKeys = [ForeignKey(BookEntity::class, ["id"], ["bookId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("bookId")]
)
data class HistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val bookId: Long, val kind: String, val happenedAt: Long
)

data class HistoryRow(val id: Long, val bookId: Long, val title: String, val kind: String, val happenedAt: Long)
