package app.getbongo.ime.model

/**
 * Pure Kotlin helpers for word-boundary detection (tap-to-reedit / swipe-delete)
 * and bounded undo/redo history management.
 */
object WordBoundaryLogic {

    const val WORD_SEPARATORS = " \n\t।.,!?;:\"()[]{}"
    const val SWIPE_DELIMITERS = " \n\t।.,!?;:"

    data class WordSpan(
        val beforeLen: Int,
        val afterLen: Int,
        val token: String
    )

    data class UndoEntry(
        val text: String,
        val isDelete: Boolean
    )

    class UndoRedoBuffer(private val maxEntries: Int = 25) {
        private val undoStack = ArrayDeque<UndoEntry>()
        private val redoStack = ArrayDeque<UndoEntry>()

        val canUndo: Boolean get() = undoStack.isNotEmpty()
        val canRedo: Boolean get() = redoStack.isNotEmpty()

        fun push(text: String, isDelete: Boolean) {
            if (text.isEmpty()) return
            undoStack.addLast(UndoEntry(text, isDelete))
            while (undoStack.size > maxEntries) undoStack.removeFirst()
            redoStack.clear()
        }

        fun popForUndo(): UndoEntry? = undoStack.removeLastOrNull()

        fun pushToRedo(entry: UndoEntry) {
            redoStack.addLast(entry)
        }

        fun popForRedo(): UndoEntry? = redoStack.removeLastOrNull()

        fun pushToUndoWithoutClearingRedo(entry: UndoEntry) {
            undoStack.addLast(entry)
        }

        fun clear() {
            undoStack.clear()
            redoStack.clear()
        }
    }

    /** Finds the contiguous word span immediately spanning across the cursor position. */
    fun extractWordSpanAroundCursor(before: String, after: String): WordSpan {
        val leftToken = before.takeLastWhile { it !in WORD_SEPARATORS }
        val rightToken = after.takeWhile { it !in WORD_SEPARATORS }
        return WordSpan(
            beforeLen = leftToken.length,
            afterLen = rightToken.length,
            token = leftToken + rightToken
        )
    }

    /** Computes how many trailing characters before the cursor belong to the last [wordCount] words. */
    fun countSwipeDeleteLength(textBeforeCursor: String, wordCount: Int): Int {
        if (textBeforeCursor.isEmpty() || wordCount <= 0) return 0
        var i = textBeforeCursor.length
        var remaining = wordCount
        while (i > 0 && remaining > 0) {
            while (i > 0 && textBeforeCursor[i - 1] in SWIPE_DELIMITERS) i--
            if (i <= 0) break
            while (i > 0 && textBeforeCursor[i - 1] !in SWIPE_DELIMITERS) i--
            remaining--
        }
        return textBeforeCursor.length - i
    }
}
