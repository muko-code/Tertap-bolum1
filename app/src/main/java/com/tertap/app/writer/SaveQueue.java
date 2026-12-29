package com.tertap.app.writer;

import com.tertap.app.R;
import android.os.Handler;
import android.os.Looper;
import com.tertap.core.storage.TertapAutoSaver;
import com.tertap.core.storage.TertapFile;
import com.tertap.core.typography.FontMode;
import java.util.concurrent.*;

/**
 * Single writer backed by Layer 2 [BookStore] / [TertapStorage]:
 * - Debounces silent auto-saves by 1.5 seconds ([TertapAutoSaver.DEFAULT_DEBOUNCE_MS]).
 * - Checks canonical `contentHash` before writing `.tertap`; if unchanged, skips disk write
 *   and leaves `updatedAt` untouched (persisting only lightweight cursor/scroll session).
 * - Guarantees immediate synchronous flush on `onPause()`, `onStop()`, and book switching.
 */
final class SaveQueue {
    private final ScheduledThreadPoolExecutor writer = new ScheduledThreadPoolExecutor(1);
    private final Handler main = new Handler(Looper.getMainLooper());
    private final BookStore store;
    private final WriterActivity owner;
    private int generation;
    private boolean pending;
    String state;

    SaveQueue(WriterActivity owner, BookStore store) {
        this.owner = owner;
        this.store = store;
        state = owner.getString(R.string.saved);
        writer.setKeepAliveTime(2, TimeUnit.SECONDS);
        writer.allowCoreThreadTimeOut(true);
    }

    private FontMode currentFontMode() {
        return owner.fontMode != null ? owner.fontMode : FontMode.DEFAULT;
    }

    private float currentScrollYPt() {
        return owner.editorView != null ? owner.editorView.getScrollYPt() : 0f;
    }

    private final Runnable delayed = this::submit;

    void dirty() {
        pending = true;
        generation++;
        state = owner.getString(R.string.typing);
        main.removeCallbacks(delayed);
        main.postDelayed(delayed, TertapAutoSaver.DEFAULT_DEBOUNCE_MS);
    }

    private void submit() {
        Book target = owner.book;
        if (target == null) return;
        Book copy = target.snapshot();
        FontMode mode = currentFontMode();
        float scrollYPt = currentScrollYPt();
        int token = generation;
        state = owner.getString(R.string.saving);
        owner.status();
        writer.execute(() -> {
            TertapFile saved = write(copy, mode, scrollYPt, true);
            main.post(() -> {
                if (generation == token && owner.book == target) finish(target, saved, true);
            });
        });
    }

    // The single writer sees every completed disk version, even if a newer edit
    // invalidates its UI callback. Never read the live Book or views on this thread.
    private TertapFile write(Book copy, FontMode mode, float scrollYPt, boolean skipUnchanged) {
        try {
            copy.updatedAt = System.currentTimeMillis();
            return store.write(copy, mode, scrollYPt, skipUnchanged);
        } catch (Exception ex) {
            android.util.Log.e("Tertap", "Kayıt başarısız", ex);
            return null;
        }
    }

    private boolean finish(Book target, TertapFile saved, boolean active) {
        if (saved != null) target.updatedAt = saved.getUpdatedAt();
        else owner.note(owner.getString(R.string.storage_error));
        if (active) {
            pending = saved == null;
            state = owner.getString(pending ? R.string.save_failed : R.string.saved);
            owner.status();
        }
        return saved != null;
    }

    boolean flushNow() {
        return flush();
    }

    boolean flush() {
        Book target = owner.book;
        if (target == null) return true;
        if (!pending) {
            store.writeSession(target, currentScrollYPt());
            return true;
        }
        return saveAndWait(target, true);
    }

    boolean save(Book target) {
        return saveAndWait(target, false);
    }

    private boolean saveAndWait(Book target, boolean skipUnchanged) {
        boolean active = target == owner.book;
        if (active) {
            main.removeCallbacks(delayed);
            generation++;
        }
        Book copy = target.snapshot();
        FontMode mode = currentFontMode();
        float scrollYPt = active ? currentScrollYPt() : 0f;
        // Queue behind any in-flight autosave before switching books, exporting or exiting.
        Future<TertapFile> task = writer.submit(() -> write(copy, mode, scrollYPt, skipUnchanged));
        boolean interrupted = false;
        try {
            while (true) {
                try {
                    return finish(target, task.get(), active);
                } catch (InterruptedException e) {
                    interrupted = true;
                }
            }
        } catch (ExecutionException e) {
            android.util.Log.e("Tertap", "Kayıt başarısız", e.getCause());
            return finish(target, null, active);
        } finally {
            if (interrupted) Thread.currentThread().interrupt();
        }
    }

    void shutdown() {
        generation++;
        main.removeCallbacksAndMessages(null);
        writer.shutdown();
    }
}
