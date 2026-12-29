package com.tertap.app.writer;

import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.view.*;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;
import androidx.activity.EdgeToEdge;
import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.activity.SystemBarStyle;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.*;
import androidx.drawerlayout.widget.DrawerLayout;
import com.tertap.core.storage.DocumentSession;
import com.tertap.core.storage.ImportResult;
import com.tertap.core.storage.TertapFile;
import com.tertap.core.storage.TertapFileFormat;
import com.tertap.core.text.Graphemes;
import com.tertap.core.document.StyledParagraph;
import com.tertap.core.document.TertapDocument;
import com.tertap.core.editor.A5Page;
import com.tertap.core.editor.A5PaginationResult;
import com.tertap.core.editor.A5SourceParagraph;
import com.tertap.core.editor.ParagraphAlign;
import com.tertap.core.editor.ParagraphFormat;
import com.tertap.core.text.TurkishTextRules;
import com.tertap.core.typography.FontMode;
import com.tertap.core.typography.FontState;
import com.tertap.core.typography.TertapTypography;
import com.tertap.app.R;
import java.io.OutputStream;
import java.util.*;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import static com.tertap.app.writer.Book.*;

public class WriterActivity extends AppCompatActivity {
    private final ActivityResultLauncher<Intent> openDocument = registerForActivityResult(
        new ActivityResultContracts.StartActivityForResult(), result -> {
            Intent data = result.getData();
            if (result.getResultCode() == RESULT_OK && data != null) importFromUri(data.getData());
        });

    // Only small identifiers go into saved state. The document itself is flushed
    // before launching the picker and reloaded by Library after process death.
    private final Bundle pending = new Bundle();
    private final ActivityResultLauncher<Intent> saveDocument = exportLauncher("tertap");
    private final ActivityResultLauncher<Intent> savePdf = exportLauncher("pdf");
    private final ActivityResultLauncher<Intent> savePng = exportLauncher("png");

