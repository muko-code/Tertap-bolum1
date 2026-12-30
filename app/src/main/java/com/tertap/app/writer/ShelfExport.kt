package com.tertap.app.writer

import com.tertap.app.R
import android.content.ClipData
import android.content.Intent
import androidx.core.content.FileProvider
import com.tertap.core.editor.A5Paginator
import com.tertap.core.editor.A5SourceParagraph
import com.tertap.core.editor.ParagraphFormat
import com.tertap.core.export.DocxExporter
import com.tertap.core.typography.FontMode
import com.tertap.core.storage.TertapSerializer
import kotlinx.coroutines.*
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.text.Normalizer
import java.util.Locale
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

internal class ShelfExport(owner: WriterActivity) {
    private val context = owner.createConfigurationContext(owner.resources.configuration)
    private val store = owner.store
    private val face = owner.fonts.face
    private val font = owner.fontMode
    private val hyphens = owner.hyphens
    private val flex = owner.letterFlex

    enum class Format { TERTAP, TXT, PDF, PNG, DOCX }

    interface Listener {
        fun progress(done: Int, total: Int)
        fun ready(send: Intent)
        fun failed()
    }

    companion object {
        @JvmStatic fun names(shelf: String, books: List<Book>): Intent {
            val text = buildString {
                appendLine(shelf)
                books.forEachIndexed { i, book -> append("\n${i + 1}. ${book.title}") }
            }
            return Intent(Intent.ACTION_SEND).setType("text/plain")
                .putExtra(Intent.EXTRA_SUBJECT, shelf).putExtra(Intent.EXTRA_TEXT, text)
        }

        @JvmStatic fun start(owner: WriterActivity, shelf: String?, books: List<Book>,
                             format: Format, selected: List<Int>?, listener: Listener): Runnable {
            val export = ShelfExport(owner)
            // Paragraphs are immutable. Only copy the mutable page lists on the UI thread.
            val copies = books.map { it.snapshot() }
            val job = CoroutineScope(Dispatchers.Main).launch {
                try {
                    val progress: suspend (Int, Int) -> Unit = { done, total ->
                        withContext(Dispatchers.Main) { listener.progress(done, total) }
                    }
                    val file = if (shelf == null) export.bookFile(copies.single(), format, selected, progress)
                        else export.archive(shelf, copies, format, progress)
                    if (file != null && !owner.isFinishing && !owner.isDestroyed)
                        listener.ready(export.fileIntent(file))
                } catch (cancel: CancellationException) {
                    throw cancel
                } catch (error: Exception) {
                    listener.failed()
                }
            }
            return Runnable { job.cancel() }
        }

        @JvmStatic fun createDocxIntent(title: String, fallback: String) =
            Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = DocxExporter.MIME
                putExtra(Intent.EXTRA_TITLE, safeName(title, fallback) + ".docx")
            }

