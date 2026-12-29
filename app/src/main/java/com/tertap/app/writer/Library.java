package com.tertap.app.writer;

import android.app.AlertDialog;
import android.graphics.*;
import androidx.core.graphics.ColorUtils;
import android.view.*;
import android.widget.*;
import java.util.*;
import com.tertap.core.storage.TertapFile;
import com.tertap.app.R;
import static com.tertap.app.writer.Book.*;

final class Library {
    private final WriterActivity owner;
    final LinearLayout desk;
    final ListView recent;
    private final ListView drawer;
    private final List<Book> books;
    private final BookStore store;
    final Shelves shelves;

    Library(WriterActivity owner, BookStore store) {
        this.owner = owner;
        this.store = store;
        shelves = new Shelves(owner);
        List<String> errors = new ArrayList<>();
        List<String> recovered = new ArrayList<>();
        books = store.load(errors, recovered);
        if (!recovered.isEmpty()) owner.note(owner.getString(R.string.recovered, recovered.size()));
        if (!errors.isEmpty()) owner.note(owner.getString(R.string.unreadable, errors.size()));
        drawer = owner.findViewById(R.id.terminal_sessions_list);
        desk = new LinearLayout(owner);
        desk.setOrientation(LinearLayout.VERTICAL);
        int pad = owner.dp(16);
        desk.setPadding(pad, pad, pad, 0);
        desk.addView(label(owner.getString(R.string.library_title), 18));
        TextView create = label(owner.getString(R.string.create_book), 16);
        create.setTextColor(Color.WHITE);
        create.setOnClickListener(v -> metadata(null, false));
        desk.addView(create, -1, -2);
        TextView importBtn = label(owner.getString(R.string.import_book), 14);
        importBtn.setTextColor(0xffcccccc);
        importBtn.setOnClickListener(v -> owner.requestImportDocument());
        desk.addView(importBtn, -1, -2);
        recent = new ListView(owner);
        desk.addView(recent, -1, -1);
        owner.findViewById(R.id.new_shelf_button).setOnClickListener(v -> newShelf());
        owner.findViewById(R.id.new_session_button).setOnClickListener(v -> metadata(null, false));
        refresh();
    }

    Book find(String id) {
        for (Book book : books) if (book.id.equals(id)) return book;
        return null;
    }

    List<Book> all() {
        refresh();
        return Collections.unmodifiableList(books);
    }

    // The last rendered order is authoritative until the drawer is refreshed.
    int numberOf(Book book) { return books.indexOf(book) + 1; }

    boolean hasTitle(String title) {
        String key = WriterActivity.normalize(title);
        for (Book b : books) if (WriterActivity.normalize(b.title).equals(key)) return true;
        return false;
    }

    Book numbered(int n) {
        return n > 0 && n <= books.size() ? books.get(n - 1) : null;
    }

    List<Book> booksOn(String shelfId) {
        List<Book> result = new ArrayList<>();
        for (Book b : books) if (shelfId.equals(shelves.shelfOf(b))) result.add(b);
        return result;
    }

    /** Finds a saved book by title using tr-TR case-insensitive + diacritic-tolerant matching. */
    Book findByTitle(String rawQuery) {
        if (rawQuery == null) return null;
        String qTr = com.tertap.core.text.TurkishTextRules.lower(com.tertap.core.text.TurkishTextRules.nfc(rawQuery.trim()));
        if (qTr.isEmpty()) return null;
        String qFold = WriterActivity.normalize(rawQuery.trim());
        Book prefixMatch = null;
        Book containsMatch = null;
        for (Book b : books) {
            String tTr = com.tertap.core.text.TurkishTextRules.lower(com.tertap.core.text.TurkishTextRules.nfc(b.title));
            String tFold = WriterActivity.normalize(b.title);
            if (tTr.equals(qTr) || tFold.equals(qFold)) return b;
            if (prefixMatch == null && (tTr.startsWith(qTr) || tFold.startsWith(qFold))) prefixMatch = b;
            if (containsMatch == null && (tTr.contains(qTr) || tFold.contains(qFold))) containsMatch = b;
        }
        return prefixMatch != null ? prefixMatch : containsMatch;
    }

