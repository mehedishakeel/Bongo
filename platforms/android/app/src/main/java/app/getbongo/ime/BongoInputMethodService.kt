package app.getbongo.ime

import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.res.Configuration
import android.inputmethodservice.InputMethodService
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.ExtractedTextRequest
import android.view.inputmethod.InlineSuggestionsRequest
import android.view.inputmethod.InlineSuggestionsResponse
import android.view.inputmethod.InputMethodManager
import android.widget.inline.InlinePresentationSpec
import android.util.Size
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import app.getbongo.ime.ui.VoicePermissionActivity
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import java.io.File
import app.getbongo.ime.engine.BongoEngine
import app.getbongo.ime.engine.EnglishLexicon
import app.getbongo.ime.model.ClipboardEntry
import app.getbongo.ime.model.ClipboardStoreLogic
import app.getbongo.ime.model.ThemePalette
import app.getbongo.ime.model.UserPreferences
import app.getbongo.ime.ui.BongoKeyboardView
import app.getbongo.ime.ui.CandidateStripView
import app.getbongo.ime.ui.ClipboardKeyboardView
import app.getbongo.ime.ui.EmojiKeyboardView
import app.getbongo.ime.ui.SettingsActivity
import app.getbongo.ime.ui.TextEditorKeyboardView
import app.getbongo.ime.model.ClipboardEntityExtractor
import app.getbongo.ime.util.MathEvaluator

/**
 * Main Android InputMethodService for Bongo.
 * Handles input routing between soft/hardware keyboard, the Bongo phonetic engine,
 * candidate selection strip, shortcuts toolbar (Ctrl, Tab, Esc, Clipboard, Voice),
 * emoji panel, and the target application's InputConnection.
 */
class BongoInputMethodService : InputMethodService() {

    private lateinit var bongoEngine: BongoEngine
    private lateinit var userPrefs: UserPreferences
    private lateinit var userDictionary: app.getbongo.ime.model.UserDictionaryManager
    private var keyboardView: BongoKeyboardView? = null
    private var emojiKeyboardView: EmojiKeyboardView? = null
    private var clipboardKeyboardView: ClipboardKeyboardView? = null
    private var textEditorKeyboardView: TextEditorKeyboardView? = null
    private var candidateStripView: CandidateStripView? = null
    private var keyboardFrame: FrameLayout? = null
    private var keyboardContainer: LinearLayout? = null
    private var leftOneHandedBar: LinearLayout? = null
    private var rightOneHandedBar: LinearLayout? = null
    private var dividerView: View? = null
    private var rootView: FrameLayout? = null
    private var floatingCard: LinearLayout? = null
    private var floatingHandleBar: LinearLayout? = null

    private var isBanglaMode = true
    private var isCtrlActive = false
    private var isManualIncognito = false
    private var isEmojiSearchMode = false
    private var isClipboardSearchMode = false
    private var isMathCandidateActive = false
    private var isTextSelecting = false
    private val stripSearchRaw = StringBuilder()

