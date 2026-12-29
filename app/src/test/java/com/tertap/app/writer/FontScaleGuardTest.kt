package com.tertap.app.writer

import android.content.res.Configuration
import android.text.TextUtils
import android.view.View
import android.widget.Button
import android.widget.TextView
import com.tertap.app.R
import com.tertap.app.TertapActivity
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class FontScaleGuardTest {
    @Test fun scaleLimitsPreserveIntermediateSizesAndLeaveSourceAlone() {
        for ((input, expected) in listOf(0.75f to 0.90f, 0.90f to 0.90f, 1f to 1f,
                1.15f to 1.15f, 1.25f to 1.25f, 1.30f to 1.30f, 1.35f to 1.35f,
                1.45f to 1.45f, 1.50f to 1.45f,
                1.7f to 1.45f, 2f to 1.45f)) {
            val system = Configuration().apply { fontScale = input }
            assertEquals(expected, FontScaleGuard.overrides(system).fontScale, 0f)
            assertEquals(input, system.fontScale, 0f)
        }
    }

    @Test @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    fun narrowActionsFitOneLineAtMaximumScale() {
        val app = RuntimeEnvironment.getApplication()
        val context = app.createConfigurationContext(Configuration().apply { fontScale = 1.45f })
        val width = (60 * context.resources.displayMetrics.density).toInt()
        val height = (44 * context.resources.displayMetrics.density).toInt()
        for (title in listOf("<- GERİ", "TAM KAPAT", "SİL", "EKLE", "GÖNDER (1)",
                "BİLGİ", "PAYLAŞ", "TAŞI", "YENİDEN ADLANDIR")) {
            val button = Button(context).apply {
                text = title
                typeface = android.graphics.Typeface.create(android.graphics.Typeface.MONOSPACE, 1)
                textSize = 12f
                setAllCaps(false)
                setPadding(0, 0, 0, 0)
            }
            FontScaleGuard.fitAction(button)
            button.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY))
            button.layout(0, 0, width, height)
            assertEquals(title, 1, button.lineCount)
            assertEquals(title, 0, button.layout.getEllipsisCount(0))
            assertTrue(title, button.paint.measureText(title) <= width)
        }
    }

    @Test fun boldWeightIsNeutralizedOnAndroid12AndLater() {
        val source = Configuration().apply { fontWeightAdjustment = 300 }
        assertEquals(0, FontScaleGuard.overrides(source).fontWeightAdjustment)
        assertEquals(300, source.fontWeightAdjustment)
    }

    @Test @Config(sdk = [28])
    fun olderAndroidClampsWithoutWeightApi() {
        val system = Configuration().apply { fontScale = 2f }
        assertEquals(1.45f, FontScaleGuard.overrides(system).fontScale, 0f)
    }

    @Test @Config(qualifiers = "w320dp-h640dp-mdpi")
    fun activitySurfacesUseBoundedScaleAndEditorRetainsItsOwnSize() {
        val oldScale = RuntimeEnvironment.getFontScale()
        try {
            RuntimeEnvironment.setFontScale(2f)
            val controller = Robolectric.buildActivity(TertapActivity::class.java).setup()
            val activity: WriterActivity = controller.get()
            try {
                assertTrue(activity.application is TertapApplication)
                activity.showCommandGuide()
                for (view in listOf(activity.form(), activity.activeGuideSheet.titleView(),
                        activity.findViewById<View>(R.id.left_drawer), activity.drawerPanel,
                        activity.editorView.selectionActionBar.copyButton)) {
                    assertEquals(1.45f, view.resources.configuration.fontScale, 0.001f)
                    assertEquals(0, view.resources.configuration.fontWeightAdjustment)
                }
                activity.activeGuideSheet.dismiss()
                activity.drawerPanel.show(null, Shelves.OTHER)
                val close = activity.drawerPanel.getChildAt(1) as Button
                assertEquals(1, close.maxLines)
                assertEquals(TextUtils.TruncateAt.END, close.ellipsize)
                assertEquals(1, activity.findViewById<TextView>(R.id.writer_status).maxLines)
                val density = activity.resources.displayMetrics.density
                assertEquals(14f * density, activity.bar.input.textSize, 0.1f)
                for (pt in listOf(12f, 26f)) {
                    activity.editorView.applyLiveFontSize(pt, -1f, true)
                    assertEquals(pt * density, activity.editorView.layoutConfig.bodyFontSize, 0.01f)
                }
            } finally {
                controller.pause().stop().destroy()
            }
        } finally {
            RuntimeEnvironment.setFontScale(oldScale)
        }
    }
}
