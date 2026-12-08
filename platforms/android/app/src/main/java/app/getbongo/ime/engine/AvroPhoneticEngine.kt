package app.getbongo.ime.engine

import android.content.Context
import java.io.BufferedReader
import java.io.InputStream
import java.io.InputStreamReader
import java.util.zip.GZIPInputStream

/**
 * Pure Kotlin Avro phonetic engine.
 * Provides on-device zero-latency transliteration and dictionary lookups,
 * using compile-time rule tables and background-warmed compressed lexicons.
 */
class AvroPhoneticEngine {

    var customShortcuts: Map<String, String> = emptyMap()
    var learnedSelections: MutableMap<String, String> = mutableMapOf()

    @Volatile
    private var dictionary: Map<String, List<String>> = AvroPhoneticRules.CORE_DICTIONARY

    @Volatile
    private var expandedAutocorrect: Map<String, String> = emptyMap()

    @Volatile
    private var assetLexiconLoaded = false

    private val patternsByFirstChar: Map<Char, List<PatternRule>>
        get() = AvroPhoneticRules.PATTERNS_BY_FIRST_CHAR

    /** Pre-warms compile-time pattern tables and loads compressed offline Bangla lexicon off the UI thread. */
    fun warmUp(context: Context? = null) {
        patternsByFirstChar.size
        dictionary.size
        if (context != null && !assetLexiconLoaded) {
            try {
                context.assets.open("bn_lexicon.tsv.gz").use { raw ->
                    GZIPInputStream(raw).use { gz ->
                        loadLexiconStream(gz)
                    }
                }
                assetLexiconLoaded = true
            } catch (_: Exception) {
                // Fall back gracefully to CORE_DICTIONARY if asset unavailable
            }
        }
    }

    /** Loads additional phonetic dictionary entries and Avro autocorrect rules from a TSV stream. */
    internal fun loadLexiconStream(input: InputStream) {
        val merged = HashMap<String, MutableList<String>>(36000)
        for ((k, list) in AvroPhoneticRules.CORE_DICTIONARY) {
            merged[k] = ArrayList(list)
        }
        val acMap = HashMap<String, String>(6000)

        BufferedReader(InputStreamReader(input, Charsets.UTF_8)).use { reader ->
            while (true) {
                val line = reader.readLine() ?: break
                if (line.length < 4) continue
                val tab1 = line.indexOf('\t')
                if (tab1 <= 0) continue
                val tab2 = line.indexOf('\t', tab1 + 1)
                if (tab2 <= tab1 + 1) continue
                val kind = line.substring(0, tab1)
                val key = line.substring(tab1 + 1, tab2)
                val valStr = line.substring(tab2 + 1)
                if (kind == "D") {
                    val words = valStr.split('|')
                    val target = merged[key]
                    if (target == null) {
                        merged[key] = ArrayList(words)
                    } else {
                        for (w in words) {
                            if (w.isNotEmpty() && w !in target && target.size < 6) {
                                target.add(w)
                            }
                        }
                    }
                } else if (kind == "A") {
                    acMap[key] = valStr
                }
            }
        }
        dictionary = merged
        expandedAutocorrect = acMap
    }

    data class Condition(val type: String, val scope: String, val value: String? = null)
    data class Rule(val matches: List<Condition>, val replace: String)
    data class PatternRule(val find: String, val default: String, val rules: List<Rule>)

    private fun isVowel(c: Char): Boolean = c in "aeiouAEIOU"
    private fun isConsonant(c: Char): Boolean = !isVowel(c) && (c in 'a'..'z' || c in 'A'..'Z')
    private fun isPunctuation(c: Char): Boolean = !(c in 'a'..'z' || c in 'A'..'Z')
    private fun isDigit(c: Char): Boolean = c in '0'..'9'

