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
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowAlertDialog;

import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28)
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

    @Test public void slashEditsAtCursorAndBothSubmitPathsStillRun() {
        activity.bar.pager.setCurrentItem(1, false);
        EditText input = activity.bar.input;
        input.requestFocus();
        input.setText("diger kitap yeni Ay");
        input.setSelection(5);
        activity.findViewById(R.id.command_slash).performClick();
        assertEquals("diger/ kitap yeni Ay", input.getText().toString());
        assertEquals(6, input.getSelectionStart());
        assertTrue(input.hasFocus());
        assertEquals(1, activity.bar.pager.getCurrentItem());
        assertEquals("Komut Testi", activity.book.title);
        input.onEditorAction(EditorInfo.IME_ACTION_SEND);
        assertEquals("Ay", activity.book.title);
        activity.bar.pager.setCurrentItem(1, false);
        input.requestFocus();
        input.setText("kitap yeni Gece");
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

    @Test public void invalidNamesAndMissingShelvesAreRejectedWithoutCreation() {
        for (String name : new String[]{"", "Diğer", "DIGER", "A/B"}) {
            assertFalse(activity.command("raf yeni " + name));
            assertFalse(activity.lastFeedback().isEmpty());
        }
        assertFalse(activity.command("kitap yeni A/B"));
        assertEquals("Rafta kitap açmak için: <raf>/ kitap yeni <ad>", activity.lastFeedback());
        for (String line : new String[]{"Yok/", "Yok/kitap yeni Ay", "taşı Yok/", "tasi Yok/kitap Ay"}) {
            assertFalse(activity.command(line));
            assertEquals("Yok rafı bulunamadı · önce 'raf yeni Yok' yazın", activity.lastFeedback());
        }
        assertEquals(1, activity.library.shelves.ids().size());
        assertEquals(1, activity.library.all().size());
        assertTrue(activity.command("raf yeni Kısa Öyküler"));
        assertFalse(activity.command("RAF YENI KISA OYKULER"));
        assertFalse(activity.command("Kısa Öyküler/ kitap yeni A/B"));
        assertTrue(activity.command("raf yeni Raf 1"));
        assertTrue(activity.command("Raf 1 / kitap yeni Göl"));
        assertEquals("Göl", activity.book.title);
    }

    @Test public void scopesListOpenAndMoveByNameEvenFromDesk() {
        Shelves shelves = activity.library.shelves;
        assertTrue(activity.command("raf yeni Kısa Öyküler"));
        String id = shelves.open;
        assertTrue(activity.command("KISA OYKULER /KİTAP YENİ Gece Notları"));
        Book night = activity.book;
        assertEquals(id, shelves.shelfOf(night));
        assertTrue(activity.command("kitap yeni Deniz"));
        assertEquals(Shelves.OTHER, shelves.shelfOf(activity.book));
        assertTrue(activity.command("kısa öyküler/"));
        AlertDialog list = ShadowAlertDialog.getLatestAlertDialog();
        assertEquals(1, list.getListView().getCount());
        list.dismiss();
        assertTrue(activity.command("kisa oykuler / gece notlari"));
        assertSame(night, activity.book);
        assertTrue(activity.command("taşı diğer/"));
        assertEquals(Shelves.OTHER, shelves.shelfOf(night));
        activity.desk();
        assertTrue(activity.command("TASI Kisa Oykuler/kitap gece notlari"));
        assertEquals(id, shelves.shelfOf(night));
        assertNull(activity.book);
        assertTrue(activity.command("diger/ Deniz"));
        assertTrue(activity.command("taşı Diğer / kitap Gece Notları"));
        assertEquals(Shelves.OTHER, shelves.shelfOf(night));
        assertEquals("Deniz", activity.book.title);
        assertFalse(activity.command("taşı Kısa Öyküler/ kitap"));
        assertTrue(activity.command("taşı Kısa Öyküler/"));
        assertEquals(id, shelves.shelfOf(activity.book));
    }

    @Test public void collisionsRequireOpenBookAndDeletionIsBoundToShelfAndId() {
        assertTrue(activity.command("raf yeni Romanlar"));
        assertTrue(activity.command("raf yeni Öyküler"));
        assertTrue(activity.command("Romanlar/kitap yeni Ay"));
        Book novel = activity.book;
        assertTrue(activity.command("diğer/ kitap yeni Ay"));
        Book other = activity.book;
        assertTrue(activity.command("diger/ Komut Testi"));
        assertFalse(activity.command("taşı Öyküler/ kitap Ay"));
        assertTrue(activity.lastFeedback().contains("Romanlar"));
        assertTrue(activity.lastFeedback().contains("Diğer"));
        assertTrue(activity.command("romanlar/Ay"));
        assertTrue(activity.command("tasi oykuler/kitap Ay"));
        Shelves shelves = activity.library.shelves;
        assertEquals(shelves.find("Öyküler"), shelves.shelfOf(novel));
        assertEquals(Shelves.OTHER, shelves.shelfOf(other));
        assertFalse(activity.command("Romanlar/ kitap sil Ay"));
        assertTrue(activity.command("oykuler/kitap sil Ay"));
        assertEquals("Öyküler/ kitap sil Ay onayla", activity.pendingPrefill);
        assertSame(novel, activity.library.find(novel.id));
        assertTrue(activity.command("diger/ kitap sil Ay onayla"));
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
        TextView plus = (TextView) header.getChildAt(1);
        assertEquals(View.VISIBLE, plus.getVisibility());
        assertEquals("+", plus.getText());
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
        String[] expected = {"raf yeni <ad>", "kitap yeni <ad>", "<raf>/", "<raf>/ kitap yeni <ad>",
            "<raf>/ <ad>", "<raf>/ kitap sil <ad>", "taşı <raf>/", "taşı <raf>/ kitap <ad>", "/<metin>"};
        for (String label : expected) {
            assertTrue(label, TertapCommandRegistry.entries().stream().anyMatch(e ->
                e.display.equals(label) && TertapCommandRegistry.matchesFilter(e, WriterActivity.normalize(label))));
        }
        assertTrue(TertapCommandRegistry.entries().stream().anyMatch(e ->
            TertapCommandRegistry.matchesFilter(e, "/yagmur")));
    }
}