    private data class UndoEntry(val text: String, val isDelete: Boolean)
    private val undoStack = ArrayDeque<UndoEntry>()
    private val redoStack = ArrayDeque<UndoEntry>()
    private var englishActivePrefixLen = 0
    private var reEditBeforeLen = 0
    private var reEditAfterLen = 0
    private var suppressNextSelectionReEdit = false
    private val recentPhoneticMap = object : LinkedHashMap<String, String>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>?): Boolean = size > 40
    }
    private var lastSpaceTime = 0L

    private val clipboardEntries = mutableListOf<ClipboardEntry>()
    private var clipboardManager: ClipboardManager? = null
    private var lastSeenClipTimestamp: Long = -1L
    private val clipListener = ClipboardManager.OnPrimaryClipChangedListener {
        updateLatestClip()
    }

    private val prefChangeListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        handlePreferenceChange(key)
    }

    override fun onCreate() {
        super.onCreate()
        bongoEngine = BongoEngine()
        userPrefs = UserPreferences(this)
        userDictionary = app.getbongo.ime.model.UserDictionaryManager(this)
        bongoEngine.customShortcuts = userDictionary.getShortcuts()
        bongoEngine.learnedSelections = userPrefs.getLearnedSelections()
        bongoEngine.setLayout(userPrefs.keyboardLayout)
        Thread { bongoEngine.warmUp() }.apply {
            isDaemon = true
            start()
        }
        userPrefs.registerListener(prefChangeListener)

        // Load persistent structured clipboard history (auto-pruning expired sensitive entries)
        clipboardEntries.clear()
        clipboardEntries.addAll(userPrefs.getClipboardEntries())
        userPrefs.saveClipboardEntries(clipboardEntries)

        try {
            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            clipboardManager = cm
            cm?.addPrimaryClipChangedListener(clipListener)
        } catch (_: Exception) {}
    }

    private fun isPasswordField(info: EditorInfo?): Boolean {
        val inputType = info?.inputType ?: 0
        val inputClass = inputType and EditorInfo.TYPE_MASK_CLASS
        val inputVariation = inputType and EditorInfo.TYPE_MASK_VARIATION
        return (inputClass == EditorInfo.TYPE_CLASS_TEXT) && (
            inputVariation == EditorInfo.TYPE_TEXT_VARIATION_PASSWORD ||
            inputVariation == EditorInfo.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD ||
            inputVariation == EditorInfo.TYPE_TEXT_VARIATION_WEB_PASSWORD
        )
    }

    private fun isIncognito(): Boolean {
        val info = currentInputEditorInfo
        val noPersonalized = ((info?.imeOptions ?: 0) and EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING) != 0
        return isManualIncognito || noPersonalized || isPasswordField(info)
    }

    private fun updateLatestClip() {
        if (isIncognito()) return
        try {
            val cm = clipboardManager ?: return
            val desc = cm.primaryClipDescription ?: return
            val isOsSensitive = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                desc.extras?.getBoolean(ClipDescription.EXTRA_IS_SENSITIVE, false) == true
            } else {
                false
            }
            // Never read or log OS-marked passwords/sensitive tokens
            if (isOsSensitive) return

            val ts = desc.timestamp
            if (ts > 0L && ts == lastSeenClipTimestamp) return
            lastSeenClipTimestamp = ts

            val clip = cm.primaryClip
            if (clip != null && clip.itemCount > 0) {
                val text = clip.getItemAt(0)?.coerceToText(this)?.toString()?.trim()
                if (!text.isNullOrEmpty()) {
                    val updated = ClipboardStoreLogic.addText(clipboardEntries, text)
                    clipboardEntries.clear()
                    clipboardEntries.addAll(updated)
                    userPrefs.saveClipboardEntries(clipboardEntries)
                    clipboardKeyboardView?.setEntries(clipboardEntries)

                    val entities = ClipboardEntityExtractor.extract(text)
                    if (entities.isNotEmpty() && !bongoEngine.hasSession() &&
                        !isEmojiSearchMode && !isClipboardSearchMode
                    ) {
                        candidateStripView?.showEntityChips(entities) { entity ->
                            currentInputConnection?.commitText(entity.value, 1)
                        }
                    }
                }
            }
        } catch (_: Exception) {}
    }

    override fun onCreateInputView(): View {
        val palette = ThemePalette.getPalette(userPrefs.theme, this)

        val root = FrameLayout(this).apply {
            setBackgroundColor(if (userPrefs.floatingMode) Color.TRANSPARENT else palette.surfaceColor)
        }
        rootView = root

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        floatingCard = card

        val handleBar = createFloatingHandleBar(palette)
        floatingHandleBar = handleBar

        candidateStripView = CandidateStripView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(44)
            )
            applyTheme(palette)
            onCandidateSelected = { index, candidate ->
                handleCandidateSelection(index, candidate)
            }
            onShortcutAction = { action ->
                handleShortcutAction(action)
            }
        }

        val divider = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(1)
            )
            setBackgroundColor(palette.dividerColor)
        }
        dividerView = divider

        val containerLayout = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(getTargetKeyboardHeight())
            )
        }
        keyboardContainer = containerLayout

        val leftBar = createOneHandedSideBar(isLeft = true)
        leftOneHandedBar = leftBar

        val frame = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                0,
                LinearLayout.LayoutParams.MATCH_PARENT,
                1f
            )
        }
        keyboardFrame = frame

        val rightBar = createOneHandedSideBar(isLeft = false)
        rightOneHandedBar = rightBar

        keyboardView = BongoKeyboardView(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            setInputMode(isBanglaMode, userPrefs.keyboardLayout)
            applyTheme(palette)
            onKeyClickListener = { action ->
                handleKeyAction(action)
            }
        }

        emojiKeyboardView = EmojiKeyboardView(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            visibility = View.GONE
            onEmojiSelected = { emoji ->
                currentInputConnection?.commitText(emoji, 1)
            }
            onBackToKeyboard = {
                showKeyboard()
            }
            onBackspace = {
                sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL)
            }
            onStartTypeSearch = {
                startEmojiSearch()
            }
        }

        clipboardKeyboardView = ClipboardKeyboardView(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            visibility = View.GONE
            applyTheme(palette)
            setEntries(clipboardEntries)
            onPasteEntry = { entry ->
                currentInputConnection?.commitText(entry.text, 1)
                showKeyboard()
            }
            onTogglePin = { id ->
                val updated = ClipboardStoreLogic.togglePin(clipboardEntries, id)
                clipboardEntries.clear()
                clipboardEntries.addAll(updated)
                userPrefs.saveClipboardEntries(clipboardEntries)
                setEntries(clipboardEntries)
            }
            onDeleteEntry = { id ->
                val updated = ClipboardStoreLogic.deleteById(clipboardEntries, id)
                clipboardEntries.clear()
                clipboardEntries.addAll(updated)
                userPrefs.saveClipboardEntries(clipboardEntries)
                setEntries(clipboardEntries)
            }
            onClearUnpinned = {
                val updated = ClipboardStoreLogic.clearUnpinned(clipboardEntries)
                if (updated.size == clipboardEntries.size && clipboardEntries.isNotEmpty()) {
                    clipboardEntries.clear()
                } else {
                    clipboardEntries.clear()
                    clipboardEntries.addAll(updated)
                }
                userPrefs.saveClipboardEntries(clipboardEntries)
                setEntries(clipboardEntries)
            }
            onStartSearch = {
                startClipboardSearch()
            }
            onBackToKeyboard = {
                showKeyboard()
            }
            onBackspace = {
                sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL)
            }
        }

        frame.addView(keyboardView)
        frame.addView(emojiKeyboardView)
        frame.addView(clipboardKeyboardView)

        textEditorKeyboardView = TextEditorKeyboardView(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            visibility = View.GONE
            applyTheme(palette)
            onCommand = { cmd ->
                handleTextEditorCommand(cmd)
            }
        }
        frame.addView(textEditorKeyboardView)

        containerLayout.addView(leftBar)
        containerLayout.addView(frame)
        containerLayout.addView(rightBar)
        applyOneHandedMode()

        card.addView(handleBar)
        card.addView(candidateStripView)
        card.addView(divider)
        card.addView(containerLayout)
        root.addView(card)
        applyFloatingMode(palette)

        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val navBars = insets.getInsets(WindowInsetsCompat.Type.navigationBars())
            if (v.paddingBottom != navBars.bottom) {
                v.setPadding(v.paddingLeft, v.paddingTop, v.paddingRight, navBars.bottom)
            }
            insets
        }

        return root
    }

    private fun createFloatingHandleBar(palette: ThemePalette): LinearLayout {
        var dragStartRawX = 0f
        var dragStartRawY = 0f
        var origX = 0
        var origY = 0
        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(28))
            setPadding(dp(12), dp(2), dp(8), dp(2))
            setBackgroundColor(palette.keySpecialColor)

            val dragGrip = TextView(context).apply {
                text = "⠿  Floating · Drag"
                textSize = 11.5f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(palette.stripSecondaryText)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f)
                gravity = Gravity.CENTER_VERTICAL
            }

            val dockBtn = TextView(context).apply {
                text = "⤢ Dock"
                textSize = 11.5f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(palette.stripPrimaryBorder)
                setPadding(dp(8), dp(2), dp(8), dp(2))
                isClickable = true
                isFocusable = true
                setOnClickListener {
                    userPrefs.floatingMode = false
                    applyFloatingMode(ThemePalette.getPalette(userPrefs.theme, this@BongoInputMethodService))
                }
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
                        val screenW = resources.displayMetrics.widthPixels
                        val maxX = (screenW - card.width - dp(6)).coerceAtLeast(dp(6))
                        val dx = (event.rawX - dragStartRawX).toInt()
                        val dy = (event.rawY - dragStartRawY).toInt()
                        lp.leftMargin = (origX + dx).coerceIn(dp(6), maxX)
                        lp.bottomMargin = (origY - dy).coerceIn(dp(8), dp(260))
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

    private fun applyFloatingMode(palette: ThemePalette) {
        val root = rootView ?: return
        val card = floatingCard ?: return
        val handle = floatingHandleBar
        if (userPrefs.floatingMode) {
            root.setBackgroundColor(Color.TRANSPARENT)
            val screenW = resources.displayMetrics.widthPixels
            val cardW = dp(316).coerceAtMost((screenW * 0.90f).toInt())
            val maxX = (screenW - cardW - dp(6)).coerceAtLeast(dp(6))
            val lp = FrameLayout.LayoutParams(cardW, FrameLayout.LayoutParams.WRAP_CONTENT).apply {
                gravity = Gravity.BOTTOM or Gravity.START
                leftMargin = userPrefs.floatingOffsetX.coerceIn(dp(6), maxX)
                bottomMargin = userPrefs.floatingOffsetY.coerceIn(dp(8), dp(260))
            }
            card.layoutParams = lp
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

    override fun onComputeInsets(outInsets: Insets) {
        super.onComputeInsets(outInsets)
        val root = rootView ?: return
        if (!root.isAttachedToWindow || root.height <= 0) return
        val windowHeight = window?.window?.decorView?.height ?: return
        if (windowHeight > 0) {
            val card = floatingCard
            if (userPrefs.floatingMode && card != null && card.width > 0 && card.height > 0) {
                val loc = IntArray(2)
                card.getLocationInWindow(loc)
                outInsets.contentTopInsets = windowHeight
                outInsets.visibleTopInsets = windowHeight
                outInsets.touchableInsets = Insets.TOUCHABLE_INSETS_REGION
                outInsets.touchableRegion.set(loc[0], loc[1], loc[0] + card.width, loc[1] + card.height)
            } else {
                val top = (windowHeight - root.height).coerceAtLeast(0)
                outInsets.contentTopInsets = top
                outInsets.visibleTopInsets = top
                outInsets.touchableInsets = Insets.TOUCHABLE_INSETS_VISIBLE
            }
        }
    }

    private fun showKeyboard() {
        emojiKeyboardView?.visibility = View.GONE
        clipboardKeyboardView?.visibility = View.GONE
        textEditorKeyboardView?.visibility = View.GONE
        keyboardView?.visibility = View.VISIBLE
        candidateStripView?.visibility = View.VISIBLE
    }

    private fun showEmojiKeyboard() {
        exitSearchModes(restoreShortcuts = false)
        commitOngoingComposition()
        keyboardView?.visibility = View.GONE
        clipboardKeyboardView?.visibility = View.GONE
        textEditorKeyboardView?.visibility = View.GONE
        candidateStripView?.visibility = View.GONE
        emojiKeyboardView?.visibility = View.VISIBLE
    }

    private fun showClipboardKeyboard() {
        exitSearchModes(restoreShortcuts = false)
        commitOngoingComposition()
        updateLatestClip()
        clipboardKeyboardView?.setEntries(clipboardEntries)
        keyboardView?.visibility = View.GONE
        emojiKeyboardView?.visibility = View.GONE
        textEditorKeyboardView?.visibility = View.GONE
        candidateStripView?.visibility = View.GONE
        clipboardKeyboardView?.visibility = View.VISIBLE
    }

    private fun showTextEditorKeyboard() {
        exitSearchModes(restoreShortcuts = false)
        commitOngoingComposition()
        syncUndoRedoUi()
        keyboardView?.visibility = View.GONE
        emojiKeyboardView?.visibility = View.GONE
        clipboardKeyboardView?.visibility = View.GONE
        candidateStripView?.visibility = View.GONE
        textEditorKeyboardView?.visibility = View.VISIBLE
    }

    private fun startEmojiSearch() {
        commitOngoingComposition()
        bongoEngine.resetSession()
        stripSearchRaw.clear()
        isClipboardSearchMode = false
        isEmojiSearchMode = true
        showKeyboard()
        updateEmojiSearchStrip()
    }

    private fun startClipboardSearch() {
        commitOngoingComposition()
        bongoEngine.resetSession()
        stripSearchRaw.clear()
        isEmojiSearchMode = false
        isClipboardSearchMode = true
        showKeyboard()
        updateClipboardSearchStrip()
    }

    private fun exitSearchModes(restoreShortcuts: Boolean = true) {
        if (!isEmojiSearchMode && !isClipboardSearchMode) return
        isEmojiSearchMode = false
        isClipboardSearchMode = false
        stripSearchRaw.clear()
        bongoEngine.resetSession()
        if (restoreShortcuts) {
            candidateStripView?.clear()
        }
    }

    private fun updateEmojiSearchStrip() {
        val raw = stripSearchRaw.toString()
        val bangla = if (raw.isNotEmpty() && isBanglaMode) bongoEngine.preedit else ""
        val displayQuery = if (bangla.isNotEmpty() && bangla != raw) "$bangla ($raw)" else raw
        val matches = EmojiKeyboardView.searchEmojis(raw, bangla)
        candidateStripView?.showEmojiSearchBar(
            query = displayQuery,
            matches = matches,
            onEmojiPick = { emoji ->
                currentInputConnection?.commitText(emoji, 1)
                emojiKeyboardView?.recordEmojiUsed(emoji)
                exitSearchModes(restoreShortcuts = true)
            },
            onClose = {
                exitSearchModes(restoreShortcuts = true)
            }
        )
    }

    private fun updateClipboardSearchStrip() {
        val raw = stripSearchRaw.toString()
        val matches = ClipboardStoreLogic.search(clipboardEntries, raw).map { it.text }
        candidateStripView?.showSearchBar(
            placeholder = "ক্লিপবোর্ড খুঁজুন...",
            query = raw,
            matches = matches,
            emptyText = "মিলছে না",
            isEmojiSize = false,
            onPick = { clipText ->
                currentInputConnection?.commitText(clipText, 1)
                exitSearchModes(restoreShortcuts = true)
            },
            onClose = {
                exitSearchModes(restoreShortcuts = true)
            }
        )
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        exitSearchModes(restoreShortcuts = false)
        isMathCandidateActive = false
        isTextSelecting = false
        englishActivePrefixLen = 0
        reEditBeforeLen = 0
        reEditAfterLen = 0
        undoStack.clear()
        redoStack.clear()
        syncUndoRedoUi()
        showKeyboard()
        resetComposition()
        bongoEngine.customShortcuts = userDictionary.getShortcuts()

        val incog = isIncognito()
        candidateStripView?.setIncognito(incog)
        keyboardView?.setIncognitoActive(incog)

        // Sync theme and height changes from settings
        val palette = ThemePalette.getPalette(userPrefs.theme, this)
        applyFloatingMode(palette)
        dividerView?.setBackgroundColor(palette.dividerColor)
        candidateStripView?.applyTheme(palette)
        keyboardView?.applyTheme(palette)
        emojiKeyboardView?.applyTheme(palette)
        clipboardKeyboardView?.applyTheme(palette)
        textEditorKeyboardView?.applyTheme(palette)

        val inputType = info?.inputType ?: 0
        val imeOptions = info?.imeOptions ?: 0
        val isMultiLine = (inputType and EditorInfo.TYPE_MASK_CLASS == EditorInfo.TYPE_CLASS_TEXT) &&
                ((inputType and EditorInfo.TYPE_TEXT_FLAG_MULTI_LINE) != 0)
        val hasNoEnterAction = (imeOptions and EditorInfo.IME_FLAG_NO_ENTER_ACTION) != 0
        val actionId = imeOptions and EditorInfo.IME_MASK_ACTION

        val actionLabel = if (isMultiLine && !hasNoEnterAction) {
            "⏎"
        } else {
            when (actionId) {
                EditorInfo.IME_ACTION_GO -> "Go"
                EditorInfo.IME_ACTION_SEARCH -> "Search"
                EditorInfo.IME_ACTION_SEND -> "Send"
                EditorInfo.IME_ACTION_NEXT -> "Next"
                EditorInfo.IME_ACTION_DONE -> if (isMultiLine) "⏎" else "Done"
                else -> if (isMultiLine) "⏎" else "Go"
            }
        }
        val variation = inputType and EditorInfo.TYPE_MASK_VARIATION
        val isUri = variation == EditorInfo.TYPE_TEXT_VARIATION_URI
        val isEmail = variation == EditorInfo.TYPE_TEXT_VARIATION_EMAIL_ADDRESS ||
            variation == EditorInfo.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS

        val inputClass = inputType and EditorInfo.TYPE_MASK_CLASS
        val isPassword = isPasswordField(info)
        val isPhone = inputClass == EditorInfo.TYPE_CLASS_PHONE
        val isNumberClass = inputClass == EditorInfo.TYPE_CLASS_NUMBER ||
            isPhone ||
            inputClass == EditorInfo.TYPE_CLASS_DATETIME

        keyboardView?.setActionInfo(actionLabel, isUri, isEmail)
        keyboardView?.setAutoNumberRow(isPassword)
        keyboardView?.setNumpadMode(isNumberClass, isPhone)

        // Update container height after auto-number-row & tablet/orientation evaluation
        updateKeyboardContainerHeight()

        // For security and accuracy, switch to English mode in password fields
        if (isPassword && isBanglaMode) {
            isBanglaMode = false
        }
        keyboardView?.setInputMode(isBanglaMode, userPrefs.keyboardLayout)
        updateAutoCapitalization()
    }

    private fun updateAutoCapitalization() {
        val kv = keyboardView ?: return
        if (isBanglaMode || !userPrefs.autoCapitalization) {
            kv.setAutoShift(false)
            return
        }
        val info = currentInputEditorInfo ?: return
        val inputType = info.inputType
        val capsMode = inputType and (
            EditorInfo.TYPE_TEXT_FLAG_CAP_CHARACTERS or
            EditorInfo.TYPE_TEXT_FLAG_CAP_WORDS or
            EditorInfo.TYPE_TEXT_FLAG_CAP_SENTENCES
        )
        if ((capsMode and EditorInfo.TYPE_TEXT_FLAG_CAP_CHARACTERS) != 0) {
            kv.setShift(true, lockCaps = true)
            return
        }
        val ic = currentInputConnection ?: return
        val before = ic.getTextBeforeCursor(3, 0)?.toString() ?: ""
        val shouldCap = when {
            before.isEmpty() -> true
            before.endsWith("\n") -> true
            (capsMode and EditorInfo.TYPE_TEXT_FLAG_CAP_WORDS) != 0 && before.last().isWhitespace() -> true
            before.endsWith(". ") || before.endsWith("! ") || before.endsWith("? ") -> true
            else -> false
        }
        kv.setAutoShift(shouldCap)
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        updateKeyboardContainerHeight()
        keyboardView?.buildKeyboard()
    }

    private fun isTablet(): Boolean =
        resources.configuration.smallestScreenWidthDp >= 600

    private fun isLandscape(): Boolean =
        resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

    private fun updateKeyboardContainerHeight() {
        keyboardContainer?.layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            dp(getTargetKeyboardHeight())
        )
        keyboardContainer?.requestLayout()
    }

    private fun getTargetKeyboardHeight(): Int {
        val showNumRow = (keyboardView?.isNumpadMode != true) &&
            (userPrefs.showNumberRow || (keyboardView?.isAutoNumberRow == true) || isTablet())
        if (isLandscape()) {
            val base = if (isTablet()) 210 else 164
            return if (showNumRow) base + 30 else base
        }
        val base = userPrefs.keyboardHeightDp
        return if (showNumRow) base + 36 else base
    }


    override fun onFinishInputView(finishingInput: Boolean) {
        super.onFinishInputView(finishingInput)
        exitSearchModes(restoreShortcuts = false)
        commitOngoingComposition()
        resetComposition()
    }

    private var speechRecognizer: SpeechRecognizer? = null
    private var isVoiceListening = false

    private fun cycleTheme() {
        val themes = listOf("auto", "dynamic", "midnight", "light", "oled", "emerald", "crimson", "nord")
        val currentIdx = themes.indexOf(userPrefs.theme.lowercase())
        val nextIdx = if (currentIdx == -1) 0 else (currentIdx + 1) % themes.size
        val chosenTheme = themes[nextIdx]
        userPrefs.theme = chosenTheme
        val palette = ThemePalette.getPalette(chosenTheme, this)
        applyFloatingMode(palette)
        dividerView?.setBackgroundColor(palette.dividerColor)
        leftOneHandedBar?.setBackgroundColor(palette.surfaceColor)
        rightOneHandedBar?.setBackgroundColor(palette.surfaceColor)
        keyboardView?.applyTheme(palette)
        candidateStripView?.applyTheme(palette)
        emojiKeyboardView?.applyTheme(palette)
        clipboardKeyboardView?.applyTheme(palette)
        textEditorKeyboardView?.applyTheme(palette)
    }

    private fun createOneHandedSideBar(isLeft: Boolean): LinearLayout {
        val palette = ThemePalette.getPalette(userPrefs.theme, this)
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(dp(48), LinearLayout.LayoutParams.MATCH_PARENT)
            setBackgroundColor(palette.surfaceColor)

            val switchBtn = TextView(context).apply {
                text = if (isLeft) "▶" else "◀"
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                setTextColor(palette.stripSecondaryText)
                setPadding(dp(8), dp(16), dp(8), dp(16))
                isClickable = true
                isFocusable = true
                setOnClickListener {
                    userPrefs.oneHandedMode = if (isLeft) "right" else "left"
                    applyOneHandedMode()
                }
            }

            val expandBtn = TextView(context).apply {
                text = "⤢"
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                setTextColor(palette.stripSecondaryText)
                setPadding(dp(8), dp(16), dp(8), dp(16))
                isClickable = true
                isFocusable = true
                setOnClickListener {
                    userPrefs.oneHandedMode = "none"
                    applyOneHandedMode()
                }
            }

            addView(switchBtn)
            addView(View(context).apply { layoutParams = LinearLayout.LayoutParams(dp(1), dp(16)) })
            addView(expandBtn)
        }
    }

    private fun applyOneHandedMode() {
        when (userPrefs.oneHandedMode) {
            "left" -> {
                leftOneHandedBar?.visibility = View.GONE
                rightOneHandedBar?.visibility = View.VISIBLE
            }
            "right" -> {
                leftOneHandedBar?.visibility = View.VISIBLE
                rightOneHandedBar?.visibility = View.GONE
            }
            else -> {
                leftOneHandedBar?.visibility = View.GONE
                rightOneHandedBar?.visibility = View.GONE
            }
        }
        keyboardContainer?.requestLayout()
    }

    private fun handleShortcutAction(action: CandidateStripView.ShortcutAction) {
        val ic = currentInputConnection ?: return

        when (action) {
            is CandidateStripView.ShortcutAction.Undo -> {
                performUndo()
            }
            is CandidateStripView.ShortcutAction.Redo -> {
                performRedo()
            }
            is CandidateStripView.ShortcutAction.TextEditor -> {
                showTextEditorKeyboard()
            }
            is CandidateStripView.ShortcutAction.Emoji -> {
                showEmojiKeyboard()
            }
            is CandidateStripView.ShortcutAction.Theme -> {
                cycleTheme()
            }
            is CandidateStripView.ShortcutAction.Settings -> {
                val intent = Intent(this, SettingsActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                startActivity(intent)
            }
            is CandidateStripView.ShortcutAction.More -> {
                keyboardView?.toggleOptionsPanel()
            }
            is CandidateStripView.ShortcutAction.Esc -> {
                sendDownUpKeyEvents(KeyEvent.KEYCODE_ESCAPE)
            }
            is CandidateStripView.ShortcutAction.Tab -> {
                sendDownUpKeyEvents(KeyEvent.KEYCODE_TAB)
            }
            is CandidateStripView.ShortcutAction.ToggleCtrl -> {
                isCtrlActive = !isCtrlActive
                candidateStripView?.setCtrlActive(isCtrlActive)
            }
            is CandidateStripView.ShortcutAction.Clipboard -> {
                handleClipboardAction()
            }
            is CandidateStripView.ShortcutAction.VoiceInput -> {
                handleVoiceInputAction()
            }
            is CandidateStripView.ShortcutAction.SelectAll -> {
                ic.performContextMenuAction(android.R.id.selectAll)
            }
            is CandidateStripView.ShortcutAction.Copy -> {
                ic.performContextMenuAction(android.R.id.copy)
            }
            is CandidateStripView.ShortcutAction.Paste -> {
                ic.performContextMenuAction(android.R.id.paste)
            }
            is CandidateStripView.ShortcutAction.CursorLeft -> {
                sendDownUpKeyEvents(KeyEvent.KEYCODE_DPAD_LEFT)
            }
            is CandidateStripView.ShortcutAction.CursorRight -> {
                sendDownUpKeyEvents(KeyEvent.KEYCODE_DPAD_RIGHT)
            }
            is CandidateStripView.ShortcutAction.OneHanded -> {
                userPrefs.oneHandedMode = when (userPrefs.oneHandedMode) {
                    "none" -> "right"
                    "right" -> "left"
                    else -> "none"
                }
                applyOneHandedMode()
            }
        }
    }

    private fun handleClipboardAction() {
        showClipboardKeyboard()
    }

    private fun pushUndo(text: String, isDelete: Boolean) {
        if (text.isEmpty()) return
        undoStack.addLast(UndoEntry(text, isDelete))
        while (undoStack.size > 25) undoStack.removeFirst()
        redoStack.clear()
        syncUndoRedoUi()
    }

    private fun syncUndoRedoUi() {
        val u = undoStack.isNotEmpty()
        val r = redoStack.isNotEmpty()
        candidateStripView?.setUndoRedoState(u, r)
        textEditorKeyboardView?.setState(isTextSelecting, u, r)
    }

    private fun performUndo() {
        val entry = undoStack.removeLastOrNull() ?: return
        val ic = currentInputConnection ?: return
        if (entry.isDelete) {
            ic.commitText(entry.text, 1)
            redoStack.addLast(entry)
        } else {
            val before = ic.getTextBeforeCursor(entry.text.length, 0)?.toString().orEmpty()
            if (before == entry.text) {
                ic.deleteSurroundingText(entry.text.length, 0)
                redoStack.addLast(entry)
            }
        }
        syncUndoRedoUi()
    }

    private fun performRedo() {
        val entry = redoStack.removeLastOrNull() ?: return
        val ic = currentInputConnection ?: return
        if (entry.isDelete) {
            val before = ic.getTextBeforeCursor(entry.text.length, 0)?.toString().orEmpty()
            if (before == entry.text) {
                ic.deleteSurroundingText(entry.text.length, 0)
                undoStack.addLast(entry)
            }
        } else {
            ic.commitText(entry.text, 1)
            undoStack.addLast(entry)
        }
        syncUndoRedoUi()
    }

    private fun sendNavigationKey(keyCode: Int, withShift: Boolean) {
        val ic = currentInputConnection ?: return
        val now = SystemClock.uptimeMillis()
        val meta = if (withShift) KeyEvent.META_SHIFT_ON or KeyEvent.META_SHIFT_LEFT_ON else 0
        ic.sendKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0, meta))
        ic.sendKeyEvent(KeyEvent(now, now + 5, KeyEvent.ACTION_UP, keyCode, 0, meta))
    }

    private fun handleTextEditorCommand(cmd: TextEditorKeyboardView.EditorCommand) {
        val ic = currentInputConnection ?: return
        when (cmd) {
            TextEditorKeyboardView.EditorCommand.BACK_TO_KEYBOARD -> {
                isTextSelecting = false
                syncUndoRedoUi()
                showKeyboard()
            }
            TextEditorKeyboardView.EditorCommand.LEFT -> sendNavigationKey(KeyEvent.KEYCODE_DPAD_LEFT, isTextSelecting)
            TextEditorKeyboardView.EditorCommand.RIGHT -> sendNavigationKey(KeyEvent.KEYCODE_DPAD_RIGHT, isTextSelecting)
            TextEditorKeyboardView.EditorCommand.UP -> sendNavigationKey(KeyEvent.KEYCODE_DPAD_UP, isTextSelecting)
            TextEditorKeyboardView.EditorCommand.DOWN -> sendNavigationKey(KeyEvent.KEYCODE_DPAD_DOWN, isTextSelecting)
            TextEditorKeyboardView.EditorCommand.HOME -> sendNavigationKey(KeyEvent.KEYCODE_MOVE_HOME, isTextSelecting)
            TextEditorKeyboardView.EditorCommand.END -> sendNavigationKey(KeyEvent.KEYCODE_MOVE_END, isTextSelecting)
            TextEditorKeyboardView.EditorCommand.SELECT_TOGGLE -> {
                isTextSelecting = !isTextSelecting
                syncUndoRedoUi()
            }
            TextEditorKeyboardView.EditorCommand.SELECT_ALL -> {
                ic.performContextMenuAction(android.R.id.selectAll)
            }
            TextEditorKeyboardView.EditorCommand.CUT -> {
                val sel = ic.getSelectedText(0)?.toString().orEmpty()
                if (sel.isNotEmpty()) pushUndo(sel, isDelete = true)
                ic.performContextMenuAction(android.R.id.cut)
                isTextSelecting = false
                syncUndoRedoUi()
            }
            TextEditorKeyboardView.EditorCommand.COPY -> {
                ic.performContextMenuAction(android.R.id.copy)
            }
            TextEditorKeyboardView.EditorCommand.PASTE -> {
                ic.performContextMenuAction(android.R.id.paste)
                isTextSelecting = false
                syncUndoRedoUi()
            }
            TextEditorKeyboardView.EditorCommand.BACKSPACE -> {
                val sel = ic.getSelectedText(0)?.toString().orEmpty()
                if (sel.isNotEmpty()) pushUndo(sel, isDelete = true)
                sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL)
            }
            TextEditorKeyboardView.EditorCommand.UNDO -> performUndo()
            TextEditorKeyboardView.EditorCommand.REDO -> performRedo()
        }
    }

    @androidx.annotation.RequiresApi(Build.VERSION_CODES.R)
    override fun onCreateInlineSuggestionsRequest(uiExtras: Bundle): InlineSuggestionsRequest? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        val style = Bundle().apply {
            putStringArrayList(
                "androidx.autofill.inline.ui.version:key",
                arrayListOf("androidx.autofill.inline.ui.version:v1")
            )
        }
        val spec = InlinePresentationSpec.Builder(
            Size(dp(48), dp(34)),
            Size(dp(260), dp(40))
        ).setStyle(style).build()
        return InlineSuggestionsRequest.Builder(listOf(spec))
            .setMaxSuggestionCount(4)
            .build()
    }

    @androidx.annotation.RequiresApi(Build.VERSION_CODES.R)
    override fun onInlineSuggestionsResponse(response: InlineSuggestionsResponse): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return false
        val suggestions = response.inlineSuggestions
        if (suggestions.isEmpty()) {
            if (!bongoEngine.hasSession() && !isEmojiSearchMode && !isClipboardSearchMode) {
                candidateStripView?.showShortcuts()
            }
            return true
        }
        val inflated = mutableListOf<View>()
        var remaining = suggestions.size
        val mainExec = ContextCompat.getMainExecutor(this)
        for (item in suggestions) {
            val max = item.info.inlinePresentationSpec.maxSize
            val size = Size(
                max.width.coerceAtMost(dp(260)),
                max.height.coerceAtMost(dp(40))
            )
            try {
                item.inflate(this, size, mainExec) { view ->
                    if (view != null) inflated.add(view)
                    remaining--
                    if (remaining <= 0 && inflated.isNotEmpty() && !bongoEngine.hasSession()) {
                        candidateStripView?.showInlineSuggestions(inflated)
                    }
                }
            } catch (_: Exception) {
                remaining--
            }
        }
        return true
    }

    private fun handleVoiceInputAction() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            val intent = Intent(this, VoicePermissionActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            startActivity(intent)
            return
        }

        if (isVoiceListening) {
            stopVoiceListening()
            return
        }

        startVoiceListening()
    }

    private fun startVoiceListening() {
        val handler = Handler(Looper.getMainLooper())
        handler.post {
            try {
                if (!SpeechRecognizer.isRecognitionAvailable(this)) {
                    switchToVoiceImeOrNotify()
                    return@post
                }

                speechRecognizer?.destroy()
                speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this).apply {
                    setRecognitionListener(object : RecognitionListener {
                        override fun onReadyForSpeech(params: Bundle?) {
                            isVoiceListening = true
                            candidateStripView?.showVoiceListening("Speak now...") {
                                stopVoiceListening()
                            }
                        }

                        override fun onBeginningOfSpeech() {
                            candidateStripView?.updateVoicePrompt("Listening...")
                        }

                        override fun onRmsChanged(rmsdB: Float) {}

                        override fun onBufferReceived(buffer: ByteArray?) {}

                        override fun onEndOfSpeech() {
                            candidateStripView?.updateVoicePrompt("Processing...")
                        }

                        override fun onError(error: Int) {
                            isVoiceListening = false
                            candidateStripView?.showShortcuts()
                            when (error) {
                                SpeechRecognizer.ERROR_NO_MATCH,
                                SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> {
                                    // User paused or finished speaking
                                }
                                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> {
                                    val intent = Intent(this@BongoInputMethodService, VoicePermissionActivity::class.java).apply {
                                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    }
                                    startActivity(intent)
                                }
                                else -> {
                                    Toast.makeText(this@BongoInputMethodService, "Speech recognition error: $error", Toast.LENGTH_SHORT).show()
                                }
                            }
                        }

                        override fun onResults(results: Bundle?) {
                            isVoiceListening = false
                            candidateStripView?.showShortcuts()
                            val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                            if (!matches.isNullOrEmpty()) {
                                val recognized = matches[0]
                                val ic = currentInputConnection
                                if (ic != null && recognized.isNotEmpty()) {
                                    ic.finishComposingText()
                                    ic.commitText("$recognized ", 1)
                                }
                            }
                        }

                        override fun onPartialResults(partialResults: Bundle?) {
                            val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                            if (!matches.isNullOrEmpty()) {
                                val partial = matches[0]
                                val ic = currentInputConnection
                                ic?.setComposingText(partial, 1)
                            }
                        }

                        override fun onEvent(eventType: Int, params: Bundle?) {}
                    })
                }

                val recognizerIntent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, if (isBanglaMode) "bn-BD" else "en-US")
                    putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                    putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
                }

                isVoiceListening = true
                speechRecognizer?.startListening(recognizerIntent)
                candidateStripView?.showVoiceListening("Speak now...") {
                    stopVoiceListening()
                }
            } catch (e: Exception) {
                isVoiceListening = false
                candidateStripView?.showShortcuts()
                Toast.makeText(this, "Voice typing unavailable: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun stopVoiceListening() {
        isVoiceListening = false
        try {
            speechRecognizer?.stopListening()
        } catch (_: Exception) {}
        candidateStripView?.showShortcuts()
    }

    private fun switchToVoiceImeOrNotify() {
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        val voiceSubtype = imm?.enabledInputMethodList?.firstOrNull { imi ->
            imi.packageName.contains("speech") || imi.packageName.contains("tts") || imi.id.contains("voice")
        }
        if (voiceSubtype != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            try {
                switchInputMethod(voiceSubtype.id)
                return
            } catch (_: Exception) {}
        }
        Toast.makeText(this, "Voice recognition service not available on device", Toast.LENGTH_SHORT).show()
    }

    private fun handleKeyAction(action: BongoKeyboardView.KeyAction) {
        val ic = currentInputConnection ?: return

        when (action) {
            is BongoKeyboardView.KeyAction.CharacterKey -> {
                val ch = action.ch

                // If Ctrl is active, dispatch Ctrl shortcut
                if (isCtrlActive) {
                    val lower = ch.lowercaseChar()
                    when (lower) {
                        'a' -> ic.performContextMenuAction(android.R.id.selectAll)
                        'c' -> ic.performContextMenuAction(android.R.id.copy)
                        'v' -> ic.performContextMenuAction(android.R.id.paste)
                        'x' -> ic.performContextMenuAction(android.R.id.cut)
                        'y' -> {
                            if (redoStack.isNotEmpty()) {
                                performRedo()
                            } else {
                                ic.performContextMenuAction(android.R.id.redo)
                            }
                        }
                        'z' -> {
                            if (undoStack.isNotEmpty()) {
                                performUndo()
                            } else {
                                ic.performContextMenuAction(android.R.id.undo)
                            }
                        }
                        else -> {
                            val keyCode = when (lower) {
                                'd' -> KeyEvent.KEYCODE_D
                                'l' -> KeyEvent.KEYCODE_L
                                'w' -> KeyEvent.KEYCODE_W
                                'k' -> KeyEvent.KEYCODE_K
                                'u' -> KeyEvent.KEYCODE_U
                                'e' -> KeyEvent.KEYCODE_E
                                else -> KeyEvent.KEYCODE_UNKNOWN
                            }
                            if (keyCode != KeyEvent.KEYCODE_UNKNOWN) {
                                val now = SystemClock.uptimeMillis()
                                ic.sendKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0, KeyEvent.META_CTRL_ON))
                                ic.sendKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, keyCode, 0, KeyEvent.META_CTRL_ON))
                            }
                        }
                    }
                    isCtrlActive = false
                    candidateStripView?.setCtrlActive(false)
                    return
                }

                if (isEmojiSearchMode || isClipboardSearchMode) {
                    stripSearchRaw.append(ch)
                    if (isEmojiSearchMode && isBanglaMode && (ch in 'a'..'z' || ch in 'A'..'Z')) {
                        bongoEngine.feedChar(ch, keyboardView?.isShifted == true)
                    }
                    if (isEmojiSearchMode) updateEmojiSearchStrip() else updateClipboardSearchStrip()
                    return
                }

                if (ch == '=') {
                    commitOngoingComposition()
                    ic.commitText("=", 1)
                    val before = ic.getTextBeforeCursor(64, 0)?.toString()
                    val result = if (!before.isNullOrEmpty()) {
                        MathEvaluator.evaluateInline(before, useBengaliDigits = userPrefs.bengaliDigits)
                    } else null
                    if (result != null) {
                        isMathCandidateActive = true
                        candidateStripView?.setCandidates(listOf(result))
                    } else {
                        isMathCandidateActive = false
                    }
                    updateAutoCapitalization()
                    return
                }

                isMathCandidateActive = false

                if (ch == '/' || (!bongoEngine.isFixedLayout() && ch == '\\') || ch == ',' || ch == '।' || ((!isBanglaMode || keyboardView?.isNumpadMode == true) && ch == '.')) {
                    commitOngoingComposition()
                    val appendSpace = shouldAutoSpaceAfterPunct(ch, ic)
                    ic.commitText(if (appendSpace) "$ch " else ch.toString(), 1)
                    updateAutoCapitalization()
                    return
                }

                if (keyboardView?.isNumpadMode == true) {
                    commitOngoingComposition()
                    ic.commitText(ch.toString(), 1)
                    return
                }

                if (isBanglaMode && (ch in 'a'..'z' || ch in 'A'..'Z' || ch in "0123456789`~@#\$%^&*()-_=+[{]}\\|;:'\",<.>/?")) {
                    bongoEngine.feedChar(ch, keyboardView?.isShifted == true)
                    val composing = bongoEngine.preedit
                    ic.setComposingText(composing, 1)
                    if (bongoEngine.isFixedLayout()) {
                        candidateStripView?.clear()
                    } else {
                        candidateStripView?.setCandidates(bongoEngine.candidates.take(userPrefs.candidateCount))
                    }
                } else {
                    commitOngoingComposition()
                    reEditBeforeLen = 0
                    reEditAfterLen = 0
                    val appendSpace = shouldAutoSpaceAfterPunct(ch, ic)
                    ic.commitText(if (appendSpace) "$ch " else ch.toString(), 1)
                    if (!isBanglaMode && !appendSpace && (ch in 'a'..'z' || ch in 'A'..'Z' || ch == '\'')) {
                        refreshEnglishPrefixCandidates(ic)
                    } else {
                        englishActivePrefixLen = 0
                        candidateStripView?.clear()
                    }
                    updateAutoCapitalization()
                }
            }
            is BongoKeyboardView.KeyAction.StringKey -> {
                isMathCandidateActive = false
                if (isEmojiSearchMode || isClipboardSearchMode) {
                    stripSearchRaw.append(action.text)
                    if (isEmojiSearchMode) updateEmojiSearchStrip() else updateClipboardSearchStrip()
                    return
                }
                commitOngoingComposition()
                ic.commitText(action.text, 1)
                updateAutoCapitalization()
            }
            is BongoKeyboardView.KeyAction.Backspace -> {
                isMathCandidateActive = false
                if (isEmojiSearchMode || isClipboardSearchMode) {
                    if (stripSearchRaw.isNotEmpty()) {
                        stripSearchRaw.deleteCharAt(stripSearchRaw.length - 1)
                        if (isEmojiSearchMode && isBanglaMode && bongoEngine.hasSession()) {
                            bongoEngine.handleBackspace()
                        }
                        if (isEmojiSearchMode) updateEmojiSearchStrip() else updateClipboardSearchStrip()
                    } else {
                        exitSearchModes(restoreShortcuts = true)
                    }
                    return
                }
                if (isBanglaMode && bongoEngine.hasSession()) {
                    val hasRemaining = bongoEngine.handleBackspace()
                    if (hasRemaining && bongoEngine.preedit.isNotEmpty()) {
                        ic.setComposingText(bongoEngine.preedit, 1)
                        if (bongoEngine.isFixedLayout()) {
                            candidateStripView?.clear()
                        } else {
                            candidateStripView?.setCandidates(bongoEngine.candidates.take(userPrefs.candidateCount))
                        }
                    } else {
                        ic.setComposingText("", 0)
                        candidateStripView?.clear()
                    }
                } else {
                    val beforeDel = if (!isBanglaMode) ic.getTextBeforeCursor(33, 0)?.toString().orEmpty() else ""
                    reEditBeforeLen = 0
                    reEditAfterLen = 0
                    sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL)
                    if (!isBanglaMode && beforeDel.length > 1) {
                        refreshEnglishPrefixCandidatesFrom(beforeDel.dropLast(1))
                    } else {
                        englishActivePrefixLen = 0
                        candidateStripView?.clear()
                    }
                    updateAutoCapitalization()
                }
            }
            is BongoKeyboardView.KeyAction.DeleteWord -> {
                isMathCandidateActive = false
                if (bongoEngine.hasSession()) {
                    resetComposition()
                } else {
                    val before = ic.getTextBeforeCursor(80, 0)?.toString()
                    if (!before.isNullOrEmpty()) {
                        val trimmed = before.trimEnd()
                        val lastWordIndex = trimmed.lastIndexOfAny(charArrayOf(' ', '\n', '\t', '।', '.', ',', '!', '?', ';', ':'))
                        val charsToDelete = (if (lastWordIndex == -1) before.length else (before.length - (lastWordIndex + 1))).coerceAtLeast(1)
                        val deleted = before.takeLast(charsToDelete)
                        ic.deleteSurroundingText(charsToDelete, 0)
                        candidateStripView?.clear()
                        pushUndo(deleted, isDelete = true)
                    } else {
                        sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL)
                        candidateStripView?.clear()
                    }
                    updateAutoCapitalization()
                }
            }
            is BongoKeyboardView.KeyAction.SwipeDeletePreview -> {
                isMathCandidateActive = false
                if (bongoEngine.hasSession()) {
                    resetComposition()
                }
                val before = ic.getTextBeforeCursor(200, 0)?.toString().orEmpty()
                val chars = countMultiWordChars(before, action.wordCount)
                val preview = if (chars > 0) before.takeLast(chars) else ""
                candidateStripView?.showSwipeDeletePreview(if (chars > 0) action.wordCount else 0, preview)
            }
            is BongoKeyboardView.KeyAction.SwipeDeleteCommit -> {
                val before = ic.getTextBeforeCursor(200, 0)?.toString().orEmpty()
                val chars = countMultiWordChars(before, action.wordCount)
                if (chars > 0) {
                    val deleted = before.takeLast(chars)
                    ic.deleteSurroundingText(chars, 0)
                    pushUndo(deleted, isDelete = true)
                }
                candidateStripView?.showShortcuts()
                updateAutoCapitalization()
            }
            is BongoKeyboardView.KeyAction.SwipeDeleteCancel -> {
                candidateStripView?.showShortcuts()
            }
            is BongoKeyboardView.KeyAction.Space -> {
                isMathCandidateActive = false
                if (isEmojiSearchMode || isClipboardSearchMode) {
                    stripSearchRaw.append(' ')
                    bongoEngine.resetSession()
                    if (isEmojiSearchMode) updateEmojiSearchStrip() else updateClipboardSearchStrip()
                    return
                }
                if (isBanglaMode && bongoEngine.hasSession()) {
                    val typedBuffer = bongoEngine.buffer
                    val committed = bongoEngine.commitCandidate(0)
                    val finalText = if (userPrefs.bengaliDigits) committed.tobengaliDigits() else committed
                    ic.commitText("$finalText ", 1)
                    pushUndo("$finalText ", isDelete = false)
                    if (!isIncognito()) {
                        if (typedBuffer.isNotEmpty()) recentPhoneticMap[finalText] = typedBuffer
                        userPrefs.recordTypedWord(isBangla = true)
                    }
                    showNextWordPredictions(finalText)
                    lastSpaceTime = SystemClock.uptimeMillis()
                } else {
                    englishActivePrefixLen = 0
                    reEditBeforeLen = 0
                    reEditAfterLen = 0
                    val beforeSpace = ic.getTextBeforeCursor(24, 0)?.toString()
                    val now = SystemClock.uptimeMillis()
                    // Double-tap Space for Dari (।) / Period (.)
                    if (userPrefs.doubleSpacePeriod && (now - lastSpaceTime < 350L) && !bongoEngine.hasSession()) {
                        sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL)
                        val period = if (isBanglaMode) "। " else ". "
                        ic.commitText(period, 1)
                        lastSpaceTime = 0L
                        candidateStripView?.clear()
                    } else {
                        val lastToken = beforeSpace?.takeLastWhile { it in 'a'..'z' || it in 'A'..'Z' || it == '\'' }.orEmpty()
                        if (!isBanglaMode && !beforeSpace.isNullOrEmpty() && beforeSpace.last().isLetter() && !isIncognito()) {
                            userPrefs.recordTypedWord(isBangla = false)
                        }
                        ic.commitText(" ", 1)
                        lastSpaceTime = now
                        if (!isBanglaMode && lastToken.isNotEmpty()) {
                            showNextWordPredictions(lastToken)
                        } else {
                            candidateStripView?.clear()
                        }
                    }
                }
                updateAutoCapitalization()
            }
            is BongoKeyboardView.KeyAction.Return -> {
                isMathCandidateActive = false
                if (isEmojiSearchMode) {
                    val raw = stripSearchRaw.toString()
                    if (raw.isNotBlank()) {
                        val bangla = if (isBanglaMode) bongoEngine.preedit else ""
                        val topMatch = EmojiKeyboardView.searchEmojis(raw, bangla).firstOrNull()
                        if (topMatch != null) {
                            ic.commitText(topMatch, 1)
                            emojiKeyboardView?.recordEmojiUsed(topMatch)
                        }
                    }
                    exitSearchModes(restoreShortcuts = true)
                    return
                }
                if (isClipboardSearchMode) {
                    val query = stripSearchRaw.toString()
                    val topClip = ClipboardStoreLogic.search(clipboardEntries, query).firstOrNull()
                    if (topClip != null) {
                        ic.commitText(topClip.text, 1)
                    }
                    exitSearchModes(restoreShortcuts = true)
                    return
                }
                if (isBanglaMode && bongoEngine.hasSession()) {
                    val committed = bongoEngine.commitCandidate(0)
                    val finalText = if (userPrefs.bengaliDigits) committed.tobengaliDigits() else committed
                    ic.commitText(finalText, 1)
                    if (!isIncognito()) {
                        userPrefs.recordTypedWord(isBangla = true)
                    }
                    candidateStripView?.clear()
                } else if (!isBanglaMode && !isIncognito()) {
                    val beforeReturn = ic.getTextBeforeCursor(24, 0)?.toString()
                    if (!beforeReturn.isNullOrEmpty() && beforeReturn.last().isLetter()) {
                        userPrefs.recordTypedWord(isBangla = false)
                    }
                }
                val editorInfo = currentInputEditorInfo
                val inputType = editorInfo?.inputType ?: 0
                val imeOptions = editorInfo?.imeOptions ?: 0
                val isMultiLine = (inputType and EditorInfo.TYPE_MASK_CLASS == EditorInfo.TYPE_CLASS_TEXT) &&
                        ((inputType and EditorInfo.TYPE_TEXT_FLAG_MULTI_LINE) != 0)
                val hasNoEnterAction = (imeOptions and EditorInfo.IME_FLAG_NO_ENTER_ACTION) != 0
                val actionId = imeOptions and EditorInfo.IME_MASK_ACTION

                if (isMultiLine && !hasNoEnterAction) {
                    sendDownUpKeyEvents(KeyEvent.KEYCODE_ENTER)
                } else if (actionId != EditorInfo.IME_ACTION_NONE && actionId != EditorInfo.IME_ACTION_UNSPECIFIED) {
                    ic.performEditorAction(actionId)
                } else {
                    sendDownUpKeyEvents(KeyEvent.KEYCODE_ENTER)
                }
                updateAutoCapitalization()
            }
            is BongoKeyboardView.KeyAction.InsertNewline -> {
                isMathCandidateActive = false
                if (isBanglaMode && bongoEngine.hasSession()) {
                    val committed = bongoEngine.commitCandidate(0)
                    val finalText = if (userPrefs.bengaliDigits) committed.tobengaliDigits() else committed
                    ic.commitText(finalText, 1)
                    candidateStripView?.clear()
                }
                ic.commitText("\n", 1)
                updateAutoCapitalization()
            }
            is BongoKeyboardView.KeyAction.SwitchInputMode -> {
                cycleInputMode(action.forward)
            }
            is BongoKeyboardView.KeyAction.ToggleLanguage -> {
                if (isEmojiSearchMode || isClipboardSearchMode) {
                    isBanglaMode = !isBanglaMode
                    keyboardView?.setInputMode(isBanglaMode, userPrefs.keyboardLayout)
                    bongoEngine.resetSession()
                    if (isEmojiSearchMode) updateEmojiSearchStrip() else updateClipboardSearchStrip()
                } else {
                    commitOngoingComposition()
                    isBanglaMode = !isBanglaMode
                    keyboardView?.setInputMode(isBanglaMode, userPrefs.keyboardLayout)
                }
                updateAutoCapitalization()
            }
            is BongoKeyboardView.KeyAction.SwitchImePicker -> {
                commitOngoingComposition()
                val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
                imm?.showInputMethodPicker()
            }
            is BongoKeyboardView.KeyAction.OpenSettings -> {
                val intent = Intent(this, SettingsActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                startActivity(intent)
            }
            is BongoKeyboardView.KeyAction.ToggleEmoji -> {
                showEmojiKeyboard()
            }
            is BongoKeyboardView.KeyAction.CursorLeft -> {
                sendDownUpKeyEvents(KeyEvent.KEYCODE_DPAD_LEFT)
            }
            is BongoKeyboardView.KeyAction.CursorRight -> {
                sendDownUpKeyEvents(KeyEvent.KEYCODE_DPAD_RIGHT)
            }
            is BongoKeyboardView.KeyAction.Esc -> {
                sendDownUpKeyEvents(KeyEvent.KEYCODE_ESCAPE)
            }
            is BongoKeyboardView.KeyAction.Tab -> {
                sendDownUpKeyEvents(KeyEvent.KEYCODE_TAB)
            }
            is BongoKeyboardView.KeyAction.Ctrl -> {
                isCtrlActive = !isCtrlActive
                candidateStripView?.setCtrlActive(isCtrlActive)
            }
            is BongoKeyboardView.KeyAction.OpenThemes -> {
                cycleTheme()
            }
            is BongoKeyboardView.KeyAction.ToggleVoice -> {
                handleVoiceInputAction()
            }
            is BongoKeyboardView.KeyAction.ToggleFloating -> {
                userPrefs.floatingMode = !userPrefs.floatingMode
                applyFloatingMode(ThemePalette.getPalette(userPrefs.theme, this))
            }
            is BongoKeyboardView.KeyAction.ToggleIncognito -> {
                isManualIncognito = !isManualIncognito
                val active = isIncognito()
                candidateStripView?.setIncognito(active)
                keyboardView?.setIncognitoActive(active)
            }
            is BongoKeyboardView.KeyAction.Shift,
            is BongoKeyboardView.KeyAction.ToggleSymbols -> {
                // UI state handled internally in BongoKeyboardView
            }
        }
    }

    private fun refreshEnglishPrefixCandidates(ic: android.view.inputmethod.InputConnection) {
        val before = ic.getTextBeforeCursor(32, 0)?.toString().orEmpty()
        refreshEnglishPrefixCandidatesFrom(before)
    }

    private fun refreshEnglishPrefixCandidatesFrom(before: String) {
        val kv = keyboardView
        if (isBanglaMode || kv?.isUriInput == true || kv?.isEmailInput == true ||
            kv?.isNumpadMode == true || isPasswordField(currentInputEditorInfo)
        ) {
            englishActivePrefixLen = 0
            return
        }
        val token = before.takeLastWhile { it in 'a'..'z' || it in 'A'..'Z' || it == '\'' }
        if (token.isNotEmpty()) {
            englishActivePrefixLen = token.length
            val suggestions = EnglishLexicon.getSuggestions(token, userPrefs.candidateCount)
            candidateStripView?.setCandidates(suggestions)
        } else {
            englishActivePrefixLen = 0
            candidateStripView?.clear()
        }
    }

    private fun handleCandidateSelection(index: Int, candidate: String) {
        val ic = currentInputConnection ?: return
        if (isMathCandidateActive) {
            isMathCandidateActive = false
            ic.commitText("$candidate ", 1)
            candidateStripView?.clear()
            updateAutoCapitalization()
            return
        }
        if (reEditBeforeLen > 0 || reEditAfterLen > 0) {
            suppressNextSelectionReEdit = true
            val finalText = if (isBanglaMode && userPrefs.bengaliDigits) candidate.tobengaliDigits() else candidate
            ic.deleteSurroundingText(reEditBeforeLen, reEditAfterLen)
            ic.commitText(finalText, 1)
            reEditBeforeLen = 0
            reEditAfterLen = 0
            showNextWordPredictions(finalText)
            updateAutoCapitalization()
            return
        }
        if (bongoEngine.hasSession()) {
            val typedBuffer = bongoEngine.buffer
            val committed = bongoEngine.commitCandidate(index)
            if (typedBuffer.isNotEmpty() && !isIncognito()) {
                bongoEngine.learnSelection(typedBuffer, committed)
                userPrefs.learnSelection(typedBuffer, committed)
            }
            val finalText = if (userPrefs.bengaliDigits) committed.tobengaliDigits() else committed
            ic.commitText("$finalText ", 1)
            pushUndo("$finalText ", isDelete = false)
            if (!isIncognito()) {
                if (typedBuffer.isNotEmpty()) recentPhoneticMap[finalText] = typedBuffer
                userPrefs.recordTypedWord(isBangla = true)
            }
            showNextWordPredictions(finalText)
        } else if (!isBanglaMode && englishActivePrefixLen > 0) {
            ic.deleteSurroundingText(englishActivePrefixLen, 0)
            ic.commitText("$candidate ", 1)
            pushUndo("$candidate ", isDelete = false)
            englishActivePrefixLen = 0
            if (!isIncognito()) {
                userPrefs.recordTypedWord(isBangla = false)
            }
            showNextWordPredictions(candidate)
        } else {
            // Next-word prediction tapped
            val finalCandidate = if (userPrefs.bengaliDigits) candidate.tobengaliDigits() else candidate
            ic.commitText("$finalCandidate ", 1)
            pushUndo("$finalCandidate ", isDelete = false)
            if (!isIncognito()) {
                userPrefs.recordTypedWord(isBangla = isBanglaMode)
            }
            showNextWordPredictions(finalCandidate)
        }
        updateAutoCapitalization()
    }

    /** Converts ASCII digits 0-9 in a string to Bengali digits ০-৯. */
    private fun String.tobengaliDigits(): String {
        val bengali = "০১২৩৪৫৬৭৮৯"
        return map { c -> if (c in '0'..'9') bengali[c - '0'] else c }.joinToString("")
    }

    private fun showNextWordPredictions(word: String) {
        val predictions = if (isBanglaMode) {
            bongoEngine.predictNextWords(word)
        } else {
            EnglishLexicon.predictNextWords(word)
        }.take(userPrefs.candidateCount)
        if (predictions.isNotEmpty()) {
            candidateStripView?.setCandidates(predictions)
        } else {
            candidateStripView?.clear()
        }
    }

    private fun commitOngoingComposition() {
        val ic = currentInputConnection ?: return
        if (bongoEngine.hasSession()) {
            val typedBuffer = bongoEngine.buffer
            val committed = bongoEngine.commitCandidate(0)
            val finalText = if (userPrefs.bengaliDigits) committed.tobengaliDigits() else committed
            ic.commitText(finalText, 1)
            if (typedBuffer.isNotEmpty() && !isIncognito()) {
                recentPhoneticMap[finalText] = typedBuffer
            }
            candidateStripView?.clear()
        }
    }

    private fun cycleInputMode(forward: Boolean) {
        val includeProbhat = userPrefs.enableProbhatLayout ||
            userPrefs.keyboardLayout == app.getbongo.ime.engine.FixedLayoutEngine.LAYOUT_PROBHAT
        // Sequence: Phonetic(0), National(1), Borno(2), [Probhat(3)], English(-1)
        val modes = if (includeProbhat) listOf(0, 1, 2, 3, -1) else listOf(0, 1, 2, -1)
        val currentToken = if (!isBanglaMode) -1 else userPrefs.keyboardLayout.coerceIn(0, 3)
        val currentIdx = modes.indexOf(currentToken).let { if (it == -1) 0 else it }
        val nextIdx = if (forward) (currentIdx + 1) % modes.size else (currentIdx + modes.size - 1) % modes.size
        val nextToken = modes[nextIdx]

        val nextBangla = nextToken != -1
        val nextLayout = if (nextBangla) nextToken else userPrefs.keyboardLayout.coerceIn(0, 3)

        if (isEmojiSearchMode || isClipboardSearchMode) {
            isBanglaMode = nextBangla
            if (nextBangla && userPrefs.keyboardLayout != nextLayout) {
                userPrefs.keyboardLayout = nextLayout
            }
            bongoEngine.setLayout(nextLayout)
            keyboardView?.setInputMode(nextBangla, nextLayout)
            if (isEmojiSearchMode) updateEmojiSearchStrip() else updateClipboardSearchStrip()
        } else {
            commitOngoingComposition()
            isBanglaMode = nextBangla
            if (nextBangla && userPrefs.keyboardLayout != nextLayout) {
                userPrefs.keyboardLayout = nextLayout
            }
            bongoEngine.setLayout(nextLayout)
            keyboardView?.setInputMode(nextBangla, nextLayout)
        }
        updateAutoCapitalization()
    }

    override fun onUpdateSelection(
        oldSelStart: Int, oldSelEnd: Int,
        newSelStart: Int, newSelEnd: Int,
        candidatesStart: Int, candidatesEnd: Int
    ) {
        super.onUpdateSelection(oldSelStart, oldSelEnd, newSelStart, newSelEnd, candidatesStart, candidatesEnd)
        if (bongoEngine.hasSession() && (newSelStart != candidatesEnd || newSelEnd != candidatesEnd)) {
            if (candidatesStart == -1 && candidatesEnd == -1) {
                bongoEngine.resetSession()
                candidateStripView?.clear()
            }
        } else if (!bongoEngine.hasSession() && !isEmojiSearchMode && !isClipboardSearchMode &&
            newSelStart == newSelEnd && candidatesStart == -1 && candidatesEnd == -1 &&
            !isPasswordField(currentInputEditorInfo) &&
            keyboardView?.isNumpadMode != true &&
            keyboardView?.isUriInput != true &&
            keyboardView?.isEmailInput != true
        ) {
            if (suppressNextSelectionReEdit) {
                suppressNextSelectionReEdit = false
                return
            }
            val jump = kotlin.math.abs(newSelStart - oldSelStart)
            if (jump > 1) {
                val ic = currentInputConnection ?: return
                val before = ic.getTextBeforeCursor(24, 0)?.toString().orEmpty()
                val after = ic.getTextAfterCursor(24, 0)?.toString().orEmpty()
                val seps = " \n\t।.,!?;:\"()[]{}"
                val leftToken = before.takeLastWhile { it !in seps }
                val rightToken = after.takeWhile { it !in seps }
                val fullToken = leftToken + rightToken
                if (fullToken.isNotEmpty()) {
                    if (isBanglaMode) {
                        val roman = recentPhoneticMap[fullToken]
                        if (!roman.isNullOrEmpty()) {
                            reEditBeforeLen = leftToken.length
                            reEditAfterLen = rightToken.length
                            candidateStripView?.setCandidates(bongoEngine.getCandidatesForWord(roman).take(userPrefs.candidateCount))
                            return
                        }
                    } else if (fullToken.length >= 2 && fullToken.all { it in 'a'..'z' || it in 'A'..'Z' || it == '\'' }) {
                        reEditBeforeLen = leftToken.length
                        reEditAfterLen = rightToken.length
                        candidateStripView?.setCandidates(EnglishLexicon.getSuggestions(fullToken, userPrefs.candidateCount))
                        return
                    }
                }
                reEditBeforeLen = 0
                reEditAfterLen = 0
                englishActivePrefixLen = 0
                candidateStripView?.clear()
            }
        }
    }

    private fun resetComposition() {
        if (bongoEngine.hasSession()) {
            currentInputConnection?.setComposingText("", 0)
        }
        bongoEngine.resetSession()
        isCtrlActive = false
        candidateStripView?.clear()
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (event == null) return super.onKeyDown(keyCode, event)

        // Shortcut to switch mode: Control + Space
        if (keyCode == KeyEvent.KEYCODE_SPACE && (event.isCtrlPressed || event.isMetaPressed)) {
            commitOngoingComposition()
            isBanglaMode = !isBanglaMode
            keyboardView?.setInputMode(isBanglaMode, userPrefs.keyboardLayout)
            updateAutoCapitalization()
            return true
        }

        // Hardware keyboard support for active phonetic typing
        if (isBanglaMode) {
            when (keyCode) {
                KeyEvent.KEYCODE_DEL -> {
                    if (bongoEngine.hasSession()) {
                        handleKeyAction(BongoKeyboardView.KeyAction.Backspace)
                        return true
                    }
                }
                KeyEvent.KEYCODE_SPACE -> {
                    if (bongoEngine.hasSession()) {
                        handleKeyAction(BongoKeyboardView.KeyAction.Space)
                        return true
                    }
                }
                KeyEvent.KEYCODE_ENTER -> {
                    if (bongoEngine.hasSession()) {
                        handleKeyAction(BongoKeyboardView.KeyAction.Return)
                        return true
                    }
                }
                else -> {
                    val unicode = event.keyCharacterMap.get(keyCode, event.metaState)
                    if (unicode > 0 && unicode.toChar().isLetterOrDigit()) {
                        handleKeyAction(BongoKeyboardView.KeyAction.CharacterKey(unicode.toChar()))
                        return true
                    }
                }
            }
        }

        return super.onKeyDown(keyCode, event)
    }

    private fun shouldAutoSpaceAfterPunct(ch: Char, ic: android.view.inputmethod.InputConnection): Boolean {
        if (!userPrefs.autoSpaceAfterPunctuation) return false
        if (ch !in listOf(',', ';', ':', '!', '?', '।', '.')) return false
        val kv = keyboardView
        if (kv?.isUriInput == true || kv?.isEmailInput == true || kv?.isNumpadMode == true) return false
        if (isPasswordField(currentInputEditorInfo)) return false
        val before = ic.getTextBeforeCursor(2, 0)?.toString().orEmpty()
        if (before.isEmpty() || before.last().isWhitespace()) return false
        if (ch == '.' && (before.last().isDigit() || before.last() == '.')) return false
        val after = ic.getTextAfterCursor(1, 0)?.toString().orEmpty()
        if (after.startsWith(" ")) return false
        return true
    }

    private fun countMultiWordChars(before: String, wordCount: Int): Int {
        if (wordCount <= 0 || before.isEmpty()) return 0
        var idx = before.length
        var remaining = wordCount
        val seps = " \n\t।.,!?;:"
        while (idx > 0 && remaining > 0) {
            while (idx > 0 && before[idx - 1] in seps) idx--
            if (idx <= 0) break
            while (idx > 0 && before[idx - 1] !in seps) idx--
            remaining--
        }
        return before.length - idx
    }

    override fun onDestroy() {
        try {
            clipboardManager?.removePrimaryClipChangedListener(clipListener)
        } catch (_: Exception) {}
        stopVoiceListening()
        speechRecognizer?.destroy()
        speechRecognizer = null
        userPrefs.unregisterListener(prefChangeListener)
        bongoEngine.destroy()
        super.onDestroy()
    }

    private fun handlePreferenceChange(key: String?) {
        if (key == UserPreferences.KEY_KEYBOARD_LAYOUT) {
            if (bongoEngine.currentLayout != userPrefs.keyboardLayout) {
                bongoEngine.setLayout(userPrefs.keyboardLayout)
            }
            keyboardView?.setInputMode(isBanglaMode, userPrefs.keyboardLayout)
            return
        }
        if (key == UserPreferences.KEY_ONE_HANDED_MODE) {
            applyOneHandedMode()
        }
        if (key == UserPreferences.KEY_KEY_BORDERS || key == UserPreferences.KEY_SPLIT_KEYBOARD) {
            keyboardView?.buildKeyboard()
        }
        if (key == UserPreferences.KEY_TOOLBAR_ORDER || key == UserPreferences.KEY_TOOLBAR_HIDDEN) {
            candidateStripView?.showShortcuts()
        }

        val palette = ThemePalette.getPalette(userPrefs.theme, this)
        applyFloatingMode(palette)
        dividerView?.setBackgroundColor(palette.dividerColor)
        leftOneHandedBar?.setBackgroundColor(palette.surfaceColor)
        rightOneHandedBar?.setBackgroundColor(palette.surfaceColor)
        candidateStripView?.applyTheme(palette)
        keyboardView?.applyTheme(palette)
        emojiKeyboardView?.applyTheme(palette)
        clipboardKeyboardView?.applyTheme(palette)
        textEditorKeyboardView?.applyTheme(palette)

        updateKeyboardContainerHeight()
        rootView?.requestLayout()
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()
}
