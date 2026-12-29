package com.tertap.app.writer;

import android.view.View;
import android.view.ViewGroup;
import android.widget.*;
import androidx.core.view.GravityCompat;
import com.tertap.app.R;
import com.tertap.app.TertapActivity;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(qualifiers = "tr", sdk = 28)
public class DrawerPanelTest {
    private ActivityController<TertapActivity> controller;
    private WriterActivity a;
    private ListView list;
    private DrawerPanel panel;
    private Shelves shelves;

    @Before public void setup() {
        RuntimeEnvironment.getApplication().getSharedPreferences("writer", 0)
            .edit().clear().putBoolean("guideSeen", true).commit();
        controller = Robolectric.buildActivity(TertapActivity.class).setup();
        a = controller.get();
        assertTrue(a.command("raf yeni Roman"));
        assertTrue(a.command("yeni Roman > Gece"));
        a.drawer.openDrawer(GravityCompat.START, false);
        list = a.findViewById(R.id.terminal_sessions_list);
        panel = a.drawerPanel;
        shelves = a.library.shelves;
    }

    @After public void teardown() { controller.pause().stop().destroy(); }

    private ViewGroup row(int i) {
        return (ViewGroup) list.getAdapter().getView(i, null, list);
    }

    private void select(int i) {
        assertTrue(list.getOnItemLongClickListener().onItemLongClick(list, row(i), i, i));
        assertTrue(panel.isOpen());
    }

    private View find(View v, String label) {
        if (v instanceof EditText && label == null) return v;
        if (label != null && v instanceof TextView && label.contentEquals(((TextView)v).getText())) return v;
        if (v instanceof ViewGroup) {
            ViewGroup group = (ViewGroup)v;
            for (int i = 0; i < group.getChildCount(); i++) {
                View match = find(group.getChildAt(i), label);
                if (match != null) return match;
            }
        }
        return null;
    }

    private void tap(String label) {
        View v = find(panel, label);
        assertNotNull(label, v);
        v.performClick();
    }