    /** Creates and persists a new real `.tertap` book with default author and JUSTIFY alignment. */
    Book createBook(String rawTitle) {
        return createBook(rawTitle, Shelves.OTHER);
    }

    Book createBook(String rawTitle, String shelfId) {
        String name = com.tertap.core.text.TurkishTextRules.nfc(rawTitle.trim());
        if (name.isEmpty()) return null;
        if (!owner.saves.flush()) return null;
        Book created = new Book(name);
        created.author = owner.prefs.getString("defaultAuthor", "");
        if (!owner.saves.save(created)) return null;
        books.add(created);
        if (!Shelves.OTHER.equals(shelfId)) shelves.assign(created, shelfId);
        refresh();
        return created;
    }

    Book addOrReplaceImported(TertapFile file) {
        Book existing = find(file.getDocumentId());
        if (existing != null) return existing;
        Book imported = store.trackImported(file);
        books.add(imported);
        refresh();
        return imported;
    }

    Book latestCompleted() {
        for (Book b : books) if (b.status == Status.COMPLETED) return b;
        return null;
    }

    /** Removes [target] from disk and from the list (no dialog; caller handles the open-book case). */
    boolean deleteBook(Book target) {
        if (target == null || !store.delete(target)) return false;
        shelves.forget(target);
        books.remove(target);
        expanded.remove(target.id);
        refresh();
        return true;
    }

    TextView label(String text, int size) {
        TextView view = new TextView(owner);
        view.setTypeface(Typeface.MONOSPACE);
        view.setTextSize(size);
        view.setTextColor(Color.WHITE);
        view.setText(text);
        int d = owner.dp(12);
        view.setPadding(d, d, d, d);
        view.setMinHeight(owner.dp(46));
        view.setGravity(Gravity.CENTER_VERTICAL);
        return view;
    }

    private final Set<String> expanded = new HashSet<>();

    Book firstGuide() {
        if (owner.prefs.getBoolean("guideSeen", false)) return null;
        if (books.isEmpty()) return guide();
        owner.prefs.edit().putBoolean("guideSeen", true).apply();
        return null;
    }

    Book guide() {
        for (Book book : books) if (owner.getString(R.string.intro_title).equals(book.title)) return book;
        Book book = Guide.create(owner);
        if (!owner.saves.save(book)) return null;
        books.add(book);
        owner.prefs.edit().putBoolean("guideSeen", true).apply();
        refresh();
        return book;
    }

    private static final class Entry {
        final Book book;
        final String label;
        final int page, row;
        String shelfId;
        int chapters, number;
        Entry(Book book, String label, int page, int row) {
            this.book = book;
            this.label = label;
            this.page = page;
            this.row = row;
        }
    }

    void refresh() {
        Collections.sort(books, (a,b) -> Long.compare(b.updatedAt, a.updatedAt));
        List<Entry> titles = new ArrayList<>(), tree = new ArrayList<>();
        List<Entry> visibleBooks = new ArrayList<>();
        for (Book b : books) {
            Entry title = new Entry(b, "[" + (titles.size() + 1) + "] " +
                (b.status == Status.COMPLETED ? "[x] " : "") + b.title, -1, 0);
            titles.add(title);
            if (!shelves.shelfOf(b).equals(shelves.open)) continue;
            title = new Entry(b, (b.status == Status.COMPLETED ? "[x] " : "") + b.title, -1, 0);
            title.number = titles.size();
            visibleBooks.add(title);
            boolean show = expanded.contains(b.id);
            for (int i = 0; i < b.pages.size(); i++) {
                List<Paragraph> lines = b.pages.get(i).lines;
                for (int j = 0; j < lines.size(); j++) {
                    Paragraph p = lines.get(j);
                    if (p.type != Type.H1) continue;
                    title.chapters++;
                    if (show) visibleBooks.add(new Entry(b, owner.getString(R.string.drawer_chapter, p.text, i + 1), i, j));
                }
            }
        }
        int shelfNumber = 0;
        for (String id : shelves.ids()) {
            boolean open = id.equals(shelves.open);
            Entry header = new Entry(null, (open ? "v " : "- ") + shelves.name(id), -1, 0);
            header.shelfId = id;
            header.number = ++shelfNumber;
            tree.add(header);
            if (open) tree.addAll(visibleBooks);
        }
        populate(drawer, tree);
        populate(recent, titles);
    }

