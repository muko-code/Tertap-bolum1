package com.tertap.app.writer;

import com.tertap.core.document.TertapDocument;
import java.util.ArrayDeque;
import java.util.Deque;

/** Interleave page moves with the bound editor's text history without rebinding its document. */
final class PageMoves {
    private static final class Move {
        final int from, to, depth;
        Move(int from, int to, int depth) {
            this.from = from;
            this.to = to;
            this.depth = depth;
        }
    }

    private final Deque<Move> past = new ArrayDeque<>(), future = new ArrayDeque<>();
    private int blockedRedos;
    private int lastDepth, dropped;

    void clear() {
        past.clear();
        future.clear();
        lastDepth = dropped = blockedRedos = 0;
    }

    void textEdited(TertapDocument document, boolean replay, boolean committed) {
        int depth = document.getUndoDepth();
        // Once the document history fills, each new edit displaces the oldest step.
        if (!replay && committed && depth == document.getMaxUndo() && lastDepth == depth) dropped++;
        lastDepth = depth;
        if (replay) return;
        future.clear();
        blockedRedos = 0;
    }

    boolean move(WriterActivity owner, int from, int to) {
        if (from == to) return true;
        if (!apply(owner, from, to)) return false;
        future.clear();
        blockedRedos = owner.editorView.getDocument().getRedoDepth();
        past.push(new Move(from, to, dropped + owner.editorView.getDocument().getUndoDepth()));
        if (past.size() > 100) past.removeLast();
        return true;
    }

    boolean handleHistory(WriterActivity owner, boolean redo) {
        Deque<Move> source = redo ? future : past;
        Move move = source.peek();
        if (move == null || move.depth != dropped + owner.editorView.getDocument().getUndoDepth()) {
            return redo && blockedRedos > 0 && owner.editorView.getDocument().getRedoDepth() <= blockedRedos;
        }
        if (apply(owner, redo ? move.from : move.to, redo ? move.to : move.from)) {
            (redo ? past : future).push(source.pop());
        }
        return true;
    }

    private static boolean apply(WriterActivity owner, int from, int to) {
        if (!owner.saves.flush()) return false;
        Book book = owner.book;
        Book.Page active = book.page();
        book.pages.add(to, book.pages.remove(from));
        book.lastPageIndex = book.pages.indexOf(active);
        if (!owner.saves.save(book)) {
            book.pages.add(from, book.pages.remove(to));
            book.lastPageIndex = book.pages.indexOf(active);
            owner.status();
            return false;
        }
        owner.library.refresh();
        return true;
    }
}
