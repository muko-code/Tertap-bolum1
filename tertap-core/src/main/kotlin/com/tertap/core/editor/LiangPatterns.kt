package com.tertap.core.editor

import java.io.BufferedReader
import java.io.IOException
import java.io.Reader

/** Shared TeX pattern trie. Case folding, exceptions and edge minima belong to the language. */
internal class LiangPatterns(reader: Reader) {
    private class TrieNode {
        val children = HashMap<Char, TrieNode>()
        var weights: ByteArray? = null
    }

    private val root = TrieNode()

    init {
        val buffered = BufferedReader(reader)
        while (true) {
            val rawLine = buffered.readLine() ?: break
            val commentIdx = rawLine.indexOf('%')
            val clean = if (commentIdx >= 0) rawLine.substring(0, commentIdx) else rawLine
            val trimmed = clean.trim()
            if (trimmed.isEmpty()) continue
            var start = 0
            while (start < trimmed.length) {
                while (start < trimmed.length && trimmed[start].isWhitespace()) start++
                if (start >= trimmed.length) break
                var end = start
                while (end < trimmed.length && !trimmed[end].isWhitespace()) end++
                addPattern(trimmed.substring(start, end))
                start = end
            }
        }
        if (root.children.isEmpty()) {
            throw IOException("Empty hyphenation pattern table")
        }
    }

    private fun addPattern(pattern: String) {
        var node = root
        var gap = 0
        val weights = ByteArray(pattern.length + 1)
        for (i in pattern.indices) {
            val c = pattern[i]
            if (c in '0'..'9') {
                weights[gap] = (c - '0').toByte()
            } else {
                var child = node.children[c]
                if (child == null) {
                    child = TrieNode()
                    node.children[c] = child
                }
                node = child
                gap++
            }
        }
        val existing = node.weights
        if (existing == null) {
            val copy = ByteArray(gap + 1)
            for (i in 0..gap) copy[i] = weights[i]
            node.weights = copy
        } else {
            for (i in 0..gap) {
                if (weights[i] > existing[i]) existing[i] = weights[i]
            }
        }
    }

    /** The weight at cut + 1 includes the leading TeX boundary dot. Odd weights allow breaks. */
    fun scores(lower: String): ByteArray {
        val padded = ".$lower."
        val scores = ByteArray(padded.length + 1)

        for (i in padded.indices) {
            var node: TrieNode? = root
            var j = i
            while (j < padded.length) {
                node = node!!.children[padded[j]] ?: break
                val weights = node.weights
                if (weights != null) {
                    for (k in weights.indices) {
                        val w = weights[k]
                        if (w > scores[i + k]) scores[i + k] = w
                    }
                }
                j++
            }
        }

        return scores
    }
}