    private void populate(ListView list, List<Entry> data) {
        if (data.isEmpty()) data.add(new Entry(null, owner.getString(R.string.first_book), -1, 0));
        int first = list.getFirstVisiblePosition();
        int top = list.getChildCount() == 0 ? 0 : list.getChildAt(0).getTop();
        list.setAdapter(new ArrayAdapter<Entry>(owner, R.layout.item_terminal_sessions_list, data) {
            @Override public int getViewTypeCount() { return 2; }
            @Override public int getItemViewType(int position) {
                return data.get(position).shelfId == null ? 0 : 1;
            }

            @Override public View getView(int i, View recycled, ViewGroup parent) {
                Entry entry = data.get(i);
                boolean chapter = entry.page >= 0;
                LinearLayout row = recycled instanceof LinearLayout ? (LinearLayout) recycled : newRow(entry.shelfId != null, list == drawer);
                TextView text = row.findViewById(R.id.session_title);
                int ink = list == drawer ? owner.colors.label(Color.WHITE) : owner.colors.deskInk();
                text.setTextColor(ink);
                text.setText(entry.label);
                if (list == drawer) {
                    LinearLayout column = (LinearLayout) row.getChildAt(0);
                    TextView tag = (TextView) column.getChildAt(1);
                    tag.setVisibility(chapter ? View.GONE : View.VISIBLE);
                    if (!chapter) {
                        tag.setTextColor(ColorUtils.setAlphaComponent(ink, 155));
                        tag.setText(entry.shelfId != null
                            ? owner.getString(R.string.shelf_number, entry.number)
                            : owner.getResources().getQuantityString(R.plurals.book_pages,
                                entry.book.pages.size(), entry.number, entry.book.pages.size()));
                    }
                }
                text.setTypeface(Typeface.MONOSPACE, chapter ? Typeface.NORMAL : Typeface.BOLD);
                text.setTextSize(chapter ? 12 : 14);
                text.setEllipsize(chapter ? android.text.TextUtils.TruncateAt.MIDDLE : android.text.TextUtils.TruncateAt.END);
                text.setMaxLines(chapter ? 1 : 2);
                text.getLayoutParams().height = chapter ? owner.dp(38) : (int) text.getTag();
                row.setBackgroundColor(!chapter && entry.book != null && entry.book == owner.book ?
                    owner.colors.accent(0xff262626) : Color.TRANSPARENT);
                if (entry.shelfId != null) {
                    ImageButton add = (ImageButton) row.getChildAt(1);
                    add.setColorFilter(ink);
                    add.setVisibility(entry.shelfId.equals(shelves.open) ? View.VISIBLE : View.GONE);
                    add.setOnClickListener(v -> metadata(null, false, entry.shelfId));
                    return row;
                }
                TextView toggle = (TextView) row.getChildAt(1);
                toggle.setTextColor(ink);
                boolean chapters = list == drawer && entry.chapters > 0;
                toggle.setVisibility(chapters ? View.VISIBLE : View.GONE);
                if (chapters) {
                    boolean open = expanded.contains(entry.book.id);
                    toggle.setText((open ? "v " : "- ") + entry.chapters);
                    toggle.setContentDescription(owner.getString(open ? R.string.collapse_chapters : R.string.show_chapters, entry.chapters));
                    toggle.setOnClickListener(v -> {
                        if (open) expanded.remove(entry.book.id);
                        else expanded.add(entry.book.id);
                        refresh();
                    });
                }
                return row;
            }
        });
        list.setSelectionFromTop(Math.min(first, data.size() - 1), top);
        list.setOnItemClickListener((parent, view, i, id) -> {
            if (list == drawer) owner.drawerPanel.close();
            Entry e = data.get(i);
            if (e.shelfId != null) {
                shelves.open = e.shelfId.equals(shelves.open) ? null : e.shelfId;
                int position = shelves.ids().indexOf(e.shelfId);
                refresh();
                drawer.setSelection(position);
            } else if (e.book != null) owner.open(e.book, e.page, e.row, false);
        });
        list.setOnItemLongClickListener((parent, view, i, id) -> {
            Entry entry = data.get(i);
            if (list == drawer) {
                // ListView supplies the platform long-press haptic on a handled event.
                if (entry.page >= 0) return true;
                owner.drawerPanel.show(entry.book, entry.shelfId);
                return true;
            }
            Book book = entry.book;
            if (book == null) return false;
            boolean done = book.status == Status.COMPLETED;
            String[] options = {owner.getString(R.string.edit_author), done ? owner.getString(R.string.resume) : owner.getString(R.string.finish),
                owner.getString(R.string.share_document), owner.getString(R.string.export_document), owner.getString(R.string.delete)};
            owner.dialog(book.title).setAdapter(new ArrayAdapter<String>(owner, android.R.layout.simple_list_item_1, options) {
                @Override public View getView(int index, View old, ViewGroup parent) {
                    return label(options[index], 14);
                }
            }, (d, choice) -> {
                if (choice == 0) metadata(book, false);
                else if (choice == 1) {
                    if (done) owner.resume(book);
                    else metadata(book, true);
                } else if (choice == 2) {
                    owner.shareTertap(book);
                } else if (choice == 3) {
                    owner.requestExportDocument(book);
                } else owner.confirm(owner.getString(R.string.confirm_title, book.title), () -> {
                    if (!owner.saves.flush()) return;
                    if (!deleteBook(book)) { owner.note(owner.getString(R.string.delete_failed)); return; }
                    if (owner.book == book) owner.desk();
                });
            }).show();
            return true;
        });
    }

