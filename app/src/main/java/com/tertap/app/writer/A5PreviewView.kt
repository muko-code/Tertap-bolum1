package com.tertap.app.writer

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import com.tertap.core.editor.A5BookLayout.Field
import com.tertap.core.editor.A5Page
import com.tertap.core.editor.A5PageMetrics
import com.tertap.core.editor.A5PrintSpec
import java.util.Locale
import kotlin.math.abs

internal fun mmLabel(mm: Float): String =
    String.format(Locale.US, "%.1f", mm).removeSuffix(".0") + " mm"

internal fun lineLabel(ratio: Float): String = String.format(Locale.US, "%.2fx", ratio)

/** The measuring overlay belongs exclusively to this View. Export never receives its canvas. */
internal class A5PreviewView(
    context: Context,
    face: WritingFace,
    private val turn: (Int) -> Unit,
) : View(context) {
    private val renderer = A5PageRenderer(context, face)
    private var page: A5Page? = null
    private var spec = A5PrintSpec.PDF
    private var highlight: Field? = null
    var guides = true
        set(value) { field = value; invalidate() }

    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val label = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.MONOSPACE
        textSize = 12f
        textAlign = Paint.Align.CENTER
    }
    private val threshold = ViewConfiguration.get(context).scaledTouchSlop * 3
    private var startX = 0f
    private var startY = 0f

    fun show(sheet: A5Page, geometry: A5PrintSpec, edge: Field?) {
        page = sheet
        spec = geometry
        highlight = if (geometry.mirrorMargins && !sheet.isRecto) when (edge) {
            Field.LEFT -> Field.RIGHT
            Field.RIGHT -> Field.LEFT
            else -> edge
        } else edge
        invalidate()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                startX = event.x
                startY = event.y
            }
            MotionEvent.ACTION_UP -> {
                val dx = event.x - startX
                if (abs(dx) > threshold && abs(dx) > abs(event.y - startY)) {
                    turn(if (dx < 0) 1 else -1)
                } else performClick()
            }
        }
        return true
    }

    override fun performClick(): Boolean = super.performClick()

    override fun onDraw(canvas: Canvas) {
        val sheet = page ?: return
        val scale = minOf(width / sheet.widthPt, height / sheet.heightPt)
        if (scale <= 0f) return
        canvas.save()
        canvas.translate((width - sheet.widthPt * scale) / 2, (height - sheet.heightPt * scale) / 2)
        canvas.scale(scale, scale)
        canvas.clipRect(0f, 0f, sheet.widthPt, sheet.heightPt)
        renderer.drawBodyPage(canvas, sheet, spec)
        if (guides) drawGuides(canvas, sheet)
        canvas.restore()
    }

    private fun drawGuides(canvas: Canvas, sheet: A5Page) {
        val w = sheet.widthPt
        val h = sheet.heightPt
        val left = sheet.marginLeftPt
        val right = w - sheet.marginRightPt
        val top = sheet.marginTopPt
        val bottom = h - sheet.marginBottomPt
        stroke.color = 0xffaaaaaa.toInt()
        stroke.strokeWidth = 0.8f
        canvas.drawRect(left, top, right, bottom, stroke)

        fun measure(edge: Field, x: Float, y: Float, length: Float, vertical: Boolean,
                    labelX: Float, labelY: Float, text: String = mmLabel(length / A5PageMetrics.PT_PER_MM)) {
            val selected = edge == highlight
            stroke.color = if (selected) 0xff186e85.toInt() else 0xff777777.toInt()
            stroke.strokeWidth = if (selected) 1.8f else 1.1f
            label.color = if (selected) stroke.color else Color.DKGRAY
            canvas.save()
            canvas.translate(x, y)
            if (vertical) canvas.rotate(90f)
            canvas.drawLine(0f, 0f, length, 0f, stroke)
            for (dy in listOf(-3f, 3f)) {
                canvas.drawLine(0f, 0f, 4f, dy, stroke)
                canvas.drawLine(length, 0f, length - 4f, dy, stroke)
            }
            canvas.restore()
            // Never obscure a word or the page number, even at the 8 mm limit.
            if (!vertical && label.measureText(text) + 4f > length) {
                canvas.drawText(text.removeSuffix(" mm"), labelX, labelY, label)
                canvas.drawText("mm", labelX, labelY + 13f, label)
            } else if (edge == Field.LINE && labelX + label.measureText(text) / 2 > w - 2f) {
                canvas.save()
                val below = y + length < h - 48f && y + length !in (h / 2 - 48f)..(h / 2)
                val center = if (below) y + length + 24f else y - 24f
                canvas.translate((right + w) / 2, center)
                canvas.rotate(90f)
                canvas.drawText(text, 0f, 4f, label)
                canvas.restore()
            } else {
                canvas.drawText(text, labelX, labelY, label)
            }
        }

        measure(Field.TOP, w * .40f, 0f, top, true, w * .50f, top / 2 + 4f)
        measure(Field.BOTTOM, w * .65f, bottom, h - bottom, true, w * .75f, (bottom + h) / 2 + 4f)
        measure(Field.LEFT, 0f, h / 2, left, false, left / 2, h / 2 + 16f)
        measure(Field.RIGHT, right, h / 2, w - right, false, (right + w) / 2, h / 2 + 16f)

        // Use a pair of adjacent body lines, or the baseline grid on sparse pages.
        val pair = sheet.lines.asSequence().zipWithNext().firstOrNull { (a, b) ->
            a.headingLevel == 0 && b.headingLevel == 0 && b.slotIndex == a.slotIndex + 1 &&
                abs(a.visualLine.baselineYPt - h / 2) > 55f
        }
        val first = pair?.first?.visualLine?.baselineYPt ?: (top + spec.lineHeightPt)
        val last = pair?.second?.visualLine?.baselineYPt ?: (first + spec.lineHeightPt)
        measure(Field.LINE, right + minOf(8f, (w - right) / 2), first, last - first, true,
            right + 32f, (first + last) / 2 + 4f, lineLabel(spec.lineHeightPt / spec.bodyFontSizePt))
    }
}
