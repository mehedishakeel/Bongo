package app.getbongo.ime.engine

import android.content.Context
import android.util.Log

/**
 * Unified Bongo Transliteration Engine for Android.
 * Connects directly to the Rust core (BongoNative) via JNI when available,
 * and falls back seamlessly to the pure-Kotlin AvroPhoneticEngine.
 */
class BongoEngine {
    private val TAG = "BongoEngine"

    private var nativePtr: Long = 0
    private val fallbackEngine = AvroPhoneticEngine()
    private val fixedEngine = FixedLayoutEngine()

    var currentLayout: Int = 0
        private set

    var buffer = ""
        private set
    var candidates = listOf<String>()
        private set
    var preedit = ""
        private set

    var customShortcuts: Map<String, String> = emptyMap()
        set(value) {
            field = value
            fallbackEngine.customShortcuts = value
        }

    var learnedSelections: MutableMap<String, String>
        get() = fallbackEngine.learnedSelections
        set(value) {
            fallbackEngine.learnedSelections = value
        }

    init {
        if (BongoNative.isLoaded) {
            try {
                nativePtr = BongoNative.engineNew()
                Log.i(TAG, "Native BongoEngine instantiated at 0x${nativePtr.toString(16)}")
            } catch (e: Exception) {
                Log.e(TAG, "Failed to instantiate native engine: ${e.message}")
                nativePtr = 0
            }
        }
    }

    fun warmUp(context: Context? = null) {
        fallbackEngine.warmUp(context)
        EnglishLexicon.warmUp(context)
    }

    fun getCandidatesForWord(roman: String): List<String> {
        return fallbackEngine.getCandidates(roman)
    }

    fun isFixedLayout(): Boolean =
        currentLayout == FixedLayoutEngine.LAYOUT_NATIONAL ||
        currentLayout == FixedLayoutEngine.LAYOUT_BORNO ||
        currentLayout == FixedLayoutEngine.LAYOUT_PROBHAT

    fun setLayout(layout: Int) {
        currentLayout = layout
        if (layout == FixedLayoutEngine.LAYOUT_NATIONAL ||
            layout == FixedLayoutEngine.LAYOUT_BORNO ||
            layout == FixedLayoutEngine.LAYOUT_PROBHAT
        ) {
            fixedEngine.setLayout(layout)
        }
        if (nativePtr != 0L) {
            try {
                BongoNative.setLayout(nativePtr, layout)
            } catch (e: Exception) {
                Log.w(TAG, "Error in native setLayout: ${e.message}")
            }
        }
        resetSession()
    }

    fun hasSession(): Boolean {
        if (nativePtr != 0L) {
            return BongoNative.engineHasSession(nativePtr)
        }
        if (isFixedLayout()) {
            return fixedEngine.hasSession()
        }
        return buffer.isNotEmpty()
    }

    fun feedChar(ch: Char, isShift: Boolean): Boolean {
        buffer += ch
        if (nativePtr != 0L) {
            try {
                val cp = ch.code
                val modifier = if (isShift || ch.isUpperCase()) 1.toByte() else 0.toByte()
                val suggPtr = BongoNative.engineFeedChar(nativePtr, cp, modifier, 0)
                if (suggPtr != 0L) {
                    updateNativeSuggestions(suggPtr)
                    BongoNative.suggestionFree(suggPtr)
                    return true
                }
            } catch (e: Exception) {
                Log.w(TAG, "Error in native feedChar: ${e.message}")
            }
        }

        if (isFixedLayout()) {
            val actualChar = if (ch in 'a'..'z' && (isShift || ch.isUpperCase())) ch.uppercaseChar() else ch
            val current = fixedEngine.feedChar(actualChar)
            preedit = current
            candidates = if (current.isNotEmpty()) listOf(current) else emptyList()
            return true
        }

        // Built-in Kotlin fallback (Avro Phonetic)
        candidates = fallbackEngine.getCandidates(buffer)
        preedit = candidates.firstOrNull() ?: buffer
        applyCustomShortcuts()
        return true
    }

