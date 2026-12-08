package app.getbongo.ime.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KeyboardLayoutSpecsTest {

    @Test
    fun bottomRowAdaptsToUriEmailAndLanguage() {
        assertEquals(
            listOf("?123", "EMOJI", ",", "SPACE", "।", "ACTION"),
            KeyboardLayoutSpecs.letterBottomRow(isUriInput = false, isEmailInput = false, isBangla = true)
        )
        assertEquals(
            listOf("?123", "EMOJI", "/", "SPACE", ".", "ACTION"),
            KeyboardLayoutSpecs.letterBottomRow(isUriInput = true, isEmailInput = false, isBangla = false)
        )
        assertEquals(
            listOf("?123", "EMOJI", "@", "SPACE", ".", "ACTION"),
            KeyboardLayoutSpecs.letterBottomRow(isUriInput = false, isEmailInput = true, isBangla = false)
        )
    }

    @Test
    fun numberRowAndSymbolsRespectBanglaDigitsPreference() {
        assertEquals("১", KeyboardLayoutSpecs.numberRow(bengaliDigits = true, isBangla = true).first())
        assertEquals("1", KeyboardLayoutSpecs.numberRow(bengaliDigits = true, isBangla = false).first())

        val bnSymbols = KeyboardLayoutSpecs.symbolRows(isBangla = true)
        assertEquals("১", bnSymbols[0][0])
        assertTrue(bnSymbols[1].contains("৳"))
        assertEquals("।", bnSymbols[3][4])

        val enShifted = KeyboardLayoutSpecs.shiftedSymbolRows(isBangla = false)
        assertTrue(enShifted[0].contains("π"))
        assertEquals(".", enShifted[3][4])
    }

    @Test
    fun numpadAndDevLayoutsContainExpectedControls() {
        val phonePad = KeyboardLayoutSpecs.numpadRows(isPhoneNumpad = true, bengaliDigits = true, isBangla = true)
        assertEquals("1", phonePad[0][1])
        assertEquals("*", phonePad[3][1])

        val calcPad = KeyboardLayoutSpecs.numpadRows(isPhoneNumpad = false, bengaliDigits = true, isBangla = true)
        assertEquals("১", calcPad[0][1])
        assertEquals("SPACE", calcPad[1][4])

        val dev = KeyboardLayoutSpecs.devRows()
        assertEquals(4, dev.size)
        assertTrue(dev[1].contains("=>"))
        assertFalse(dev[2].isEmpty())
    }
}
