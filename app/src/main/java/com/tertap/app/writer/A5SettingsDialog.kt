package com.tertap.app.writer

import android.app.Dialog
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.RippleDrawable
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.LinearLayout.LayoutParams
import android.widget.TextView
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.PaintCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.widget.doAfterTextChanged
import com.tertap.app.R
import com.tertap.core.editor.A5BookLayout
import com.tertap.core.editor.A5BookLayout.Field
import com.tertap.core.editor.A5PaginationResult
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** A keyboard-free print workspace. The editor and its page numbering are left untouched. */
internal class A5SettingsDialog(
    private val owner: WriterActivity,
    private val book: Book,
    private var page: Int,
) : Dialog(owner, R.style.TertapGuideSheet) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val lock = Mutex()
    private var pending: Job? = null
    private val snapshot = owner.captureBookExportSnapshot(book)
    private val face = owner.fonts.face
    private val paginator by lazy { A5PageRenderer(owner, face) }
    private var layout = snapshot.layout
    private var lastEdge: Field? = null
    private var result: A5PaginationResult? = null
    private var initialized = false
    private var exporting = false

    private val locale = AppLanguage.locale(owner)
    private val surface = owner.colors.value(3)
    private val ink = owner.colors.value(4).let {
        if (ColorUtils.calculateContrast(it, surface) >= 4.5) it
        else if (ColorUtils.calculateLuminance(surface) > .179) Color.BLACK else Color.WHITE
    }
    private val light = ColorUtils.calculateLuminance(surface) > .5
    private val keyColor = ColorUtils.blendARGB(surface, ink, .12f)
    private val short = context.resources.configuration.screenHeightDp < 500
    private val rowHeight = owner.dp(if (short) 32 else 46)
    private val preview = A5PreviewView(owner, face, ::turn)
    private val counter = label("", 12)
    private val status = label("", 12)
    private val previous = key(text(R.string.key_previous)) { turn(-1) }
    private val next = key(text(R.string.key_next)) { turn(1) }
    private val pdf = key("PDF") { export(true) }
    private val png = key("PNG") { export(false) }
    private val values = mutableMapOf<Field, TextView>()
    private val mirror = key(text(R.string.a5_mirror)) {
        val enabled = !layout.mirrorMargins
        update(layout.copy(mirrorMargins = enabled),
            if (enabled) R.string.a5_mirror_on else R.string.a5_mirror_off)
    }
    private val captions = mutableMapOf<Field, TextView>()
    private val controls = mutableListOf<View>()

    init {
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(surface)
        }
        val header = LinearLayout(context)
        header.cell(label(text(R.string.a5_title), 17).apply {
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
            setPadding(owner.dp(8), 0, 0, 0)
        }, 4f)
        header.cell(key(text(R.string.esc)) { dismiss() })
        root.addView(header, MATCH_PARENT, rowHeight)

        val info = LinearLayout(context)
        val path = "~/" + book.title.lowercase(locale).replace(' ', '-')
        info.cell(label(path, 12).apply {
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
            setPadding(owner.dp(8), 0, 0, 0)
        })
        info.cell(counter, 1.4f)
        root.addView(info, MATCH_PARENT, owner.dp(if (short) 18 else 26))
        root.addView(preview, LayoutParams(MATCH_PARENT, 0, 1f).apply {
            setMargins(owner.dp(6), owner.dp(4), owner.dp(6), 0)
        })
        val feedback = LinearLayout(context)
        feedback.cell(status, 1.7f)
        feedback.cell(mirror)
        controls.add(mirror)
        root.addView(feedback, MATCH_PARENT, owner.dp(if (short) 30 else 42))

        val actions = LinearLayout(context)
        actions.cell(previous, 1.2f)
        actions.cell(next, 1.2f)
        actions.cell(key(text(R.string.a5_guides)) {
            preview.guides = !preview.guides
            select(it, preview.guides)
        }.also { select(it, preview.guides) }, 1.5f)
        actions.cell(pdf)
        actions.cell(png)
        root.addView(actions, MATCH_PARENT, rowHeight)

        fun row(left: View, right: View) {
            val row = LinearLayout(context)
            row.cell(left)
            row.cell(right)
            root.addView(row, MATCH_PARENT, rowHeight)
        }
        row(stepper(Field.TOP, R.string.a5_top), stepper(Field.BOTTOM, R.string.a5_bottom))
        row(stepper(Field.LEFT, R.string.a5_left), stepper(Field.RIGHT, R.string.a5_right))
        val tools = LinearLayout(context)
        tools.cell(key(text(R.string.a5_equal)) {
            update(layout.equalized(lastEdge), R.string.a5_equalized)
        })
        tools.cell(key(text(R.string.a5_reset)) {
            lastEdge = null
            update(A5BookLayout.DEFAULT, R.string.a5_restored)
        })
        controls.add(tools.getChildAt(0))
        controls.add(tools.getChildAt(1))
        row(stepper(Field.LINE, R.string.a5_line), tools)
        setContentView(root)
        window?.let { w ->
            WindowCompat.setDecorFitsSystemWindows(w, false)
            w.setLayout(MATCH_PARENT, MATCH_PARENT)
            w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN)
            w.addFlags(WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM)
            val bars = WindowCompat.getInsetsController(w, root)
            bars.isAppearanceLightStatusBars = light
            bars.isAppearanceLightNavigationBars = light
        }
        ViewCompat.setOnApplyWindowInsetsListener(root) { view, insets ->
            val safe = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            view.setPadding(safe.left, safe.top, safe.right, safe.bottom)
            insets
        }
        setOnKeyListener { _, code, event ->
            if (code != KeyEvent.KEYCODE_ESCAPE) false else {
                if (event.action == KeyEvent.ACTION_UP) dismiss()
                true
            }
        }
    }

    override fun onStart() {
        super.onStart()
        owner.hideKeyboard()
        if (pending == null) reflow(initial = true)
    }

    override fun dismiss() {
        scope.cancel()
        super.dismiss()
    }

    private fun text(id: Int) = owner.getString(id)

    private fun LinearLayout.cell(view: View, weight: Float = 1f) {
        addView(view, LayoutParams(0, MATCH_PARENT, weight).apply { setMargins(1, 1, 1, 1) })
    }

    private fun label(value: String, size: Int) = TextView(context).apply {
        setAllCaps(false)
        textLocale = locale
        typeface = Typeface.MONOSPACE
        textSize = size.toFloat()
        text = value
        gravity = Gravity.CENTER
        setTextColor(ink)
        FontScaleGuard.fitAction(this)
    }

    private fun key(value: String, click: (TextView) -> Unit) = label(value, 14).apply {
        background = RippleDrawable(ColorStateList.valueOf(ColorUtils.setAlphaComponent(ink, 60)),
            ColorDrawable(keyColor), null)
        setOnClickListener { click(this) }
        isFocusable = true
        accessibilityDelegate = object : View.AccessibilityDelegate() {
            override fun onInitializeAccessibilityNodeInfo(host: View, info: android.view.accessibility.AccessibilityNodeInfo) {
                super.onInitializeAccessibilityNodeInfo(host, info)
                info.className = android.widget.Button::class.java.name
            }
        }
    }

    private fun select(view: TextView, active: Boolean) {
        view.isSelected = active
        view.setTextColor(if (active) surface else ink)
        view.setBackgroundColor(if (active) ink else keyColor)
    }

    private fun stepper(field: Field, name: Int) = LinearLayout(context).apply {
        val caption = label(owner.getString(name), 12)
        captions[field] = caption
        fun adjust(sign: String, direction: Int) = key(sign) {
            val changed = layout.step(field, direction)
            if (changed != layout) {
                if (field != Field.LINE) lastEdge = field
                update(changed, R.string.a5_saved)
            }
        }.also {
            val button = it
            button.contentDescription = caption.text.toString() + " " + sign
            caption.doAfterTextChanged { button.contentDescription = it.toString() + " " + sign }
            controls.add(it)
        }
        cell(caption, 1.3f)
        cell(adjust("-", -1))
        cell(label("", 12).also { values[field] = it }, 1.5f)
        cell(adjust("+", 1))
    }

    private fun update(newLayout: A5BookLayout, message: Int) {
        layout = newLayout
        A5Preferences.save(owner.prefs, book.id, layout)
        status.setText(message)
        reflow(initial = false)
    }

    private fun reflow(initial: Boolean) {
        pending?.cancel()
        val input = snapshot.copy(layout = layout)
        result = null
        counter.text = "A5 ..."
        refresh()
        pending = scope.launch {
            try {
                if (!initial) delay(90)
                val pages = withContext(Dispatchers.Default) {
                    lock.withLock {
                        ensureActive()
                        paginator.paginatePdf(input) { ensureActive() }
                    }
                }
                if (initial && pages.bodyPage(page) == null) {
                    owner.feedback(text(R.string.a5_invalid), true)
                    dismiss()
                    return@launch
                }
                page = page.coerceIn(1, pages.bodyPageCount)
                initialized = true
                result = pages
                refresh()
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (error: Exception) {
                android.util.Log.e("Tertap", "A5 preview", error)
                status.setText(R.string.a5_error)
                initialized = true
                refresh()
            }
        }
    }

    private fun turn(delta: Int) {
        val pages = result ?: return
        if (pages.bodyPage(page + delta) == null || exporting) return
        page += delta
        refresh()
    }

    private fun refresh() {
        val pages = result
        fun enable(view: View, enabled: Boolean) {
            view.isEnabled = enabled
            view.alpha = if (enabled) 1f else .4f
        }
        val ready = pages != null && !exporting
        enable(previous, ready && page > 1)
        enable(next, ready && page < (pages?.bodyPageCount ?: 0))
        enable(pdf, ready)
        enable(png, ready)
        controls.forEach { enable(it, initialized && !exporting) }
        select(mirror, layout.mirrorMargins)
        captions.getValue(Field.LEFT).setText(if (layout.mirrorMargins) R.string.a5_inner else R.string.a5_left)
        captions.getValue(Field.RIGHT).setText(if (layout.mirrorMargins) R.string.a5_outer else R.string.a5_right)
        for ((field, view) in values) {
            val value = layout.value(field)
            view.text = if (field == Field.LINE) lineLabel(value) else mmLabel(value)
        }
        if (pages == null) return
        fun symbol(char: Char, fallback: String) = char.toString().takeIf {
            PaintCompat.hasGlyph(counter.paint, it)
        } ?: fallback
        val dot = symbol('·', "-")
        val cross = symbol('×', "x")
        val sheet = pages.pages[page - 1]
        val side = text(if (sheet.isRecto) R.string.a5_recto else R.string.a5_verso)
        val direction = if (pages.spec.mirrorMargins) " ($side)" else ""
        counter.text = "A5 $page/" + pages.bodyPageCount + direction + " $dot 148" + cross + "210 mm"
        preview.show(sheet, pages.spec, lastEdge)
    }

    private fun export(asPdf: Boolean) {
        val pages = result ?: return
        val sheet = pages.pages[page - 1]
        exporting = true
        refresh()
        status.setText(if (asPdf) R.string.pdf_preparing else R.string.png_preparing)
        scope.launch {
            try {
                val send = withContext(Dispatchers.IO) {
                    val renderer = A5PageRenderer(owner, face)
                    if (asPdf) TertapAndroidBridge.createSharePdfIntent(context, snapshot.title, pages, renderer)
                    else TertapAndroidBridge.createSharePngIntent(context, snapshot.title, sheet, pages.spec, renderer)
                }
                owner.startActivity(Intent.createChooser(send, text(if (asPdf) R.string.pdf_share else R.string.png_share)))
                status.setText(R.string.share_ready)
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (error: Exception) {
                android.util.Log.e("Tertap", "A5 export", error)
                status.setText(if (asPdf) R.string.pdf_error else R.string.png_error)
            } finally {
                exporting = false
                refresh()
            }
        }
    }
}
