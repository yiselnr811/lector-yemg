package com.yemg.lector.export

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Paint
import android.graphics.Typeface
import android.net.Uri
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

enum class ExportKind(val ext: String, val mime: String) {
    PDF_IMAGES("pdf", "application/pdf"),
    PDF_TEXT("pdf", "application/pdf"),
    PDF_HYBRID("pdf", "application/pdf"),
    TXT("txt", "text/plain"),
    DOCX("docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document")
}

data class ExportState(
    val busy: Boolean = false, val status: String = "", val done: String? = null,
    val error: String? = null, val lastUri: Uri? = null, val mime: String? = null
)

object ExportController {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val _state = MutableStateFlow(ExportState())
    val state: StateFlow<ExportState> = _state.asStateFlow()

    fun clear() { if (!_state.value.busy) _state.value = ExportState() }

    fun export(context: Context, gate: () -> Unit, kind: ExportKind, uri: Uri,
               pages: List<File>, text: String, lang: String) {
        val app = context.applicationContext
        try { gate() } catch (e: SecurityException) { _state.value = ExportState(error = "Licencia no válida"); return }
        if (_state.value.busy) return
        _state.value = ExportState(busy = true, status = "Preparando…")
        scope.launch {
            try {
                app.contentResolver.openOutputStream(uri, "w")!!.buffered().use { out ->
                    when (kind) {
                        ExportKind.PDF_IMAGES -> {
                            _state.update { it.copy(status = "Creando PDF…") }
                            PdfImageWriter.write(out, pages.map { spec(it, emptyList()) }, "Escaneo LECTOR YEMG", measurer())
                        }
                        ExportKind.PDF_HYBRID -> {
                            val specs = WordOcr.recognize(app, pages, lang) { i ->
                                _state.update { it.copy(status = "OCR página ${i + 1} de ${pages.size}…") }
                            }
                            _state.update { it.copy(status = "Creando PDF…") }
                            PdfImageWriter.write(out, specs, "Escaneo LECTOR YEMG", measurer())
                        }
                        ExportKind.PDF_TEXT -> { _state.update { it.copy(status = "Creando PDF…") }; TextPdf.write(out, text) }
                        ExportKind.TXT -> { require(text.isNotBlank()) { "No hay texto" }; out.write(text.toByteArray(Charsets.UTF_8)) }
                        ExportKind.DOCX -> { require(text.isNotBlank()) { "No hay texto" }; DocxWriter.write(out, text) }
                    }
                }
                _state.value = ExportState(done = "Archivo guardado.", lastUri = uri, mime = kind.mime)
            } catch (e: Exception) {
                _state.value = ExportState(error = "No se pudo exportar: ${e.message}")
            }
        }
    }

    private fun spec(f: File, words: List<OcrWord>): PdfPageSpec {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(f.path, o)
        require(o.outWidth > 0 && o.outHeight > 0) { "Imagen ilegible: ${f.name}" }
        return PdfPageSpec(f, o.outWidth, o.outHeight, words)
    }

    private fun measurer(): (String, Float) -> Float {
        val paint = Paint().apply { typeface = Typeface.SANS_SERIF }
        return { t, fs -> paint.textSize = fs; paint.measureText(t) }
    }
}
