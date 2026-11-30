package com.yemg.lector.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TextChunkerTest {
    private fun strip(s: String) = s.filter { !it.isWhitespace() }
    private fun join(t: String, c: List<Chunk>) = c.joinToString("") { t.substring(it.start, it.end) }

    @Test fun emptyTextGivesNoChunks() = assertTrue(TextChunker.split("").isEmpty())

    @Test fun shortTextIsOneChunk() {
        val t = "Hola mundo. Esto es una prueba."
        val c = TextChunker.split(t)
        assertEquals(1, c.size)
        assertEquals(t, t.substring(c[0].start, c[0].end))
    }

    @Test fun longTextIsLosslessOrderedAndBounded() {
        val t = (1..400).joinToString(" ") { "Frase número $it termina aquí." }
        val c = TextChunker.split(t, 450)
        assertTrue(c.size > 1)
        assertTrue(c.all { it.end - it.start <= 450 })
        for (i in 1 until c.size) assertTrue(c[i].start >= c[i - 1].end)
        assertEquals(strip(t), strip(join(t, c)))
    }

    @Test fun textWithoutSpacesStillAdvances() {
        val t = "a".repeat(2000)
        assertEquals(strip(t), strip(join(t, TextChunker.split(t, 450))))
    }

    @Test fun prefersCuttingAtSentenceEnd() {
        val t = (1..100).joinToString(" ") { "Oración completa número $it." }
        val c = TextChunker.split(t, 450)
        assertEquals('.', t[c[0].end - 1])
    }
}