    private LinearLayout newRow(boolean shelf, boolean inDrawer) {
        LinearLayout row = new LinearLayout(owner);
        row.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        TextView title = (TextView) owner.getLayoutInflater().inflate(R.layout.item_terminal_sessions_list, row, false);
        title.setTag(title.getLayoutParams().height);
        title.setBackground(null);
        title.setTextColor(Color.WHITE);
        if (inDrawer) {
            LinearLayout column = new LinearLayout(owner);
            column.setOrientation(LinearLayout.VERTICAL);
            column.addView(title);
            TextView tag = new TextView(owner);
            tag.setTypeface(Typeface.MONOSPACE);
            tag.setTextSize(10);
            tag.setPadding(owner.dp(6), 0, 0, owner.dp(4));
            column.addView(tag, -1, -2);
            row.addView(column, new LinearLayout.LayoutParams(0, -2, 1f));
        } else {
            row.addView(title, new LinearLayout.LayoutParams(0, title.getLayoutParams().height, 1f));
        }
        if (shelf) {
            ImageButton add = new ImageButton(owner);
            add.setBackground(null);
            add.setPadding(0, 0, 0, 0);
            add.setScaleType(ImageView.ScaleType.CENTER);
            add.setImageResource(R.drawable.ic_new_book);
            add.setContentDescription(owner.getString(R.string.action_new_shelf_book));
            LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(owner.dp(48), owner.dp(48));
            size.gravity = Gravity.CENTER_VERTICAL;
            row.addView(add, size);
            return row;
        }
        TextView toggle = label("", 14);
        toggle.setFocusable(false);
        toggle.setGravity(Gravity.CENTER);
        toggle.setMinWidth(owner.dp(52));
        row.addView(toggle, -2, -1);
        return row;
    }