    private fun matchCondition(cond: Condition, prefixChar: Char, suffixChar: Char): Boolean {
        val isPrefix = cond.type.startsWith("Prefix")
        val isPositive = cond.type == "PrefixIs" || cond.type == "SuffixIs"
        val ch = if (isPrefix) prefixChar else suffixChar

        val ok = when (cond.scope) {
            "Vowel" -> isVowel(ch)
            "Consonant" -> isConsonant(ch)
            "Punctuation" -> isPunctuation(ch)
            "Number" -> isDigit(ch)
            "Char" -> {
                val target = cond.value
                target != null && target.length == 1 && ch == target[0]
            }
            else -> false
        }
        return if (isPositive) ok else !ok
    }

    private fun getReplacement(pat: PatternRule, prefixChar: Char, suffixChar: Char): String {
        for (rule in pat.rules) {
            var allMatch = true
            for (cond in rule.matches) {
                if (!matchCondition(cond, prefixChar, suffixChar)) {
                    allMatch = false
                    break
                }
            }
            if (allMatch) {
                return rule.replace
            }
        }
        return pat.default
    }

    private val autocorrectLoanwords: Map<String, List<String>> = mapOf(
        "1st" to listOf("১ম"), "2nd" to listOf("২য়"), "3rd" to listOf("৩য়"), "4th" to listOf("৪র্থ"), "5th" to listOf("৫ম"),
        "6th" to listOf("৬ষ্ঠ"), "7th" to listOf("৭ম"), "8th" to listOf("৮ম"), "9th" to listOf("৯ম"), "10th" to listOf("১০ম"),
        "class" to listOf("ক্লাস"), "click" to listOf("ক্লিক"), "chittagong" to listOf("চট্টগ্রাম"), "cinema" to listOf("সিনেমা"),
        "chemistry" to listOf("কেমিস্ট্রি"), "school" to listOf("স্কুল"), "college" to listOf("কলেজ"), "university" to listOf("বিশ্ববিদ্যালয়"),
        "police" to listOf("পুলিশ"), "bank" to listOf("ব্যাংক"), "card" to listOf("কার্ড"), "doctor" to listOf("ডাক্তার"),
        "hospital" to listOf("হাসপাতাল"), "station" to listOf("স্টেশন"), "ticket" to listOf("টিকিট"), "bus" to listOf("বাস"),
        "train" to listOf("ট্রেন"), "phone" to listOf("ফোন"), "mobile" to listOf("মোবাইল"), "internet" to listOf("ইন্টারনেট"),
        "email" to listOf("ইমেইল"), "facebook" to listOf("ফেসবুক"), "google" to listOf("গুগল"), "youtube" to listOf("ইউটিউব"),
        "windows" to listOf("উইন্ডোজ"), "office" to listOf("অফিস"), "video" to listOf("ভিডিও"), "audio" to listOf("অডিও"),
        "photo" to listOf("ছবি"), "camera" to listOf("ক্যামেরা"), "radio" to listOf("রেডিও"), "television" to listOf("টেলিভিশন"),
        "problem" to listOf("সমস্যা"), "program" to listOf("প্রোগ্রাম"), "project" to listOf("প্রজেক্ট"), "file" to listOf("ফাইল"),
        "folder" to listOf("ফোল্ডার"), "system" to listOf("সিস্টেম"), "service" to listOf("সার্ভিস"), "update" to listOf("আপডেট"),
        "version" to listOf("ভার্সন"), "page" to listOf("পেজ"), "site" to listOf("সাইট"), "link" to listOf("লিঙ্ক"),
        "post" to listOf("পোস্ট"), "comment" to listOf("কমেন্ট"), "message" to listOf("মেসেজ"), "chat" to listOf("চ্যাট"),
        "group" to listOf("গ্রুপ"), "member" to listOf("মেম্বার"), "admin" to listOf("অ্যাডমিন"), "login" to listOf("লগইন"),
        "password" to listOf("পাসওয়ার্ড"), "account" to listOf("অ্যাকাউন্ট"), "profile" to listOf("প্রোফাইল"),
        "status" to listOf("স্ট্যাটাস"), "story" to listOf("স্টোরি"), "share" to listOf("শেয়ার"), "like" to listOf("লাইক"),
        "subscribe" to listOf("সাবস্ক্রাইব"), "channel" to listOf("চ্যানেল"), "bongo" to listOf("বঙ্গ")
    )

