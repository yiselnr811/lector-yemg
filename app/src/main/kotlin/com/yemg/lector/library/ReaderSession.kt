package com.yemg.lector.library

import android.content.Context
import com.yemg.lector.audio.ReaderEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.takeWhile
import kotlinx.coroutines.launch

object Snippet {
    /** Fragmento corto del texto a partir de una posición, para etiquetar marcadores. */
    fun at(text: String, offset: Int, max: Int = 60): String {
        if (text.isEmpty()) return ""
        val s = offset.coerceIn(0, text.length - 1)
        val raw = text.substring(s, minOf(text.length, s + max + 1))
        val flat = raw.replace(Regex("\\s+"), " ").trim()
        return if (raw.length > max) flat.take(max).trimEnd() + "…" else flat
    }
}

/**
 * Enlaza el lector en voz alta con un libro de la biblioteca: guarda el progreso mientras se lee
 * y permite marcadores/notas. Termina sola si el lector carga otro documento.
 */
object ReaderSession {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val _book = MutableStateFlow<Long?>(null)
    val book: StateFlow<Long?> = _book.asStateFlow()
    private var text = ""
    private var job: Job? = null

    fun open(context: Context, bookId: Long, title: String, content: String, offset: Int) {
        val repo = LibraryRepository.get(context)
        job?.cancel()
        text = content
        ReaderEngine.load(title, content)
        if (offset > 0) ReaderEngine.seekToOffset(offset)
        _book.value = bookId
        val docId = ReaderEngine.state.value.docId
        job = scope.launch {
            repo.recordOpen(bookId)
            var lastTime = 0L
            var lastPos = -1
            ReaderEngine.state.takeWhile { it.docId == docId }.collect { st ->
                val now = System.currentTimeMillis()
                if (st.position != lastPos && (now - lastTime > 3000 || !st.speaking)) {
                    repo.saveProgress(bookId, st.position)
                    lastPos = st.position; lastTime = now
                }
            }
            if (_book.value == bookId) _book.value = null   // el lector pasó a otro documento
        }
    }

    suspend fun addBookmark(context: Context, position: Int) {
        val id = _book.value ?: return
        LibraryRepository.get(context).addBookmark(id, position, Snippet.at(text, position).ifBlank { "Marcador" })
    }

    suspend fun addNote(context: Context, position: Int, body: String) {
        val id = _book.value ?: return
        if (body.isNotBlank()) LibraryRepository.get(context).addNote(id, position, body)
    }
}
