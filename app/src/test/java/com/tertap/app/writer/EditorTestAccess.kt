@file:JvmName("EditorTestAccess")

package com.tertap.app.writer

// Kotlin resolves the internal getter for the current variant (debug or release).
internal fun activeMeasurer(editor: TertapEditorView) = editor.activeMeasurer