    private val emojiKeywords: Map<String, String> = mapOf(
        "has" to "😄", "hasi" to "😂", "hashi" to "😂", "lol" to "😂", "smile" to "😊", "happy" to "😊",
        "love" to "❤️", "valobasha" to "❤️", "bhalobasha" to "❤️", "prem" to "💖", "heart" to "❤️",
        "kiss" to "😘", "chumo" to "😘", "sad" to "😢", "kanna" to "😭", "dukkho" to "😢", "dukho" to "😢",
        "rag" to "😡", "angry" to "😡", "shanto" to "😌", "thik" to "👍", "bhalo" to "👍", "ok" to "👌",
        "agun" to "🔥", "fire" to "🔥", "josh" to "🔥", "taka" to "💰", "money" to "💰",
        "bd" to "🇧🇩", "bangladesh" to "🇧🇩", "bongo" to "🇧🇩",
        "phul" to "🌸", "ful" to "🌸", "golap" to "🌹", "surjo" to "☀️", "sun" to "☀️",
        "chad" to "🌙", "chand" to "🌙", "moon" to "🌙", "tara" to "⭐", "star" to "⭐",
        "brishti" to "🌧️", "rain" to "🌧️", "megh" to "☁️",
        "cha" to "☕", "tea" to "☕", "coffee" to "☕", "aam" to "🥭", "mango" to "🥭",
        "clap" to "👏", "taali" to "👏", "namaste" to "🙏", "dua" to "🙏", "dowa" to "🙏",
        "salam" to "🤝", "eid" to "🌙", "party" to "🎉", "shuveccha" to "🎉", "birthday" to "🎂",
        "victory" to "✌️", "joy" to "✌️", "cricket" to "🏏", "football" to "⚽", "gaan" to "🎵",
        "ghum" to "😴", "sleep" to "😴", "kaj" to "💻", "work" to "💻", "boi" to "📚"
    )

