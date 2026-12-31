package com.tertap.core.editor

import com.tertap.core.document.TertapDocument
import com.tertap.core.text.TurkishTextRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.text.Normalizer

class TertapImeControllerTest {

    private class RecordingCallbacks : ImeHostCallbacks {
        var docChangeCount = 0
        var committedChangeCount = 0
        var selectionUpdateCount = 0
        var restartInputCount = 0
        var lastSelStart = -1
        var lastSelEnd = -1
        var lastCompStart = -1
        var lastCompEnd = -1

        override fun onDocumentChanged(contentCommitted: Boolean) {
            docChangeCount++
            if (contentCommitted) committedChangeCount++
        }

        override fun onUpdateSelection(selStart: Int, selEnd: Int, composingStart: Int, composingEnd: Int) {
            selectionUpdateCount++
            lastSelStart = selStart
            lastSelEnd = selEnd
            lastCompStart = composingStart
            lastCompEnd = composingEnd
        }

        override fun onRequestRestartInput() {
            restartInputCount++
        }
    }

    @Test
    fun samsungKeyboardComposingDoesNotBloatUndoAndCommitsCleanly() {
        val cb = RecordingCallbacks()
        val doc = TertapDocument()
        val ime = TertapImeController(doc, cb)

        // Intermediate composing steps (like Samsung Keyboard typing "İstanbul").
        ime.setComposingText("I\u0307", 1) // NFD 'İ'
        assertEquals("İ", doc.text())
        assertTrue(TurkishTextRules.isNfc(doc.text()))
        assertEquals(0, doc.undoDepth) // Undo stack MUST NOT grow during composing!

        ime.setComposingText("I\u0307st", 1)
        ime.setComposingText("I\u0307stanbul", 1)
        assertEquals("İstanbul", doc.text())
        assertEquals(0, ime.composingStart)
        assertEquals(8, ime.composingEnd)
        assertEquals(0, doc.undoDepth)

        // Commit word with trailing space -> single clean Undo op!
        ime.commitText("İstanbul ", 1)
        assertEquals("İstanbul ", doc.text())
        assertFalse(ime.hasComposing)
        assertEquals(9, ime.cursorOffset)
        assertEquals(1, doc.undoDepth)

        // Single undo removes the entire committed word cleanly.
        assertTrue(ime.performUndo())
        assertEquals("", doc.text())
        assertEquals(0, ime.cursorOffset)
        assertTrue(cb.restartInputCount >= 1)
    }

    @Test
    fun batchEditDefersSelectionAndRedrawNotificationsUntilOutermostEndBatchEdit() {
        val cb = RecordingCallbacks()
        val doc = TertapDocument.fromText("merhaba")
        val ime = TertapImeController(doc, cb)
        ime.setSelection(7, 7)
        val beforeDocChanges = cb.docChangeCount
        val beforeSelUpdates = cb.selectionUpdateCount

        // Nested Samsung batch edit (e.g. composing + space + selection).
        ime.beginBatchEdit()
        ime.beginBatchEdit()
        ime.setComposingText(" dünya", 1)
        ime.finishComposingText()
        // Nothing emitted while inside batch!
        assertEquals(beforeDocChanges, cb.docChangeCount)
        assertEquals(beforeSelUpdates, cb.selectionUpdateCount)

        assertTrue(ime.endBatchEdit()) // still depth 1 -> still deferred
        assertEquals(beforeDocChanges, cb.docChangeCount)
        assertEquals(beforeSelUpdates, cb.selectionUpdateCount)

        assertFalse(ime.endBatchEdit()) // depth 0 -> flushed ONCE!
        assertEquals(beforeDocChanges + 1, cb.docChangeCount)
        assertEquals(beforeSelUpdates + 1, cb.selectionUpdateCount)
        assertEquals("merhaba dünya", doc.text())
        assertEquals(13, cb.lastSelEnd)
    }

