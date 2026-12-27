package com.tertap.app.writer

import android.graphics.Paint
import android.graphics.Typeface
import com.tertap.core.document.RunStyle
import com.tertap.core.document.StyledParagraph
import com.tertap.core.editor.A5SourceParagraph
import com.tertap.core.editor.PositionedRun
import com.tertap.core.typography.FontMode
import com.tertap.core.typography.FontState
import com.tertap.core.typography.TertapTypography
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PdfTypographyTest {
    @Test fun printPaintUsesBundledFacesAndTurkishGlyphs() {
        val app = RuntimeEnvironment.getApplication()
        val renderer = A5PageRenderer(app)
        val letters = "iğĞşŞıİöÖüÜçÇ"
        val state = FontState(mode = FontMode.BOOK, sizeSp = 10.5f, darkTheme = false)
        for (style in RunStyle.values()) {
            val paint = renderer.pdfMeasurer.paintFor(style, 10.5f)
            val axes = state.axes(style, 10.5f)
            val expected = Typeface.Builder(app.assets, TertapTypography.assetPath(style))
                .setFontVariationSettings(axes.toVariationSettings())
                .setWeight(axes.wght.toInt()).setItalic(style.italic).build()
            assertNotNull(expected)
            assertNotEquals(Typeface.SERIF, paint.typeface)
            assertTrue(paint.isSubpixelText && paint.isLinearText)
            assertEquals("'locl' 0, 'liga' 0", paint.fontFeatureSettings)
            assertNull(renderer.measurer.paintFor(style, 10.5f).fontFeatureSettings)
            val reference = Paint(paint).apply { typeface = expected }
            for (ch in letters) {
                assertTrue("$style $ch", paint.hasGlyph(ch.toString()))
                assertEquals(reference.measureText(ch.toString()), paint.measureText(ch.toString()), 0.01f)
            }
        }
    }

    @Test fun onlyAdjacentSameStyleWordFragmentsAreJoined() {
        val renderer = A5PageRenderer(RuntimeEnvironment.getApplication())
        fun run(i: Int, j: Int, x: Float) =
            PositionedRun(i, j, i, j, RunStyle.NORMAL, 10.5f, x, 22f, (j-i)*5f)
        val word = "yapıyorsun açılırken"
        val parts = listOf(run(0,3,1f), run(3,5,16f), run(5,10,26f), run(10,11,51f),
            run(11,13,56f), run(13,20,66f).copy(style = RunStyle.BOLD))
        assertEquals(listOf(run(0,10,1f)) + parts.drop(3), renderer.pdfRuns(word, parts))
        val gap = listOf(parts.first(), parts[1].copy(xPt = 17f))
        assertEquals(gap, renderer.pdfRuns(word, gap))
    }

    @Test fun realJustifiedLinesRetainTheirTextAndWordOrigins() {
        val renderer = A5PageRenderer(RuntimeEnvironment.getApplication())
        val text = "yapıyorsun veremiyorum açılırken yapay sekmeler ".repeat(8).trim()
        val result = renderer.paginate(A5BookExportSnapshot("", "",
            listOf(A5SourceParagraph(StyledParagraph.plain(text))), 0, true, true))
        var joined = false
        for (placed in result.pages.flatMap { it.lines }) {
            val original = placed.visualLine.runs
            val runs = renderer.pdfRuns(placed.paragraphText, original)
            if (runs.size < original.size) joined = true
            fun content(list: List<PositionedRun>) = list.joinToString("") {
                placed.paragraphText.substring(it.startInParagraph, it.endInParagraph)
            }
            assertEquals(content(original), content(runs))
            for (run in runs) {
                assertEquals(original.first { it.startInParagraph == run.startInParagraph }.xPt, run.xPt)
            }
        }
        assertTrue("Expected possible hyphenation points within unbroken words", joined)
    }
}
