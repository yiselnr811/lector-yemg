package com.yemg.lector.export

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HocrParserTest {
    private val sample = """
        <div class='ocr_page'><span class='ocr_line' title='bbox 10 20 200 40'>
        <span class='ocrx_word' id='word_1_1' title='bbox 10 20 60 40; x_wconf 95'>Hola</span>
        <span class='ocrx_word' id='word_1_2' title='bbox 70 20 130 40; x_wconf 90'><strong>mundo</strong></span>
        <span class='ocrx_word' id='word_1_3' title='bbox 140 20 200 40; x_wconf 80'>Tom &amp; Jerry</span>
        </span></div>""".trimIndent()

    @Test fun parsesWordsAndBoxes() {
        val w = HocrParser.parse(sample)
        assertEquals(3, w.size)
        assertEquals(OcrWord("Hola", 10, 20, 60, 40), w[0])
        assertEquals("mundo", w[1].text)
        assertEquals(130, w[1].right)
    }

    @Test fun decodesEntitiesAndStripsTags() = assertEquals("Tom & Jerry", HocrParser.parse(sample)[2].text)

    @Test fun emptyInputGivesNoWords() = assertTrue(HocrParser.parse("").isEmpty())
}
