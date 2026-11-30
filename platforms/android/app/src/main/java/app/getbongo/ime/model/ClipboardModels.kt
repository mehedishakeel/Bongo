package app.getbongo.ime.model

import org.json.JSONArray
import org.json.JSONObject

/**
 * Structured clipboard item supporting pinning, privacy tagging, and automatic expiration.
 */
data class ClipboardEntry(
    val id: String,
    val text: String,
    val timestampMs: Long,
    val isPinned: Boolean = false,
    val isSensitive: Boolean = false
)

/**
 * Pure, testable clipboard history operations (JSON serialization, pinning,
 * deduplication, search, and sensitive-item expiration).
 */
object ClipboardStoreLogic {
    const val MAX_ITEMS = 30
    const val SENSITIVE_TTL_MS = 60L * 60L * 1000L // 1 hour

    fun parseJson(raw: String, nowMs: Long = System.currentTimeMillis()): MutableList<ClipboardEntry> {
        val result = mutableListOf<ClipboardEntry>()
        if (raw.isBlank()) return result
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val item = arr.opt(i)
                when (item) {
                    is JSONObject -> {
                        val text = item.optString("text", "")
                        if (text.isNotEmpty()) {
                            result.add(
                                ClipboardEntry(
                                    id = item.optString("id", "${i}_${text.hashCode()}"),
                                    text = text,
                                    timestampMs = item.optLong("ts", nowMs),
                                    isPinned = item.optBoolean("pinned", false),
                                    isSensitive = item.optBoolean("sensitive", false)
                                )
                            )
                        }
                    }
                    is String -> {
                        // Migrate legacy plain-string clipboard items seamlessly
                        if (item.isNotEmpty()) {
                            result.add(
                                ClipboardEntry(
                                    id = "legacy_${i}_${item.hashCode()}",
                                    text = item,
                                    timestampMs = nowMs,
                                    isPinned = false,
                                    isSensitive = false
                                )
                            )
                        }
                    }
                }
            }
        } catch (_: Exception) {}
        return sortAndPrune(result, nowMs)
    }

    fun toJson(entries: List<ClipboardEntry>): String {
        val arr = JSONArray()
        for (entry in entries.take(MAX_ITEMS)) {
            val obj = JSONObject()
            obj.put("id", entry.id)
            obj.put("text", entry.text)
            obj.put("ts", entry.timestampMs)
            obj.put("pinned", entry.isPinned)
            obj.put("sensitive", entry.isSensitive)
            arr.put(obj)
        }
        return arr.toString()
    }

    fun addText(
        entries: List<ClipboardEntry>,
        text: String,
        nowMs: Long = System.currentTimeMillis(),
        isSensitive: Boolean = false
    ): MutableList<ClipboardEntry> {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return sortAndPrune(entries, nowMs)

        val existing = entries.firstOrNull { it.text == trimmed }
        val wasPinned = existing?.isPinned ?: false
        val id = existing?.id ?: "${nowMs}_${trimmed.hashCode()}"

        val next = entries.filterNot { it.text == trimmed }.toMutableList()
        next.add(
            0,
            ClipboardEntry(
                id = id,
                text = trimmed,
                timestampMs = nowMs,
                isPinned = wasPinned,
                isSensitive = isSensitive
            )
        )
        return sortAndPrune(next, nowMs)
    }

    fun togglePin(entries: List<ClipboardEntry>, id: String, nowMs: Long = System.currentTimeMillis()): MutableList<ClipboardEntry> {
        val updated = entries.map { entry ->
            if (entry.id == id) entry.copy(isPinned = !entry.isPinned) else entry
        }
        return sortAndPrune(updated, nowMs)
    }

    fun deleteById(entries: List<ClipboardEntry>, id: String): MutableList<ClipboardEntry> =
        entries.filterNot { it.id == id }.toMutableList()

    fun clearUnpinned(entries: List<ClipboardEntry>): MutableList<ClipboardEntry> =
        entries.filter { it.isPinned }.toMutableList()

    fun search(entries: List<ClipboardEntry>, query: String): List<ClipboardEntry> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return entries
        return entries.filter { it.text.lowercase().contains(q) }
    }

    fun sortAndPrune(entries: List<ClipboardEntry>, nowMs: Long = System.currentTimeMillis()): MutableList<ClipboardEntry> {
        val valid = entries.filter { entry ->
            entry.isPinned || !entry.isSensitive || (nowMs - entry.timestampMs) < SENSITIVE_TTL_MS
        }
        val pinned = valid.filter { it.isPinned }.sortedByDescending { it.timestampMs }
        val unpinned = valid.filterNot { it.isPinned }.sortedByDescending { it.timestampMs }
        return (pinned + unpinned).take(MAX_ITEMS).toMutableList()
    }
}