    private void newShelf() {
        owner.drawerPanel.close();
        LinearLayout form = owner.form();
        EditText name = owner.field(form, owner.getString(R.string.shelf_name), "");
        AlertDialog dialog = owner.dialog(owner.getString(R.string.action_new_shelf))
            .setView(owner.scroll(form)).setPositiveButton(owner.getString(R.string.save), null)
            .setNegativeButton(owner.getString(R.string.cancel), null).create();
        dialog.show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            if (!owner.command("raf yeni " + name.getText().toString().trim())) {
                name.setError(owner.lastFeedback());
                return;
            }
            dialog.dismiss();
            drawer.setSelection(shelves.ids().indexOf(shelves.open));
        });
        name.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_DONE);
        name.setOnEditorActionListener((v, action, event) -> {
            if (event == null || event.getAction() == KeyEvent.ACTION_DOWN)
                dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
            return true;
        });
        owner.keyboard(name);
    }

    void metadata(Book book, boolean finish) {
        metadata(book, finish, Shelves.OTHER);
    }

    private void metadata(Book book, boolean finish, String shelfId) {
        owner.drawer.closeDrawers();
        boolean create = book == null;
        LinearLayout form = owner.form();
        EditText title = owner.field(form, owner.getString(R.string.book_title), create ? "" : book.title);
        EditText author = owner.field(form, owner.getString(R.string.author_name), create ?
            owner.prefs.getString("defaultAuthor", "") : book.author);
        title.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_NEXT);
        author.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_DONE);
        AlertDialog dialog = owner.dialog(create ? owner.getString(R.string.new_book) : finish ? owner.getString(R.string.finish_details) : owner.getString(R.string.edit_details))
            .setView(owner.scroll(form)).setPositiveButton(finish ? owner.getString(R.string.finish) : owner.getString(R.string.save), null)
            .setNegativeButton(owner.getString(R.string.cancel), null).create();
        dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE |
            WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        dialog.show();
        title.requestFocus();
        title.selectAll();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String name = title.getText().toString().trim();
            if (name.isEmpty()) { title.setError(owner.getString(R.string.title_required)); return; }
            if (!owner.saves.flush()) return;
            Book target = create ? new Book(name) : book;
            if (!update(target, name, author.getText().toString().trim(), finish)) return;
            dialog.dismiss();
            if (create) {
                books.add(target);
                if (!Shelves.OTHER.equals(shelfId)) shelves.assign(target, shelfId);
                owner.open(target, -1, 0, true);
            } else if (finish && owner.book == target) owner.desk();
            refresh();
        });
        author.setOnEditorActionListener((v, action, event) -> {
            if (event == null || event.getAction() == KeyEvent.ACTION_DOWN)
                dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
            return true;
        });
    }

    boolean renameBook(Book book, String title) {
        String previous = book.title;
        book.title = title;
        if (owner.saves.save(book)) return true;
        book.title = previous;
        owner.status();
        return false;
    }

    boolean update(Book book, String title, String author, boolean finish) {
        String oldTitle = book.title, oldAuthor = book.author;
        Status oldStatus = book.status;
        book.title = title;
        book.author = author;
        if (finish) book.status = Status.COMPLETED;
        if (!owner.saves.save(book)) {
            book.title = oldTitle;
            book.author = oldAuthor;
            book.status = oldStatus;
            owner.status();
            return false;
        }
        owner.prefs.edit().putString("defaultAuthor", author).apply();
        return true;
    }
}
