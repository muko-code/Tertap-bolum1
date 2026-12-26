package com.tertap.app.writer;

import android.content.Intent;
import android.net.Uri;
import com.tertap.core.document.TertapDocument;
import com.tertap.core.storage.TertapFile;
import com.tertap.core.storage.TertapSerializer;
import com.tertap.core.storage.TertapSettings;
import com.tertap.core.storage.TertapStorage;
import com.tertap.core.typography.FontMode;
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

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28)
public class LayerTwoAppTest {
    private ActivityController<TertapActivity> controller;
    private WriterActivity activity;

    @Before public void setup() {
        clearFileProviderCache();
        RuntimeEnvironment.getApplication().getSharedPreferences("writer", 0)
            .edit().putBoolean("guideSeen", true).commit();
    }

    @After public void teardown() {
        if (controller != null) {
            controller.pause().stop().destroy();
            controller = null;
        }
        clearFileProviderCache();
    }

    private static void clearFileProviderCache() {
        try {
            java.lang.reflect.Field field = androidx.core.content.FileProvider.class.getDeclaredField("sCache");
            field.setAccessible(true);
            java.util.Map<?, ?> cache = (java.util.Map<?, ?>) field.get(null);
            if (cache != null) cache.clear();
        } catch (Exception ignored) {
        }
    }

    private void launch() {
        controller = Robolectric.buildActivity(TertapActivity.class).setup();
        activity = controller.get();
    }

    @Test public void legacyBooksMigrateOnceToTertapWithoutDataLoss() throws Exception {
        File filesDir = RuntimeEnvironment.getApplication().getFilesDir();
        Book legacy = new Book("legacy-id-1", "Eski Roman");
        legacy.author = "Muko";
        legacy.pages.add(new Book.Page("p1", java.util.Collections.singletonList(
            new Book.Paragraph("İstanbul'da sabah.")
        )));
        legacy.position(0, 0, 5);

        File legacyDir = new File(new File(filesDir, "books"), legacy.id);
        assertTrue(legacyDir.mkdirs() || legacyDir.isDirectory());
        File legacyJson = new File(legacyDir, "book.json");
        try (FileOutputStream out = new FileOutputStream(legacyJson)) {
            out.write(BookStore.encode(legacy).toString().getBytes(StandardCharsets.UTF_8));
        }

        BookStore store = new BookStore(filesDir);
        List<String> errors = new ArrayList<>();
        List<Book> loaded = store.load(errors);
        assertTrue(errors.isEmpty());
        assertEquals(1, loaded.size());
        assertEquals("Eski Roman", loaded.get(0).title);
        assertEquals("Muko", loaded.get(0).author);
        assertEquals("İstanbul'da sabah.", loaded.get(0).page().lines.get(0).text);
        assertEquals(5, loaded.get(0).lastCursorOffset);

        // Migrated to documents/{id}.tertap and legacy file marked migrated.
        assertTrue(store.storage().primaryFile("legacy-id-1").isFile());
        assertFalse(legacyJson.exists());
        assertTrue(new File(legacyDir, "book.json.migrated").isFile());
    }

    @Test public void onStopFlushesPendingChangesAndRestartRestoresLastDocument() {
        launch();
        Book book = new Book("Gece Treni");
        activity.open(book, -1, 0, false);
        activity.editorView.onCreateInputConnection(new android.view.inputmethod.EditorInfo())
            .commitText("Bilet cebimdeydi.", 1);
        // Do NOT wait for debounce; simulate backgrounding via onStop().
        controller.pause().stop().destroy();
        controller = null;

        // Relaunch activity and verify lastDocumentId + content restored from .tertap.
        launch();
        assertNotNull(activity.book);
        assertEquals(book.id, activity.book.id);
        assertEquals("Gece Treni", activity.book.title);
        assertEquals("Bilet cebimdeydi.", activity.book.page().lines.get(0).text);
    }

