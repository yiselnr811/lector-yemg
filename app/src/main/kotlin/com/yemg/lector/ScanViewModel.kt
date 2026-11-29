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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class ScanViewModel(app: Application) : AndroidViewModel(app) {

    var gate: () -> Unit = {
        throw SecurityException("Licencia no válida")
    }

    private val dir = File(app.filesDir, "scans").apply { mkdirs() }

    val pages = mutableStateListOf<File>().also { list ->
        list.addAll(
            dir.listFiles { f -> f.extension == "jpg" }
                ?.sortedBy { it.name } ?: emptyList()
        )
    }

    var captured by mutableStateOf<Bitmap?>(null)
        private set

    var corners by mutableStateOf<List<PointF>>(emptyList())

    var preview by mutableStateOf<Bitmap?>(null)
        private set

    private var base: Bitmap? = null

    private var renderJob: Job? = null
    private var ocrJob: Job? = null
    private var renderVersion = 0

    var rotation by mutableIntStateOf(0)
        private set

    var filter by mutableStateOf(PageFilter.ENHANCED)
        private set

    var busy by mutableStateOf(false)
        private set

    var message by mutableStateOf<String?>(null)

    val ocr = OcrEngine(app)

    var ocrText by mutableStateOf("")
    var ocrBusy by mutableStateOf(false)
        private set

    var ocrStatus by mutableStateOf("")

    private fun allowed(): Boolean =
        try {
            gate()
            true
        } catch (e: SecurityException) {
            message = "Licencia no válida"
            false
        }

    private fun cancelRender() {
        renderVersion++
        renderJob?.cancel()
        renderJob = null
        busy = false
    }

    fun startCrop(bmp: Bitmap, c: List<PointF>) {
        cancelRender()
        captured = bmp
        corners = c
        preview = null
        base = null
        rotation = 0
        message = null
    }

    fun applyCrop() {
        if (!allowed() || busy) return

        val src = captured ?: return
        val selectedCorners = corners.toList()
        val selectedFilter = filter

        cancelRender()
        val version = renderVersion
        busy = true
        message = null

        renderJob = viewModelScope.launch {
            try {
                val result = withContext(Dispatchers.Default) {
                    val warped = DocumentProcessor.warp(src, selectedCorners)
                    val processed = DocumentProcessor.enhance(warped, selectedFilter)
                    warped to processed
                }

                if (version == renderVersion) {
                    base = result.first
                    preview = result.second
                    rotation = 0
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                message = "Error al procesar la página: ${e.message}"
            } finally {
                if (version == renderVersion) {
                    busy = false
                    renderJob = null
                }
            }
        }
    }

    fun rotate(delta: Int) {
        rotation = (rotation + delta + 360) % 360
        refresh()
    }

    fun updateFilter(f: PageFilter) {
        if (filter == f) return
        filter = f
        refresh()
    }

    private fun refresh() {
        val source = base ?: return

        cancelRender()
        val version = renderVersion
        val selectedRotation = rotation
        val selectedFilter = filter

        busy = true

        renderJob = viewModelScope.launch {
            try {
                val result = withContext(Dispatchers.Default) {
                    val rotated = DocumentProcessor.rotate(source, selectedRotation)
                    val processed = DocumentProcessor.enhance(rotated, selectedFilter)
                    processed
                }

                if (version == renderVersion) {
                    preview = result
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                message = "Error al actualizar la imagen: ${e.message}"
            } finally {
                if (version == renderVersion) {
                    busy = false
                    renderJob = null
                }
            }
        }
    }

    fun backToCrop() {
        cancelRender()
        preview = null
        base = null
        rotation = 0
    }

    fun savePage(onDone: () -> Unit) {
        if (!allowed() || busy) return

        val bitmap = preview ?: return
        busy = true
        message = null

        viewModelScope.launch {
            try {
                val file = withContext(Dispatchers.IO) {
                    val destination = File(
                        dir,
                        "page_${System.currentTimeMillis()}.jpg"
                    )

                    destination.outputStream().buffered().use { output ->
                        check(
                            bitmap.compress(Bitmap.CompressFormat.JPEG, 92, output)
                        ) { "No se pudo guardar la imagen" }
                    }

                    destination
                }

                pages.add(file)
                discardCurrent()
                onDone()
            } catch (e: Exception) {
                message = "Error al guardar: ${e.message}"
            } finally {
                busy = false
            }
        }
    }

    fun discardCurrent() {
        cancelRender()
        captured = null
        preview = null
        base = null
        corners = emptyList()
        rotation = 0
    }

    fun deletePage(file: File) {
        if (file.delete()) {
            pages.remove(file)
        } else {
            message = "No se pudo eliminar la página"
        }
    }

    fun runOcr(lang: String) {
        if (!allowed() || ocrBusy || pages.isEmpty()) return

        val files = pages.toList()

        ocrBusy = true
        ocrText = ""
        ocrStatus = "Preparando OCR…"

        ocrJob = viewModelScope.launch {
            try {
                val texts = withContext(Dispatchers.Default) {
                    ocr.recognize(files, lang) { index ->
                        viewModelScope.launch(Dispatchers.Main) {
                            if (ocrBusy) {
                                ocrStatus = "Página ${index + 1} de ${files.size}…"
                            }
                        }
                    }
                }

                val output = texts.mapIndexed { index, text ->
                    (if (files.size > 1) "— Página ${index + 1} —\n" else "") +
                        text.trim()
                }.joinToString("\n\n")

                ocrText = output
                ocrStatus = "Listo"
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                ocrStatus = "Error: ${e.message}"
            } finally {
                ocrBusy = false
                ocrJob = null
            }
        }
    }

    override fun onCleared() {
        cancelRender()
        ocrJob?.cancel()
        super.onCleared()
    }
}
