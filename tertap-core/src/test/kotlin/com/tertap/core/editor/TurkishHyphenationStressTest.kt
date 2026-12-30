package com.tertap.core.editor

import com.tertap.core.document.RunStyle
import com.tertap.core.document.StyledParagraph
import com.tertap.core.document.TertapDocument
import org.junit.Assert.*
import org.junit.Test
import java.util.Locale

class TurkishHyphenationStressTest {
    private val tr = TurkishHyphenationEngine.defaultEngine()

    // One glyph per unit, including the virtual dash. Force actual line endings without device fonts.
    private val fixed = object : TextMeasurer {
        override fun measureText(text: CharSequence, start: Int, end: Int, style: RunStyle,
                                 fontSizePt: Float, wdth: Float, letterSpacingEm: Float) =
            (end - start) * fontSizePt / 2

        override fun lineMetrics(style: RunStyle, fontSizePt: Float) =
            FontLineMetrics(.8f * fontSizePt, .2f * fontSizePt)
    }

    private fun lines(text: String, columns: Int) = KnuthPlassBreaker.breakParagraph(
        paragraph = StyledParagraph.plain(text), docStart = 0, topY = 0f,
        fontSize = 10f, lineHeight = 14f, baselineOffset = 10f, leftMargin = 0f,
        contentWidth = columns * 5f, firstLineIndent = 0f, align = ParagraphAlign.LEFT,
        monospaceMode = false, measurer = fixed, hyphenator = tr, hyphenationEnabled = true,
    ).lines

    // A syllable can be a lone vowel, but that does not make it a legal line edge.
    private fun checkWords(vararg expected: String) {
        val errors = mutableListOf<String>()
        for (pattern in expected) {
            val parts = pattern.split('-')
            val word = parts.joinToString("")
            val offsets = parts.runningFold(0) { n, part -> n + part.length }
                .filter { it in 2..word.length - 2 }
            val actual = tr.syllables(word)
            if (actual != parts) errors += "$word: expected $pattern, got " + actual.joinToString("-")
            val cuts = tr.detailedBreaks(word)
            if (cuts != offsets.map { HyphenBreak(it, true) }) {
                errors += "$word: expected $offsets, got " + cuts.map { it.offset }
            }
        }
        assertTrue(errors.joinToString("\n"), errors.isEmpty())
    }

    @Test fun inventedAndAgglutinatedWords() {
        checkWords("Çe-kos-lo-vak-ya-lı-laş-tı-ra-ma-dık-la-rı-mız-dan",
            "ev-le-ri-miz-de-ki-ler-den-miş-çe-si-ne", "tır-lam-bak-laş-tı-ra-bi-le-cek-miş-si-niz")
    }

    @Test fun compoundsResyllabifyAcrossRoots() {
        checkWords("il-ko-kul", "ha-nı-me-li", "ba-şöğ-ret-men", "Ka-ra-os-ma-noğ-lu")
    }

    @Test fun minimumEdgesExcludeLoneVowelsAndOneLetterSuffixes() {
        assertEquals(2, tr.leftHyphenMin)
        assertEquals(2, tr.rightHyphenMin)
        checkWords("a-ra-ba", "mü-da-fa-a", "a-i-le", "a-i-le-ler", "A-İ-LE")
        for (mark in listOf("'", "’", "ʼ")) {
            assertEquals(listOf(2, 5), tr.breaks("İstanbul${mark}a"))
            assertEquals(emptyList<Int>(), tr.breaks("1989${mark}a"))
        }
        assertEquals(listOf(HyphenBreak(4, false)), tr.detailedBreaks("TDK'ye"))
        assertEquals(listOf(HyphenBreak(4, false)), tr.detailedBreaks("TDK'nin"))
    }

    @Test fun apostrophesAllowOnlySafeSuffixBreaksWithoutExtraDashes() {
        val examples = mapOf(
            "Ankara'dan" to listOf(2, 4, 7), "Malatya'daki" to listOf(2, 5, 8, 10),
            "TBMM'deki" to listOf(5, 7), "1989'da" to listOf(5), "2026'dan" to listOf(5),
            "TDK'ye" to listOf(4), "TDK'nin" to listOf(4),
        )
        for ((word, cuts) in examples) for (mark in listOf('\'', '’', 'ʼ')) {
            val token = word.replace('\'', mark)
            val after = token.indexOf(mark) + 1
            assertEquals(token, cuts.map { HyphenBreak(it, it != after) }, tr.detailedBreaks(token))
            val broken = lines(token, after)
            assertEquals(token, after, broken.first().endInParagraph)
            assertFalse(token, broken.first().endsWithHyphen)
            assertEquals(token, after, broken[1].startInParagraph)
        }
    }