    @Test public void gonderTertapBuildsFileProviderShareIntentWithReadableFilename() throws Exception {
        launch();
        Book book = new Book("Kitap Adı");
        activity.open(book, -1, 0, false);
        activity.editorView.onCreateInputConnection(new android.view.inputmethod.EditorInfo())
            .commitText("Paylaşılacak metin.", 1);

        activity.command("gönder tertap");
        Intent chooser = Shadows.shadowOf(activity).getNextStartedActivity();
        assertNotNull("Expected share chooser intent", chooser);
        assertEquals(Intent.ACTION_CHOOSER, chooser.getAction());
        Intent inner = chooser.getParcelableExtra(Intent.EXTRA_INTENT);
        assertNotNull(inner);
        assertEquals(Intent.ACTION_SEND, inner.getAction());
        assertEquals("Kitap_Adi.tertap", inner.getStringExtra(Intent.EXTRA_TITLE));
        assertTrue((inner.getFlags() & Intent.FLAG_GRANT_READ_URI_PERMISSION) != 0);

        Uri streamUri = inner.getParcelableExtra(Intent.EXTRA_STREAM);
        assertNotNull(streamUri);
        assertTrue("URI should use FileProvider authority",
            streamUri.toString().contains("com.tertap.app.fileprovider"));
        assertTrue("Shared file should use readable filename",
            streamUri.toString().endsWith("Kitap_Adi.tertap"));

        File staged = new File(new File(activity.getCacheDir(), "shared"), "Kitap_Adi.tertap");
        assertTrue(staged.isFile());
        assertEquals("", TertapSerializer.deserialize(java.nio.file.Files.readAllBytes(staged.toPath())).getDeviceId());
        assertFalse(activity.store.sessions().deviceId().isEmpty());
    }

    @Test public void exportAfterRecreationUsesTheRequestedBookWithoutDeviceId() throws Exception {
        launch();
        Book target = activity.library.createBook("Dışa aktarılan");
        activity.open(activity.library.createBook("Diğer kitap"), 0, 0, false);
        activity.requestExportDocument(target);
        int code = Shadows.shadowOf(activity).getNextStartedActivityForResult().requestCode;
        controller.recreate();
        activity = controller.get();
        Uri uri = Uri.parse("content://documents/output.tertap");
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        Shadows.shadowOf(activity.getContentResolver()).registerOutputStream(uri, out);
        assertTrue(activity.getActivityResultRegistry().dispatchResult(code, android.app.Activity.RESULT_OK,
            new Intent().setData(uri)));
        TertapFile exported = TertapSerializer.deserialize(out.toByteArray());
        assertEquals(target.id, exported.getDocumentId());
        assertEquals("", exported.getDeviceId());
    }

    private boolean matchesViewer(String uri, String mime) {
        Intent view = new Intent(Intent.ACTION_VIEW)
            .setDataAndType(Uri.parse(uri), mime)
            .setPackage(activity.getPackageName());
        return activity.getPackageManager().queryIntentActivities(view,
            android.content.pm.PackageManager.MATCH_DEFAULT_ONLY).stream()
            .anyMatch(match -> TertapActivity.class.getName().equals(match.activityInfo.name));
    }

    @Test public void packageManagerLimitsGenericMimeToTertapPaths() {
        launch();
        for (String mime : new String[]{"application/octet-stream", "text/plain", "application/json"}) {
            assertTrue(mime, matchesViewer("content://documents/book.v2.tertap", mime));
            assertFalse(matchesViewer("content://documents/notes.txt", mime));
            assertFalse(matchesViewer("content://documents/123", mime));
            assertFalse(matchesViewer("content://documents/book.tertap.zip", mime));
        }
        assertTrue(matchesViewer("content://documents/123", "application/vnd.tertap+json"));
        assertFalse(matchesViewer("file:///book.tertap", "application/vnd.tertap+json"));
    }

