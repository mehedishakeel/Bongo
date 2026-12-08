package app.getbongo.ime.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WordBoundaryLogicTest {

    @Test
    fun extractWordSpanFindsWholeTokenAcrossCursor() {
        val span = WordBoundaryLogic.extractWordSpanAroundCursor("আমি বাংলা", "দেশ ভালোবাসি")
        assertEquals("বাংলাদেশ", span.token)
        assertEquals(5, span.beforeLen)
        assertEquals(3, span.afterLen)

        val punctStop = WordBoundaryLogic.extractWordSpanAroundCursor("হ্যালো। তুমি", " কেমন")
        assertEquals("তুমি", punctStop.token)
        assertEquals(4, punctStop.beforeLen)
        assertEquals(0, punctStop.afterLen)
    }

    @Test
    fun countSwipeDeleteLengthHandlesMultiWordAndDari() {
        assertEquals(0, WordBoundaryLogic.countSwipeDeleteLength("", 1))
        assertEquals(0, WordBoundaryLogic.countSwipeDeleteLength("abc", 0))
        assertEquals(6, WordBoundaryLogic.countSwipeDeleteLength("আমি বাংলা।", 1))
        assertEquals(10, WordBoundaryLogic.countSwipeDeleteLength("আমি বাংলা ", 2))
    }

    @Test
    fun undoRedoBufferRespectsCapacityAndClearsRedoOnNewPush() {
        val buf = WordBoundaryLogic.UndoRedoBuffer(maxEntries = 3)
        assertFalse(buf.canUndo)
        assertFalse(buf.canRedo)

        buf.push("one", isDelete = false)
        buf.push("two", isDelete = false)
        buf.push("three", isDelete = false)
        buf.push("four", isDelete = false)

        assertTrue(buf.canUndo)
        val last = buf.popForUndo()
        assertEquals(WordBoundaryLogic.UndoEntry("four", isDelete = false), last)
        buf.pushToRedo(last!!)
        assertTrue(buf.canRedo)

        // New edit clears redo branch
        buf.push("five", isDelete = false)
        assertFalse(buf.canRedo)

        // Only 3 retained items (one was evicted)
        assertEquals("five", buf.popForUndo()?.text)
        assertEquals("three", buf.popForUndo()?.text)
        assertEquals("two", buf.popForUndo()?.text)
        assertNull(buf.popForUndo())
    }
}
