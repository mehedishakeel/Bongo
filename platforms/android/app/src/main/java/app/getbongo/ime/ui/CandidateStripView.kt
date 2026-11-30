package app.getbongo.ime.ui

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.util.AttributeSet
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import app.getbongo.ime.model.ThemePalette

/**
 * Dual-mode candidate & utility strip above the keyboard:
 * - When typing: displays live phonetic candidate choices (with primary highlighted)
 * - When idle: displays fast shortcuts (Esc, Tab, Ctrl, Clipboard, Voice, Select All, Copy, Paste, Cursor ◀ ▶)
 */
class CandidateStripView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : HorizontalScrollView(context, attrs, defStyleAttr) {

    sealed class ShortcutAction {
        object Emoji : ShortcutAction()
        object Theme : ShortcutAction()
        object Settings : ShortcutAction()
        object More : ShortcutAction()
        object Undo : ShortcutAction()
        object Redo : ShortcutAction()
        object TextEditor : ShortcutAction()
        object Esc : ShortcutAction()
        object Tab : ShortcutAction()
        object ToggleCtrl : ShortcutAction()
        object Clipboard : ShortcutAction()
        object VoiceInput : ShortcutAction()
        object SelectAll : ShortcutAction()
        object Copy : ShortcutAction()
        object Paste : ShortcutAction()
        object CursorLeft : ShortcutAction()
        object CursorRight : ShortcutAction()
        object OneHanded : ShortcutAction()
    }