    @Test
    fun externalCursorMoveAndFocusLossClearComposingAndTriggerRestartInput() {
        val cb = RecordingCallbacks()
        val doc = TertapDocument.fromText("Sabah güneşi")
        val ime = TertapImeController(doc, cb)
        ime.setSelection(12, 12)
        ime.setComposingText(" doğdu", 1)
        assertTrue(ime.hasComposing)

        val restartsBefore = cb.restartInputCount
        ime.moveCursorExternally(0)
        assertFalse("Composing must clear on external tap/cursor jump", ime.hasComposing)
        assertEquals(0, ime.cursorOffset)
        assertEquals(restartsBefore + 1, cb.restartInputCount)
        assertEquals("Sabah güneşi doğdu", doc.text())

        // Focus loss while composing also commits, clears composing, and requests restartInput.
        ime.setComposingText("İlk ", 1)
        assertTrue(ime.hasComposing)
        val restartsBeforeBlur = cb.restartInputCount
        ime.onFocusLost()
        assertFalse(ime.hasComposing)
        assertEquals(restartsBeforeBlur + 1, cb.restartInputCount)
        assertEquals("İlk Sabah güneşi doğdu", doc.text())
    }

    @Test
    fun windowedGetTextBeforeAndAfterCursorNeverCopiesWholeDocument() {
        val bigText = "a".repeat(6000) + "MERHABA" + "b".repeat(6000)
        val doc = TertapDocument.fromText(bigText)
        val ime = TertapImeController(doc)
        ime.setSelection(6003, 6003) // between "MER" and "HABA"

        assertEquals("MER", ime.getTextBeforeCursor(3))
        assertEquals("HABA", ime.getTextAfterCursor(4))

        // Huge request from buggy IME is capped safely at MAX_IME_WINDOW_CHARS.
        assertEquals(TertapImeController.MAX_IME_WINDOW_CHARS, ime.getTextBeforeCursor(1_000_000).length)
        assertEquals(TertapImeController.MAX_IME_WINDOW_CHARS, ime.getTextAfterCursor(1_000_000).length)
        assertNull(ime.getSelectedText())
    }

    @Test
    fun graphemeSafeDeleteNeverSplitsEmojiCombiningMarkOrTurkishLetters() {
        // 1. Surrogate pair emoji: "a📚" (UTF-16 length 3) -> deleteSurroundingText(1, 0) deletes whole emoji!
        val emojiDoc = TertapDocument.fromText("a\uD83D\uDCDA")
        val ime1 = TertapImeController(emojiDoc)
        ime1.setSelection(3, 3)
        ime1.deleteSurroundingText(1, 0)
        assertEquals("a", emojiDoc.text())
        assertEquals(1, ime1.cursorOffset)

        // 2. Same with raw KEYCODE_DEL (handleBackspaceKey) + start/end boundary safety.
        val emojiDoc2 = TertapDocument.fromText("x\uD83D\uDCDA")
        val ime2 = TertapImeController(emojiDoc2)
        ime2.setSelection(3, 3)
        ime2.handleBackspaceKey()
        assertEquals("x", emojiDoc2.text())
        ime2.handleBackspaceKey()
        assertEquals("", emojiDoc2.text())
        // Deleting at offset 0 must not crash.
        ime2.handleBackspaceKey()
        ime2.deleteSurroundingText(5, 5)
        ime2.deleteSurroundingTextInCodePoints(5, 5)
        assertEquals("", emojiDoc2.text())

        // 3. Combining mark sequence that remains multi-code-unit in NFC (base 'x' + combining acute U+0301).
        val combining = "a" + "x\u0301" + "z"
        assertTrue(Normalizer.isNormalized(combining, Normalizer.Form.NFC))
        assertEquals(4, combining.length)
        val combDoc = TertapDocument.fromText(combining)
        val ime3 = TertapImeController(combDoc)
        ime3.setSelection(3, 3) // right after x\u0301
        ime3.deleteSurroundingText(1, 0)
        assertEquals("az", combDoc.text())

        // 4. Turkish NFC letters deleted cleanly one by one.
        val trDoc = TertapDocument.fromText("dağ")
        val ime4 = TertapImeController(trDoc)
        ime4.setSelection(3, 3)
        ime4.deleteSurroundingText(1, 0)
        assertEquals("da", trDoc.text())
    }

