package com.yemg.lector.library

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SnippetTest {
    @Test fun emptyTextGivesEmptySnippet() = assertEquals("", Snippet.at("", 5))

    @Test fun collapsesWhitespaceAndKeepsShortText() =
        assertEquals("Hola mundo cruel", Snippet.at("Hola\n\n  mundo   cruel", 0))

    @Test fun truncatesLongTextWithEllipsis() {
        val s = Snippet.at("palabra ".repeat(50), 0, max = 20)
        assertTrue(s.endsWith("…"))
        assertTrue(s.length <= 21)
    }

    @Test fun offsetPastEndIsClamped() = assertEquals("o", Snippet.at("Hola", 999))

    @Test fun startsAtGivenOffset() = assertEquals("mundo", Snippet.at("Hola mundo", 5))
}
