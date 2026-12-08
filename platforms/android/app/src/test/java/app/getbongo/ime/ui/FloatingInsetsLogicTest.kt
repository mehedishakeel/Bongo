package app.getbongo.ime.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class FloatingInsetsLogicTest {

    @Test
    fun floatingCardWidthCapsToNinetyPercentOfScreen() {
        assertEquals(316, FloatingInsetsLogic.computeFloatingCardWidth(desiredPx = 316, screenWidthPx = 400))
        assertEquals(270, FloatingInsetsLogic.computeFloatingCardWidth(desiredPx = 316, screenWidthPx = 300))
    }

    @Test
    fun floatingOffsetsClampWithinScreenBounds() {
        val (leftMin, bottomMin) = FloatingInsetsLogic.clampFloatingPosition(
            offsetX = -40,
            offsetY = -10,
            cardWidthPx = 300,
            screenWidthPx = 400,
            minMarginPx = 6,
            maxBottomPx = 260
        )
        assertEquals(6, leftMin)
        assertEquals(6, bottomMin)

        val (leftMax, bottomMax) = FloatingInsetsLogic.clampFloatingPosition(
            offsetX = 500,
            offsetY = 900,
            cardWidthPx = 300,
            screenWidthPx = 400,
            minMarginPx = 6,
            maxBottomPx = 260
        )
        assertEquals(94, leftMax)
        assertEquals(260, bottomMax)
    }

    @Test
    fun dockedTopInsetNeverGoesNegative() {
        assertEquals(1800, FloatingInsetsLogic.computeDockedTopInset(windowHeight = 2400, rootHeight = 600))
        assertEquals(0, FloatingInsetsLogic.computeDockedTopInset(windowHeight = 500, rootHeight = 600))
    }
}
