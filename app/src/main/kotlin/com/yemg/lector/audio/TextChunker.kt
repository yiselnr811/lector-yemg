package com.yemg.lector.audio

data class Chunk(val start: Int, val end: Int)

/** Parte un texto largo en fragmentos de lectura (frases agrupadas) sin perder ni reordenar nada. */
object TextChunker {
    fun split(text: String, maxLen: Int = 450): List<Chunk> {
        val out = ArrayList<Chunk>()
        val n = text.length
        var i = 0
        while (i < n) {
            while (i < n && text[i].isWhitespace()) i++
            if (i >= n) break
            var end = minOf(n, i + maxLen)
            if (end < n) {
                val window = text.substring(i, end)
                var cut = window.lastIndexOf("\n\n")
                if (cut < maxLen / 3) cut = lastSentenceEnd(window)
                if (cut < maxLen / 3) cut = window.lastIndexOf(' ')
                if (cut > 0) end = i + cut + 1
            }
            var e = end
            while (e > i && text[e - 1].isWhitespace()) e--
            if (e > i) out.add(Chunk(i, e))
            i = end
        }
        return out
    }

    private fun lastSentenceEnd(w: String): Int {
        var best = -1
        for (k in w.indices) {
            val c = w[k]
            if ((c == '.' || c == '!' || c == '?' || c == '…' || c == '\n') && (k + 1 >= w.length || w[k + 1].isWhitespace())) best = k
        }
        return best
    }
}
