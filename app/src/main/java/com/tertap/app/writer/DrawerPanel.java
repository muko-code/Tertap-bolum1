package com.tertap.app.writer;

import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.text.TextUtils;
import android.view.*;
import android.view.inputmethod.EditorInfo;
import android.widget.*;
import androidx.core.graphics.ColorUtils;
import com.tertap.app.R;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;

/** One scrollable surface in the uncovered portion of the open drawer. */
final class DrawerPanel extends LinearLayout {
    private final WriterActivity owner;
    private final Library library;
    private final Shelves shelves;
    private final LinearLayout body;
    final ScrollView scroll;
    private Button footer;
    private final View left, status;
    private Book book;
    private String shelf;
    private Runnable previous, cancelExport;
    private int ink, surface, buttonColor, edge;
    private Runnable removeBackCallback;

    DrawerPanel(WriterActivity activity) {
        super(activity);
        owner = activity;
        library = owner.library;
        shelves = library.shelves;
        left = owner.findViewById(R.id.left_drawer);
        status = owner.findViewById(R.id.status_row);
        body = owner.form();
        body.setPadding(0, 0, 0, 0);
        setOrientation(VERTICAL);
        scroll = owner.scroll(body);
        addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        setVisibility(GONE);
        setFocusableInTouchMode(true);
        setClickable(true);
        RelativeLayout host = owner.findViewById(R.id.activity_tertap_root_relative_layout);
        RelativeLayout.LayoutParams bounds = new RelativeLayout.LayoutParams(0, 0);
        bounds.addRule(RelativeLayout.ALIGN_PARENT_RIGHT);
        bounds.addRule(RelativeLayout.ALIGN_PARENT_TOP);
        host.addView(this, bounds);
        OnLayoutChangeListener resize = (v,l,t,r,b,ol,ot,or,ob) -> {
            if (isOpen() && (r - l != or - ol || b - t != ob - ot)) post(this::fit);
        };
        status.addOnLayoutChangeListener(resize);
        left.addOnLayoutChangeListener(resize);
        owner.drawer.addOnLayoutChangeListener(resize);
    }

    private void fit() {
        if (!isOpen()) return;
        int gap = owner.dp(3);
        RelativeLayout.LayoutParams bounds = (RelativeLayout.LayoutParams) getLayoutParams();
        int width = Math.max(0, owner.drawer.getWidth() - left.getWidth() - 2 * gap);
        int height = Math.max(0, owner.drawer.getHeight() - status.getHeight());
        if (width == bounds.width && height == bounds.height) return;
        bounds.rightMargin = gap;
        bounds.width = width;
        bounds.height = height;
        setLayoutParams(bounds);
    }

    private static int readable(int preferred, int background) {
        if (ColorUtils.calculateContrast(preferred, background) >= 4.5) return preferred;
        return ColorUtils.calculateLuminance(background) > 0.179 ? Color.BLACK : Color.WHITE;
    }

    void show(Book selected, String shelfId) {
        owner.hideKeyboard();
        book = selected;
        shelf = shelfId;
        WriterColors colors = owner.colors;
        int menu = colors.value(2);
        surface = menu == Color.BLACK ? 0xff0d0d0d : menu;
        ink = readable(colors.label(Color.WHITE), surface);
        edge = colors.accent(0xff2a2a2a);
        if (ColorUtils.calculateContrast(edge, surface) < 1.2)
            edge = ColorUtils.blendARGB(surface, ink, .28f);
        buttonColor = ColorUtils.blendARGB(surface, ink, .14f);
        GradientDrawable background = new GradientDrawable();
        background.setColor(surface);
        background.setStroke(owner.dp(1), edge);
        setBackground(background);
        int inset = owner.dp(4);
        setPadding(inset, inset, inset, inset);
        if (footer != null) removeView(footer);
        footer = button(owner.getString(R.string.panel_close), this::close);
        addView(footer, -1, -2);
        if (!isOpen()) {
            setVisibility(VISIBLE);
            // DrawerLayout registers a platform overlay callback on Android 13+.
            if (Build.VERSION.SDK_INT >= 33) registerPanelBack();
        }
        fit();
        menu();
    }

    @androidx.annotation.RequiresApi(33)
    private void registerPanelBack() {
        android.window.OnBackInvokedDispatcher dispatcher = owner.getOnBackInvokedDispatcher();
        android.window.OnBackInvokedCallback callback = this::back;
        dispatcher.registerOnBackInvokedCallback(
            android.window.OnBackInvokedDispatcher.PRIORITY_OVERLAY, callback);
        removeBackCallback = () -> dispatcher.unregisterOnBackInvokedCallback(callback);
    }

