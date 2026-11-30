package com.yemg.lector.export

import android.graphics.Color
import android.graphics.pdf.PdfDocument
import android.text.StaticLayout
import android.text.TextPaint
import java.io.OutputStream

/** PDF A4 con texto real (seleccionable y buscable). Pagina párrafo a párrafo para no agotar la memoria. */
object TextPdf {
    private const val W = 595
    private const val H = 842
    private const val MARGIN = 48

    fun write(out: OutputStream, text: String) {
        require(text.isNotBlank()) { "No hay texto" }
        val doc = PdfDocument()
        try {
            val paint = TextPaint().apply { color = Color.BLACK; textSize = 11f; isAntiAlias = true }
            val contentW = W - 2 * MARGIN
            val contentH = (H - 2 * MARGIN).toFloat()
            val gap = paint.textSize * 0.6f
            var page: PdfDocument.Page? = null
            var pageNo = 0
            var y = 0f
            fun newPage() {
                page?.let { doc.finishPage(it) }
                page = doc.startPage(PdfDocument.PageInfo.Builder(W, H, ++pageNo).create())
                y = 0f
            }
            for (para in text.replace("\r\n", "\n").split("\n")) {
                if (para.isBlank()) { y += gap; continue }
                val layout = StaticLayout.Builder.obtain(para, 0, para.length, paint, contentW).setLineSpacing(0f, 1.15f).build()
                var line = 0
                while (line < layout.lineCount) {
                    if (page == null || y >= contentH) newPage()
                    val top = layout.getLineTop(line)
                    var end = line
                    while (end < layout.lineCount && layout.getLineBottom(end) - top <= contentH - y) end++
                    if (end == line) { if (y == 0f) end = line + 1 else { newPage(); continue } }
                    val bottom = layout.getLineBottom(end - 1)
                    val c = page!!.canvas
                    c.save()
                    c.translate(MARGIN.toFloat(), MARGIN + y - top)
                    c.clipRect(0f, top.toFloat(), contentW.toFloat(), bottom.toFloat())
                    layout.draw(c)
                    c.restore()
                    y += (bottom - top).toFloat()
                    line = end
                }
                y += gap
            }
            page?.let { doc.finishPage(it) }
            check(pageNo > 0) { "No se generó ninguna página" }
            doc.writeTo(out)
        } finally { doc.close() }
    }
}
