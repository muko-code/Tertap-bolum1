package com.tertap.app.writer

import android.content.SharedPreferences
import com.tertap.core.editor.A5BookLayout

/** Local per-book overrides, keyed by the same stable id as the word goal. */
internal object A5Preferences {
    @JvmStatic fun key(id: String) = "a5:$id"

    @JvmStatic fun load(prefs: SharedPreferences, id: String): A5BookLayout {
        val raw = prefs.getString(key(id), null) ?: return A5BookLayout.DEFAULT
        return try {
            val parts = raw.split(',').map { if (it.isEmpty()) null else it.toInt() }
            require(parts.size == 5 || parts.size == 6)
            val mirror = if (parts.size == 5) true else when (parts[5]) {
                1 -> true
                0 -> false
                else -> return A5BookLayout.DEFAULT
            }
            A5BookLayout(parts[0], parts[1], parts[2], parts[3], parts[4], mirror)
        } catch (_: IllegalArgumentException) {
            A5BookLayout.DEFAULT
        }
    }

    fun save(prefs: SharedPreferences, id: String, layout: A5BookLayout) {
        val edit = prefs.edit()
        if (layout == A5BookLayout.DEFAULT) edit.remove(key(id))
        else with(layout) {
            edit.putString(key(id), listOf(topMm, bottomMm, leftMm, rightMm, linePercent, if (mirrorMargins) 1 else 0)
                .joinToString(",") { it?.toString().orEmpty() })
        }
        edit.apply()
    }
}
