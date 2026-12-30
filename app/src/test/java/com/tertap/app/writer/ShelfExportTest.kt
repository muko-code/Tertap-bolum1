package com.tertap.app.writer

import android.content.Intent
import android.graphics.BitmapFactory
import android.os.Looper
import com.tertap.app.TertapActivity
import com.tertap.app.writer.ShelfExport.Format
import com.tertap.core.storage.TertapSerializer
import kotlinx.coroutines.runBlocking
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.zip.ZipFile

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "tr", sdk = [28])
class ShelfExportTest {
    private val controller = Robolectric.buildActivity(TertapActivity::class.java).setup()
    private val export = ShelfExport(controller.get())
    private val books = listOf(Book("Kıyı"), Book("Kıyı"))

    @After fun tearDown() {
        A5PageRenderer.setPdfWriterForTest(null)
        controller.pause().stop().destroy()
    }

    @Test fun emptyShelfDoesNotCreateArchive() = runBlocking {
        for (format in Format.values()) assertNull(export.archive("Diğer", emptyList(), format))
    }

    @Test fun textIsNumberedAndPlain() {
        val intent = ShelfExport.names("Şiir", listOf(Book("Kıyı"), Book("Dağ")))
        assertEquals(Intent.ACTION_SEND, intent.action)
        assertEquals("text/plain", intent.type)
        assertEquals("Şiir\n\n1. Kıyı\n2. Dağ", intent.getStringExtra(Intent.EXTRA_TEXT))
    }