    @Test
    fun stateSnapshotRestorationClampsCursorAndScrollPtSafelyWhenDocumentShrinks() {
        val shortDoc = TertapDocument.fromText("kısa\uD83D\uDCDA") // length 6, emoji at 4..6
        val ime = TertapImeController(shortDoc)

        // Saved state came from a much longer document before process death.
        val restored = ime.restoreState(EditorStateSnapshot(cursorOffset = 9999, scrollYPt = 5000f), maxScrollYPt = 120f)
        assertEquals(6, restored.cursorOffset)
        assertEquals(120f, restored.scrollYPt, 0.001f)
        assertEquals(6, ime.cursorOffset)

        // Saved cursor pointing into the middle of an emoji (offset 5) snaps to grapheme boundary 4.
        val midEmoji = ime.restoreState(EditorStateSnapshot(cursorOffset = 5, scrollYPt = Float.NaN), maxScrollYPt = 100f)
        assertEquals(4, midEmoji.cursorOffset)
        assertEquals(0f, midEmoji.scrollYPt, 0.001f)

        // Negative values clamp cleanly to 0.
        val negative = ime.restoreState(EditorStateSnapshot(cursorOffset = -50, scrollYPt = -100f), maxScrollYPt = 0f)
        assertEquals(0, negative.cursorOffset)
        assertEquals(0f, negative.scrollYPt, 0.001f)
    }

    @Test
    fun surroundingSliceBeyond1024CharsPreservesExactDocumentOffsetAndGraphemeBoundaries() {
        val prefix = "kelime ".repeat(165) + "\uD83D\uDCDA" // > 1150 UTF-16 chars ending with surrogate pair
        val tail = "2027 giriş"
        val doc = TertapDocument.fromText(prefix + tail)
        val cb = RecordingCallbacks()
        val ime = TertapImeController(doc, cb)
        ime.setSelection(doc.length, doc.length)

        val window = ime.surroundingSlice(1024, 1024)
        assertTrue("Expected window start > 0 on >1024 char page", window.startOffsetInDocument > 0)
        assertEquals(
            "startOffsetInDocument + selectionStartInWindow MUST equal exact cursorOffset",
            doc.length,
            window.startOffsetInDocument + window.selectionStartInWindow,
        )
        assertEquals(doc.length, window.startOffsetInDocument + window.selectionEndInWindow)
        assertTrue(window.text.endsWith(tail))

        // Force cut landing right on the low surrogate of 📚 (prefix.length - 1): snapFloor must include full emoji!
        val cutAtLowSurrogate = doc.length - (prefix.length - 1)
        val emojiWindow = ime.surroundingSlice(cutAtLowSurrogate, 0)
        assertEquals(prefix.length - 2, emojiWindow.startOffsetInDocument)
        assertTrue(emojiWindow.text.startsWith("\uD83D\uDCDA"))
    }

