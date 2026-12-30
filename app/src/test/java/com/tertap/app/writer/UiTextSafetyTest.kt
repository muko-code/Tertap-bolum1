package com.tertap.app.writer

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.*
import org.junit.Test
import org.w3c.dom.Node

@org.junit.runner.RunWith(org.robolectric.RobolectricTestRunner::class)
@org.robolectric.annotation.Config(sdk = [33])
class UiTextSafetyTest {
    private val main = File("src/main").takeIf { it.isDirectory } ?: File("app/src/main")
    private val forbidden = Regex("[^ -~\\n\\tçÇğĞıİöÖşŞüÜ]")
    private val escapes = Regex("""\\(?:u+([0-9A-Fa-f]{4})|([0-3][0-7]{2})|.)""")

    private fun safe(where: String, text: String) {
        val bad = forbidden.find(text) ?: return
        fail("$where: U+%04X".format(bad.value.codePointAt(0)))
    }

    private fun decoded(text: String) = escapes.replace(text) { match ->
        when {
            match.groups[1] != null -> match.groupValues[1].toInt(16).toChar().toString()
            match.groups[2] != null -> match.groupValues[2].toInt(8).toChar().toString()
            else -> when (val c = match.value.last()) {
                'n' -> "\n"
                't' -> "\t"
                'r' -> "\r"
                'b', 'f', in '0'..'7' -> "\u0000"
                else -> c.toString()
            }
        }
    }

    @Test fun guideAndKeyLabels() {
        val app = org.robolectric.RuntimeEnvironment.getApplication()
        for (language in listOf("tr", "en")) {
            val context = app.createConfigurationContext(android.content.res.Configuration().apply {
                setLocale(java.util.Locale.forLanguageTag(language))
            })
            val registry = TertapCommandRegistry(context)
            TertapCommandRegistry.categories().forEach { safe("category", context.getString(it.label)) }
            assertEquals(73, registry.entries().size)
            val docx = if (language == "tr") setOf("dışa aktar docx", "gönder docx")
                else setOf("export docx", "share docx")
            assertEquals(docx, registry.entries().map { it.display }.filter { it.endsWith(" docx") }.toSet())
            registry.entries().forEach {
                safe("command", it.display)
                safe(it.display, it.description)
                safe(it.display, it.fill)
            }
            registry.tips().forEach { safe("tip", it) }
            TertapKeyAction.values().forEach { safe(it.name, context.getString(it.label)) }
            safe("guide", WriterActivity.buildPlainText(Guide.create(context)))
            val file = if (language == "en") "privacy_policy_en.txt" else "gizlilik_politikasi.txt"
            safe(file, context.assets.open(file).bufferedReader().use { it.readText() })
            if (language == "en") {
                val notice = context.assets.open("hyph-en-us.NOTICE").bufferedReader().use { it.readText() }
                safe("hyph-en-us.NOTICE", notice)
                assertTrue(notice.contains("Gerard D.C. Kuiken"))
            }
        }
    }

    @Test fun javaAndKotlinStrings() {
        // Match whole tokens so examples in comments and character comparisons are skipped.
        val token = Regex("""//[^\n]*|/\*[\s\S]*?\*/|'(?:\\.|[^'\\\n])'|"{3}[\s\S]*?"{3}|"(?:\\.|[^"\\\n])*""" + '"')
        val sources = main.walkTopDown().filter { it.extension in setOf("java", "kt") }.toList()
        assertTrue(sources.any { it.name == "DrawerPanel.java" })
        assertTrue(sources.any { it.extension == "kt" })
        for (file in sources) {
            val source = file.readText()
            for (match in token.findAll(source)) {
                val literal = match.value
                if (!literal.startsWith('"')) continue
                val text = if (literal.startsWith("\"\"\"")) literal else decoded(literal)
                // Input filters and the word-count regex consume these characters, never display them.
                if (file.name == "TertapParagraphEditText.java" &&
                    text in setOf("\"\r\u2028\u2029\u00ad\u200b\"", "\"\r\n\"", "\"\u00ad\"", "\"\u200b\"")) continue
                if (file.name == "Book.java" && literal.startsWith("\"[\\\\p{L}")) continue
                safe(file.name, text)
            }
        }
    }

    @Test fun resourcesAndXmlLabels() {
        val parser = DocumentBuilderFactory.newInstance().apply {
            setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
        }.newDocumentBuilder()
        fun check(file: File, node: Node) {
            if (node.nodeType == Node.TEXT_NODE || node.nodeType == Node.CDATA_SECTION_NODE)
                safe(file.name, decoded(node.nodeValue))
            node.attributes?.let { attrs ->
                for (i in 0 until attrs.length) safe(file.name, decoded(attrs.item(i).nodeValue))
            }
            for (i in 0 until node.childNodes.length) check(file, node.childNodes.item(i))
        }
        val xml = main.walkTopDown().filter { it.extension == "xml" }.toList()
        assertTrue(xml.any { it.name == "strings.xml" })
        xml.forEach { check(it, parser.parse(it).documentElement) }
    }

    @Test fun rejectsObjectsHiddenCharactersAndSymbols() {
        for (bad in listOf("\uFFFC", "\uFFFD", "\uFE0E", "\uFE0F", "\u200B", "\u200C", "\u200D",
                "\u2060", "\u00AD", "\u0001", "\uD83D\uDCDA", "\u2190", "\\u2026", "\\uFFFC"))
            assertTrue(forbidden.containsMatchIn(decoded(bad)))
    }
}