    boolean isOpen() { return getVisibility() == VISIBLE; }

    boolean back() {
        if (!isOpen()) return false;
        if (previous != null) previous.run();
        else close();
        return true;
    }

    void close() {
        if (!isOpen()) return;
        stopExport();
        previous = null;
        if (removeBackCallback != null) removeBackCallback.run();
        removeBackCallback = null;
        if (findFocus() instanceof EditText) owner.hideKeyboard();
        setVisibility(GONE);
        body.removeAllViews();
        book = null;
        shelf = null;
    }

    @Override protected void onDetachedFromWindow() {
        close();
        super.onDetachedFromWindow();
    }

    private String name() { return book != null ? book.title : shelves.name(shelf); }

    private TextView text(String value, int size) {
        TextView v = new TextView(body.getContext());
        v.setText(value);
        v.setTypeface(Typeface.MONOSPACE);
        v.setTextSize(size);
        v.setTextColor(ink);
        v.setPadding(owner.dp(2), owner.dp(4), owner.dp(2), owner.dp(4));
        return v;
    }

    private Button button(String title, Runnable action) {
        return button(title, 12, true, action);
    }

    private Button button(String title, int size, boolean singleLine, Runnable action) {
        Button b = new Button(body.getContext());
        b.setText(title);
        b.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        b.setTextSize(size);
        b.setAllCaps(false);
        // Keep long sharing descriptions and user-defined shelf names readable.
        if (singleLine) FontScaleGuard.fitAction(b);
        else {
            b.setSingleLine(false);
            b.setEllipsize(null);
        }
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        b.setMinHeight(owner.dp(44));
        b.setPadding(0, owner.dp(5), 0, owner.dp(5));
        b.setBackgroundTintList(ColorStateList.valueOf(buttonColor));
        b.setTextColor(readable(ink, buttonColor));
        b.setOnClickListener(v -> action.run());
        return b;
    }

    private void action(String title, Runnable run) {
        body.addView(button(title, run), -1, -2);
    }

    private void wrappedAction(String title, Runnable run) {
        body.addView(button(title, 12, false, run), -1, -2);
    }

    private void stopExport() {
        if (cancelExport != null) cancelExport.run();
        cancelExport = null;
    }

    private void reset(Runnable parent) {
        stopExport();
        if (findFocus() instanceof EditText) owner.hideKeyboard();
        requestFocus();
        body.removeAllViews();
        previous = parent;
        scroll.scrollTo(0, 0);
    }

    private void menu() {
        reset(null);
        TextView title = text(name(), 13);
        title.setSingleLine();
        title.setEllipsize(TextUtils.TruncateAt.END);
        body.addView(title, -1, -2);
        action(owner.getString(R.string.panel_info), this::info);
        action(owner.getString(R.string.panel_share), this::share);
        if (book != null) action(owner.getString(R.string.a5_settings), () -> {
            Book target = book;
            close();
            owner.openA5(target, 1);
        });
        if (Shelves.OTHER.equals(shelf)) return;
        action(owner.getString(R.string.panel_rename), this::rename);
        if (book != null) action(owner.getString(R.string.panel_move), this::move);
        action(owner.getString(R.string.panel_delete), this::confirmDelete);
    }

    private void page(String title) {
        page(title, this::menu);
    }

    private void page(String title, Runnable parent) {
        reset(parent);
        action(owner.getString(R.string.panel_back), parent);
        TextView heading = text(title, 13);
        heading.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        body.addView(heading, -1, -2);
        View rule = new View(owner);
        rule.setBackgroundColor(edge);
        body.addView(rule, -1, owner.dp(1));
    }

    private void share() {
        page(owner.getString(R.string.panel_share));
        if (book != null) {
            action(owner.getString(R.string.share_book), this::formats);
            action(owner.getString(R.string.share_pages), this::pageFormats);
            return;
        }
        wrappedAction(owner.getString(R.string.share_zip), this::formats);
        wrappedAction(owner.getString(R.string.share_titles), () -> {
            List<Book> books = library.booksOn(shelf);
            if (books.isEmpty()) emptyShelf();
            else send(ShelfExport.names(name(), books));
        });
    }

    private void emptyShelf() {
        share();
        body.addView(text(owner.getString(R.string.empty_shelf), 12), -1, -2);
    }

    private void formats() {
        if (book == null && library.booksOn(shelf).isEmpty()) {
            emptyShelf();
            return;
        }
        page(owner.getString(R.string.choose_format), this::share);
        for (ShelfExport.Format format : ShelfExport.Format.values()) {
            action("." + format.name(), () -> prepare(format, null, this::formats));
        }
    }

