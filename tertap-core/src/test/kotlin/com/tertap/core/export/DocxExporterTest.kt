package com.tertap.core.export

import com.tertap.core.document.*
import com.tertap.core.editor.*
import org.junit.Assert.*
import org.junit.Test
import org.w3c.dom.Document
import org.w3c.dom.Element
import java.io.ByteArrayOutputStream
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory

class DocxExporterTest {
    private val w = "http://schemas.openxmlformats.org/wordprocessingml/2006/main"
    private fun Document.nodes(tag: String) = getElementsByTagNameNS(w, tag)
    private fun Document.attr(tag: String, key: String = "val", index: Int = 0) =
        (nodes(tag).item(index) as Element).getAttributeNS(w, key)

    private fun export(mirror: Boolean = true, lang: String = "tr-TR",
                       rows: List<A5SourceParagraph> = listOf(plain("Kitap"))): Map<String, Document> {
        val out = ByteArrayOutputStream()
        DocxExporter.write(out, "A & B", "Yazar", "Source Serif 4", lang,
            A5BookLayout(18, 22, 20, 16, 150, mirror), listOf(rows, listOf(plain("Son"))))
        val parser = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }.newDocumentBuilder()
        val parts = mutableMapOf<String, Document>()
        ZipInputStream(out.toByteArray().inputStream()).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                parts[entry.name] = parser.parse(zip.readBytes().inputStream())
            }
        }
        assertTrue(parts.keys.containsAll(listOf("[Content_Types].xml", "_rels/.rels", "word/document.xml",
            "word/_rels/document.xml.rels", "word/styles.xml", "word/settings.xml", "docProps/core.xml")))
        return parts
    }

    private fun plain(text: String) = A5SourceParagraph(StyledParagraph.plain(text))

    @Test fun packageAndA5Layout() {
        for ((mirror, lang) in listOf(true to "tr-TR", false to "en-US")) {
            val parts = export(mirror, lang)
            val doc = parts.getValue("word/document.xml")
            assertEquals("8391", doc.attr("pgSz", "w"))
            assertEquals("11906", doc.attr("pgSz", "h"))
            assertEquals("portrait", doc.attr("pgSz", "orient"))
            assertEquals(listOf("1020","1247","1134","907"),
                listOf("top","bottom","left","right").map { doc.attr("pgMar", it) })
            val settings = parts.getValue("word/settings.xml")
            assertEquals(if (mirror) 1 else 0, settings.nodes("mirrorMargins").length)
            assertEquals(1, settings.nodes("autoHyphenation").length)
            val styles = parts.getValue("word/styles.xml")
            assertEquals(lang, styles.attr("lang"))
            assertEquals("0", styles.attr("spacing", "after"))
            assertEquals("360", styles.attr("spacing", "line"))
            assertEquals("Source Serif 4", styles.attr("rFonts", "hAnsi"))
            assertEquals("A & B", parts.getValue("docProps/core.xml").getElementsByTagNameNS("*","title").item(0).textContent)
        }
    }

    @Test fun originalTextAndWhitespaceSurviveWithoutDiscretionaryBreaks() {
        val raw = "  —“Çekoslovakyalılaştıramadıklarımızdan,”  evlerimizdekilerdenmişçesine " +
            "tırlambaklaştırabilecekmişsiniz yüz-yüze 1989'da Ankara’dan ğüşıöçĞÜŞİÖÇ & < > \" 😀  "
        val input = raw.replace("evler", "ev\u00adler") + "\u0001\u0000\uffff"
        val doc = export(rows = listOf(plain(input))).getValue("word/document.xml")
        val text = doc.nodes("t").item(0) as Element
        assertEquals(raw, text.textContent)
        assertEquals("preserve", text.getAttributeNS("http://www.w3.org/XML/1998/namespace","space"))
        assertEquals(0, doc.nodes("br").length)
    }

    @Test fun headingsRunsIndentationBlankParagraphAndManualPageBreak() {
        val styled = StyledParagraph.of(listOf(StyledRun("A", RunStyle.BOLD),
            StyledRun("B", RunStyle.ITALIC), StyledRun("C", RunStyle.BOLD_ITALIC)))
        val rows = listOf(plain("# Title"), plain("## Subtitle"), plain("### Detail"), plain("")) +
            ParagraphAlign.values().map { A5SourceParagraph(styled, ParagraphFormat(it, true)) }
        val doc = export(rows = rows).getValue("word/document.xml")
        assertEquals(9, doc.nodes("p").length)
        assertEquals("Title", doc.nodes("p").item(0).textContent)
        assertEquals("", doc.nodes("p").item(3).textContent)
        for (i in 1..3) assertEquals("Heading$i", doc.attr("pStyle", index = i-1))
        assertEquals(8, doc.nodes("b").length)
        assertEquals(8, doc.nodes("i").length)
        assertEquals("330", doc.attr("ind", "firstLine"))
        assertEquals(listOf("both","left","center","right"), (4..7).map { doc.attr("jc", index = it) })
        assertEquals(1, doc.nodes("pageBreakBefore").length)
    }
}