    val commonBigrams: Map<String, List<String>> = mapOf(
        // Greetings & social
        "আমার" to listOf("সোনার", "দেশ", "নাম", "মন", "বাংলাদেশ", "ভাই", "পরিবার", "জীবন"),
        "সোনার" to listOf("বাংলা", "বাংলাদেশ", "মেয়ে", "হরিণ", "স্বপ্ন"),
        "বাংলা" to listOf("ভাষা", "সাহিত্য", "একাডেমী", "দেশ", "গান", "নববর্ষ", "সংস্কৃতি"),
        "বাংলাদেশ" to listOf("একটি", "সরকার", "জাতীয়", "রেলওয়ে", "ক্রিকেট", "আমার", "পুলিশ", "সেনাবাহিনী"),
        "শুভ" to listOf("সকাল", "রাত্রি", "সন্ধ্যা", "জন্মদিন", "কামনা", "নববর্ষ", "বিকেল", "দুপুর"),
        "কেমন" to listOf("আছো", "আছেন", "হবে", "লাগল", "আছিস", "লাগছে"),
        "অনেক" to listOf("ধন্যবাদ", "ভালো", "সুন্দর", "কষ্ট", "ভালোবাসা", "দিন", "সময়", "কিছু"),
        "খুব" to listOf("ভালো", "সুন্দর", "বেশি", "সহজ", "খারাপ", "দ্রুত", "কঠিন", "মিষ্টি"),
        "ধন্যবাদ" to listOf("আপনাকে", "তোমাকে", "ভাই", "সবাইকে", "অনেক", "জানাই"),
        "আমি" to listOf("তোমাকে", "ভালো", "এখন", "যাব", "আছি", "বলছি", "জানি", "মনে", "চাই", "ভাবছি"),
        "তুমি" to listOf("কেমন", "কোথায়", "কি", "যাবে", "আসবে", "আছো", "কী", "বলো", "জানো"),
        "আপনি" to listOf("কেমন", "কোথায়", "কি", "বলুন", "আসবেন", "আছেন", "জানেন", "দেখুন", "করুন"),
        "সালাম" to listOf("জানাই", "দেবেন", "নিবেন", "আলাইকুম", "জানাচ্ছি"),
        "ইনশাআল্লাহ" to listOf("ভালো", "হবে", "দেখা", "জিতব", "শেষ"),
        "মাশাল্লাহ" to listOf("অনেক", "সুন্দর", "ভালো"),
        "আলহামদুলিল্লাহ" to listOf("ভালো", "আছি", "সুস্থ"),
        "আসসালামুআলাইকুম" to listOf("ওয়ারাহমাতুল্লাহ", "ভাই", "সবাইকে"),
        "দোয়া" to listOf("করবেন", "চাই", "করেন", "রইল", "করুন"),
        "মোবারক" to listOf("হোক", "জানাই", "বাদ"),

        // Questions & conversation
        "কি" to listOf("খবর", "অবস্থা", "করছেন", "করছো", "হবে", "বলেন", "মনে", "লাগছে"),
        "কী" to listOf("খবর", "অবস্থা", "করছেন", "করছো", "হবে", "করবেন", "ভাবছেন"),
        "কোথায়" to listOf("যাবেন", "আছেন", "যাচ্ছেন", "থাকেন", "যাবে"),
        "কখন" to listOf("আসবেন", "যাবেন", "হবে", "আসবে", "শুরু"),
        "কীভাবে" to listOf("করবেন", "যাবেন", "হবে", "করলেন", "করছেন"),
        "কেন" to listOf("করছেন", "বলছেন", "যাচ্ছেন", "হলো", "করলে"),
        "কতটা" to listOf("সময়", "দূর", "ভালো", "কঠিন"),
        "কতক্ষণ" to listOf("লাগবে", "থাকবেন", "হবে", "ধরবে"),
        "কতদিন" to listOf("লাগবে", "থাকবেন", "আগে", "পরে"),

        // Time & daily life
        "আজ" to listOf("বৃষ্টি", "ছুটি", "সকালে", "রাতে", "শুক্রবার", "মেঘলা", "গরম", "ঠান্ডা"),
        "কাল" to listOf("দেখা", "সকালে", "যাব", "হবে", "আসবেন", "থেকে"),
        "এখন" to listOf("কয়টা", "সময়", "যাই", "কী", "ঘুমাব", "খাব", "বের"),
        "আজকে" to listOf("কী", "কোথায়", "খাবো", "যাচ্ছি", "করলাম"),
        "সন্ধ্যায়" to listOf("দেখা", "আসবেন", "খাবো", "বেড়াতে"),
        "রাতে" to listOf("খাবো", "ঘুমাব", "কথা", "দেখা", "আসবেন"),
        "সকালে" to listOf("উঠেছি", "নাস্তা", "দেখা", "আসুন", "যাব"),
        "দুপুরে" to listOf("খাবো", "ঘুমাব", "দেখা", "আসবেন"),
        "পরে" to listOf("দেখা", "কথা", "যাব", "আসবেন", "জানাব"),
        "আগামীকাল" to listOf("দেখা", "যাব", "আসবেন", "কথা", "হবে"),
        "এইবার" to listOf("হবে", "করব", "যাব", "দেখা"),
        "এবার" to listOf("হবে", "করব", "যাব", "দেখা", "শুরু"),

        // Feelings & emotions
        "ভালো" to listOf("আছি", "থাকবেন", "থেকো", "লাগে", "বাসি", "হবে", "লাগছে", "থাকুন"),
        "ভালোবাসি" to listOf("তোমাকে", "আপনাকে", "অনেক"),
        "ভালোবাসা" to listOf("তোমার", "আমার", "দিয়ে", "করি"),
        "মিস" to listOf("করছি", "করি", "করছো"),
        "কষ্ট" to listOf("পাচ্ছি", "হচ্ছে", "লাগছে", "দিও না"),
        "দুঃখিত" to listOf("ভাই", "আপু", "বলার", "যে"),
        "মাফ" to listOf("করবেন", "করো", "করুন", "চাইছি"),
        "খুশি" to listOf("হয়েছি", "আছি", "হলে", "হবে"),
        "বিরক্ত" to listOf("লাগছে", "হচ্ছি", "লাগে"),
        "চিন্তা" to listOf("করো না", "করবেন না", "নেই", "হচ্ছে", "করছি"),

        // Places & geography
        "ঢাকা" to listOf("শহর", "বিশ্ববিদ্যালয়", "মেডিকেল", "উত্তর", "দক্ষিণ", "থেকে", "যাচ্ছি"),
        "চট্টগ্রাম" to listOf("শহর", "বিশ্ববিদ্যালয়", "বন্দর", "থেকে"),
        "সিলেট" to listOf("শহর", "বিভাগ", "থেকে"),
        "রাজশাহী" to listOf("বিশ্ববিদ্যালয়", "শহর", "থেকে"),
        "খুলনা" to listOf("শহর", "বিভাগ", "থেকে"),
        "বরিশাল" to listOf("শহর", "বিভাগ", "থেকে"),
        "ময়মনসিংহ" to listOf("শহর", "বিভাগ"),
        "রংপুর" to listOf("শহর", "বিভাগ"),
        "কুমিল্লা" to listOf("শহর", "জেলা"),
        "গাজীপুর" to listOf("জেলা", "শহর"),

        // National & civic
        "জাতীয়" to listOf("সংসদ", "পতাকা", "সঙ্গীত", "দিবস", "স্মৃতিসৌধ", "বিশ্ববিদ্যালয়", "পরিচয়পত্র"),
        "আন্তর্জাতিক" to listOf("মাতৃভাষা", "সম্পর্ক", "বিমানবন্দর", "মানদণ্ড", "সংস্থা"),
        "মাতৃভাষা" to listOf("দিবস", "আন্দোলন", "ইনস্টিটিউট"),
        "একুশে" to listOf("ফেব্রুয়ারি", "বইমেলা", "পদক"),
        "স্বাধীনতা" to listOf("দিবস", "যুদ্ধ", "সংগ্রাম", "সংগ্রামী"),
        "মুক্তিযুদ্ধ" to listOf("বিষয়ক", "যাদুঘর", "মন্ত্রণালয়", "স্মৃতি"),
        "সরকারি" to listOf("চাকরি", "কর্মকর্তা", "বিদ্যালয়", "হাসপাতাল", "পর্যায়ে"),
        "বেসরকারি" to listOf("প্রতিষ্ঠান", "সংস্থা", "বিশ্ববিদ্যালয়", "ব্যাংক"),

        // Education
        "বিশ্ববিদ্যালয়" to listOf("ভর্তি", "পড়াশোনা", "শিক্ষক", "থেকে", "জীবন"),
        "স্কুল" to listOf("জীবন", "থেকে", "পরীক্ষা", "ছুটি", "বন্ধু"),
        "কলেজ" to listOf("জীবন", "থেকে", "পরীক্ষা", "ছুটি"),
        "পরীক্ষা" to listOf("দিচ্ছি", "হবে", "শেষ", "ভালো", "কঠিন"),
        "পড়াশোনা" to listOf("করছি", "করতে", "শেষ", "ভালো"),
        "রেজাল্ট" to listOf("ভালো", "হয়েছে", "আসবে", "দেখেছো"),
        "ক্লাস" to listOf("আছে", "করছি", "শুরু", "শেষ", "নেই"),
        "শিক্ষক" to listOf("বললেন", "ভালো", "কঠোর", "মহোদয়"),

        // Work & professional
        "কাজ" to listOf("করছি", "শেষ", "করতে", "হচ্ছে", "আছে", "নেই", "দিন"),
        "অফিস" to listOf("যাচ্ছি", "থেকে", "আসছি", "কাজ", "বন্ধ"),
        "মিটিং" to listOf("আছে", "শেষ", "হবে", "করছি"),
        "প্রজেক্ট" to listOf("শেষ", "করছি", "হবে", "জমা"),
        "ডেডলাইন" to listOf("আজকে", "কাল", "আছে", "মিস"),
        "রিপোর্ট" to listOf("জমা", "লিখছি", "দিতে", "তৈরি"),
        "বস" to listOf("বললেন", "আছেন", "ডাকছেন"),
        "বেতন" to listOf("পেয়েছি", "হয়নি", "কম", "বেশি"),

        // Food & daily
        "খাবার" to listOf("খেয়েছো", "তৈরি", "আনো", "কী"),
        "ভাত" to listOf("খেয়েছো", "রান্না", "দাও", "খাব"),
        "রুটি" to listOf("খাব", "দাও", "রান্না"),
        "মাছ" to listOf("ভাজা", "রান্না", "কিনে", "খাব"),
        "মাংস" to listOf("রান্না", "কিনে", "খাব", "ভালো"),
        "চা" to listOf("খাব", "দাও", "বানাও", "আনো", "পান"),
        "নাস্তা" to listOf("খেয়েছো", "করেছো", "তৈরি", "দাও"),
        "রান্না" to listOf("করছি", "হয়েছে", "করো", "শিখছি"),

        // Health
        "অসুস্থ" to listOf("আছি", "হয়েছি", "লাগছে"),
        "জ্বর" to listOf("আছে", "হয়েছে", "কমছে", "বেশি"),
        "ডাক্তার" to listOf("দেখিয়েছো", "গেছো", "বললেন", "দরকার"),
        "ওষুধ" to listOf("খেয়েছো", "দরকার", "কিনে", "নাও"),
        "হাসপাতাল" to listOf("গেছো", "থেকে", "যেতে", "ভর্তি"),
        "সুস্থ" to listOf("হয়েছো", "আছো", "থেকো", "হও"),

        // Technology & social media
        "ফোন" to listOf("দাও", "করো", "করুন", "করব", "বন্ধ", "চার্জ"),
        "মোবাইল" to listOf("দাও", "করো", "করুন", "চার্জ", "বন্ধ"),
        "ইন্টারনেট" to listOf("নেই", "আছে", "স্লো", "চলছে"),
        "ফেসবুক" to listOf("দেখছি", "দিয়েছি", "পোস্ট", "আইডি"),
        "মেসেজ" to listOf("দিয়েছি", "করুন", "পাঠাব", "পেয়েছেন"),
        "ভিডিও" to listOf("কল", "দেখছি", "পাঠাও", "করো"),
        "লাইভ" to listOf("করছি", "দেখছি", "আসুন"),
        "ডাউনলোড" to listOf("করছি", "হচ্ছে", "শেষ", "দিন"),

        // Religion & culture
        "আল্লাহ" to listOf("ভরসা", "হাফেজ", "রহমত", "ইচ্ছা", "করুন"),
        "খোদা" to listOf("হাফেজ", "করুন"),
        "নামাজ" to listOf("পড়েছেন", "পড়বেন", "শেষ", "আদায়"),
        "রোজা" to listOf("রেখেছেন", "রাখবেন", "ভাঙা", "শেষ"),
        "ঈদ" to listOf("মোবারক", "কেমন", "কাটলো", "আনন্দ"),
        "পূজা" to listOf("মণ্ডপ", "শুভ", "কাটলো"),

        // Misc common phrases
        "সবাইকে" to listOf("ধন্যবাদ", "শুভ", "স্বাগতম", "জানাই", "আমন্ত্রণ"),
        "স্বাগতম" to listOf("জানাই", "আমাদের"),
        "কি" to listOf("খবর", "অবস্থা", "করছেন", "করছো", "হবে", "বলেন"),
        "সমস্যা" to listOf("নেই", "হবে", "আছে", "কী", "কোন"),
        "মনে" to listOf("হয়", "রাখবেন", "পড়ে", "আছে", "করো"),
        "কথা" to listOf("বলুন", "বলো", "বলতে", "হলো", "আছে"),
        "সব" to listOf("কিছু", "সময়", "ঠিক", "হবে", "জায়গায়"),
        "কোন" to listOf("সমস্যা", "কথা", "সন্দেহ", "না", "দরকার"),
        "আসো" to listOf("একসাথে", "দেখা", "কথা"),
        "যাও" to listOf("ভালো", "থেকো", "দেখে"),
        "দেখো" to listOf("ভালো", "আমি", "কী", "হচ্ছে"),
        "জানাও" to listOf("কবে", "কখন", "কী", "হলে"),
        "জানাবেন" to listOf("কবে", "কখন", "কী", "যদি"),
        "বলো" to listOf("কী", "কেন", "কীভাবে", "আমাকে"),
        "শুনো" to listOf("একটু", "কথা", "আমার"),
        "দেখি" to listOf("কী", "হয়", "পাচ্ছি", "করতে"),
        "হয়তো" to listOf("হবে", "আসবে", "যাব", "পারব"),
        "আসলে" to listOf("কী", "বলতে", "হয়নি", "ঠিকই"),
        "তবে" to listOf("হবে", "করব", "যাব", "ঠিক"),
        "কিন্তু" to listOf("সমস্যা", "আমি", "বলা", "করা"),
        "যদি" to listOf("হয়", "আসো", "পারো", "করো", "থাকো"),
        "তাহলে" to listOf("হবে", "করব", "যাব", "ঠিক"),
        "তবুও" to listOf("ভালো", "করব", "থাকব", "যাব"),
        "আর" to listOf("কী", "কতক্ষণ", "কখন", "নেই", "যাবে"),
        "না" to listOf("হয়", "থাকলে", "করলে", "বললে"),
        "হ্যাঁ" to listOf("ঠিকই", "বলেছেন", "আছি", "করব", "জানি"),
        "ঠিক" to listOf("আছে", "হবে", "বলেছেন", "করব"),
        "ঠিকআছে" to listOf("ভাই", "বুঝেছি", "করব"),
        "ওকে" to listOf("ভাই", "বুঝেছি", "করব", "দেখছি"),
        "বাই" to listOf("ভাই", "আপু", "দেখা"),
        "টাকা" to listOf("নেই", "লাগবে", "দাও", "পাঠাও", "কম", "বেশি"),
        "খরচ" to listOf("কত", "বেশি", "কম", "লাগবে"),
        "দাম" to listOf("কত", "বেশি", "কম", "কমাও"),
        "বাজার" to listOf("করতে", "যাব", "থেকে", "দাম"),
        "ট্রান্সপোর্ট" to listOf("ভাড়া", "পাওয়া", "নেই"),
        "রিকশা" to listOf("ভাড়া", "পাওয়া", "নেই", "করব"),
        "বাস" to listOf("আসছে", "নেই", "ধরব", "ভাড়া"),
        "ট্রেন" to listOf("সময়", "মিস", "ধরব", "ভাড়া"),
        "ফ্লাইট" to listOf("সময়", "মিস", "কাল", "আগামীকাল")
    )