    @Test fun uppercaseDottedAndDotlessIOnEnglishDevices() {
        val locale = Locale.getDefault()
        try {
            Locale.setDefault(Locale.US)
            checkWords("I-ŞIK-LAN-DIR-MA", "ÇA-LIŞ-KAN-LI-ĞI-MIZ-DAN")
            assertEquals(listOf(HyphenBreak(2, true), HyphenBreak(5, true), HyphenBreak(9, false)),
                tr.detailedBreaks("İSTANBUL'DAN"))
            assertEquals(tr.detailedBreaks("ışıklandırma"), tr.detailedBreaks("IŞIKLANDIRMA"))
            assertEquals(tr.detailedBreaks("istanbul'dan"), tr.detailedBreaks("İSTANBUL'DAN"))
        } finally {
            Locale.setDefault(locale)
        }
    }

    @Test fun loanwordsFollowTurkishConsonantGrouping() {
        // Three medial consonants: two close the preceding syllable, one opens the next.
        checkWords("e-lekt-rik", "kont-rol", "prog-ram", "stra-te-ji", "psi-ko-lo-ji",
            "sant-ral", "sürp-riz")
    }

    @Test fun fourConsonantsDoNotCreateVowellessFragments() {
        val word = "ekspres"
        val parts = tr.syllables(word)
        assertEquals(word, parts.joinToString(""))
        assertEquals(2, parts.size)
        assertTrue(parts.all { 'e' in it })
        assertEquals(listOf(parts.first().length), tr.breaks(word))
    }

    @Test fun attachedQuotesDialogueAndExplicitHyphensRetainOffsets() {
        for ((token, cuts) in mapOf(
            "\"Anlayamadıklarınızdan,\"" to listOf(3, 5, 7, 9, 12, 14, 16, 19),
            "—Düşündüklerimizden" to listOf(3, 6, 9, 11, 13, 16),
        )) {
            assertEquals(token, cuts, tr.breaks(token))
            val broken = lines(token, 10)
            assertTrue(broken.size > 1)
            for (line in broken.dropLast(1)) {
                assertTrue(token, line.endInParagraph in cuts)
                assertTrue(token, line.endsWithHyphen)
            }
        }
        for ((token, cuts) in mapOf("yüz-yüze" to listOf(4, 6), "check-up'tan" to listOf(6, 9))) {
            assertEquals(token, cuts, tr.breaks(token))
            for (cut in cuts) {
                if (token[cut - 1] !in "-'") continue
                val first = lines(token, cut).first()
                assertEquals(token, cut, first.endInParagraph)
                assertFalse(token, first.endsWithHyphen)
            }
        }
    }

    @Test fun a5PageAndRunBoundariesPreserveTheOriginalProse() {
        val passage = listOf(
            "Ankara'dan kalkan tren Malatya'daki eski istasyona varmıştı. Başöğretmen pencereden baktı.",
            "—Düşündüklerimizden vazgeçmedik, dedi. İstanbul'a döndüğümüzde her şeyi yüz-yüze konuşuruz.",
            "\"Anlayamadıklarınızdan,\" diye başladı Karaosmanoğlu. Sonra 1989'da yazdığı mektubu açtı.",
            "Hanımeli kokusu ilkokulun bahçesine yayıldı. Evlerimizdekilerdenmişçesine yanımıza oturdu.",
        )
        val original = List(12) { passage }.flatten().joinToString("\n")
        val document = TertapDocument.fromText(original)
        for (spec in listOf(A5PrintSpec.PDF, A5PrintSpec.DEFAULT)) {
            val result = A5Paginator.paginate(document, fixed, spec = spec, hyphenator = tr,
                microTypographyEnabled = false)
            assertTrue(result.bodyPageCount > 1)
            assertEquals(original.length, result.totalSourceLength)
            val placed = result.pages.flatMap { it.lines }
            assertTrue(placed.any { it.visualLine.endsWithHyphen })
            val rebuilt = StringBuilder()
            var lastParagraph = -1
            for (row in placed) {
                if (lastParagraph != row.paragraphIndex) {
                    assertEquals(lastParagraph + 1, row.paragraphIndex)
                    if (lastParagraph >= 0) rebuilt.append('\n')
                    lastParagraph = row.paragraphIndex
                }
                val line = row.visualLine
                val text = row.paragraphText
                assertEquals(rebuilt.length, line.docStart)
                for (run in line.runs) rebuilt.append(text, run.startInParagraph, run.endInParagraph)
                assertEquals(rebuilt.length, line.docEnd)
                val end = line.endInParagraph
                if (end < text.length) {
                    assertNotEquals('\'', text[end])
                    if (text[end - 1] in "'-") assertFalse(line.endsWithHyphen)
                    if (line.endsWithHyphen) {
                        val start = text.lastIndexOf(' ', end - 1) + 1
                        val stop = text.indexOf(' ', end).let { if (it < 0) text.length else it }
                        assertTrue(HyphenBreak(end - start, true) in tr.detailedBreaks(text.substring(start, stop)))
                    }
                }
            }
            assertEquals(original, rebuilt.toString())
            assertEquals(original, document.text())
        }
    }
}
