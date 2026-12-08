package app.getbongo.ime.engine

import android.content.Context
import java.io.BufferedReader
import java.io.InputStream
import java.io.InputStreamReader
import java.util.zip.GZIPInputStream

/**
 * Offline English frequency lexicon, prefix completion, Banglish code-switching lookup,
 * next-word bigrams, and 1-edit / transposed-letter fuzzy candidate engine.
 *
 * Strictly produces tappable candidates in the suggestion strip — never auto-replaces on Space.
 */
object EnglishLexicon {

    // Frequency-ordered everyday English & tech/Banglish words (index 0 = highest frequency)
    private val WORDS: List<String> = listOf(
        "the", "be", "to", "of", "and", "a", "in", "that", "have", "I",
        "it", "for", "not", "on", "with", "he", "as", "you", "do", "at",
        "this", "but", "his", "by", "from", "they", "we", "say", "her", "she",
        "or", "an", "will", "my", "one", "all", "would", "there", "their", "what",
        "so", "up", "out", "if", "about", "who", "get", "which", "go", "me",
        "when", "make", "can", "like", "time", "no", "just", "him", "know", "take",
        "people", "into", "year", "your", "good", "some", "could", "them", "see", "other",
        "than", "then", "now", "look", "only", "come", "its", "over", "think", "also",
        "back", "after", "use", "two", "how", "our", "work", "first", "well", "way",
        "even", "new", "want", "because", "any", "these", "give", "day", "most", "us",
        "is", "are", "was", "were", "been", "has", "had", "did", "does", "am",
        "hello", "hi", "hey", "thanks", "thank", "please", "sorry", "okay", "ok", "yes",
        "yeah", "sure", "fine", "great", "awesome", "nice", "cool", "welcome", "bye", "later",
        "morning", "afternoon", "evening", "night", "today", "tomorrow", "yesterday", "weekend",
        "meeting", "call", "message", "email", "mail", "send", "sent", "reply", "check", "update",
        "office", "home", "school", "college", "university", "class", "exam", "result", "project",
        "deadline", "report", "file", "folder", "document", "link", "page", "site", "website",
        "app", "software", "keyboard", "phone", "mobile", "laptop", "computer", "internet", "wifi",
        "network", "server", "code", "build", "release", "version", "install", "download", "upload",
        "account", "login", "password", "profile", "settings", "privacy", "security", "search",
        "friend", "brother", "sister", "family", "mother", "father", "team", "group", "member",
        "manager", "client", "customer", "company", "business", "market", "price", "money", "payment",
        "order", "delivery", "address", "location", "dhaka", "bangladesh", "bangla", "english",
        "happy", "birthday", "congratulations", "love", "miss", "help", "need", "support", "problem",
        "issue", "fix", "fixed", "done", "ready", "start", "started", "finish", "finished", "wait",
        "waiting", "working", "busy", "free", "soon", "right", "wrong", "true", "false", "maybe",
        "actually", "probably", "definitely", "really", "very", "much", "many", "more", "less",
        "always", "never", "sometimes", "often", "already", "still", "yet", "again", "before",
        "during", "while", "since", "until", "between", "through", "without", "within", "around",
        "everything", "something", "nothing", "anything", "everyone", "someone", "anyone", "nobody",
        "please", "kindly", "confirm", "schedule", "meeting", "available", "discuss", "question",
        "answer", "details", "information", "share", "shared", "photo", "video", "audio", "voice",
        "clipboard", "emoji", "theme", "custom", "feature", "design", "review", "test", "testing",
        "don't", "can't", "won't", "didn't", "doesn't", "isn't", "aren't", "wasn't", "i'm", "it's",
        "you're", "we're", "they're", "that's", "there's", "here's", "what's", "let's", "haven't",
        "number", "date", "week", "month", "hour", "minute", "second", "place", "city", "country",
        "travel", "bus", "train", "flight", "ticket", "hotel", "food", "water", "coffee", "tea",
        "lunch", "dinner", "breakfast", "hospital", "doctor", "medicine", "health", "safe", "care",
        "change", "create", "delete", "edit", "save", "open", "close", "copy", "paste", "select",
        "system", "android", "windows", "macos", "linux", "github", "google", "chat", "post",
        "comment", "like", "subscribe", "channel", "notifications", "status", "story", "screen"
    )

    private data class IndexState(
        val words: List<String>,
        val wordSet: Set<String>,
        val rankMap: Map<String, Int>,
        val prefixBuckets: Map<String, List<String>>
    )

