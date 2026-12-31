package com.tertap.app.writer

import android.os.Build
import android.text.InputType
import android.text.SpannableString
import android.text.Spanned
import android.text.TextUtils
import android.text.style.UnderlineSpan
import android.view.KeyEvent
import android.view.inputmethod.BaseInputConnection
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.ExtractedText
import android.view.inputmethod.ExtractedTextRequest
import android.view.inputmethod.InputConnection
import android.view.inputmethod.SurroundingText
import android.view.inputmethod.TextAttribute
import android.view.inputmethod.TextSnapshot
import androidx.annotation.RequiresApi
import androidx.core.view.inputmethod.EditorInfoCompat
import com.tertap.core.editor.TertapImeController

/**
 * Samsung Keyboard (One UI) and Turkish IME compatible `InputConnection` for [TertapEditorView].
 *
 * - Returns full-page `0`-based [ExtractedText] (`startOffset = 0`) and honors
 *   [InputConnection.GET_EXTRACTED_TEXT_MONITOR] so Samsung Keyboard never misinterprets a
 *   windowed `selectionStart = 1024` as absolute document offset `1024` once a page exceeds
 *   1024 characters (~160+ words).
 * - Overrides API 31+ [getSurroundingText], API 33+ [takeSnapshot], API 34+ [replaceText], and
 *   [getCursorCapsMode] so `BaseInputConnection`'s dummy `mEditable` never reports `offset = -1`,
 *   clamped `selectionStart = 1024`, or lost `composingStart = -1`.
 */
