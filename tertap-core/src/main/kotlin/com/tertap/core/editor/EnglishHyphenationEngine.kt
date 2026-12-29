package com.tertap.core.editor

import java.io.InputStream
import java.util.Locale

/** US English TeX patterns and their exception list. All offsets refer to the original token. */
class EnglishHyphenationEngine(patterns: InputStream, exceptions: InputStream) : DetailedWordHyphenator {
    private val trie = LiangPatterns(patterns.reader(Charsets.US_ASCII))
    private val overrides = exceptions.bufferedReader(Charsets.US_ASCII).lineSequence()
        .filter { it.isNotBlank() }
        .associate { entry ->
            val parts = entry.trim().split('-')
            var offset = 0
            parts.joinToString("") to parts.dropLast(1).map { offset += it.length; offset }
        }

    private val cache = object : LinkedHashMap<String, List<HyphenBreak>>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, List<HyphenBreak>>?) = size > 2048
    }

    override fun detailedBreaks(token: String): List<HyphenBreak> {
        // Do not retain large pasted strings or data URLs in the word cache.
        if (token.length !in 4..256) return emptyList()
        synchronized(cache) { cache[token]?.let { return it } }
        val result = compute(token)
        synchronized(cache) { cache[token] = result }
        return result
    }

    override fun breaks(word: String) = detailedBreaks(word).map { it.offset }

    override fun needsHyphen(text: CharSequence, cutIndex: Int): Boolean =
        cutIndex in 1..text.length && text[cutIndex - 1] != '-'

    private fun compute(token: String): List<HyphenBreak> {
        val first = token.indexOfFirst { it !in PUNCTUATION }
        if (first < 0) return emptyList()
        val end = token.indexOfLast { it !in PUNCTUATION } + 1
        val word = token.substring(first, end)
        // Internal dots, capitals, numbers and markup identify initialisms or non-word tokens.
        // A capital at the start of a normal word is fine, even on a Turkish device.
        if (word.any { !it.isAsciiLetter() && it != '-' && it != SOFT_HYPHEN }) return emptyList()
        if (word.indices.any { it > 0 && word[it] in 'A'..'Z' && word[it - 1] != '-' }) return emptyList()
        if (word.count { it.isAsciiLetter() } < 4) return emptyList()

        if (SOFT_HYPHEN in word) {
            // An author's explicit discretionary breaks take precedence over automatic ones.
            return (1 until word.lastIndex).filter { i ->
                word[i] == SOFT_HYPHEN && word[i - 1].isAsciiLetter() && word[i + 1].isAsciiLetter()
            }.map { HyphenBreak(first + it + 1, needsHyphen = true, isSoftHyphen = true) }
        }
        if ('-' in word) {
            // Break a compound at an existing dash without appending a second dash.
            return (1 until word.lastIndex).filter { i ->
                word[i] == '-' && word[i - 1].isAsciiLetter() && word[i + 1].isAsciiLetter()
            }.map { HyphenBreak(first + it + 1, needsHyphen = false) }
        }
        val lastCut = word.length - RIGHT_MIN
        if (lastCut < LEFT_MIN) return emptyList()
        val lower = word.lowercase(Locale.US)
        val exceptions = overrides[lower]
        val cuts = if (exceptions != null) {
            exceptions.filter { it in LEFT_MIN..lastCut }
        } else {
            val scores = trie.scores(lower)
            (LEFT_MIN..lastCut).filter { scores[it + 1].toInt() and 1 == 1 }
        }
        return cuts.map { HyphenBreak(first + it, needsHyphen = true) }
    }

    private fun Char.isAsciiLetter() = this in 'a'..'z' || this in 'A'..'Z'

    companion object {
        private const val LEFT_MIN = 2
        private const val RIGHT_MIN = 3
        private const val PUNCTUATION = ".,:;!?()[]{}'\"\u2018\u2019\u201c\u201d"
        private const val SOFT_HYPHEN = '\u00ad'

        internal fun load(open: (String) -> InputStream): EnglishHyphenationEngine =
            open("hyph-en-us.pat.txt").use { patterns ->
                open("hyph-en-us.hyp.txt").use { exceptions ->
                    EnglishHyphenationEngine(patterns, exceptions)
                }
            }

        private val shared by lazy {
            load { name ->
                EnglishHyphenationEngine::class.java.getResourceAsStream("/tertap/$name")
                    ?: error("Missing bundled English hyphenation resource: $name")
            }
        }

        @JvmStatic fun defaultEngine(): EnglishHyphenationEngine = shared
    }
}
