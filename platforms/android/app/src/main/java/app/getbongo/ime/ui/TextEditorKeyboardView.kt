package app.getbongo.ime.ui

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.util.AttributeSet
import android.util.TypedValue
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView
import app.getbongo.ime.model.ThemePalette

/**
 * Dedicated 4-way text editing pad with directional cursor navigation,
 * anchor-based selection toggle, line start/end jumps, cut/copy/paste, and undo/redo.
 */
class TextEditorKeyboardView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : LinearLayout(context, attrs, defStyleAttr) {

    enum class EditorCommand {
        BACK_TO_KEYBOARD,
        LEFT,
        RIGHT,
        UP,
        DOWN,
        HOME,
        END,
        SELECT_TOGGLE,
        SELECT_ALL,
        CUT,
        COPY,
        PASTE,
        BACKSPACE,
        UNDO,
        REDO
    }

    var onCommand: ((EditorCommand) -> Unit)? = null

    private var palette: ThemePalette = ThemePalette.getPalette("midnight")
    private var isSelecting = false
    private var canUndo = false
    private var canRedo = false

    init {
        orientation = VERTICAL
        setBackgroundColor(palette.surfaceColor)
        setPadding(dp(6), dp(6), dp(6), dp(6))
        buildLayout()
    }

    fun applyTheme(newPalette: ThemePalette) {
        palette = newPalette
        setBackgroundColor(palette.surfaceColor)
        buildLayout()
    }

    fun setState(selecting: Boolean, undoAvailable: Boolean, redoAvailable: Boolean) {
        if (isSelecting != selecting || canUndo != undoAvailable || canRedo != redoAvailable) {
            isSelecting = selecting
            canUndo = undoAvailable
            canRedo = redoAvailable
            buildLayout()
        }
    }

    private fun buildLayout() {
        removeAllViews()

        // Row 1: Header & Edit utilities
        addButtonRow(
            listOf(
                ButtonSpec("← ABC", EditorCommand.BACK_TO_KEYBOARD, weight = 1.2f, isAccent = false),
                ButtonSpec("↩ Undo", EditorCommand.UNDO, weight = 1.0f, isAccent = canUndo),
                ButtonSpec("↪ Redo", EditorCommand.REDO, weight = 1.0f, isAccent = canRedo),
                ButtonSpec("Cut", EditorCommand.CUT, weight = 0.9f, isAccent = false),
                ButtonSpec("Copy", EditorCommand.COPY, weight = 0.9f, isAccent = false),
                ButtonSpec("Paste", EditorCommand.PASTE, weight = 0.9f, isAccent = false)
            ),
            weight = 0.85f
        )

        // Row 2: Line Start, Up, Line End
        addButtonRow(
            listOf(
                ButtonSpec("|◀ Start", EditorCommand.HOME, weight = 1.15f, isAccent = false),
                ButtonSpec("▲", EditorCommand.UP, weight = 1.4f, isAccent = false),
                ButtonSpec("End ▶|", EditorCommand.END, weight = 1.15f, isAccent = false)
            ),
            weight = 1.0f
        )

        // Row 3: Left, Select toggle, Right
        addButtonRow(
            listOf(
                ButtonSpec("◀", EditorCommand.LEFT, weight = 1.3f, isAccent = false),
                ButtonSpec(if (isSelecting) "✓ Selecting" else "Select", EditorCommand.SELECT_TOGGLE, weight = 1.1f, isAccent = isSelecting),
                ButtonSpec("▶", EditorCommand.RIGHT, weight = 1.3f, isAccent = false)
            ),
            weight = 1.1f
        )

        // Row 4: Select All, Down, Backspace
        addButtonRow(
            listOf(
                ButtonSpec("Select All", EditorCommand.SELECT_ALL, weight = 1.15f, isAccent = false),
                ButtonSpec("▼", EditorCommand.DOWN, weight = 1.4f, isAccent = false),
                ButtonSpec("⌫", EditorCommand.BACKSPACE, weight = 1.15f, isAccent = false)
            ),
            weight = 1.0f
        )
    }

    private data class ButtonSpec(
        val label: String,
        val command: EditorCommand,
        val weight: Float,
        val isAccent: Boolean
    )

    private fun addButtonRow(specs: List<ButtonSpec>, weight: Float) {
        val row = LinearLayout(context).apply {
            orientation = HORIZONTAL
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, 0, weight)
        }
        for (spec in specs) {
            val btn = TextView(context).apply {
                text = spec.label
                gravity = Gravity.CENTER
                setTextSize(TypedValue.COMPLEX_UNIT_SP, if (spec.label.length > 2) 13f else 19f)
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(if (spec.isAccent) palette.stripPrimaryBorder else palette.keyTextColor)
                background = createButtonBackground(spec.isAccent)
                isClickable = true
                isFocusable = true
                contentDescription = spec.label
                layoutParams = LayoutParams(0, LayoutParams.MATCH_PARENT, spec.weight).apply {
                    setMargins(dp(3), dp(3), dp(3), dp(3))
                }
                setOnClickListener {
                    onCommand?.invoke(spec.command)
                }
            }
            row.addView(btn)
        }
        addView(row)
    }

    private fun createButtonBackground(highlighted: Boolean): StateListDrawable {
        val normal = GradientDrawable().apply {
            cornerRadius = dp(8).toFloat()
            if (highlighted) {
                setColor(palette.stripPrimaryBg)
                setStroke(dp(1), palette.stripPrimaryBorder)
            } else {
                setColor(palette.keyNormalColor)
                setStroke(dp(1), palette.keyBorderColor)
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