        private fun safeName(raw: String, fallback: String): String {
            val name = Normalizer.normalize(raw, Normalizer.Form.NFC)
                .replace(Regex("""[\p{Cc}\\/:*?"<>|]"""), "_")
                .trim { it.isWhitespace() || it == '.' }
                .take(72).trimEnd { it.isWhitespace() || it == '.' || it.isHighSurrogate() }
                .ifEmpty { fallback }
            return if (Regex("""(?i)(CON|PRN|AUX|NUL|COM[1-9]|LPT[1-9])(\..*)?""").matches(name))
                "_$name" else name
        }
    }

    fun fileIntent(file: File): Intent {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        return Intent(Intent.ACTION_SEND).apply {
            type = when (file.extension) {
                "zip" -> "application/zip"
                "txt" -> "text/plain"
                "png" -> "image/png"
                "docx" -> DocxExporter.MIME
                "pdf" -> "application/pdf"
                else -> "application/vnd.tertap+json"
            }
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TITLE, file.name)
            clipData = ClipData.newRawUri(file.name, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    private val renderer by lazy { A5PageRenderer(context, face) }

    private val prefs = owner.prefs
    private fun snapshot(book: Book) = WriterActivity.printSnapshot(
        book, hyphens, flex, A5Preferences.load(prefs, book.id)
    )

    fun writeDocx(book: Book, out: OutputStream, selected: List<Int>?,
                  writingFace: WritingFace, mode: FontMode) {
        val family = if (writingFace == WritingFace.DEFAULT) mode.label else context.getString(writingFace.title)
        val pages = selected?.map { book.pages[it - 1] } ?: book.pages
        DocxExporter.write(out, book.title, book.author, family,
            if (AppLanguage.isTurkish(context)) "tr-TR" else "en-US",
            A5Preferences.load(prefs, book.id), pages.map { page ->
                page.lines.map { line ->
                    A5SourceParagraph(line.styled, ParagraphFormat(
                        WriterActivity.toParagraphAlign(line.align), line.indent))
                }
            })
    }

    private fun document(book: Book, format: Format, out: OutputStream) {
        when (format) {
            Format.TERTAP -> out.write(TertapSerializer.serialize(store.externalCopy(book, font)))
            Format.DOCX -> writeDocx(book, out, null, face, font)
            Format.TXT -> out.write(WriterActivity.buildPlainText(book).toByteArray())
            Format.PDF -> renderer.renderPdf(renderer.paginatePdf(snapshot(book)), out)
            Format.PNG -> error("PNG requires page output")
        }
    }

    // The keypad refers to editor pages, which can each span several printed A5 sheets.
    private fun Book.singlePage(number: Int) = Book(id, title).also {
        it.author = author
        it.pages.add(pages[number - 1])
    }

    suspend fun bookFile(book: Book, format: Format, selected: List<Int>? = null,
                         progress: suspend (Int, Int) -> Unit = { _, _ -> }): File = withContext(Dispatchers.IO) {
        val root = safeName(book.title, context.getString(R.string.book))
        val numbers = selected?.distinct()?.sorted() ?: (1..book.pages.size).toList()
        require(numbers.isNotEmpty() && numbers.first() > 0 && numbers.last() <= book.pages.size)
        require(selected == null || format != Format.TERTAP)
        val stem = if (selected == null) root else root + context.getString(R.string.selected_suffix)
        if (format == Format.PNG && numbers.size > 1) {
            return@withContext stage("$stem.zip") { file ->
                ZipOutputStream(file.outputStream().buffered()).use { zip ->
                    zip.setLevel(0)
                    zip.entry("$root/")
                    val digits = maxOf(2, numbers.last().toString().length)
                    numbers.forEachIndexed { index, n ->
                        ensureActive()
                        zip.entry("$root/" + context.getString(R.string.page_file, n.toString().padStart(digits, '0'))) {
                            pageImage(book, n, zip)
                        }
                        progress(index + 1, numbers.size)
                    }
                }
            }
        }
        stage("$stem.${format.name.lowercase()}") { file ->
            file.outputStream().buffered().use { out ->
                when {
                    format == Format.PNG -> pageImage(book, numbers.single(), out)
                    selected == null -> document(book, format, out)
                    format == Format.DOCX -> writeDocx(book, out, numbers, face, font)
                    format == Format.TXT -> numbers.forEachIndexed { i, n ->
                        ensureActive()
                        if (i > 0) out.write("\n\n".toByteArray())
                        document(book.singlePage(n), format, out)
                        if (i + 1 < numbers.size) progress(i + 1, numbers.size)
                    }
                    else -> {
                        val parts = numbers.mapIndexed { i, n ->
                            ensureActive()
                            val part = renderer.paginatePdf(snapshot(book.singlePage(n)))
                            if (i + 1 < numbers.size) progress(i + 1, numbers.size)
                            part
                        }
                        val pages = parts.flatMapIndexed { i, part ->
                            part.pages.map { A5Paginator.renumber(it, numbers[i], part.spec) }
                        }
                        renderer.renderPdf(parts.first().copy(coverPage = null, pages = pages,
                            totalSourceLength = parts.sumOf { it.totalSourceLength }), out)
                    }
                }
            }
            val total = selected?.let { numbers.size } ?: 1
            progress(total, total)
        }
    }

    private fun pageImage(book: Book, number: Int, out: OutputStream) {
        val result = renderer.paginate(snapshot(book.singlePage(number)))
        val sheets = result.pages.map { A5Paginator.renumber(it, number, result.spec) }
        renderer.renderPageImage(sheets, result.spec, out)
    }

    suspend fun archive(shelf: String, books: List<Book>, format: Format,
                        progress: suspend (Int, Int) -> Unit = { _, _ -> }): File? = withContext(Dispatchers.IO) {
        if (books.isEmpty()) return@withContext null
        val root = safeName(shelf, context.getString(R.string.shelf))
        stage("$root.zip") { file ->
            val used = mutableSetOf<String>()
            ZipOutputStream(file.outputStream().buffered()).use { zip ->
                zip.entry("$root/")
                books.forEachIndexed { index, book ->
                    ensureActive()
                    val base = safeName(book.title, context.getString(R.string.book))
                    var name = base
                    var number = 1
                    while (!used.add(name.lowercase(Locale.ROOT))) name = "$base (${++number})"
                    val path = "$root/$name"
                    when (format) {
                        Format.TERTAP, Format.TXT, Format.PDF, Format.DOCX ->
                            zip.entry("$path.${format.name.lowercase()}") { document(book, format, zip) }
                        Format.PNG -> {
                            zip.setLevel(0)
                            zip.entry("$path/")
                            // Keep hard editor page breaks and all overflow sheets of long pages.
                            var sheet = 0
                            val digits = maxOf(2, book.pages.size.toString().length)
                            for (n in 1..book.pages.size) {
                                ensureActive()
                                val result = renderer.paginate(snapshot(book.singlePage(n)))
                                for (page in result.pages) {
                                    ensureActive()
                                    sheet++
                                    val numberText = sheet.toString().padStart(digits, '0')
                                    zip.entry("$path/" + context.getString(R.string.page_file, numberText)) {
                                        renderer.renderPng(A5Paginator.renumber(page, sheet, result.spec), result.spec, zip)
                                    }
                                }
                            }
                        }
                    }
                    progress(index + 1, books.size)
                }
            }
        }
    }

    private suspend fun stage(filename: String, write: suspend (File) -> Unit): File {
        val shared = File(context.cacheDir, "shared/shelves")
        val cutoff = System.currentTimeMillis() - 24 * 60 * 60 * 1000L
        shared.listFiles()?.filter { it.isDirectory && it.lastModified() < cutoff }?.forEach { it.deleteRecursively() }
        // Unique staging directory keeps already shared URIs valid across repeated exports.
        val dir = File(shared, UUID.randomUUID().toString())
        if (!dir.mkdirs()) throw IOException(context.getString(R.string.share_folder_error))
        val file = File(dir, filename)
        var complete = false
        try {
            write(file)
            currentCoroutineContext().ensureActive()
            complete = true
            return file
        } finally {
            if (!complete) dir.deleteRecursively()
        }
    }

    private inline fun ZipOutputStream.entry(path: String, write: () -> Unit = {}) {
        putNextEntry(ZipEntry(path))
        write()
        closeEntry()
    }
}
