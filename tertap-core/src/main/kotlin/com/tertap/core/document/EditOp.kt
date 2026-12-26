package com.tertap.core.document

import com.tertap.core.editor.ParagraphFormat

/**
 * Exact, reversible record of one paragraph-level change: the paragraphs in
 * `[index, index + removed.size)` were replaced by [inserted].
 *
 * Paragraphs are immutable, so storing them is cheap and undo restores the
 * previous state bit for bit (including NFC merges done by the entry gate).
 */
internal class ParagraphSplice(
    val index: Int,
    val removed: List<StyledParagraph>,
    val inserted: List<StyledParagraph>,
    private val keepLast: Boolean = false,
) {
    // The retained row keeps its format. Save only the rows that disappear so
    // undo, redo and composing previews also restore duplicate/empty lines.
    private var savedFormats: List<ParagraphFormat>? = null

    private fun resize(formats: MutableList<ParagraphFormat>, delta: Int) {
        val start = if (keepLast) index else index + 1
        if (delta < 0) {
            val rows = formats.subList(start, start - delta)
            savedFormats = rows.toList()
            rows.clear()
        } else if (delta > 0) {
            formats.addAll(start, savedFormats ?: List(delta) { ParagraphFormat.DEFAULT })
        }
    }

    fun redo(paragraphs: MutableList<StyledParagraph>, formats: MutableList<ParagraphFormat>) {
        swap(paragraphs, removed, inserted)
        resize(formats, inserted.size - removed.size)
    }
    fun undo(paragraphs: MutableList<StyledParagraph>, formats: MutableList<ParagraphFormat>) {
        swap(paragraphs, inserted, removed)
        resize(formats, removed.size - inserted.size)
    }

    private fun swap(paragraphs: MutableList<StyledParagraph>, from: List<StyledParagraph>, to: List<StyledParagraph>) {
        check(index + from.size <= paragraphs.size) { "History out of sync with document" }
        for (k in from.indices) check(paragraphs[index + k] === from[k]) { "History out of sync with document" }
        val window = paragraphs.subList(index, index + from.size)
        window.clear()
        window.addAll(to)
    }
}

/** An undoable document operation. */
sealed class EditOp {
    /** Suggested caret offset after this operation is undone. */
    abstract val caretAfterUndo: Int

    /** Suggested caret offset after this operation is (re)done. */
    abstract val caretAfterRedo: Int

    internal abstract fun redo(paragraphs: MutableList<StyledParagraph>, formats: MutableList<ParagraphFormat>)
    internal abstract fun undo(paragraphs: MutableList<StyledParagraph>, formats: MutableList<ParagraphFormat>)
}

/** Shared plumbing for single operations that own exactly one splice. */
sealed class SpliceOp : EditOp() {
    internal abstract val splice: ParagraphSplice
    override fun redo(paragraphs: MutableList<StyledParagraph>, formats: MutableList<ParagraphFormat>) = splice.redo(paragraphs, formats)
    override fun undo(paragraphs: MutableList<StyledParagraph>, formats: MutableList<ParagraphFormat>) = splice.undo(paragraphs, formats)
}

/** Insertion of [text] (already normalized) at [offset] with [style]. */
class InsertOp internal constructor(
    val offset: Int,
    val text: String,
    val style: RunStyle,
    /** Caret right after the inserted text, in the post-edit document. */
    val caretAfter: Int,
    override val splice: ParagraphSplice,
) : SpliceOp() {
    override val caretAfterUndo: Int get() = offset
    override val caretAfterRedo: Int get() = caretAfter
    override fun toString() = "InsertOp(offset=$offset, text=\"$text\", style=$style)"
}

/** Deletion of `[start, end)`; [deleted] is the removed plain text (paragraph breaks as `\n`). */
class DeleteOp internal constructor(
    val start: Int,
    val end: Int,
    val deleted: String,
    override val splice: ParagraphSplice,
) : SpliceOp() {
    override val caretAfterUndo: Int get() = end
    override val caretAfterRedo: Int get() = start
    override fun toString() = "DeleteOp(start=$start, end=$end, deleted=\"$deleted\")"
}

/** [style] switched on/off over `[start, end)` (snapped outward to grapheme boundaries). */
class StyleOp internal constructor(
    val start: Int,
    val end: Int,
    val style: RunStyle,
    val enabled: Boolean,
    override val splice: ParagraphSplice,
) : SpliceOp() {
    override val caretAfterUndo: Int get() = end
    override val caretAfterRedo: Int get() = end
    override fun toString() = "StyleOp(start=$start, end=$end, style=$style, enabled=$enabled)"
}

/**
 * Several operations undone and redone as one step, produced by
 * [TertapDocument.beginTransaction] / [TertapDocument.endTransaction].
 */
class GroupOp internal constructor(val label: String?, val ops: List<EditOp>) : EditOp() {
    init {
        require(ops.isNotEmpty()) { "Empty group" }
    }

    override val caretAfterUndo: Int get() = ops.first().caretAfterUndo
    override val caretAfterRedo: Int get() = ops.last().caretAfterRedo

    override fun redo(paragraphs: MutableList<StyledParagraph>, formats: MutableList<ParagraphFormat>) = ops.forEach { it.redo(paragraphs, formats) }
    override fun undo(paragraphs: MutableList<StyledParagraph>, formats: MutableList<ParagraphFormat>) = ops.asReversed().forEach { it.undo(paragraphs, formats) }
    override fun toString() = "GroupOp(label=$label, ops=$ops)"
}