    private void layout(View root, int height) {
        root.measure(View.MeasureSpec.makeMeasureSpec(a.dp(320), View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(a.dp(height), View.MeasureSpec.EXACTLY));
        root.layout(0, 0, a.dp(320), a.dp(height));
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
    }

    @Test public void narrowPanelFitsBetweenDrawerAndStatus() {
        View host = a.findViewById(R.id.activity_tertap_root_relative_layout);
        View left = a.findViewById(R.id.left_drawer);
        View status = a.findViewById(R.id.status_row);
        layout(host, 560);
        select(1);
        layout(host, 560);
        assertTrue(panel.getWidth() > 0);
        assertEquals(left.getWidth() + a.dp(3), panel.getLeft());
        assertEquals(0, panel.getTop());
        assertEquals(status.getTop(), panel.getBottom());
        int width = panel.getWidth(), height = panel.getHeight();
        tap("BİLGİ");
        layout(host, 560);
        assertEquals(width, panel.getWidth());
        assertEquals(height, panel.getHeight());
        assertTrue(panel.scroll.canScrollVertically(1));
        layout(host, 300);
        layout(host, 300);
        assertEquals(status.getTop(), panel.getBottom());
    }

    @Test public void a5IsBookOnlyAndUsesTheSelectedBook() {
        select(0);
        assertNull(find(panel, "A5 AYARLARI"));
        select(1);
        tap("A5 AYARLARI");
        assertFalse(panel.isOpen());
        assertTrue(a.activeA5.isShowing());
        View root = a.activeA5.getWindow().getDecorView();
        assertNotNull(find(root, "Kitap Sayfa Ayarları"));
        assertNotNull(find(root, "~/gece"));
        assertNotNull(find(root, "KILAVUZ"));
        assertNotNull(find(root, "EŞİTLE"));
        a.activeA5.dismiss();
    }

    @Test public void labelsInfoAndBack() {
        assertNotNull(find(row(0), "raf 1"));
        assertNotNull(find(row(1), "kitap 1 - 1 sayfa"));
        select(1);
        ViewGroup.LayoutParams bounds = panel.getLayoutParams();
        tap("BİLGİ");
        assertNotNull(find(panel, a.book.id));
        assertNotNull(find(panel, "Roman"));
        assertSame(bounds, panel.getLayoutParams());
        a.getOnBackPressedDispatcher().onBackPressed();
        assertNotNull(find(panel, "TAŞI"));
        a.getOnBackPressedDispatcher().onBackPressed();
        assertFalse(panel.isOpen());
    }

    @Test public void changeTargetProtectOtherAndClose() {
        select(1);
        tap("YENİDEN ADLANDIR");
        select(2);
        assertNull(find(panel, "SİL"));
        assertNull(find(panel, "YENİDEN ADLANDIR"));
        tap("BİLGİ");
        assertNotNull(find(panel, "Diğer"));
        tap("<- GERİ");
        tap("TAM KAPAT");
        assertFalse(panel.isOpen());
        select(0);
        a.drawer.closeDrawer(GravityCompat.START, false);
        assertFalse(panel.isOpen());
    }

    @Test public void shareUsesSamePanelAndBackTracksEachStep() {
        select(0);
        tap("PAYLAŞ");
        tap("TÜM RAFI PAYLAŞ (.ZIP)");
        for (String label : new String[]{"FORMAT SEÇ", ".TERTAP", ".TXT", ".PDF", ".PNG"})
            assertNotNull(find(panel, label));
        tap("<- GERİ");
        assertNotNull(find(panel, "İSİMLERİ METİN PAYLAŞ"));
        a.getOnBackPressedDispatcher().onBackPressed();
        assertNotNull(find(panel, "BİLGİ"));
        select(2);
        tap("PAYLAŞ");
        tap("TÜM RAFI PAYLAŞ (.ZIP)");
        assertNotNull(find(panel, "Bu rafta paylaşılacak kitap yok"));
        tap("İSİMLERİ METİN PAYLAŞ");
        assertNotNull(find(panel, "Bu rafta paylaşılacak kitap yok"));
    }

    @Test public void shelfRenameAndDeleteKeepBook() {
        String id = shelves.open;
        select(0);
        tap("YENİDEN ADLANDIR");
        EditText input = (EditText)find(panel, null);
        input.setText("diger");
        tap("KAYDET");
        assertEquals("Roman", shelves.name(id));
        input.setText("Öyküler");
        tap("KAYDET");
        assertEquals("Öyküler", new Shelves(a).name(id));
        tap("SİL");
        tap("VAZGEÇ");
        assertEquals(id, shelves.shelfOf(a.book));
        tap("SİL");
        tap("SİL");
        assertEquals(Shelves.OTHER, new Shelves(a).shelfOf(a.book));
        assertSame(a.book, a.library.find(a.book.id));
    }

    @Test public void renameMoveAndDeleteActiveBook() {
        select(1);
        String id = a.book.id;
        tap("YENİDEN ADLANDIR");
        ((EditText)find(panel, null)).setText("Gündüz");
        tap("KAYDET");
        assertEquals("Gündüz", a.book.title);
        tap("TAŞI");
        tap("Diğer");
        assertEquals(Shelves.OTHER, shelves.shelfOf(a.book));
        tap("SİL");
        tap("VAZGEÇ");
        assertNotNull(a.library.find(id));
        tap("SİL");
        tap("SİL");
        assertNull(a.book);
        assertNull(a.library.find(id));
        assertFalse(panel.isOpen());
    }

    @Test public void bookFormatsKeypadAndFixedFooter() {
        a.book.pages.add(new Book.Page());
        select(1);
        tap("PAYLAŞ");
        tap("KİTABI PAYLAŞ");
        assertNotNull(find(panel, ".TERTAP"));
        tap("<- GERİ");
        tap("SAYFALARI PAYLAŞ");
        assertNull(find(panel, ".TERTAP"));
        tap(".PDF");
        assertNull(find(panel, null));
        assertNotNull(find(panel, "Çıktı: .PDF"));
        assertFalse(find(panel, "GÖNDER (0)").isEnabled());
        tap("3"); tap("EKLE");
        assertNotNull(find(panel, "Sayfa aralık dışında"));
        tap("C"); tap("2"); tap("0"); tap("<-");
        assertNotNull(find(panel, "Girilen: 2 / 2"));
        tap("EKLE"); tap("2"); tap("EKLE");
        assertNotNull(find(panel, "Zaten eklendi"));
        tap("C"); tap("1"); tap("EKLE");
        assertTrue(find(panel, "GÖNDER (2)").isEnabled());
        tap("2 x");
        assertNull(find(panel, "2 x"));
        assertNotNull(find(panel, "1 x"));
        assertSame(panel, find(panel, "TAM KAPAT").getParent());
        a.getOnBackPressedDispatcher().onBackPressed();
        assertNotNull(find(panel, ".TXT"));
        tap(".TXT");
        tap("TAM KAPAT");
        assertFalse(panel.isOpen());
        assertTrue(a.drawer.isDrawerOpen(GravityCompat.START));
    }

    @Test public void commandsUseDisplayedIdsAndNamesWithoutBreakingMoves() {
        assertTrue(a.command("BILGI KITAP 1"));
        assertNotNull(find(panel, "kitap 1"));
        assertNotNull(find(panel, "Gece"));
        assertTrue(a.command("bilgi raf 1"));
        assertNotNull(find(panel, "raf 1"));
        assertNotNull(find(panel, "Roman"));
        tap("TAM KAPAT");
        assertTrue(a.command("tasi kitap 1 raf 2"));
        assertEquals(Shelves.OTHER, shelves.shelfOf(a.book));
        assertTrue(a.command("raf yeni Kısa Öyküler"));
        assertTrue(a.command("TAŞI Gece KISA OYKULER"));
        assertEquals("Kısa Öyküler", shelves.name(shelves.shelfOf(a.book)));
        assertTrue(a.command("tasi 1 raf 1"));
        assertEquals("Roman", shelves.name(shelves.shelfOf(a.book)));
        assertTrue(a.command("TUM RAF PAYLAS raf 1 metin"));
        android.content.Intent chooser = Shadows.shadowOf(a).getNextStartedActivity();
        android.content.Intent send = chooser.getParcelableExtra(android.content.Intent.EXTRA_INTENT);
        assertEquals("Roman\n\n1. Gece", send.getStringExtra(android.content.Intent.EXTRA_TEXT));
        assertFalse(a.command("raf paylaş 2"));
        assertEquals("Bu rafta paylaşılacak kitap yok", a.lastFeedback());
        assertFalse(a.command("kitap paylaş kitap 42 txt"));
        assertFalse(a.command("sayfa paylaş 1-4"));
        assertFalse(a.command("sayfa paylaş 1 tertap"));
        assertFalse(a.command("bilgi raf 0"));
    }

    @Test public void missingLegacyTimestampsDoNotInventDates() throws Exception {
        org.json.JSONObject old = BookStore.encode(a.book);
        old.remove("createdAt");
        old.remove("updatedAt");
        Book restored = BookStore.decode(old);
        assertEquals(0L, restored.createdAt);
        assertEquals(0L, restored.updatedAt);
        a.book.createdAt = restored.createdAt;
        select(1);
        tap("BİLGİ");
        assertNotNull(find(panel, "Bilinmiyor"));
    }

    @Test public void pageCommandCreatesReadableFileViaBackgroundJob() throws Exception {
        java.lang.reflect.Field field = androidx.core.content.FileProvider.class.getDeclaredField("sCache");
        field.setAccessible(true);
        java.util.Map<?, ?> roots = (java.util.Map<?, ?>) field.get(null);
        roots.clear();
        try {
            a.book.page().lines.set(0, new Book.Paragraph("İlk"));
            a.book.pages.add(new Book.Page());
            a.book.pages.get(1).lines.set(0, new Book.Paragraph("Son"));
            assertTrue(a.command("sayfa paylas 2,1 TXT"));
            assertTrue(a.lastFeedback().startsWith("Hazırlanıyor"));
            android.content.Intent chooser = null;
            for (int i = 0; i < 300 && chooser == null; i++) {
                Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
                chooser = Shadows.shadowOf(a).getNextStartedActivity();
                if (chooser == null) Thread.sleep(10);
            }
            assertNotNull(a.lastFeedback(), chooser);
            android.content.Intent send = chooser.getParcelableExtra(android.content.Intent.EXTRA_INTENT);
            assertEquals("text/plain", send.getType());
            android.net.Uri uri = send.getParcelableExtra(android.content.Intent.EXTRA_STREAM);
            assertEquals("content", uri.getScheme());
            assertEquals("Gece-sayfalar.txt", uri.getLastPathSegment());
            try (java.io.InputStream stream = a.getContentResolver().openInputStream(uri)) {
                java.util.Scanner input = new java.util.Scanner(stream, "UTF-8").useDelimiter("\\A");
                assertEquals("İlk\n\nSon", input.next());
            }
        } finally {
            roots.clear();
        }
    }
}
