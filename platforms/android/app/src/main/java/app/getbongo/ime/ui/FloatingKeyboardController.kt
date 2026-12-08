package app.getbongo.ime.ui

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.inputmethodservice.InputMethodService
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import app.getbongo.ime.R
import app.getbongo.ime.model.ThemePalette
import app.getbongo.ime.model.UserPreferences

/**
 * Pure JVM geometry helpers for floating keyboard positioning, width capping,
 * and IME touchable inset bounds.
 */
object FloatingInsetsLogic {
    fun computeFloatingCardWidth(desiredPx: Int, screenWidthPx: Int): Int {
        val cappedScreen = (screenWidthPx * 0.90f).toInt().coerceAtLeast(1)
        return desiredPx.coerceAtMost(cappedScreen)
    }

    fun clampFloatingPosition(
        offsetX: Int,
        offsetY: Int,
        cardWidthPx: Int,
        screenWidthPx: Int,
        minMarginPx: Int,
        maxBottomPx: Int
    ): Pair<Int, Int> {
        val maxX = (screenWidthPx - cardWidthPx - minMarginPx).coerceAtLeast(minMarginPx)
        val clampedX = offsetX.coerceIn(minMarginPx, maxX)
        val clampedY = offsetY.coerceIn(minMarginPx, maxBottomPx.coerceAtLeast(minMarginPx))
        return clampedX to clampedY
    }

    fun computeDockedTopInset(windowHeight: Int, rootHeight: Int): Int {
        return (windowHeight - rootHeight).coerceAtLeast(0)
    }
}

/**
 * Owns the draggable floating handle bar, floating card styling, and IME
 * touchable inset computation for undocked floating mode.
 */
class FloatingKeyboardController(
    private val context: Context,
    private val userPrefs: UserPreferences
) {
    var floatingCard: LinearLayout? = null
    var floatingHandleBar: LinearLayout? = null

    private fun dp(value: Int): Int =
        (value * context.resources.displayMetrics.density).toInt()

    fun createFloatingHandleBar(
        palette: ThemePalette,
        onDockRequested: () -> Unit
    ): LinearLayout {
        var dragStartRawX = 0f
        var dragStartRawY = 0f
        var origX = 0
        var origY = 0
        return LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(28))
            setPadding(dp(12), dp(2), dp(8), dp(2))
            setBackgroundColor(palette.keySpecialColor)

            val dragGrip = TextView(context).apply {
                text = context.getString(R.string.floating_drag_label)
                textSize = 11.5f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(palette.stripSecondaryText)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f)
                gravity = Gravity.CENTER_VERTICAL
            }

            val dockBtn = TextView(context).apply {
                text = context.getString(R.string.floating_dock_btn)
                textSize = 11.5f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(palette.stripPrimaryBorder)
                setPadding(dp(8), dp(2), dp(8), dp(2))
                isClickable = true
                isFocusable = true
                setOnClickListener { onDockRequested() }
            }

            addView(dragGrip)
            addView(dockBtn)

            setOnTouchListener { v, event ->
                val card = floatingCard ?: return@setOnTouchListener false
                val lp = card.layoutParams as? FrameLayout.LayoutParams ?: return@setOnTouchListener false
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        dragStartRawX = event.rawX
                        dragStartRawY = event.rawY
                        origX = lp.leftMargin
                        origY = lp.bottomMargin
                        true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val screenW = context.resources.displayMetrics.widthPixels
                        val (newX, newY) = FloatingInsetsLogic.clampFloatingPosition(
                            offsetX = origX + (event.rawX - dragStartRawX).toInt(),
                            offsetY = origY - (event.rawY - dragStartRawY).toInt(),
                            cardWidthPx = card.width,
                            screenWidthPx = screenW,
                            minMarginPx = dp(6),
                            maxBottomPx = dp(260)
                        )
                        lp.leftMargin = newX
                        lp.bottomMargin = newY.coerceAtLeast(dp(8))
                        card.layoutParams = lp
                        true
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        if (event.actionMasked == MotionEvent.ACTION_UP) v.performClick()
                        userPrefs.floatingOffsetX = lp.leftMargin
                        userPrefs.floatingOffsetY = lp.bottomMargin
                        true
                    }
                    else -> false
                }
            }
        }
    }

    fun applyFloatingMode(rootView: View?, palette: ThemePalette) {
        val root = rootView ?: return
        val card = floatingCard ?: return
        val handle = floatingHandleBar
        if (userPrefs.floatingMode) {
            root.setBackgroundColor(Color.TRANSPARENT)
            val screenW = context.resources.displayMetrics.widthPixels
            val cardW = FloatingInsetsLogic.computeFloatingCardWidth(dp(316), screenW)
            val (clampedX, clampedY) = FloatingInsetsLogic.clampFloatingPosition(
                offsetX = userPrefs.floatingOffsetX,
                offsetY = userPrefs.floatingOffsetY,
                cardWidthPx = cardW,
                screenWidthPx = screenW,
                minMarginPx = dp(6),
                maxBottomPx = dp(260)
            )
            card.layoutParams = FrameLayout.LayoutParams(cardW, FrameLayout.LayoutParams.WRAP_CONTENT).apply {
                gravity = Gravity.BOTTOM or Gravity.START
                leftMargin = clampedX
                bottomMargin = clampedY.coerceAtLeast(dp(8))
            }
            card.elevation = dp(12).toFloat()
            card.clipToOutline = true
            card.background = GradientDrawable().apply {
                cornerRadius = dp(14).toFloat()
                setColor(palette.surfaceColor)
                setStroke(dp(1), palette.stripPrimaryBorder)
            }
            handle?.visibility = View.VISIBLE
            handle?.setBackgroundColor(palette.keySpecialColor)
        } else {
            root.setBackgroundColor(palette.surfaceColor)
            card.layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT
            )
            card.elevation = 0f
            card.clipToOutline = false
            card.background = null
            handle?.visibility = View.GONE
        }
    }

    fun applyInsets(
        rootView: View?,
        windowHeight: Int,
        outInsets: InputMethodService.Insets
    ) {
        val root = rootView ?: return
        if (!root.isAttachedToWindow || root.height <= 0 || windowHeight <= 0) return
        val card = floatingCard
        if (userPrefs.floatingMode && card != null && card.width > 0 && card.height > 0) {
            val loc = IntArray(2)
            card.getLocationInWindow(loc)
            outInsets.contentTopInsets = windowHeight
            outInsets.visibleTopInsets = windowHeight
            outInsets.touchableInsets = InputMethodService.Insets.TOUCHABLE_INSETS_REGION
            outInsets.touchableRegion.set(loc[0], loc[1], loc[0] + card.width, loc[1] + card.height)
        } else {
            val top = FloatingInsetsLogic.computeDockedTopInset(windowHeight, root.height)
            outInsets.contentTopInsets = top
            outInsets.visibleTopInsets = top
            outInsets.touchableInsets = InputMethodService.Insets.TOUCHABLE_INSETS_VISIBLE
        }
    }
}
