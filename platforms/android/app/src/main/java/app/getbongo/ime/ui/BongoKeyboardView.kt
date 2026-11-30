package app.getbongo.ime.ui

import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.AttributeSet
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.TextView
import app.getbongo.ime.engine.FixedLayoutEngine
import app.getbongo.ime.model.ThemePalette
import app.getbongo.ime.model.UserPreferences

/** Key wrapper overriding [performClick] so TalkBack / Switch Access clicks succeed cleanly. */
private class KeyFrameLayout(context: Context) : FrameLayout(context) {
    override fun performClick(): Boolean = super.performClick()
}

/**
 * Modern Bengali & English soft keyboard view for Bongo Android IME,
 * replicating the classic, beloved Ridmik keyboard layout, aesthetics, and gesture flow:
 * - 4-Row clean ergonomic QWERTY layout with subtle long-press symbol hints
 * - Spacebar swipe gesture to toggle seamlessly between English and Bongo (Bangla phonetic)
 * - Spacebar floating popup preview card showing active language on touch / swipe
 * - Key Popup Magnifier on touch
 * - Continuous Backspace auto-repeat on hold & swipe-left to delete words
 * - Dynamic Action button (Go, Search, Send, Next, Done, ⏎)
 * - Symbols and Shifted Symbols (=\<) screens matching Ridmik exactly
 * - Contextual URL mode (showing / instead of ,)
 * - Haptic and audio feedback
 */
class BongoKeyboardView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : LinearLayout(context, attrs, defStyleAttr) {

    private val userPrefs = UserPreferences(context)
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val repeatHandler = Handler(Looper.getMainLooper())
    private val popupDismissHandler = Handler(Looper.getMainLooper())
    private val spaceDismissHandler = Handler(Looper.getMainLooper())
    private val keyActionHandler = Handler(Looper.getMainLooper())
    private var activeLongPressRunnable: Runnable? = null