/** Extracted smart entity (OTP, URL, Email, Phone) from a copied clipboard snippet. */
data class ClipboardEntity(
    val kind: String,
    val value: String,
    val badge: String
)

/**
 * Pure offline extractor for high-value tokens inside copied text (OTP codes, URLs,
 * email addresses, and phone numbers) matching Gboard smart clipboard chips.
 */
object ClipboardEntityExtractor {
    private val URL_REGEX = Regex("""https?://[^\s<>"']+""")
    private val EMAIL_REGEX = Regex("""[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}""")
    private val OTP_CONTEXT_REGEX = Regex("""(?i)(?:otp|code|pin|verify|verification|passcode|কোড|ওটিপি|পিন)[^\d]{0,20}(\d{4,8})\b|\b(\d{4,8})[^\d]{0,16}(?:is your|otp|code|pin|verify|কোড|ওটিপি)""")
    private val STANDALONE_OTP_REGEX = Regex("""^\s*(\d{4,8})\s*$""")
    private val PHONE_REGEX = Regex("""(?<!\d)(\+?\d[\d\s\-().]{6,15}\d)(?!\d)""")

    fun extract(text: String, maxCount: Int = 3): List<ClipboardEntity> {
        val trimmed = text.trim()
        if (trimmed.isEmpty() || trimmed.length > 1000) return emptyList()

        val found = mutableListOf<ClipboardEntity>()
        val seenValues = mutableSetOf<String>()

        fun addEntity(kind: String, value: String, icon: String) {
            val clean = value.trim()
            if (clean.isNotEmpty() && seenValues.add(clean) && found.size < maxCount) {
                val display = if (clean.length > 22) clean.take(22) + "…" else clean
                found.add(ClipboardEntity(kind = kind, value = clean, badge = "$icon $display"))
            }
        }

        // 1. OTP codes (highest priority)
        val standaloneOtp = STANDALONE_OTP_REGEX.matchEntire(trimmed)?.groupValues?.getOrNull(1)
        if (standaloneOtp != null) {
            addEntity("OTP", standaloneOtp, "🔑")
        } else {
            OTP_CONTEXT_REGEX.find(trimmed)?.let { m ->
                val code = m.groupValues[1].ifEmpty { m.groupValues[2] }
                if (code.isNotEmpty()) addEntity("OTP", code, "🔑")
            }
        }

        // 2. URLs
        for (match in URL_REGEX.findAll(trimmed)) {
            addEntity("URL", match.value.trimEnd('.', ',', ';', ')'), "🔗")
            if (found.size >= maxCount) return found
        }

        // 3. Emails
        for (match in EMAIL_REGEX.findAll(trimmed)) {
            addEntity("EMAIL", match.value, "✉️")
            if (found.size >= maxCount) return found
        }

        // 4. Phone numbers (must have 8-15 digits and not equal already-extracted OTP)
        for (match in PHONE_REGEX.findAll(trimmed)) {
            val raw = match.groupValues[1].trim()
            val digitsOnly = raw.filter { it.isDigit() }
            if (digitsOnly.length in 8..15 && !seenValues.contains(digitsOnly)) {
                addEntity("PHONE", raw, "📞")
            }
            if (found.size >= maxCount) break
        }

        return found
    }
}
