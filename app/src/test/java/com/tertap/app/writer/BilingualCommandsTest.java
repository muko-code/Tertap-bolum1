package com.tertap.app.writer;

import org.junit.Test;
import static org.junit.Assert.*;

public class BilingualCommandsTest {
    @Test public void englishCommandsResolveToExistingActions() {
        String[][] groups = {
            {"kitaplar", "books"}, {"raflar", "shelves"}, {"yeni", "new"}, {"ac", "open"},
            {"sil", "delete"}, {"isim", "rename"}, {"ad", "title"}, {"yazar", "author"},
            {"raf", "shelf"}, {"tasi", "move"}, {"sayfa", "page", "p", "s"},
            {"sonraki", "next"}, {"onceki", "prev", "previous"}, {"bolum", "chapter", "c", "b"},
            {"bul", "find"}, {"degistir", "replace"}, {"renkler", "colors"},
            {"yazitipi", "font", "yazı tipi"}, {"boyut", "size"}, {"punto", "pt"},
            {"hizala", "align"}, {"tireleme", "hyphen", "hyphenation"}, {"esneklik", "flex"},
            {"noktalama", "punctuation", "punct"}, {"dil", "lang", "language"},
            {"kelime", "words"}, {"odak", "focus"}, {"kaydet", "save", "sv", "k"},
            {"gonder", "send"}, {"paylas", "share"}, {"ice", "import"}, {"disa", "export"},
            {"kilavuz", "guide", "manual"}, {"duraklat", "pause"}, {"kapat", "close"},
            {"bitir", "finish"}, {"devam", "resume"}, {"lisans", "licenses", "license"},
            {"rehber", "help", "?"}, {"yardim", "commands"}, {"bilgi", "info"},
            {"istatistik", "stats"}, {"git", "go"}
        };
        for (String[] group : groups) {
            assertTrue(group[0], TertapCommandRegistry.isKnownHead(group[0]));
            for (int i = 1; i < group.length; i++) {
                String line = group[i].toUpperCase(java.util.Locale.US);
                assertEquals(line, group[0], TertapCommandRegistry.parse(line).head);
            }
        }
    }

    @Test public void pathAndSearchArgumentsRemainVerbatim() {
        for (String sep : new String[]{">", " > "}) {
            for (String prefix : new String[]{"open ", "aç ", ""}) {
                TertapCommandRegistry.Parsed p = TertapCommandRegistry.parse(prefix + "Night Sky" + sep + "İzmir Book");
                assertEquals("ac", p.head);
                assertEquals("Night Sky", p.shelf);
                assertEquals("İzmir Book", p.arg);
            }
            assertEquals("kitaplar", TertapCommandRegistry.parse("open Novels" + sep).head);
            assertEquals("move > off", TertapCommandRegistry.parse("replace move > off").arg);
            assertEquals("shelf", TertapCommandRegistry.parse("/shelf").arg);
            TertapCommandRegistry.Parsed p = TertapCommandRegistry.parse("move The Book" + sep + "Other");
            assertEquals("Other", p.shelf);
            assertEquals("The Book", p.arg);
        }
    }

    @Test public void compoundShareAliasesAndDefaults() {
        for (String prefix : new String[]{"share pages", "share page", "p share", "sayfa paylaş"}) {
            TertapCommandRegistry.Parsed p = TertapCommandRegistry.parse(prefix + " 1,3-5");
            assertEquals("sayfa paylas", p.head);
            assertEquals("pdf", new TertapCommandRegistry.ShareArgs(p.head, p.arg).format);
        }
        for (String prefix : new String[]{"share shelf", "SHARE ALL SHELF"}) {
            TertapCommandRegistry.Parsed p = TertapCommandRegistry.parse(prefix + " Long Name text");
            assertEquals("raf paylas", p.head);
            TertapCommandRegistry.ShareArgs a = new TertapCommandRegistry.ShareArgs(p.head, p.arg);
            assertEquals("Long Name", a.reference);
            assertEquals("metin", a.format);
        }
        TertapCommandRegistry.Parsed book = TertapCommandRegistry.parse("share book");
        assertEquals("kitap paylas", book.head);
        assertEquals("tertap", new TertapCommandRegistry.ShareArgs(book.head, book.arg).format);
        assertEquals("paylas", TertapCommandRegistry.parse("share pdf").head);
    }
}
