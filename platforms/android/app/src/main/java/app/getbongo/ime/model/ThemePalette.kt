package app.getbongo.ime.model

import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.os.Build
import androidx.core.content.ContextCompat

/**
 * Color palette configurations for Bongo IME themes, including System Auto (Day/Night)
 * and Material You wallpaper-adaptive Dynamic Colors on Android 12+.
 */
data class ThemePalette(
    val name: String,
    val surfaceColor: Int,
    val keyNormalColor: Int,
    val keySpecialColor: Int,
    val keyReturnColor: Int,
    val keyPressedColor: Int,
    val keyTextColor: Int,
    val keySpecialTextColor: Int,
    val keyHintColor: Int,
    val keyBorderColor: Int,
    val stripPrimaryBg: Int,
    val stripPrimaryText: Int,
    val stripPrimaryBorder: Int,
    val stripSecondaryBg: Int,
    val stripSecondaryText: Int,
    val dividerColor: Int
) {
    companion object {
        fun getPalette(themeName: String, context: Context? = null): ThemePalette {
            val isNight = context?.let {
                (it.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
            } ?: true

            when (themeName.lowercase()) {
                "auto" -> return getPalette(if (isNight) "midnight" else "light", context)
                "dynamic" -> {
                    if (context != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        return createMaterialYouPalette(context, isNight)
                    }
                    return getPalette(if (isNight) "midnight" else "light", context)
                }
            }

            return when (themeName.lowercase()) {
            "oled" -> ThemePalette(
                name = "oled",
                surfaceColor = Color.parseColor("#000000"),
                keyNormalColor = Color.parseColor("#121214"),
                keySpecialColor = Color.parseColor("#08080a"),
                keyReturnColor = Color.parseColor("#6366f1"),
                keyPressedColor = Color.parseColor("#27272a"),
                keyTextColor = Color.WHITE,
                keySpecialTextColor = Color.parseColor("#e4e4e7"),
                keyHintColor = Color.parseColor("#52525b"),
                keyBorderColor = Color.parseColor("#1e1e24"),
                stripPrimaryBg = Color.parseColor("#1e1b4b"),
                stripPrimaryText = Color.WHITE,
                stripPrimaryBorder = Color.parseColor("#6366f1"),
                stripSecondaryBg = Color.parseColor("#121214"),
                stripSecondaryText = Color.parseColor("#d4d4d8"),
                dividerColor = Color.parseColor("#1c1c20")
            )
            "light" -> ThemePalette(
                name = "light",
                surfaceColor = Color.parseColor("#f4f4f5"),
                keyNormalColor = Color.parseColor("#ffffff"),
                keySpecialColor = Color.parseColor("#e4e4e7"),
                keyReturnColor = Color.parseColor("#4f46e5"),
                keyPressedColor = Color.parseColor("#d4d4d8"),
                keyTextColor = Color.parseColor("#18181b"),
                keySpecialTextColor = Color.parseColor("#27272a"),
                keyHintColor = Color.parseColor("#a1a1aa"),
                keyBorderColor = Color.parseColor("#d4d4d8"),
                stripPrimaryBg = Color.parseColor("#e0e7ff"),
                stripPrimaryText = Color.parseColor("#312e81"),
                stripPrimaryBorder = Color.parseColor("#818cf8"),
                stripSecondaryBg = Color.parseColor("#ffffff"),
                stripSecondaryText = Color.parseColor("#3f3f46"),
                dividerColor = Color.parseColor("#e4e4e7")
            )
            "emerald" -> ThemePalette(
                name = "emerald",
                surfaceColor = Color.parseColor("#0c131f"),
                keyNormalColor = Color.parseColor("#182234"),
                keySpecialColor = Color.parseColor("#0f172a"),
                keyReturnColor = Color.parseColor("#059669"),
                keyPressedColor = Color.parseColor("#334155"),
                keyTextColor = Color.WHITE,
                keySpecialTextColor = Color.parseColor("#e2e8f0"),
                keyHintColor = Color.parseColor("#64748b"),
                keyBorderColor = Color.parseColor("#1e293b"),
                stripPrimaryBg = Color.parseColor("#064e3b"),
                stripPrimaryText = Color.parseColor("#a7f3d0"),
                stripPrimaryBorder = Color.parseColor("#10b981"),
                stripSecondaryBg = Color.parseColor("#1e293b"),
                stripSecondaryText = Color.parseColor("#cbd5e1"),
                dividerColor = Color.parseColor("#1e293b")
            )
            "crimson" -> ThemePalette(
                name = "crimson",
                surfaceColor = Color.parseColor("#1a0f12"),
                keyNormalColor = Color.parseColor("#2b191e"),
                keySpecialColor = Color.parseColor("#1f1216"),
                keyReturnColor = Color.parseColor("#e11d48"),
                keyPressedColor = Color.parseColor("#4c2832"),
                keyTextColor = Color.WHITE,
                keySpecialTextColor = Color.parseColor("#ffe4e6"),
                keyHintColor = Color.parseColor("#9f1239"),
                keyBorderColor = Color.parseColor("#3f1d26"),
                stripPrimaryBg = Color.parseColor("#881337"),
                stripPrimaryText = Color.parseColor("#fecdd3"),
                stripPrimaryBorder = Color.parseColor("#f43f5e"),
                stripSecondaryBg = Color.parseColor("#2b191e"),
                stripSecondaryText = Color.parseColor("#fda4af"),
                dividerColor = Color.parseColor("#2b191e")
            )
            "nord" -> ThemePalette(
                name = "nord",
                surfaceColor = Color.parseColor("#242933"),
                keyNormalColor = Color.parseColor("#2e3440"),
                keySpecialColor = Color.parseColor("#242933"),
                keyReturnColor = Color.parseColor("#88c0d0"),
                keyPressedColor = Color.parseColor("#434c5e"),
                keyTextColor = Color.parseColor("#eceff4"),
                keySpecialTextColor = Color.parseColor("#e5e9f0"),
                keyHintColor = Color.parseColor("#4c566a"),
                keyBorderColor = Color.parseColor("#3b4252"),
                stripPrimaryBg = Color.parseColor("#3b4252"),
                stripPrimaryText = Color.parseColor("#88c0d0"),
                stripPrimaryBorder = Color.parseColor("#81a1c1"),
                stripSecondaryBg = Color.parseColor("#2e3440"),
                stripSecondaryText = Color.parseColor("#d8dee9"),
                dividerColor = Color.parseColor("#2e3440")
            )
            else -> ThemePalette( // "midnight" (default, replicates classic Ridmik dark theme)
                name = "midnight",
                surfaceColor = Color.parseColor("#18191b"),
                keyNormalColor = Color.parseColor("#3c3d40"),
                keySpecialColor = Color.parseColor("#222325"),
                keyReturnColor = Color.parseColor("#222325"),
                keyPressedColor = Color.parseColor("#595a5f"),
                keyTextColor = Color.WHITE,
                keySpecialTextColor = Color.WHITE,
                keyHintColor = Color.parseColor("#8c8d93"),
                keyBorderColor = Color.parseColor("#252629"),
                stripPrimaryBg = Color.parseColor("#292a2d"),
                stripPrimaryText = Color.WHITE,
                stripPrimaryBorder = Color.parseColor("#6366f1"),
                stripSecondaryBg = Color.parseColor("#1c1d20"),
                stripSecondaryText = Color.parseColor("#d4d4d8"),
                dividerColor = Color.parseColor("#202123")
            )
        }
        }

        private fun createMaterialYouPalette(context: Context, isNight: Boolean): ThemePalette {
            fun sys(resId: Int, fallbackHex: String): Int = try {
                ContextCompat.getColor(context, resId)
            } catch (_: Exception) {
                Color.parseColor(fallbackHex)
            }

            return if (isNight) {
                ThemePalette(
                    name = "dynamic",
                    surfaceColor = sys(android.R.color.system_neutral1_900, "#18191b"),
                    keyNormalColor = sys(android.R.color.system_neutral1_700, "#3c3d40"),
                    keySpecialColor = sys(android.R.color.system_neutral2_800, "#222325"),
                    keyReturnColor = sys(android.R.color.system_accent1_500, "#6366f1"),
                    keyPressedColor = sys(android.R.color.system_neutral1_600, "#595a5f"),
                    keyTextColor = sys(android.R.color.system_neutral1_50, "#ffffff"),
                    keySpecialTextColor = sys(android.R.color.system_neutral1_100, "#e4e4e7"),
                    keyHintColor = sys(android.R.color.system_neutral2_300, "#9ca3af"),
                    keyBorderColor = sys(android.R.color.system_neutral2_700, "#27272a"),
                    stripPrimaryBg = sys(android.R.color.system_accent1_700, "#312e81"),
                    stripPrimaryText = sys(android.R.color.system_neutral1_10, "#ffffff"),
                    stripPrimaryBorder = sys(android.R.color.system_accent1_300, "#a5b4fc"),
                    stripSecondaryBg = sys(android.R.color.system_neutral1_800, "#1c1d20"),
                    stripSecondaryText = sys(android.R.color.system_neutral1_200, "#d4d4d8"),
                    dividerColor = sys(android.R.color.system_neutral2_800, "#202123")
                )
            } else {
                ThemePalette(
                    name = "dynamic",
                    surfaceColor = sys(android.R.color.system_neutral1_100, "#f4f4f5"),
                    keyNormalColor = sys(android.R.color.system_neutral1_0, "#ffffff"),
                    keySpecialColor = sys(android.R.color.system_neutral2_200, "#e4e4e7"),
                    keyReturnColor = sys(android.R.color.system_accent1_600, "#4f46e5"),
                    keyPressedColor = sys(android.R.color.system_neutral2_300, "#d4d4d8"),
                    keyTextColor = sys(android.R.color.system_neutral1_900, "#18181b"),
                    keySpecialTextColor = sys(android.R.color.system_neutral1_800, "#27272a"),
                    keyHintColor = sys(android.R.color.system_neutral2_500, "#71717a"),
                    keyBorderColor = sys(android.R.color.system_neutral2_300, "#d4d4d8"),
                    stripPrimaryBg = sys(android.R.color.system_accent1_100, "#e0e7ff"),
                    stripPrimaryText = sys(android.R.color.system_accent1_900, "#312e81"),
                    stripPrimaryBorder = sys(android.R.color.system_accent1_500, "#6366f1"),
                    stripSecondaryBg = sys(android.R.color.system_neutral1_50, "#ffffff"),
                    stripSecondaryText = sys(android.R.color.system_neutral1_700, "#3f3f46"),
                    dividerColor = sys(android.R.color.system_neutral2_200, "#e4e4e7")
                )
            }
        }
    }
}