    fun predictNextWords(word: String): List<String> {
        if (word.isEmpty()) return emptyList()
        val clean = word.trim { it in " .,!?।:;'\"_-\t\n" }
        return commonBigrams[clean] ?: emptyList()
    }

    fun separatePadding(word: String): Triple<String, String, String> {
        if (word.isEmpty()) return Triple("", "", "")
        return try {
            val prefixMatch = PREFIX_PUNCT_REGEX.find(word)
            val prefix = prefixMatch?.value ?: ""
            val rest = word.substring(prefix.length)
            val suffixMatch = SUFFIX_PUNCT_REGEX.find(rest)
            val suffix = suffixMatch?.value ?: ""
            val stem = if (suffix.isNotEmpty()) rest.substring(0, rest.length - suffix.length) else rest
            Triple(prefix, stem, suffix)
        } catch (_: Exception) {
            Triple("", word, "")
        }
    }

    fun fixStringCase(word: String): String {
        if (word.isEmpty()) return ""
        val sb = StringBuilder(word.length)
        for (i in word.indices) {
            val c = word[i]
            sb.append(if (c in CASE_SENSITIVE_UPPER || !c.isLetter()) c else c.lowercaseChar())
        }
        return sb.toString()
    }

    fun convertWord(raw: String): String {
        if (raw.isEmpty()) return ""
        val n = raw.length
        val inpSb = StringBuilder(n)
        for (idx in 0 until n) {
            val c = raw[idx]
            val lc = c.lowercaseChar()
            inpSb.append(if (lc in CASE_SENSITIVE_LOWER) c else lc)
        }
        val inp = inpSb.toString()

        var prefixChar = ' '
        val out = StringBuilder(n * 2)
        var i = 0
        val buckets = patternsByFirstChar

        while (i < n) {
            val bucket = buckets[inp[i]]
            var matched: PatternRule? = null
            if (bucket != null) {
                for (p in bucket) {
                    if (inp.startsWith(p.find, startIndex = i)) {
                        matched = p
                        break
                    }
                }
            }

            if (matched != null) {
                val flen = matched.find.length
                val suffixChar = if (i + flen < n) inp[i + flen] else ' '
                out.append(getReplacement(matched, prefixChar, suffixChar))
                prefixChar = matched.find[flen - 1]
                i += flen
            } else {
                val c = inp[i]
                prefixChar = c
                out.append(c)
                i += 1
            }
        }
        return out.toString()
    }

