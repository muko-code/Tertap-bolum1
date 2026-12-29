package com.tertap.app.writer

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.MotionEvent
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.EditText
import android.widget.TextView
import androidx.core.view.descendants
import com.tertap.app.TertapActivity
import com.tertap.core.editor.A5BookLayout
import com.tertap.core.editor.A5PrintSpec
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
import org.robolectric.annotation.GraphicsMode
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], qualifiers = "tr")
class A5SettingsTest {
    private lateinit var controller: ActivityController<TertapActivity>
    private lateinit var owner: WriterActivity

    @Before fun start() {
        RuntimeEnvironment.getApplication().getSharedPreferences("writer", 0)
            .edit().clear().putBoolean("guideSeen", true).putString(AppLanguage.KEY, "en").commit()
        controller = Robolectric.buildActivity(TertapActivity::class.java).setup()
        owner = controller.get()
        assertTrue(owner.command("new Lake"))
    }

    @After fun stop() {
        controller.pause().stop().destroy()
    }

    @Test fun settingsFollowIdAndAreSharedByBothPrintEngines() {
        val first = Book("Lake")
        val second = Book("Lake")
        val prefs = owner.prefs
        prefs.edit().putString(A5Preferences.key(first.id), "10,14,19,12,155").apply()
        assertEquals(A5BookLayout(10, 14, 19, 12, 155, true), A5Preferences.load(prefs, first.id))
        val custom = A5BookLayout(10, 14, 19, 12, 155)
        A5Preferences.save(prefs, first.id, custom)
        first.title = "Updated"
        val input = owner.captureBookExportSnapshot(first.snapshot())
        assertEquals(custom, input.layout)
        val renderer = A5PageRenderer(owner)
        assertEquals(custom.printSpec(), renderer.paginatePdf(input).spec)
        assertEquals(custom.printSpec(), renderer.paginate(input).spec)
        val legacy = owner.captureBookExportSnapshot(second)
        assertEquals(A5PrintSpec.PDF, renderer.paginatePdf(legacy).spec)
        assertEquals(A5PrintSpec.DEFAULT, renderer.paginate(legacy).spec)
        prefs.edit().putString(A5Preferences.key(second.id), "1,2,3,4,90").apply()
        assertEquals(A5BookLayout.DEFAULT, A5Preferences.load(prefs, second.id))
        owner.library.shelves.forget(first)
        assertFalse(prefs.contains(A5Preferences.key(first.id)))
    }

    @Test fun commandValidatesPageAndUsesEnglishControlsOnTurkishDevice() {
        val entry = owner.commands.entries().single { it.fill == "a5 " }
        assertEquals("a5 (Page)", entry.display)
        assertEquals("Open A5 page settings and preview", entry.description)
        for (input in listOf("a5 0", "a5 -2", "a5 xyz", "a5 2147483648")) {
            assertFalse(owner.command(input))
            assertEquals("Invalid A5 page", owner.lastFeedback())
        }
        assertTrue(owner.command("A5 1"))
        val dialog = owner.activeA5
        val root = dialog.window!!.decorView as ViewGroup
        assertFalse(root.descendants.any { it is EditText })
        assertTrue(dialog.window!!.attributes.flags and WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM != 0)
        val labels = root.descendants.filterIsInstance<TextView>().toList()
        fun button(text: String) = labels.single { it.text.toString() == text }
        for (name in listOf("Book page settings", "GUIDES", "INNER", "OUTER", "MIRROR MARGINS", "LINE", "< PREV", "NEXT >")) {
            val label = button(name)
            assertNull(label.transformationMethod)
        }
        await { button("PNG").isEnabled }
        assertTrue(labels.any { it.text.startsWith("A5 1/1 ") })
        button("MIRROR MARGINS").performClick()
        assertFalse(A5Preferences.load(owner.prefs, owner.book.id).mirrorMargins)
        button("LEFT")
        button("RIGHT")
        button("Mirror margins off")
        button("MIRROR MARGINS").performClick()
        button("Mirror margins on")
        assertTrue(A5Preferences.load(owner.prefs, owner.book.id).mirrorMargins)
        val preview = root.descendants.filterIsInstance<A5PreviewView>().single()
        button("GUIDES").performClick()
        assertFalse(preview.guides)
        labels.single { it.contentDescription == "OUTER +" }.performClick()
        labels.single { it.contentDescription == "LINE +" }.performClick()
        button("EQUAL").performClick()
        assertEquals(A5BookLayout(14, 14, 14, 14, 145), A5Preferences.load(owner.prefs, owner.book.id))
        button("RESET").performClick()
        assertFalse(owner.prefs.contains(A5Preferences.key(owner.book.id)))
        button("[ESC]").performClick()
        assertFalse(dialog.isShowing)
        assertTrue(owner.command("a5 2"))
        await { owner.activeA5 == null }
        assertEquals("Invalid A5 page", owner.lastFeedback())
    }

    @Test @Config(sdk = [33]) @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun previewTurnsRealSheetsWithoutChangingTheEditorAndGuidesAreViewOnly() {
        val book = Book("Second book")
        repeat(70) { book.page().lines.add(Book.Paragraph("One quiet evening by the sea.")) }
        val original = owner.book
        A5Preferences.save(owner.prefs, book.id, A5BookLayout(8, 8, 8, 8, 170))
        owner.openA5(book, 2)
        val root = owner.activeA5.window!!.decorView as ViewGroup
        val labels = root.descendants.filterIsInstance<TextView>().toList()
        val preview = root.descendants.filterIsInstance<A5PreviewView>().single()
        await { labels.any { it.text.startsWith("A5 2/3 (Left)") } }
        labels.single { it.text.toString() == "NEXT >" }.performClick()
        assertTrue(labels.any { it.text.startsWith("A5 3/3 (Right)") })
        for ((action, x) in listOf(MotionEvent.ACTION_DOWN to 12f, MotionEvent.ACTION_UP to 350f)) {
            val event = MotionEvent.obtain(0, 50, action, x, 150f, 0)
            preview.dispatchTouchEvent(event)
            event.recycle()
        }
        assertTrue(labels.any { it.text.startsWith("A5 2/3 (Left)") })
        assertSame(original, owner.book)
        assertEquals(0, book.lastPageIndex)
        val renderer = A5PageRenderer(owner)
        val output = renderer.paginatePdf(owner.captureBookExportSnapshot(book))
        fun bitmap() = Bitmap.createBitmap(420, 595, Bitmap.Config.ARGB_8888)
        val clean = bitmap()
        renderer.drawBodyPage(Canvas(clean), output.pages[1], output.spec)
        val shown = bitmap()
        preview.layout(0, 0, 420, 595)
        preview.draw(Canvas(shown))
        assertFalse(clean.sameAs(shown))
        // Even with 8 mm margins, no guide or measurement can mask body text.
        fun content(bitmap: Bitmap) = Bitmap.createBitmap(bitmap, 24, 24, 372, 547)
        assertTrue(content(clean).sameAs(content(shown)))
        preview.guides = false
        preview.draw(Canvas(shown))
        assertTrue(clean.sameAs(shown))
    }

    private fun await(condition: () -> Boolean) {
        val main = shadowOf(Looper.getMainLooper())
        repeat(500) {
            main.idleFor(10, TimeUnit.MILLISECONDS)
            if (condition()) return
            Thread.sleep(10)
        }
        fail("Timed out waiting for A5 pagination")
    }
}
