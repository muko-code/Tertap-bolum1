package com.tertap.app.writer;

import android.app.AlertDialog;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.ListView;
import android.widget.TextView;
import com.tertap.app.R;
import com.tertap.app.TertapActivity;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowAlertDialog;

import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(qualifiers = "tr", sdk = 28)
public class SlashCommandsTest {
    private ActivityController<TertapActivity> controller;
    private WriterActivity activity;

    @Before public void setup() {
        RuntimeEnvironment.getApplication().getSharedPreferences("writer", 0)
            .edit().clear().putBoolean("guideSeen", true).commit();
        controller = Robolectric.buildActivity(TertapActivity.class).setup();
        activity = controller.get();
        activity.command("yeni Komut Testi");
    }

    @After public void teardown() {
        if (controller != null) controller.pause().stop().destroy();
    }

    @Test public void greaterThanEditsAtCursorAndBothSubmitPathsStillRun() {
        activity.bar.pager.setCurrentItem(1, false);
        EditText input = activity.bar.input;
        input.requestFocus();
        input.setText("yeni digerAy");
        input.setSelection("yeni diger".length());
        TextView key = activity.findViewById(R.id.command_greater_than);
        assertEquals(">", key.getText().toString());
        assertEquals("Büyüktür işareti ekle", key.getContentDescription().toString());
        key.performClick();
        assertEquals("yeni diger>Ay", input.getText().toString());
        assertEquals("yeni diger>".length(), input.getSelectionStart());
        assertEquals(input.getSelectionStart(), input.getSelectionEnd());
        assertTrue(input.hasFocus());
        assertEquals(1, activity.bar.pager.getCurrentItem());
        assertEquals("Komut Testi", activity.book.title);
        input.onEditorAction(EditorInfo.IME_ACTION_SEND);
        assertEquals("Ay", activity.book.title);
        activity.bar.pager.setCurrentItem(1, false);
        input.requestFocus();
        input.setText("yeni Gece");
        input.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER));
        input.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER));
        assertEquals("Gece", activity.book.title);
        assertEquals(3, activity.library.all().size());
    }

    @Test public void searchAndBuiltInArgumentsTakePriority() {
        activity.book.page().lines.set(0, new Book.Paragraph("Yağmur a/b yağmur"));
        assertTrue(activity.command("/yagmur"));
        assertEquals(0, activity.book.lastCursorOffset);
        assertTrue(activity.command("/"));
        assertEquals(11, activity.book.lastCursorOffset);
        assertTrue(activity.command("bul a/b"));
        assertTrue(activity.command("degistir a/b > c/d"));
        assertEquals("Yağmur c/d yağmur", activity.book.page().lines.get(0).text);
        for (int i = 1; i < 5; i++) assertTrue(activity.command("sayfa yeni"));
        Book.Page second = activity.book.pages.get(1);
        Book.Page active = activity.book.page();
        assertTrue(activity.command("taşı 2 5"));
        assertSame(second, activity.book.pages.get(4));
        assertTrue(activity.command("tasi 2"));
        assertSame(active, activity.book.pages.get(1));
    }

    @Test public void pathParserSeparatesShelfAndTitleWithoutChangingTextCommands() {
        for (String sep : new String[]{">", " > ", " >", "> "}) {
            for (String prefix : new String[]{"", "aç ", "AC ", "YENİ ", "sil "}) {
                TertapCommandRegistry.Parsed parsed = TertapCommandRegistry.parse(
                    prefix + "Kısa Öyküler" + sep + "Gece Notları");
                assertEquals(prefix.isEmpty() ? "ac" : WriterActivity.normalize(prefix.trim()), parsed.head);
                assertEquals("Kısa Öyküler", parsed.shelf);
                assertEquals("Gece Notları", parsed.arg);
            }
            TertapCommandRegistry.Parsed move = TertapCommandRegistry.parse("TASI Babacan" + sep + "Şiirler");
            assertEquals("tasi", move.head);
            assertEquals("Şiirler", move.shelf);
            assertEquals("Babacan", move.arg);
            for (String prefix : new String[]{"", "aç "}) {
                TertapCommandRegistry.Parsed list = TertapCommandRegistry.parse(prefix + "Romanlar" + sep);
                assertEquals("kitaplar", list.head);
                assertEquals("Romanlar", list.shelf);
            }
        }
        assertEquals("a>b", TertapCommandRegistry.parse("değiştir a>b").arg);
        assertEquals("a>b", TertapCommandRegistry.parse("bul a>b").arg);
        assertEquals("a>b", TertapCommandRegistry.parse("/a>b").arg);
        assertNull(TertapCommandRegistry.parse("taşı 2 5").shelf);
    }

    @Test public void invalidNamesAndRemovedCommandsHaveNoSideEffects() {
        for (String name : new String[]{"", "Diğer", "DIGER", "A/B", "A>B"}) {
            assertFalse(activity.command("raf yeni " + name));
            assertFalse(activity.lastFeedback().isEmpty());
        }
        for (String line : new String[]{"Yok>", "yeni Yok>Ay", "taşı > Yok", "tasi Ay>Yok", "sil Yok>Ay"}) {
            assertFalse(activity.command(line));
            assertEquals("Yok rafı bulunamadı - önce 'raf yeni Yok' yazın", activity.lastFeedback());
        }
        assertEquals(1, activity.library.shelves.ids().size());
        assertTrue(activity.command("raf yeni Kısa Öyküler"));
        for (String line : new String[]{"RAF YENI KISA OYKULER", "raf", "raf Kısa Öyküler",
                "kitap yeni Ay", "diger/ kitap yeni Ay", "diger/ kitap sil Ay", "taşı diger/",
                "yeni diger>", "yeni diger>A>B", "yeni > Ay", "sil diger>", "taşı >"}) {
            assertFalse(line, activity.command(line));
        }
        assertEquals(1, activity.library.all().size());
        assertEquals(Shelves.OTHER, activity.library.shelves.shelfOf(activity.book));
        assertTrue(activity.command("raf yeni Raf 1"));
        assertTrue(activity.command("yeni Raf 1 > Göl"));
        assertTrue(activity.command("Raf 1 > Göl"));
        assertEquals("Göl", activity.book.title);
    }

    @Test public void scopesListOpenAndMoveByNameEvenFromDesk() {
        Shelves shelves = activity.library.shelves;
        assertTrue(activity.command("raf yeni Kısa Öyküler"));
        String id = shelves.open;
        assertTrue(activity.command("YENI KISA OYKULER>Gece Notları"));
        Book night = activity.book;
        assertEquals(id, shelves.shelfOf(night));
        assertTrue(activity.command("yeni Deniz"));
        assertEquals(Shelves.OTHER, shelves.shelfOf(activity.book));
        for (String line : new String[]{"kısa öyküler>", "AC kisa oykuler >"}) {
            assertTrue(activity.command(line));
            AlertDialog list = ShadowAlertDialog.getLatestAlertDialog();
            assertEquals(1, list.getListView().getCount());
            list.dismiss();
        }
        assertTrue(activity.command("aç kisa oykuler > gece notlari"));
        assertSame(night, activity.book);
        assertTrue(activity.command("taşı>diğer"));
        assertEquals(Shelves.OTHER, shelves.shelfOf(night));
        activity.desk();
        assertTrue(activity.command("TASI gece notlari>Kisa Oykuler"));
        assertEquals(id, shelves.shelfOf(night));
        assertNull(activity.book);
        assertTrue(activity.command("diger> Deniz"));
        assertTrue(activity.command("taşı Gece Notları > Diğer"));
        assertEquals(Shelves.OTHER, shelves.shelfOf(night));
        assertEquals("Deniz", activity.book.title);
        assertTrue(activity.command("taşı > Kısa Öyküler"));
        assertEquals(id, shelves.shelfOf(activity.book));
    }

    @Test public void pickerMovesOnlyTheRequestedBookAfterSelection() {
        Shelves shelves = activity.library.shelves;
        Book first = activity.book;
        assertTrue(activity.command("raf yeni Şiirler"));
        assertTrue(activity.command("yeni Babacan"));
        Book active = activity.book;
        assertTrue(activity.command("taşı"));
        AlertDialog picker = ShadowAlertDialog.getLatestAlertDialog();
        assertEquals("Hangi rafa?", ((TextView) Shadows.shadowOf(picker).getCustomTitleView()).getText());
        assertEquals("Diğer", picker.getListView().getItemAtPosition(1));
        picker.cancel();
        assertEquals(Shelves.OTHER, shelves.shelfOf(active));
        assertTrue(activity.command("taşı Komut Testi"));
        Shadows.shadowOf(ShadowAlertDialog.getLatestAlertDialog()).clickOnItem(0);
        assertEquals(shelves.find("siirler"), shelves.shelfOf(first));
        assertSame(active, activity.book);
        assertTrue(activity.command("tasi"));
        Shadows.shadowOf(ShadowAlertDialog.getLatestAlertDialog()).clickOnItem(0);
        assertEquals(shelves.shelfOf(first), shelves.shelfOf(active));
        assertTrue(activity.command("taşı"));
        Shadows.shadowOf(ShadowAlertDialog.getLatestAlertDialog()).clickOnItem(1);
        assertEquals(Shelves.OTHER, shelves.shelfOf(active));
        activity.desk();
        assertFalse(activity.command("taşı"));
        assertTrue(activity.command("taşı Komut Testi"));
        Shadows.shadowOf(ShadowAlertDialog.getLatestAlertDialog()).clickOnItem(1);
        assertEquals(Shelves.OTHER, shelves.shelfOf(first));
    }

    @Test public void collisionsRequireOpenBookAndDeletionIsBoundToShelfAndId() {
        assertTrue(activity.command("raf yeni Romanlar"));
        assertTrue(activity.command("raf yeni Öyküler"));
        assertTrue(activity.command("yeni Romanlar>Ay"));
        Book novel = activity.book;
        assertTrue(activity.command("yeni diğer > Ay"));
        Book other = activity.book;
        assertTrue(activity.command("diger>Komut Testi"));
        assertFalse(activity.command("taşı Ay > Öyküler"));
        assertTrue(activity.lastFeedback().contains("Romanlar"));
        assertTrue(activity.lastFeedback().contains("Diğer"));
        assertTrue(activity.command("romanlar>Ay"));
        assertTrue(activity.command("tasi Ay>oykuler"));
        Shelves shelves = activity.library.shelves;
        assertEquals(shelves.find("Öyküler"), shelves.shelfOf(novel));
        assertEquals(Shelves.OTHER, shelves.shelfOf(other));
        assertFalse(activity.command("sil Romanlar>Ay"));
        assertTrue(activity.command("sil oykuler>Ay"));
        assertEquals("sil Öyküler > Ay onayla", activity.pendingPrefill);
        assertSame(novel, activity.library.find(novel.id));
        assertTrue(activity.command("sil diger > Ay onayla"));
        assertSame(other, activity.library.find(other.id));
        assertTrue(activity.command(activity.pendingPrefill));
        assertNull(activity.library.find(other.id));
        assertSame(novel, activity.library.find(novel.id));
    }

    @Test public void emptyShelfPlusCreatesInThatShelfWithoutToggling() {
        assertTrue(activity.command("raf yeni Şiir"));
        Shelves shelves = activity.library.shelves;
        String id = shelves.open;
        ListView list = activity.findViewById(R.id.terminal_sessions_list);
        list.performItemClick(null, 0, 0);
        ViewGroup header = (ViewGroup) list.getAdapter().getView(0, null, list);
        assertEquals(View.GONE, header.getChildAt(1).getVisibility());
        list.performItemClick(null, 0, 0);
        header = (ViewGroup) list.getAdapter().getView(0, header, list);
        android.widget.ImageButton plus = (android.widget.ImageButton) header.getChildAt(1);
        assertEquals(View.VISIBLE, plus.getVisibility());
        assertEquals("Yeni kitap", plus.getContentDescription());
        assertNotNull(plus.getDrawable());
        plus.performClick();
        assertEquals(id, shelves.open);
        AlertDialog dialog = ShadowAlertDialog.getLatestAlertDialog();
        ((EditText) dialog.getCurrentFocus()).setText("İlk şiir");
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        assertEquals("İlk şiir", activity.book.title);
        assertEquals(id, shelves.shelfOf(activity.book));
        assertEquals(1, activity.library.booksOn(id).size());
    }

    @Test public void defaultShelfPlusCreatesInOther() {
        ListView list = activity.findViewById(R.id.terminal_sessions_list);
        ViewGroup header = (ViewGroup) list.getAdapter().getView(0, null, list);
        header.getChildAt(1).performClick();
        AlertDialog dialog = ShadowAlertDialog.getLatestAlertDialog();
        ((EditText) dialog.getCurrentFocus()).setText("İlk roman");
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        assertEquals("İlk roman", activity.book.title);
        assertEquals(Shelves.OTHER, activity.library.shelves.shelfOf(activity.book));
        assertEquals(Shelves.OTHER, activity.library.shelves.open);
    }

    @Test public void directoryEntriesAreSearchableWithAsciiExamples() {
        String[] expected = {"kitaplar", "raflar", "yeni (Ad)", "aç (Ad)", "sil (Ad)", "isim (Yeni ad)",
            "yazar (Ad)", "raf yeni (Ad)", "raf sil (Ad)", "(Raf)>", "aç (Raf)>", "aç (Raf) > (Ad)",
            "(Raf) > (Ad)", "yeni (Raf) > (Ad)", "sil (Raf) > (Ad)", "taşı (Kitap) > (Raf)",
            "taşı > (Raf)", "taşı", "taşı (Kitap)", "/(Metin)"};
        assertFalse(activity.commands.entries().stream().anyMatch(e ->
            e.display.contains("kitap yeni") || e.display.contains("(Raf)/") || e.display.equals("raf (Ad)")));
        for (String label : expected) {
            assertTrue(label, activity.commands.entries().stream().anyMatch(e ->
                e.display.equals(label) && TertapCommandRegistry.matchesFilter(e, WriterActivity.normalize(label))));
        }
        assertTrue(activity.commands.entries().stream().anyMatch(e ->
            TertapCommandRegistry.matchesFilter(e, "/yagmur")));
    }
}
