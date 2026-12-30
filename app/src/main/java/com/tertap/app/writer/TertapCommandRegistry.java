package com.tertap.app.writer;

import android.content.Context;
import android.content.res.Resources;
import com.tertap.app.R;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Command parsing is locale-independent. Each UI gets its own localized directory. */
final class TertapCommandRegistry {
    /** `~/rehber` categories in display order. */
    enum Category {
        KITAPLAR(R.string.category_kitaplar),
        SAYFA_BOLUM(R.string.category_sayfa_bolum),
        GORUNUM(R.string.category_gorunum),
        DOSYA_OTURUM(R.string.category_dosya_oturum),
        PAYLASIM(R.string.category_paylasim),
        KISAYOLLAR(R.string.category_kisayollar);

        final int label;
        Category(int label) { this.label = label; }
    }

    /** One line of the `~/rehber` directory (also a suggestion-strip candidate). */
    static final class Entry {
        final Category category;
        final String display;
        final String description;
        /** Text placed into `Komut~$`; a trailing space means "takes a parameter". */
        final String fill;
        final boolean suggestable;

        Entry(Category category, String[] row, boolean suggestable) {
            this.category = category;
            this.display = row[0];
            this.description = row[1];
            this.fill = row[2];
            this.suggestable = suggestable;
        }

        boolean parameterized() { return fill.endsWith(" "); }
    }

    /** Result of [parse]: canonical folded head (aliases resolved) and the raw argument text. */
    static final class Parsed {
        final String typed;
        final String head;
        final String arg;
        /** Null for unscoped commands, otherwise the source or destination shelf name. */
        final String shelf;

        Parsed(String typed, String head, String arg) {
            this(typed, head, arg, null);
        }

        Parsed(String typed, String head, String arg, String shelf) {
            this.shelf = shelf;
            this.typed = typed;
            this.head = head;
            this.arg = arg;
        }
    }

    // --------------------------------------------------------------- normalization

