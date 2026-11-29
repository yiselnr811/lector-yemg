package com.yemg.lector.export

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipInputStream

class DocxWriterTest {
    private fun entries(bytes: ByteArray): Map<String, String> {
        val m = LinkedHashMap<String, String>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { z ->
            var e = z.nextEntry
            while (e != null) { m[e.name] = String(z.readBytes(), Charsets.UTF_8); e = z.nextEntry }
        }
        return m
    }

    @Test fun containsRequiredParts() {
        val o = ByteArrayOutputStream(); DocxWriter.write(o, "Hola")
        assertEquals(setOf("[Content_Types].xml", "_rels/.rels", "word/document.xml"), entries(o.toByteArray()).keys)
    }

    @Test fun escapesXmlAndKeepsAccents() {
        val o = ByteArrayOutputStream(); DocxWriter.write(o, "a < b & c > d \"ñ\" áéíóú")
        val doc = entries(o.toByteArray())["word/document.xml"]!!
        assertTrue(doc.contains("a &lt; b &amp; c &gt; d"))
        assertTrue(doc.contains("áéíóú"))
    }

    @Test fun dropsInvalidXmlCharsAndBoldsPageMarkers() {
        val doc = DocxWriter.document("ok\u0001\u0002fin\n— Página 2 —\n\nfinal")
        assertTrue(doc.contains("okfin"))
        assertFalse(doc.contains("\u0001"))
        assertTrue(doc.contains("<w:b/>"))
        assertTrue(doc.contains("<w:p/>"))
    }
}
