package com.tertap.app.writer;

import android.app.AlertDialog;
import android.os.Looper;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import com.tertap.app.R;
import com.tertap.app.TertapActivity;
import com.tertap.core.editor.EnglishHyphenationEngine;
import com.tertap.core.editor.TurkishHyphenationEngine;
import java.util.Locale;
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
import static org.robolectric.Shadows.shadowOf;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, qualifiers = "en-rUS")
public class AppLanguageTest {
    private ActivityController<TertapActivity> controller;

    @Before public void start() {
        RuntimeEnvironment.getApplication().getSharedPreferences("writer", 0).edit().clear().commit();
        controller = Robolectric.buildActivity(TertapActivity.class).setup();
    }

    @After public void stop() {
        controller.pause().stop().destroy();
    }

    private LinearLayout dialogRows() {
        AlertDialog dialog = ShadowAlertDialog.getLatestAlertDialog();
        assertTrue(dialog.isShowing());
        return (LinearLayout) ((ScrollView) shadowOf(dialog).getView()).getChildAt(0);
    }

    private WriterActivity choose(String command, int index, String... labels) {
        WriterActivity owner = controller.get();
        assertTrue(owner.command(command));
        LinearLayout list = dialogRows();
        assertEquals(5, list.getChildCount());
        for (int i = 0; i < labels.length; i++) {
            assertEquals(labels[i], ((TextView) list.getChildAt(i * 2)).getText().toString());
        }
        list.getChildAt(index * 2).performClick();
        shadowOf(Looper.getMainLooper()).idle();
        return controller.get();
    }

    @Test public void switchesBothWaysWithoutChangingTheOpenBookOrHyphenationPreference() {
        WriterActivity owner = controller.get();
        assertEquals("Tertap Guide", owner.book.title);
        assertTrue(owner.command("yeni İzmir"));
        String id = owner.book.id;
        assertTrue(owner.command("hyphen on"));
        assertTrue(owner.editorView.getHyphenationEnabled());
        assertSame(EnglishHyphenationEngine.defaultEngine(), owner.editorView.getDocumentLayout().getHyphenator());
        WriterActivity tr = choose("dil", 1, "[ACTIVE] System", "Türkçe", "English");
        assertEquals("tr", tr.prefs.getString(AppLanguage.KEY, ""));
        assertEquals("Dil", tr.getString(R.string.language));
        assertEquals(id, tr.book.id);
        assertTrue(tr.editorView.getHyphenationEnabled());
        assertSame(TurkishHyphenationEngine.defaultEngine(), tr.editorView.getDocumentLayout().getHyphenator());
        assertTrue(tr.command("page new"));
        assertEquals(2, tr.book.pages.size());
        assertEquals("dil", tr.commands.entries().get(42).fill);
        WriterActivity en = choose("lang", 2, "Sistem", "[SECILI] Türkçe", "English");
        assertEquals("en", en.prefs.getString(AppLanguage.KEY, ""));
        assertEquals("Language", en.getString(R.string.language));
        assertTrue(en.editorView.getHyphenationEnabled());
        assertSame(EnglishHyphenationEngine.defaultEngine(), en.editorView.getDocumentLayout().getHyphenator());
        assertTrue(en.command("hyphen off"));
        assertFalse(en.editorView.getHyphenationEnabled());
        assertEquals(id, en.book.id);
        assertEquals(2, en.book.pages.size());
        WriterActivity system = choose("language", 0, "System", "Türkçe", "[ACTIVE] English");
        assertEquals("system", system.prefs.getString(AppLanguage.KEY, ""));
        assertEquals(Locale.US, AppLanguage.locale(system));
        assertFalse(system.editorView.getHyphenationEnabled());
        assertTrue(system.command("tireleme aç"));
        assertTrue(system.editorView.getHyphenationEnabled());
    }

    @Test public void englishArgumentsAndConfirmationWorkWithTurkishAliases() {
        WriterActivity en = controller.get();
        assertTrue(en.command("shelf new Short Stories"));
        assertTrue(en.command("new Short Stories > Harbor"));
        assertTrue(en.command("p new"));
        assertTrue(en.command("c new Sailing"));
        assertTrue(en.command("align center"));
        assertTrue(en.command("font plain"));
        assertEquals(com.tertap.core.typography.FontMode.TERMINAL, en.fontMode);
        assertTrue(en.command("font book"));
        assertEquals(com.tertap.core.typography.FontMode.BOOK, en.fontMode);
        assertTrue(en.command("sil Short Stories > Harbor"));
        assertEquals("To confirm: delete Short Stories > Harbor confirm", en.lastFeedback());
        assertTrue(en.command("delete Short Stories > Harbor confirm"));
        assertFalse(en.library.hasTitle("Harbor"));
        assertFalse(en.command("open Missing > Harbor"));
        assertEquals("Shelf Missing not found - run 'shelf new Missing' first", en.lastFeedback());
    }

