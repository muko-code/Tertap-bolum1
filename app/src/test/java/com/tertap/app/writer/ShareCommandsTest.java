package com.tertap.app.writer;

import java.util.Arrays;
import org.junit.Test;
import static org.junit.Assert.*;

public class ShareCommandsTest {
    private void check(String input, String head, String ref, String format) {
        TertapCommandRegistry.Parsed parsed = TertapCommandRegistry.parse(input);
        assertEquals(head, parsed.head);
        assertTrue(TertapCommandRegistry.isKnownHead(head));
        TertapCommandRegistry.ShareArgs args = new TertapCommandRegistry.ShareArgs(head, parsed.arg);
        assertEquals(ref, args.reference);
        assertEquals(format, args.format);
    }

    @Test public void compoundCommandsFoldOnlyKeywordsAndApplyDefaults() {
        check("TÜM RAF PAYLAŞ Kısa Öyküler METİN", "raf paylas", "Kısa Öyküler", "metin");
        check("tum  raf  paylas  raf 1", "raf paylas", "raf 1", "tertap");
        check("raf paylaş Diğer PNG", "raf paylas", "Diğer", "png");
        check("KITAP PAYLAS", "kitap paylas", "", "tertap");
        check("kitap paylaş pdf", "kitap paylas", "", "pdf");
        check("kitap paylaş kitap 2 TXT", "kitap paylas", "kitap 2", "txt");
        check("kitap paylaş Güneş ve Ay", "kitap paylas", "Güneş ve Ay", "tertap");
        check("SAYFA PAYLAS 3,7,12", "sayfa paylas", "3,7,12", "pdf");
        check("sayfa paylaş 5-8 PNG", "sayfa paylas", "5-8", "png");
        assertEquals("bilgi", TertapCommandRegistry.parse("BİLGİ raf 2").head);
        assertEquals("kitap 1 raf 2", TertapCommandRegistry.parse("TASI kitap 1 raf 2").arg);
    }

    @Test public void selectionSortsDeduplicatesAndRejectsInvalidInput() {
        assertEquals(Arrays.asList(1, 3, 4, 5, 7), PageSelection.parse("7,3 - 5, 1,4", 7));
        for (String bad : Arrays.asList("", "0", "-1", "1,,2", "2,", "1-4", "3-2", "1-2-3", "999999999999")) {
            try { PageSelection.parse(bad, 3); fail(bad); }
            catch (IllegalArgumentException expected) { }
        }
        PageSelection keypad = new PageSelection(10);
        for (String bad : Arrays.asList("", "0", "11", "9999999999")) assertNotNull(keypad.add(bad));
        assertNull(keypad.add("10"));
        assertNull(keypad.add("1"));
        assertNotNull(keypad.add("01"));
        assertEquals(Arrays.asList(1, 10), keypad.pages());
        keypad.remove(1);
        assertEquals(Arrays.asList(10), keypad.pages());
    }
}
