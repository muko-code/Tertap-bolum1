package com.tertap.app.writer

import android.content.Context
import android.graphics.Typeface
import com.tertap.core.document.RunStyle
import com.tertap.core.typography.TertapTypography

/** Local book typeface, independent of document format and legacy terminal mode. */
enum class WritingFace(
    val title: String, val description: String, private val file: String,
    val fallback: Typeface, private val opticalRange: ClosedFloatingPointRange<Float>? = null,
) {
    DEFAULT("Varsayılan", "Roboto Serif - Tertap kitap yazısı", "", Typeface.SERIF),
    LITERATA("Literata", "Kitap serifi - uzun metinler için", "Literata", Typeface.SERIF, 7f..72f),
    SOURCE("Source Serif 4", "Klasik serif - roman ve öykü için", "SourceSerif4", Typeface.SERIF, 8f..60f),
    INTER("Inter", "Sade ve tırnaksız - kısa notlar için", "Inter", Typeface.SANS_SERIF, 14f..32f),
    MONO("JetBrains Mono", "Sabit genişlik - daktilo görünümü", "JetBrainsMono", Typeface.MONOSPACE);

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
