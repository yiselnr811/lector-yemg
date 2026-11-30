package com.yemg.lector.export

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File

class PdfImageWriterTest {
    private val measure: (String, Float) -> Float = { t, fs -> t.length * fs * 0.5f }

    private fun build(words: List<OcrWord>): String {
        val jpg = File.createTempFile("page", ".jpg").apply { writeBytes("JPEGDATA".toByteArray()); deleteOnExit() }
        val out = ByteArrayOutputStream()
        PdfImageWriter.write(out, listOf(PdfPageSpec(jpg, 1000, 1400, words), PdfPageSpec(jpg, 800, 800)), "Título ñ (1)", measure)
        return String(out.toByteArray(), Charsets.ISO_8859_1)
    }

    @Test fun structureAndXrefAreValid() {
        val pdf = build(listOf(OcrWord("Hola", 100, 100, 200, 140)))
        assertTrue(pdf.startsWith("%PDF-1.4"))
        assertTrue(pdf.endsWith("%%EOF\n"))
        assertTrue(pdf.contains("/Count 2"))
        val xrefPos = pdf.substringAfterLast("startxref\n").substringBefore("\n").trim().toInt()
        assertTrue(pdf.startsWith("xref", xrefPos))
        val size = Regex("xref\n0 (\\d+)\n").find(pdf, xrefPos)!!.groupValues[1].toInt()
        assertEquals(5 + 2 * 3, size)
        val entries = pdf.substring(xrefPos).lines().drop(2).take(size).drop(1)  // sin la entrada libre
        entries.forEachIndexed { i, line ->
            val id = i + 1
            val off = line.substring(0, 10).toInt()
            assertTrue("objeto $id", pdf.startsWith("$id 0 obj", off))
        }
    }

    @Test fun hybridHasInvisibleTextLayerAndEscapes() {
        val pdf = build(listOf(OcrWord("Hola", 100, 100, 200, 140), OcrWord("a(b)ñ", 210, 100, 300, 140)))
        assertTrue(pdf.contains("3 Tr"))
        assertTrue(pdf.contains("(Hola) Tj"))
        assertTrue(pdf.contains("(a\\(b\\)\\361) Tj"))   // ñ en WinAnsi = octal 361
    }

    @Test fun imageOnlyHasNoTextLayer() = assertTrue(!build(emptyList()).contains("3 Tr"))

    @Test fun pageHeightKeepsAspectRatio() {
        val pdf = build(emptyList())
        assertTrue(pdf.contains("/MediaBox [0 0 595 833]"))   // 595 * 1400/1000
        assertTrue(pdf.contains("/MediaBox [0 0 595 595]"))
    }
}
