package com.yemg.lector

import android.app.Application
import android.graphics.Bitmap
import android.graphics.PointF
import androidx.compose.runtime.*
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.yemg.lector.ocr.OcrEngine
import com.yemg.lector.scan.DocumentProcessor
import com.yemg.lector.scan.PageFilter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class ScanViewModel(app: Application) : AndroidViewModel(app) {
    /** La activity lo enlaza con LicenseManager.requireLicensed(). */
    var gate: () -> Unit = { throw SecurityException("Licencia no válida") }

    private val dir = File(app.filesDir, "scans").apply { mkdirs() }
    val pages = mutableStateListOf<File>().also { l ->
        l.addAll(dir.listFiles { f -> f.extension == "jpg" }?.sortedBy { it.name } ?: emptyList())
    }

    var captured by mutableStateOf<Bitmap?>(null); private set
    var corners by mutableStateOf<List<PointF>>(emptyList())
    var preview by mutableStateOf<Bitmap?>(null); private set
    private var base: Bitmap? = null
    var rotation by mutableIntStateOf(0); private set
    var filter by mutableStateOf(PageFilter.ENHANCED); private set
    var busy by mutableStateOf(false); private set
    var message by mutableStateOf<String?>(null)

    val ocr = OcrEngine(app)
    var ocrText by mutableStateOf("")
    var ocrBusy by mutableStateOf(false); private set
    var ocrStatus by mutableStateOf("")

    private fun allowed(): Boolean =
        try { gate(); true } catch (e: SecurityException) { message = "Licencia no válida"; false }

    fun startCrop(bmp: Bitmap, c: List<PointF>) {
        captured = bmp; corners = c; preview = null; base = null; rotation = 0
    }

    fun applyCrop() {
        if (!allowed()) return
        val src = captured ?: return
        val c = corners
        busy = true
        viewModelScope.launch(Dispatchers.Default) {
            val w = DocumentProcessor.warp(src, c)
            val p = DocumentProcessor.enhance(w, filter)
            withContext(Dispatchers.Main) { base = w; rotation = 0; preview = p; busy = false }
        }
    }

    fun rotate(delta: Int) { rotation = (rotation + delta + 360) % 360; refresh() }
    fun updateFilter(f: PageFilter) { filter = f; refresh() }

    private fun refresh() {
        val b = base ?: return
        val rot = rotation; val f = filter
        busy = true
        viewModelScope.launch(Dispatchers.Default) {
            val p = DocumentProcessor.enhance(DocumentProcessor.rotate(b, rot), f)
            withContext(Dispatchers.Main) { preview = p; busy = false }
        }
    }

    fun backToCrop() { preview = null; base = null }

    fun savePage(onDone: () -> Unit) {
        if (!allowed()) return
        val p = preview ?: return
        busy = true
        viewModelScope.launch(Dispatchers.IO) {
            val f = File(dir, "page_${System.currentTimeMillis()}.jpg")
            f.outputStream().use { p.compress(Bitmap.CompressFormat.JPEG, 92, it) }
            withContext(Dispatchers.Main) { pages.add(f); discardCurrent(); busy = false; onDone() }
        }
    }

    fun discardCurrent() { captured = null; preview = null; base = null; corners = emptyList(); rotation = 0 }

    fun deletePage(f: File) { f.delete(); pages.remove(f) }

    fun runOcr(lang: String) {
        if (!allowed() || ocrBusy || pages.isEmpty()) return
        val files = pages.toList()
        ocrBusy = true; ocrText = ""; ocrStatus = "Preparando OCR…"
        viewModelScope.launch(Dispatchers.Default) {
            try {
                val texts = ocr.recognize(files, lang) { i ->
                    viewModelScope.launch(Dispatchers.Main) { ocrStatus = "Página ${i + 1} de ${files.size}…" }
                }
                val out = texts.mapIndexed { i, t ->
                    (if (files.size > 1) "— Página ${i + 1} —\n" else "") + t.trim()
                }.joinToString("\n\n")
                withContext(Dispatchers.Main) { ocrText = out; ocrStatus = "Listo" }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) { ocrStatus = "Error: ${e.message}" }
            } finally {
                withContext(Dispatchers.Main) { ocrBusy = false }
            }
        }
    }
}
