package com.tertap.app.writer

import android.graphics.Canvas
import android.os.Looper
import android.text.Spannable
import android.view.View
import android.view.inputmethod.BaseInputConnection
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.ExtractedTextRequest
import android.view.inputmethod.InputConnection
import android.widget.TextView
import com.tertap.app.R
import com.tertap.app.TertapActivity
import com.tertap.core.document.RunStyle
import com.tertap.core.editor.FontLineMetrics
import com.tertap.core.editor.TextMeasurer
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.time.Duration
import java.util.zip.ZipInputStream

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "tr-w360dp-h640dp-xxhdpi", sdk = [28])
class SamsungImeLongPageComposingTest {

    private var controller: ActivityController<TertapActivity>? = null
    private lateinit var activity: WriterActivity
    private lateinit var editor: TertapEditorView

    @Before
    fun setUp() {
        RuntimeEnvironment.getApplication()
            .getSharedPreferences("writer", 0)
            .edit()
            .clear()
            .putBoolean("guideSeen", true)
            .commit()
        val built = Robolectric.buildActivity(TertapActivity::class.java).setup()
        controller = built
        activity = built.get()
        editor = activity.editorView
        installRealisticProportionalMeasurer(editor)
        shadowOf(Looper.getMainLooper()).idle()
    }

    @After
    fun tearDown() {
        A5PageRenderer.setPdfWriterForTest(null)
        controller?.pause()?.stop()?.destroy()
    }