    private fun resolveVibrator(): Vibrator? = try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    } catch (_: Exception) {
        null
    }

    var isShifted = false
        private set
    var isCapsLocked = false
        private set
    private var lastShiftTapMs = 0L
    var isBangla = true
        private set
    var activeLayout: Int = userPrefs.keyboardLayout
        private set
    var isSymbols = false
        private set
    var isSymbolsShifted = false
        private set
    var isNumpadMode = false
        private set
    var isPhoneNumpad = false
        private set
    var isDevMode = false
        private set
    var isIncognitoActive = false
        private set

    var actionLabel: String = "Go"
        private set
    var isUriInput: Boolean = false
        private set
    var isEmailInput: Boolean = false
        private set
    var isAutoNumberRow: Boolean = false
        private set

    val isTablet: Boolean
        get() = resources.configuration.smallestScreenWidthDp >= 600

    val isLandscape: Boolean
        get() = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

    private var palette: ThemePalette = ThemePalette.getPalette(userPrefs.theme)

    var onKeyClickListener: ((KeyAction) -> Unit)? = null

    // View recycling and in-place reference caching for zero-latency updates
    private val letterKeyViews = mutableMapOf<String, TextView>()
    private val letterKeyHintViews = mutableMapOf<String, TextView>()
    private var shiftKeyView: TextView? = null
    private var spaceKeyView: TextView? = null
    private var periodKeyView: TextView? = null
    private var commaKeyView: TextView? = null
    private var actionKeyView: TextView? = null

    // Key Popup Magnifier
    private var activePopupAnchor: View? = null
    private val popupTextView = TextView(context).apply {
        gravity = Gravity.CENTER
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 26f)
        typeface = Typeface.DEFAULT_BOLD
    }
    private val popupWindow = PopupWindow(popupTextView, dp(52), dp(62)).apply {
        isClippingEnabled = false
        isTouchable = false
        elevation = dp(8).toFloat()
    }
    private val popupDismissRunnable = Runnable {
        try {
            if (popupWindow.isShowing) {
                popupWindow.dismiss()
            }
        } catch (_: Exception) {}
    }

    // Spacebar Floating Popup Preview Card
    private val spacePopupTextView = TextView(context).apply {
        gravity = Gravity.CENTER
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
        typeface = Typeface.DEFAULT_BOLD
        setTextColor(Color.WHITE)
    }
    private val spacePopupWindow = PopupWindow(spacePopupTextView, dp(116), dp(44)).apply {
        isClippingEnabled = false
        isTouchable = false
        elevation = dp(8).toFloat()
    }
    private val spaceDismissRunnable = Runnable {
        try {
            if (spacePopupWindow.isShowing) {
                spacePopupWindow.dismiss()
            }
        } catch (_: Exception) {}
    }

    // Quick long-press choice bar (e.g., '.', '@', fractions/currency)
    private val quickChoicesContainer = LinearLayout(context).apply {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(6), dp(4), dp(6), dp(4))
    }
    private val quickChoicesPopup = PopupWindow(
        quickChoicesContainer,
        LinearLayout.LayoutParams.WRAP_CONTENT,
        LinearLayout.LayoutParams.WRAP_CONTENT
    ).apply {
        isClippingEnabled = false
        isOutsideTouchable = true
        isTouchable = true
        elevation = dp(10).toFloat()
    }

    sealed class KeyAction {
        data class CharacterKey(val ch: Char) : KeyAction()
        data class StringKey(val text: String) : KeyAction()
        object Shift : KeyAction()
        object Backspace : KeyAction()
        object DeleteWord : KeyAction()
        data class SwipeDeletePreview(val wordCount: Int) : KeyAction()
        data class SwipeDeleteCommit(val wordCount: Int) : KeyAction()
        object SwipeDeleteCancel : KeyAction()
        object Space : KeyAction()
        object Return : KeyAction()
        data class SwitchInputMode(val forward: Boolean) : KeyAction()
        object ToggleLanguage : KeyAction()
        object ToggleSymbols : KeyAction()
        object ToggleEmoji : KeyAction()
        object ToggleIncognito : KeyAction()
        object SwitchImePicker : KeyAction()
        object OpenSettings : KeyAction()
        object OpenThemes : KeyAction()
        object ToggleVoice : KeyAction()
        object ToggleFloating : KeyAction()
        object CursorLeft : KeyAction()
        object CursorRight : KeyAction()
        object Esc : KeyAction()
        object Tab : KeyAction()
        object Ctrl : KeyAction()
        object InsertNewline : KeyAction()
    }

    private companion object {
        val ROW1_HINTS_EN = mapOf('q' to '1', 'w' to '2', 'e' to '3', 'r' to '4', 't' to '5', 'y' to '6', 'u' to '7', 'i' to '8', 'o' to '9', 'p' to '0')
        val ROW1_HINTS_BN = mapOf('q' to '১', 'w' to '২', 'e' to '৩', 'r' to '৪', 't' to '৫', 'y' to '৬', 'u' to '৭', 'i' to '৮', 'o' to '৯', 'p' to '০')
        val ROW2_HINTS = mapOf('a' to '@', 's' to '#', 'd' to '&', 'f' to '*', 'g' to '-', 'h' to '!', 'j' to '?', 'k' to '(', 'l' to ')')
        val ROW3_HINTS = mapOf('z' to '"', 'b' to '\'', 'n' to ':', 'm' to '/')
        val SYM2_HINTS = mapOf('৳' to '$', '*' to '★', '-' to '_', '(' to '<', ')' to '>', '/' to '\\')
        val SYM3_HINTS = mapOf(':' to 'ঁ')
        val QUICK_PUNCT_CHOICES = listOf("?", "!", ",", ";", ":", "'", "\"", "-", "/", "…")
        val QUICK_EMAIL_CHOICES = listOf("@gmail.com", "@yahoo.com", "@outlook.com", ".com", ".net", ".org", ".edu.bd")
        val EXTENDED_LONG_PRESS_CHOICES = mapOf(
            "1" to listOf("1", "½", "⅓", "¼", "⅛", "¹"),
            "2" to listOf("2", "⅔", "²"),
            "3" to listOf("3", "¾", "⅜", "³"),
            "4" to listOf("4", "⁴"),
            "0" to listOf("0", "°", "∅", "⁰"),
            "৳" to listOf("৳", "$", "€", "£", "¥", "₹", "¢"),
            "$" to listOf("$", "৳", "€", "£", "¥", "₹", "¢"),
            "=" to listOf("=", "≠", "≈", "≤", "≥"),
            "+" to listOf("+", "±", "×", "÷"),
            "-" to listOf("-", "–", "—", "_"),
            "*" to listOf("*", "★", "•", "×")
        )
    }

    init {
        orientation = VERTICAL
        setBackgroundColor(palette.surfaceColor)
        applyResponsivePadding()
        buildKeyboard()
    }

    private fun applyResponsivePadding() {
        val horizPad = when {
            isTablet && isLandscape -> dp(48)
            isTablet -> dp(16)
            isLandscape -> dp(14)
            else -> dp(2)
        }
        val topPad = if (isLandscape && !isTablet) dp(2) else dp(3)
        val bottomPad = if (isLandscape && !isTablet) dp(3) else dp(4)
        setPadding(horizPad, topPad, horizPad, bottomPad)
    }

    override fun onConfigurationChanged(newConfig: Configuration?) {
        super.onConfigurationChanged(newConfig)
        applyResponsivePadding()
        buildKeyboard()
    }

    fun applyTheme(newPalette: ThemePalette) {
        palette = newPalette
        setBackgroundColor(palette.surfaceColor)
        popupTextView.setTextColor(palette.keyTextColor)
        popupTextView.background = GradientDrawable().apply {
            cornerRadius = dp(10).toFloat()
            setColor(palette.keyNormalColor)
            setStroke(dp(1), palette.stripPrimaryBorder)
        }
        buildKeyboard()
    }

    fun getInputModeLabel(): String {
        if (!isBangla) return "English"
        return when (activeLayout) {
            FixedLayoutEngine.LAYOUT_NATIONAL -> "National"
            FixedLayoutEngine.LAYOUT_BORNO -> "Borno"
            FixedLayoutEngine.LAYOUT_PROBHAT -> "Probhat"
            else -> "Bongo"
        }
    }

    private fun getKeyCapLabel(key: String): String {
        if (key.length == 1 && key[0] in 'a'..'z' && isBangla &&
            (activeLayout == FixedLayoutEngine.LAYOUT_NATIONAL ||
                activeLayout == FixedLayoutEngine.LAYOUT_BORNO ||
                activeLayout == FixedLayoutEngine.LAYOUT_PROBHAT)
        ) {
            FixedLayoutEngine.getDisplayLabel(key[0], activeLayout, isShifted)?.let { return it }
        }
        return if (isShifted) key.uppercase() else key
    }

    fun setBanglaMode(active: Boolean) {
        setInputMode(active, activeLayout)
    }

    fun setInputMode(bangla: Boolean, layout: Int) {
        if (isBangla != bangla || activeLayout != layout) {
            isBangla = bangla
            activeLayout = layout
            if (!isSymbols && !isOptionsVisible && spaceKeyView != null) {
                updateLanguageViews()
            } else {
                buildKeyboard()
            }
        }
    }

    fun setAutoNumberRow(auto: Boolean) {
        if (isAutoNumberRow != auto) {
            isAutoNumberRow = auto
            buildKeyboard()
        }
    }

    private fun updateLanguageViews() {
        if (isSymbols) {
            buildKeyboard()
            return
        }
        val modeLabel = getInputModeLabel()
        spaceKeyView?.text = "◀   $modeLabel   ▶"
        spaceKeyView?.contentDescription = "Space, $modeLabel layout"
        periodKeyView?.text = if (isBangla) "।" else "."

        for ((key, tv) in letterKeyViews) {
            val label = getKeyCapLabel(key)
            tv.text = label
            (tv.parent as? View)?.contentDescription = "Key $label"
        }

        if (!userPrefs.showNumberRow && !isAutoNumberRow && !isTablet && userPrefs.longPressSymbols) {
            val numHints = if (userPrefs.bengaliDigits && isBangla) ROW1_HINTS_BN else ROW1_HINTS_EN
            for ((key, hintTv) in letterKeyHintViews) {
                if (key.length == 1) {
                    val hint = numHints[key[0]]
                    if (hint != null) {
                        hintTv.text = hint.toString()
                    }
                }
            }
        }
    }

    fun setShift(shifted: Boolean, lockCaps: Boolean = false) {
        if (isShifted != shifted || isCapsLocked != lockCaps) {
            isShifted = shifted
            isCapsLocked = if (shifted) lockCaps else false
            if (!isSymbols && !isDevMode && !isOptionsVisible && letterKeyViews.isNotEmpty()) {
                updateShiftViews()
            } else {
                buildKeyboard()
            }
        }
    }

    fun setAutoShift(shifted: Boolean) {
        if (!isCapsLocked) {
            setShift(shifted, lockCaps = false)
        }
    }

    fun setIncognitoActive(active: Boolean) {
        if (isIncognitoActive != active) {
            isIncognitoActive = active
            if (isOptionsVisible) buildKeyboard()
        }
    }

    private fun updateShiftViews() {
        for ((key, tv) in letterKeyViews) {
            val label = getKeyCapLabel(key)
            tv.text = label
            (tv.parent as? View)?.contentDescription = "Key $label"
        }
        shiftKeyView?.apply {
            text = when {
                isCapsLocked -> "⇪"
                isShifted -> "⇧"
                else -> "⇧"
            }
            (parent as? View)?.contentDescription = when {
                isCapsLocked -> "Caps Lock"
                isShifted -> "Shift ON"
                else -> "Shift"
            }
            setTextColor(
                when {
                    isCapsLocked -> Color.parseColor("#34d399")
                    isShifted -> palette.stripPrimaryBorder
                    else -> palette.keyTextColor
                }
            )
        }
    }

    fun toggleShift() {
        val now = System.currentTimeMillis()
        when {
            isCapsLocked -> {
                setShift(false, lockCaps = false)
                lastShiftTapMs = 0L
            }
            isShifted && (now - lastShiftTapMs) < 350L -> {
                setShift(true, lockCaps = true)
                lastShiftTapMs = 0L
            }
            else -> {
                val next = !isShifted
                setShift(next, lockCaps = false)
                lastShiftTapMs = if (next) now else 0L
            }
        }
    }

    fun setNumpadMode(enabled: Boolean, phoneMode: Boolean = false) {
        if (isNumpadMode != enabled || isPhoneNumpad != phoneMode) {
            isNumpadMode = enabled
            isPhoneNumpad = phoneMode
            if (enabled) {
                isSymbols = false
                isSymbolsShifted = false
                isDevMode = false
                isOptionsVisible = false
            }
            buildKeyboard()
        }
    }

    fun setActionInfo(label: String, isUri: Boolean, isEmail: Boolean = false) {
        val changed = actionLabel != label || isUriInput != isUri || isEmailInput != isEmail
        if (changed) {
            actionLabel = label
            isUriInput = isUri
            isEmailInput = isEmail
            if (!isSymbols && !isNumpadMode && !isOptionsVisible && actionKeyView != null) {
                actionKeyView?.text = if (label == "Search") "🔍" else label
                commaKeyView?.text = when {
                    isUri -> "/"
                    isEmail -> "@"
                    else -> ","
                }
            } else {
                buildKeyboard()
            }
        }
    }

    private fun performHaptic() {
        if (userPrefs.hapticFeedback) {
            try {
                val dur = userPrefs.vibrationDurationMs.coerceIn(5, 100).toLong()
                val amp = when {
                    dur <= 15L -> 100
                    dur <= 30L -> VibrationEffect.DEFAULT_AMPLITUDE
                    else -> 255
                }
                resolveVibrator()?.vibrate(VibrationEffect.createOneShot(dur, amp))
            } catch (_: Exception) {}
        }
    }

    private fun playKeySound() {
        if (userPrefs.soundFeedback) {
            try {
                audioManager?.playSoundEffect(AudioManager.FX_KEYPRESS_STANDARD)
            } catch (_: Exception) {}
        }
    }

    private fun showKeyPopup(anchor: View, text: String) {
        if (!userPrefs.keyPopupPreview || !anchor.isAttachedToWindow || anchor.windowToken == null) return
        try {
            popupDismissHandler.removeCallbacks(popupDismissRunnable)
            activePopupAnchor = anchor
            popupTextView.text = text
            popupTextView.setTextColor(palette.keyTextColor)
            popupTextView.background = GradientDrawable().apply {
                cornerRadius = dp(10).toFloat()
                setColor(palette.keyNormalColor)
                setStroke(dp(1), palette.stripPrimaryBorder)
            }

            val loc = IntArray(2)
            anchor.getLocationInWindow(loc)
            val popupX = loc[0] + (anchor.width - dp(52)) / 2
            val popupY = loc[1] - dp(66)

            if (popupWindow.isShowing) {
                popupWindow.update(popupX, popupY, dp(52), dp(62))
            } else {
                popupWindow.showAtLocation(anchor, Gravity.NO_GRAVITY, popupX, popupY)
            }
        } catch (_: Exception) {}
    }

    private fun hideKeyPopup(anchor: View? = null) {
        try {
            if (anchor == null || activePopupAnchor == anchor) {
                activePopupAnchor = null
                popupDismissHandler.removeCallbacks(popupDismissRunnable)
                popupDismissHandler.postDelayed(popupDismissRunnable, 60L)
            }
        } catch (_: Exception) {}
    }

    private fun showSpacePopup(anchor: View, text: String) {
        if (!anchor.isAttachedToWindow || anchor.windowToken == null) return
        try {
            spaceDismissHandler.removeCallbacks(spaceDismissRunnable)
            spacePopupTextView.text = text
            spacePopupTextView.background = GradientDrawable().apply {
                cornerRadius = dp(8).toFloat()
                setColor(Color.parseColor("#48494d"))
                setStroke(dp(1), Color.parseColor("#333438"))
            }

            val loc = IntArray(2)
            anchor.getLocationInWindow(loc)
            val popupX = loc[0] + (anchor.width - dp(116)) / 2
            val popupY = loc[1] - dp(52)

            if (spacePopupWindow.isShowing) {
                spacePopupWindow.update(popupX, popupY, dp(116), dp(44))
            } else {
                spacePopupWindow.showAtLocation(anchor, Gravity.NO_GRAVITY, popupX, popupY)
            }
        } catch (_: Exception) {}
    }

    private fun hideSpacePopup() {
        try {
            spaceDismissHandler.removeCallbacks(spaceDismissRunnable)
            spaceDismissHandler.postDelayed(spaceDismissRunnable, 60L)
        } catch (_: Exception) {}
    }

    private fun showQuickChoicesPopup(anchor: View, choices: List<String>) {
        if (choices.isEmpty() || !anchor.isAttachedToWindow || anchor.windowToken == null) return
        try {
            quickChoicesContainer.removeAllViews()
            quickChoicesContainer.background = GradientDrawable().apply {
                cornerRadius = dp(10).toFloat()
                setColor(palette.keyNormalColor)
                setStroke(dp(1), palette.stripPrimaryBorder)
            }
            for (choice in choices) {
                val pill = TextView(context).apply {
                    text = choice
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, if (choice.length > 2) 13f else 17f)
                    typeface = Typeface.DEFAULT_BOLD
                    setTextColor(palette.keyTextColor)
                    gravity = Gravity.CENTER
                    setPadding(dp(10), dp(6), dp(10), dp(6))
                    background = GradientDrawable().apply {
                        cornerRadius = dp(7).toFloat()
                        setColor(palette.stripSecondaryBg)
                    }
                    val lp = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { setMargins(dp(2), 0, dp(2), 0) }
                    layoutParams = lp
                    setOnClickListener {
                        performHaptic()
                        playKeySound()
                        if (choice.length == 1) {
                            onKeyClickListener?.invoke(KeyAction.CharacterKey(choice[0]))
                        } else {
                            onKeyClickListener?.invoke(KeyAction.StringKey(choice))
                        }
                        try {
                            if (quickChoicesPopup.isShowing) quickChoicesPopup.dismiss()
                        } catch (_: Exception) {}
                    }
                }
                quickChoicesContainer.addView(pill)
            }
            quickChoicesContainer.measure(
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
            )
            val loc = IntArray(2)
            anchor.getLocationInWindow(loc)
            val popupW = quickChoicesContainer.measuredWidth
            val popupH = quickChoicesContainer.measuredHeight
            val screenW = resources.displayMetrics.widthPixels
            val rawX = loc[0] + (anchor.width - popupW) / 2
            val popupX = rawX.coerceIn(dp(6), (screenW - popupW - dp(6)).coerceAtLeast(dp(6)))
            val popupY = loc[1] - popupH - dp(6)
            if (quickChoicesPopup.isShowing) {
                quickChoicesPopup.update(popupX, popupY, popupW, popupH)
            } else {
                quickChoicesPopup.showAtLocation(anchor, Gravity.NO_GRAVITY, popupX, popupY)
            }
        } catch (_: Exception) {}
    }

    var isOptionsVisible = false
        private set

    fun toggleOptionsPanel() {
        isOptionsVisible = !isOptionsVisible
        buildKeyboard()
    }

    private fun buildOptionsPanel() {
        val root = LinearLayout(context).apply {
            orientation = VERTICAL
            gravity = Gravity.CENTER
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
            setPadding(dp(16), dp(16), dp(16), dp(16))
        }

        val row = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
        }

        fun createOptionCircle(icon: String, label: String, onClick: () -> Unit): View {
            val itemContainer = LinearLayout(context).apply {
                orientation = VERTICAL
                gravity = Gravity.CENTER
                layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
            }

            val circle = TextView(context).apply {
                text = icon
                gravity = Gravity.CENTER
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
                val size = dp(56)
                layoutParams = LinearLayout.LayoutParams(size, size).apply {
                    bottomMargin = dp(6)
                }
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(palette.keyNormalColor)
                    setStroke(dp(1), palette.keyBorderColor)
                }
                isClickable = true
                isFocusable = true
                setOnClickListener {
                    performHaptic()
                    playKeySound()
                    onClick()
                }
            }
            itemContainer.addView(circle)

            val tvLabel = TextView(context).apply {
                text = label
                gravity = Gravity.CENTER
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                setTextColor(palette.keyTextColor)
            }
            itemContainer.addView(tvLabel)

            return itemContainer
        }

        row.addView(createOptionCircle("🎨", "Theme") {
            onKeyClickListener?.invoke(KeyAction.OpenThemes)
        })

        row.addView(createOptionCircle("⚙️", "Settings") {
            isOptionsVisible = false
            buildKeyboard()
            onKeyClickListener?.invoke(KeyAction.OpenSettings)
        })

        row.addView(createOptionCircle("🌐", "Switch Layout") {
            isOptionsVisible = false
            onKeyClickListener?.invoke(KeyAction.SwitchInputMode(true))
        })

        row.addView(createOptionCircle("123", if (userPrefs.showNumberRow) "Hide # Row" else "Show # Row") {
            userPrefs.showNumberRow = !userPrefs.showNumberRow
            isOptionsVisible = false
            buildKeyboard()
        })

        root.addView(row)

        val row2 = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(12)
            }
        }

        row2.addView(createOptionCircle("</>", if (isDevMode) "ABC Mode" else "Dev Mode") {
            isDevMode = !isDevMode
            isSymbols = false
            isSymbolsShifted = false
            isOptionsVisible = false
            buildKeyboard()
        })

        row2.addView(createOptionCircle("🕶️", if (isIncognitoActive) "Incognito ON" else "Incognito") {
            isOptionsVisible = false
            onKeyClickListener?.invoke(KeyAction.ToggleIncognito)
        })

        row2.addView(createOptionCircle("📏", "Height +") {
            val next = if (userPrefs.keyboardHeightDp >= 320) 230 else userPrefs.keyboardHeightDp + 15
            userPrefs.keyboardHeightDp = next
        })

        row2.addView(createOptionCircle("⊡", if (userPrefs.floatingMode) "Dock" else "Float") {
            isOptionsVisible = false
            onKeyClickListener?.invoke(KeyAction.ToggleFloating)
        })

        row2.addView(createOptionCircle("↔", if (userPrefs.splitKeyboard) "Unsplit" else "Split") {
            userPrefs.splitKeyboard = !userPrefs.splitKeyboard
            isOptionsVisible = false
            buildKeyboard()
        })

        root.addView(row2)

        val closeBtn = TextView(context).apply {
            text = "✕ Back to Keyboard"
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setTextColor(palette.stripSecondaryText)
            setPadding(dp(16), dp(10), dp(16), dp(10))
            isClickable = true
            isFocusable = true
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(20)
                gravity = Gravity.CENTER_HORIZONTAL
            }
            background = GradientDrawable().apply {
                cornerRadius = dp(16).toFloat()
                setColor(palette.keySpecialColor)
            }
            setOnClickListener {
                isOptionsVisible = false
                buildKeyboard()
            }
        }
        root.addView(closeBtn)

        addView(root)
    }

    fun buildKeyboard() {
        applyResponsivePadding()
        popupDismissHandler.removeCallbacks(popupDismissRunnable)
        spaceDismissHandler.removeCallbacks(spaceDismissRunnable)
        keyActionHandler.removeCallbacksAndMessages(null)
        activeLongPressRunnable = null
        if (popupWindow.isShowing) {
            popupWindow.dismiss()
        }
        if (spacePopupWindow.isShowing) {
            spacePopupWindow.dismiss()
        }
        activePopupAnchor = null

        letterKeyViews.clear()
        letterKeyHintViews.clear()
        shiftKeyView = null
        spaceKeyView = null
        periodKeyView = null
        commaKeyView = null
        actionKeyView = null

        removeAllViews()

        if (isOptionsVisible) {
            buildOptionsPanel()
            return
        }

        if (isNumpadMode) {
            buildNumpadKeyboard()
            return
        }

        if (isDevMode) {
            buildDevKeyboard()
            return
        }

        if (isSymbols) {
            if (isSymbolsShifted) {
                buildShiftedSymbolsKeyboard()
            } else {
                buildSymbolsKeyboard()
            }
        } else {
            buildLetterKeyboard()
        }
    }

    private fun buildNumpadKeyboard() {
        val useBn = !isPhoneNumpad && userPrefs.bengaliDigits && isBangla
        val d1 = if (useBn) "১" else "1"
        val d2 = if (useBn) "২" else "2"
        val d3 = if (useBn) "৩" else "3"
        val d4 = if (useBn) "৪" else "4"
        val d5 = if (useBn) "৫" else "5"
        val d6 = if (useBn) "৬" else "6"
        val d7 = if (useBn) "৭" else "7"
        val d8 = if (useBn) "৮" else "8"
        val d9 = if (useBn) "৯" else "9"
        val d0 = if (useBn) "০" else "0"

        addRow(listOf("+", d1, d2, d3, "BACKSPACE"), hasSideSpacers = false, isNumberRow = false)
        addRow(listOf("-", d4, d5, d6, if (isPhoneNumpad) "(" else "SPACE"), hasSideSpacers = false, isNumberRow = false)
        addRow(listOf("*", d7, d8, d9, if (isPhoneNumpad) ")" else "#"), hasSideSpacers = false, isNumberRow = false)
        addRow(listOf("ABC", if (isPhoneNumpad) "*" else ",", d0, ".", "ACTION"), hasSideSpacers = false, isNumberRow = false)
    }

    private fun buildDevKeyboard() {
        val r1 = listOf("{", "}", "[", "]", "(", ")", "<", ">", "=", "!=")
        addRow(r1, hasSideSpacers = false, isNumberRow = false)

        val r2 = listOf("=>", "->", "&&", "||", "==", "===", "!", "&", "|", "^")
        addRow(r2, hasSideSpacers = false, isNumberRow = false)

        val r3 = listOf("TAB", ";", ":", "`", "~", "$", "\\", "/", "BACKSPACE")
        addRow(r3, hasSideSpacers = false, isNumberRow = false)

        val r4 = listOf("ABC", "\"", "'", "SPACE", "_", "ACTION")
        addRow(r4, hasSideSpacers = false, isNumberRow = false)
    }

    private fun buildLetterKeyboard() {
        // Optional 5th row: Number Row on top (always on for tablets, or if enabled in settings/password fields)
        if (userPrefs.showNumberRow || isAutoNumberRow || isTablet) {
            val numRow = if (userPrefs.bengaliDigits && isBangla) {
                listOf("১", "২", "৩", "৪", "৫", "৬", "৭", "৮", "৯", "০")
            } else {
                listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0")
            }
            addRow(numRow, hasSideSpacers = false, isNumberRow = true)
        }

        // Row 1: 10 keys (q to p)
        val r1 = listOf("q", "w", "e", "r", "t", "y", "u", "i", "o", "p")
        addRow(r1, hasSideSpacers = false, isNumberRow = false)

        // Row 2: 9 keys (a to l, centered with side spacers)
        val r2 = listOf("a", "s", "d", "f", "g", "h", "j", "k", "l")
        addRow(r2, hasSideSpacers = true, isNumberRow = false)

        // Row 3: Shift + 7 letters + Backspace
        val r3 = listOf("SHIFT", "z", "x", "c", "v", "b", "n", "m", "BACKSPACE")
        addRow(r3, hasSideSpacers = false, isNumberRow = false)

        // Row 4: ?123, Emoji, contextual comma/slash/at, space, period/dari, action
        val commaOrContextKey = when {
            isUriInput -> "/"
            isEmailInput -> "@"
            else -> ","
        }
        val r4 = listOf("?123", "EMOJI", commaOrContextKey, "SPACE", if (isBangla) "।" else ".", "ACTION")
        addRow(r4, hasSideSpacers = false, isNumberRow = false)
    }

    private fun buildSymbolsKeyboard() {
        // Row 1: 10 digits
        val r1 = if (isBangla) {
            listOf("১", "২", "৩", "৪", "৫", "৬", "৭", "৮", "৯", "০")
        } else {
            listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0")
        }
        addRow(r1, hasSideSpacers = false, isNumberRow = false)

        // Row 2: 10 symbols
        val r2 = listOf("@", "#", "৳", "%", "&", "*", "-", "+", "(", ")")
        addRow(r2, hasSideSpacers = false, isNumberRow = false)

        // Row 3: =\\< + 7 symbols + Backspace
        val r3 = listOf("=\\<", "!", "\"", "'", ":", ";", "/", "?", "BACKSPACE")
        addRow(r3, hasSideSpacers = false, isNumberRow = false)

        // Row 4: ABC, 1234 numpad, comma, space, period/dari, action
        val r4 = listOf("ABC", "NUMPAD", ",", "SPACE", if (isBangla) "।" else ".", "ACTION")
        addRow(r4, hasSideSpacers = false, isNumberRow = false)
    }

    private fun buildShiftedSymbolsKeyboard() {
        // Row 1: Math & currency symbols
        val r1 = listOf("~", "`", "|", "৲", "√", "π", "÷", "×", "{", "}")
        addRow(r1, hasSideSpacers = false, isNumberRow = false)

        // Row 2: Tab, currency, brackets
        val r2 = listOf("TAB", "£", "$", "%", "^", "°", "_", "=", "[", "]")
        addRow(r2, hasSideSpacers = false, isNumberRow = false)

        // Row 3: ?123, symbols, Backspace
        val r3 = listOf("?123", "↕", "®", "©", "™", "\\", "<", ">", "BACKSPACE")
        addRow(r3, hasSideSpacers = false, isNumberRow = false)

        // Row 4: ABC, 1234 numpad, comma, space, period/dari, action
        val r4 = listOf("ABC", "NUMPAD", ",", "SPACE", if (isBangla) "।" else ".", "ACTION")
        addRow(r4, hasSideSpacers = false, isNumberRow = false)
    }

    private fun addRow(keys: List<String>, hasSideSpacers: Boolean, isNumberRow: Boolean) {
        val rowWeight = if (isNumberRow) 0.82f else 1.0f
        val rowLayout = LinearLayout(context).apply {
            orientation = HORIZONTAL
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, 0, rowWeight)
            gravity = Gravity.CENTER_VERTICAL
        }

        if (hasSideSpacers) {
            val leftSpacer = View(context).apply {
                layoutParams = LayoutParams(0, LayoutParams.MATCH_PARENT, 0.5f)
            }
            rowLayout.addView(leftSpacer)
        }

        val isSplitActive = userPrefs.splitKeyboard && !isNumpadMode && (isTablet || isLandscape) && keys.size >= 7
        val splitIndex = if (isSplitActive) (keys.size + 1) / 2 else -1

        keys.forEachIndexed { idx, key ->
            if (isSplitActive && idx == splitIndex) {
                val centerGap = View(context).apply {
                    layoutParams = LayoutParams(0, LayoutParams.MATCH_PARENT, 1.4f)
                }
                rowLayout.addView(centerGap)
            }
            val keyView = createKeyView(key, isNumberRow)
            rowLayout.addView(keyView)
        }

        if (hasSideSpacers) {
            val rightSpacer = View(context).apply {
                layoutParams = LayoutParams(0, LayoutParams.MATCH_PARENT, 0.5f)
            }
            rowLayout.addView(rightSpacer)
        }

        addView(rowLayout)
    }

    private fun getKeyWeight(key: String): Float {
        if (isNumpadMode) {
            return when (key) {
                "SPACE" -> 1.15f
                "BACKSPACE", "ACTION", "RETURN", "ABC" -> 1.15f
                "+", "-", "*", "#", ",", "." -> 1.0f
                else -> 1.45f
            }
        }
        return when (key) {
            "SPACE" -> if (isSymbols) 4.2f else 4.3f
            "RETURN", "ACTION" -> 1.35f
            "SHIFT", "BACKSPACE" -> 1.35f
            "?123", "ABC", "=\\<", "NUMPAD" -> 1.25f
            "EMOJI", ",", "/", "@", ".", "।", "TAB", "↕" -> 1.0f
            "ESC", "CTRL" -> 1.0f
            else -> 1.0f
        }
    }

    private fun getHintForKey(key: String, isNumberRow: Boolean): Char? {
        if (!userPrefs.longPressSymbols || isNumberRow) return null
        if (key.length != 1) return null
        val ch = key.first()

        if (isSymbols) {
            if (!isSymbolsShifted) {
                if (isBangla && ch in '১'..'০') {
                    val idx = "১২৩৪৫৬৭৮৯০".indexOf(ch)
                    if (idx != -1) return "1234567890"[idx]
                } else if (!isBangla && ch in '0'..'9') {
                    val idx = "1234567890".indexOf(ch)
                    if (idx != -1) return "১২৩৪৫৬৭৮৯০"[idx]
                }
                return SYM2_HINTS[ch] ?: SYM3_HINTS[ch]
            }
            return null
        }

        val lower = ch.lowercaseChar()
        val numHints = if (userPrefs.bengaliDigits && isBangla) ROW1_HINTS_BN else ROW1_HINTS_EN
        val row1 = if (userPrefs.showNumberRow || isAutoNumberRow || isTablet) null else numHints[lower]
        return row1 ?: ROW2_HINTS[lower] ?: ROW3_HINTS[lower]
    }

    private fun createKeyView(key: String, isNumberRow: Boolean): View {
        val weight = getKeyWeight(key)
        val lp = LayoutParams(0, LayoutParams.MATCH_PARENT, weight).apply {
            setMargins(dp(2), dp(3), dp(2), dp(3))
        }

        val container = KeyFrameLayout(context).apply {
            layoutParams = lp
            background = createKeyBackground(key)
            isClickable = true
            isFocusable = true
            // Accessibility: TalkBack content description for each key
            contentDescription = when (key) {
                "SHIFT"               -> when {
                                            isCapsLocked -> "Caps Lock"
                                            isShifted -> "Shift ON"
                                            else -> "Shift"
                                         }
                "BACKSPACE"           -> "Backspace"
                "RETURN", "ACTION"    -> when (actionLabel) {
                                            "Search" -> "Search"
                                            "Done"   -> "Done"
                                            "Go"     -> "Go"
                                            "Next"   -> "Next"
                                            "Send"   -> "Send"
                                            else     -> "Return"
                                         }
                "SPACE"               -> "Space, ${getInputModeLabel()} layout"
                "EMOJI"               -> "Emoji picker"
                "?123"                -> "Switch to numbers and symbols"
                "NUMPAD"              -> "Switch to number pad"
                "ABC"                 -> "Switch to letters"
                "=\\<"                -> "Switch to more symbols"
                "TAB"                 -> "Tab"
                "BACKSPACE_WORD"      -> "Delete word"
                "ESC"                 -> "Escape"
                "CTRL"                -> "Control"
                "↕"                   -> "Resize keyboard"
                else                  -> if (key.length == 1) "Key ${getKeyCapLabel(key)}" else key
            }
        }

        val displayLabel = when (key) {
            "SHIFT" -> if (isCapsLocked) "⇪" else "⇧"
            "BACKSPACE" -> "⌫"
            "RETURN", "ACTION" -> when (actionLabel) {
                "Search" -> "🔍"
                else -> actionLabel
            }
            "SPACE" -> if (isNumpadMode) "␣" else getInputModeLabel()
            "EMOJI" -> "☺"
            "?123" -> "?123"
            "NUMPAD" -> "123"
            "ABC" -> "ABC"
            "=\\<" -> "=\\<"
            "TAB" -> "⇥"
            "↕" -> "↕"
            "ESC" -> "Esc"
            "CTRL" -> "Ctrl"
            else -> if (isSymbols || isDevMode || isNumpadMode || isNumberRow) {
                if (isShifted) key.uppercase() else key
            } else {
                getKeyCapLabel(key)
            }
        }

        val tv = TextView(context).apply {
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, getKeyTextSize(key, isNumberRow))
            typeface = if (key in listOf("?123", "ABC", "NUMPAD", "=\\<", "RETURN", "ACTION") || (!isSpecialKey(key) && key != "SPACE")) {
                Typeface.DEFAULT_BOLD
            } else {
                Typeface.DEFAULT
            }
            setTextColor(getKeyTextColor(key))
            layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
            text = if (key == "SPACE" && !isNumpadMode) "◀   $displayLabel   ▶" else displayLabel
        }
        container.addView(tv)

        // Cache view references for instant zero-allocation updates
        if (!isNumberRow && !isSymbols && !isDevMode && !isNumpadMode) {
            if (key.length == 1 && key[0] in 'a'..'z') {
                letterKeyViews[key] = tv
            }
            when (key) {
                "SHIFT" -> shiftKeyView = tv
                "SPACE" -> spaceKeyView = tv
                ".", "।" -> periodKeyView = tv
                ",", "/", "@" -> commaKeyView = tv
                "ACTION", "RETURN" -> actionKeyView = tv
            }
        } else if (isDevMode) {
            when (key) {
                "SPACE" -> spaceKeyView = tv
                "ACTION", "RETURN" -> actionKeyView = tv
            }
        }

        // Show superscript symbol hint on keys
        val hintChar = getHintForKey(key, isNumberRow)
        if (hintChar != null) {
            val hintTv = TextView(context).apply {
                text = hintChar.toString()
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
                setTextColor(palette.keyHintColor)
                gravity = Gravity.TOP or Gravity.END
                setPadding(0, dp(2), dp(4), 0)
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    Gravity.TOP or Gravity.END
                )
            }
            if (!isNumberRow && !isSymbols && key.length == 1 && key[0] in 'a'..'z') {
                letterKeyHintViews[key] = hintTv
            }
            container.addView(hintTv)
        }

        // Subscript '...' on keys with long-press menus (,, ., ।, @, ACTION, or extended symbols)
        val hasPopupChoices = key in listOf(",", ".", "।", "ACTION", "RETURN") ||
            (isUriInput && key == "/") ||
            (isEmailInput && key == "@") ||
            EXTENDED_LONG_PRESS_CHOICES.containsKey(key)
        if (hasPopupChoices) {
            val dotsTv = TextView(context).apply {
                text = "..."
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 8f)
                setTextColor(palette.keyHintColor)
                gravity = Gravity.BOTTOM or Gravity.END
                setPadding(0, 0, dp(4), dp(1))
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    Gravity.BOTTOM or Gravity.END
                )
            }
            container.addView(dotsTv)
        }

        // Setup interaction based on key type
        when (key) {
            "BACKSPACE" -> setupBackspaceGestures(container)
            "SPACE" -> setupSpacebarInteractions(container)
            else -> setupNormalKeyTouch(container, key, hintChar, isNumberRow)
        }

        return container
    }

    private fun setupSpacebarInteractions(view: View) {
        var startX = 0f
        var lastScrubX = 0f
        var hasMovedAction = false
        var isLongPressed = false
        val langSwipeThreshold = dp(26)
        val scrubStepPx = dp(16).toFloat()
        val longPressRunnable = Runnable {
            if (!hasMovedAction) {
                isLongPressed = true
                performHaptic()
                hideSpacePopup()
                onKeyClickListener?.invoke(KeyAction.SwitchImePicker)
            }
        }

        view.setOnTouchListener { v, event ->
            try {
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        startX = event.x
                        lastScrubX = event.x
                        hasMovedAction = false
                        isLongPressed = false
                        v.isPressed = true
                        performHaptic()
                        playKeySound()
                        if (!isNumpadMode) {
                            showSpacePopup(v, getInputModeLabel())
                        }
                        activeLongPressRunnable?.let { keyActionHandler.removeCallbacks(it) }
                        activeLongPressRunnable = longPressRunnable
                        keyActionHandler.postDelayed(longPressRunnable, (userPrefs.longPressDelayMs + 70).toLong())
                        true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val dxTotal = event.x - startX
                        if (isNumpadMode) return@setOnTouchListener true
                        if (userPrefs.cursorScrubbing) {
                            val scrubDelta = event.x - lastScrubX
                            if (Math.abs(scrubDelta) >= scrubStepPx) {
                                keyActionHandler.removeCallbacks(longPressRunnable)
                                hasMovedAction = true
                                val steps = (scrubDelta / scrubStepPx).toInt()
                                lastScrubX += steps * scrubStepPx
                                showSpacePopup(v, "◀ Cursor ▶")
                                val count = kotlin.math.abs(steps)
                                val action = if (steps > 0) KeyAction.CursorRight else KeyAction.CursorLeft
                                for (i in 0 until count) {
                                    performHaptic()
                                    onKeyClickListener?.invoke(action)
                                }
                            }
                        } else if (!hasMovedAction && Math.abs(dxTotal) > langSwipeThreshold) {
                            keyActionHandler.removeCallbacks(longPressRunnable)
                            hasMovedAction = true
                            val forward = dxTotal > 0f
                            performHaptic()
                            playKeySound()
                            onKeyClickListener?.invoke(KeyAction.SwitchInputMode(forward))
                            showSpacePopup(v, getInputModeLabel())
                        }
                        true
                    }
                    MotionEvent.ACTION_UP -> {
                        keyActionHandler.removeCallbacks(longPressRunnable)
                        v.isPressed = false
                        hideSpacePopup()
                        if (!hasMovedAction && !isLongPressed) {
                            v.performClick()
                            onKeyClickListener?.invoke(KeyAction.Space)
                        }
                        hasMovedAction = false
                        isLongPressed = false
                        true
                    }
                    MotionEvent.ACTION_CANCEL -> {
                        keyActionHandler.removeCallbacks(longPressRunnable)
                        v.isPressed = false
                        hideSpacePopup()
                        hasMovedAction = false
                        isLongPressed = false
                        true
                    }
                    else -> false
                }
            } catch (_: Exception) {
                false
            }
        }
    }

    private fun setupNormalKeyTouch(
        container: View,
        key: String,
        hintChar: Char?,
        isNumberRow: Boolean
    ) {
        val isLetterOrNum = !isSpecialKey(key) && key.length == 1
        var hasLongPressed = false
        var isInsideKey = false

        val longPressRunnable = Runnable {
            if (isInsideKey && !hasLongPressed) {
                hasLongPressed = true
                container.isPressed = false
                hideKeyPopup(container)
                performHaptic()
                playKeySound()
                when {
                    key == "@" && isEmailInput -> {
                        showQuickChoicesPopup(container, QUICK_EMAIL_CHOICES)
                    }
                    (key == "." || key == "।") && isEmailInput -> {
                        showQuickChoicesPopup(container, QUICK_EMAIL_CHOICES)
                    }
                    (key == "." || key == "।") && userPrefs.quickPunctuationPopup -> {
                        showQuickChoicesPopup(container, QUICK_PUNCT_CHOICES)
                    }
                    EXTENDED_LONG_PRESS_CHOICES.containsKey(key) -> {
                        showQuickChoicesPopup(container, EXTENDED_LONG_PRESS_CHOICES[key]!!)
                    }
                    hintChar != null -> {
                        onKeyClickListener?.invoke(KeyAction.CharacterKey(hintChar))
                        if (isShifted && !isCapsLocked) {
                            setShift(false, lockCaps = false)
                        }
                    }
                    key == "," -> {
                        onKeyClickListener?.invoke(KeyAction.OpenSettings)
                    }
                    key == "." || key == "।" -> {
                        onKeyClickListener?.invoke(KeyAction.CharacterKey('?'))
                    }
                    key == "ACTION" || key == "RETURN" -> {
                        onKeyClickListener?.invoke(KeyAction.InsertNewline)
                    }
                }
            }
        }

        container.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    hasLongPressed = false
                    isInsideKey = true
                    v.isPressed = true
                    performHaptic()
                    playKeySound()
                    if (isLetterOrNum) {
                        val currentLabel = if (isSymbols || isDevMode || isNumpadMode || isNumberRow) {
                            if (isShifted) key.uppercase() else key
                        } else {
                            getKeyCapLabel(key)
                        }
                        showKeyPopup(v, currentLabel)
                    }
                    activeLongPressRunnable?.let { keyActionHandler.removeCallbacks(it) }
                    activeLongPressRunnable = longPressRunnable
                    keyActionHandler.postDelayed(longPressRunnable, userPrefs.longPressDelayMs.toLong())
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val slop = dp(24)
                    if (event.x < -slop || event.x > v.width + slop || event.y < -slop || event.y > v.height + slop) {
                        if (isInsideKey) {
                            isInsideKey = false
                            v.isPressed = false
                            keyActionHandler.removeCallbacks(longPressRunnable)
                            hideKeyPopup(v)
                        }
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    keyActionHandler.removeCallbacks(longPressRunnable)
                    v.isPressed = false
                    hideKeyPopup(v)
                    if (isInsideKey && !hasLongPressed) {
                        v.performClick()
                        handleKeyClick(key)
                    }
                    isInsideKey = false
                    hasLongPressed = false
                    true
                }
                MotionEvent.ACTION_CANCEL -> {
                    keyActionHandler.removeCallbacks(longPressRunnable)
                    v.isPressed = false
                    hideKeyPopup(v)
                    isInsideKey = false
                    hasLongPressed = false
                    true
                }
                else -> false
            }
        }
    }

    private fun setupBackspaceGestures(view: View) {
        var startX = 0f
        var isSwipingWord = false
        var previewWordCount = 0
        var isRepeating = false
        var repeatCount = 0

        val repeatRunnable = object : Runnable {
            override fun run() {
                if (isRepeating && !isSwipingWord) {
                    performHaptic()
                    playKeySound()
                    onKeyClickListener?.invoke(KeyAction.Backspace)
                    repeatCount++
                    val nextDelay = if (repeatCount > 15) 35L else 55L
                    repeatHandler.postDelayed(this, nextDelay)
                }
            }
        }

        view.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    v.isPressed = true
                    startX = event.x
                    isSwipingWord = false
                    previewWordCount = 0
                    isRepeating = true
                    repeatCount = 0
                    performHaptic()
                    playKeySound()
                    onKeyClickListener?.invoke(KeyAction.Backspace)
                    repeatHandler.postDelayed(repeatRunnable, 350L)
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.x - startX
                    if (userPrefs.swipeDeleteWords && (dx < -dp(24) || isSwipingWord)) {
                        if (!isSwipingWord) {
                            isSwipingWord = true
                            isRepeating = false
                            repeatHandler.removeCallbacks(repeatRunnable)
                        }
                        val nextCount = if (dx >= -dp(16)) 0 else ((-dx - dp(24)) / dp(28)).toInt() + 1
                        if (nextCount != previewWordCount) {
                            previewWordCount = nextCount
                            performHaptic()
                            onKeyClickListener?.invoke(KeyAction.SwipeDeletePreview(previewWordCount))
                        }
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    v.isPressed = false
                    isRepeating = false
                    repeatHandler.removeCallbacks(repeatRunnable)
                    if (isSwipingWord) {
                        if (previewWordCount > 0) {
                            onKeyClickListener?.invoke(KeyAction.SwipeDeleteCommit(previewWordCount))
                        } else {
                            onKeyClickListener?.invoke(KeyAction.SwipeDeleteCancel)
                        }
                        isSwipingWord = false
                        previewWordCount = 0
                    } else {
                        v.performClick()
                    }
                    true
                }
                MotionEvent.ACTION_CANCEL -> {
                    v.isPressed = false
                    isRepeating = false
                    repeatHandler.removeCallbacks(repeatRunnable)
                    if (isSwipingWord) {
                        onKeyClickListener?.invoke(KeyAction.SwipeDeleteCancel)
                        isSwipingWord = false
                        previewWordCount = 0
                    }
                    true
                }
                else -> false
            }
        }
    }

    private fun getKeyTextSize(key: String, isNumberRow: Boolean): Float {
        val base = when {
            isNumberRow -> 17f
            key == "SPACE" -> 14.5f
            key in listOf("SHIFT", "BACKSPACE") -> 18f
            key in listOf("?123", "ABC", "NUMPAD", "=\\<") -> 13.5f
            key in listOf("RETURN", "ACTION") -> 14f
            key in listOf("EMOJI", "TAB", "↕") -> 17f
            key in listOf("ESC", "CTRL") -> 12f
            key.length >= 2 -> 14.5f
            else -> 21f
        }
        return when {
            isTablet -> base * 1.06f
            isLandscape -> base * 0.90f
            else -> base
        }
    }

    private fun getKeyTextColor(key: String): Int = when (key) {
        "SHIFT" -> when {
            isCapsLocked -> Color.parseColor("#34d399")
            isShifted -> palette.stripPrimaryBorder
            else -> palette.keyTextColor
        }
        "SPACE" -> Color.parseColor("#a8a9af")
        "?123", "ABC", "NUMPAD", "=\\<", "ACTION", "RETURN" -> Color.WHITE
        else -> palette.keyTextColor
    }

    private fun isSpecialKey(key: String): Boolean =
        key in listOf(
            "SHIFT", "BACKSPACE", "RETURN", "ACTION",
            "?123", "ABC", "NUMPAD", "=\\<", "EMOJI",
            "TAB", "↕", "ESC", "CTRL"
        )

    private fun createKeyBackground(key: String): StateListDrawable {
        val normalColor = when {
            isSpecialKey(key) -> palette.keySpecialColor
            else -> palette.keyNormalColor
        }

        val normal = GradientDrawable().apply {
            cornerRadius = dp(6).toFloat()
            setColor(normalColor)
            if (userPrefs.showKeyBorders) {
                setStroke(dp(1), palette.keyBorderColor)
            }
        }

        val pressed = GradientDrawable().apply {
            cornerRadius = dp(6).toFloat()
            setColor(palette.keyPressedColor)
        }

        return StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_pressed), pressed)
            addState(intArrayOf(), normal)
        }
    }

    private fun handleKeyClick(key: String) {
        when (key) {
            "SHIFT" -> toggleShift()
            "BACKSPACE" -> onKeyClickListener?.invoke(KeyAction.Backspace)
            "SPACE" -> onKeyClickListener?.invoke(KeyAction.Space)
            "RETURN", "ACTION" -> onKeyClickListener?.invoke(KeyAction.Return)
            "EMOJI" -> onKeyClickListener?.invoke(KeyAction.ToggleEmoji)
            "ESC" -> onKeyClickListener?.invoke(KeyAction.Esc)
            "TAB" -> onKeyClickListener?.invoke(KeyAction.Tab)
            "CTRL" -> onKeyClickListener?.invoke(KeyAction.Ctrl)
            "=\\<" -> {
                isSymbolsShifted = true
                buildKeyboard()
            }
            "?123" -> {
                if (isSymbolsShifted) {
                    isSymbolsShifted = false
                    buildKeyboard()
                } else {
                    isSymbols = true
                    isSymbolsShifted = false
                    buildKeyboard()
                    onKeyClickListener?.invoke(KeyAction.ToggleSymbols)
                }
            }
            "NUMPAD" -> {
                isNumpadMode = true
                isPhoneNumpad = false
                isSymbols = false
                isSymbolsShifted = false
                isDevMode = false
                buildKeyboard()
            }
            "ABC" -> {
                isSymbols = false
                isSymbolsShifted = false
                isNumpadMode = false
                isPhoneNumpad = false
                isDevMode = false
                buildKeyboard()
                onKeyClickListener?.invoke(KeyAction.ToggleSymbols)
            }
            else -> {
                if (key.length > 1) {
                    onKeyClickListener?.invoke(KeyAction.StringKey(key))
                } else {
                    val ch = when (key) {
                        "." -> if (isBangla && !isNumpadMode) '।' else '.'
                        "।" -> '।'
                        "," -> ','
                        "/" -> '/'
                        else -> if (isShifted) key.uppercase().first() else key.first()
                    }
                    onKeyClickListener?.invoke(KeyAction.CharacterKey(ch))
                    if (isShifted && !isCapsLocked) {
                        setShift(false, lockCaps = false)
                    }
                }
            }
        }
    }

    override fun onDetachedFromWindow() {
        popupDismissHandler.removeCallbacksAndMessages(null)
        spaceDismissHandler.removeCallbacksAndMessages(null)
        keyActionHandler.removeCallbacksAndMessages(null)
        activeLongPressRunnable = null
        if (popupWindow.isShowing) {
            popupWindow.dismiss()
        }
        if (spacePopupWindow.isShowing) {
            spacePopupWindow.dismiss()
        }
        if (quickChoicesPopup.isShowing) {
            quickChoicesPopup.dismiss()
        }
        repeatHandler.removeCallbacksAndMessages(null)
        super.onDetachedFromWindow()
    }

    private fun dp(value: Int): Int =
        (value * context.resources.displayMetrics.density).toInt()
}
