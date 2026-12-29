package com.tertap.app.writer

import com.tertap.app.writer.text.TurkishLineBreaker
import com.tertap.core.editor.Hyphenation
import java.util.Locale
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], qualifiers = "en-rUS")
class EnglishHyphenationTest {
    @Test fun androidAssetsMatchTheOfflineResourcesForBothLanguages() {
        val app = RuntimeEnvironment.getApplication()
        for (locale in listOf(Locale.US, Locale.forLanguageTag("tr-TR"))) {
            val fromAssets = Hyphenation.fromAssets(locale) { app.assets.open(it) }
            val fromCore = Hyphenation.forLocale(locale)
            for (word in listOf("hyphenation", "Project", "associate", "elektrik", "kontrol", "İstanbul'a")) {
                assertEquals(word, fromCore.breaks(word), fromAssets.breaks(word))
            }
        }
    }

    @Test fun legacyParagraphBreakerHonorsLanguageAndToggle() {
        val engine = AppHyphenation.forContext(RuntimeEnvironment.getApplication())
        val breaker = TurkishLineBreaker(engine) { _, start, end -> (end - start).toFloat() }
        val word = "computer"
        val lines = breaker.wrap(word, 5f, 0f, true)
        assertEquals(3, lines.first().runs.single().end)
        assertTrue(lines.first().runs.single().hyphen)
        assertFalse(breaker.wrap(word, 5f, 0f, false).flatMap { it.runs }.any { it.hyphen })
    }
}
