package com.tertap.app.writer

import com.tertap.app.R
import android.content.Context
import android.graphics.Typeface
import com.tertap.core.document.RunStyle
import com.tertap.core.typography.TertapTypography

/** Local book typeface, independent of document format and legacy terminal mode. */
enum class WritingFace(
    @get:androidx.annotation.StringRes val title: Int,
    @get:androidx.annotation.StringRes val description: Int,
    private val file: String,
    val fallback: Typeface, private val opticalRange: ClosedFloatingPointRange<Float>? = null,
) {
    DEFAULT(R.string.face_default, R.string.face_default_description, "", Typeface.SERIF),
    LITERATA(R.string.face_literata, R.string.face_literata_description, "Literata", Typeface.SERIF, 7f..72f),
    SOURCE(R.string.face_source, R.string.face_source_description, "SourceSerif4", Typeface.SERIF, 8f..60f),
    INTER(R.string.face_inter, R.string.face_inter_description, "Inter", Typeface.SANS_SERIF, 14f..32f),
    MONO(R.string.face_mono, R.string.face_mono_description, "JetBrainsMono", Typeface.MONOSPACE);

    fun asset(style: RunStyle): String = if (this == DEFAULT) TertapTypography.assetPath(style)
        else "fonts/" + file + (if (style.italic) "-Italic" else "") + ".ttf"

    fun variation(size: Float, weight: Float): String {
        val optical = opticalRange?.let { ", 'opsz' " + size.coerceIn(it) }.orEmpty()
        return "'wght' " + weight.toInt() + optical
    }

    companion object {
        const val KEY = "writingFace"
        @JvmStatic fun fromId(id: String?): WritingFace = values().firstOrNull { it.name == id } ?: DEFAULT
        @JvmStatic fun load(context: Context): WritingFace =
            fromId(context.getSharedPreferences("writer", Context.MODE_PRIVATE).getString(KEY, null))
    }
}