    @Test public void englishReferenceKeywordsDoNotTruncateBookOrShelfNames() {
        WriterActivity owner = controller.get();
        assertTrue(owner.command("shelf new Shelf Stories"));
        assertTrue(owner.command("new Book of Water"));
        assertTrue(owner.command("move Book of Water > Shelf Stories"));
        assertEquals("Shelf Stories", owner.library.shelves.name(owner.library.shelves.shelfOf(owner.book)));
    }

    @Test @Config(qualifiers = "fr-rFR")
    public void nonTurkishSystemUsesEnglishDirectoryAndEnglishPolicy() throws Exception {
        WriterActivity owner = controller.get();
        assertEquals(Locale.US, AppLanguage.locale(owner));
        assertEquals("Tertap Guide", owner.book.title);
        assertEquals("new ", owner.commands.entries().get(2).fill);
        assertEquals("language", owner.commands.entries().get(42).fill);
        assertEquals("?", owner.commands.entries().get(owner.commands.entries().size() - 1).display);
        assertFalse(owner.command("boyut 5"));
        assertEquals("usage: size <10-32>", owner.lastFeedback());
        assertEnglishPolicy(owner);
    }

    @Test public void cleanUsInstallOpensEnglishGuideAndPolicy() throws Exception {
        WriterActivity owner = controller.get();
        assertEquals("Tertap Guide", owner.book.title);
        assertEnglishPolicy(owner);
    }

    private void assertEnglishPolicy(WriterActivity owner) throws Exception {
        owner.findViewById(R.id.settings_button).performClick();
        LinearLayout settings = dialogRows();
        settings.getChildAt(settings.getChildCount() - 1).performClick();
        TextView body = (TextView) dialogRows().getChildAt(0);
        try (java.util.Scanner scanner = new java.util.Scanner(
                owner.getAssets().open("privacy_policy_en.txt"), "UTF-8")) {
            assertEquals(scanner.useDelimiter("\\A").next(), body.getText().toString());
        }
    }

    private static String displayedText(TextView button) {
        if (button.getTransformationMethod() == null) return button.getText().toString();
        return button.getTransformationMethod().getTransformation(button.getText(), button).toString();
    }

    @Test public void turkishButtonCapsFollowAppLanguageOnUsDevice() {
        WriterActivity tr = choose("language", 1, "[ACTIVE] System", "Türkçe", "English");
        tr.findViewById(R.id.settings_button).performClick();
        LinearLayout settings = dialogRows();
        int last = settings.getChildCount() - 1;
        assertEquals("LİSANSLAR VE KAYNAK KODU", displayedText((TextView) settings.getChildAt(last - 1)));
        assertEquals("GİZLİLİK POLİTİKASI", displayedText((TextView) settings.getChildAt(last)));
    }

    @Test @Config(qualifiers = "tr-rTR")
    public void englishButtonCapsFollowAppLanguageOnTurkishDevice() {
        WriterActivity en = choose("dil", 2, "[SECILI] Sistem", "Türkçe", "English");
        assertEquals("tr", AppLanguage.locale(RuntimeEnvironment.getApplication()).getLanguage());
        assertEquals(Locale.US, AppLanguage.locale(en));
        en.findViewById(R.id.settings_button).performClick();
        LinearLayout settings = dialogRows();
        int last = settings.getChildCount() - 1;
        assertEquals("LICENSES AND SOURCE CODE", displayedText((TextView) settings.getChildAt(last - 1)));
        assertEquals("PRIVACY POLICY", displayedText((TextView) settings.getChildAt(last)));
        ShadowAlertDialog.getLatestAlertDialog().dismiss();

        assertTrue(en.command("finish"));
        shadowOf(Looper.getMainLooper()).idle();
        AlertDialog finish = ShadowAlertDialog.getLatestAlertDialog();
        assertEquals("FINISH", displayedText(finish.getButton(AlertDialog.BUTTON_POSITIVE)));
    }

    @Test @Config(qualifiers = "tr")
    public void turkishSystemAcceptsEnglishCommandsAndEnglishOverridePersists() {
        WriterActivity tr = controller.get();
        assertEquals("Tertap Rehberi", tr.book.title);
        assertTrue(tr.command("shelf new Novels"));
        assertTrue(tr.command("new Novels > Harbor"));
        assertEquals("Harbor", tr.book.title);
        assertTrue(tr.command("move > Other"));
        assertTrue(tr.command("open Diğer > Harbor"));
        assertTrue(tr.command("sv"));
        choose("language", 2, "[SECILI] Sistem", "Türkçe", "English");
        controller.recreate();
        WriterActivity en = controller.get();
        assertEquals(Locale.US, AppLanguage.locale(en));
        assertEquals("Harbor", en.book.title);
        assertTrue(en.command("kılavuz"));
        assertEquals("Tertap Guide", en.book.title);
        assertTrue(en.command("rehber"));
        assertEquals("~/help", en.activeGuideSheet.titleView().getText().toString());
    }
}