    /** Locale-independent Turkish lower-casing; always length-preserving (safe for index math). */
    static String lowerTr(String text) {
        StringBuilder sb = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == 'I') sb.append('ı');
            else if (c == 'İ') sb.append('i');
            else sb.append(Character.toLowerCase(c));
        }
        return sb.toString();
    }

    /** Length-preserving ASCII fold of an already lower-cased string (ı→i, ö→o, ü→u, ç→c, ş→s, ğ→g…). */
    static String foldChars(String lower) {
        StringBuilder sb = new StringBuilder(lower.length());
        for (int i = 0; i < lower.length(); i++) {
            char c = lower.charAt(i);
            switch (c) {
                case 'ı': case 'î': sb.append('i'); break;
                case 'ö': sb.append('o'); break;
                case 'ü': case 'û': sb.append('u'); break;
                case 'ç': sb.append('c'); break;
                case 'ş': sb.append('s'); break;
                case 'ğ': sb.append('g'); break;
                case 'â': sb.append('a'); break;
                default: sb.append(c);
            }
        }
        return sb.toString();
    }

    /** NFC + Turkish lower + ASCII fold: `Bölüm`, `BOLUM`, `bölüm` → `bolum`; `IŞIK`/`ışık`/`isik` → `isik`. */
    static String fold(String text) {
        if (text == null) return "";
        return foldChars(lowerTr(Normalizer.normalize(text, Normalizer.Form.NFC)));
    }

    // --------------------------------------------------------------- command table

    private static final Map<String, String> ALIASES = new HashMap<>();
    private static final Set<String> HEADS = new HashSet<>(Arrays.asList(
        "a5", "dil", "renkler", "lisans", "rehber", "yardim", "kilavuz", "yeni", "ac", "kitaplar", "sil", "boyut", "punto", "yazi", "yazitipi", "font",
        "tireleme", "esneklik", "noktalama", "ice", "disa", "kaydet", "kapat", "duraklat", "bitir", "devam", "git",
        "sayfa", "sonraki", "onceki", "bolum", "bul", "degistir", "hizala", "isim", "ad", "yazar",
        "raf paylas", "kitap paylas", "sayfa paylas",
        "gonder", "paylas", "bilgi", "istatistik", "raflar", "raf", "kelime", "odak", "tasi"));
    private static final Map<String, Integer> USAGE = new HashMap<>();

    static {
        ALIASES.put("k", "kaydet");
        ALIASES.put("s", "sayfa");
        ALIASES.put("b", "bolum");
        ALIASES.put("?", "rehber");

        ALIASES.put("sv", "kaydet");
        ALIASES.put("p", "sayfa");
        ALIASES.put("c", "bolum");
        ALIASES.put("books", "kitaplar");
        ALIASES.put("shelves", "raflar");
        ALIASES.put("new", "yeni");
        ALIASES.put("open", "ac");
        ALIASES.put("delete", "sil");
        ALIASES.put("rename", "isim");
        ALIASES.put("title", "ad");
        ALIASES.put("author", "yazar");
        ALIASES.put("shelf", "raf");
        ALIASES.put("move", "tasi");
        ALIASES.put("page", "sayfa");
        ALIASES.put("next", "sonraki");
        ALIASES.put("prev", "onceki");
        ALIASES.put("previous", "onceki");
        ALIASES.put("chapter", "bolum");
        ALIASES.put("find", "bul");
        ALIASES.put("replace", "degistir");
        ALIASES.put("colors", "renkler");
        ALIASES.put("size", "boyut");
        ALIASES.put("pt", "punto");
        ALIASES.put("align", "hizala");
        ALIASES.put("hyphen", "tireleme");
        ALIASES.put("hyphenation", "tireleme");
        ALIASES.put("flex", "esneklik");
        ALIASES.put("punctuation", "noktalama");
        ALIASES.put("punct", "noktalama");
        ALIASES.put("language", "dil");
        ALIASES.put("lang", "dil");
        ALIASES.put("words", "kelime");
        ALIASES.put("focus", "odak");
        ALIASES.put("save", "kaydet");
        ALIASES.put("send", "gonder");
        ALIASES.put("share", "paylas");
        ALIASES.put("import", "ice");
        ALIASES.put("export", "disa");
        ALIASES.put("guide", "kilavuz");
        ALIASES.put("manual", "kilavuz");
        ALIASES.put("pause", "duraklat");
        ALIASES.put("close", "kapat");
        ALIASES.put("finish", "bitir");
        ALIASES.put("resume", "devam");
        ALIASES.put("license", "lisans");
        ALIASES.put("licenses", "lisans");
        ALIASES.put("help", "rehber");
        ALIASES.put("commands", "yardim");
        ALIASES.put("info", "bilgi");
        ALIASES.put("stats", "istatistik");
        ALIASES.put("go", "git");

        USAGE.put("kelime", R.string.usage_kelime);
        USAGE.put("odak", R.string.usage_odak);
        USAGE.put("tasi", R.string.usage_tasi);
        USAGE.put("raf paylas", R.string.usage_raf_paylas);
        USAGE.put("kitap paylas", R.string.usage_kitap_paylas);
        USAGE.put("sayfa paylas", R.string.usage_sayfa_paylas);
        USAGE.put("raf", R.string.usage_raf);
        USAGE.put("yeni", R.string.usage_yeni);
        USAGE.put("ac", R.string.usage_ac);
        USAGE.put("sil", R.string.usage_sil);
        USAGE.put("boyut", R.string.usage_boyut);
        USAGE.put("punto", R.string.usage_boyut);
        USAGE.put("yazi", R.string.usage_yazi);
        USAGE.put("font", R.string.usage_yazi);
        USAGE.put("tireleme", R.string.usage_tireleme);
        USAGE.put("esneklik", R.string.usage_esneklik);
        USAGE.put("noktalama", R.string.usage_noktalama);
        USAGE.put("ice", R.string.usage_ice);
        USAGE.put("disa", R.string.usage_disa);
        USAGE.put("git", R.string.usage_git);
        USAGE.put("sayfa", R.string.usage_sayfa);
        USAGE.put("bolum", R.string.usage_bolum);
        USAGE.put("bul", R.string.usage_bul);
        USAGE.put("degistir", R.string.usage_degistir);
        USAGE.put("hizala", R.string.usage_hizala);
        USAGE.put("isim", R.string.usage_isim);
        USAGE.put("ad", R.string.usage_isim);
        USAGE.put("yazar", R.string.usage_yazar);
        USAGE.put("gonder", R.string.usage_gonder);
        USAGE.put("paylas", R.string.usage_gonder);
    }

    static boolean isKnownHead(String head) { return HEADS.contains(head); }

    static String usageMessage(Context context, String head) {
        Integer id = USAGE.get(head);
        return context.getString(id == null ? R.string.usage_help : id);
    }

    // Only call for known keyword slots. Never translate a title, search query or replacement.
    static String keyword(String token) {
        String key = fold(token);
        switch (key) {
            case "new": return "yeni";
            case "delete": return "sil";
            case "confirm": return "onayla";
            case "shelf": return "raf";
            case "book": return "kitap";
            case "plain": return "sade";
            case "default": return "varsayilan";
            case "text": return "metin";
            case "on": return "ac";
            case "off": return "kapat";
            case "justify": return "yasli";
            case "left": return "sol";
            case "center": return "orta";
            case "right": return "sag";
            default: return key;
        }
    }

    /** Splits a (quote-stripped) command line into head + argument, resolving exact-token aliases. */
    static Parsed parse(String clean) {
        String line = clean.trim();
        String normalized = fold(line).replaceAll("\\s+", " ");
        if (normalized.equals("yazi tipi") || normalized.equals("yazi tipleri") ||
                normalized.equals("font") || normalized.equals("yazitipi"))
            return new Parsed(line, "yazitipi", "");
        if (line.startsWith("/")) return new Parsed("/", "bul", line.substring(1).trim());
        String[] parts = line.split("\\s+|(?=>)", 2);
        String typed = parts[0];
        String head = fold(typed);
        String alias = ALIASES.get(head);
        if (alias != null) head = alias;
        String arg = parts.length == 2 ? parts[1].trim() : "";
        if (head.equals("paylas")) {
            String[] words = arg.split("\\s+", 3);
            String kind = fold(words[0]);
            if (kind.equals("all") && words.length >= 2 && fold(words[1]).equals("shelf"))
                return new Parsed(typed, "raf paylas", words.length == 3 ? words[2] : "");
            if (kind.equals("shelf") || kind.equals("book") || kind.equals("page") || kind.equals("pages")) {
                String target = kind.equals("shelf") ? "raf" : kind.equals("book") ? "kitap" : "sayfa";
                return new Parsed(typed, target + " paylas", arg.substring(words[0].length()).trim());
            }
        }
        if (head.equals("tum")) {
            String[] words = arg.split("\\s+", 3);
            if (words.length >= 2 && fold(words[0]).equals("raf") && fold(words[1]).equals("paylas"))
                return new Parsed(typed, "raf paylas", words.length == 3 ? words[2] : "");
        } else if (head.equals("raf") || head.equals("kitap") || head.equals("sayfa")) {
            String[] words = arg.split("\\s+", 2);
            if (fold(words[0]).equals("paylas") || fold(words[0]).equals("share"))
                return new Parsed(typed, head + " paylas", words.length == 2 ? words[1] : "");
        }
        Parsed plain = new Parsed(typed, head, arg);
        if (line.indexOf('>') < 0) return plain;

        // Only path commands consume '>'. In particular, keep both sides of değiştir intact.
        boolean move = head.equals("tasi");
        boolean explicit = move || head.equals("ac") || head.equals("yeni") || head.equals("sil");
        if (head.equals("raf")) {
            String op = keyword(arg.split("\\s+", 2)[0]);
            if (op.equals("yeni") || op.equals("sil")) return plain;
        } else if (!explicit && isKnownHead(head)) {
            return plain;
        }
        String path = explicit ? arg : line;
        int separator = path.indexOf('>');
        String left = path.substring(0, separator).trim();
        String right = path.substring(separator + 1).trim();
        if (move) return new Parsed(typed, head, left, right);
        if (!explicit) head = "ac";
        if (head.equals("ac") && right.isEmpty()) head = "kitaplar";
        return new Parsed(typed, head, right, left);
    }

    static final class ShareArgs {
        final String reference, format;

        ShareArgs(String head, String arg) {
            boolean pages = head.equals("sayfa paylas");
            boolean shelf = head.equals("raf paylas");
            String value = arg.trim().replaceAll("\\s+", " ");
            int last = value.lastIndexOf(' ') + 1;
            String suffix = keyword(value.substring(last));
            if (Arrays.asList("png", "pdf", "txt", "docx", "tertap", "metin").contains(suffix)) {
                if ((!shelf && suffix.equals("metin")) || (pages && suffix.equals("tertap")))
                    throw new IllegalArgumentException();
                format = suffix;
                reference = value.substring(0, last).trim();
            } else {
                format = pages ? "pdf" : "tertap";
                reference = value;
            }
            if ((pages || shelf) && reference.isEmpty()) throw new IllegalArgumentException();
        }
    }

    // --------------------------------------------------------------- directory

    private final List<Entry> entries;
    private final List<String> tips;

    TertapCommandRegistry(Context context) {
        Resources resources = context.getResources();
        tips = Collections.unmodifiableList(Arrays.asList(context.getString(R.string.tip_swipe),
            context.getString(R.string.tip_pinch), context.getString(R.string.tip_commands)));
        List<Entry> list = new ArrayList<>();
        list.add(new Entry(Category.KITAPLAR, resources.getStringArray(R.array.cmd_books), true));
        list.add(new Entry(Category.KITAPLAR, resources.getStringArray(R.array.cmd_shelves), true));
        list.add(new Entry(Category.KITAPLAR, resources.getStringArray(R.array.cmd_new), true));
        list.add(new Entry(Category.KITAPLAR, resources.getStringArray(R.array.cmd_open), true));
        list.add(new Entry(Category.KITAPLAR, resources.getStringArray(R.array.cmd_delete), true));
        list.add(new Entry(Category.KITAPLAR, resources.getStringArray(R.array.cmd_rename), true));
        list.add(new Entry(Category.KITAPLAR, resources.getStringArray(R.array.cmd_author), true));
        list.add(new Entry(Category.KITAPLAR, resources.getStringArray(R.array.cmd_shelf_new), true));
        list.add(new Entry(Category.KITAPLAR, resources.getStringArray(R.array.cmd_shelf_delete), true));
        list.add(new Entry(Category.KITAPLAR, resources.getStringArray(R.array.cmd_shelf_list), false));
        list.add(new Entry(Category.KITAPLAR, resources.getStringArray(R.array.cmd_open_shelf), false));
        list.add(new Entry(Category.KITAPLAR, resources.getStringArray(R.array.cmd_open_shelf_book), false));
        list.add(new Entry(Category.KITAPLAR, resources.getStringArray(R.array.cmd_shelf_book), false));
        list.add(new Entry(Category.KITAPLAR, resources.getStringArray(R.array.cmd_new_on_shelf), false));
        list.add(new Entry(Category.KITAPLAR, resources.getStringArray(R.array.cmd_delete_on_shelf), false));
        list.add(new Entry(Category.KITAPLAR, resources.getStringArray(R.array.cmd_move_to), false));
        list.add(new Entry(Category.KITAPLAR, resources.getStringArray(R.array.cmd_move_current), true));
        list.add(new Entry(Category.KITAPLAR, resources.getStringArray(R.array.cmd_move), true));
        list.add(new Entry(Category.KITAPLAR, resources.getStringArray(R.array.cmd_move_named), false));
        list.add(new Entry(Category.SAYFA_BOLUM, resources.getStringArray(R.array.cmd_move_page), true));
        list.add(new Entry(Category.SAYFA_BOLUM, resources.getStringArray(R.array.cmd_move_between), false));
        list.add(new Entry(Category.SAYFA_BOLUM, resources.getStringArray(R.array.cmd_page_list), true));
        list.add(new Entry(Category.SAYFA_BOLUM, resources.getStringArray(R.array.cmd_page), true));
        list.add(new Entry(Category.SAYFA_BOLUM, resources.getStringArray(R.array.cmd_page_new), true));
        list.add(new Entry(Category.SAYFA_BOLUM, resources.getStringArray(R.array.cmd_page_delete), true));
        list.add(new Entry(Category.SAYFA_BOLUM, resources.getStringArray(R.array.cmd_next), true));
        list.add(new Entry(Category.SAYFA_BOLUM, resources.getStringArray(R.array.cmd_prev), true));
        list.add(new Entry(Category.SAYFA_BOLUM, resources.getStringArray(R.array.cmd_chapters), true));
        list.add(new Entry(Category.SAYFA_BOLUM, resources.getStringArray(R.array.cmd_chapter), true));
        list.add(new Entry(Category.SAYFA_BOLUM, resources.getStringArray(R.array.cmd_chapter_new), true));
        list.add(new Entry(Category.SAYFA_BOLUM, resources.getStringArray(R.array.cmd_quick_find), false));
        list.add(new Entry(Category.SAYFA_BOLUM, resources.getStringArray(R.array.cmd_find), true));
        list.add(new Entry(Category.SAYFA_BOLUM, resources.getStringArray(R.array.cmd_replace), true));
        list.add(new Entry(Category.GORUNUM, resources.getStringArray(R.array.cmd_colors), true));
        list.add(new Entry(Category.GORUNUM, resources.getStringArray(R.array.cmd_font), true));
        list.add(new Entry(Category.GORUNUM, resources.getStringArray(R.array.cmd_font_book), true));
        list.add(new Entry(Category.GORUNUM, resources.getStringArray(R.array.cmd_font_plain), true));
        list.add(new Entry(Category.GORUNUM, resources.getStringArray(R.array.cmd_size), true));
        list.add(new Entry(Category.GORUNUM, resources.getStringArray(R.array.cmd_align), true));
        list.add(new Entry(Category.GORUNUM, resources.getStringArray(R.array.cmd_hyphen), true));
        list.add(new Entry(Category.GORUNUM, resources.getStringArray(R.array.cmd_flex), true));
        list.add(new Entry(Category.GORUNUM, resources.getStringArray(R.array.cmd_punctuation), true));
        list.add(new Entry(Category.GORUNUM, resources.getStringArray(R.array.cmd_language), true));
        list.add(new Entry(Category.GORUNUM, resources.getStringArray(R.array.cmd_a5), true));
        list.add(new Entry(Category.DOSYA_OTURUM, resources.getStringArray(R.array.cmd_words), true));
        list.add(new Entry(Category.DOSYA_OTURUM, resources.getStringArray(R.array.cmd_focus), true));
        list.add(new Entry(Category.DOSYA_OTURUM, resources.getStringArray(R.array.cmd_save), true));
        list.add(new Entry(Category.DOSYA_OTURUM, resources.getStringArray(R.array.cmd_send_tertap), true));
        list.add(new Entry(Category.DOSYA_OTURUM, resources.getStringArray(R.array.cmd_send_txt), true));
        list.add(new Entry(Category.DOSYA_OTURUM, resources.getStringArray(R.array.cmd_send_pdf), true));
        list.add(new Entry(Category.DOSYA_OTURUM, resources.getStringArray(R.array.cmd_send_docx), true));
        list.add(new Entry(Category.DOSYA_OTURUM, resources.getStringArray(R.array.cmd_send_png), true));
        list.add(new Entry(Category.DOSYA_OTURUM, resources.getStringArray(R.array.cmd_import), true));
        list.add(new Entry(Category.DOSYA_OTURUM, resources.getStringArray(R.array.cmd_export), true));
        list.add(new Entry(Category.DOSYA_OTURUM, resources.getStringArray(R.array.cmd_export_pdf), true));
        list.add(new Entry(Category.DOSYA_OTURUM, resources.getStringArray(R.array.cmd_export_docx), true));
        list.add(new Entry(Category.DOSYA_OTURUM, resources.getStringArray(R.array.cmd_export_png), true));
        list.add(new Entry(Category.DOSYA_OTURUM, resources.getStringArray(R.array.cmd_guide), true));
        list.add(new Entry(Category.DOSYA_OTURUM, resources.getStringArray(R.array.cmd_pause), true));
        list.add(new Entry(Category.DOSYA_OTURUM, resources.getStringArray(R.array.cmd_finish), true));
        list.add(new Entry(Category.DOSYA_OTURUM, resources.getStringArray(R.array.cmd_resume), true));
        list.add(new Entry(Category.DOSYA_OTURUM, resources.getStringArray(R.array.cmd_license), true));
        list.add(new Entry(Category.DOSYA_OTURUM, resources.getStringArray(R.array.cmd_help), true));
        list.add(new Entry(Category.PAYLASIM, resources.getStringArray(R.array.cmd_share_shelf), true));
        list.add(new Entry(Category.PAYLASIM, resources.getStringArray(R.array.cmd_share_all), true));
        list.add(new Entry(Category.PAYLASIM, resources.getStringArray(R.array.cmd_share_book), true));
        list.add(new Entry(Category.PAYLASIM, resources.getStringArray(R.array.cmd_share_pages), true));
        list.add(new Entry(Category.PAYLASIM, resources.getStringArray(R.array.cmd_info), true));
        list.add(new Entry(Category.PAYLASIM, resources.getStringArray(R.array.cmd_move_pair), true));
        list.add(new Entry(Category.KISAYOLLAR, resources.getStringArray(R.array.cmd_sv), false));
        list.add(new Entry(Category.KISAYOLLAR, resources.getStringArray(R.array.cmd_p), false));
        list.add(new Entry(Category.KISAYOLLAR, resources.getStringArray(R.array.cmd_c), false));
        list.add(new Entry(Category.KISAYOLLAR, resources.getStringArray(R.array.cmd_help_shortcut), false));
        entries = Collections.unmodifiableList(list);
    }

    List<Entry> entries() { return entries; }
    List<String> tips() { return tips; }
    static List<Category> categories() { return Arrays.asList(Category.values()); }

    List<Entry> entriesOf(Category category) {
        List<Entry> out = new ArrayList<>();
        for (Entry e : entries) if (e.category == category) out.add(e);
        return out;
    }

    /** True when [filter] (already typed in the rehber filter row) matches [entry] (TR/ASCII-folded substring). */
    static boolean matchesFilter(Entry entry, String filter) {
        String q = fold(filter).trim();
        if (q.isEmpty()) return true;
        return fold(entry.display + " " + entry.description).contains(q);
    }

    // --------------------------------------------------------------- suggestions

    /**
     * Live suggestions for the text typed so far: folded prefix matches first, then substring
     * matches, at most [max]; entries that already equal the typed text are skipped.
     */
    List<Entry> suggest(String input, int max) {
        List<Entry> out = new ArrayList<>();
        if (input == null) return out;
        String q = fold(input).replaceAll("\\s+", " ");
        int lead = 0;
        while (lead < q.length() && q.charAt(lead) == ' ') lead++;
        q = q.substring(lead);
        if (q.isEmpty()) return out;
        Set<String> seen = new LinkedHashSet<>();
        for (int pass = 0; pass < 2 && out.size() < max; pass++) {
            for (Entry e : entries) {
                if (!e.suggestable || out.size() >= max) continue;
                String key = fold(e.display);
                boolean hit = pass == 0 ? key.startsWith(q) : (!key.startsWith(q) && key.contains(q));
                if (!hit || fold(e.fill).equals(q) || !seen.add(e.display)) continue;
                out.add(e);
            }
        }
        return out;
    }
}
