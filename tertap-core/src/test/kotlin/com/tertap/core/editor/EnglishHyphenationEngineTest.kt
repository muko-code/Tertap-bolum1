package com.tertap.core.editor

import java.util.Locale
import org.junit.Assert.*
import org.junit.Test

class EnglishHyphenationEngineTest {
    private val engine = EnglishHyphenationEngine.defaultEngine()

    private fun marked(token: String): String {
        val text = StringBuilder(token)
        for (offset in engine.breaks(token).asReversed()) text.insert(offset, '-')
        return text.toString()
    }

    @Test fun usPatternsRespectBoundariesCaseAndPunctuation() {
        assertEquals("hy-phen-ation", marked("hyphenation"))
        assertEquals("In-for-ma-tion", marked("Information"))
        assertEquals("com-puter", marked("computer"))
        assertEquals("ex-tra-or-di-nary", marked("extraordinary"))
        assertEquals("in-ter-na-tion-al-iza-tion", marked("internationalization"))
        assertEquals("(\"ty-pog-ra-phy,\")", marked("(\"typography,\")"))
        for (word in listOf("beautiful", "American", "programming", "dictionary", "important", "education")) {
            val breaks = engine.breaks(word)
            assertTrue(word, breaks.isNotEmpty())
            assertTrue(word, breaks.all { it >= 2 && word.length - it >= 3 })
        }
    }

    @Test fun texExceptionsOverridePatternsIncludingWordsWithNoBreaks() {
        assertEquals("as-so-ciate", marked("associate"))
        assertEquals("oblig-a-tory", marked("obligatory"))
        for (word in listOf("present", "presents", "Project", "projects")) assertEquals(word, marked(word))
    }

    @Test fun abbreviationsShortWordsMarkupAndNonbreakingCharactersAreProtected() {
        for (word in listOf("", "I", "go", "the", "cat.", "U.S.A.", "Ph.D.", "Dr.", "e.g.", "NATO",
            "UNESCO", "(NASA)", "ISBN", "HTML5", "OpenAI", "don't", "---", ">_", "A5", "123456",
            "https://example.com", "mail@example.com", "non\u2011breaking", "New\u00a0York", "İstanbul")) {
            assertTrue(word, engine.breaks(word).isEmpty())
        }
    }

    @Test fun explicitAndCompoundBreaksKeepOriginalOffsets() {
        assertEquals(listOf(HyphenBreak(5, needsHyphen = false)), engine.detailedBreaks("well-known"))
        assertFalse(engine.needsHyphen("well-known", 5))
        assertEquals(listOf(HyphenBreak(4, true, true)), engine.detailedBreaks("com\u00adputer"))
        assertTrue(engine.needsHyphen("computer", 3))
    }

    @Test fun switchingLocaleReusesOnlyTheMatchingTableAndPreservesTurkishRules() {
        val tr = Hyphenation.forLocale(Locale("tr", "TR"))
        assertSame(TurkishHyphenationEngine.defaultEngine(), tr)
        assertEquals(listOf(5), tr.breaks("elektrik"))
        assertEquals(listOf(4), tr.breaks("kontrol"))
        assertEquals(listOf(2, 5), tr.breaks("İstanbul'a"))
        assertSame(engine, Hyphenation.forLocale(Locale.US))
        assertSame(engine, Hyphenation.forLocale(Locale.ENGLISH))
        assertSame(tr, Hyphenation.forLocale(Locale("tr")))
        assertSame(engine, Hyphenation.forLocale(Locale.FRANCE))
    }
}