    private void pageFormats() {
        page(owner.getString(R.string.choose_format), this::share);
        for (ShelfExport.Format format : new ShelfExport.Format[]{
                ShelfExport.Format.PNG, ShelfExport.Format.PDF, ShelfExport.Format.TXT, ShelfExport.Format.DOCX}) {
            action("." + format.name(), () -> new Keypad(format).show());
        }
    }

    private final class Keypad {
        final ShelfExport.Format format;
        final PageSelection selected = new PageSelection(book.pages.size());
        final TextView current = text("", 12);
        final TextView warning = text("", 11);
        final LinearLayout tags = new LinearLayout(body.getContext());
        final Button submit;
        String digits = "";

        Keypad(ShelfExport.Format format) {
            this.format = format;
            tags.setOrientation(VERTICAL);
            submit = button("", () -> prepare(format, selected.pages(), this::show));
        }

        void show() {
            owner.hideKeyboard();
            page(owner.getString(R.string.output_format, format.name()), DrawerPanel.this::pageFormats);
            body.addView(tags, -1, -2);
            body.addView(current, -1, -2);
            String[] keys = {"1","2","3","4","5","6","7","8","9","C","0","<-"};
            for (int row = 0; row < 4; row++) {
                LinearLayout line = new LinearLayout(body.getContext());
                for (int col = 0; col < 3; col++) {
                    String key = keys[3 * row + col];
                    Button b = button(key, 14, true, () -> press(key));
                    b.setBackground(new android.graphics.drawable.ColorDrawable(buttonColor));
                    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, owner.dp(44), 1);
                    lp.setMargins(1, 1, 1, 1);
                    line.addView(b, lp);
                }
                body.addView(line, -1, -2);
            }
            body.addView(warning, -1, -2);
            action(owner.getString(R.string.keypad_add), () -> {
                Integer error = selected.add(digits);
                if (error == null) digits = "";
                refresh(error);
            });
            body.addView(submit, -1, -2);
            refresh(null);
        }

        private void press(String key) {
            if (key.equals("C")) digits = "";
            else if (key.equals("<-")) digits = digits.substring(0, Math.max(0, digits.length() - 1));
            else if (digits.length() < 10) digits += key;
            warning.setVisibility(GONE);
            updateInput();
        }

        private void updateInput() {
            current.setText(owner.getString(R.string.entered, digits.isEmpty() ? "-" : digits, selected.total));
        }