    @Test public void opaqueUriCanUseProviderDisplayName() {
        launch();
        Uri uri = Uri.parse("content://documents/74");
        org.robolectric.shadows.ShadowContentResolver resolver = Shadows.shadowOf(activity.getContentResolver());
        resolver.setCursor(uri, new org.robolectric.fakes.BaseCursor() {
            @Override public boolean moveToFirst() { return true; }
            @Override public int getColumnIndex(String name) {
                return android.provider.OpenableColumns.DISPLAY_NAME.equals(name) ? 0 : -1;
            }
            @Override public String getString(int index) { return "Kıyı.TERTAP"; }
            @Override public boolean isNull(int index) { return false; }
            @Override public void close() {}
        });
        assertEquals("Kıyı.TERTAP", TertapAndroidBridge.resolveDisplayName(activity, uri));
        TertapFile file = new TertapFile(1, "opaque-74", "Kıyı", 1000L, 2000L, "",
            new TertapSettings(FontMode.BOOK), TertapDocument.fromText("İlk satır"));
        resolver.registerInputStream(uri, new java.io.ByteArrayInputStream(TertapSerializer.serialize(file)));
        assertTrue(activity.handleViewIntent(new Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/octet-stream")));
        assertEquals("opaque-74", activity.book.id);
    }

    private Uri contentUri(File file) throws Exception {
        Uri uri = Uri.parse("content://documents/" + file.getName());
        Shadows.shadowOf(activity.getContentResolver()).registerInputStream(uri, new java.io.FileInputStream(file));
        return uri;
    }

    @Test public void actionViewImportsValidTertapAndProtectsAgainstConflicts() throws Exception {
        launch();
        TertapFile external = new TertapFile(
            1,
            "ext-doc-1",
            "Dış Belge",
            1000L,
            2000L,
            "sender-phone",
            new TertapSettings(FontMode.BOOK),
            TertapDocument.fromText("Telegram'dan gelen bölüm.")
        );
        File incoming = new File(activity.getCacheDir(), "gelen.tertap");
        try (FileOutputStream out = new FileOutputStream(incoming)) {
            out.write(TertapSerializer.serialize(external));
        }

        assertFalse(activity.handleViewIntent(new Intent(Intent.ACTION_VIEW, Uri.fromFile(incoming))));
        assertFalse(activity.handleViewIntent(new Intent(Intent.ACTION_VIEW)
            .setDataAndType(Uri.parse("content://documents/other.json"), "application/json")));
        Intent viewIntent = new Intent(Intent.ACTION_VIEW, contentUri(incoming));
        assertTrue(activity.handleViewIntent(viewIntent));
        assertNotNull(activity.book);
        assertEquals("ext-doc-1", activity.book.id);
        assertEquals("Telegram'dan gelen bölüm.", activity.book.page().lines.get(0).text);

        // Now send a conflicting file with the SAME documentId and DIFFERENT content -> must import as copy!
        TertapFile conflicting = new TertapFile(
            1,
            "ext-doc-1",
            "Çakışan Belge",
            1000L,
            3000L,
            "sender-phone-2",
            new TertapSettings(FontMode.BOOK),
            TertapDocument.fromText("Farklı içerik!")
        );
        File incoming2 = new File(activity.getCacheDir(), "cakisan.tertap");
        try (FileOutputStream out = new FileOutputStream(incoming2)) {
            out.write(TertapSerializer.serialize(conflicting));
        }
        Uri opaque = Uri.parse("content://documents/1234");
        Shadows.shadowOf(activity.getContentResolver()).registerInputStream(opaque, new java.io.FileInputStream(incoming2));
        assertTrue(activity.handleViewIntent(new Intent(Intent.ACTION_VIEW)
            .setDataAndType(opaque, "application/vnd.tertap+json")));
        assertNotEquals("ext-doc-1", activity.book.id);
        assertEquals("Farklı içerik!", activity.book.page().lines.get(0).text);
        // Original book is still intact in library.
        Book original = activity.library.find("ext-doc-1");
        assertNotNull(original);
        assertEquals("Telegram'dan gelen bölüm.", original.page().lines.get(0).text);

        // Corrupt file must be rejected cleanly without crashing.
        File corrupt = new File(activity.getCacheDir(), "bozuk.tertap");
        try (FileOutputStream out = new FileOutputStream(corrupt)) {
            out.write("{broken".getBytes(StandardCharsets.UTF_8));
        }
        assertFalse(activity.handleViewIntent(new Intent(Intent.ACTION_VIEW, contentUri(corrupt))));
    }

    @Test public void backupRecoveryRestoresDamagedPrimaryOnAppLaunch() throws Exception {
        File filesDir = RuntimeEnvironment.getApplication().getFilesDir();
        TertapStorage storage = new TertapStorage(filesDir);
        TertapFile v1 = new TertapFile(
            1,
            "recover-doc",
            "Kurtarılacak Kitap",
            1000L,
            1000L,
            "dev-1",
            new TertapSettings(FontMode.BOOK),
            TertapDocument.fromText("Sağlam yedek metni.")
        );
        storage.save(v1);
        storage.save(new TertapFile(
            1,
            "recover-doc",
            "Kurtarılacak Kitap",
            1000L,
            2000L,
            "dev-1",
            new TertapSettings(FontMode.BOOK),
            TertapDocument.fromText("İkinci kayıt.")
        ));
        // Corrupt primary .tertap file.
        try (FileOutputStream out = new FileOutputStream(storage.primaryFile("recover-doc"))) {
            out.write("TRUNCATED".getBytes(StandardCharsets.UTF_8));
        }
        storage.getSessionStore().setLastDocumentId("recover-doc");

        launch();
        assertNotNull(activity.book);
        assertEquals("Kurtarılacak Kitap", activity.book.title);
        assertEquals("Sağlam yedek metni.", activity.book.page().lines.get(0).text);
    }
}
