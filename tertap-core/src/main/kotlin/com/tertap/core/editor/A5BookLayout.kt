package com.tertap.core.editor

import kotlin.math.roundToInt

/** Null fields retain the original print measurements, including fractional millimetres. */
data class A5BookLayout(
    val topMm: Int? = null,
    val bottomMm: Int? = null,
    val leftMm: Int? = null,
    val rightMm: Int? = null,
    val linePercent: Int? = null,
) {
    enum class Field { TOP, BOTTOM, LEFT, RIGHT, LINE }

    init {
        require(listOfNotNull(topMm, bottomMm, leftMm, rightMm).all { it in 8..35 })
        require(linePercent == null || (linePercent in 110..200 && linePercent % 5 == 0))
    }

    fun printSpec(): A5PrintSpec {
        if (this == DEFAULT) return A5PrintSpec.PDF
        val m = A5PageMetrics.forBook(this)
        return A5PrintSpec.PDF.copy(
            marginTopPt = m.marginTopPt, marginBottomPt = m.marginBottomPt,
            marginInnerPt = m.marginLeftPt, marginOuterPt = m.marginRightPt,
            mirrorMargins = leftMm == null && rightMm == null,
            lineHeightPt = m.lineHeightPt, maxLinesPerPage = m.linesPerPage,
            footerBaselineYPt = m.pageHeightPt - minOf(28f, m.marginBottomPt * 0.42f),
        )
    }

    fun value(field: Field, page: Int): Float {
        val spec = printSpec()
        return when (field) {
            Field.TOP -> spec.marginTopPt
            Field.BOTTOM -> spec.marginBottomPt
            Field.LEFT -> spec.leftMarginForPage(page)
            Field.RIGHT -> spec.rightMarginForPage(page)
            Field.LINE -> return spec.lineHeightPt / spec.bodyFontSizePt
        } / A5PageMetrics.PT_PER_MM
    }

    fun step(field: Field, direction: Int, page: Int): A5BookLayout {
        require(direction == 1 || direction == -1)
        if (field == Field.LINE) {
            val percent = linePercent ?: (value(field, page) * 20).roundToInt() * 5
            return copy(linePercent = (percent + direction * 5).coerceIn(110, 200))
        }
        val mm = (value(field, page).roundToInt() + direction).coerceIn(8, 35)
        // On a verso page freeze the opposite side before switching to absolute left/right.
        val verso = printSpec().mirrorMargins && page % 2 == 0
        return when (field) {
            Field.TOP -> copy(topMm = mm)
            Field.BOTTOM -> copy(bottomMm = mm)
            Field.LEFT -> copy(leftMm = mm, rightMm = if (verso) value(Field.RIGHT, page).roundToInt() else rightMm)
            Field.RIGHT -> copy(rightMm = mm, leftMm = if (verso) value(Field.LEFT, page).roundToInt() else leftMm)
            Field.LINE -> error("Handled above")
        }
    }

    fun equalized(lastEdge: Field?, page: Int): A5BookLayout {
        val mm = value(lastEdge?.takeUnless { it == Field.LINE } ?: Field.LEFT, page).roundToInt()
        return copy(topMm = mm, bottomMm = mm, leftMm = mm, rightMm = mm)
    }

    companion object {
        val DEFAULT = A5BookLayout()
    }
}