    @Test fun zipUsesReadableFileProviderUri() = runBlocking {
        // Robolectric gives each test a new cache directory, but FileProvider caches roots.
        val field = androidx.core.content.FileProvider::class.java.getDeclaredField("sCache")
        field.isAccessible = true
        val roots = field.get(null) as MutableMap<*, *>
        roots.clear()
        try {
            val docx = export.bookFile(Book("A/B"), Format.DOCX)
            assertEquals("A_B.docx", docx.name)
            val word = export.fileIntent(docx)
            assertEquals("application/vnd.openxmlformats-officedocument.wordprocessingml.document", word.type)
            assertEquals("A_B.docx", word.clipData!!.getItemAt(0).uri.lastPathSegment)
            assertTrue(word.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
            val file = export.archive("Roman", books, Format.TXT)!!
            val intent = export.fileIntent(file)
            assertEquals(Intent.ACTION_SEND, intent.action)
            assertEquals("application/zip", intent.type)
            assertTrue(intent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
            val uri = intent.getParcelableExtra<android.net.Uri>(Intent.EXTRA_STREAM)!!
            assertEquals("content", uri.scheme)
            assertEquals("Roman.zip", uri.lastPathSegment)
            assertEquals(uri, intent.clipData!!.getItemAt(0).uri)
        } finally {
            roots.clear()
        }
    }

    @Test @Config(qualifiers = "en-rUS")
    fun englishShelfAndSelectedPageNames() = runBlocking {
        val book = Book("..")
        book.pages.add(Book.Page())
        val shelf = export.archive("..", listOf(book), Format.TXT)!!
        assertEquals("Shelf.zip", shelf.name)
        ZipFile(shelf).use { assertNotNull(it.getEntry("Shelf/Book.txt")) }
        val pages = export.bookFile(book, Format.PNG, listOf(1, 2))
        assertEquals("Book-pages.zip", pages.name)
        ZipFile(pages).use {
            assertEquals(listOf("Book/", "Book/page-01.png", "Book/page-02.png"),
                it.entries().asSequence().map { e -> e.name }.toList())
        }
    }

    @Test fun invalidNamesAndSuffixCollisions() = runBlocking {
        val list = listOf(Book("A/B"), Book("A_B (2)"), Book("A:B"), Book(".."))
        val zip = export.archive("Raf?", list, Format.TXT)!!
        assertEquals("Raf_.zip", zip.name)
        ZipFile(zip).use {
            assertEquals(listOf("Raf_/", "Raf_/A_B.txt", "Raf_/A_B (2).txt", "Raf_/A_B (3).txt",
                "Raf_/Kitap.txt"), it.entries().asSequence().map { e -> e.name }.toList())
        }
    }

    @Test fun documentsTextAndPdfUseOneRootAndDistinctNames() = runBlocking {
        books.first().page().lines[0] = Book.Paragraph("Yağmur başladı.")
        // Robolectric does not implement Android's native PDF writer on API 28.
        A5PageRenderer.setPdfWriterForTest { result, stream, _ ->
            assertTrue(result.pages.isNotEmpty())
            stream.write("%PDF-1.4".toByteArray())
        }
        for (format in listOf(Format.TERTAP, Format.TXT, Format.PDF, Format.DOCX)) {
            val counts = mutableListOf<Int>()
            val file = export.archive("Öykü", books, format) { done, total ->
                assertNotSame(Looper.getMainLooper().thread, Thread.currentThread())
                assertEquals(2, total)
                counts.add(done)
            }!!
            assertEquals(listOf(1, 2), counts)
            assertEquals("Öykü.zip", file.name)
            val ext = format.name.lowercase()
            ZipFile(file).use { zip ->
                assertEquals(listOf("Öykü/", "Öykü/Kıyı.$ext", "Öykü/Kıyı (2).$ext"),
                    zip.entries().asSequence().map { it.name }.toList())
                val data = zip.getInputStream(zip.getEntry("Öykü/Kıyı.$ext")).use { it.readBytes() }
                when (format) {
                    Format.TERTAP -> {
                        val doc = TertapSerializer.deserialize(data)
                        assertEquals("", doc.deviceId)
                        assertEquals(books.first().id, doc.documentId)
                    }
                    Format.TXT -> assertEquals("Yağmur başladı.", data.decodeToString())
                    Format.DOCX -> java.util.zip.ZipInputStream(data.inputStream()).use { nested ->
                        assertTrue(generateSequence { nested.nextEntry }.any { it.name == "word/document.xml" })
                    }
                    Format.PDF -> assertTrue(data.decodeToString().startsWith("%PDF"))
                    else -> fail()
                }
            }
        }
    }

    @Test fun pngUsesA5PagesInNumberedBookFolders() = runBlocking {
        repeat(40) { books.first().page().lines.add(Book.Paragraph("Yağmur.")) }
        books.last().page().lines[0] = Book.Paragraph("Deniz.")
        books.last().pages.add(Book.Page())
        val file = export.archive("Diğer", books, Format.PNG)!!
        ZipFile(file).use { zip ->
            val paths = zip.entries().asSequence().map { it.name }.toList()
            assertEquals(listOf("Diğer/", "Diğer/Kıyı/", "Diğer/Kıyı/sayfa-01.png",
                "Diğer/Kıyı/sayfa-02.png", "Diğer/Kıyı (2)/", "Diğer/Kıyı (2)/sayfa-01.png",
                "Diğer/Kıyı (2)/sayfa-02.png"), paths)
            val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            zip.getInputStream(zip.getEntry(paths[2])).use { BitmapFactory.decodeStream(it, null, options) }
            assertEquals(1748, options.outWidth)
            assertEquals(2480, options.outHeight)
        }
    }

    private fun threePages(): Book = Book("Öykü").apply {
        pages.add(Book.Page())
        pages.add(Book.Page())
        pages.forEachIndexed { index, page -> page.lines[0] = Book.Paragraph("Bölüm " + (index + 1)) }
    }

    @Test fun selectedPagesStayInSourceOrderAndNoCoverIsInserted() = runBlocking {
        val book = threePages()
        val selected = listOf(3, 1, 3)
        assertEquals("Bölüm 1\n\nBölüm 3", export.bookFile(book, Format.TXT, selected).readText())
        assertEquals("Bölüm 1\n\nBölüm 2\n\nBölüm 3", export.bookFile(book, Format.TXT).readText())
        val document = TertapSerializer.deserialize(export.bookFile(book, Format.TERTAP).readBytes())
        assertEquals(book.id, document.documentId)
        assertEquals("", document.deviceId)
        A5PageRenderer.setPdfWriterForTest { result, out, _ ->
            assertNotSame(Looper.getMainLooper().thread, Thread.currentThread())
            assertNull(result.coverPage)
            assertEquals(listOf(1, 3), result.pages.map { it.pageNumber })
            assertEquals(listOf("Bölüm 1", "Bölüm 3"), result.pages.map { it.lines.first().paragraphText })
            out.write("%PDF".toByteArray())
        }
        assertEquals("%PDF", export.bookFile(book, Format.PDF, selected).readText())
    }

    @Test fun pngBookOrPageListMakesZipOnlyForMultipleImages() = runBlocking {
        val book = threePages()
        val one = export.bookFile(book, Format.PNG, listOf(3))
        assertEquals("png", one.extension)
        assertTrue(one.length() > 0)
        assertEquals("Kıyı.png", export.bookFile(books.first(), Format.PNG).name)
        val files = listOf(export.bookFile(book, Format.PNG), export.bookFile(book, Format.PNG, listOf(3, 1)))
        assertEquals(listOf("Öykü.zip", "Öykü-sayfalar.zip"), files.map { it.name })
        files.forEachIndexed { index, file ->
            ZipFile(file).use { zip ->
                val numbers = if (index == 0) listOf(1, 2, 3) else listOf(1, 3)
                val expected = listOf("Öykü/") + numbers.map { "Öykü/sayfa-0$it.png" }
                assertEquals(expected, zip.entries().asSequence().map { it.name }.toList())
            }
        }
    }

    @Test fun wordSelectionExportsOnlyRequestedPagesInOrder() = runBlocking {
        val book = Book("B")
        book.page().lines[0] = Book.Paragraph("First")
        for (name in listOf("Second", "Third"))
            book.pages.add(Book.Page(name, listOf(Book.Paragraph(name))))
        val file = export.bookFile(book, Format.DOCX, listOf(3, 1))
        ZipFile(file).use { zip ->
            val document = zip.getInputStream(zip.getEntry("word/document.xml")).bufferedReader().readText()
            assertFalse(document.contains("Second"))
            assertTrue(document.indexOf("First") in 0 until document.indexOf("Third"))
            assertTrue(document.contains("w:pageBreakBefore"))
        }
    }
}
