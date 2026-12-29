package com.tertap.app.writer

import android.os.Looper
import com.tertap.app.TertapActivity
import com.tertap.core.storage.TertapAutoSaver
import com.tertap.core.storage.TertapSerializer
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.util.ReflectionHelpers
import java.util.concurrent.CountDownLatch
import java.util.concurrent.ScheduledThreadPoolExecutor
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], qualifiers = "tr")
class SaveQueueTest {
    private lateinit var controller: ActivityController<TertapActivity>
    private lateinit var owner: WriterActivity
    private lateinit var book: Book
    private lateinit var worker: ScheduledThreadPoolExecutor

    @Before fun start() {
        RuntimeEnvironment.getApplication().getSharedPreferences("writer", 0)
            .edit().clear().putBoolean("guideSeen", true).commit()
        controller = Robolectric.buildActivity(TertapActivity::class.java).setup()
        owner = controller.get()
        book = Book("Kayıt")
        owner.open(book, -1, 0, false)
        assertTrue(owner.saves.save(book))
        worker = ReflectionHelpers.getField(owner.saves, "writer")
    }

    @After fun stop() {
        controller.pause().stop().destroy()
    }

    private fun debounce() {
        shadowOf(Looper.getMainLooper()).idleFor(TertapAutoSaver.DEFAULT_DEBOUNCE_MS, TimeUnit.MILLISECONDS)
    }

    @Test fun inFlightAutosaveThenUndoAndPreviewKeepTheLatestVersion() {
        val storage = owner.store.storage()
        val gate = CountDownLatch(1)
        worker.execute { gate.await(10, TimeUnit.SECONDS) }
        try {
            owner.editorInsert("Taslak")
            debounce()
            assertTrue(worker.queue.isNotEmpty())
            owner.editorUndo(false)
            assertEquals("", book.page().lines.single().text)
        } finally {
            gate.countDown()
        }
        owner.openA5(book, 1)
        assertTrue(owner.activeA5.isShowing)
        val primary = TertapSerializer.deserialize(storage.primaryFile(book.id).readBytes())
        val backup = TertapSerializer.deserialize(storage.backupFile(book.id).readBytes())
        assertEquals("", primary.document.text())
        assertEquals("Taslak", backup.document.text())
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(primary.updatedAt, book.updatedAt)
        assertEquals(0, owner.store.sessions().sessionFor(book.id)!!.cursorOffset)
    }

    @Test fun unchangedAutosaveDoesNotRotateBackupAndPauseFlushesPendingEdits() {
        val storage = owner.store.storage()
        val before = book.updatedAt
        owner.saves.dirty()
        debounce()
        worker.submit {}.get(10, TimeUnit.SECONDS)
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(before, book.updatedAt)
        assertFalse(storage.backupFile(book.id).exists())
        owner.editorInsert("Son değişiklik")
        controller.pause()
        val disk = TertapSerializer.deserialize(storage.primaryFile(book.id).readBytes())
        assertEquals("Son değişiklik", disk.document.text())
        assertEquals(disk.updatedAt, book.updatedAt)
        controller.resume()
    }
}
