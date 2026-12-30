package com.tertap.core.export

import com.tertap.core.editor.*
import java.io.FilterOutputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.math.roundToInt

/** Writes editable source paragraphs. The caller owns the stream, possibly a shelf ZIP entry. */
object DocxExporter {
    const val MIME = "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
    private const val W = "http://schemas.openxmlformats.org/wordprocessingml/2006/main"
    private const val PKG = "http://schemas.openxmlformats.org/package/2006"
    private const val REL = "http://schemas.openxmlformats.org/officeDocument/2006/relationships"

    fun write(out: OutputStream, title: String, author: String, font: String, language: String,
              layout: A5BookLayout, pages: List<List<A5SourceParagraph>>) {
        require(language == "tr-TR" || language == "en-US")
        val spec = layout.printSpec()
        val stream = object : FilterOutputStream(out) {
            override fun write(b: ByteArray, off: Int, len: Int) = out.write(b, off, len)
            override fun close() = flush()
        }
        ZipOutputStream(stream).use { zip ->
            fun part(name: String, body: String) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(body.trimIndent().toByteArray())
                zip.closeEntry()
            }
            part("[Content_Types].xml", """
                <Types xmlns="$PKG/content-types">
                  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
                  <Default Extension="xml" ContentType="application/xml"/>
                  <Override PartName="/word/document.xml" ContentType="$MIME.main+xml"/>
                  <Override PartName="/word/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.styles+xml"/>
                  <Override PartName="/word/settings.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.settings+xml"/>
                  <Override PartName="/docProps/core.xml" ContentType="application/vnd.openxmlformats-package.core-properties+xml"/>
                </Types>
            """)
            part("_rels/.rels", """
                <Relationships xmlns="$PKG/relationships">
                  <Relationship Id="rId1" Type="$REL/officeDocument" Target="word/document.xml"/>
                  <Relationship Id="rId2" Type="$PKG/relationships/metadata/core-properties" Target="docProps/core.xml"/>
                </Relationships>
            """)
            part("docProps/core.xml", """
                <cp:coreProperties xmlns:cp="$PKG/metadata/core-properties" xmlns:dc="http://purl.org/dc/elements/1.1/">
                  <dc:title>${xml(title)}</dc:title><dc:creator>${xml(author)}</dc:creator>
                </cp:coreProperties>
            """)
            part("word/_rels/document.xml.rels", """
                <Relationships xmlns="$PKG/relationships">
                  <Relationship Id="rId1" Type="$REL/styles" Target="styles.xml"/>
                  <Relationship Id="rId2" Type="$REL/settings" Target="settings.xml"/>
                </Relationships>
            """)
            val mirror = if (spec.mirrorMargins) "<w:mirrorMargins/>" else ""
            part("word/settings.xml", """<w:settings xmlns:w="$W">$mirror<w:autoHyphenation/></w:settings>""")
            val family = xml(font)
            val headings = listOf(spec.h1FontSizePt, spec.h2FontSizePt, spec.h3FontSizePt)
                .mapIndexed { i, size ->
                    """<w:style w:type="paragraph" w:styleId="Heading${i+1}">
                      <w:name w:val="heading ${i+1}"/><w:basedOn w:val="Normal"/>
                      <w:pPr><w:keepNext/><w:outlineLvl w:val="$i"/></w:pPr>
                      <w:rPr><w:b/><w:sz w:val="${(size * 2).roundToInt()}"/></w:rPr>
                    </w:style>"""
                }.joinToString("")
            part("word/styles.xml", """
                <w:styles xmlns:w="$W">
                  <w:docDefaults><w:rPrDefault><w:rPr>
                    <w:rFonts w:ascii="$family" w:hAnsi="$family"/>
                    <w:sz w:val="${(spec.bodyFontSizePt * 2).roundToInt()}"/><w:lang w:val="$language"/>
                  </w:rPr></w:rPrDefault></w:docDefaults>
                  <w:style w:type="paragraph" w:default="1" w:styleId="Normal">
                    <w:name w:val="Normal"/>
                    <w:pPr><w:spacing w:after="${twips(spec.toLayoutConfig().paragraphSpacing)}" w:line="${(layout.value(A5BookLayout.Field.LINE)*240).roundToInt()}" w:lineRule="auto"/></w:pPr>
                  </w:style>
                  $headings
                </w:styles>
            """)
            zip.putNextEntry(ZipEntry("word/document.xml"))
            val writer = zip.bufferedWriter()
            writer.append("""<w:document xmlns:w="$W"><w:body>""")
            pages.forEachIndexed { page, rows ->
                rows.forEachIndexed { index, row ->
                    writer.append(paragraph(row, page > 0 && index == 0, spec))
                }
            }
            // Word interprets left/right as inside/outside with mirrorMargins enabled.
            writer.append("""<w:sectPr><w:pgSz w:w="8391" w:h="11906" w:orient="portrait"/>
                <w:pgMar w:top="${twips(spec.marginTopPt)}" w:right="${twips(spec.marginOuterPt)}"
                  w:bottom="${twips(spec.marginBottomPt)}" w:left="${twips(spec.marginInnerPt)}"
                  w:header="0" w:footer="0" w:gutter="0"/></w:sectPr></w:body></w:document>""")
            writer.flush()
            zip.closeEntry()
        }
    }

    private fun twips(points: Float) = (points * 20).roundToInt()

    private fun paragraph(row: A5SourceParagraph, newPage: Boolean, spec: A5PrintSpec) = buildString {
        val p = row.paragraph
        val level = p.headingLevel
        val alignment = when (row.format.align) {
            ParagraphAlign.LEFT -> "left"
            ParagraphAlign.RIGHT -> "right"
            ParagraphAlign.CENTER -> "center"
            ParagraphAlign.JUSTIFY -> "both"
        }
        append("<w:p><w:pPr>")
        if (level > 0) append("""<w:pStyle w:val="Heading$level"/>""")
        if (newPage) append("<w:pageBreakBefore/>")
        if (row.format.firstLineIndent) append("""<w:ind w:firstLine="${twips(spec.firstLineIndentPt)}"/>""")
        append("""<w:jc w:val="$alignment"/></w:pPr>""")
        val runs = if (level > 0) p.slice(level + 1, p.length) else p.runs
        for (run in runs) {
            append("<w:r><w:rPr>")
            if (run.style.bold) append("<w:b/>")
            if (run.style.italic) append("<w:i/>")
            append("</w:rPr>")
            run.text.split('\t').forEachIndexed { index, text ->
                if (index > 0) append("<w:tab/>")
                append("""<w:t xml:space="preserve">${xml(text)}</w:t>""")
            }
            append("</w:r>")
        }
        append("</w:p>")
    }

    private fun xml(value: String) = buildString {
        var i = 0
        while (i < value.length) {
            val cp = value.codePointAt(i)
            i += Character.charCount(cp)
            when (cp) {
                38 -> append("&amp;")
                60 -> append("&lt;")
                62 -> append("&gt;")
                34 -> append("&quot;")
                39 -> append("&apos;")
                0xad -> Unit // discretionary hyphens belong to the destination layout
                9, 10, 13, in 32..0xd7ff, in 0xe000..0xfffd, in 0x10000..0x10ffff -> appendCodePoint(cp)
            }
        }
    }
}