    private ActivityResultLauncher<Intent> exportLauncher(String kind) {
        return registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
            Bundle job = pending.getBundle(kind);
            pending.remove(kind);
            Intent data = result.getData();
            if (job == null || result.getResultCode() != RESULT_OK || data == null || data.getData() == null) return;
            Book target = library.find(job.getString("id"));
            if (target == null) { note("Kitap bulunamadı"); return; }
            writeExport(kind, data.getData(), target, job);
        });
    }

    private void launchExport(String kind, Book target, int page, ActivityResultLauncher<Intent> launcher, Intent intent) {
        Bundle job = new Bundle();
        job.putString("id", target.id);
        job.putString("font", fontMode.getId());
        job.putString(WritingFace.KEY, fonts.getFace().name());
        job.putBoolean("hyphens", hyphens);
        job.putBoolean("flex", letterFlex);
        job.putInt("page", page);
        pending.putBundle(kind, job);
        try {
            launcher.launch(intent);
        } catch (RuntimeException ex) {
            pending.remove(kind);
            feedback("dosya kaydedici açılamadı", true);
        }
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        out.putLong("focusDeadline", focusDeadline);
        out.putBundle("exports", new Bundle(pending));
        super.onSaveInstanceState(out);
    }

    Book book;
    BookStore store;
    TertapEditorView editorView;
    SaveQueue saves;
    Library library;
    DrawerPanel drawerPanel;
    DrawerLayout drawer;
    WriterBar bar;
    WriterColors colors;
    CommandGuideSheet activeGuideSheet;
    SharedPreferences prefs;
    TertapFontManager fonts;
    private final ExecutorService ownedExportExecutor = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "tertap-a5-export");
        t.setDaemon(true);
        return t;
    });
    Executor exportExecutorForTest;
    private TextView strip, statusTitle;
    private final PageMoves pageMoves = new PageMoves();
    private boolean replayingText;
    private long focusDeadline;
    private final Runnable focusTick = this::updateFocus;
    private boolean ime;
    private boolean syncingEditor;
    private int totalWords;
    static final String PREF_HYPHENS = "hyphens";
    static final String PREF_LETTER_FLEX = "letterFlex";
    static final String PREF_SMART_PUNCTUATION = "smartPunctuation";
    float size;
    boolean hyphens;
    boolean letterFlex;
    boolean smartPunctuation;
    FontMode fontMode;
    static final Locale TR = TurkishTextRules.TR_LOCALE;

    @Override protected void attachBaseContext(Context newBase) {
        super.attachBaseContext(FontScaleGuard.wrap(newBase));
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (state != null) focusDeadline = state.getLong("focusDeadline");
        if (state != null && state.getBundle("exports") != null) pending.putAll(state.getBundle("exports"));
        EdgeToEdge.enable(this,
            SystemBarStyle.dark(android.os.Build.VERSION.SDK_INT >= 23 ? Color.TRANSPARENT : Color.BLACK),
            SystemBarStyle.dark(android.os.Build.VERSION.SDK_INT >= 26 ? Color.TRANSPARENT : Color.BLACK));
        setContentView(R.layout.activity_tertap);
        View root = findViewById(R.id.activity_tertap_root_view);
        ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
            Insets pad = insets.getInsets(WindowInsetsCompat.Type.systemBars() |
                WindowInsetsCompat.Type.displayCutout() | WindowInsetsCompat.Type.ime());
            boolean visible = insets.isVisible(WindowInsetsCompat.Type.ime());
            int imeBottom = insets.getInsets(WindowInsetsCompat.Type.ime()).bottom;
            ime = visible;
            v.setPadding(pad.left, pad.top, pad.right, pad.bottom);
            if (editorView != null) {
                editorView.setImeBottomInsetPx(imeBottom, v.getHeight());
                if (visible && editorView.isFocused()) editorView.post(() -> editorView.ensureCursorVisible());
            }
            return insets;
        });
        prefs = getSharedPreferences("writer", MODE_PRIVATE);
        colors = new WriterColors(prefs);
        size = prefs.getFloat("size", 15f);
        hyphens = prefs.getBoolean(PREF_HYPHENS, true);
        letterFlex = prefs.getBoolean(PREF_LETTER_FLEX, true);
        smartPunctuation = prefs.getBoolean(PREF_SMART_PUNCTUATION, true);
        FontMode savedFont = FontMode.fromId(prefs.getString("fontMode", FontMode.DEFAULT.getId()));
        fontMode = savedFont != null ? savedFont : FontMode.DEFAULT;
        strip = findViewById(R.id.writer_status);
        statusTitle = findViewById(R.id.status_title);
        findViewById(R.id.status_row).addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob) -> {
            if (r - l != or - ol) fitStatus();
        });
        FontScaleGuard.fitAction(findViewById(R.id.toggle_keyboard_button));
        FontScaleGuard.fitAction(findViewById(R.id.new_session_button));
        drawer = findViewById(R.id.drawer_layout);
        store = new BookStore(getFilesDir());
        saves = new SaveQueue(this, store);
        editorView = new TertapEditorView(this);
        fonts = editorView.getFontManager();
        editorView.setId(R.id.tertap_editor_view);
        editorView.setHyphenationEnabled(hyphens);
        editorView.setMicroTypographyEnabled(letterFlex);
        editorView.setSmartPunctuationEnabled(smartPunctuation);
        editorView.setFontState(fontState());
        editorView.setListener(new TertapEditorView.Listener() {
            @Override public void onDocumentEdited(TertapDocument document, int cursorOffset, boolean committed) {
                if (syncingEditor || book == null) return;
                pageMoves.textEdited(document, replayingText, committed);
                syncBookPageFromDocument(document, cursorOffset);
                dirty();
            }

            @Override public void onCursorOrScrollChanged(int cursorOffset, float scrollYPx) {
                if (syncingEditor || book == null) return;
                updateBookCursorFromOffset(editorView.getDocument(), cursorOffset);
                status();
            }

            @Override public void onFontSizeChanged(float newFontSizePt) {
                size = Math.max(10f, Math.min(32f, newFontSizePt));
                status();
                strip.removeCallbacks(savePrefs);
                strip.postDelayed(savePrefs, 250);
            }
        });
        library = new Library(this, store);
        FrameLayout content = findViewById(R.id.terminal_view);
        content.addView(editorView, -1, -1);
        content.addView(library.desk, -1, -1);
        bar = new WriterBar(this);
        colors.apply(this);
        drawerPanel = new DrawerPanel(this);
        findViewById(R.id.status_row).setOnClickListener(v -> drawer.openDrawer(GravityCompat.START));
        drawer.addDrawerListener(new DrawerLayout.SimpleDrawerListener() {
            private boolean released;
            @Override public void onDrawerSlide(View view, float offset) {
                if (offset < 1) drawerPanel.close();
                if (offset == 0) released = false;
                else if (!released) {
                    released = true;
                    if (editorView != null) editorView.finishComposingAndBlur();
                }
            }
            @Override public void onDrawerOpened(View view) {
                onDrawerSlide(view, 1);
                library.refresh();
            }
            @Override public void onDrawerClosed(View view) {
                drawerPanel.close();
                released = false;
                if (bar.pager.getCurrentItem() == 0 && book != null && book.status == Status.ACTIVE && editorView != null) {
                    editorView.requestFocus();
                }
            }
        });
        findViewById(R.id.settings_button).setOnClickListener(v -> settings());
        findViewById(R.id.toggle_keyboard_button).setOnClickListener(v -> {
            drawer.closeDrawers();
            if (ime) hideKeyboard();
            else if (bar.pager.getCurrentItem() == 1) keyboard(bar.input);
            else if (book != null && book.status == Status.ACTIVE) keyboard(editorView);
            else bar.pager.setCurrentItem(1);
        });
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override public void handleOnBackPressed() {
                if (drawerPanel.back()) return;
                if (drawer.isDrawerVisible(GravityCompat.START)) drawer.closeDrawers();
                else if (editorView.isSelectionActionBarShowing() || editorView.getHasSelection()) editorView.clearSelection();
                else if (bar.pager.getCurrentItem() == 1) bar.pager.setCurrentItem(0, false);
                else if (ime) hideKeyboard();
                else if (saves.flush()) finish();
            }
        });
        if (state == null && handleViewIntent(getIntent())) return;
        Book previous = library.firstGuide();
        if (previous == null) {
            String lastId = store.sessions().lastDocumentId();
            if (lastId == null || lastId.isEmpty()) lastId = prefs.getString("open", "");
            previous = library.find(lastId);
        }
        if (previous == null) desk();
        else open(previous, -1, 0, false);
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleViewIntent(intent);
    }

    boolean handleViewIntent(Intent intent) {
        if (intent == null || !Intent.ACTION_VIEW.equals(intent.getAction())) return false;
        Uri uri = intent.getData();
        if (uri == null || !"content".equals(uri.getScheme()) || uri.getAuthority() == null) return false;
        if (!TertapFileFormat.MIME_TYPE_TERTAP.equals(intent.getType())
                && !isTertapName(uri.getLastPathSegment())
                && !isTertapName(TertapAndroidBridge.resolveDisplayName(this, uri))) return false;
        return importFromUri(uri);
    }

    private static boolean isTertapName(String name) {
        return name != null && name.toLowerCase(Locale.ROOT).endsWith(".tertap");
    }

    boolean importFromUri(Uri uri) {
        if (uri == null) return false;
        ImportResult result = TertapAndroidBridge.importFromUri(this, store.storage(), uri);
        if (result instanceof ImportResult.Imported) {
            ImportResult.Imported ok = (ImportResult.Imported) result;
            Book imported = library.addOrReplaceImported(ok.getFile());
            open(imported, -1, 0, false);
            return true;
        } else if (result instanceof ImportResult.ImportedAsCopy) {
            ImportResult.ImportedAsCopy copy = (ImportResult.ImportedAsCopy) result;
            Book imported = library.addOrReplaceImported(copy.getFile());
            open(imported, -1, 0, false);
            return true;
        } else if (result instanceof ImportResult.Rejected) {
            note(((ImportResult.Rejected) result).getReason());
            return false;
        }
        return false;
    }

    void requestImportDocument() {
        try {
            openDocument.launch(TertapAndroidBridge.createOpenDocumentIntent());
        } catch (Exception ex) {
            note("Dosya seçici açılamadı");
        }
    }

    void requestExportDocument(Book target) {
        if (target == null) { note("Önce kitap açın"); return; }
        if (target == book && !saves.flushNow()) return;
        launchExport("tertap", target, 0, saveDocument, TertapAndroidBridge.createExportDocumentIntent(target.title));
    }

    void shareTertap(Book target) {
        if (target == null) { note("Önce kitap açın"); return; }
        if (target == book && !saves.flushNow()) return;
        try {
            TertapFile file = store.externalCopy(target, fontMode);
            Intent send = TertapAndroidBridge.createShareIntent(this, file);
            startActivity(Intent.createChooser(send, "Tertap belgesini paylaş"));
        } catch (Exception ex) {
            android.util.Log.e("Tertap", "Paylaşım başarısız", ex);
            note("Paylaşılamadı");
        }
    }

    static String buildPlainText(Book target) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < target.pages.size(); i++) {
            if (i > 0) sb.append("\n\n");
            List<Paragraph> lines = target.pages.get(i).lines;
            for (int j = 0; j < lines.size(); j++) {
                if (j > 0) sb.append('\n');
                sb.append(lines.get(j).text);
            }
        }
        return sb.toString();
    }

    void shareTxt(Book target) {
        if (target == null) { note("Önce kitap açın"); return; }
        if (target == book && !saves.flushNow()) return;
        try {
            Intent send = TertapAndroidBridge.createShareTxtIntent(this, target.title, buildPlainText(target));
            startActivity(Intent.createChooser(send, "Metin olarak paylaş"));
        } catch (Exception ex) {
            android.util.Log.e("Tertap", "TXT paylaşımı başarısız", ex);
            note("Paylaşılamadı");
        }
    }

    private Executor exportExecutor() {
        return exportExecutorForTest != null ? exportExecutorForTest : ownedExportExecutor;
    }

    private void postUiIfAlive(Runnable action) {
        if (isFinishing() || isDestroyed()) return;
        if (exportExecutorForTest != null && android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) {
            action.run();
            return;
        }
        runOnUiThread(() -> {
            if (!isFinishing() && !isDestroyed()) action.run();
        });
    }

    /** Captures an immutable book snapshot + global cursor offset on the UI thread for background A5 export. */
    A5BookExportSnapshot captureBookExportSnapshot(Book target) {
        return captureBookExportSnapshot(target, hyphens, letterFlex);
    }

    private A5BookExportSnapshot captureBookExportSnapshot(Book target, boolean hyphens, boolean letterFlex) {
        if (target == book) saves.flushNow();
        return printSnapshot(target, hyphens, letterFlex);
    }

    static A5BookExportSnapshot printSnapshot(Book target, boolean hyphens, boolean letterFlex) {
        List<A5SourceParagraph> paragraphs = new ArrayList<>();
        int docOffset = 0;
        int cursorCharOffset = 0;
        boolean cursorFound = false;

        int targetPageIdx = Math.max(0, Math.min(target.lastPageIndex, target.pages.size() - 1));
        for (int pIdx = 0; pIdx < target.pages.size(); pIdx++) {
            Page page = target.pages.get(pIdx);

            int targetRowIdx = Math.max(0, Math.min(target.lastCursorParagraphIndex, page.lines.size() - 1));
            for (int rIdx = 0; rIdx < page.lines.size(); rIdx++) {
                Paragraph p = page.lines.get(rIdx);
                StyledParagraph sp = p.styled;
                ParagraphFormat fmt = new ParagraphFormat(toParagraphAlign(p.align), p.indent);
                paragraphs.add(new A5SourceParagraph(sp, fmt));
                if (!cursorFound && pIdx == targetPageIdx && rIdx == targetRowIdx) {
                    int clampedLocal = Math.max(0, Math.min(target.lastCursorOffset, sp.getLength()));
                    cursorCharOffset = docOffset + clampedLocal;
                    cursorFound = true;
                }
                docOffset += sp.getLength() + 1;
            }
        }
        return new A5BookExportSnapshot(
            target.title,
            target.author,
            paragraphs,
            cursorCharOffset,
            hyphens,
            letterFlex
        );
    }

    void sharePdf(Book target) {
        if (target == null) { fail("Önce kitap açın"); return; }
        WritingFace face = fonts.getFace();
        A5BookExportSnapshot snapshot = captureBookExportSnapshot(target);
        feedback("pdf hazırlanıyor...", false);
        exportExecutor().execute(() -> {
            try {
                A5PageRenderer renderer = new A5PageRenderer(getApplicationContext(), face);
                A5PaginationResult result = renderer.paginatePdf(snapshot);
                Intent send = TertapAndroidBridge.createSharePdfIntent(
                    getApplicationContext(), snapshot.getTitle(), result, renderer);
                postUiIfAlive(() -> {
                    feedback("pdf hazır (" + result.getBodyPageCount() + " sayfa)", false);
                    try {
                        startActivity(Intent.createChooser(send, "A5 PDF paylaş"));
                    } catch (Exception ex) {
                        feedback("paylaşılamadı", true);
                    }
                });
            } catch (Exception ex) {
                android.util.Log.e("Tertap", "PDF paylaşımı başarısız", ex);
                postUiIfAlive(() -> feedback("pdf hazırlanamadı", true));
            }
        });
    }

    boolean sharePng(Book target, Integer requestedPage) {
        if (target == null) return fail("Önce kitap açın");
        if (requestedPage != null && requestedPage < 1) {
            return fail("sayfa bulunamadı: " + requestedPage);
        }
        WritingFace face = fonts.getFace();
        A5BookExportSnapshot snapshot = captureBookExportSnapshot(target);
        feedback("png hazırlanıyor...", false);
        exportExecutor().execute(() -> {
            try {
                A5PageRenderer renderer = new A5PageRenderer(getApplicationContext(), face);
                A5PaginationResult result = renderer.paginate(snapshot);
                A5Page page = requestedPage != null
                    ? result.bodyPage(requestedPage)
                    : result.findPageForCharOffset(snapshot.getCursorCharOffset());
                if (page == null) {
                    postUiIfAlive(() -> feedback("sayfa bulunamadı: " + requestedPage, true));
                    return;
                }
                Intent send = TertapAndroidBridge.createSharePngIntent(
                    getApplicationContext(), snapshot.getTitle(), page, result.getSpec(), renderer);
                postUiIfAlive(() -> {
                    feedback("png hazır (sayfa " + page.getPageNumber() + ")", false);
                    try {
                        startActivity(Intent.createChooser(send, "A5 PNG paylaş"));
                    } catch (Exception ex) {
                        feedback("paylaşılamadı", true);
                    }
                });
            } catch (Exception ex) {
                android.util.Log.e("Tertap", "PNG paylaşımı başarısız", ex);
                postUiIfAlive(() -> feedback("png hazırlanamadı", true));
            }
        });
        return true;
    }

    void requestExportPdf(Book target) {
        if (target == null) { fail("Önce kitap açın"); return; }
        if (target == book && !saves.flushNow()) return;
        launchExport("pdf", target, 0, savePdf, TertapAndroidBridge.createExportPdfIntent(target.title));
    }

    boolean requestExportPng(Book target, Integer requestedPage) {
        if (target == null) return fail("Önce kitap açın");
        if (requestedPage != null && requestedPage < 1) {
            return fail("sayfa bulunamadı: " + requestedPage);
        }
        WritingFace face = fonts.getFace();
        A5BookExportSnapshot snapshot = captureBookExportSnapshot(target);
        feedback("png hazırlanıyor...", false);
        exportExecutor().execute(() -> {
            try {
                A5PageRenderer renderer = new A5PageRenderer(getApplicationContext(), face);
                A5PaginationResult result = renderer.paginate(snapshot);
                A5Page page = requestedPage != null
                    ? result.bodyPage(requestedPage)
                    : result.findPageForCharOffset(snapshot.getCursorCharOffset());
                if (page == null) {
                    postUiIfAlive(() -> feedback("sayfa bulunamadı: " + requestedPage, true));
                    return;
                }
                postUiIfAlive(() -> launchExport("png", target, page.getPageNumber(), savePng,
                    TertapAndroidBridge.createExportPngIntent(snapshot.getTitle(), page.getPageNumber())));
            } catch (Exception ex) {
                android.util.Log.e("Tertap", "PNG hazırlama başarısız", ex);
                postUiIfAlive(() -> feedback("png hazırlanamadı", true));
            }
        });
        return true;
    }

    private void writeExport(String kind, Uri uri, Book target, Bundle job) {
        if ("tertap".equals(kind)) {
            try {
                TertapFile file = store.externalCopy(target, FontMode.fromId(job.getString("font")));
                TertapAndroidBridge.exportToUri(this, uri, file);
            } catch (Exception ex) {
                android.util.Log.e("Tertap", "Dışa aktarma başarısız", ex);
                note("Dışa aktarılamadı");
            }
            return;
        }

        WritingFace face = WritingFace.fromId(job.getString(WritingFace.KEY));
        boolean pdf = "pdf".equals(kind);
        A5BookExportSnapshot snapshot = captureBookExportSnapshot(target, job.getBoolean("hyphens"), job.getBoolean("flex"));
        feedback(kind + " hazırlanıyor...", false);
        exportExecutor().execute(() -> {
            try {
                A5PageRenderer renderer = new A5PageRenderer(getApplicationContext(), face);
                A5PaginationResult result = pdf ? renderer.paginatePdf(snapshot) : renderer.paginate(snapshot);
                A5Page page = pdf ? null : result.bodyPage(job.getInt("page"));
                if (!pdf && page == null) throw new java.io.IOException("Sayfa bulunamadı");
                try (OutputStream out = getContentResolver().openOutputStream(uri, "wt")) {
                    if (out == null) throw new java.io.IOException("Hedef dosya açılamadı");
                    if (pdf) renderer.renderPdf(result, out);
                    else renderer.renderPng(page, result.getSpec(), out);
                }
                postUiIfAlive(() -> feedback(pdf ? "pdf hazır (" + result.getBodyPageCount() + " sayfa)"
                    : "png hazır (sayfa " + page.getPageNumber() + ")", false));
            } catch (Exception ex) {
                android.util.Log.e("Tertap", "Dışa aktarma başarısız", ex);
                postUiIfAlive(() -> feedback(kind + " kaydedilemedi", true));
            }
        });
    }

    int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }
    /** Silent feedback (no Toast): status strip + command-line feedback row. */
    void note(String message) { feedback(message, false); }

    String pendingPrefill;
    private String feedbackText;
    private long feedbackUntil;
    private final Runnable clearFeedback = () -> { feedbackText = null; status(); };

    String lastFeedback() { return feedbackText; }

    void feedback(String message, boolean error) {
        feedbackText = message;
        feedbackUntil = android.os.SystemClock.uptimeMillis() + 4000;
        if (strip != null) {
            strip.removeCallbacks(clearFeedback);
            strip.postDelayed(clearFeedback, 4000);
        }
        if (bar != null) bar.showFeedback(error || pendingPrefill != null ? message : null);
        if (strip != null) status();
    }

    void keyboard(View v) {
        if (v == null) return;
        v.requestFocus();
        v.post(() -> {
            if (v.isAttachedToWindow() && v.hasFocus())
                ((InputMethodManager) getSystemService(INPUT_METHOD_SERVICE)).showSoftInput(v, 0);
        });
    }

    void hideKeyboard() {
        WindowCompat.getInsetsController(getWindow(), drawer).hide(WindowInsetsCompat.Type.ime());
    }

    @Override protected void onPause() {
        strip.removeCallbacks(savePrefs);
        savePrefs.run();
        saves.flushNow();
        super.onPause();
    }

    @Override protected void onStart() {
        super.onStart();
        if (focusDeadline != 0) updateFocus();
    }

    @Override protected void onStop() {
        strip.removeCallbacks(focusTick);
        strip.removeCallbacks(savePrefs);
        savePrefs.run();
        saves.flushNow();
        super.onStop();
    }

    @Override protected void onDestroy() {
        if (activeGuideSheet != null && activeGuideSheet.isShowing()) {
            activeGuideSheet.dismiss();
        }
        activeGuideSheet = null;
        strip.removeCallbacks(clearFeedback);
        if (cancelCommandExport != null) cancelCommandExport.run();
        ownedExportExecutor.shutdownNow();
        if (editorView != null) editorView.getTypesetPipeline().shutdown();
        saves.shutdown();
        super.onDestroy();
    }

    private void fitStatus() {
        int width = ((View) strip.getParent()).getWidth();
        if (width == 0) return;
        float base = 10 * getResources().getDisplayMetrics().density;
        float measured = strip.getPaint().measureText(strip.getText().toString());
        float available = Math.max(1, width - dp(statusTitle.getVisibility() == View.VISIBLE ? 74 : 8));
        float px = measured == 0 ? base : Math.min(base, strip.getTextSize() * available / measured);
        strip.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, px);
        statusTitle.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, px);
    }

    int words() {
        return totalWords;
    }

    private void recountWords() {
        int count = 0;
        if (book != null) {
            for (Page page : book.pages) for (Paragraph p : page.lines) count += p.words;
        }
        totalWords = count;
    }

    private static ParagraphAlign toParagraphAlign(Align align) {
        switch (align) {
            case L: return ParagraphAlign.LEFT;
            case C: return ParagraphAlign.CENTER;
            case R: return ParagraphAlign.RIGHT;
            default: return ParagraphAlign.JUSTIFY;
        }
    }

    private List<ParagraphFormat> currentPageFormats() {
        if (book == null) return Collections.emptyList();
        List<Paragraph> lines = book.page().lines;
        List<ParagraphFormat> out = new ArrayList<>(lines.size());
        for (Paragraph p : lines) {
            out.add(new ParagraphFormat(toParagraphAlign(p.align), p.indent));
        }
        return out;
    }

    private void bindEditorToCurrentPage(float initialScrollYPx) {
        if (book == null) return;
        syncingEditor = true;
        try {
            TertapDocument doc = store.documentForPage(book, book.lastPageIndex);
            int pIdx = Math.max(0, Math.min(book.lastCursorParagraphIndex, doc.getParagraphCount() - 1));
            int linearCursor = doc.paragraphStart(pIdx) +
                Math.max(0, Math.min(book.lastCursorOffset, doc.paragraph(pIdx).getLength()));
            editorView.setReadOnly(book.status == Status.COMPLETED);
            editorView.setHyphenationEnabled(hyphens);
            editorView.setFontState(fontState());
            pageMoves.clear();
            editorView.bindDocument(doc, linearCursor, initialScrollYPx, currentPageFormats());
            recountWords();
        } finally {
            syncingEditor = false;
        }
    }

    private void syncBookPageFromDocument(TertapDocument doc, int cursorOffset) {
        if (book == null) return;
        List<Paragraph> existing = book.page().lines;
        List<Paragraph> updated = new ArrayList<>(doc.getParagraphCount());
        for (int i = 0; i < doc.getParagraphCount(); i++) {
            StyledParagraph sp = doc.paragraph(i);
            ParagraphFormat format = doc.getParagraphFormats().get(i);
            Align align;
            switch (format.getAlign()) {
                case LEFT: align = Align.L; break;
                case RIGHT: align = Align.R; break;
                case CENTER: align = Align.C; break;
                default: align = Align.J;
            }
            updated.add(new Paragraph(sp, align, format.getFirstLineIndent()));
        }
        if (updated.isEmpty()) updated.add(new Paragraph(""));
        existing.clear();
        existing.addAll(updated);
        updateBookCursorFromOffset(doc, cursorOffset);
        recountWords();
    }

    private void updateBookCursorFromOffset(TertapDocument doc, int cursorOffset) {
        if (book == null || doc == null) return;
        int clamped = Math.max(0, Math.min(cursorOffset, doc.getLength()));
        int pIdx = doc.paragraphIndexAt(clamped);
        int local = clamped - doc.paragraphStart(pIdx);
        book.position(book.lastPageIndex, pIdx, local);
    }

    private void updateFocus() {
        strip.removeCallbacks(focusTick);
        long remaining = focusDeadline - android.os.SystemClock.elapsedRealtime();
        if (focusDeadline != 0 && remaining <= 0) {
            focusDeadline = 0;
            note("Odak süresi doldu");
            return;
        }
        if (remaining > 0) strip.postDelayed(focusTick, (remaining - 1) % 1000 + 1);
        renderStatus();
    }

    void status() {
        if (bar != null) bar.highlight(book == null ? null : book.page().lines.get(book.lastCursorParagraphIndex));
        renderStatus();
    }

    private void renderStatus() {
        statusTitle.setVisibility(book == null ? View.GONE : View.VISIBLE);
        String text;
        if (book == null) {
            text = "~/tertap - Komutlar için tuşları sağa kaydırın";
        } else {
            statusTitle.setText("~/" + book.title.toLowerCase(TR).replace(' ', '-'));
            String page = " - Sayfa " + (book.lastPageIndex + 1) + "/" + book.pages.size();
            int goal = prefs.getInt("wordGoal:" + book.id, 0);
            String progress = words() + (goal > 0 ? "/" + goal : " kelime");
            text = page + (book.status == Status.COMPLETED ?
                " - Tamamlandı - düzenlemek için \"devam\"" :
                " - " + progress + " - " + Math.round(size) + "pt - " + saves.state);
        }
        if (feedbackText != null && android.os.SystemClock.uptimeMillis() < feedbackUntil) {
            text = feedbackText;
        } else if (focusDeadline != 0) {
            long seconds = Math.max(0, focusDeadline - android.os.SystemClock.elapsedRealtime() + 999) / 1000;
            text += String.format(Locale.ROOT, " - %02d:%02d", seconds / 60, seconds % 60);
        }
        strip.setText(text);
        fitStatus();
    }

    void dirty() {
        saves.dirty();
        status();
    }

    void desk() {
        hideKeyboard();
        drawer.closeDrawers();
        bar.pager.setCurrentItem(0, false);
        if (bar.input != null) bar.input.clearFocus();
        if (editorView != null) editorView.finishComposingAndBlur();
        book = null;
        totalWords = 0;
        saves.bind(null);
        prefs.edit().remove("open").apply();
        store.sessions().setLastDocumentId(null);
        syncingEditor = true;
        try {
            pageMoves.clear();
            editorView.bindDocument(new TertapDocument(), 0, 0f);
        } finally {
            syncingEditor = false;
        }
        editorView.setVisibility(View.GONE);
        library.desk.setVisibility(View.VISIBLE);
        library.refresh();
        status();
    }

    void open(Book target, int page, int row, boolean type) {
        if (!saves.flush()) return;
        drawer.closeDrawers();
        bar.pager.setCurrentItem(0, false);
        book = target;
        library.desk.setVisibility(View.GONE);
        editorView.setVisibility(View.VISIBLE);
        prefs.edit().putString("open", target.id).apply();
        store.sessions().setLastDocumentId(target.id);
        float savedScrollYPt = 0f;
        if (page >= 0) {
            book.position(page, row, 0);
        } else {
            DocumentSession savedSession = store.sessions().sessionFor(target.id);
            if (savedSession != null) {
                savedScrollYPt = savedSession.getScrollYPt() > 0f
                    ? savedSession.getScrollYPt()
                    : (float) savedSession.getScrollY();
            }
        }
        bindEditorToCurrentPage(savedScrollYPt);
        saves.bind(book);
        if (page >= 0) {
            saves.save(book);
        }
        status();
        if (type && book.status == Status.ACTIVE) keyboard(editorView);
        else hideKeyboard();
    }

    void resume(Book target) {
        Status previous = target.status;
        target.status = Status.ACTIVE;
        if (!saves.save(target)) { target.status = previous; return; }
        open(target, -1, 0, true);
    }

    private void pauseBook() {
        if (saves.flush()) {
            desk();
        }
    }

    void go(int index) {
        if (book == null || index < 0 || index >= book.pages.size()) return;
        if (index != book.lastPageIndex) open(book, index, 0, false);
    }

    void goClamped(int oneBasedPage) {
        if (book == null || book.pages.isEmpty()) return;
        int clamped = Math.max(1, Math.min(oneBasedPage, book.pages.size()));
        go(clamped - 1);
    }

    void addPage(String chapter) {
        if (!saves.flush()) return;
        Page page = new Page();
        int next = book.lastPageIndex + 1;
        book.pages.add(next, page);
        if (chapter != null) {
            page.lines.set(0, new Paragraph("# " + chapter, Align.C, false));
            if (!chapter.isEmpty()) page.lines.add(new Paragraph(""));
        }
        book.position(next, page.lines.size() - 1, chapter != null && chapter.isEmpty() ? 2 : 0);
        bindEditorToCurrentPage(0f);
        saves.save(book);
        keyboard(editorView);
    }

    private void deletePage() {
        confirm("Bu sayfa silinsin mi?", () -> {
            if (!saves.flush()) return;
            book.pages.remove(book.lastPageIndex);
            if (book.pages.isEmpty()) book.pages.add(new Page());
            book.position(book.lastPageIndex, 0, 0);
            bindEditorToCurrentPage(0f);
            saves.save(book);
        });
    }

    FontState fontState() {
        return new FontState(fontMode, size, true, TertapTypography.DEFAULT_WDTH);
    }

    void setFontMode(FontMode mode) {
        if (mode == null) return;
        selectWritingFace(mode, WritingFace.DEFAULT);
    }

    void selectWritingFace(FontMode mode, WritingFace face) {
        fontMode = mode;
        if (fonts.getFace() != face) fonts = new TertapFontManager(this, face);
        prefs.edit().putString("fontMode", mode.getId()).putString(WritingFace.KEY, face.name()).apply();
        editorView.useFontManager(fonts, fontState());
        status();
    }

    /** Single source of truth for Layer 5 `Harf esnekliği` (used by both settings UI and `esneklik` command). */
    void setLetterFlex(boolean enabled) {
        letterFlex = enabled;
        prefs.edit().putBoolean(PREF_LETTER_FLEX, letterFlex).apply();
        if (editorView != null) editorView.setMicroTypographyEnabled(letterFlex);
        status();
    }

    /** Single source of truth for Turkish hyphenation (used by both settings UI and `tireleme` command). */
    void setHyphens(boolean enabled) {
        hyphens = enabled;
        prefs.edit().putBoolean(PREF_HYPHENS, hyphens).apply();
        if (editorView != null) editorView.setHyphenationEnabled(hyphens);
        status();
    }

    /** Single source of truth for Layer 8 automatic Turkish typographic punctuation (`noktalama` command). */
    void setSmartPunctuation(boolean enabled) {
        smartPunctuation = enabled;
        prefs.edit().putBoolean(PREF_SMART_PUNCTUATION, smartPunctuation).apply();
        if (editorView != null) editorView.setSmartPunctuationEnabled(smartPunctuation);
        feedback(smartPunctuation ? "noktalama açık" : "noktalama kapalı", false);
    }

    void zoom(float value, boolean enabled) {
        size = Math.max(10f, Math.min(32f, value));
        boolean hyphensChanged = hyphens != enabled;
        hyphens = enabled;
        if (hyphensChanged) {
            prefs.edit().putBoolean(PREF_HYPHENS, hyphens).apply();
        }
        if (editorView != null) {
            editorView.setHyphenationEnabled(hyphens);
            editorView.setFontState(fontState());
        }
        status();
        strip.removeCallbacks(savePrefs);
        strip.postDelayed(savePrefs, 250);
    }

    private final Runnable savePrefs = () -> prefs.edit()
        .putFloat("size", size).putBoolean(PREF_HYPHENS, hyphens)
        .putBoolean(PREF_LETTER_FLEX, letterFlex)
        .putString("fontMode", fontMode.getId()).apply();

    private boolean locked() {
        if (book.status != Status.COMPLETED) return false;
        feedback("Düzenlemek için 'devam' yaz", true);
        return true;
    }

    void key(int index) {
        TertapKeyAction item = bar.at(index);
        if (book == null && item != TertapKeyAction.COMMAND) { note("Önce kitap açın"); return; }
        if (item.edits && locked()) return;
        item.action.run(this);
    }

    void editorUndo(boolean redo) {
        if (pageMoves.handleHistory(this, redo)) return;
        replayingText = true;
        try {
            if (redo) editorView.performRedo();
            else editorView.performUndo();
        } finally {
            replayingText = false;
        }
    }

    void editorInsert(String value) {
        if ("\"".equals(value) && editorView.getImeController().getHasSelection()) {
            String sel = editorView.getImeController().getSelectedText();
            if (sel != null) {
                editorView.insertProgrammatically("\"" + sel + "\"");
                return;
            }
        }
        editorView.insertProgrammatically(value);
    }

    void editorSubheading() {
        TertapDocument doc = editorView.getDocument();
        int cur = editorView.getCursorOffset();
        int pIdx = doc.paragraphIndexAt(cur);
        int base = doc.paragraphStart(pIdx);
        String old = doc.paragraph(pIdx).getText();
        String next = TertapKeyAction.toggleHeading(old);
        int newCursor = Math.max(base, cur + next.length() - old.length());
        doc.replace(base, base + old.length(), next);
        editorView.getImeController().moveCursorExternally(newCursor);
        editorView.onDocumentChanged(true);
    }

    void editorFormat(Align align) {
        int row = book.lastCursorParagraphIndex;
        Paragraph p = book.page().lines.get(row);
        Paragraph next = align == null ? new Paragraph(p.styled, p.align, !p.indent) :
            new Paragraph(p.styled, align, p.indent);
        book.page().lines.set(row, next);
        if (editorView != null) editorView.setParagraphFormats(currentPageFormats());
        dirty();
    }

    void editorDivider() {
        TertapDocument doc = editorView.getDocument();
        int cur = editorView.getCursorOffset();
        int pIdx = doc.paragraphIndexAt(cur);
        int base = doc.paragraphStart(pIdx);
        String line = doc.paragraph(pIdx).getText();
        if (line.trim().isEmpty()) {
            doc.replace(base, base + line.length(), "---\n");
            editorView.getImeController().moveCursorExternally(base + 4);
        } else {
            int end = base + line.length();
            doc.insert(end, "\n---\n");
            editorView.getImeController().moveCursorExternally(end + 5);
        }
        editorView.onDocumentChanged(true);
    }

    AlertDialog.Builder dialog(String title) {
        return new AlertDialog.Builder(this, R.style.TerminalDialog) {
            @Override public AlertDialog create() {
                AlertDialog dialog = super.create();
                dialog.setOnShowListener(d -> {
                    for (int id : new int[]{AlertDialog.BUTTON_POSITIVE, AlertDialog.BUTTON_NEGATIVE,
                            AlertDialog.BUTTON_NEUTRAL}) {
                        Button action = dialog.getButton(id);
                        if (action == null) continue;
                        FontScaleGuard.fitAction(action);
                        action.setTextColor(Color.WHITE);
                        action.setTypeface(android.graphics.Typeface.MONOSPACE, android.graphics.Typeface.BOLD);
                    }
                });
                return dialog;
            }
        }.setCustomTitle(library.label(title, 17));
    }

    LinearLayout form() {
        LinearLayout form = new LinearLayout(new ContextThemeWrapper(this, R.style.TerminalDialog));
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(12), 0, dp(12), 0);
        return form;
    }

    ScrollView scroll(View child) {
        ScrollView scroll = new ScrollView(this);
        scroll.addView(child, -1, -2);
        return scroll;
    }

    EditText field(LinearLayout form, String title, String value) {
        TextView label = library.label(title, 13);
        label.setMinHeight(0);
        label.setPadding(0, dp(8), 0, 0);
        form.addView(label);
        EditText input = new EditText(form.getContext());
        input.setId(View.generateViewId());
        label.setLabelFor(input.getId());
        input.setSingleLine();
        input.setTextColor(Color.WHITE);
        input.setTypeface(android.graphics.Typeface.MONOSPACE);
        input.setText(value);
        form.addView(input, -1, -2);
        return input;
    }

    void jump() {
        LinearLayout form = form();
        EditText input = field(form, "Sayfa (1-" + book.pages.size() + ")", "");
        input.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        AlertDialog dialog = dialog("Sayfaya Git").setView(scroll(form))
            .setPositiveButton("Git", null).setNegativeButton("İptal", null).create();
        dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE);
        dialog.show();
        input.requestFocus();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            int number;
            try { number = Integer.parseInt(input.getText().toString()); }
            catch (NumberFormatException e) { number = 0; }
            if (number < 1 || number > book.pages.size()) { input.setError("Geçersiz sayfa"); return; }
            dialog.dismiss();
            go(number - 1);
        });
        input.setOnEditorActionListener((v, action, event) -> {
            if (event == null || event.getAction() == KeyEvent.ACTION_DOWN)
                dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
            return true;
        });
    }

    void confirm(String message, Runnable action) {
        dialog(message).setPositiveButton("Sil", (d,i) -> action.run()).setNegativeButton("İptal", null).show();
    }

    private void settings() {
        drawer.closeDrawers();
        LinearLayout box = form();
        TextView label = library.label(Math.round(size) + "pt", 15);
        SeekBar slider = new SeekBar(box.getContext());
        slider.setMax(22);
        slider.setProgress(Math.round(size) - 10);
        slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar s, int n, boolean user) { label.setText((n + 10) + "pt"); }
            public void onStartTrackingTouch(SeekBar s) {}
            public void onStopTrackingTouch(SeekBar s) {}
        });
        CheckBox check = new CheckBox(box.getContext());
        check.setText("Türkçe tireleme");
        check.setTextColor(Color.WHITE);
        check.setChecked(hyphens);
        CheckBox flexCheck = new CheckBox(box.getContext());
        flexCheck.setText("Harf esnekliği");
        flexCheck.setTextColor(Color.WHITE);
        flexCheck.setChecked(letterFlex);
        box.addView(label);
        box.addView(slider, -1, -2);
        box.addView(check);
        box.addView(flexCheck);
        EditText author = field(box, "Varsayılan yazar adı", prefs.getString("defaultAuthor", ""));
        box.addView(library.label("Yazı tipi", 14));
        RadioGroup fontChoices = new RadioGroup(box.getContext());
        // An explicit click on Book also resets a custom command-line face.
        final FontMode[] selectedFont = {null};
        for (FontMode mode : FontMode.values()) {
            RadioButton radio = new RadioButton(box.getContext());
            radio.setId(View.generateViewId());
            radio.setTextColor(Color.WHITE);
            radio.setTypeface(android.graphics.Typeface.MONOSPACE);
            radio.setText(mode.getId() + "  (" + mode.getLabel() + ")");
            fontChoices.addView(radio);
            radio.setChecked(mode == fontMode);
            radio.setOnClickListener(v -> selectedFont[0] = mode);
        }
        box.addView(fontChoices);
        box.addView(library.label("14. Tuş", 14));
        RadioGroup choices = new RadioGroup(box.getContext());
        for (TertapKeyAction action : TertapKeyAction.CHOICES) {
            RadioButton radio = new RadioButton(box.getContext());
            radio.setId(View.generateViewId());
            radio.setTextColor(Color.WHITE);
            radio.setTypeface(android.graphics.Typeface.MONOSPACE);
            radio.setText(action.label + (action == TertapKeyAction.DIVIDER ? "  Sahne ayracı" :
                action == TertapKeyAction.JUMP ? "  Sayfaya git" : "  Komut kutusu"));
            choices.addView(radio);
            radio.setChecked(action == bar.at(13));
            radio.setOnClickListener(v -> bar.lastKey(action));
        }
        box.addView(choices);
        Button license = new Button(box.getContext());
        license.setText("Lisanslar ve kaynak kodu");
        license.setOnClickListener(v -> showLicenses());
        FontScaleGuard.fitAction(license);
        box.addView(license);
        Button privacy = new Button(box.getContext());
        privacy.setText("Gizlilik politikası");
        privacy.setOnClickListener(v -> showPrivacyPolicy());
        FontScaleGuard.fitAction(privacy);
        box.addView(privacy);
        dialog("Yazma ayarları").setView(scroll(box)).setPositiveButton("Tamam", (d,i) -> {
            prefs.edit().putString("defaultAuthor", TurkishTextRules.nfc(author.getText().toString().trim())).apply();
            if (selectedFont[0] != null) setFontMode(selectedFont[0]);
            if (flexCheck.isChecked() != letterFlex) setLetterFlex(flexCheck.isChecked());
            zoom(slider.getProgress() + 10, check.isChecked());
        }).show();
    }

    private void showPrivacyPolicy() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        try (java.io.Reader reader = new java.io.InputStreamReader(
                getAssets().open("gizlilik_politikasi.txt"), java.nio.charset.StandardCharsets.UTF_8)) {
            StringBuilder text = new StringBuilder();
            char[] buffer = new char[2048];
            int count;
            while ((count = reader.read(buffer)) != -1) text.append(buffer, 0, count);
            TextView policy = library.label(text.toString(), 14);
            policy.setTextIsSelectable(true);
            box.addView(policy);
        } catch (java.io.IOException error) {
            box.addView(library.label("Gizlilik politikası okunamadı.", 14));
        }
        String url = "https://muko-code.github.io/Tertap-bolum1/";
        TextView link = library.label("Web'de aç: " + url, 14);
        link.setPaintFlags(link.getPaintFlags() | android.graphics.Paint.UNDERLINE_TEXT_FLAG);
        link.setOnClickListener(v -> {
            try {
                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE));
            } catch (android.content.ActivityNotFoundException | SecurityException error) {
                android.widget.Toast.makeText(this, "Tarayıcı açılamadı.", android.widget.Toast.LENGTH_SHORT).show();
            }
        });
        box.addView(link);
        dialog("Gizlilik politikası").setView(scroll(box)).setPositiveButton("Tamam", null).show();
    }

    private void showLicenses() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        TextView source = library.label("https://github.com/muko-code/Tertap-bolum1", 14);
        android.text.util.Linkify.addLinks(source, android.text.util.Linkify.WEB_URLS);
        source.setLinkTextColor(Color.WHITE);
        box.addView(source);
        for (String asset : new String[]{"NOTICE", "LICENSE.md", "fonts/OFL.txt", "hyph-tr.NOTICE"}) {
            try (java.io.BufferedReader reader = new java.io.BufferedReader(new java.io.InputStreamReader(
                    getAssets().open(asset), java.nio.charset.StandardCharsets.UTF_8))) {
                StringBuilder text = new StringBuilder(asset).append("\n\n");
                String line;
                while ((line = reader.readLine()) != null) text.append(line.replace('\u2014', '-')).append('\n');
                TextView label = library.label(text.toString(), 14);
                label.setTextIsSelectable(true);
                box.addView(label);
            } catch (java.io.IOException error) {
                box.addView(library.label(asset + " okunamadı", 14));
            }
        }
        dialog("Lisanslar ve kaynak kodu").setView(scroll(box)).setPositiveButton("Tamam", null).show();
    }

    private void message(String title, String text) {
        ScrollView box = new ScrollView(this);
        box.setBackgroundColor(0xff0d0d0d);
        box.addView(library.label(text, 14));
        dialog(title).setView(box).setPositiveButton("Tamam", null).show();
    }

    private void info() {
        if (!saves.flush()) return;
        long chars = 0;
        for (Page page : book.pages) for (Paragraph p : page.lines)
            chars += Graphemes.count(p.text);
        message(book.title, "Yazar - " + (book.author.isEmpty() ? "-" : book.author) + "\n" + (book.status == Status.ACTIVE ? "Etkin" : "Tamamlandı") +
            "\n" + book.pages.size() + " sayfa - " + words() + " kelime\n" + chars +
            " karakter\nYaklaşık " + ((words() + 249) / 250) + " roman sayfası\nSon kayıt " +
            java.text.DateFormat.getDateTimeInstance().format(new Date(book.updatedAt)));
    }

    void showCommandGuide() {
        hideKeyboard();
        if (activeGuideSheet != null && activeGuideSheet.isShowing()) {
            activeGuideSheet.dismiss();
        }
        CommandGuideSheet sheet = new CommandGuideSheet(this, fillText -> {
            if (bar != null) bar.prefillCommand(fillText);
        });
        sheet.setOnDismissListener(d -> {
            if (activeGuideSheet == sheet) activeGuideSheet = null;
        });
        activeGuideSheet = sheet;
        sheet.show();
    }

    private void showBookList(String shelfId) {
        String heading = shelfId == null ? "Kitaplar" : library.shelves.name(shelfId);
        List<Book> all = shelfId == null ? library.all() : library.booksOn(shelfId);
        if (all.isEmpty()) {
            String prefix = shelfId == null ? "" : heading + " > ";
            message(heading, "Kayıtlı kitap yok.\nYeni kitap için: yeni " + prefix + "<ad>");
            return;
        }
        String[] labels = new String[all.size()];
        for (int i = 0; i < all.size(); i++) {
            Book b = all.get(i);
            labels[i] = (b == book ? "- " : "") + (b.status == Status.COMPLETED ? "[x] " : "") + b.title;
        }
        dialog(heading).setAdapter(new ArrayAdapter<String>(this, android.R.layout.simple_list_item_1, labels) {
            @Override public View getView(int index, View old, ViewGroup parent) {
                return library.label(labels[index], 14);
            }
        }, (d, which) -> open(all.get(which), -1, 0, false)).show();
    }

    private void showPageList() {
        int count = book.pages.size();
        String[] labels = new String[count];
        for (int i = 0; i < count; i++) {
            String preview = "";
            for (Paragraph p : book.pages.get(i).lines) {
                String t = p.text.trim();
                if (!t.isEmpty()) { preview = t.length() > 28 ? t.substring(0, 28) + "..." : t; break; }
            }
            String prefix = i == book.lastPageIndex ? "- " : "";
            labels[i] = prefix + "Sayfa " + (i + 1) + (preview.isEmpty() ? "" : "  - " + preview);
        }
        dialog("Sayfalar (" + count + ")").setAdapter(new ArrayAdapter<String>(this, android.R.layout.simple_list_item_1, labels) {
            @Override public View getView(int index, View old, ViewGroup parent) {
                return library.label(labels[index], 14);
            }
        }, (d, which) -> go(which)).show();
    }

    private static final class ChapterRef {
        final int page;
        final int row;
        final String title;
        ChapterRef(int page, int row, String title) {
            this.page = page;
            this.row = row;
            this.title = title;
        }
    }

    private List<ChapterRef> collectChapters(Book target) {
        List<ChapterRef> out = new ArrayList<>();
        if (target == null) return out;
        for (int i = 0; i < target.pages.size(); i++) {
            List<Paragraph> lines = target.pages.get(i).lines;
            for (int j = 0; j < lines.size(); j++) {
                Paragraph p = lines.get(j);
                if (p.type == Type.H1) {
                    String title = p.text.length() > 2 ? p.text.substring(2).trim() : "";
                    out.add(new ChapterRef(i, j, title));
                }
            }
        }
        return out;
    }

    private void showChapterList() {
        List<ChapterRef> chapters = collectChapters(book);
        if (chapters.isEmpty()) {
            message("Bölümler", "Bu kitapta henüz # BLM başlığı yok.");
            return;
        }
        String[] labels = new String[chapters.size()];
        for (int i = 0; i < chapters.size(); i++) {
            ChapterRef ch = chapters.get(i);
            labels[i] = "# " + (ch.title.isEmpty() ? "(Adsız bölüm)" : ch.title) + "  s." + (ch.page + 1);
        }
        dialog("Bölümler (" + chapters.size() + ")").setAdapter(new ArrayAdapter<String>(this, android.R.layout.simple_list_item_1, labels) {
            @Override public View getView(int index, View old, ViewGroup parent) {
                return library.label(labels[index], 14);
            }
        }, (d, which) -> {
            ChapterRef ch = chapters.get(which);
            open(book, ch.page, ch.row, false);
        }).show();
    }

    private boolean jumpToChapter(String rawQuery) {
        List<ChapterRef> chapters = collectChapters(book);
        String qTr = TurkishTextRules.lower(TurkishTextRules.nfc(rawQuery.trim()));
        String qFold = normalize(rawQuery.trim());
        ChapterRef exact = null, prefix = null, contains = null;
        for (ChapterRef ch : chapters) {
            String tTr = TurkishTextRules.lower(TurkishTextRules.nfc(ch.title));
            String tFold = normalize(ch.title);
            if (tTr.equals(qTr) || tFold.equals(qFold)) { exact = ch; break; }
            if (prefix == null && (tTr.startsWith(qTr) || tFold.startsWith(qFold))) prefix = ch;
            if (contains == null && (tTr.contains(qTr) || tFold.contains(qFold))) contains = ch;
        }
        ChapterRef match = exact != null ? exact : (prefix != null ? prefix : contains);
        if (match == null) return false;
        open(book, match.page, match.row, false);
        return true;
    }

    private static boolean isQuoteChar(char c) {
        return c == '"' || c == '\'' || c == '“' || c == '”' || c == '‘' || c == '’' || c == '«' || c == '»';
    }

    /** Strips accidental leading/trailing straight or curly quotes around a command or argument. */
    static String stripWrappingQuotes(String raw) {
        if (raw == null) return "";
        String s = TurkishTextRules.nfc(raw).trim();
        while (s.length() >= 2 && isQuoteChar(s.charAt(0)) && isQuoteChar(s.charAt(s.length() - 1))) {
            s = s.substring(1, s.length() - 1).trim();
        }
        while (!s.isEmpty() && isQuoteChar(s.charAt(0))) {
            s = s.substring(1).trim();
        }
        while (!s.isEmpty() && isQuoteChar(s.charAt(s.length() - 1))) {
            s = s.substring(0, s.length() - 1).trim();
        }
        return s;
    }

    static String normalize(String word) {
        return TertapCommandRegistry.fold(word);
    }

    private static FontMode parseFontModeArg(String rawArg) {
        String norm = normalize(rawArg);
        if (norm.equals("kitap")) return FontMode.BOOK;
        if (norm.equals("sade") || norm.equals("terminal")) return FontMode.TERMINAL;
        return FontMode.fromId(rawArg);
    }

    private static Align parseAlignArg(String rawArg) {
        String norm = normalize(rawArg);
        switch (norm) {
            case "yasli": case "j": return Align.J;
            case "sol": case "sola": case "l": return Align.L;
            case "orta": case "ortala": case "c": return Align.C;
            case "sag": case "saga": case "r": return Align.R;
            default: return null;
        }
    }

    // ------------------------------------------------------------------ Komut~$ engine

    private String pendingDeleteId;
    private String pendingDeleteShelf;
    private String searchQuery = "";
    private boolean searchFold;
    private int searchPage = -1, searchPara = -1, searchOff = -1;

    private boolean fail(String message) {
        feedback(message, true);
        return false;
    }

    private boolean usageError(String head) {
        return fail(TertapCommandRegistry.usageMessage(head));
    }

    /**
     * Runs one `Komut~$` command. Returns false when the command was rejected (usage error, unknown
     * command, missing book…) so the command line can keep the text for correction; feedback is
     * always silent (status strip + command-line feedback row, never a Toast).
     */
    boolean command(String raw) {
        String clean = stripWrappingQuotes(raw);
        if (clean.isEmpty()) return true;
        pendingPrefill = null;
        TertapCommandRegistry.Parsed parsed = TertapCommandRegistry.parse(clean);
        String cmd = parsed.head;
        String arg = stripWrappingQuotes(parsed.arg);
        if (!cmd.equals("sil")) pendingDeleteId = null;
        if (!TertapCommandRegistry.isKnownHead(cmd)) {
            return fail("Bilinmeyen komut: " + parsed.typed + " - rehber yazın");
        }
        try {
            String shelfId = null;
            if (parsed.shelf != null) {
                String name = stripWrappingQuotes(parsed.shelf);
                if (name.isEmpty()) return fail("Raf adı gerekli");
                if (name.contains(">") || arg.contains(">")) return fail("Tek bir > kullanın");
                shelfId = cmd.equals("tasi") ? shelfReference(name) : library.shelves.find(name);
                if (shelfId == null) return missingShelf(name);
            }
            // A numeric argument without a destination is still a page move.
            if (cmd.equals("tasi") && (shelfId != null || !arg.matches("[+-]?\\d+(?:\\s+[+-]?\\d+)*"))) {
                return shelfId == null ? moveByReference(arg) : moveBook(shelfId, arg);
            }
            switch (cmd) {
                case "raf paylas":
                case "kitap paylas":
                case "sayfa paylas":
                    return shareSelection(cmd, arg);
                case "bilgi":
                    return drawerInfo(arg);
                case "renkler":
                    if (arg.isEmpty()) new ColorsDialog(this).show();
                    else if (normalize(arg).equals("varsayilan")) {
                        colors.preset(false);
                        colors.apply(this);
                    } else return fail("kullanım: renkler [varsayılan]");
                    return true;
                case "raflar":
                    if (!arg.isEmpty()) return fail("kullanım: raflar");
                    message("Raflar", android.text.TextUtils.join("\n", shelfNames(library.shelves.ids())));
                    return true;
                case "raf":
                    return shelfCommand(parsed.arg);
                case "odak":
                case "kelime":
                    if (cmd.equals("kelime") && book == null) return fail("Önce kitap açın");
                    int value = normalize(arg).equals("kapat") ? 0 : Integer.parseInt(arg);
                    if (value < 0) return usageError(cmd);
                    feedbackText = null;
                    if (cmd.equals("odak")) {
                        focusDeadline = value == 0 ? 0 : android.os.SystemClock.elapsedRealtime() + value * 60_000L;
                        updateFocus();
                    } else {
                        prefs.edit().putInt("wordGoal:" + book.id, value).apply();
                        status();
                    }
                    return true;
                case "lisans":
                    showLicenses();
                    return true;
                case "rehber":
                case "yardim":
                    showCommandGuide();
                    return true;
                case "kilavuz":
                    Book guide = library.guide();
                    if (guide != null) open(guide, -1, 0, false);
                    return true;
                case "yeni":
                    if (arg.isEmpty()) {
                        if (shelfId != null) return fail("kullanım: yeni <raf> > <ad>");
                        library.metadata(null, false);
                        return true;
                    }
                    if (arg.contains("/")) return fail("Rafta kitap açmak için: yeni <raf> > <ad>");
                    Book created = library.createBook(arg, shelfId == null ? Shelves.OTHER : shelfId);
                    if (created == null) return fail("Kitap oluşturulamadı");
                    open(created, -1, 0, true);
                    return true;
                case "ac":
                    if (arg.isEmpty()) {
                        showBookList(shelfId);
                    } else {
                        Book found = shelfId == null ? library.findByTitle(arg) : exactBook(arg, shelfId);
                        if (found == null) return shelfId == null ? fail("Kitap bulunamadı: " + arg) : false;
                        open(found, -1, 0, false);
                    }
                    return true;
                case "kitaplar":
                    showBookList(shelfId);
                    return true;
                case "sil":
                    return deleteBookCommand(arg, shelfId);
                case "boyut":
                case "punto":
                    int n = Integer.parseInt(arg);
                    if (n < 10 || n > 32) return usageError(cmd);
                    zoom(n, hyphens);
                    return true;
                case "yazitipi":
                    WritingFaceDialog.show(this);
                    return true;
                case "yazi":
                case "font":
                    FontMode target = arg.isEmpty() ? null : parseFontModeArg(arg);
                    if (target == null) return usageError(cmd);
                    setFontMode(target);
                    return true;
                case "tireleme":
                    if (arg.isEmpty()) { setHyphens(!hyphens); return true; }
                    String option = normalize(arg);
                    if (option.equals("ac")) { setHyphens(true); return true; }
                    if (option.equals("kapat")) { setHyphens(false); return true; }
                    return usageError(cmd);
                case "esneklik":
                    if (arg.isEmpty()) { setLetterFlex(!letterFlex); return true; }
                    String flexOpt = normalize(arg);
                    if (flexOpt.equals("ac")) { setLetterFlex(true); return true; }
                    if (flexOpt.equals("kapat")) { setLetterFlex(false); return true; }
                    return usageError(cmd);
                case "noktalama":
                    if (arg.isEmpty()) { setSmartPunctuation(!smartPunctuation); return true; }
                    String punctOpt = normalize(arg);
                    if (punctOpt.equals("ac")) { setSmartPunctuation(true); return true; }
                    if (punctOpt.equals("kapat")) { setSmartPunctuation(false); return true; }
                    return usageError(cmd);
                case "ice":
                    if (arg.isEmpty() || normalize(arg).equals("aktar")) {
                        requestImportDocument();
                        return true;
                    }
                    return usageError(cmd);
                default:
                    break;
            }
            if (book == null && cmd.equals("devam")) {
                Book completed = library.latestCompleted();
                if (completed == null) return fail("Tamamlanmış kitap yok");
                resume(completed);
                return true;
            }
            if (book == null) return fail("Önce kitap açın");
            switch (cmd) {
                case "kaydet":
                    saves.flushNow();
                    feedback("Kaydedildi", false);
                    return true;
                case "kapat":
                case "duraklat":
                    pauseBook();
                    return true;
                case "bitir":
                    if (!locked()) library.metadata(book, true);
                    return true;
                case "devam":
                    resume(book);
                    return true;
                case "tasi":
                    if (locked()) return false;
                    String[] numbers = arg.split("\\s+");
                    if (numbers.length > 2) return usageError(cmd);
                    int from = numbers.length == 1 ? book.lastPageIndex : Integer.parseInt(numbers[0]) - 1;
                    int to = Integer.parseInt(numbers[numbers.length - 1]) - 1;
                    if (from < 0 || to < 0 || from >= book.pages.size() || to >= book.pages.size())
                        return fail("Sayfa aralık dışında");
                    feedbackText = null;
                    return pageMoves.move(this, from, to);
                case "git":
                    goClamped(Integer.parseInt(arg));
                    return true;
                case "sayfa":
                    if (arg.isEmpty()) { showPageList(); return true; }
                    String pageOpt = normalize(arg);
                    if (pageOpt.equals("sil")) {
                        if (locked()) return false;
                        deletePage();
                        return true;
                    }
                    if (pageOpt.equals("yeni")) {
                        if (locked()) return false;
                        addPage(null);
                        return true;
                    }
                    goClamped(Integer.parseInt(arg));
                    return true;
                case "sonraki":
                case "onceki":
                    return stepPage(cmd.equals("sonraki") ? 1 : -1);
                case "bolum":
                    if (arg.isEmpty()) { showChapterList(); return true; }
                    String[] chapterParts = arg.split("\\s+", 2);
                    if (normalize(chapterParts[0]).equals("yeni")) {
                        String chapterTitle = chapterParts.length == 2 ? stripWrappingQuotes(chapterParts[1]) : "";
                        if (chapterTitle.isEmpty()) return usageError(cmd);
                        return newChapter(chapterTitle);
                    }
                    if (!jumpToChapter(arg)) return fail("Bölüm bulunamadı: " + arg);
                    return true;
                case "bul":
                    return findCommand(arg);
                case "degistir":
                    return replaceCommand(arg);
                case "hizala":
                    Align targetAlign = parseAlignArg(arg);
                    if (targetAlign == null) return usageError(cmd);
                    if (locked()) return false;
                    editorFormat(targetAlign);
                    return true;
                case "isim":
                case "ad":
                    if (arg.isEmpty() || arg.contains(">")) return usageError(cmd);
                    if (library.update(book, arg, book.author, false)) {
                        library.refresh();
                        status();
                    }
                    return true;
                case "yazar":
                    if (arg.isEmpty()) return usageError(cmd);
                    library.update(book, book.title, arg, false);
                    return true;
                case "gonder":
                case "paylas":
                    return handleShareCommand(cmd, arg);
                case "disa":
                    return handleExportCommand(cmd, arg);
                case "istatistik":
                    info();
                    return true;
                default:
                    return fail("Bilinmeyen komut: " + parsed.typed + " - rehber yazın");
            }
        } catch (NumberFormatException e) {
            return usageError(cmd);
        }
    }

    private boolean missingShelf(String name) {
        return fail(name + " rafı bulunamadı - önce 'raf yeni " + name + "' yazın");
    }

    // A null scope searches all shelves for a named move. Never guess from a prefix.
    private Book exactBook(String title, String shelfId) {
        String key = normalize(title);
        List<Book> matches = new ArrayList<>();
        for (Book candidate : shelfId == null ? library.all() : library.booksOn(shelfId)) {
            if (normalize(candidate.title).equals(key)) matches.add(candidate);
        }
        if (matches.size() == 1) return matches.get(0);
        if (matches.isEmpty()) {
            fail("Kitap bulunamadı: " + title);
        } else {
            if (shelfId == null && matches.contains(book)) return book;
            List<String> names = new ArrayList<>();
            for (Book b : matches) names.add(library.shelves.name(library.shelves.shelfOf(b)));
            String hint = shelfId == null ? " - önce aç <raf> > " + title + " ile açın"
                : " - raf listesinden seçip birinin adını değiştirin";
            fail("Aynı adlı kitaplar: " + android.text.TextUtils.join(", ", names) + hint);
        }
        return null;
    }

    private String[] shelfNames(List<String> ids) {
        String[] names = new String[ids.size()];
        for (int i = 0; i < ids.size(); i++) names[i] = library.shelves.name(ids.get(i));
        return names;
    }

    private static String reference(String text, String kind) {
        String[] parts = text.trim().split("\\s+", 2);
        return parts.length == 2 && normalize(parts[0]).equals(kind) ? parts[1] : text.trim();
    }

    private String shelfReference(String text) {
        String name = reference(text, "raf");
        if (!name.matches("[0-9]+")) return library.shelves.find(name);
        List<String> ids = library.shelves.ids();
        int n = Integer.parseInt(name);
        return n > 0 && n <= ids.size() ? ids.get(n - 1) : null;
    }

    private Book bookReference(String text) {
        String name = reference(text, "kitap");
        if (name.isEmpty()) {
            if (book == null) fail("Önce kitap açın");
            return book;
        }
        if (!name.matches("[0-9]+")) return exactBook(name, null);
        Book target = library.numbered(Integer.parseInt(name));
        if (target == null) fail("Kitap bulunamadı: " + name);
        return target;
    }

    private boolean drawerInfo(String arg) {
        Book target = null;
        String shelf = null;
        if (normalize(arg.split("\\s+", 2)[0]).equals("raf")) {
            shelf = shelfReference(arg);
            if (shelf == null) return fail("Raf bulunamadı: " + arg);
        } else {
            target = bookReference(arg);
            if (target == null) return false;
        }
        drawer.openDrawer(GravityCompat.START, false);
        drawerPanel.show(target, shelf);
        drawerPanel.info();
        return true;
    }

    private Runnable cancelCommandExport;

    private boolean shareSelection(String head, String arg) {
        TertapCommandRegistry.ShareArgs request;
        try {
            request = new TertapCommandRegistry.ShareArgs(head, arg);
        } catch (IllegalArgumentException invalid) {
            return usageError(head);
        }
        List<Book> targets;
        List<Integer> pages = null;
        String shelfName = null;
        if (head.equals("raf paylas")) {
            String shelf = shelfReference(request.reference);
            if (shelf == null) return fail("Raf bulunamadı: " + request.reference);
            targets = library.booksOn(shelf);
            if (targets.isEmpty()) return fail("Bu rafta paylaşılacak kitap yok");
            shelfName = library.shelves.name(shelf);
            if (request.format.equals("metin")) return sendSelection(ShelfExport.names(shelfName, targets));
        } else if (head.equals("sayfa paylas")) {
            if (book == null) return fail("Önce kitap açın");
            try {
                pages = PageSelection.parse(request.reference, book.pages.size());
            } catch (IllegalArgumentException invalid) {
                return fail("Geçersiz sayfa - 1-" + book.pages.size());
            }
            targets = Collections.singletonList(book);
        } else {
            Book target = bookReference(request.reference);
            if (target == null) return false;
            targets = Collections.singletonList(target);
        }

        if (cancelCommandExport != null) return fail("Paylaşım hazırlanıyor");
        ShelfExport.Format format = ShelfExport.Format.valueOf(request.format.toUpperCase(Locale.ROOT));
        ShelfExport.Listener listener = new ShelfExport.Listener() {
            @Override public void progress(int done, int total) {
                note("Hazırlanıyor... (" + done + "/" + total + ")");
                strip.removeCallbacks(clearFeedback);
                feedbackUntil = Long.MAX_VALUE;
            }
            @Override public void ready(Intent intent) {
                cancelCommandExport = null;
                note("Paylaşım hazır");
                sendSelection(intent);
            }
            @Override public void failed() {
                cancelCommandExport = null;
                fail("Paylaşım hazırlanamadı");
            }
        };
        listener.progress(0, pages == null ? targets.size() : pages.size());
        cancelCommandExport = ShelfExport.start(this, shelfName, targets, format, pages, listener);
        return true;
    }

    private boolean sendSelection(Intent send) {
        try {
            startActivity(Intent.createChooser(send, "Paylaş"));
            return true;
        } catch (android.content.ActivityNotFoundException | SecurityException error) {
            return fail("Paylaşım açılamadı");
        }
    }

    // Keep the one-book picker and require an unambiguous pair when '>' is omitted.
    private boolean moveByReference(String raw) {
        String arg = raw.trim().replaceAll("\\s+", " ");
        if (arg.isEmpty() || arg.indexOf(' ') < 0) return moveBook(null, arg);
        String whole = reference(arg, "kitap");
        if (whole.matches("[0-9]+") || library.hasTitle(whole)) return moveBook(null, arg);
        String title = null, destination = null;
        for (int space = arg.indexOf(' '); space >= 0; space = arg.indexOf(' ', space + 1)) {
            String left = arg.substring(0, space);
            String right = arg.substring(space + 1);
            String name = reference(left, "kitap");
            if (!name.matches("[0-9]+") && !library.hasTitle(name)) continue;
            String id = shelfReference(right);
            if (id == null) continue;
            if (destination != null) return fail("Kitap ve rafı > ile ayırın");
            destination = id;
            title = left;
        }
        return destination == null ? moveBook(null, arg) : moveBook(destination, title);
    }

    private boolean moveBook(String shelfId, String title) {
        Book target = bookReference(title);
        if (target == null) return false;
        if (shelfId != null) {
            assignShelf(target, shelfId);
        } else {
            List<String> ids = library.shelves.ids();
            String[] names = shelfNames(ids);
            dialog("Hangi rafa?").setAdapter(new ArrayAdapter<String>(this, android.R.layout.simple_list_item_1, names) {
                @Override public View getView(int index, View old, ViewGroup parent) {
                    return library.label(names[index], 14);
                }
            }, (d, which) -> assignShelf(target, ids.get(which))).setNegativeButton("İptal", null).show();
        }
        return true;
    }

    private void assignShelf(Book target, String shelfId) {
        library.shelves.assign(target, shelfId);
        library.refresh();
        note("Raf - " + library.shelves.name(shelfId));
    }

    private boolean shelfCommand(String arg) {
        Shelves shelves = library.shelves;
        String[] parts = arg.split("\\s+", 2);
        String op = normalize(parts[0]);
        if (!op.equals("yeni") && !op.equals("sil")) return usageError("raf");
        String name = parts.length == 2 ? stripWrappingQuotes(parts[1]) : "";
        if (name.isEmpty()) return fail("Raf adı gerekli");
        String id = shelves.find(name);
        if (op.equals("yeni")) {
            if (name.contains("/") || name.contains(">")) return fail("Raf adında / veya > kullanılamaz");
            if (Shelves.OTHER.equals(id)) return fail("Diğer adı varsayılan rafa ayrılmıştır");
            if (id != null) return fail("Raf zaten var");
            shelves.create(name);
            note("Raf oluşturuldu - " + name);
        } else {
            if (id == null) return missingShelf(name);
            if (Shelves.OTHER.equals(id)) return fail("Diğer rafı silinemez");
            shelves.remove(id);
            note("Raf silindi - Kitaplar Diğer rafında");
        }
        library.refresh();
        return true;
    }

    private boolean handleShareCommand(String cmd, String arg) {
        if (arg.isEmpty()) { shareTertap(book); return true; }
        String[] tokens = arg.trim().split("\\s+");
        String fmt = normalize(tokens[0]);
        if (tokens.length == 1) {
            if (fmt.equals("tertap")) { shareTertap(book); return true; }
            if (fmt.equals("txt")) { shareTxt(book); return true; }
            if (fmt.equals("pdf")) { sharePdf(book); return true; }
            if (fmt.equals("png")) return sharePng(book, null);
            return usageError(cmd);
        }
        if (tokens.length == 2 && fmt.equals("png")) {
            int pageNo = Integer.parseInt(tokens[1]);
            return sharePng(book, pageNo);
        }
        return usageError(cmd);
    }

    private boolean handleExportCommand(String cmd, String arg) {
        if (arg.isEmpty()) { requestExportDocument(book); return true; }
        String[] rawTokens = arg.trim().split("\\s+");
        int idx = 0;
        if (normalize(rawTokens[0]).equals("aktar")) {
            idx = 1;
        } else {
            return usageError(cmd);
        }
        int remaining = rawTokens.length - idx;
        if (remaining == 0) { requestExportDocument(book); return true; }
        String fmt = normalize(rawTokens[idx]);
        if (remaining == 1) {
            if (fmt.equals("tertap")) { requestExportDocument(book); return true; }
            if (fmt.equals("pdf")) { requestExportPdf(book); return true; }
            if (fmt.equals("png")) return requestExportPng(book, null);
            return usageError(cmd);
        }
        if (remaining == 2 && fmt.equals("png")) {
            int pageNo = Integer.parseInt(rawTokens[idx + 1]);
            return requestExportPng(book, pageNo);
        }
        return usageError(cmd);
    }

    private boolean stepPage(int delta) {
        int next = book.lastPageIndex + delta;
        if (next < 0) { feedback("İlk sayfadasın", false); return true; }
        if (next >= book.pages.size()) { feedback("Son sayfadasın", false); return true; }
        go(next);
        return true;
    }

    /** Re-binds the editor to the (already mutated) current page, keeping scroll, then autosaves. */
    private void rebindAfterBookEdit(boolean keepScroll) {
        bindEditorToCurrentPage(keepScroll && editorView != null ? editorView.getScrollYPx() : 0f);
        if (editorView != null) editorView.post(() -> editorView.ensureCursorVisible());
        dirty();
    }

    private boolean newChapter(String title) {
        if (locked()) return false;
        List<Paragraph> lines = book.page().lines;
        int row = Math.max(0, Math.min(book.lastCursorParagraphIndex, lines.size() - 1));
        Paragraph heading = new Paragraph("# " + title, Align.C, false);
        int at;
        if (lines.get(row).text.trim().isEmpty()) {
            lines.set(row, heading);
            at = row;
        } else {
            lines.add(row + 1, heading);
            at = row + 1;
        }
        if (at == lines.size() - 1) lines.add(new Paragraph(""));
        book.position(book.lastPageIndex, at + 1, 0);
        rebindAfterBookEdit(false);
        feedback("Bölüm eklendi: " + title, false);
        return true;
    }

    /** Moves the caret to a (page, paragraph, offset) inside the open book and scrolls it into view. */
    private void jumpTo(int page, int para, int offset) {
        boolean samePage = page == book.lastPageIndex;
        if (!samePage) open(book, page, para, false);
        book.position(page, para, offset);
        bindEditorToCurrentPage(samePage && editorView != null ? editorView.getScrollYPx() : 0f);
        if (editorView != null) editorView.post(() -> editorView.ensureCursorVisible());
        status();
    }

    private static String searchKey(String text, boolean fold) {
        String lower = TertapCommandRegistry.lowerTr(text);
        return fold ? TertapCommandRegistry.foldChars(lower) : lower;
    }

    private boolean findCommand(String arg) {
        boolean again = arg.isEmpty();
        if (again && searchQuery.isEmpty()) return usageError("bul");
        String query = again ? searchQuery : TurkishTextRules.nfc(arg);
        int page = book.lastPageIndex, para = book.lastCursorParagraphIndex, off = book.lastCursorOffset;
        if (again && searchPage >= 0 && searchPage == page && searchPara == para && searchOff == off) {
            off = off + 1;
        }
        boolean mode = again ? searchFold : false;
        int[] hit = searchBook(searchKey(query, mode), mode, page, para, off);
        if (hit == null && !again) {
            mode = true;
            hit = searchBook(searchKey(query, true), true, page, para, off);
        }
        if (hit == null) return fail("Bulunamadı: " + query);
        searchQuery = query;
        searchFold = mode;
        searchPage = hit[0];
        searchPara = hit[1];
        searchOff = hit[2];
        jumpTo(hit[0], hit[1], hit[2]);
        feedback("bul \"" + query + "\" - sayfa " + (hit[0] + 1) + " - tekrar için: bul", false);
        return true;
    }

    private int[] searchBook(String needle, boolean fold, int startPage, int startPara, int startOff) {
        if (needle.isEmpty()) return null;
        List<int[]> order = new ArrayList<>();
        for (int i = 0; i < book.pages.size(); i++) {
            int count = book.pages.get(i).lines.size();
            for (int j = 0; j < count; j++) order.add(new int[]{i, j});
        }
        int start = 0;
        for (int k = 0; k < order.size(); k++) {
            if (order.get(k)[0] == startPage && order.get(k)[1] == startPara) { start = k; break; }
        }
        for (int step = 0; step <= order.size(); step++) {
            int[] at = order.get((start + step) % order.size());
            String text = searchKey(book.pages.get(at[0]).lines.get(at[1]).text, fold);
            int from = step == 0 ? Math.min(startOff, text.length()) : 0;
            int idx = text.indexOf(needle, from);
            if (idx >= 0) return new int[]{at[0], at[1], idx};
        }
        return null;
    }

    private boolean replaceCommand(String arg) {
        int gt = arg.indexOf('>');
        if (gt < 0) return usageError("degistir");
        String oldText = TurkishTextRules.nfc(stripWrappingQuotes(arg.substring(0, gt)));
        String newText = TurkishTextRules.nfc(stripWrappingQuotes(arg.substring(gt + 1)));
        if (oldText.isEmpty()) return usageError("degistir");
        if (locked()) return false;
        boolean fold = false;
        int count = countOccurrences(oldText, fold);
        if (count == 0) {
            fold = true;
            count = countOccurrences(oldText, true);
        }
        if (count == 0) return fail("Eşleşme yok: " + oldText);
        String needle = searchKey(oldText, fold);
        for (Page page : book.pages) {
            List<Paragraph> lines = page.lines;
            for (int i = 0; i < lines.size(); i++) {
                Paragraph p = lines.get(i);
                String key = searchKey(p.text, fold);
                if (!key.contains(needle)) continue;
                TertapDocument edited = new TertapDocument(Collections.singletonList(p.styled));
                List<Integer> matches = new ArrayList<>();
                for (int pos = key.indexOf(needle); pos >= 0; pos = key.indexOf(needle, pos + needle.length()))
                    matches.add(pos);
                for (int j = matches.size() - 1; j >= 0; j--) {
                    int pos = matches.get(j);
                    edited.replace(pos, pos + needle.length(), newText, edited.styleAt(pos));
                }
                lines.set(i, new Paragraph(edited.paragraph(0), p.align, p.indent));
            }
        }
        searchPage = searchPara = searchOff = -1;
        rebindAfterBookEdit(true);
        feedback(count + " değişiklik - \"" + oldText + "\" -> \"" + newText + "\"", false);
        return true;
    }

    private int countOccurrences(String oldText, boolean fold) {
        String needle = searchKey(oldText, fold);
        int count = 0;
        for (Page page : book.pages) for (Paragraph p : page.lines) {
            String key = searchKey(p.text, fold);
            int pos = 0, idx;
            while ((idx = key.indexOf(needle, pos)) >= 0) { count++; pos = idx + needle.length(); }
        }
        return count;
    }

    /** Exact (folded) title match first, then a unique prefix; never a fuzzy "contains" for deletion. */
    private Book findBookStrict(String query) {
        String q = normalize(query);
        if (q.isEmpty()) return null;
        Book prefix = null;
        int prefixCount = 0;
        for (Book b : library.all()) {
            String t = normalize(b.title);
            if (t.equals(q)) return b;
            if (t.startsWith(q)) { prefix = b; prefixCount++; }
        }
        return prefixCount == 1 ? prefix : null;
    }

    private boolean deleteBookCommand(String arg, String shelfId) {
        if (arg.isEmpty()) return usageError("sil");
        String title = arg;
        boolean confirm = false;
        String[] tokens = arg.split("\\s+");
        if (tokens.length >= 1 && normalize(tokens[tokens.length - 1]).equals("onayla")) {
            confirm = true;
            title = arg.substring(0, arg.length() - tokens[tokens.length - 1].length()).trim();
        }
        if (title.isEmpty()) return usageError("sil");
        Book target = shelfId == null ? findBookStrict(title) : exactBook(title, shelfId);
        if (target == null) return shelfId == null ? fail("Kitap bulunamadı: " + title) : false;
        if (!confirm || !target.id.equals(pendingDeleteId) || !java.util.Objects.equals(shelfId, pendingDeleteShelf)) {
            pendingDeleteId = target.id;
            pendingDeleteShelf = shelfId;
            String prefix = shelfId == null ? "" : library.shelves.name(shelfId) + " > ";
            pendingPrefill = "sil " + prefix + target.title + " onayla";
            feedback("Onay için: " + pendingPrefill, false);
            return true;
        }
        pendingDeleteId = null;
        if (!saves.flush()) return fail("Kaydedilemedi, silinmedi");
        String deletedTitle = target.title;
        if (target == book) {
            Book other = null;
            for (Book b : library.all()) if (b != target) { other = b; break; }
            if (other != null) open(other, -1, 0, false);
            else desk();
        }
        if (!library.deleteBook(target)) return fail("Silinemedi: " + deletedTitle);
        feedback("Silindi: " + deletedTitle, false);
        return true;
    }
}
