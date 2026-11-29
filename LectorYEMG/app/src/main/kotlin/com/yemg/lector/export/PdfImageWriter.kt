package com.yemg.lector.export

import java.io.File
import java.io.OutputStream
import java.util.Locale

class PdfPageSpec(val jpeg: File, val widthPx: Int, val heightPx: Int, val words: List<OcrWord> = emptyList())

/**
 * PDF mínimo escrito a mano: incrusta el JPEG de cada página sin recomprimir (archivos pequeños, poca memoria)
 * y, si hay palabras OCR, añade una capa de texto invisible (modo de render 3) alineada con la imagen: PDF híbrido.
 */
object PdfImageWriter {
    private const val PAGE_W = 595
    private fun pageId(i: Int) = 5 + 3 * i
    private fun contId(i: Int) = 6 + 3 * i
    private fun imgId(i: Int) = 7 + 3 * i

    private class CountingOut(private val o: OutputStream) : OutputStream() {
        var count = 0L; private set
        override fun write(b: Int) { o.write(b); count++ }
        override fun write(b: ByteArray, off: Int, len: Int) { o.write(b, off, len); count += len }
        override fun flush() = o.flush()
        fun str(s: String) = write(s.toByteArray(Charsets.ISO_8859_1))
    }

    /** measure(texto, tamañoDeFuente) -> ancho aproximado en puntos. */
    fun write(out: OutputStream, pages: List<PdfPageSpec>, title: String, measure: (String, Float) -> Float) {
        require(pages.isNotEmpty()) { "No hay páginas" }
        val w = CountingOut(out)
        val offsets = LongArray(5 + pages.size * 3)
        fun obj(id: Int, body: String) { offsets[id] = w.count; w.str("$id 0 obj\n$body\nendobj\n") }

        w.str("%PDF-1.4\n")
        w.write(byteArrayOf('%'.code.toByte(), 0xE2.toByte(), 0xE3.toByte(), 0xCF.toByte(), 0xD3.toByte(), '\n'.code.toByte()))
        obj(1, "<< /Type /Catalog /Pages 2 0 R >>")
        obj(2, "<< /Type /Pages /Kids [ ${pages.indices.joinToString(" ") { "${pageId(it)} 0 R" }} ] /Count ${pages.size} >>")
        obj(3, "<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica /Encoding /WinAnsiEncoding >>")
        obj(4, "<< /Title ${pdfLiteral(title)} /Producer (LECTOR YEMG) >>")

        pages.forEachIndexed { i, p ->
            val k = PAGE_W.toDouble() / p.widthPx
            val pageH = Math.round(p.heightPx * k).toInt().coerceAtLeast(1)
            val content = buildContent(p, k, pageH, measure)
            obj(pageId(i), "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 $PAGE_W $pageH] " +
                "/Resources << /XObject << /Im0 ${imgId(i)} 0 R >> /Font << /F1 3 0 R >> /ProcSet [/PDF /Text /ImageC] >> " +
                "/Contents ${contId(i)} 0 R >>")
            offsets[contId(i)] = w.count
            w.str("${contId(i)} 0 obj\n<< /Length ${content.size} >>\nstream\n"); w.write(content); w.str("\nendstream\nendobj\n")
            offsets[imgId(i)] = w.count
            w.str("${imgId(i)} 0 obj\n<< /Type /XObject /Subtype /Image /Width ${p.widthPx} /Height ${p.heightPx} " +
                "/ColorSpace /DeviceRGB /BitsPerComponent 8 /Filter /DCTDecode /Length ${p.jpeg.length()} >>\nstream\n")
            p.jpeg.inputStream().use { it.copyTo(w) }
            w.str("\nendstream\nendobj\n")
        }

        val xrefPos = w.count
        val n = offsets.size
        w.str("xref\n0 $n\n0000000000 65535 f \n")
        for (id in 1 until n) w.str(String.format(Locale.US, "%010d 00000 n \n", offsets[id]))
        w.str("trailer\n<< /Size $n /Root 1 0 R /Info 4 0 R >>\nstartxref\n$xrefPos\n%%EOF\n")
        w.flush()
    }

    private fun buildContent(p: PdfPageSpec, k: Double, pageH: Int, measure: (String, Float) -> Float): ByteArray {
        val sb = StringBuilder("q $PAGE_W 0 0 $pageH 0 0 cm /Im0 Do Q\n")
        if (p.words.isNotEmpty()) {
            sb.append("BT 3 Tr\n")
            for (wd in p.words) {
                if (wd.text.isBlank()) continue
                val fs = ((wd.bottom - wd.top).coerceAtLeast(1) * k * 0.85).coerceIn(4.0, 72.0)
                val natural = measure(wd.text, fs.toFloat()).toDouble().coerceAtLeast(0.1)
                val tz = ((wd.right - wd.left) * k / natural * 100.0).coerceIn(10.0, 400.0)
                val x = wd.left * k
                val y = pageH - wd.bottom * k + fs * 0.2
                sb.append(String.format(Locale.US, "/F1 %.2f Tf %.1f Tz 1 0 0 1 %.2f %.2f Tm ", fs, tz, x, y))
                    .append(pdfLiteral(wd.text)).append(" Tj\n")
            }
            sb.append("ET\n")
        }
        return sb.toString().toByteArray(Charsets.ISO_8859_1)
    }

    /** Cadena literal PDF en WinAnsi (cubre acentos, ñ, ¿, ¡); lo no representable queda como '?'. */
    internal fun pdfLiteral(s: String): String {
        val sb = StringBuilder("(")
        for (b in s.toByteArray(charset("windows-1252"))) {
            val c = b.toInt() and 0xFF
            when {
                c == '('.code || c == ')'.code || c == '\\'.code -> sb.append('\\').append(c.toChar())
                c < 32 || c > 126 -> sb.append(String.format(Locale.US, "\\%03o", c))
                else -> sb.append(c.toChar())
            }
        }
        return sb.append(")").toString()
    }
}