    /**
     * Regression test for the Samsung Keyboard >1024-char cursor teleportation, word-corruption
     * (`ygiri` / `youygulama` written ~70-130 chars back into `...kültür yok 2026 aralık...`),
     * and ~0.5-1s idle composing-underline disappearance / 2-line scroll jump on Page 2/2 with
     * `***` (`---`) scene dividers and 170+ Turkish words across ALL 4 combinations of
     * `(hyphens, letterFlex)`.
     */
    @Test
    fun samsungImeComposingAtEndOf170PlusWordPageWithSceneDividerStaysAnchoredInAllFourTypographyCombinations() {
        val combos = listOf(
            true to true,
            false to true,
            true to false,
            false to false,
        )

        for ((hyphensEnabled, flexEnabled) in combos) {
            val label = "hyphens=$hyphensEnabled, letterFlex=$flexEnabled"
            val book = buildTwoPageTurkishBookEndingWith("2027 gir")
            activity.setHyphens(hyphensEnabled)
            activity.setLetterFlex(flexEnabled)
            activity.open(book, 1, 0, false)
            measurePhoneViewportWithIme(editor, activity)
            editor.requestFocus()

            val initialText = editor.document.text()
            val wordCountOnPage2 = countTurkishWords(initialText)
            assertTrue("$label: Page 2/2 must have 170+ words (was $wordCountOnPage2)", wordCountOnPage2 >= 170)
            assertTrue("$label: Page 2/2 must exceed 1024 UTF-16 chars (was ${initialText.length})", initialText.length > 1090)
            assertTrue("$label: Page 2/2 must contain scene divider paragraph", initialText.contains("\n---\n"))

            // Confirm the fixed region "...kültür yok 2026 aralık..." sits right around offset ~1015..1045
            // (~70-130 chars before the end), exactly where the old 1024-window bug teleported!
            val landmark = "kültür yok 2026 aralık"
            val landmarkIndex = initialText.indexOf(landmark)
            assertTrue("$label: Landmark must exist around offset ~1024 (was $landmarkIndex)", landmarkIndex in 995..1040)

            // Move caret to the very end of Page 2/2 ("...2027 gir|") and scroll to show the caret.
            editor.imeController.moveCursorExternally(initialText.length)
            editor.ensureCursorVisible()
            assertEquals("$label: Caret at end", initialText.length, editor.cursorOffset)

            val ic = editor.onCreateInputConnection(EditorInfo())
            val monitorReq = ExtractedTextRequest().apply {
                token = 42
                flags = InputConnection.GET_TEXT_WITH_STYLES
            }
            val extractedBefore = ic.getExtractedText(monitorReq, InputConnection.GET_EXTRACTED_TEXT_MONITOR)
            assertEquals("$label: ExtractedText.startOffset MUST be 0", 0, extractedBefore.startOffset)
            assertEquals("$label: ExtractedText must carry full page text", initialText, extractedBefore.text.toString())
            assertEquals("$label: ExtractedText.selectionStart MUST NOT clamp to 1024", initialText.length, extractedBefore.selectionStart)
            assertEquals("$label: ExtractedText.selectionEnd MUST NOT clamp to 1024", initialText.length, extractedBefore.selectionEnd)

            // 1) Simulate Samsung Keyboard activating composition on the trailing word "gir"
            // using the coordinates returned by ExtractedText, then typing 'i' and 'ş' ("giriş").
            val girStart = extractedBefore.selectionStart - 3
            assertEquals("gir", extractedBefore.text.subSequence(girStart, extractedBefore.selectionStart).toString())

            ic.beginBatchEdit()
            ic.setComposingRegion(girStart, extractedBefore.selectionStart)
            ic.setComposingText("giri", 1)
            ic.endBatchEdit()

            assertTrue("$label: Composing must remain active", editor.imeController.hasComposing)
            assertEquals("$label: Composing start anchored at end word", girStart, editor.imeController.composingStart)
            assertEquals("$label: Composing end anchored at end word", girStart + 4, editor.imeController.composingEnd)
            assertEquals("$label: Cursor must stay at document end", editor.document.length, editor.cursorOffset)
            assertTrue("$label: Trailing word must become '2027 giri'", editor.document.text().endsWith("2027 giri"))
            assertTrue("$label: Landmark around 1024 must never be corrupted into 'ygiri'", editor.document.text().contains(landmark))
            assertFalse(editor.document.text().contains("ygiri"))

            // Add 'ş', delete 'ş' inside composing, and add 'ş' again ("giriş").
            ic.setComposingText("giriş", 1)
            assertEquals(girStart + 5, editor.cursorOffset)
            ic.setComposingText("giri", 1)
            assertEquals(girStart + 4, editor.cursorOffset)
            ic.setComposingText("giriş", 1)
            assertEquals(girStart + 5, editor.cursorOffset)
            assertTrue(editor.document.text().endsWith("2027 giriş"))

            // Verify styled ExtractedText exposes real framework SPAN_COMPOSING at [girStart, girStart + 5).
            val styledDuringGir = ic.getExtractedText(monitorReq, 0).text as Spannable
            assertEquals(girStart, BaseInputConnection.getComposingSpanStart(styledDuringGir))
            assertEquals(girStart + 5, BaseInputConnection.getComposingSpanEnd(styledDuringGir))

            // 2) Simulate ~0.7s typing pause (status strip is STILL "Yazılıyor", before 1.5s "Kaydedildi").
            val scrollBeforeIdlePause = editor.scrollYPx
            val statusStrip = activity.findViewById<TextView>(R.id.writer_status)
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(700))
            assertTrue(
                "$label: Status must still say Yazılıyor at 700ms (was '${statusStrip.text}')",
                statusStrip.text.toString().contains(activity.getString(R.string.typing)),
            )
            assertTrue("$label: Composing underline must remain active during 700ms pause", editor.imeController.hasComposing)
            assertEquals("$label: Composing start unchanged after 700ms", girStart, editor.imeController.composingStart)
            assertEquals("$label: Composing end unchanged after 700ms", girStart + 5, editor.imeController.composingEnd)
            assertEquals("$label: ScrollY must not jump during 700ms pause", scrollBeforeIdlePause, editor.scrollYPx, 0.01f)

            // Even if IME commits composition via finishComposingText() during idle, scrollY and cursor MUST NOT jump!
            ic.finishComposingText()
            assertFalse(editor.imeController.hasComposing)
            assertEquals("$label: Cursor must not move on finishComposingText", editor.document.length, editor.cursorOffset)
            assertEquals("$label: ScrollY must not jump on finishComposingText", scrollBeforeIdlePause, editor.scrollYPx, 0.01f)

            // 3) Now append " ve tertap uygul", re-enter Samsung Keyboard composing on "uygul",
            // type/delete letters -> "uygulama", run live paragraph format refresh AND 1.6s debounced autosave!
            ic.commitText(" ve tertap uygul", 1)
            val afterUygul = ic.getExtractedText(monitorReq, 0)
            val uygulStart = afterUygul.selectionStart - 5
            assertEquals("uygul", afterUygul.text.subSequence(uygulStart, afterUygul.selectionStart).toString())

            ic.beginBatchEdit()
            ic.setComposingRegion(uygulStart, afterUygul.selectionStart)
            ic.setComposingText("uygula", 1)
            ic.endBatchEdit()
            ic.setComposingText("uygulama", 1)
            // Delete one letter via composing ('a') and re-add ('a').
            ic.setComposingText("uygulam", 1)
            assertEquals(uygulStart + 7, editor.cursorOffset)
            assertEquals(uygulStart, editor.imeController.composingStart)
            assertEquals(uygulStart + 7, editor.imeController.composingEnd)
            ic.setComposingText("uygulama", 1)

            val expectedEndOffset = uygulStart + 8
            val scrollDuringComposing = editor.scrollYPx

            // Trigger live paragraph style/alignment refresh and canvas draw while composing is active!
            activity.editorFormat(Book.Align.L)
            activity.editorFormat(Book.Align.J)
            editor.draw(Canvas())

            // Let debounced 1.5s SaveQueue autosave fire completely while composing is STILL active!
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(1700))
            Thread.sleep(40)
            shadowOf(Looper.getMainLooper()).idle()

