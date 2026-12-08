package app.getbongo.ime.ui

/**
 * Pure Kotlin keyboard layout definitions, long-press hints, and quick choice bars.
 * Separated from Android View rendering for clarity and standalone unit testing.
 */
object KeyboardLayoutSpecs {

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

    val LETTER_ROW_1 = listOf("q", "w", "e", "r", "t", "y", "u", "i", "o", "p")
    val LETTER_ROW_2 = listOf("a", "s", "d", "f", "g", "h", "j", "k", "l")
    val LETTER_ROW_3 = listOf("SHIFT", "z", "x", "c", "v", "b", "n", "m", "BACKSPACE")

    fun numberRow(bengaliDigits: Boolean, isBangla: Boolean): List<String> =
        if (bengaliDigits && isBangla) {
            listOf("১", "২", "৩", "৪", "৫", "৬", "৭", "৮", "৯", "০")
        } else {
            listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0")
        }

    fun letterBottomRow(isUriInput: Boolean, isEmailInput: Boolean, isBangla: Boolean): List<String> {
        val commaOrContextKey = when {
            isUriInput -> "/"
            isEmailInput -> "@"
            else -> ","
        }
        return listOf("?123", "EMOJI", commaOrContextKey, "SPACE", if (isBangla) "।" else ".", "ACTION")
    }

    fun symbolRows(isBangla: Boolean): List<List<String>> = listOf(
        if (isBangla) listOf("১", "২", "৩", "৪", "৫", "৬", "৭", "৮", "৯", "০")
        else listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0"),
        listOf("@", "#", "৳", "%", "&", "*", "-", "+", "(", ")"),
        listOf("=\\<", "!", "\"", "'", ":", ";", "/", "?", "BACKSPACE"),
        listOf("ABC", "NUMPAD", ",", "SPACE", if (isBangla) "।" else ".", "ACTION")
    )

    fun shiftedSymbolRows(isBangla: Boolean): List<List<String>> = listOf(
        listOf("~", "`", "|", "৲", "√", "π", "÷", "×", "{", "}"),
        listOf("TAB", "£", "$", "%", "^", "°", "_", "=", "[", "]"),
        listOf("?123", "↕", "®", "©", "™", "\\", "<", ">", "BACKSPACE"),
        listOf("ABC", "NUMPAD", ",", "SPACE", if (isBangla) "।" else ".", "ACTION")
    )

    fun numpadRows(isPhoneNumpad: Boolean, bengaliDigits: Boolean, isBangla: Boolean): List<List<String>> {
        val useBn = !isPhoneNumpad && bengaliDigits && isBangla
        val d = if (useBn) arrayOf("০", "১", "২", "৩", "৪", "৫", "৬", "৭", "৮", "৯")
        else arrayOf("0", "1", "2", "3", "4", "5", "6", "7", "8", "9")
        return listOf(
            listOf("+", d[1], d[2], d[3], "BACKSPACE"),
            listOf("-", d[4], d[5], d[6], if (isPhoneNumpad) "(" else "SPACE"),
            listOf("*", d[7], d[8], d[9], if (isPhoneNumpad) ")" else "#"),
            listOf("ABC", if (isPhoneNumpad) "*" else ",", d[0], ".", "ACTION")
        )
    }

    fun devRows(): List<List<String>> = listOf(
        listOf("{", "}", "[", "]", "(", ")", "<", ">", "=", "!="),
        listOf("=>", "->", "&&", "||", "==", "===", "!", "&", "|", "^"),
        listOf("TAB", ";", ":", "`", "~", "$", "\\", "/", "BACKSPACE"),
        listOf("ABC", "\"", "'", "SPACE", "_", "ACTION")
    )
}
