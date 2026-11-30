package com.yemg.lector.library

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.yemg.lector.ScanViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File

/** Metadatos en Room; páginas (JPEG) y texto en filesDir/library/<id>/ . Todo local, sin red. */
class LibraryRepository private constructor(private val context: Context) {
    private val dao = LibraryDb.get(context).dao()
    private val root = File(context.filesDir, "library").apply { mkdirs() }
    private fun dir(id: Long) = File(root, id.toString())

    companion object {
        @Volatile private var inst: LibraryRepository? = null
        fun get(context: Context): LibraryRepository = inst ?: synchronized(this) {
            inst ?: LibraryRepository(context.applicationContext).also { inst = it }
        }
    }

    // ---- consultas ----
    fun books(): Flow<List<BookEntity>> = dao.books()
    fun favorites(): Flow<List<BookEntity>> = dao.favorites()
    fun search(q: String): Flow<List<BookEntity>> = dao.search(q.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_"))
    fun bookFlow(id: Long): Flow<BookEntity?> = dao.bookFlow(id)
    fun bookmarks(id: Long): Flow<List<BookmarkEntity>> = dao.bookmarks(id)
    fun notes(id: Long): Flow<List<NoteEntity>> = dao.notes(id)
    fun history(): Flow<List<HistoryRow>> = dao.history()
    suspend fun book(id: Long): BookEntity? = dao.book(id)

    // ---- libros ----
    suspend fun saveBook(title: String, author: String, pages: List<File>, text: String): Long = withContext(Dispatchers.IO) {
        val id = dao.insert(BookEntity(title = title.trim().ifBlank { "Sin título" }, author = author.trim(),
            createdAt = System.currentTimeMillis(), pageCount = pages.size, textLength = text.length))
        try {
            val d = dir(id).apply { mkdirs() }
            pages.forEachIndexed { i, f -> f.copyTo(File(d, "page_%04d.jpg".format(i + 1)), overwrite = true) }
            if (text.isNotEmpty()) File(d, "text.txt").writeText(text)
            if (pages.isNotEmpty()) dao.setCover(id, makeCover(File(d, "page_0001.jpg"), File(d, "cover.jpg")))
        } catch (e: Exception) { deleteBook(id); throw e }
        id
    }

    private fun makeCover(src: File, dst: File): String? {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(src.path, o)
        var s = 1
        while (o.outWidth / s > 600 || o.outHeight / s > 600) s *= 2
        val b = BitmapFactory.decodeFile(src.path, BitmapFactory.Options().apply { inSampleSize = s }) ?: return null
        dst.outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 85, it) }
        b.recycle()
        return dst.path
    }

    suspend fun deleteBook(id: Long) = withContext(Dispatchers.IO) { dao.deleteBook(id); dir(id).deleteRecursively(); Unit }
    suspend fun setFavorite(id: Long, fav: Boolean) = dao.setFavorite(id, fav)
    suspend fun updateMeta(id: Long, title: String, author: String) = dao.setMeta(id, title.trim().ifBlank { "Sin título" }, author.trim())

    suspend fun loadText(id: Long): String = withContext(Dispatchers.IO) {
        File(dir(id), "text.txt").takeIf { it.exists() }?.readText() ?: ""
    }

    suspend fun saveText(id: Long, text: String) = withContext(Dispatchers.IO) {
        dir(id).mkdirs()
        File(dir(id), "text.txt").writeText(text)
        dao.setTextLength(id, text.length)
    }

    suspend fun pageFiles(id: Long): List<File> = withContext(Dispatchers.IO) {
        dir(id).listFiles { f -> f.name.startsWith("page_") }?.sortedBy { it.name } ?: emptyList()
    }

    /** Copia páginas y texto a la sesión actual para poder hacer OCR de nuevo o exportar. */
    suspend fun restoreToSession(bookId: Long, vm: ScanViewModel): Int {
        val pages = pageFiles(bookId)
        val text = loadText(bookId)
        val scans = vm.pages.firstOrNull()?.parentFile ?: File(context.filesDir, "scans")
        val copies = withContext(Dispatchers.IO) {
            scans.mkdirs()
            val stamp = System.currentTimeMillis()
            pages.mapIndexed { i, f -> f.copyTo(File(scans, "page_${stamp + i}.jpg"), overwrite = true) }
        }
        copies.forEach { vm.pages.add(it) }
        vm.ocrText = text
        return copies.size
    }

    // ---- progreso, marcadores, notas, historial ----
    suspend fun saveProgress(id: Long, offset: Int) = dao.setProgress(id, offset)
    suspend fun addBookmark(bookId: Long, offset: Int, label: String) =
        dao.insertBookmark(BookmarkEntity(bookId = bookId, charOffset = offset, label = label, createdAt = System.currentTimeMillis()))
    suspend fun deleteBookmark(id: Long) = dao.deleteBookmark(id)
    suspend fun addNote(bookId: Long, offset: Int, body: String) =
        dao.insertNote(NoteEntity(bookId = bookId, charOffset = offset, body = body.trim(), createdAt = System.currentTimeMillis()))
    suspend fun updateNote(id: Long, body: String) = dao.updateNote(id, body.trim())
    suspend fun deleteNote(id: Long) = dao.deleteNote(id)

    suspend fun recordOpen(id: Long) {
        val now = System.currentTimeMillis()
        dao.touch(id, now)
        dao.insertHistory(HistoryEntity(bookId = id, kind = "opened", happenedAt = now))
        dao.trimHistory()
    }
    suspend fun clearHistory() = dao.clearHistory()
}
