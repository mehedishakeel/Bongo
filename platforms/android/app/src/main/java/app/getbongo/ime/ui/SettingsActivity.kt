package app.getbongo.ime.ui

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.HorizontalScrollView
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.widget.SwitchCompat
import app.getbongo.ime.R
import app.getbongo.ime.engine.BongoNative
import app.getbongo.ime.model.UserPreferences

/**
 * Modern, clean, uncluttered settings & activation screen for Bongo.
 * Uses grouped cards, dynamic activation hero card, and clean typography.
 */
class SettingsActivity : Activity() {

    private var refreshShortcutsCallback: (() -> Unit)? = null

    private lateinit var userPrefs: UserPreferences
    private lateinit var heroCardContainer: LinearLayout

    private companion object {
        const val REQ_IMPORT_SHORTCUTS = 4101
        const val REQ_EXPORT_SHORTCUTS = 4102
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        userPrefs = UserPreferences(this)

        val root = ScrollView(this).apply {
            setBackgroundColor(Color.parseColor("#0d0d0f")) // Deep obsidian
            isFillViewport = true
            isHorizontalScrollBarEnabled = false
            isVerticalScrollBarEnabled = false
        }

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(28), dp(18), dp(40))
        }

        // --- Clean Minimal Header ---
        val headerLayout = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(8), 0, dp(24))
        }

        val appIcon = ImageView(this).apply {
            setImageResource(R.mipmap.ic_launcher)
            layoutParams = LinearLayout.LayoutParams(dp(44), dp(44)).apply {
                setMargins(0, 0, dp(14), 0)
            }
        }


        val titleCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        val appTitle = TextView(this).apply {
            text = getString(R.string.app_name)
            textSize = 22f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
        }
        val verName = try {
            packageManager.getPackageInfo(packageName, 0).versionName ?: "1.2.1"
        } catch (_: Exception) {
            "1.2.1"
        }
        val versionTag = TextView(this).apply {
            text = getString(R.string.settings_subtitle_fmt, verName)
            textSize = 12f
            setTextColor(Color.parseColor("#8e8e93"))
        }
        titleCol.addView(appTitle)
        titleCol.addView(versionTag)

        headerLayout.addView(appIcon)
        headerLayout.addView(titleCol)
        container.addView(headerLayout)

        // --- Smart Activation Hero Card ---
        heroCardContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        container.addView(heroCardContainer)
        container.addView(createSpacer(dp(22)))

        // --- Appearance Card ---
        container.addView(createSectionHeader(getString(R.string.section_appearance)))
        val appearanceCard = createGroupCard()

        // Theme Selector
        appearanceCard.addView(createSettingTitle(getString(R.string.setting_theme_title), getString(R.string.setting_theme_sub)))
        val themeScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
        }
        val themeRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(8), 0, dp(14))
        }
        val themeOptions = listOf(
            "auto" to getString(R.string.theme_auto),
            "dynamic" to getString(R.string.theme_dynamic),
            "midnight" to getString(R.string.theme_midnight),
            "oled" to getString(R.string.theme_oled),
            "light" to getString(R.string.theme_light),
            "emerald" to getString(R.string.theme_emerald),
            "crimson" to getString(R.string.theme_crimson),
            "nord" to getString(R.string.theme_nord)
        )
        val themeButtons = mutableListOf<Button>()

        themeOptions.forEach { (key, label) ->
            val isSelected = userPrefs.theme == key
            val btn = Button(this).apply {
                text = label
                textSize = 12f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(if (isSelected) Color.WHITE else Color.parseColor("#9ca3af"))
                background = createPillBackground(isSelected)
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(38)).apply {
                    setMargins(dp(3), 0, dp(3), 0)
                }
                setPadding(dp(16), 0, dp(16), 0)
                setOnClickListener {
                    userPrefs.theme = key
                    themeButtons.forEachIndexed { i, b ->
                        val sel = themeOptions[i].first == key
                        b.setTextColor(if (sel) Color.WHITE else Color.parseColor("#9ca3af"))
                        b.background = createPillBackground(sel)
                    }
                }
            }
            themeButtons.add(btn)
            themeRow.addView(btn)
        }
        themeScroll.addView(themeRow)
        appearanceCard.addView(themeScroll)
        appearanceCard.addView(createDivider())

        // Key Borders Toggle
        appearanceCard.addView(createSwitchRow(
            getString(R.string.setting_key_borders_title),
            getString(R.string.setting_key_borders_sub),
            userPrefs.showKeyBorders
        ) { userPrefs.showKeyBorders = it })
        appearanceCard.addView(createDivider())

        // One-Handed Mode Selector
        appearanceCard.addView(createSettingTitle(getString(R.string.setting_one_handed_title), getString(R.string.setting_one_handed_sub)))
        val oneHandedRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            weightSum = 3f
            setPadding(0, dp(8), 0, dp(14))
        }
        val oneHandedOptions = listOf(
            "none" to getString(R.string.one_handed_none),
            "left" to getString(R.string.one_handed_left),
            "right" to getString(R.string.one_handed_right)
        )
        val oneHandedButtons = mutableListOf<Button>()
        oneHandedOptions.forEach { (mode, label) ->
            val isSelected = userPrefs.oneHandedMode == mode
            val btn = Button(this).apply {
                text = label
                textSize = 12f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(if (isSelected) Color.WHITE else Color.parseColor("#9ca3af"))
                background = createPillBackground(isSelected)
                layoutParams = LinearLayout.LayoutParams(0, dp(38), 1f).apply {
                    setMargins(dp(3), 0, dp(3), 0)
                }
                setOnClickListener {
                    userPrefs.oneHandedMode = mode
                    oneHandedButtons.forEachIndexed { i, b ->
                        val sel = oneHandedOptions[i].first == mode
                        b.setTextColor(if (sel) Color.WHITE else Color.parseColor("#9ca3af"))
                        b.background = createPillBackground(sel)
                    }
                }
            }
            oneHandedButtons.add(btn)
            oneHandedRow.addView(btn)
        }
        appearanceCard.addView(oneHandedRow)
        appearanceCard.addView(createDivider())

        // Keyboard Height Selector
        appearanceCard.addView(createSettingTitle(getString(R.string.setting_height_title), getString(R.string.setting_height_sub)))
        val heightRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            weightSum = 3f
            setPadding(0, dp(8), 0, dp(14))
        }
        val heightOptions = listOf(
            250 to getString(R.string.height_compact),
            270 to getString(R.string.height_standard),
            295 to getString(R.string.height_tall)
        )
        val heightButtons = mutableListOf<Button>()

        heightOptions.forEach { (h, label) ->
            val isSelected = userPrefs.keyboardHeightDp == h
            val btn = Button(this).apply {
                text = label
                textSize = 12f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(if (isSelected) Color.WHITE else Color.parseColor("#9ca3af"))
                background = createPillBackground(isSelected)
                layoutParams = LinearLayout.LayoutParams(0, dp(38), 1f).apply {
                    setMargins(dp(3), 0, dp(3), 0)
                }
                setOnClickListener {
                    userPrefs.keyboardHeightDp = h
                    heightButtons.forEachIndexed { i, b ->
                        val sel = heightOptions[i].first == h
                        b.setTextColor(if (sel) Color.WHITE else Color.parseColor("#9ca3af"))
                        b.background = createPillBackground(sel)
                    }
                }
            }
            heightButtons.add(btn)
            heightRow.addView(btn)
        }
        appearanceCard.addView(heightRow)
        appearanceCard.addView(createDivider())

        // Top Number Row Toggle
        appearanceCard.addView(createSwitchRow(
            getString(R.string.setting_number_row_title),
            getString(R.string.setting_number_row_sub),
            userPrefs.showNumberRow
        ) { userPrefs.showNumberRow = it })
        appearanceCard.addView(createDivider())

        appearanceCard.addView(createSwitchRow(
            getString(R.string.setting_split_title),
            getString(R.string.setting_split_sub),
            userPrefs.splitKeyboard
        ) { userPrefs.splitKeyboard = it })
        appearanceCard.addView(createDivider())

        appearanceCard.addView(createSwitchRow(
            getString(R.string.setting_floating_title),
            getString(R.string.setting_floating_sub),
            userPrefs.floatingMode
        ) { userPrefs.floatingMode = it })

        container.addView(appearanceCard)
        container.addView(createSpacer(dp(22)))

        // --- Keyboard Layout Card ---
        container.addView(createSectionHeader(getString(R.string.section_layout)))
        val layoutCard = createGroupCard()

        layoutCard.addView(createSettingTitle(getString(R.string.setting_default_layout_title), getString(R.string.setting_default_layout_sub)))

        val layoutOptions = listOf(
            Triple(0, getString(R.string.layout_avro_name), getString(R.string.layout_avro_desc)),
            Triple(1, getString(R.string.layout_national_name), getString(R.string.layout_national_desc)),
            Triple(2, getString(R.string.layout_borno_name), getString(R.string.layout_borno_desc)),
            Triple(3, getString(R.string.layout_probhat_name), getString(R.string.layout_probhat_desc))
        )

        val layoutTitleViews = mutableListOf<TextView>()
        val layoutIndicatorViews = mutableListOf<TextView>()

        layoutOptions.forEachIndexed { _, (id, name, desc) ->
            layoutCard.addView(createDivider())

            val isSelected = userPrefs.keyboardLayout == id

            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, dp(8), 0, dp(8))
                isClickable = true
                isFocusable = true
            }

            val textCol = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    setMargins(0, 0, dp(12), 0)
                }
            }

            val tvTitle = TextView(this).apply {
                text = name
                textSize = 14f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(if (isSelected) Color.WHITE else Color.parseColor("#e4e4e7"))
            }

            val tvDesc = TextView(this).apply {
                text = desc
                textSize = 11f
                setTextColor(Color.parseColor("#71717a"))
                setPadding(0, dp(2), 0, 0)
            }

            textCol.addView(tvTitle)
            textCol.addView(tvDesc)

            val pillIndicator = TextView(this).apply {
                textSize = 12f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(if (isSelected) Color.WHITE else Color.parseColor("#71717a"))
                background = createPillBackground(isSelected)
                setPadding(dp(12), dp(6), dp(12), dp(6))
                text = getString(if (isSelected) R.string.pill_active else R.string.pill_select)
            }

            row.addView(textCol)
            row.addView(pillIndicator)

            row.setOnClickListener {
                userPrefs.keyboardLayout = id
                layoutOptions.forEachIndexed { idx, opt ->
                    val sel = opt.first == id
                    layoutTitleViews[idx].setTextColor(if (sel) Color.WHITE else Color.parseColor("#e4e4e7"))
                    layoutIndicatorViews[idx].apply {
                        setTextColor(if (sel) Color.WHITE else Color.parseColor("#71717a"))
                        background = createPillBackground(sel)
                        text = getString(if (sel) R.string.pill_active else R.string.pill_select)
                    }
                }
            }

            layoutTitleViews.add(tvTitle)
            layoutIndicatorViews.add(pillIndicator)
            layoutCard.addView(row)
        }

        layoutCard.addView(createDivider())
        layoutCard.addView(createSwitchRow(
            getString(R.string.setting_probhat_cycle_title),
            getString(R.string.setting_probhat_cycle_sub),
            userPrefs.enableProbhatLayout
        ) { userPrefs.enableProbhatLayout = it })

        container.addView(layoutCard)
        container.addView(createSpacer(dp(22)))

        // --- Typing & Gestures Card ---
        container.addView(createSectionHeader(getString(R.string.section_gestures)))
        val gesturesCard = createGroupCard()

        gesturesCard.addView(createSwitchRow(
            getString(R.string.setting_popup_title),
            getString(R.string.setting_popup_sub),
            userPrefs.keyPopupPreview
        ) { userPrefs.keyPopupPreview = it })
        gesturesCard.addView(createDivider())

        gesturesCard.addView(createSwitchRow(
            getString(R.string.setting_scrubbing_title),
            getString(R.string.setting_scrubbing_sub),
            userPrefs.cursorScrubbing
        ) { userPrefs.cursorScrubbing = it })
        gesturesCard.addView(createDivider())

        gesturesCard.addView(createSwitchRow(
            getString(R.string.setting_swipe_delete_title),
            getString(R.string.setting_swipe_delete_sub),
            userPrefs.swipeDeleteWords
        ) { userPrefs.swipeDeleteWords = it })
        gesturesCard.addView(createDivider())

        gesturesCard.addView(createSwitchRow(
            getString(R.string.setting_double_space_title),
            getString(R.string.setting_double_space_sub),
            userPrefs.doubleSpacePeriod
        ) { userPrefs.doubleSpacePeriod = it })
        gesturesCard.addView(createDivider())

        gesturesCard.addView(createSwitchRow(
            getString(R.string.setting_long_press_title),
            getString(R.string.setting_long_press_sub),
            userPrefs.longPressSymbols
        ) { userPrefs.longPressSymbols = it })
        gesturesCard.addView(createDivider())

        gesturesCard.addView(createSwitchRow(
            getString(R.string.setting_quick_punct_title),
            getString(R.string.setting_quick_punct_sub),
            userPrefs.quickPunctuationPopup
        ) { userPrefs.quickPunctuationPopup = it })
        gesturesCard.addView(createDivider())

        gesturesCard.addView(createSwitchRow(
            getString(R.string.setting_auto_space_title),
            getString(R.string.setting_auto_space_sub),
            userPrefs.autoSpaceAfterPunctuation
        ) { userPrefs.autoSpaceAfterPunctuation = it })
        gesturesCard.addView(createDivider())

        val lpDelayRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(8), dp(16), dp(12))
        }
        lpDelayRow.addView(createSettingTitle(getString(R.string.setting_lp_delay_title), getString(R.string.setting_lp_delay_sub)).apply {
            setPadding(0, 0, dp(8), 0)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        val lpChipsLayout = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val lpDelays = listOf(
            getString(R.string.delay_fast) to 240,
            getString(R.string.delay_normal) to 380,
            getString(R.string.delay_slow) to 520
        )
        fun refreshLpDelayChips() {
            lpChipsLayout.removeAllViews()
            for ((label, ms) in lpDelays) {
                val isSelected = userPrefs.longPressDelayMs == ms
                val chip = TextView(this).apply {
                    text = label
                    textSize = 12.5f
                    typeface = Typeface.DEFAULT_BOLD
                    setTextColor(if (isSelected) Color.WHITE else Color.parseColor("#8e8e93"))
                    setPadding(dp(10), dp(5), dp(10), dp(5))
                    background = GradientDrawable().apply {
                        cornerRadius = dp(12).toFloat()
                        setColor(if (isSelected) Color.parseColor("#6366f1") else Color.parseColor("#2c2c2e"))
                    }
                    val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                        setMargins(dp(3), 0, dp(3), 0)
                    }
                    layoutParams = lp
                    setOnClickListener {
                        userPrefs.longPressDelayMs = ms
                        refreshLpDelayChips()
                    }
                }
                lpChipsLayout.addView(chip)
            }
        }
        refreshLpDelayChips()
        lpDelayRow.addView(lpChipsLayout)
        gesturesCard.addView(lpDelayRow)
        gesturesCard.addView(createDivider())

        gesturesCard.addView(createSwitchRow(
            getString(R.string.setting_auto_cap_title),
            getString(R.string.setting_auto_cap_sub),
            userPrefs.autoCapitalization
        ) { userPrefs.autoCapitalization = it })
        gesturesCard.addView(createDivider())

        gesturesCard.addView(createSwitchRow(
            getString(R.string.setting_bn_digits_title),
            getString(R.string.setting_bn_digits_sub),
            userPrefs.bengaliDigits
        ) { userPrefs.bengaliDigits = it })
        gesturesCard.addView(createDivider())

        val candCountRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(10), dp(16), dp(12))
        }
        candCountRow.addView(createSettingTitle(getString(R.string.setting_cand_count_title), getString(R.string.setting_cand_count_sub)).apply {
            setPadding(0, 0, dp(8), 0)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        val candChipsLayout = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        val candCounts = listOf(3, 5, 7, 9)
        fun refreshCandChips() {
            candChipsLayout.removeAllViews()
            for (cnt in candCounts) {
                val isSelected = userPrefs.candidateCount == cnt
                val chip = TextView(this).apply {
                    text = cnt.toString()
                    textSize = 12.5f
                    typeface = Typeface.DEFAULT_BOLD
                    setTextColor(if (isSelected) Color.WHITE else Color.parseColor("#8e8e93"))
                    setPadding(dp(10), dp(5), dp(10), dp(5))
                    background = GradientDrawable().apply {
                        cornerRadius = dp(12).toFloat()
                        setColor(if (isSelected) Color.parseColor("#6366f1") else Color.parseColor("#2c2c2e"))
                    }
                    val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                        setMargins(dp(3), 0, dp(3), 0)
                    }
                    layoutParams = lp
                    setOnClickListener {
                        userPrefs.candidateCount = cnt
                        refreshCandChips()
                    }
                }
                candChipsLayout.addView(chip)
            }
        }
        refreshCandChips()
        candCountRow.addView(candChipsLayout)
        gesturesCard.addView(candCountRow)

        container.addView(gesturesCard)
        container.addView(createSpacer(dp(22)))

        // --- Feedback Card ---
        container.addView(createSectionHeader(getString(R.string.section_feedback)))
        val feedbackCard = createGroupCard()

        feedbackCard.addView(createSwitchRow(
            getString(R.string.setting_haptic_title),
            getString(R.string.setting_haptic_sub),
            userPrefs.hapticFeedback
        ) { userPrefs.hapticFeedback = it })

        val intensityRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(8), dp(16), dp(12))
        }
        val intensityLabel = TextView(this).apply {
            text = getString(R.string.setting_vibration_intensity)
            textSize = 14.5f
            setTextColor(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        intensityRow.addView(intensityLabel)

        val chipsLayout = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        val intensities = listOf(
            getString(R.string.intensity_subtle) to 15,
            getString(R.string.intensity_normal) to 25,
            getString(R.string.intensity_strong) to 45
        )
        fun refreshIntensityChips() {
            chipsLayout.removeAllViews()
            for ((label, ms) in intensities) {
                val isSelected = userPrefs.vibrationDurationMs == ms
                val chip = TextView(this).apply {
                    text = label
                    textSize = 12.5f
                    typeface = Typeface.DEFAULT_BOLD
                    setTextColor(if (isSelected) Color.WHITE else Color.parseColor("#8e8e93"))
                    setPadding(dp(10), dp(5), dp(10), dp(5))
                    background = GradientDrawable().apply {
                        cornerRadius = dp(12).toFloat()
                        setColor(if (isSelected) Color.parseColor("#6366f1") else Color.parseColor("#2c2c2e"))
                    }
                    val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                        setMargins(dp(3), 0, dp(3), 0)
                    }
                    layoutParams = lp
                    setOnClickListener {
                        userPrefs.vibrationDurationMs = ms
                        refreshIntensityChips()
                        try {
                            val v = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                (getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? android.os.VibratorManager)?.defaultVibrator
                            } else {
                                @Suppress("DEPRECATION")
                                getSystemService(Context.VIBRATOR_SERVICE) as? android.os.Vibrator
                            }
                            v?.vibrate(android.os.VibrationEffect.createOneShot(ms.toLong(), android.os.VibrationEffect.DEFAULT_AMPLITUDE))
                        } catch (_: Exception) {}
                    }
                }
                chipsLayout.addView(chip)
            }
        }
        refreshIntensityChips()
        intensityRow.addView(chipsLayout)
        feedbackCard.addView(intensityRow)
        feedbackCard.addView(createDivider())

        feedbackCard.addView(createSwitchRow(
            getString(R.string.setting_sound_title),
            getString(R.string.setting_sound_sub),
            userPrefs.soundFeedback
        ) { userPrefs.soundFeedback = it })

        container.addView(feedbackCard)
        container.addView(createSpacer(dp(22)))

        // --- Shortcuts & User Dictionary Card ---
        container.addView(createSectionHeader(getString(R.string.section_shortcuts)))
        val shortcutsCard = createGroupCard()
        shortcutsCard.addView(createSettingTitle(getString(R.string.setting_shortcuts_title), getString(R.string.setting_shortcuts_sub)))

        val userDict = app.getbongo.ime.model.UserDictionaryManager(this)
        val shortcutsListContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        fun refreshShortcutsList() {
            shortcutsListContainer.removeAllViews()
            val shortcuts = userDict.getShortcuts()
            if (shortcuts.isEmpty()) {
                val emptyTv = TextView(this).apply {
                    text = getString(R.string.shortcuts_empty)
                    textSize = 12f
                    setTextColor(Color.parseColor("#71717a"))
                    setPadding(0, dp(6), 0, dp(10))
                }
                shortcutsListContainer.addView(emptyTv)
                return
            }

            for ((k, v) in shortcuts) {
                val itemRow = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(0, dp(6), 0, dp(6))
                }

                val keyBadge = TextView(this).apply {
                    text = k
                    textSize = 12f
                    typeface = Typeface.DEFAULT_BOLD
                    setTextColor(Color.parseColor("#818cf8"))
                    background = GradientDrawable().apply {
                        cornerRadius = dp(6).toFloat()
                        setColor(Color.parseColor("#1f1f2e"))
                        setStroke(dp(1), Color.parseColor("#3730a3"))
                    }
                    setPadding(dp(8), dp(3), dp(8), dp(3))
                }

                val arrow = TextView(this).apply {
                    text = "➔"
                    textSize = 12f
                    setTextColor(Color.parseColor("#6366f1"))
                    setPadding(dp(8), 0, dp(8), 0)
                }

                val valText = TextView(this).apply {
                    text = v
                    textSize = 13f
                    typeface = Typeface.DEFAULT_BOLD
                    setTextColor(Color.WHITE)
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                }

                val deleteBtn = TextView(this).apply {
                    text = "✕"
                    textSize = 13f
                    setTextColor(Color.parseColor("#ef4444"))
                    setPadding(dp(10), dp(6), dp(10), dp(6))
                    isClickable = true
                    isFocusable = true
                    setOnClickListener {
                        userDict.deleteShortcut(k)
                        refreshShortcutsList()
                    }
                }

                itemRow.addView(keyBadge)
                itemRow.addView(arrow)
                itemRow.addView(valText)
                itemRow.addView(deleteBtn)
                shortcutsListContainer.addView(itemRow)
            }
        }

        refreshShortcutsList()
        shortcutsCard.addView(shortcutsListContainer)
        shortcutsCard.addView(createDivider())

        // Add Shortcut input row
        val addRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(4), 0, dp(8))
        }

        val shortcutInput = EditText(this).apply {
            hint = getString(R.string.shortcut_key_hint)
            setHintTextColor(Color.parseColor("#71717a"))
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            background = GradientDrawable().apply {
                cornerRadius = dp(8).toFloat()
                setColor(Color.parseColor("#1c1c24"))
                setStroke(dp(1), Color.parseColor("#2a2b36"))
            }
            setPadding(dp(10), dp(8), dp(10), dp(8))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                setMargins(0, 0, dp(6), 0)
            }
        }

        val expansionInput = EditText(this).apply {
            hint = getString(R.string.shortcut_val_hint)
            setHintTextColor(Color.parseColor("#71717a"))
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            background = GradientDrawable().apply {
                cornerRadius = dp(8).toFloat()
                setColor(Color.parseColor("#1c1c24"))
                setStroke(dp(1), Color.parseColor("#2a2b36"))
            }
            setPadding(dp(10), dp(8), dp(10), dp(8))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.4f).apply {
                setMargins(0, 0, dp(6), 0)
            }
        }

        val addBtn = Button(this).apply {
            text = getString(R.string.btn_add)
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply {
                cornerRadius = dp(8).toFloat()
                setColor(Color.parseColor("#4f46e5"))
            }
            setOnClickListener {
                val sc = shortcutInput.text?.toString() ?: ""
                val ex = expansionInput.text?.toString() ?: ""
                if (userDict.addShortcut(sc, ex)) {
                    shortcutInput.setText("")
                    expansionInput.setText("")
                    refreshShortcutsList()
                }
            }
        }

        addRow.addView(shortcutInput)
        addRow.addView(expansionInput)
        addRow.addView(addBtn)
        shortcutsCard.addView(addRow)

        // Preset and Import/Export row
        val actionsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(4), 0, dp(4))
        }

        val presetsBtn = Button(this).apply {
            text = getString(R.string.btn_load_presets)
            textSize = 11f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply {
                cornerRadius = dp(8).toFloat()
                setColor(Color.parseColor("#1f1f26"))
                setStroke(dp(1), Color.parseColor("#3730a3"))
            }
            layoutParams = LinearLayout.LayoutParams(0, dp(36), 1.2f).apply {
                setMargins(0, 0, dp(4), 0)
            }
            setOnClickListener {
                userDict.loadPresets()
                refreshShortcutsList()
            }
        }

        val exportBtn = Button(this).apply {
            text = getString(R.string.btn_copy_json)
            textSize = 11f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#9ca3af"))
            background = GradientDrawable().apply {
                cornerRadius = dp(8).toFloat()
                setColor(Color.parseColor("#1f1f26"))
                setStroke(dp(1), Color.parseColor("#2d2d38"))
            }
            layoutParams = LinearLayout.LayoutParams(0, dp(36), 0.8f).apply {
                setMargins(dp(4), 0, 0, 0)
            }
            setOnClickListener {
                val json = userDict.exportToJson()
                val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
                cm?.setPrimaryClip(android.content.ClipData.newPlainText("Bongo Shortcuts", json))
                android.widget.Toast.makeText(this@SettingsActivity, getString(R.string.toast_shortcuts_copied), android.widget.Toast.LENGTH_SHORT).show()
            }
        }

        val resetMemoryBtn = Button(this).apply {
            text = getString(R.string.btn_reset_learned)
            textSize = 11f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#f87171"))
            background = GradientDrawable().apply {
                cornerRadius = dp(8).toFloat()
                setColor(Color.parseColor("#1f1f26"))
                setStroke(dp(1), Color.parseColor("#451a1a"))
            }
            layoutParams = LinearLayout.LayoutParams(0, dp(36), 1.1f).apply {
                setMargins(dp(4), 0, 0, 0)
            }
            setOnClickListener {
                userPrefs.clearLearnedSelections()
                android.widget.Toast.makeText(this@SettingsActivity, getString(R.string.toast_learned_reset), android.widget.Toast.LENGTH_SHORT).show()
            }
        }

        actionsRow.addView(presetsBtn)
        actionsRow.addView(exportBtn)
        actionsRow.addView(resetMemoryBtn)
        shortcutsCard.addView(actionsRow)

        val fileIoRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(4), 0, dp(4))
        }
        val importFileBtn = Button(this).apply {
            text = getString(R.string.btn_import_json)
            textSize = 11f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply {
                cornerRadius = dp(8).toFloat()
                setColor(Color.parseColor("#1f1f26"))
                setStroke(dp(1), Color.parseColor("#2d2d38"))
            }
            layoutParams = LinearLayout.LayoutParams(0, dp(36), 1f).apply {
                setMargins(0, 0, dp(4), 0)
            }
            setOnClickListener {
                try {
                    val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                        addCategory(Intent.CATEGORY_OPENABLE)
                        type = "*/*"
                    }
                    @Suppress("DEPRECATION")
                    startActivityForResult(intent, REQ_IMPORT_SHORTCUTS)
                } catch (_: Exception) {}
            }
        }
        val exportFileBtn = Button(this).apply {
            text = getString(R.string.btn_export_json)
            textSize = 11f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply {
                cornerRadius = dp(8).toFloat()
                setColor(Color.parseColor("#1f1f26"))
                setStroke(dp(1), Color.parseColor("#2d2d38"))
            }
            layoutParams = LinearLayout.LayoutParams(0, dp(36), 1f).apply {
                setMargins(dp(4), 0, 0, 0)
            }
            setOnClickListener {
                try {
                    val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                        addCategory(Intent.CATEGORY_OPENABLE)
                        type = "application/json"
                        putExtra(Intent.EXTRA_TITLE, "bongo_shortcuts.json")
                    }
                    @Suppress("DEPRECATION")
                    startActivityForResult(intent, REQ_EXPORT_SHORTCUTS)
                } catch (_: Exception) {}
            }
        }
        fileIoRow.addView(importFileBtn)
        fileIoRow.addView(exportFileBtn)
        shortcutsCard.addView(fileIoRow)

        refreshShortcutsCallback = { refreshShortcutsList() }

        container.addView(shortcutsCard)
        container.addView(createSpacer(dp(22)))

        // --- Linguistic Tools Card ---
        container.addView(createSectionHeader(getString(R.string.section_tools)))
        val toolsCard = createGroupCard()
        toolsCard.addView(createSettingTitle(getString(R.string.setting_num_conv_title), getString(R.string.setting_num_conv_sub)))

        val numInput = EditText(this).apply {
            hint = getString(R.string.num_conv_hint)
            setHintTextColor(Color.parseColor("#71717a"))
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            inputType = android.text.InputType.TYPE_CLASS_NUMBER or android.text.InputType.TYPE_CLASS_TEXT
            background = GradientDrawable().apply {
                cornerRadius = dp(8).toFloat()
                setColor(Color.parseColor("#1c1c24"))
                setStroke(dp(1), Color.parseColor("#2a2b36"))
            }
            setPadding(dp(12), dp(10), dp(12), dp(10))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                setMargins(0, dp(4), 0, dp(10))
            }
        }

        val resultBox = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = GradientDrawable().apply {
                cornerRadius = dp(8).toFloat()
                setColor(Color.parseColor("#181820"))
                setStroke(dp(1), Color.parseColor("#2e2e3d"))
            }
            setPadding(dp(14), dp(12), dp(10), dp(12))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }

        val resultText = TextView(this).apply {
            text = getString(R.string.num_conv_default)
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#34d399"))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }

        val copyResultBtn = TextView(this).apply {
            text = getString(R.string.btn_copy)
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#818cf8"))
            setPadding(dp(8), dp(4), dp(8), dp(4))
            isClickable = true
            isFocusable = true
        }

        resultBox.addView(resultText)
        resultBox.addView(copyResultBtn)

        var asCurrency = false
        fun updateConversion() {
            val q = numInput.text?.toString() ?: ""
            if (q.isBlank()) {
                resultText.text = getString(R.string.num_conv_empty)
                resultText.setTextColor(Color.parseColor("#71717a"))
            } else {
                val words = app.getbongo.ime.util.BengaliNumberToWords.convert(q, asCurrency)
                resultText.text = words
                resultText.setTextColor(Color.parseColor("#34d399"))
            }
        }

        numInput.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                updateConversion()
            }
            override fun afterTextChanged(s: android.text.Editable?) {}
        })

        copyResultBtn.setOnClickListener {
            val txt = resultText.text?.toString() ?: ""
            if (txt.isNotEmpty() && !(numInput.text?.toString().isNullOrBlank() && txt == getString(R.string.num_conv_empty))) {
                val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
                cm?.setPrimaryClip(android.content.ClipData.newPlainText("Bengali Words", txt))
                android.widget.Toast.makeText(this@SettingsActivity, getString(R.string.toast_copied_fmt, txt), android.widget.Toast.LENGTH_SHORT).show()
            }
        }

        toolsCard.addView(numInput)
        toolsCard.addView(resultBox)
        toolsCard.addView(createSpacer(dp(8)))

        val currencySwitch = createSwitchRow(
            getString(R.string.setting_currency_title),
            getString(R.string.setting_currency_sub),
            false
        ) {
            asCurrency = it
            updateConversion()
        }
        toolsCard.addView(currencySwitch)

        container.addView(toolsCard)
        container.addView(createSpacer(dp(22)))

        // --- Privacy & Typing Stats ---
        container.addView(createSectionHeader(getString(R.string.section_privacy)))
        val privacyCard = createGroupCard()
        val privacyDisclosure = TextView(this).apply {
            text = getString(R.string.privacy_disclosure)
            textSize = 12f
            setTextColor(Color.parseColor("#a1a1aa"))
            setPadding(0, 0, 0, dp(10))
        }
        privacyCard.addView(privacyDisclosure)
        privacyCard.addView(createDivider())

        val statsSummaryView = TextView(this).apply {
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#f4f4f5"))
            setPadding(0, dp(10), 0, dp(10))
        }
        fun refreshStatsSummary() {
            statsSummaryView.text = getString(
                R.string.stats_summary_fmt,
                userPrefs.statsWordsTyped,
                userPrefs.statsBanglaWords,
                userPrefs.statsEnglishWords
            )
        }
        refreshStatsSummary()
        privacyCard.addView(statsSummaryView)

        val resetStatsBtn = TextView(this).apply {
            text = getString(R.string.btn_reset_stats)
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#fca5a5"))
            gravity = Gravity.CENTER
            setPadding(dp(12), dp(10), dp(12), dp(10))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#2a1618"))
                cornerRadius = dp(10).toFloat()
                setStroke(dp(1), Color.parseColor("#7f1d1d"))
            }
            setOnClickListener {
                userPrefs.resetTypingStats()
                userPrefs.clearLearnedSelections()
                refreshStatsSummary()
                android.widget.Toast.makeText(
                    this@SettingsActivity,
                    getString(R.string.toast_stats_cleared),
                    android.widget.Toast.LENGTH_SHORT
                ).show()
            }
        }
        privacyCard.addView(resetStatsBtn)
        container.addView(privacyCard)
        container.addView(createSpacer(dp(22)))

        // --- Toolbar Customization Card ---
        container.addView(createSectionHeader(getString(R.string.section_toolbar)))
        val toolbarCard = createGroupCard()
        toolbarCard.addView(createSettingTitle(getString(R.string.setting_toolbar_title), getString(R.string.setting_toolbar_sub)))
        val toolbarListContainer = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val toolbarLabels = mapOf(
            "emoji" to getString(R.string.tb_emoji),
            "theme" to getString(R.string.tb_theme),
            "clipboard" to getString(R.string.tb_clipboard),
            "editor" to getString(R.string.tb_editor),
            "onehanded" to getString(R.string.tb_onehanded),
            "settings" to getString(R.string.tb_settings),
            "more" to getString(R.string.tb_more),
            "voice" to getString(R.string.tb_voice),
            "esc" to getString(R.string.tb_esc),
            "tab" to getString(R.string.tb_tab),
            "ctrl" to getString(R.string.tb_ctrl),
            "select_all" to getString(R.string.tb_select_all),
            "copy" to getString(R.string.tb_copy),
            "paste" to getString(R.string.tb_paste),
            "cursor_left" to getString(R.string.tb_cursor_left),
            "cursor_right" to getString(R.string.tb_cursor_right)
        )
        fun refreshToolbarCustomizer() {
            toolbarListContainer.removeAllViews()
            val order = userPrefs.getToolbarOrder().toMutableList()
            val hidden = userPrefs.getHiddenToolbarItems().toMutableSet()
            order.forEachIndexed { idx, id ->
                val isVisible = id !in hidden
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(dp(4), dp(4), dp(4), dp(4))
                }
                val title = TextView(this).apply {
                    text = toolbarLabels[id] ?: id
                    textSize = 13f
                    setTextColor(if (isVisible) Color.WHITE else Color.parseColor("#71717a"))
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                }
                val upBtn = TextView(this).apply {
                    text = "▲"
                    textSize = 12f
                    setTextColor(if (idx > 0) Color.WHITE else Color.parseColor("#3f3f46"))
                    setPadding(dp(8), dp(4), dp(8), dp(4))
                    setOnClickListener {
                        if (idx > 0) {
                            val swap = order[idx - 1]
                            order[idx - 1] = id
                            order[idx] = swap
                            userPrefs.setToolbarOrder(order)
                            refreshToolbarCustomizer()
                        }
                    }
                }
                val downBtn = TextView(this).apply {
                    text = "▼"
                    textSize = 12f
                    setTextColor(if (idx < order.lastIndex) Color.WHITE else Color.parseColor("#3f3f46"))
                    setPadding(dp(8), dp(4), dp(8), dp(4))
                    setOnClickListener {
                        if (idx < order.lastIndex) {
                            val swap = order[idx + 1]
                            order[idx + 1] = id
                            order[idx] = swap
                            userPrefs.setToolbarOrder(order)
                            refreshToolbarCustomizer()
                        }
                    }
                }
                val toggleBtn = TextView(this).apply {
                    text = getString(if (isVisible) R.string.toolbar_shown else R.string.toolbar_hidden)
                    textSize = 11.5f
                    typeface = Typeface.DEFAULT_BOLD
                    setTextColor(if (isVisible) Color.WHITE else Color.parseColor("#9ca3af"))
                    setPadding(dp(10), dp(4), dp(10), dp(4))
                    background = GradientDrawable().apply {
                        cornerRadius = dp(10).toFloat()
                        setColor(if (isVisible) Color.parseColor("#4f46e5") else Color.parseColor("#27272a"))
                    }
                    setOnClickListener {
                        if (id in hidden) hidden.remove(id) else hidden.add(id)
                        userPrefs.setHiddenToolbarItems(hidden)
                        refreshToolbarCustomizer()
                    }
                }
                row.addView(title)
                row.addView(upBtn)
                row.addView(downBtn)
                row.addView(toggleBtn)
                toolbarListContainer.addView(row)
            }
        }
        refreshToolbarCustomizer()
        toolbarCard.addView(toolbarListContainer)
        container.addView(toolbarCard)
        container.addView(createSpacer(dp(22)))

        // --- Core Engine Status Badge ---
        container.addView(createSectionHeader(getString(R.string.section_engine)))
        val statusCard = createGroupCard()
        val statusRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(4), 0, dp(4))
        }
        val isNative = BongoNative.isLoaded
        val statusDot = View(this).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(if (isNative) Color.parseColor("#10b981") else Color.parseColor("#3b82f6"))
            }
            layoutParams = LinearLayout.LayoutParams(dp(10), dp(10)).apply {
                setMargins(0, 0, dp(10), 0)
            }
        }
        val statusText = TextView(this).apply {
            text = getString(if (isNative) R.string.engine_native_status else R.string.engine_kotlin_status)
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#e4e4e7"))
        }
        statusRow.addView(statusDot)
        statusRow.addView(statusText)
        statusCard.addView(statusRow)
        container.addView(statusCard)

        // Footer
        val footer = TextView(this).apply {
            text = getString(R.string.settings_footer)
            textSize = 11f
            setTextColor(Color.parseColor("#52525b"))
            gravity = Gravity.CENTER
            setPadding(0, dp(28), 0, dp(12))
        }
        container.addView(footer)

        root.addView(container)
        setContentView(root)

        updateHeroCard()
    }

    override fun onResume() {
        super.onResume()
        updateHeroCard()
    }

    @Suppress("OVERRIDE_DEPRECATION")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != RESULT_OK) return
        val uri = data?.data ?: return
        val userDict = app.getbongo.ime.model.UserDictionaryManager(this)
        when (requestCode) {
            REQ_IMPORT_SHORTCUTS -> {
                try {
                    val content = contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: return
                    val count = userDict.importFromJson(content)
                    refreshShortcutsCallback?.invoke()
                    android.widget.Toast.makeText(this, getString(R.string.toast_imported_fmt, count), android.widget.Toast.LENGTH_SHORT).show()
                } catch (e: Exception) {
                    android.widget.Toast.makeText(this, getString(R.string.toast_import_failed), android.widget.Toast.LENGTH_SHORT).show()
                }
            }
            REQ_EXPORT_SHORTCUTS -> {
                try {
                    val json = userDict.exportToJson()
                    contentResolver.openOutputStream(uri)?.bufferedWriter(Charsets.UTF_8)?.use { it.write(json) }
                    android.widget.Toast.makeText(this, getString(R.string.toast_exported), android.widget.Toast.LENGTH_SHORT).show()
                } catch (e: Exception) {
                    android.widget.Toast.makeText(this, getString(R.string.toast_export_failed), android.widget.Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private fun isBongoEnabled(): Boolean {
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager ?: return false
        return imm.enabledInputMethodList.any { it.packageName == packageName }
    }

    private fun isBongoSelected(): Boolean {
        val currentIme = Settings.Secure.getString(contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)
        return currentIme?.contains(packageName) == true
    }

    private fun updateHeroCard() {
        heroCardContainer.removeAllViews()

        val isEnabled = isBongoEnabled()
        val isSelected = isBongoSelected()

        val heroCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                cornerRadius = dp(16).toFloat()
                if (isSelected) {
                    setColor(Color.parseColor("#131a15")) // Deep subtle emerald
                    setStroke(dp(1), Color.parseColor("#059669"))
                } else {
                    setColor(Color.parseColor("#171720")) // Deep indigo/neutral
                    setStroke(dp(1), Color.parseColor("#4f46e5"))
                }
            }
            setPadding(dp(18), dp(18), dp(18), dp(18))
        }

        if (isSelected) {
            // State: Ready to type
            val statusHeader = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            val checkmark = TextView(this).apply {
                text = "✓"
                textSize = 16f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(Color.parseColor("#34d399"))
                setPadding(0, 0, dp(8), 0)
            }
            val statusLabel = TextView(this).apply {
                text = getString(R.string.hero_ready_title)
                textSize = 15f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(Color.parseColor("#34d399"))
            }
            statusHeader.addView(checkmark)
            statusHeader.addView(statusLabel)
            heroCard.addView(statusHeader)

            val testField = EditText(this).apply {
                hint = getString(R.string.hero_test_hint)
                setHintTextColor(Color.parseColor("#71717a"))
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                background = GradientDrawable().apply {
                    cornerRadius = dp(10).toFloat()
                    setColor(Color.parseColor("#1c1c24"))
                    setStroke(dp(1), Color.parseColor("#2a2b36"))
                }
                setPadding(dp(14), dp(12), dp(14), dp(12))
                val lp = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    setMargins(0, dp(12), 0, 0)
                }
                layoutParams = lp
            }
            heroCard.addView(testField)

        } else if (!isEnabled) {
            // State 1: Enable in Settings
            val title = TextView(this).apply {
                text = getString(R.string.hero_enable_title)
                textSize = 15f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(Color.WHITE)
            }
            val desc = TextView(this).apply {
                text = getString(R.string.hero_enable_desc)
                textSize = 12f
                setTextColor(Color.parseColor("#a1a1aa"))
                setPadding(0, dp(4), 0, dp(12))
            }
            val btn = Button(this).apply {
                text = getString(R.string.hero_enable_btn)
                textSize = 13f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(Color.WHITE)
                background = GradientDrawable().apply {
                    cornerRadius = dp(10).toFloat()
                    setColor(Color.parseColor("#4f46e5"))
                }
                setPadding(dp(16), dp(10), dp(16), dp(10))
                setOnClickListener {
                    startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
                }
            }
            heroCard.addView(title)
            heroCard.addView(desc)
            heroCard.addView(btn)

        } else {
            // State 2: Select as default
            val title = TextView(this).apply {
                text = getString(R.string.hero_select_title)
                textSize = 15f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(Color.WHITE)
            }
            val desc = TextView(this).apply {
                text = getString(R.string.hero_select_desc)
                textSize = 12f
                setTextColor(Color.parseColor("#a1a1aa"))
                setPadding(0, dp(2), 0, dp(12))
            }
            val btn = Button(this).apply {
                text = getString(R.string.hero_select_btn)
                textSize = 13f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(Color.WHITE)
                background = GradientDrawable().apply {
                    cornerRadius = dp(10).toFloat()
                    setColor(Color.parseColor("#4f46e5"))
                }
                setPadding(dp(16), dp(10), dp(16), dp(10))
                setOnClickListener {
                    val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
                    imm?.showInputMethodPicker()
                }
            }
            heroCard.addView(title)
            heroCard.addView(desc)
            heroCard.addView(btn)
        }

        heroCardContainer.addView(heroCard)
    }

    private fun createSectionHeader(title: String): TextView = TextView(this).apply {
        text = title
        textSize = 11f
        typeface = Typeface.DEFAULT_BOLD
        setTextColor(Color.parseColor("#6366f1")) // Indigo accent header
        setPadding(dp(4), 0, 0, dp(8))
    }

    private fun createGroupCard(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = GradientDrawable().apply {
            cornerRadius = dp(16).toFloat()
            setColor(Color.parseColor("#141417")) // Sleek card surface
            setStroke(dp(1), Color.parseColor("#222228"))
        }
        setPadding(dp(16), dp(14), dp(16), dp(14))
    }

    private fun createSettingTitle(title: String, subtitle: String): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(0, dp(4), 0, dp(4))

        val tvTitle = TextView(context).apply {
            text = title
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#f4f4f5"))
        }
        val tvSub = TextView(context).apply {
            text = subtitle
            textSize = 11f
            setTextColor(Color.parseColor("#71717a"))
        }
        addView(tvTitle)
        addView(tvSub)
    }

    private fun createSwitchRow(
        title: String,
        subtitle: String,
        initialChecked: Boolean,
        onChecked: (Boolean) -> Unit
    ): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(0, dp(6), 0, dp(6))

        val textCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val tvTitle = TextView(context).apply {
            text = title
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#f4f4f5"))
        }
        val tvSub = TextView(context).apply {
            text = subtitle
            textSize = 11f
            setTextColor(Color.parseColor("#71717a"))
        }
        textCol.addView(tvTitle)
        textCol.addView(tvSub)

        val sw = SwitchCompat(context).apply {
            isChecked = initialChecked
            setOnCheckedChangeListener { _, checked -> onChecked(checked) }
        }

        addView(textCol)
        addView(sw)
    }

    private fun createPillBackground(isSelected: Boolean): GradientDrawable = GradientDrawable().apply {
        cornerRadius = dp(10).toFloat()
        if (isSelected) {
            setColor(Color.parseColor("#4f46e5"))
            setStroke(dp(1), Color.parseColor("#6366f1"))
        } else {
            setColor(Color.parseColor("#1f1f26"))
            setStroke(dp(1), Color.parseColor("#2d2d38"))
        }
    }

    private fun createDivider(): View = View(this).apply {
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            dp(1)
        ).apply {
            setMargins(0, dp(8), 0, dp(8))
        }
        setBackgroundColor(Color.parseColor("#1f1f26"))
    }

    private fun createSpacer(heightPx: Int): View = View(this).apply {
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            heightPx
        )
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()
}