        private void refresh(Integer error) {
            updateInput();
            warning.setText(error == null ? "" : owner.getString(error));
            warning.setVisibility(error == null ? GONE : VISIBLE);
            tags.removeAllViews();
            List<Integer> pages = selected.pages();
            LinearLayout line = null;
            int columns = Math.max(1, (getWidth() - getPaddingLeft() - getPaddingRight()) /
                owner.dp(30 + 8 * String.valueOf(selected.total).length()));
            for (int i = 0; i < pages.size(); i++) {
                if (i % columns == 0) {
                    line = new LinearLayout(body.getContext());
                    tags.addView(line, -1, -2);
                }
                int number = pages.get(i);
                Button tag = button(number + " x", () -> {
                    selected.remove(number);
                    refresh(null);
                });
                tag.setContentDescription(owner.getString(R.string.remove_page, number));
                tag.setMinHeight(owner.dp(32));
                line.addView(tag, new LinearLayout.LayoutParams(0, -2, 1));
            }
            submit.setText(owner.getString(R.string.send_count, pages.size()));
            submit.setEnabled(!pages.isEmpty());
            submit.setAlpha(pages.isEmpty() ? .5f : 1f);
        }
    }

    private void prepare(ShelfExport.Format format, List<Integer> pages, Runnable parent) {
        List<Book> books = book == null ? library.booksOn(shelf) : java.util.Collections.singletonList(book);
        if (books.isEmpty()) {
            emptyShelf();
            return;
        }
        page(owner.getString(R.string.panel_share), parent);
        int total = pages != null ? pages.size() : books.size();
        TextView status = text(owner.getString(R.string.progress_share, 0, total), 12);
        body.addView(status, -1, -2);
        cancelExport = ShelfExport.start(owner, book == null ? name() : null, books, format, pages, new ShelfExport.Listener() {
            @Override public void progress(int done, int total) {
                status.setText(owner.getString(R.string.progress_share, done, total));
            }

            @Override public void ready(Intent intent) {
                cancelExport = null;
                parent.run();
                send(intent);
            }

            @Override public void failed() {
                cancelExport = null;
                status.setText(owner.getString(R.string.prepare_error));
            }
        });
    }

    private void send(Intent intent) {
        try {
            owner.startActivity(Intent.createChooser(intent, book == null ? owner.getString(R.string.share_shelf) : owner.getString(R.string.share_one)));
        } catch (android.content.ActivityNotFoundException | SecurityException e) {
            body.addView(text(owner.getString(R.string.share_error), 12), -1, -2);
        }
    }

    private void detail(String key, String value) {
        TextView label = text(key, 11);
        label.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        body.addView(label, -1, -2);
        body.addView(text(TextUtils.isEmpty(value) ? "-" : value, 12), -1, -2);
    }

    private String time(long millis) {
        if (millis <= 0) return owner.getString(R.string.unknown);
        return new SimpleDateFormat(owner.getString(R.string.timestamp), AppLanguage.locale(owner)).format(new Date(millis));
    }

    void info() {
        page(owner.getString(R.string.info));
        if (book == null) {
            detail(owner.getString(R.string.shelf), name());
            detail(owner.getString(R.string.identity), owner.getString(R.string.shelf_number, shelves.ids().indexOf(shelf) + 1));
            detail(owner.getString(R.string.book_count), String.valueOf(library.booksOn(shelf).size()));
            return;
        }
        int words = 0;
        for (Book.Page p : book.pages) for (Book.Paragraph line : p.lines) words += line.words;
        detail(owner.getString(R.string.book), name());
        detail(owner.getString(R.string.identity), owner.getString(R.string.book_number, library.numberOf(book)));
        detail(owner.getString(R.string.shelf), shelves.name(shelves.shelfOf(book)));
        detail(owner.getString(R.string.author), book.author);
        detail(owner.getString(R.string.status), book.status == Book.Status.ACTIVE ? owner.getString(R.string.active) : owner.getString(R.string.completed));
        detail(owner.getString(R.string.pages), String.valueOf(book.pages.size()));
        detail(owner.getString(R.string.words), String.valueOf(words));
        detail(owner.getString(R.string.created), time(book.createdAt));
        detail(owner.getString(R.string.updated), time(book.updatedAt));
        detail(owner.getString(R.string.book_id), book.id);
    }

    private void rename() {
        page(owner.getString(R.string.rename));
        EditText input = new EditText(body.getContext());
        input.setSingleLine();
        input.setImeOptions(EditorInfo.IME_ACTION_DONE | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        input.setTextSize(14);
        input.setTypeface(Typeface.MONOSPACE);
        input.setTextColor(ink);
        input.setBackgroundTintList(ColorStateList.valueOf(ink));
        input.setContentDescription(owner.getString(R.string.new_name));
        input.setText(name());
        body.addView(input, -1, -2);
        TextView error = text("", 12);
        error.setVisibility(GONE);
        body.addView(error, -1, -2);
        Runnable save = () -> {
            String title = input.getText().toString().trim();
            if (title.isEmpty() || title.contains(">") || title.contains("/")) {
                error.setText(owner.getString(R.string.invalid_name));
            } else if (book == null && !shelves.rename(shelf, title)) {
                error.setText(owner.getString(R.string.name_taken));
            } else if (book != null && !library.renameBook(book, title)) {
                error.setText(owner.getString(R.string.save_error));
            } else {
                library.refresh();
                owner.status();
                menu();
                return;
            }
            error.setVisibility(VISIBLE);
        };
        action(owner.getString(R.string.panel_save), save);
        input.setOnEditorActionListener((v, id, event) -> {
            if (event == null || event.getAction() == KeyEvent.ACTION_DOWN) save.run();
            return true;
        });
        owner.keyboard(input);
        input.selectAll();
    }

    private void move() {
        page(owner.getString(R.string.move));
        for (String id : shelves.ids()) {
            wrappedAction(shelves.name(id), () -> {
                shelves.assign(book, id);
                library.refresh();
                owner.note(owner.getString(R.string.assigned, shelves.name(id)));
                menu();
            });
        }
    }

    private void confirmDelete() {
        page(owner.getString(R.string.delete));
        String warning = owner.getString(book == null ? R.string.delete_shelf : R.string.delete_book, name());
        body.addView(text(warning, 12), -1, -2);
        TextView error = text(owner.getString(R.string.panel_delete_error), 12);
        error.setVisibility(GONE);
        body.addView(error, -1, -2);
        action(owner.getString(R.string.panel_delete), () -> {
            boolean active = book != null && book == owner.book;
            if (book == null) {
                shelves.remove(shelf);
                library.refresh();
            } else if (!owner.saves.flush() || !library.deleteBook(book)) {
                error.setVisibility(VISIBLE);
                return;
            }
            close();
            if (active) owner.desk();
        });
        action(owner.getString(R.string.panel_cancel), this::menu);
    }
}