class TertapInputConnection(
    private val editorView: TertapEditorView,
    private val controller: TertapImeController,
) : BaseInputConnection(editorView, false) {

    override fun beginBatchEdit(): Boolean = controller.beginBatchEdit()

    override fun endBatchEdit(): Boolean = controller.endBatchEdit()

    override fun commitText(text: CharSequence?, newCursorPosition: Int): Boolean =
        controller.commitText(text, newCursorPosition)

    override fun setComposingText(text: CharSequence?, newCursorPosition: Int): Boolean =
        controller.setComposingText(text, newCursorPosition)

    override fun setComposingRegion(start: Int, end: Int): Boolean =
        controller.setComposingRegion(start, end)

    override fun finishComposingText(): Boolean = controller.finishComposingText()

    override fun deleteSurroundingText(beforeLength: Int, afterLength: Int): Boolean =
        controller.deleteSurroundingText(beforeLength, afterLength)

    override fun deleteSurroundingTextInCodePoints(beforeLength: Int, afterLength: Int): Boolean =
        controller.deleteSurroundingTextInCodePoints(beforeLength, afterLength)

    override fun setSelection(start: Int, end: Int): Boolean =
        controller.setSelection(start, end)

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    override fun replaceText(
        start: Int,
        end: Int,
        text: CharSequence,
        newCursorPosition: Int,
        textAttribute: TextAttribute?,
    ): Boolean = controller.replaceText(start, end, text, newCursorPosition)

    override fun getCursorCapsMode(reqModes: Int): Int {
        if (reqModes == 0) return 0
        val window = controller.surroundingSlice(CAPS_MODE_LOOKBACK_CHARS, 0)
        return TextUtils.getCapsMode(window.text, window.selectionStartInWindow, reqModes)
    }

    override fun getTextBeforeCursor(n: Int, flags: Int): CharSequence {
        if (n <= 0) return ""
        val slice = controller.getTextBeforeCursor(n)
        val end = controller.selMin.coerceIn(0, controller.document.length)
        val sliceDocStart = (end - slice.length).coerceAtLeast(0)
        return withComposingSpanIfRequested(controller, slice, sliceDocStart, flags)
    }

    override fun getTextAfterCursor(n: Int, flags: Int): CharSequence {
        if (n <= 0) return ""
        val slice = controller.getTextAfterCursor(n)
        val sliceDocStart = controller.selMax.coerceIn(0, controller.document.length)
        return withComposingSpanIfRequested(controller, slice, sliceDocStart, flags)
    }

    override fun getSelectedText(flags: Int): CharSequence? {
        val slice = controller.getSelectedText() ?: return null
        val sliceDocStart = controller.selMin.coerceIn(0, controller.document.length)
        return withComposingSpanIfRequested(controller, slice, sliceDocStart, flags)
    }

    @RequiresApi(Build.VERSION_CODES.S)
    override fun getSurroundingText(beforeLength: Int, afterLength: Int, flags: Int): SurroundingText? {
        if (beforeLength < 0 || afterLength < 0) return null
        val window = controller.surroundingSlice(beforeLength, afterLength)
        val styled = withComposingSpanIfRequested(
            controller,
            window.text,
            window.startOffsetInDocument,
            flags,
        )
        return SurroundingText(
            styled,
            window.selectionStartInWindow,
            window.selectionEndInWindow,
            window.startOffsetInDocument,
        )
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    override fun takeSnapshot(): TextSnapshot? {
        val surrounding = getSurroundingText(
            SNAPSHOT_SURROUNDING_RADIUS,
            SNAPSHOT_SURROUNDING_RADIUS,
            InputConnection.GET_TEXT_WITH_STYLES,
        ) ?: return null
        val compStart = if (controller.hasComposing && controller.composingStart < controller.composingEnd) {
            controller.composingStart
        } else {
            -1
        }
        val compEnd = if (compStart >= 0) controller.composingEnd else -1
        val capsMode = getCursorCapsMode(
            TextUtils.CAP_MODE_CHARACTERS or TextUtils.CAP_MODE_WORDS or TextUtils.CAP_MODE_SENTENCES,
        )
        return TextSnapshot(surrounding, compStart, compEnd, capsMode)
    }

    override fun getExtractedText(request: ExtractedTextRequest?, flags: Int): ExtractedText {
        val textFlags = request?.flags ?: 0
        if ((flags and InputConnection.GET_EXTRACTED_TEXT_MONITOR) != 0 && request != null) {
            editorView.setExtractedTextMonitor(this, request.token, textFlags)
        }
        return buildExtractedText(controller, textFlags)
    }

    override fun sendKeyEvent(event: KeyEvent?): Boolean {
        if (event == null) return false
        if (event.action == KeyEvent.ACTION_DOWN) {
            return editorView.handleEditorKeyDown(event.keyCode, event)
        }
        return true
    }

    override fun performContextMenuAction(id: Int): Boolean = when (id) {
        android.R.id.selectAll -> {
            editorView.performSelectAll()
            true
        }
        android.R.id.copy -> {
            editorView.performSelectionCopy()
            true
        }
        android.R.id.cut -> {
            editorView.performSelectionCut()
            true
        }
        android.R.id.paste -> {
            editorView.performSelectionPaste()
            true
        }
        else -> super.performContextMenuAction(id)
    }

    override fun closeConnection() {
        editorView.clearExtractedTextMonitor(this)
        controller.closeConnection()
        super.closeConnection()
    }

    companion object {
        private const val CAPS_MODE_LOOKBACK_CHARS: Int = 64
        private const val SNAPSHOT_SURROUNDING_RADIUS: Int = 1024

        private val frameworkComposingSpan: Any by lazy(LazyThreadSafetyMode.NONE) {
            val probe = SpannableString(" ")
            BaseInputConnection.setComposingSpans(probe)
            probe.getSpans(0, probe.length, Any::class.java)?.firstOrNull() ?: UnderlineSpan()
        }

        /**
         * Builds a standard Android `0`-offset [ExtractedText] matching `TextView.extractTextInternal`,
         * so IMEs that assume `startOffset == 0` always see true document selection coordinates.
         */
        @JvmStatic
        @JvmOverloads
        fun buildExtractedText(controller: TertapImeController, textFlags: Int = 0): ExtractedText {
            val fullText = controller.document.text()
            val len = fullText.length
            val selStart = controller.selectionStart.coerceIn(0, len)
            val selEnd = controller.selectionEnd.coerceIn(0, len)
            return ExtractedText().apply {
                text = withComposingSpanIfRequested(controller, fullText, 0, textFlags)
                startOffset = 0
                partialStartOffset = -1
                partialEndOffset = -1
                selectionStart = selStart
                selectionEnd = selEnd
                flags = if (selStart != selEnd) ExtractedText.FLAG_SELECTING else 0
            }
        }

        internal fun withComposingSpanIfRequested(
            controller: TertapImeController,
            slice: String,
            sliceDocStart: Int,
            flags: Int,
        ): CharSequence {
            if ((flags and InputConnection.GET_TEXT_WITH_STYLES) == 0) return slice
            val spannable = SpannableString(slice)
            if (controller.hasComposing && controller.composingStart < controller.composingEnd) {
                val sliceDocEnd = sliceDocStart + slice.length
                val overlapStart = maxOf(controller.composingStart, sliceDocStart) - sliceDocStart
                val overlapEnd = minOf(controller.composingEnd, sliceDocEnd) - sliceDocStart
                if (overlapStart in 0 until overlapEnd && overlapEnd <= slice.length) {
                    val spanFlags = Spanned.SPAN_EXCLUSIVE_EXCLUSIVE or Spanned.SPAN_COMPOSING
                    // UnderlineSpan implements ParcelableSpan so SPAN_COMPOSING survives
                    // SurroundingText filtering and Binder IPC parceling to the IME process.
                    spannable.setSpan(UnderlineSpan(), overlapStart, overlapEnd, spanFlags)
                    spannable.setSpan(frameworkComposingSpan, overlapStart, overlapEnd, spanFlags)
                }
            }
            return spannable
        }

        /** Configures [EditorInfo] with Turkish multi-line flags and windowed surrounding text (API 30+). */
        @JvmStatic
        fun configureEditorInfo(outAttrs: EditorInfo, controller: TertapImeController) {
            val inputType = InputType.TYPE_CLASS_TEXT or
                InputType.TYPE_TEXT_FLAG_MULTI_LINE or
                InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            outAttrs.inputType = inputType
            outAttrs.imeOptions = EditorInfo.IME_FLAG_NO_EXTRACT_UI
            outAttrs.initialSelStart = controller.selectionStart
            outAttrs.initialSelEnd = controller.selectionEnd
            val capsWindow = controller.surroundingSlice(CAPS_MODE_LOOKBACK_CHARS, 0)
            outAttrs.initialCapsMode = TextUtils.getCapsMode(
                capsWindow.text,
                capsWindow.selectionStartInWindow,
                inputType,
            )
            val window = controller.surroundingWindow()
            EditorInfoCompat.setInitialSurroundingSubText(outAttrs, window.text, window.startOffsetInDocument)
        }
    }
}