    @Test
    fun setComposingRegionAndFinishComposingDoNotEmitSpuriousUpdateSelectionAndDeleteSurroundingPreservesComposing() {
        var composingRegionCallbacks = 0
        val cb = object : ImeHostCallbacks {
            var selUpdates = 0
            var docChanges = 0
            override fun onDocumentChanged(contentCommitted: Boolean) {
                docChanges++
            }
            override fun onUpdateSelection(selStart: Int, selEnd: Int, composingStart: Int, composingEnd: Int) {
                selUpdates++
            }
            override fun onComposingRegionChanged() {
                composingRegionCallbacks++
            }
            override fun onRequestRestartInput() {}
        }
        val doc = TertapDocument.fromText("tertap  uygulama")
        val ime = TertapImeController(doc, cb)
        ime.setSelection(doc.length, doc.length)
        cb.selUpdates = 0

        // Per AOSP InputConnection.setComposingRegion contract: must NOT emit updateSelection.
        ime.setComposingRegion(8, 16)
        assertTrue(ime.hasComposing)
        assertEquals(8, ime.composingStart)
        assertEquals(16, ime.composingEnd)
        assertEquals(0, cb.selUpdates)
        assertEquals(1, composingRegionCallbacks)

        // Per AOSP BaseInputConnection.deleteSurroundingText: deletes BEFORE composing span [8, 16)
        // (removing the extra space at index 7) while keeping "uygulama" composing at [7, 15)!
        ime.deleteSurroundingText(1, 0)
        assertEquals("tertap uygulama", doc.text())
        assertTrue(ime.hasComposing)
        assertEquals(7, ime.composingStart)
        assertEquals(15, ime.composingEnd)
        assertEquals(15, ime.cursorOffset)

        // finishComposingText clears composing without mutating text or moving cursor.
        val selUpdatesBeforeFinish = cb.selUpdates
        ime.finishComposingText()
        assertFalse(ime.hasComposing)
        assertEquals(15, ime.cursorOffset)
        assertEquals(selUpdatesBeforeFinish, cb.selUpdates)

        // Android 14+ replaceText replaces arbitrary range directly and clears composing.
        ime.setComposingRegion(7, 15)
        assertTrue(ime.replaceText(7, 15, "editörü", 1))
        assertFalse(ime.hasComposing)
        assertEquals("tertap editörü", doc.text())
        assertEquals(doc.length, ime.cursorOffset)
    }

    @Test
    fun setSelectionClearsStaleComposingAnchorAndUpdateComposingPreviewEarlyReturnPreservesWordAndUnderline() {
        val doc = TertapDocument.fromText("kültür  2026 aralık sonu tertap uygul")
        val cb = RecordingCallbacks()
        val ime = TertapImeController(doc, cb)

        // 1) Start composing "yok" at index 7 ("kültür | 2026..."), then move caret via setSelection to end
        // WITHOUT calling finishComposingText (e.g. Samsung Keyboard spacebar trackpad cursor slide).
        ime.setSelection(7, 7)
        ime.setComposingText("yok", 1)
        assertTrue(ime.hasComposing)
        assertEquals("kültür yok 2026 aralık sonu tertap uygul", doc.text())

        val endBefore = doc.length
        ime.setSelection(endBefore, endBefore)
        assertFalse("setSelection moving caret MUST clear stale composingOrigin* anchor", ime.hasComposing)
        assertEquals(-1, ime.composingStart)
        assertEquals(-1, ime.composingEnd)
        assertFalse(doc.hasComposingPreview)

        // Next composing keystroke at end MUST write at the end ("uygul" + "a"), NEVER back at "kültür yok"!
        ime.setComposingText("ama", 1)
        assertEquals("kültür yok 2026 aralık sonu tertap uygulama", doc.text())
        assertEquals(doc.length, ime.cursorOffset)
        ime.finishComposingText()

        // 2) Verify updateComposingPreview early-return (`clean == text(originStart, originEnd)`):
        // re-composing an existing word ("uygulama") or deleting back to the original word during a pause
        // MUST preserve both the word in the document and the active composing underline!
        val wordStart = doc.length - "uygulama".length
        ime.setComposingRegion(wordStart, doc.length)
        ime.setComposingText("uygulama", 1) // triggers updateComposingPreview early return
        assertTrue("Composing underline must remain active on early-return", ime.hasComposing)
        assertEquals(wordStart, ime.composingStart)
        assertEquals(doc.length, ime.composingEnd)
        assertTrue(doc.text().endsWith("tertap uygulama"))

        // Extend to "uygulaması", then revert back to "uygulama" (again hitting early-return after discard):
        ime.setComposingText("uygulaması", 1)
        assertTrue(doc.text().endsWith("tertap uygulaması"))
        ime.setComposingText("uygulama", 1)
        assertTrue("Reverting to origin text must keep word and composing underline intact", ime.hasComposing)
        assertEquals(wordStart, ime.composingStart)
        assertEquals(wordStart + "uygulama".length, ime.composingEnd)
        assertTrue(doc.text().endsWith("tertap uygulama"))
    }
}
