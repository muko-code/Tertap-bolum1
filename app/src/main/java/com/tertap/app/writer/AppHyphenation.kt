package com.tertap.app.writer

import android.content.Context
import com.tertap.core.editor.Hyphenation
import com.tertap.core.editor.WordHyphenator
import java.util.Locale

/** Editor, legacy paragraphs and A5 exports all use the same activity locale and pattern cache. */
internal object AppHyphenation {
    private val engines = mutableMapOf<Locale, WordHyphenator>()

    @JvmStatic
    @Synchronized
    fun forContext(context: Context): WordHyphenator? {
        val locale = AppLanguage.locale(context)
        engines[locale]?.let { return it }
        val engine = try {
            Hyphenation.forLocale(locale)
        } catch (_: Exception) {
            try {
                Hyphenation.fromAssets(locale) { context.assets.open(it) }
            } catch (error: Exception) {
                // Missing resources must never make a document unreadable.
                android.util.Log.w("Tertap", "Missing hyphenation resources", error)
                return null
            }
        }
        engines[locale] = engine
        return engine
    }
}