            assertTrue("$label: Composing span MUST survive paragraph format refresh & debounced autosave", editor.imeController.hasComposing)
            assertEquals("$label: Composing start intact", uygulStart, editor.imeController.composingStart)
            assertEquals("$label: Composing end intact", expectedEndOffset, editor.imeController.composingEnd)
            assertEquals("$label: Cursor offset intact at very end", expectedEndOffset, editor.cursorOffset)
            assertEquals("$label: ScrollY must stay stable across reformat & autosave", scrollDuringComposing, editor.scrollYPx, 0.01f)
            assertTrue("$label: Text must end with 'tertap uygulama'", editor.document.text().endsWith("2027 giriş ve tertap uygulama"))
            assertTrue("$label: Landmark around 1024 must remain untouched", editor.document.text().contains(landmark))
            assertFalse("$label: Must never produce 'youygulama'", editor.document.text().contains("youygulama"))
            assertFalse("$label: Must never produce 'youygulma'", editor.document.text().contains("youygulma"))
            assertTrue("$label: Scene divider '---' must remain intact", editor.document.text().contains("\n---\n"))

            // Also verify post-commit deleteSurroundingText + re-insert at end of >1150-char page.
            ic.finishComposingText()
            ic.deleteSurroundingText(1, 0) // "uygulam"
            assertTrue(editor.document.text().endsWith("tertap uygulam"))
            assertEquals(editor.document.length, editor.cursorOffset)
            ic.commitText("a", 1)
            assertTrue(editor.document.text().endsWith("tertap uygulama"))
            assertEquals(editor.document.length, editor.cursorOffset)

            // Verify A5 PDF pagination & offline DOCX export remain intact on this multi-page book with scene divider.
            val snapshot = activity.captureBookExportSnapshot(book)
            val renderer = A5PageRenderer(activity, activity.fonts.face)
            val pdfPagination = renderer.paginatePdf(snapshot)
            assertTrue("$label: A5 PDF pagination must produce body pages", pdfPagination.bodyPageCount >= 1)
            assertTrue(
                "$label: A5 PDF pagination must preserve scene divider line",
                pdfPagination.pages.any { p -> p.lines.any { it.visualLine.isDivider } },
            )

