package com.yemg.lector.export

data class OcrWord(val text: String, val left: Int, val top: Int, val right: Int, val bottom: Int)

/** Lee la salida hOCR de Tesseract y devuelve cada palabra con su recuadro en píxeles de la imagen. */
object HocrParser {
    private val word = Regex(
        """<span[^>]*class=['"]ocrx_word['"][^>]*title=['"]bbox (\d+) (\d+) (\d+) (\d+)[^'"]*['"][^>]*>(.*?)</span>""",
        RegexOption.DOT_MATCHES_ALL)
    private val tag = Regex("<[^>]+>")

    fun parse(hocr: String): List<OcrWord> = word.findAll(hocr).mapNotNull { m ->
        val (l, t, r, b) = m.groupValues.drop(1).take(4).map { it.toInt() }
        val txt = decode(tag.replace(m.groupValues[5], "")).trim()
        if (txt.isEmpty()) null else OcrWord(txt, l, t, r, b)
    }.toList()

    private fun decode(s: String) = s.replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"")
        .replace("&#39;", "'").replace("&apos;", "'").replace("&amp;", "&")
}
