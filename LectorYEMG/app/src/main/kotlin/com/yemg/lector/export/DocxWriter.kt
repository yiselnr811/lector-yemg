package com.yemg.lector.export

import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

object DocxWriter {
    fun write(out: OutputStream, text: String) {
        ZipOutputStream(out).use { z ->
            fun entry(name: String, content: String) {
                z.putNextEntry(ZipEntry(name)); z.write(content.toByteArray(Charsets.UTF_8)); z.closeEntry()
            }
            entry("[Content_Types].xml",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types"><Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Default Extension="xml" ContentType="application/xml"/><Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/></Types>""")
            entry("_rels/.rels",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/></Relationships>""")
            entry("word/document.xml", document(text))
        }
    }

    internal fun document(text: String): String {
        val sb = StringBuilder("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?><w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"><w:body>""")
        for (line in text.replace("\r\n", "\n").split("\n")) {
            if (line.isEmpty()) { sb.append("<w:p/>"); continue }
            val bold = if (line.startsWith("— Página")) "<w:rPr><w:b/></w:rPr>" else ""
            sb.append("<w:p><w:r>").append(bold).append("""<w:t xml:space="preserve">""").append(esc(line)).append("</w:t></w:r></w:p>")
        }
        sb.append("""<w:sectPr><w:pgSz w:w="11906" w:h="16838"/><w:pgMar w:top="1134" w:right="1134" w:bottom="1134" w:left="1134" w:header="709" w:footer="709" w:gutter="0"/></w:sectPr></w:body></w:document>""")
        return sb.toString()
    }

    private fun esc(s: String): String {
        val sb = StringBuilder()
        for (c in s) {
            when {
                c == '&' -> sb.append("&amp;"); c == '<' -> sb.append("&lt;"); c == '>' -> sb.append("&gt;")
                c == '"' -> sb.append("&quot;"); c == '\'' -> sb.append("&apos;")
                c == '\t' || (c >= ' ' && c != '\uFFFE' && c != '\uFFFF') -> sb.append(c)
                else -> { /* carácter no válido en XML 1.0 */ }
            }
        }
        return sb.toString()
    }
}