            val docxBytes = ByteArrayOutputStream()
            runBlocking {
                ShelfExport(activity).writeDocx(book.snapshot(), docxBytes, null, activity.fonts.face, activity.fontMode)
            }
            val zipEntries = ArrayList<String>()
            var documentXml = ""
            ZipInputStream(docxBytes.toByteArray().inputStream()).use { zis ->
                while (true) {
                    val entry = zis.nextEntry ?: break
                    zipEntries.add(entry.name)
                    if (entry.name == "word/document.xml") {
                        documentXml = zis.readBytes().toString(Charsets.UTF_8)
                    }
                }
            }
            assertTrue("$label: DOCX must contain word/document.xml", zipEntries.contains("word/document.xml"))
            assertTrue(
                "$label: DOCX must preserve editable scene divider paragraph '---'",
                documentXml.contains("""<w:t xml:space="preserve">---</w:t>"""),
            )
            assertTrue("$label: DOCX must preserve final composed text", documentXml.contains("tertap uygulama"))
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    @Test
    @Config(qualifiers = "tr-w360dp-h640dp-xxhdpi", sdk = [33])
    fun api33SurroundingTextAndTakeSnapshotReportTrueOffsetBeyond1024AndPreserveActiveComposing() {
        val book = buildTwoPageTurkishBookEndingWith("tertap uygul")
        activity.open(book, 1, 0, false)
        measurePhoneViewportWithIme(editor, activity)
        editor.requestFocus()

        val fullLen = editor.document.length
        assertTrue("Expected >1090 UTF-16 chars on Page 2/2 (was $fullLen)", fullLen > 1090)
        editor.imeController.moveCursorExternally(fullLen)

        val ic = editor.onCreateInputConnection(EditorInfo())
        val wordStart = fullLen - 5
        ic.setComposingRegion(wordStart, fullLen)
        ic.setComposingText("uygulama", 1)
        val expectedEnd = wordStart + 8

        val surrounding = ic.getSurroundingText(1024, 1024, InputConnection.GET_TEXT_WITH_STYLES)
        assertNotNull(surrounding)
        assertTrue("SurroundingText.offset MUST be >= 0 (was ${surrounding!!.offset})", surrounding.offset > 0)
        assertEquals(
            "SurroundingText offset + selectionStart MUST equal true cursorOffset",
            expectedEnd,
            surrounding.offset + surrounding.selectionStart,
        )
        val styledSlice = surrounding.text as android.text.Spanned
        val composingSpans = styledSlice.getSpans(0, styledSlice.length, Any::class.java)
            .filter { (styledSlice.getSpanFlags(it) and android.text.Spanned.SPAN_COMPOSING) != 0 }
        assertTrue("Parcelable SPAN_COMPOSING must survive SurroundingText filtering", composingSpans.isNotEmpty())
        assertEquals(
            expectedEnd - 8 - surrounding.offset,
            styledSlice.getSpanStart(composingSpans.first()),
        )
        assertEquals(
            expectedEnd - surrounding.offset,
            styledSlice.getSpanEnd(composingSpans.first()),
        )

        val snapshot = ic.takeSnapshot()
        assertNotNull(snapshot)
        assertEquals("TextSnapshot.selectionStart MUST NOT clamp to 1024", expectedEnd, snapshot!!.selectionStart)
        assertEquals("TextSnapshot.selectionEnd MUST NOT clamp to 1024", expectedEnd, snapshot.selectionEnd)
        assertEquals("TextSnapshot.compositionStart MUST reflect active composing", wordStart, snapshot.compositionStart)
        assertEquals("TextSnapshot.compositionEnd MUST reflect active composing", expectedEnd, snapshot.compositionEnd)
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun buildTwoPageTurkishBookEndingWith(endingPhrase: String): Book {
        val book = Book("Kış Defteri")
        // Page 1/2
        book.pages[0].lines.clear()
        book.pages[0].lines.add(Book.Paragraph("# Birinci Bölüm", Book.Align.C, false))
        book.pages[0].lines.add(
            Book.Paragraph(
                "Sabahın erken saatlerinde rıhtımdaki sis yavaşça dağılırken eski defterin ilk sayfasını açtım.",
                Book.Align.J,
                true,
            ),
        )

        // Page 2/2: 171+ Turkish words (~1172 chars) across 4 paragraphs including `---` (`* * *` scene divider),
        // placing "...kültür yok 2026 aralık..." right across offset 1024 (~145 chars before the end).
        val page2 = Book.Page()
        page2.lines.clear()
        page2.lines.add(
            Book.Paragraph(
                "İkinci sayfada sert rüzgâr eski taş sokakların içinden geçerken camın önündeki küçük masaya oturdum " +
                    "ve bu çok uzun öykünün sesini dinlemeye koyuldum. Şehrin en uzak kıyılarından gelen vapur sesleri " +
                    "akşam karanlığına karışıyor, dar sokağın lambaları birer birer yanarken defterin boş kenarına " +
                    "aldığım kısa notlar yeni bir bölümün çatısını sessizce kuruyordu. Uzun yıllar boyu sakladığımız " +
                    "eski mektuplar çekmecenin en alt gözünde duruyor, her satırda geçmiş günlerin izi hep yeniden " +
                    "canlanıyordu.",
                Book.Align.J,
                true,
            ),
        )
        page2.lines.add(
            Book.Paragraph(
                "Yağmur cama ince damlalar halinde düşerken sobanın üstündeki demlikten çıkan sıcak buhar " +
                    "odanın soğuk havasını biraz olsun ısıtıyordu. Üst raftaki sararmış defterleri tek tek " +
                    "indirip eski notları baştan sona okudum, yarım kalan yerlerin yanına kurşun kalemle " +
                    "ince çizgiler çektim ve gece yarısına doğru eski saatin tekdüze sesi eşliğinde " +
                    "metnin son kısmını sabırla yazmaya koyuldum.",
                Book.Align.J,
                true,
            ),
        )
        page2.lines.add(Book.Paragraph("---", Book.Align.C, false))
        page2.lines.add(
            Book.Paragraph(
                "Sahne değişince küçük gar çayhanesinde oturan yaşlı yolcular sessizce yolu izledi. Masada " +
                    "eski bir gazete vardı; bu hız çağında derin kültür yok 2026 aralık ayında " +
                    "açtığımız bu sade siyah defter ile gece gündüz hiç durmadan her gün adım adım temiz ve yeni " +
                    "satırlar kurduk şimdi de $endingPhrase",
                Book.Align.J,
                true,
            ),
        )
        book.pages.add(page2)
        book.position(1, page2.lines.size - 1, page2.lines.last().text.length)
        return book
    }

    private fun countTurkishWords(text: String): Int =
        text.split(Regex("\\s+")).count { token ->
            token.isNotEmpty() && token != "---"
        }

    private fun installRealisticProportionalMeasurer(view: TertapEditorView) {
        view.setTextMeasurerForTest(
            object : TextMeasurer {
                override fun measureText(
                    text: CharSequence,
                    start: Int,
                    end: Int,
                    style: RunStyle,
                    fontSizePt: Float,
                    wdth: Float,
                    letterSpacingEm: Float,
                ): Float {
                    val widthFactor = (wdth / 100f) + letterSpacingEm
                    var total = 0f
                    for (i in start until end) {
                        val c = text[i]
                        if (c == '\u00AD') continue
                        total += (if (c == ' ') fontSizePt * 0.30f else fontSizePt * 0.48f) * widthFactor
                    }
                    return total
                }

                override fun lineMetrics(style: RunStyle, fontSizePt: Float): FontLineMetrics =
                    FontLineMetrics(fontSizePt * 0.8f, fontSizePt * 0.2f)
            },
        )
    }

    private fun measurePhoneViewportWithIme(view: TertapEditorView, host: WriterActivity) {
        val root = host.findViewById<View>(R.id.activity_tertap_root_view)
        val imeHeightPx = 820
        root.setPadding(0, 0, 0, imeHeightPx)
        shadowOf(Looper.getMainLooper()).idle()
        view.setImeBottomInsetPx(imeHeightPx, root.height)
        shadowOf(Looper.getMainLooper()).idle()
    }
}
