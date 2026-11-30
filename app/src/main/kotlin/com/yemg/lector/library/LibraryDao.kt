package com.yemg.lector.library

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface LibraryDao {
    // ---- libros ----
    @Query("SELECT * FROM books ORDER BY createdAt DESC") fun books(): Flow<List<BookEntity>>
    @Query("SELECT * FROM books WHERE favorite = 1 ORDER BY title COLLATE NOCASE") fun favorites(): Flow<List<BookEntity>>
    @Query("SELECT * FROM books WHERE title LIKE '%' || :q || '%' ESCAPE '\\' OR author LIKE '%' || :q || '%' ESCAPE '\\' ORDER BY createdAt DESC")
    fun search(q: String): Flow<List<BookEntity>>
    @Query("SELECT * FROM books WHERE id = :id") fun bookFlow(id: Long): Flow<BookEntity?>
    @Query("SELECT * FROM books WHERE id = :id") suspend fun book(id: Long): BookEntity?
    @Insert suspend fun insert(b: BookEntity): Long
    @Query("DELETE FROM books WHERE id = :id") suspend fun deleteBook(id: Long)
    @Query("UPDATE books SET favorite = :fav WHERE id = :id") suspend fun setFavorite(id: Long, fav: Boolean)
    @Query("UPDATE books SET title = :title, author = :author WHERE id = :id") suspend fun setMeta(id: Long, title: String, author: String)
    @Query("UPDATE books SET progress = :p WHERE id = :id") suspend fun setProgress(id: Long, p: Int)
    @Query("UPDATE books SET lastOpenedAt = :t WHERE id = :id") suspend fun touch(id: Long, t: Long)
    @Query("UPDATE books SET coverPath = :path WHERE id = :id") suspend fun setCover(id: Long, path: String?)
    @Query("UPDATE books SET textLength = :len, progress = MIN(progress, :len) WHERE id = :id") suspend fun setTextLength(id: Long, len: Int)

    // ---- marcadores ----
    @Query("SELECT * FROM bookmarks WHERE bookId = :bookId ORDER BY charOffset") fun bookmarks(bookId: Long): Flow<List<BookmarkEntity>>
    @Insert suspend fun insertBookmark(b: BookmarkEntity): Long
    @Query("DELETE FROM bookmarks WHERE id = :id") suspend fun deleteBookmark(id: Long)

    // ---- notas ----
    @Query("SELECT * FROM notes WHERE bookId = :bookId ORDER BY charOffset") fun notes(bookId: Long): Flow<List<NoteEntity>>
    @Insert suspend fun insertNote(n: NoteEntity): Long
    @Query("UPDATE notes SET body = :body WHERE id = :id") suspend fun updateNote(id: Long, body: String)
    @Query("DELETE FROM notes WHERE id = :id") suspend fun deleteNote(id: Long)

    // ---- historial ----
    @Query("SELECT h.id AS id, h.bookId AS bookId, b.title AS title, h.kind AS kind, h.happenedAt AS happenedAt " +
        "FROM history h INNER JOIN books b ON b.id = h.bookId ORDER BY h.happenedAt DESC LIMIT 100")
    fun history(): Flow<List<HistoryRow>>
    @Insert suspend fun insertHistory(h: HistoryEntity): Long
    @Query("DELETE FROM history WHERE id NOT IN (SELECT id FROM history ORDER BY happenedAt DESC LIMIT 200)") suspend fun trimHistory()
    @Query("DELETE FROM history") suspend fun clearHistory()
}
