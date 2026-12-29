package com.tertap.core.editor

import java.io.InputStream
import java.util.Locale

/** Select by the document UI's locale, never the JVM default. Android can supply asset streams. */
object Hyphenation {
    @JvmStatic
    fun forLocale(locale: Locale): WordHyphenator =
        if (locale.language == "tr") TurkishHyphenationEngine.defaultEngine()
        else EnglishHyphenationEngine.defaultEngine()

    fun fromAssets(locale: Locale, open: (String) -> InputStream): WordHyphenator =
        if (locale.language == "tr") open("hyph-tr.pat.txt").use { TurkishHyphenationEngine(it) }
        else EnglishHyphenationEngine.load(open)
}