    private val container = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT)
        setPadding(dp(6), 0, dp(6), 0)
    }

    var onCandidateSelected: ((Int, String) -> Unit)? = null
    var onShortcutAction: ((ShortcutAction) -> Unit)? = null

    private val userPrefs = app.getbongo.ime.model.UserPreferences(context)
    private var palette: ThemePalette = ThemePalette.getPalette("midnight", context)
    private var isCtrlActive = false
    private var isIncognito = false
    private var canUndo = false
    private var canRedo = false
    private var ctrlTextView: TextView? = null
    private var isShowingCandidates = false

    init {
        isHorizontalScrollBarEnabled = false
        isFillViewport = true
        setBackgroundColor(palette.surfaceColor)
        addView(container)
        showShortcuts()
    }

    fun applyTheme(newPalette: ThemePalette) {
        palette = newPalette
        setBackgroundColor(palette.surfaceColor)
        showShortcuts()
    }

    fun setCtrlActive(active: Boolean) {
        isCtrlActive = active
        ctrlTextView?.let { tv ->
            tv.setTextColor(if (active) palette.stripPrimaryBorder else palette.stripSecondaryText)
            tv.background = createShortcutBackground(isPrimary = active)
        }
    }

    fun setCandidates(candidates: List<String>) {
        if (candidates.isEmpty()) {
            showShortcuts()
            return
        }

        if (!isShowingCandidates) {
            container.removeAllViews()
            ctrlTextView = null
            voicePromptView = null
            isShowingCandidates = true
        }

        candidates.forEachIndexed { index, candidate ->
            val isPrimary = index == 0
            val tv: TextView = if (index < container.childCount) {
                container.getChildAt(index) as TextView
            } else {
                TextView(context).apply {
                    setPadding(dp(14), dp(6), dp(14), dp(6))
                    gravity = Gravity.CENTER
                    isClickable = true
                    isFocusable = true
                    val lp = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply {
                        setMargins(dp(3), 0, dp(3), 0)
                    }
                    layoutParams = lp
                    container.addView(this)
                }
            }

            tv.visibility = View.VISIBLE
            tv.text = candidate
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, if (isPrimary) 17f else 15f)
            tv.typeface = if (isPrimary) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            tv.setTextColor(if (isPrimary) palette.stripPrimaryText else palette.stripSecondaryText)
            tv.background = createCandidateBackground(isPrimary)
            tv.setOnClickListener {
                onCandidateSelected?.invoke(index, candidate)
            }
        }

        // Hide excess views from previous longer candidates list
        if (container.childCount > candidates.size) {
            for (i in candidates.size until container.childCount) {
                container.getChildAt(i).visibility = View.GONE
            }
        }

        scrollTo(0, 0)
    }

    fun showClipboardHistory(clips: List<String>, onPaste: (String) -> Unit) {
        isShowingCandidates = false
        container.removeAllViews()
        ctrlTextView = null

        val closeBtn = TextView(context).apply {
            text = "✕"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setTextColor(palette.stripSecondaryText)
            setPadding(dp(12), dp(6), dp(12), dp(6))
            gravity = Gravity.CENTER
            background = createShortcutBackground(false)
            setOnClickListener { showShortcuts() }
        }
        container.addView(closeBtn)

        if (clips.isEmpty()) {
            val emptyTv = TextView(context).apply {
                text = "Clipboard empty"
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                setTextColor(palette.stripSecondaryText)
                setPadding(dp(12), dp(6), dp(12), dp(6))
                gravity = Gravity.CENTER
            }
            container.addView(emptyTv)
            return
        }

        for (clip in clips) {
            val snippet = if (clip.length > 25) clip.take(25).replace("\n", " ") + "…" else clip.replace("\n", " ")
            val clipPill = TextView(context).apply {
                text = "📋 $snippet"
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(palette.stripPrimaryText)
                setPadding(dp(12), dp(6), dp(12), dp(6))
                gravity = Gravity.CENTER
                background = createCandidateBackground(true)
                val lp = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    setMargins(dp(3), 0, dp(3), 0)
                }
                layoutParams = lp
                setOnClickListener {
                    onPaste(clip)
                    showShortcuts()
                }
            }
            container.addView(clipPill)
        }
    }

    fun showClipboardPreview(clipText: String, onPaste: (String) -> Unit) {
        showClipboardHistory(listOf(clipText), onPaste)
    }

    fun setIncognito(active: Boolean) {
        if (isIncognito != active) {
            isIncognito = active
            if (!isShowingCandidates) showShortcuts()
        }
    }

    fun setCanUndo(available: Boolean) {
        setUndoRedoState(available, canRedo)
    }

    fun setUndoRedoState(undoAvailable: Boolean, redoAvailable: Boolean) {
        if (canUndo != undoAvailable || canRedo != redoAvailable) {
            canUndo = undoAvailable
            canRedo = redoAvailable
            if (!isShowingCandidates) showShortcuts()
        }
    }

    fun showInlineSuggestions(views: List<View>) {
        if (views.isEmpty()) {
            showShortcuts()
            return
        }
        isShowingCandidates = false
        container.removeAllViews()
        ctrlTextView = null
        voicePromptView = null

        for (v in views) {
            (v.parent as? android.view.ViewGroup)?.removeView(v)
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(dp(3), 0, dp(3), 0) }
            v.layoutParams = lp
            container.addView(v)
        }
        scrollTo(0, 0)
    }

    fun showEntityChips(entities: List<app.getbongo.ime.model.ClipboardEntity>, onPick: (app.getbongo.ime.model.ClipboardEntity) -> Unit) {
        if (entities.isEmpty()) return
        isShowingCandidates = false
        container.removeAllViews()
        ctrlTextView = null
        voicePromptView = null

        val closeBtn = TextView(context).apply {
            text = "✕"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setTextColor(palette.stripSecondaryText)
            setPadding(dp(10), dp(6), dp(10), dp(6))
            gravity = Gravity.CENTER
            background = createShortcutBackground(false)
            setOnClickListener { showShortcuts() }
        }
        container.addView(closeBtn)

        for (entity in entities) {
            val pill = TextView(context).apply {
                text = entity.badge
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(palette.stripPrimaryText)
                setPadding(dp(12), dp(6), dp(12), dp(6))
                gravity = Gravity.CENTER
                background = createCandidateBackground(true)
                val lp = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { setMargins(dp(3), 0, dp(3), 0) }
                layoutParams = lp
                setOnClickListener {
                    onPick(entity)
                    showShortcuts()
                }
            }
            container.addView(pill)
        }
        scrollTo(0, 0)
    }

    fun showSwipeDeletePreview(wordCount: Int, previewText: String) {
        isShowingCandidates = false
        container.removeAllViews()
        ctrlTextView = null
        voicePromptView = null

        val safePreview = previewText.replace("\n", " ").let {
            if (it.length > 34) "…" + it.takeLast(34) else it
        }
        val tv = TextView(context).apply {
            text = if (wordCount <= 0) "Swipe delete cancelled" else "⌫ Delete $wordCount word${if (wordCount == 1) "" else "s"}: $safePreview"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(palette.stripPrimaryBorder)
            setPadding(dp(12), dp(6), dp(12), dp(6))
            gravity = Gravity.CENTER_VERTICAL
            background = createShortcutBackground(wordCount > 0)
        }
        container.addView(tv)
    }

    fun showSearchBar(
        placeholder: String,
        query: String,
        matches: List<String>,
        emptyText: String,
        isEmojiSize: Boolean,
        onPick: (String) -> Unit,
        onClose: () -> Unit
    ) {
        isShowingCandidates = false
        container.removeAllViews()
        ctrlTextView = null
        voicePromptView = null

        val closeBtn = TextView(context).apply {
            text = "✕"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setTextColor(palette.stripSecondaryText)
            setPadding(dp(10), dp(6), dp(10), dp(6))
            gravity = Gravity.CENTER
            background = createShortcutBackground(false)
            setOnClickListener { onClose() }
        }
        container.addView(closeBtn)

        val queryBadge = TextView(context).apply {
            text = if (query.isEmpty()) "🔍 $placeholder" else "🔍 $query"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(palette.stripPrimaryText)
            setPadding(dp(10), dp(5), dp(10), dp(5))
            gravity = Gravity.CENTER
            background = createCandidateBackground(true)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                setMargins(dp(4), 0, dp(6), 0)
            }
        }
        container.addView(queryBadge)

        if (matches.isEmpty()) {
            val emptyTv = TextView(context).apply {
                text = emptyText
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                setTextColor(palette.stripSecondaryText)
                setPadding(dp(8), dp(6), dp(8), dp(6))
                gravity = Gravity.CENTER
            }
            container.addView(emptyTv)
        } else {
            for (item in matches) {
                val pill = TextView(context).apply {
                    text = if (!isEmojiSize && item.length > 24) item.take(24).replace("\n", " ") + "…" else item.replace("\n", " ")
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, if (isEmojiSize) 20f else 13f)
                    setTextColor(palette.stripPrimaryText)
                    setPadding(dp(9), dp(4), dp(9), dp(4))
                    gravity = Gravity.CENTER
                    background = createShortcutBackground(false)
                    setOnClickListener { onPick(item) }
                }
                container.addView(pill)
            }
        }
        scrollTo(0, 0)
    }

    fun showEmojiSearchBar(
        query: String,
        matches: List<String>,
        onEmojiPick: (String) -> Unit,
        onClose: () -> Unit
    ) {
        showSearchBar(
            placeholder = "খুঁজুন...",
            query = query,
            matches = matches,
            emptyText = "পাওয়া যায়নি",
            isEmojiSize = true,
            onPick = onEmojiPick,
            onClose = onClose
        )
    }

    fun clear() {
        showShortcuts()
    }

    private var voicePromptView: TextView? = null

    fun showVoiceListening(prompt: String = "Speak now...", onStop: () -> Unit) {
        isShowingCandidates = false
        container.removeAllViews()
        ctrlTextView = null

        val promptTv = TextView(context).apply {
            text = prompt
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(8), dp(16), dp(8))
            val lp = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f)
            layoutParams = lp
        }
        voicePromptView = promptTv
        container.addView(promptTv)

        val micBtn = TextView(context).apply {
            text = "🎙️ Stop"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#1b5e20"))
            gravity = Gravity.CENTER
            setPadding(dp(18), dp(7), dp(18), dp(7))
            background = GradientDrawable().apply {
                cornerRadius = dp(16).toFloat()
                setColor(Color.parseColor("#ffc107")) // Amber/yellow like Ridmik
            }
            isClickable = true
            isFocusable = true
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                setMargins(dp(6), dp(4), dp(12), dp(4))
            }
            layoutParams = lp
            setOnClickListener {
                onStop()
            }
        }
        container.addView(micBtn)
    }

    fun updateVoicePrompt(prompt: String) {
        voicePromptView?.text = prompt
    }

    fun showShortcuts() {
        isShowingCandidates = false
        container.removeAllViews()
        ctrlTextView = null
        voicePromptView = null

        val shortcuts = mutableListOf<Triple<String, ShortcutAction, Boolean>>()
        if (canUndo) {
            shortcuts.add(Triple("↩ Undo", ShortcutAction.Undo, true))
        }
        if (canRedo) {
            shortcuts.add(Triple("↪ Redo", ShortcutAction.Redo, true))
        }
        val hidden = userPrefs.getHiddenToolbarItems()
        val actionMap = mapOf(
            "emoji" to Triple("😊", ShortcutAction.Emoji, false),
            "theme" to Triple("🎨", ShortcutAction.Theme, false),
            "clipboard" to Triple("📋", ShortcutAction.Clipboard, false),
            "editor" to Triple("✥ Edit", ShortcutAction.TextEditor, false),
            "onehanded" to Triple("✋", ShortcutAction.OneHanded, false),
            "settings" to Triple("⚙️", ShortcutAction.Settings, false),
            "more" to Triple("•••", ShortcutAction.More, false),
            "voice" to Triple("🎙️", ShortcutAction.VoiceInput, false),
            "esc" to Triple("Esc", ShortcutAction.Esc, false),
            "tab" to Triple("Tab", ShortcutAction.Tab, false),
            "ctrl" to Triple("Ctrl", ShortcutAction.ToggleCtrl, isCtrlActive),
            "select_all" to Triple("Select All", ShortcutAction.SelectAll, false),
            "copy" to Triple("Copy", ShortcutAction.Copy, false),
            "paste" to Triple("Paste", ShortcutAction.Paste, false),
            "cursor_left" to Triple("◀", ShortcutAction.CursorLeft, false),
            "cursor_right" to Triple("▶", ShortcutAction.CursorRight, false)
        )
        for (id in userPrefs.getToolbarOrder()) {
            if (id !in hidden) {
                actionMap[id]?.let { shortcuts.add(it) }
            }
        }

        if (isIncognito) {
            val incogBadge = TextView(context).apply {
                text = "🕶️ Incognito"
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(palette.stripPrimaryBorder)
                setPadding(dp(8), dp(4), dp(8), dp(4))
                background = createShortcutBackground(true)
                val lp = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { setMargins(dp(2), 0, dp(4), 0) }
                layoutParams = lp
            }
            container.addView(incogBadge)
        }

        for ((label, action, isHighlighted) in shortcuts) {
            val tv = TextView(context).apply {
                text = label
                val isEmojiOrIcon = label in listOf("😊", "🎨", "📋", "✋", "⚙️", "•••", "🎙️", "◀", "▶")
                setTextSize(TypedValue.COMPLEX_UNIT_SP, if (isEmojiOrIcon) 15f else 13f)
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(if (isHighlighted) palette.stripPrimaryBorder else palette.stripSecondaryText)
                setPadding(dp(11), dp(5), dp(11), dp(5))
                gravity = Gravity.CENTER
                isClickable = true
                isFocusable = true
                background = createShortcutBackground(isHighlighted)

                val lp = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    setMargins(dp(2), 0, dp(2), 0)
                }
                layoutParams = lp

                setOnClickListener {
                    onShortcutAction?.invoke(action)
                }
            }

            if (action is ShortcutAction.ToggleCtrl) {
                ctrlTextView = tv
            }

            container.addView(tv)
        }
    }

    private fun createCandidateBackground(isPrimary: Boolean): StateListDrawable {
        val normal = GradientDrawable().apply {
            cornerRadius = dp(16).toFloat()
            if (isPrimary) {
                setColor(palette.stripPrimaryBg)
                setStroke(dp(1), palette.stripPrimaryBorder)
            } else {
                setColor(palette.stripSecondaryBg)
                setStroke(dp(1), palette.keyBorderColor)
            }
        }

        val pressed = GradientDrawable().apply {
            cornerRadius = dp(16).toFloat()
            setColor(palette.keyPressedColor)
        }

        return StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_pressed), pressed)
            addState(intArrayOf(), normal)
        }
    }

    private fun createShortcutBackground(isPrimary: Boolean): StateListDrawable {
        val normal = GradientDrawable().apply {
            cornerRadius = dp(8).toFloat()
            if (isPrimary) {
                setColor(palette.stripPrimaryBg)
                setStroke(dp(1), palette.stripPrimaryBorder)
            } else {
                setColor(Color.TRANSPARENT)
            }
        }

        val pressed = GradientDrawable().apply {
            cornerRadius = dp(8).toFloat()
            setColor(palette.keyPressedColor)
        }

        return StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_pressed), pressed)
            addState(intArrayOf(), normal)
        }
    }

    private fun dp(value: Int): Int =
        (value * context.resources.displayMetrics.density).toInt()
}
