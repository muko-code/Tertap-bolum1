package com.tertap.app.writer;

import com.tertap.app.R;
import com.tertap.core.text.TurkishSmartPunctuation;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import static com.tertap.app.writer.Book.Align;

enum TertapKeyAction {
    PREVIOUS(R.string.key_previous, false, w -> w.go(w.book.lastPageIndex - 1)),
    NEXT(R.string.key_next, false, w -> w.go(w.book.lastPageIndex + 1)),
    PAGE(R.string.key_page, true, w -> w.addPage(null)),
    CHAPTER(R.string.key_chapter, true, w -> w.addPage("")),
    SUBHEADING(R.string.key_subheading, true, w -> w.editorSubheading()),
    UNDO(R.string.key_undo, true, w -> w.editorUndo(false)),
    REDO(R.string.key_redo, true, w -> w.editorUndo(true)),
    INDENT(R.string.key_indent, true, w -> w.editorFormat(null)),
    DASH(R.string.key_dash, true, w -> w.editorInsert(TurkishSmartPunctuation.EM_DASH + " ")),
    QUOTE(R.string.key_quote, true, w -> w.editorInsert("\"")),
    APOSTROPHE(R.string.key_apostrophe, true, w -> w.editorInsert("'")),
    ELLIPSIS(R.string.key_ellipsis, true, w -> w.editorInsert(TurkishSmartPunctuation.ELLIPSIS)),
    ALIGN(R.string.key_align, true, w -> w.editorFormat(next(w.book.page().lines.get(w.book.lastCursorParagraphIndex).align))),
    DIVIDER(R.string.key_divider, true, w -> w.editorDivider()),
    JUMP(R.string.key_jump, false, w -> w.jump()),
    COMMAND(R.string.key_command, false, w -> w.bar.commands());

    interface Action { void run(WriterActivity owner); }
    final int label;
    final boolean edits;
    final Action action;

    TertapKeyAction(int label, boolean edits, Action action) {
        this.label = label;
        this.edits = edits;
        this.action = action;
    }

    static final List<TertapKeyAction> CHOICES =
        Collections.unmodifiableList(Arrays.asList(DIVIDER, JUMP, COMMAND));

    static TertapKeyAction[] slots(String choice) {
        TertapKeyAction last = DIVIDER;
        for (TertapKeyAction item : CHOICES) if (item.name().equals(choice)) last = item;
        return new TertapKeyAction[]{PREVIOUS, NEXT, PAGE, CHAPTER, SUBHEADING, UNDO, REDO,
            INDENT, DASH, QUOTE, APOSTROPHE, ELLIPSIS, ALIGN, last};
    }

    static Align next(Align align) {
        switch (align) {
            case J: return Align.L;
            case L: return Align.C;
            case C: return Align.R;
            default: return Align.J;
        }
    }

    static String toggleHeading(String text) {
        if (text.startsWith("## ")) return text.substring(3);
        return "## " + (text.startsWith("# ") ? text.substring(2) : text);
    }
}