    fun getCandidates(word: String): List<String> {
        val cleaned = word.trim()
        if (cleaned.isEmpty()) return emptyList()

        val (punctPrefix, stem, punctSuffix) = separatePadding(cleaned)
        if (stem.isEmpty()) return listOf(cleaned)

        val casedStem = fixStringCase(stem)
        val lower = stem.lowercase()
        val cands = mutableListOf<String>()
        val seen = mutableSetOf<String>()

        fun add(c: String?) {
            if (!c.isNullOrEmpty() && seen.add(c)) {
                cands.add(c)
            }
        }

        // Custom Shortcuts & Text Expansion (highest priority)
        customShortcuts[lower]?.let { add(it) }

        // Adaptive Learned Selection (user's personal top choice)
        learnedSelections[lower]?.let { add(it) }

        // Inline Emoji Keywords
        val cleanKeyword = lower.trim(':')
        emojiKeywords[cleanKeyword]?.let { add(it) }

        dictionary[lower]?.forEach { add(it) }
        autocorrectLoanwords[lower]?.forEach { add(it) }
        expandedAutocorrect[lower]?.let { rawRule ->
            val resolved = if (rawRule.any { it in 'a'..'z' || it in 'A'..'Z' || it in '0'..'9' || it == '`' }) {
                convertWord(rawRule)
            } else {
                rawRule
            }
            add(resolved)
        }

        val ruleBased = convertWord(casedStem)
        add(ruleBased)

        if (cands.size < 5) {
            add(convertWord(stem.replaceFirstChar { it.uppercase() }))
        }
        if (cands.size < 5) {
            if ("sh" in lower) {
                add(convertWord(stem.replace("sh", "s", ignoreCase = true)))
            } else if ("s" in lower) {
                add(convertWord(stem.replace("s", "sh", ignoreCase = true)))
            }
        }
        if (EnglishLexicon.isCodeSwitchMatch(lower)) {
            add(stem)
        }
        add(stem)

        return cands.take(5).map { "$punctPrefix$it$punctSuffix" }
    }

    companion object {
        private const val CASE_SENSITIVE_UPPER = "OIUDGJNRSTYZ"
        private const val CASE_SENSITIVE_LOWER = "oiudgjnrstyz"
        private val PREFIX_PUNCT_REGEX = Regex("""^([-~!@#%&*()_=+{}\[\]'";<>/?|.,:\\]+)""")
        private val SUFFIX_PUNCT_REGEX = Regex("""([-~!@#%&*()_=+{}\[\]'";<>/?|.,:\\]+)$""")
    }
}
