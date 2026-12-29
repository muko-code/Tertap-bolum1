package com.tertap.core.editor

import kotlin.math.roundToInt

/** Null fields retain the original print measurements, including fractional millimetres. */
data class A5BookLayout(
    val topMm: Int? = null,
    val bottomMm: Int? = null,
    val leftMm: Int? = null,
    val rightMm: Int? = null,
    val linePercent: Int? = null,
    val mirrorMargins: Boolean = true,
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
            mirrorMargins = mirrorMargins,
            lineHeightPt = m.lineHeightPt, maxLinesPerPage = m.linesPerPage,
            footerBaselineYPt = m.pageHeightPt - minOf(28f, m.marginBottomPt * 0.42f),
        )
    }

    // Controls edit logical inner/outer values. Only the paginator swaps physical sides.
    fun value(field: Field): Float {
        val spec = printSpec()
        return when (field) {
            Field.TOP -> spec.marginTopPt
            Field.BOTTOM -> spec.marginBottomPt
            Field.LEFT -> spec.marginInnerPt
            Field.RIGHT -> spec.marginOuterPt
            Field.LINE -> return spec.lineHeightPt / spec.bodyFontSizePt
        } / A5PageMetrics.PT_PER_MM
    }

    fun step(field: Field, direction: Int): A5BookLayout {
        require(direction == 1 || direction == -1)
        if (field == Field.LINE) {
            val percent = linePercent ?: (value(field) * 20).roundToInt() * 5
            return copy(linePercent = (percent + direction * 5).coerceIn(110, 200))
        }
        val mm = (value(field).roundToInt() + direction).coerceIn(8, 35)
        return when (field) {
            Field.TOP -> copy(topMm = mm)
            Field.BOTTOM -> copy(bottomMm = mm)
            Field.LEFT -> copy(leftMm = mm)
            Field.RIGHT -> copy(rightMm = mm)
            Field.LINE -> error("Handled above")
        }
    }

    fun equalized(lastEdge: Field?): A5BookLayout {
        val mm = value(lastEdge?.takeUnless { it == Field.LINE } ?: Field.LEFT).roundToInt()
        return copy(topMm = mm, bottomMm = mm, leftMm = mm, rightMm = mm)
    }

    companion object {
        val DEFAULT = A5BookLayout()
    }
}