    private fun buildIndex(wordList: List<String>): IndexState {
        val set = HashSet<String>(wordList.size * 2)
        val ranks = HashMap<String, Int>(wordList.size * 2)
        val buckets = HashMap<String, MutableList<String>>(1024)
        wordList.forEachIndexed { idx, word ->
            val lower = word.lowercase()
            set.add(lower)
            ranks.putIfAbsent(lower, idx)
            if (lower.isNotEmpty()) {
                val p1 = lower.substring(0, 1)
                buckets.getOrPut(p1) { ArrayList() }.add(word)
                if (lower.length >= 2) {
                    val p2 = lower.substring(0, 2)
                    buckets.getOrPut(p2) { ArrayList() }.add(word)
                }
            }
        }
        return IndexState(wordList, set, ranks, buckets)
    }

    @Volatile
    private var indexState: IndexState = buildIndex(WORDS)

    @Volatile
    private var assetLoaded = false

    /** Pre-warms compressed ~15k-word offline English lexicon from app assets off the UI thread. */
    fun warmUp(context: Context? = null) {
        if (context == null || assetLoaded) return
        try {
            context.assets.open("en_lexicon.txt.gz").use { raw ->
                GZIPInputStream(raw).use { gz ->
                    loadLexiconStream(gz)
                }
            }
            assetLoaded = true
        } catch (_: Exception) {
            // Keep built-in CORE WORDS fallback
        }
    }

    /** Loads newline-separated frequency-ordered English words into prefix buckets. */
    internal fun loadLexiconStream(input: InputStream) {
        val loaded = ArrayList<String>(16000)
        val seen = HashSet<String>(16000)
        BufferedReader(InputStreamReader(input, Charsets.UTF_8)).use { reader ->
            while (true) {
                val w = reader.readLine()?.trim() ?: break
                if (w.isEmpty()) continue
                if (seen.add(w.lowercase())) {
                    loaded.add(w)
                }
            }
        }
        for (core in WORDS) {
            if (seen.add(core.lowercase())) {
                loaded.add(core)
            }
        }
        if (loaded.isNotEmpty()) {
            indexState = buildIndex(loaded)
        }
    }

    // Common English next-word bigrams
    private val BIGRAMS: Map<String, List<String>> = mapOf(
        "i" to listOf("am", "have", "will", "think", "need", "want"),
        "how" to listOf("are", "is", "to", "much", "about"),
        "are" to listOf("you", "we", "they", "available", "free"),
        "thank" to listOf("you", "you!", "god", "you so much"),
        "thanks" to listOf("a lot", "for", "brother", "everyone"),
        "good" to listOf("morning", "night", "evening", "luck", "idea"),
        "see" to listOf("you", "ya", "later", "soon"),
        "let" to listOf("me", "us", "you", "it"),
        "please" to listOf("check", "send", "share", "confirm", "wait"),
        "on" to listOf("the", "my", "time", "this"),
        "in" to listOf("the", "a", "my", "dhaka", "english"),
        "have" to listOf("a", "you", "to", "been", "good"),
        "don't" to listOf("know", "worry", "think", "forget"),
        "happy" to listOf("birthday", "new", "to", "anniversary"),
        "call" to listOf("me", "you", "later", "now"),
        "send" to listOf("me", "it", "the", "this"),
        "what" to listOf("is", "are", "do", "about", "time"),
        "where" to listOf("are", "is", "do", "we"),
        "when" to listOf("will", "are", "is", "can")
    )

    // Common Banglish / English loanwords frequently typed inside Bangla conversations
    private val BANGLISH_LOAN_ENGLISH: Set<String> = hashSetOf(
        "ok", "okay", "sorry", "thanks", "thank", "hello", "hi", "bye",
        "please", "meeting", "office", "call", "message", "email", "file",
        "link", "update", "project", "deadline", "test", "bug", "fix",
        "server", "app", "phone", "mobile", "network", "wifi", "good",
        "morning", "night", "welcome", "ready", "done", "busy", "free",
        "brother", "friend", "boss", "client", "team", "time", "today",
        "tomorrow", "check", "send", "reply", "share", "confirm", "schedule"
    )

    fun isKnownWord(word: String): Boolean = word.lowercase() in indexState.wordSet

    fun isCodeSwitchMatch(word: String): Boolean = word.lowercase() in BANGLISH_LOAN_ENGLISH ||
        (word.length >= 3 && word.lowercase() in indexState.wordSet)

    fun predictNextWords(word: String): List<String> {
        val clean = word.trim { it in " .,!?;:'\"()\t\n" }.lowercase()
        if (clean.isEmpty()) return emptyList()
        return BIGRAMS[clean] ?: emptyList()
    }