    private fun applyCustomShortcuts() {
        val shortcut = customShortcuts[buffer.lowercase()]
        if (shortcut != null) {
            val list = mutableListOf(shortcut)
            for (c in candidates) {
                if (c != shortcut) list.add(c)
            }
            candidates = list
            preedit = shortcut
        }
    }

    private fun updateNativeSuggestions(suggPtr: Long) {
        val count = BongoNative.suggestionCount(suggPtr).toInt()
        val cands = mutableListOf<String>()
        for (i in 0 until count) {
            val cand = BongoNative.suggestionGetCandidate(suggPtr, i.toLong())
            if (!cand.isNullOrEmpty()) {
                cands.add(cand)
            }
        }
        candidates = cands
        preedit = BongoNative.suggestionGetPreview(suggPtr) ?: candidates.firstOrNull() ?: ""
        applyCustomShortcuts()
    }

    fun handleBackspace(): Boolean {
        if (nativePtr != 0L) {
            try {
                val suggPtr = BongoNative.engineBackspace(nativePtr, false)
                if (suggPtr != 0L) {
                    updateNativeSuggestions(suggPtr)
                    BongoNative.suggestionFree(suggPtr)
                    if (buffer.isNotEmpty()) buffer = buffer.dropLast(1)
                    return true
                } else {
                    resetSession()
                    return false
                }
            } catch (e: Exception) {
                Log.w(TAG, "Error in native backspace: ${e.message}")
            }
        }

        if (isFixedLayout()) {
            val hasRemaining = fixedEngine.handleBackspace()
            if (buffer.isNotEmpty()) buffer = buffer.dropLast(1)
            if (hasRemaining) {
                val current = fixedEngine.preedit()
                preedit = current
                candidates = if (current.isNotEmpty()) listOf(current) else emptyList()
                return true
            } else {
                resetSession()
                return false
            }
        }

        if (buffer.isNotEmpty()) {
            buffer = buffer.dropLast(1)
            if (buffer.isEmpty()) {
                resetSession()
                return false
            } else {
                candidates = fallbackEngine.getCandidates(buffer)
                preedit = candidates.firstOrNull() ?: buffer
                return true
            }
        }
        return false
    }

    fun commitCandidate(index: Int = 0): String {
        val committedText = if (nativePtr == 0L && isFixedLayout()) {
            fixedEngine.commitText()
        } else if (index in candidates.indices) {
            candidates[index]
        } else {
            preedit.ifEmpty { buffer }
        }

        if (nativePtr != 0L) {
            try {
                BongoNative.engineCommit(nativePtr, index.toLong())
            } catch (e: Exception) {
                Log.w(TAG, "Error in native commit: ${e.message}")
            }
        }

        fixedEngine.reset()
        buffer = ""
        candidates = emptyList()
        preedit = ""
        return committedText
    }

    fun resetSession() {
        if (nativePtr != 0L) {
            try {
                BongoNative.engineReset(nativePtr)
            } catch (e: Exception) {
                Log.w(TAG, "Error in native reset: ${e.message}")
            }
        }
        fixedEngine.reset()
        buffer = ""
        candidates = emptyList()
        preedit = ""
    }

    fun predictNextWords(word: String): List<String> {
        return fallbackEngine.predictNextWords(word)
    }

    fun learnSelection(typed: String, candidate: String) {
        val cleanTyped = typed.trim().lowercase()
        val cleanCandidate = candidate.trim()
        if (cleanTyped.isNotEmpty() && cleanCandidate.isNotEmpty()) {
            fallbackEngine.learnedSelections[cleanTyped] = cleanCandidate
        }
    }

    fun destroy() {
        if (nativePtr != 0L) {
            try {
                BongoNative.engineFree(nativePtr)
                nativePtr = 0
            } catch (e: Exception) {
                Log.w(TAG, "Error freeing native engine: ${e.message}")
            }
        }
    }
}
