package com.tertap.app.writer

import android.graphics.Typeface
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.tertap.app.TertapActivity
import com.tertap.core.document.RunStyle
import com.tertap.core.typography.FontMode
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowAlertDialog

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "tr", sdk = [33])
class WritingFaceTest {
    @Test fun aliasesPreserveModeCommandsAndGuide() {
        for (cmd in listOf("yazı tipi", "YAZI   TİPİ", "yazitipi", "yazı tipleri", "FONT")) {
            assertEquals("yazitipi", TertapCommandRegistry.parse(cmd).head)
        }
        assertEquals("font", TertapCommandRegistry.parse("font kitap").head)
        assertEquals("yazi", TertapCommandRegistry.parse("yazı sade").head)
        assertTrue(TertapCommandRegistry(RuntimeEnvironment.getApplication()).entriesOf(TertapCommandRegistry.Category.GORUNUM)
            .any { it.fill == "yazı tipi" })
    }

    @Test fun settingsPreserveCustomFacesUnlessBookOrTerminalIsExplicitlyChosen() {
        val controller = Robolectric.buildActivity(TertapActivity::class.java).setup()
        try {
            val activity: WriterActivity = controller.get()
            fun saveSettings(mode: FontMode? = null) {
                activity.findViewById<android.view.View>(com.tertap.app.R.id.settings_button).performClick()
                val settings = ShadowAlertDialog.getLatestAlertDialog()
                val box = (shadowOf(settings).view as ScrollView).getChildAt(0) as LinearLayout
                val controls = (0 until box.childCount).map { box.getChildAt(it) }
                assertFalse(controls.filterIsInstance<android.widget.Button>().any { it.text == "Yazı tipi" })
                val choices = controls.filterIsInstance<android.widget.RadioGroup>().first()
                assertEquals(2, choices.childCount)
                if (mode == null) {
                    controls.filterIsInstance<android.widget.SeekBar>().single().apply { progress++ }
                } else {
                    val buttons = (0 until choices.childCount).map { choices.getChildAt(it) as TextView }
                    buttons.single { it.text.startsWith(mode.id + " ") }.performClick()
                }
                settings.getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick()
                shadowOf(android.os.Looper.getMainLooper()).idle()
                assertFalse(settings.isShowing)
            }
            for (face in WritingFace.values().filterNot { it == WritingFace.DEFAULT }) {
                activity.selectWritingFace(FontMode.BOOK, face)
                saveSettings()
                assertEquals(face, activity.editorView.fontManager.face)
                assertEquals(face, WritingFace.load(activity))
            }
            for (mode in listOf(FontMode.BOOK, FontMode.TERMINAL)) {
                activity.selectWritingFace(FontMode.BOOK, WritingFace.INTER)
                saveSettings(mode)
                assertEquals(mode, activity.fontMode)
                assertEquals(WritingFace.DEFAULT, WritingFace.load(activity))
                assertEquals(WritingFace.DEFAULT, activity.editorView.fontManager.face)
            }
        } finally {
            controller.pause().stop().destroy()
        }
    }

    @Test fun dialogAppliesSelectionImmediatelyAndRestoresItAfterRestart() {
        val original = RuntimeEnvironment.getFontScale()
        RuntimeEnvironment.setFontScale(2f)
        try {
            repeat(2) { pass ->
                val controller = Robolectric.buildActivity(TertapActivity::class.java).setup()
                val activity: WriterActivity = controller.get()
                try {
                    assertTrue(activity.command(if (pass == 0) "yazı tipi" else "font"))
                    val dialog = ShadowAlertDialog.getLatestAlertDialog()
                    val list = (shadowOf(dialog).view as ScrollView).getChildAt(0) as LinearLayout
                    assertEquals(1.45f, list.resources.configuration.fontScale, .001f)
                    val rows = (0 until list.childCount).map { list.getChildAt(it) }.filterIsInstance<LinearLayout>()
                    assertEquals(WritingFace.values().map { activity.getString(it.title) },
                        rows.map { (it.getChildAt(0) as TextView).text.toString() })
                    val row = rows[WritingFace.LITERATA.ordinal]
                    assertEquals(pass == 1, row.isSelected)
                    if (pass == 0) row.performClick() else dialog.dismiss()
                    assertFalse(dialog.isShowing)
                    assertEquals(WritingFace.LITERATA, activity.editorView.fontManager.face)
                    assertEquals(WritingFace.LITERATA, WritingFace.load(activity))
                    assertFalse(activity.editorView.fontManager.supportsVariableWidth())
                    if (pass == 1) {
                        assertTrue(activity.command("font terminal"))
                        assertEquals(FontMode.TERMINAL, activity.fontMode)
                        assertTrue(activity.command("yazı kitap"))
                        assertEquals(WritingFace.DEFAULT, WritingFace.load(activity))
                    }
                } finally {
                    controller.pause().stop().destroy()
                }
            }
        } finally {
            RuntimeEnvironment.setFontScale(original)
        }
    }

    @Test @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(sdk = [28, 33])
    fun commandInputHintAndFeedbackRemainBold() {
        val controller = Robolectric.buildActivity(TertapActivity::class.java).setup()
        try {
            val activity: WriterActivity = controller.get()
            val bar = activity.bar
            bar.pager.setCurrentItem(1, false)
            bar.refreshSuggestions("yaz")
            bar.applyColors()
            for (view in listOf(bar.input, bar.feedbackView, bar.hintOverlay, bar.promptPrefix,
                bar.suggestionRow.getChildAt(0) as TextView)) {
                assertTrue("Expected bold text in " + view.javaClass.simpleName + " " + view.id, view.typeface.isBold)
            }
        } finally {
            controller.pause().stop().destroy()
        }
    }

    @Test @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun everyBundledStyleSupportsTurkishAndMatchesPrintMeasurements() {
        val app = RuntimeEnvironment.getApplication()
        val sample = "çÇğĞıİöÖşŞüÜ ABCxyz"
        val widths = mutableSetOf<Float>()
        for (face in WritingFace.values()) {
            val manager = TertapFontManager(app, face)
            assertTrue(manager.hasBookFonts())
            val renderer = A5PageRenderer(app, face)
            for (style in RunStyle.values()) {
                val png = renderer.measurer.paintFor(style, 15f)
                val pdf = renderer.pdfMeasurer.paintFor(style, 15f)
                for (letter in sample.filterNot { it.isWhitespace() }) {
                    assertTrue(pdf.hasGlyph(letter.toString()))
                    assertTrue(png.hasGlyph(letter.toString()))
                }
                assertNotEquals(Typeface.SERIF, pdf.typeface)
                assertEquals(pdf.measureText(sample), png.measureText(sample), 0.1f)
                if (style == RunStyle.NORMAL) widths.add(pdf.measureText(sample))
            }
        }
        assertEquals(WritingFace.values().size, widths.size)
        assertEquals("'wght' 700, 'opsz' 14.0", WritingFace.INTER.variation(10f, 700f))
        assertEquals("'wght' 400", WritingFace.MONO.variation(12f, 400f))
    }
}