    /**
     * Returns up to [limit] offline English suggestions matching [rawPrefix]:
     * 1. Exact typed prefix (if capitalized/lowercase)
     * 2. Exact match & frequency-ranked prefix completions
     * 3. Light 1-edit / transposed-letter fuzzy matches when prefix length >= 3
     */
    fun getSuggestions(rawPrefix: String, limit: Int = 5): List<String> {
        val clean = rawPrefix.trim()
        if (clean.isEmpty()) return emptyList()
        val lower = clean.lowercase()
        val capitalizeFirst = clean[0].isUpperCase() && (clean.length == 1 || clean[1].isLowerCase())
        val allCaps = clean.length >= 2 && clean.all { !it.isLetter() || it.isUpperCase() }

        fun applyCase(word: String): String = when {
            word == "I" || word.startsWith("i'") -> if (word == "I") "I" else "I" + word.substring(1)
            allCaps -> word.uppercase()
            capitalizeFirst -> word.replaceFirstChar { it.uppercaseChar() }
            else -> word
        }

        val results = ArrayList<String>(limit)
        val seen = HashSet<String>(limit * 2)

        fun addCandidate(c: String) {
            if (results.size < limit && seen.add(c)) {
                results.add(c)
            }
        }

        // Always keep user's exact typed string first if they want to commit verbatim
        addCandidate(clean)

        // Exact dictionary match (normalized casing, e.g. "i" -> "I" or contraction "dont" -> "don't")
        if (lower == "i") addCandidate("I")
        val contractionFix = when (lower) {
            "dont" -> "don't"
            "cant" -> "can't"
            "wont" -> "won't"
            "didnt" -> "didn't"
            "doesnt" -> "doesn't"
            "isnt" -> "isn't"
            "im" -> "I'm"
            "its" -> "it's"
            "youre" -> "you're"
            "lets" -> "let's"
            "thats" -> "that's"
            else -> null
        }
        if (contractionFix != null) addCandidate(applyCase(contractionFix))

        val state = indexState

        // Frequency-ranked prefix completions using O(1) prefix bucket lookup
        val bucketKey = if (lower.length >= 2) lower.substring(0, 2) else lower.substring(0, 1)
        val candidatesPool = state.prefixBuckets[bucketKey] ?: state.words
        for (word in candidatesPool) {
            if (results.size >= limit) break
            val wLower = word.lowercase()
            if (wLower.startsWith(lower) && wLower != lower) {
                addCandidate(applyCase(word))
            }
        }

        // Light 1-edit / adjacent transposition fuzzy match when prefix has few hits
        if (results.size < limit && lower.length >= 3) {
            val firstBucket = state.prefixBuckets[lower.substring(0, 1)] ?: state.words
            val secondBucket = if (lower.length >= 2 && lower[1] != lower[0]) {
                state.prefixBuckets[lower.substring(1, 2)] ?: emptyList()
            } else {
                emptyList()
            }
            val fuzzy = (firstBucket.asSequence() + secondBucket.asSequence())
                .filter { kotlin.math.abs(it.length - lower.length) <= 1 }
                .filter { it.lowercase().firstOrNull() == lower.firstOrNull() || isAdjacentTranspose(it.lowercase(), lower) }
                .filter { editDistanceMax1(it.lowercase(), lower) }
                .sortedBy { state.rankMap[it.lowercase()] ?: Int.MAX_VALUE }
            for (match in fuzzy) {
                if (results.size >= limit) break
                addCandidate(applyCase(match))
            }
        }

        return results
    }

    private fun isAdjacentTranspose(a: String, b: String): Boolean {
        if (a.length != b.length || a.length < 2) return false
        var diff = -1
        for (i in a.indices) {
            if (a[i] != b[i]) {
                if (diff == -1) {
                    diff = i
                } else if (i == diff + 1 && a[diff] == b[i] && a[i] == b[diff]) {
                    return a.substring(i + 1) == b.substring(i + 1)
                } else {
                    return false
                }
            }
        }
        return false
    }

    private fun editDistanceMax1(a: String, b: String): Boolean {
        if (a == b) return true
        if (isAdjacentTranspose(a, b)) return true
        val la = a.length
        val lb = b.length
        if (kotlin.math.abs(la - lb) > 1) return false
        var i = 0
        var j = 0
        var edits = 0
        while (i < la && j < lb) {
            if (a[i] == b[j]) {
                i++
                j++
            } else {
                if (++edits > 1) return false
                when {
                    la > lb -> i++
                    lb > la -> j++
                    else -> {
                        i++
                        j++
                    }
                }
            }
        }
        if (i < la || j < lb) edits++
        return edits <= 1
    }
}
