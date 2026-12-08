package app.getbongo.ime.engine

/**
 * Compile-time Avro phonetic transliteration rule tables generated from riti/Avro spec.
 * Eliminates runtime org.json parsing on keyboard startup.
 */
internal object AvroPhoneticRules {
    private fun r(find: String, def: String, rules: List<AvroPhoneticEngine.Rule> = emptyList()) =
        AvroPhoneticEngine.PatternRule(find, def, rules)

    private fun rule(replace: String, vararg matches: AvroPhoneticEngine.Condition) =
        AvroPhoneticEngine.Rule(matches.toList(), replace)

    private fun c(type: String, scope: String, value: String? = null) =
        AvroPhoneticEngine.Condition(type, scope, value)

    val PATTERNS_BY_FIRST_CHAR: Map<Char, List<AvroPhoneticEngine.PatternRule>> by lazy {
        HashMap<Char, List<AvroPhoneticEngine.PatternRule>>(64).apply {
            put('N', listOf(
                r("NgkSh", "ঙ্ক্ষ"),
                r("Ngkkh", "ঙ্ক্ষ"),
                r("NGch", "ঞ্ছ"),
                r("Nggh", "ঙ্ঘ"),
                r("Ngkh", "ঙ্খ"),
                r("NGjh", "ঞ্ঝ"),
                r("Ngkx", "ঙ্ক্ষ"),
                r("NGc", "ঞ্চ"),
                r("Ngk", "ঙ্ক"),
                r("Ngx", "ঙ্ষ"),
                r("Ngg", "ঙ্গ"),
                r("Ngm", "ঙ্ম"),
                r("NGj", "ঞ্জ"),
                r("NTh", "ণ্ঠ"),
                r("NDh", "ণ্ঢ"),
                r("Ngr", "ঙর"),
                r("NGr", "ঞর"),
                r("Ng", "ঙ"),
                r("NG", "ঞ"),
                r("NN", "ণ্ণ"),
                r("Nn", "ণ্ন"),
                r("Nm", "ণ্ম"),
                r("NT", "ণ্ট"),
                r("ND", "ণ্ড"),
                r("N", "ণ"),
            ))
            put('k', listOf(
                r("kkhN", "ক্ষ্ণ"),
                r("kShN", "ক্ষ্ণ"),
                r("kkhm", "ক্ষ্ম"),
                r("kShm", "ক্ষ্ম"),
                r("kxN", "ক্ষ্ণ"),
                r("kxm", "ক্ষ্ম"),
                r("kkh", "ক্ষ"),
                r("kSh", "ক্ষ"),
                r("ksh", "কশ"),
                r("kx", "ক্ষ"),
                r("kk", "ক্ক"),
                r("kT", "ক্ট"),
                r("kt", "ক্ত"),
                r("kl", "ক্ল"),
                r("ks", "ক্স"),
                r("kh", "খ"),
                r("k", "ক"),
            ))
            put('n', listOf(
                r("ngOU", "ঙ্গৌ"),
                r("ngOI", "ঙ্গৈ"),
                r("nch", "ঞ্ছ"),
                r("njh", "ঞ্ঝ"),
                r("ngh", "ঙ্ঘ"),
                r("ndh", "ন্ধ"),
                r("nTh", "ন্ঠ"),
                r("nth", "ন্থ"),
                r("nkh", "ঙ্খ"),
                r("ngo", "ঙ্গ"),
                r("nga", "ঙ্গা"),
                r("ngi", "ঙ্গি"),
                r("ngI", "ঙ্গী"),
                r("ngu", "ঙ্গু"),
                r("ngU", "ঙ্গূ"),
                r("nge", "ঙ্গে"),
                r("ngO", "ঙ্গো"),
                r("nsh", "নশ"),
                r("ngr", "ংর"),
                r("nj", "ঞ্জ"),
                r("nk", "ঙ্ক"),
                r("ng", "ং"),
                r("nn", "ন্ন"),
                r("nm", "ন্ম"),
                r("nd", "ন্দ"),
                r("nT", "ন্ট"),
                r("nD", "ন্ড"),
                r("nt", "ন্ত"),
                r("ns", "ন্স"),
                r("nc", "ঞ্চ"),
                r("n", "ন"),
            ))
            put('r', listOf(
                r("rri`", "ৃ"),
                r("rri", "ৃ", listOf(rule("ঋ", c("PrefixIsNot", "Consonant")), rule("ঋ", c("PrefixIs", "Punctuation")))),
                r("rrZ", "রর\u200D্য"),
                r("rry", "রর\u200D্য"),
                r("rZ", "র\u200D্য", listOf(rule("্র্য", c("PrefixIs", "Consonant"), c("PrefixIsNot", "Char", "r"), c("PrefixIsNot", "Char", "y"), c("PrefixIsNot", "Char", "w"), c("PrefixIsNot", "Char", "x")))),
                r("ry", "র\u200D্য", listOf(rule("্র্য", c("PrefixIs", "Consonant"), c("PrefixIsNot", "Char", "r"), c("PrefixIsNot", "Char", "y"), c("PrefixIsNot", "Char", "w"), c("PrefixIsNot", "Char", "x")))),
                r("rr", "রর", listOf(rule("র্", c("PrefixIsNot", "Consonant"), c("SuffixIsNot", "Vowel"), c("SuffixIsNot", "Char", "r"), c("SuffixIsNot", "Punctuation")), rule("্রর", c("PrefixIs", "Consonant"), c("PrefixIsNot", "Char", "r")))),
                r("r", "র", listOf(rule("্র", c("PrefixIs", "Consonant"), c("PrefixIsNot", "Char", "r"), c("PrefixIsNot", "Char", "y"), c("PrefixIsNot", "Char", "w"), c("PrefixIsNot", "Char", "x"), c("PrefixIsNot", "Char", "Z")))),
            ))
            put('s', listOf(
                r("shch", "শ্ছ"),
                r("skl", "স্ক্ল"),
                r("skh", "স্খ"),
                r("sth", "স্থ"),
                r("sph", "স্ফ"),
                r("shc", "শ্চ"),
                r("sht", "শ্ত"),
                r("shn", "শ্ন"),
                r("shm", "শ্ম"),
                r("shl", "শ্ল"),
                r("spl", "স্প্ল"),
                r("sk", "স্ক"),
                r("sT", "স্ট"),
                r("st", "স্ত"),
                r("sn", "স্ন"),
                r("sp", "স্প"),
                r("sf", "স্ফ"),
                r("sm", "স্ম"),
                r("sl", "স্ল"),
                r("sh", "শ"),
                r("s", "স"),
            ))
            put('S', listOf(
                r("ShTh", "ষ্ঠ"),
                r("Shph", "ষ্ফ"),
                r("Sch", "শ্ছ"),
                r("Shk", "ষ্ক"),
                r("ShT", "ষ্ট"),
                r("ShN", "ষ্ণ"),
                r("Shp", "ষ্প"),
                r("Shf", "ষ্ফ"),
                r("Shm", "ষ্ম"),
                r("Sc", "শ্চ"),
                r("Sc", "শ্চ"),
                r("St", "শ্ত"),
                r("Sn", "শ্ন"),
                r("Sm", "শ্ম"),
                r("Sl", "শ্ল"),
                r("Sh", "ষ"),
                r("S", "শ"),
            ))
            put('p', listOf(
                r("psh", "পশ"),
                r("phl", "ফ্ল"),
                r("pT", "প্ট"),
                r("pt", "প্ত"),
                r("pn", "প্ন"),
                r("pp", "প্প"),
                r("pl", "প্ল"),
                r("ps", "প্স"),
                r("ph", "ফ"),
                r("p", "প"),
            ))
            put('b', listOf(
                r("bhl", "ভ্ল"),
                r("bdh", "ব্ধ"),
                r("bj", "ব্জ"),
                r("bd", "ব্দ"),
                r("bb", "ব্ব"),
                r("bl", "ব্ল"),
                r("bh", "ভ"),
                r("b", "ব"),
            ))
            put('c', listOf(
                r("cNG", "চ্ঞ"),
                r("cch", "চ্ছ"),
                r("cc", "চ্চ"),
                r("ch", "ছ"),
                r("c", "চ"),
            ))
            put('d', listOf(
                r("dhn", "ধ্ন"),
                r("dhm", "ধ্ম"),
                r("dgh", "দ্ঘ"),
                r("ddh", "দ্ধ"),
                r("dbh", "দ্ভ"),
                r("dv", "দ্ভ"),
                r("dm", "দ্ম"),
                r("dh", "ধ"),
                r("dg", "দ্গ"),
                r("dd", "দ্দ"),
                r("d", "দ"),
            ))
            put('.', listOf(
                r("...", "..."),
                r(".`", "."),
                r("..", "।।"),
                r(".", "।", listOf(rule(".", c("SuffixIs", "Number")))),
            ))
            put('g', listOf(
                r("ghn", "ঘ্ন"),
                r("gdh", "গ্ধ"),
                r("gN", "গ্ণ"),
                r("gn", "গ্ন"),
                r("gm", "গ্ম"),
                r("gl", "গ্ল"),
                r("gg", "জ্ঞ"),
                r("gG", "জ্ঞ"),
                r("gh", "ঘ"),
                r("g", "গ"),
            ))
            put('G', listOf(
                r("Ghn", "ঘ্ন"),
                r("Gdh", "গ্ধ"),
                r("GN", "গ্ণ"),
                r("Gn", "গ্ন"),
                r("Gm", "গ্ম"),
                r("Gl", "গ্ল"),
                r("GG", "জ্ঞ"),
                r("Gg", "জ্ঞ"),
                r("Gh", "ঘ"),
                r("G", "গ"),
            ))
            put('j', listOf(
                r("jjh", "জ্ঝ"),
                r("jNG", "জ্ঞ"),
                r("jh", "ঝ"),
                r("jj", "জ্জ"),
                r("j", "জ"),
            ))
            put('l', listOf(
                r("lbh", "ল্ভ"),
                r("ldh", "ল্ধ"),
                r("lkh", "লখ"),
                r("lgh", "লঘ"),
                r("lph", "লফ"),
                r("lk", "ল্ক"),
                r("lg", "ল্গ"),
                r("lT", "ল্ট"),
                r("lD", "ল্ড"),
                r("lp", "ল্প"),
                r("lv", "ল্ভ"),
                r("lm", "ল্ম"),
                r("ll", "ল্ল"),
                r("lb", "ল্ব"),
                r("l", "ল"),
            ))
            put('m', listOf(
                r("mth", "ম্থ"),
                r("mph", "ম্ফ"),
                r("mbh", "ম্ভ"),
                r("mpl", "মপ্ল"),
                r("mn", "ম্ন"),
                r("mp", "ম্প"),
                r("mv", "ম্ভ"),
                r("mm", "ম্ম"),
                r("ml", "ম্ল"),
                r("mb", "ম্ব"),
                r("mf", "ম্ফ"),
                r("m", "ম"),
            ))
            put('O', listOf(
                r("OI`", "ৈ"),
                r("OU`", "ৌ"),
                r("O`", "ো"),
                r("OI", "ৈ", listOf(rule("ঐ", c("PrefixIsNot", "Consonant")), rule("ঐ", c("PrefixIs", "Punctuation")))),
                r("OU", "ৌ", listOf(rule("ঔ", c("PrefixIsNot", "Consonant")), rule("ঔ", c("PrefixIs", "Punctuation")))),
                r("O", "ো", listOf(rule("ও", c("PrefixIsNot", "Consonant")), rule("ও", c("PrefixIs", "Punctuation")))),
            ))
            put('o', listOf(
                r("oo`", "ু"),
                r("oo", "ু", listOf(rule("উ", c("PrefixIsNot", "Consonant"), c("SuffixIsNot", "Char", "`")), rule("উ", c("PrefixIs", "Punctuation"), c("SuffixIsNot", "Char", "`")))),
                r("o`", ""),
                r("oZ", "অ্য"),
                r("o", "", listOf(rule("ও", c("PrefixIs", "Vowel"), c("PrefixIsNot", "Char", "o")), rule("অ", c("PrefixIs", "Vowel"), c("PrefixIs", "Char", "o")), rule("অ", c("PrefixIs", "Punctuation")))),
            ))
            put('t', listOf(
                r("tth", "ত্থ"),
                r("t``", "ৎ"),
                r("tn", "ত্ন"),
                r("tm", "ত্ম"),
                r("th", "থ"),
                r("tt", "ত্ত"),
                r("t", "ত"),
            ))
            put('e', listOf(
                r("ee`", "ী"),
                r("ee", "ী", listOf(rule("ঈ", c("PrefixIsNot", "Consonant"), c("SuffixIsNot", "Char", "`")), rule("ঈ", c("PrefixIs", "Punctuation"), c("SuffixIsNot", "Char", "`")))),
                r("e`", "ে"),
                r("e", "ে", listOf(rule("এ", c("PrefixIsNot", "Consonant"), c("SuffixIsNot", "Char", "`")), rule("এ", c("PrefixIs", "Punctuation"), c("SuffixIsNot", "Char", "`")))),
            ))
            put('v', listOf(
                r("vl", "ভ্ল"),
                r("v", "ভ"),
            ))
            put('D', listOf(
                r("DD", "ড্ড"),
                r("Dh", "ঢ"),
                r("D", "ড"),
            ))
            put('h', listOf(
                r("hN", "হ্ণ"),
                r("hn", "হ্ন"),
                r("hm", "হ্ম"),
                r("hl", "হ্ল"),
                r("h", "হ"),
            ))
            put('f', listOf(
                r("fl", "ফ্ল"),
                r("f", "ফ"),
            ))
            put('R', listOf(
                r("Rg", "ড়্গ"),
                r("Rh", "ঢ়"),
                r("R", "ড়"),
            ))
            put('T', listOf(
                r("TT", "ট্ট"),
                r("Tm", "ট্ম"),
                r("Th", "ঠ"),
                r("T", "ট"),
            ))
            put('a', listOf(
                r("aZ", "অ্যা"),
                r("a`", "া"),
                r("a", "া", listOf(rule("আ", c("PrefixIs", "Punctuation"), c("SuffixIsNot", "Char", "`")), rule("য়া", c("PrefixIsNot", "Consonant"), c("PrefixIsNot", "Char", "a"), c("SuffixIsNot", "Char", "`")), rule("আ", c("PrefixIs", "Char", "a"), c("SuffixIsNot", "Char", "`")))),
            ))
            put('A', listOf(
                r("AZ", "অ্যা"),
                r("A`", "া"),
            ))
            put('i', listOf(
                r("i`", "ি"),
                r("i", "ি", listOf(rule("ই", c("PrefixIsNot", "Consonant"), c("SuffixIsNot", "Char", "`")), rule("ই", c("PrefixIs", "Punctuation"), c("SuffixIsNot", "Char", "`")))),
            ))
            put('I', listOf(
                r("I`", "ী"),
                r("I", "ী", listOf(rule("ঈ", c("PrefixIsNot", "Consonant"), c("SuffixIsNot", "Char", "`")), rule("ঈ", c("PrefixIs", "Punctuation"), c("SuffixIsNot", "Char", "`")))),
            ))
            put('u', listOf(
                r("u`", "ু"),
                r("u", "ু", listOf(rule("উ", c("PrefixIsNot", "Consonant"), c("SuffixIsNot", "Char", "`")), rule("উ", c("PrefixIs", "Punctuation"), c("SuffixIsNot", "Char", "`")))),
            ))
            put('U', listOf(
                r("U`", "ূ"),
                r("U", "ূ", listOf(rule("ঊ", c("PrefixIsNot", "Consonant"), c("SuffixIsNot", "Char", "`")), rule("ঊ", c("PrefixIs", "Punctuation"), c("SuffixIsNot", "Char", "`")))),
            ))
            put(':', listOf(
                r(":`", ":"),
                r(":", "ঃ"),
            ))
            put('^', listOf(
                r("^`", "^"),
                r("^", "ঁ"),
            ))
            put(',', listOf(
                r(",,", "্\u200C"),
                r(",", ","),
            ))
            put('J', listOf(
                r("J", "জ"),
            ))
            put('0', listOf(
                r("0", "০"),
            ))
            put('1', listOf(
                r("1", "১"),
            ))
            put('2', listOf(
                r("2", "২"),
            ))
            put('3', listOf(
                r("3", "৩"),
            ))
            put('4', listOf(
                r("4", "৪"),
            ))
            put('5', listOf(
                r("5", "৫"),
            ))
            put('6', listOf(
                r("6", "৬"),
            ))
            put('7', listOf(
                r("7", "৭"),
            ))
            put('8', listOf(
                r("8", "৮"),
            ))
            put('9', listOf(
                r("9", "৯"),
            ))
            put('z', listOf(
                r("z", "য"),
            ))
            put('Z', listOf(
                r("Z", "্য"),
            ))
            put('y', listOf(
                r("y", "্য", listOf(rule("য়", c("PrefixIsNot", "Consonant"), c("PrefixIsNot", "Punctuation")), rule("ইয়", c("PrefixIs", "Punctuation")))),
            ))
            put('Y', listOf(
                r("Y", "য়"),
            ))
            put('q', listOf(
                r("q", "ক"),
            ))
            put('w', listOf(
                r("w", "ও", listOf(rule("ওয়", c("PrefixIs", "Punctuation"), c("SuffixIs", "Vowel")), rule("্ব", c("PrefixIs", "Consonant")))),
            ))
            put('x', listOf(
                r("x", "ক্স", listOf(rule("এক্স", c("PrefixIs", "Punctuation")))),
            ))
            put('$', listOf(
                r("$", "৳"),
            ))
            put('`', listOf(
                r("`", ""),
            ))
        }
    }

    val CORE_DICTIONARY: Map<String, List<String>> by lazy {
        HashMap<String, List<String>>(320).apply {
            put("ami", listOf("আমি", "আম", "আমায়", "আমেরিকায়", "আমার"))
            put("amader", listOf("আমাদের", "আমোদ", "আমড়া"))
            put("amar", listOf("আমার", "আমরা", "অমর"))
            put("amra", listOf("আমরা"))
            put("amake", listOf("আমাকে"))
            put("tumi", listOf("তুমি", "তোমরা", "তোমার"))
            put("tomader", listOf("তোমাদের"))
            put("tomar", listOf("তোমার"))
            put("tomake", listOf("তোমাকে"))
            put("tomay", listOf("তোমায়", "তোমাকে"))
            put("apni", listOf("আপনি", "আপনে", "আপ্নি"))
            put("apnader", listOf("আপনাদের"))
            put("apnar", listOf("আপনার"))
            put("apnake", listOf("আপনাকে"))
            put("she", listOf("সে", "শে"))
            put("tini", listOf("তিনি"))
            put("tara", listOf("তারা"))
            put("tader", listOf("তাদের"))
            put("taderke", listOf("তাদেরকে"))
            put("ora", listOf("ওরা"))
            put("oder", listOf("ওদের"))
            put("era", listOf("এরা"))
            put("eder", listOf("এদের"))
            put("kemon", listOf("কেমন", "কেমনে"))
            put("achen", listOf("আছেন", "আছি", "আছে"))
            put("achi", listOf("আছি"))
            put("ache", listOf("আছে"))
            put("achilo", listOf("ছিল", "আছিল"))
            put("chilo", listOf("ছিল"))
            put("chilam", listOf("ছিলাম"))
            put("chile", listOf("ছিলে"))
            put("chilen", listOf("ছিলেন"))
            put("bhalo", listOf("ভালো", "ভাল", "ভালা"))
            put("valo", listOf("ভালো", "ভাল"))
            put("bhalobashi", listOf("ভালোবাসি", "ভালোবাসা"))
            put("valobashi", listOf("ভালোবাসি"))
            put("bhalobasha", listOf("ভালোবাসা", "ভালোবাসায়"))
            put("valobasha", listOf("ভালোবাসা"))
            put("dhonnobad", listOf("ধন্যবাদ", "ধন্য", "ধন"))
            put("bangla", listOf("বাংলা", "বাঙলা", "বাঙালি", "বাংলাদেশ"))
            put("bangladesh", listOf("বাংলাদেশ", "বাংলাদেশী"))
            put("banglay", listOf("বাংলায়", "বাংলায়", "বাঙলায়"))
            put("shonar", listOf("সোনার", "শোনার", "সুন্দর"))
            put("sonar", listOf("সোনার"))
            put("gan", listOf("গান", "গণ", "জ্ঞান"))
            put("gai", listOf("গাই", "গায়ে"))
            put("bongo", listOf("বঙ্গ", "বঙ্গবন্ধু", "বঙ্গোপসাগর"))
            put("lekho", listOf("লেখো", "লেখা", "লেখক"))
            put("likhi", listOf("লিখি"))
            put("likhte", listOf("লিখতে"))
            put("lekha", listOf("লেখা"))
            put("onek", listOf("অনেক", "অনেকে", "অনুপ"))
            put("shob", listOf("সব", "শব", "সবাই"))
            put("sob", listOf("সব", "সবাই"))
            put("shobai", listOf("সবাই"))
            put("sobai", listOf("সবাই"))
            put("shobar", listOf("সবার", "শোবার"))
            put("sobar", listOf("সবার"))
            put("shobaike", listOf("সবাইকে"))
            put("shanti", listOf("শান্তি", "শান্ত"))
            put("kolkata", listOf("কলকাতা", "কলিকাতা"))
            put("dhaka", listOf("ঢাকা", "ঢাকাই", "ঢাক"))
            put("robindronath", listOf("রবীন্দ্রনাথ", "রবি", "রব"))
            put("kazi", listOf("কাজী", "কাজি"))
            put("nazrul", listOf("নজরুল"))
            put("koto", listOf("কত", "কতো"))
            put("kichu", listOf("কিছু", "কিছুই"))
            put("desh", listOf("দেশ", "দেশে", "দেশের"))
            put("deshe", listOf("দেশে"))
            put("desher", listOf("দেশের"))
            put("manush", listOf("মানুষ", "মানুষের", "মানুষকে"))
            put("manushe", listOf("মানুষে"))
            put("manusher", listOf("মানুষের"))
            put("bondhu", listOf("বন্ধু", "বন্ধুরা", "বন্ধুর"))
            put("bondhura", listOf("বন্ধুরা"))
            put("khabar", listOf("খাবার", "খবর"))
            put("khobor", listOf("খবর", "খবরে"))
            put("shundor", listOf("সুন্দর", "সুন্দরী"))
            put("sundor", listOf("সুন্দর"))
            put("ranna", listOf("রান্না", "রান্নাঘর"))
            put("kothay", listOf("কোথায়", "কথায়"))
            put("shomoy", listOf("সময়", "সাময়িক"))
            put("somoy", listOf("সময়"))
            put("protidin", listOf("প্রতিদিন"))
            put("notun", listOf("নতুন", "নূতন"))
            put("purono", listOf("পুরোনো", "পুরনো"))
            put("shobdo", listOf("শব্দ", "শব্দকোষ"))
            put("sobdo", listOf("শব্দ"))
            put("ki", listOf("কি", "কী"))
            put("keno", listOf("কেন", "কেনো"))
            put("kobe", listOf("কবে"))
            put("kothao", listOf("কোথাও"))
            put("kokhon", listOf("কখন", "কখনো"))
            put("ekhon", listOf("এখন", "এখনো"))
            put("tokhon", listOf("তখন", "তখনো"))
            put("jokhon", listOf("যখন", "যখনই"))
            put("ei", listOf("এই"))
            put("oi", listOf("ওই", "ঐ"))
            put("shei", listOf("সেই"))
            put("je", listOf("যে", "যেসব"))
            put("o", listOf("ও"))
            put("ebong", listOf("এবং"))
            put("ar", listOf("আর", "আরও"))
            put("kintu", listOf("কিন্তু"))
            put("ba", listOf("বা"))
            put("othoba", listOf("অথবা"))
            put("na", listOf("না", "নাই"))
            put("hacche", listOf("হচ্ছে"))
            put("hocche", listOf("হচ্ছে"))
            put("hobe", listOf("হবে", "হবেন"))
            put("hobar", listOf("হবার"))
            put("hoyeche", listOf("হয়েছে"))
            put("kaj", listOf("কাজ", "কাজে"))
            put("kaje", listOf("কাজে"))
            put("basha", listOf("বাসা", "ভাষা"))
            put("bhasha", listOf("ভাষা", "ভাষায়"))
            put("bari", listOf("বাড়ি", "বারি"))
            put("ghor", listOf("ঘর", "ঘরে"))
            put("boi", listOf("বই", "বইয়ের"))
            put("kotha", listOf("কথা", "কথায়"))
            put("shune", listOf("শুনে", "শুনেছি"))
            put("shunbo", listOf("শুনব", "শুনবো"))
            put("shunte", listOf("শুনতে"))
            put("shuni", listOf("শুনি"))
            put("dekhe", listOf("দেখে", "দেখেছি"))
            put("dekha", listOf("দেখা", "দেখার"))
            put("dekho", listOf("দেখো", "দেখ"))
            put("dekhi", listOf("দেখি"))
            put("dekhte", listOf("দেখতে"))
            put("ashun", listOf("আসুন"))
            put("ashbo", listOf("আসব", "আসবো"))
            put("ashchi", listOf("আসছি"))
            put("aschi", listOf("আসছি"))
            put("ashlam", listOf("আসলাম"))
            put("jao", listOf("যাও"))
            put("jai", listOf("যাই"))
            put("jacchi", listOf("যাচ্ছি"))
            put("jabo", listOf("যাব", "যাবো"))
            put("gelam", listOf("গেলাম"))
            put("geche", listOf("গেছে", "গিয়েছে"))
            put("korbo", listOf("করব", "করবো"))
            put("korchi", listOf("করছি"))
            put("kori", listOf("করি"))
            put("koro", listOf("করো", "কর"))
            put("korben", listOf("করবেন"))
            put("kore", listOf("করে", "করেছি"))
            put("korechi", listOf("করেছি"))
            put("shokal", listOf("সকাল", "সকালে"))
            put("sokal", listOf("সকাল"))
            put("dupur", listOf("দুপুর", "দুপুরে"))
            put("shondha", listOf("সন্ধ্যা", "সন্ধ্যায়"))
            put("sondha", listOf("সন্ধ্যা"))
            put("rat", listOf("রাত", "রাতে"))
            put("din", listOf("দিন", "দিনে"))
            put("mash", listOf("মাস", "মাসে"))
            put("bochor", listOf("বছর", "বছরে"))
            put("mon", listOf("মন", "মনে"))
            put("mone", listOf("মনে", "মনেও"))
            put("janina", listOf("জানিনা", "জানি না"))
            put("parina", listOf("পারিনা", "পারি না"))
            put("pari", listOf("পারি"))
            put("parbo", listOf("পারব", "পারবো"))
            put("parbe", listOf("পারবে"))
            put("bhabchi", listOf("ভাবছি"))
            put("bhabi", listOf("ভাবি"))
            put("bhabo", listOf("ভাবো", "ভাব"))
            put("bhabte", listOf("ভাবতে"))
            put("khub", listOf("খুব", "খুবি"))
            put("shotti", listOf("সত্যি", "সত্য"))
            put("sotti", listOf("সত্যি"))
            put("shothik", listOf("সঠিক"))
            put("sothik", listOf("সঠিক"))
            put("bhul", listOf("ভুল", "ভুলে"))
            put("thik", listOf("ঠিক", "ঠিকই"))
            put("shohoj", listOf("সহজ", "সহজে"))
            put("sohoj", listOf("সহজ"))
            put("kothin", listOf("কঠিন"))
            put("shobcheye", listOf("সবচেয়ে", "সবচাইতে"))
            put("sobcheye", listOf("সবচেয়ে"))
            put("prothom", listOf("প্রথম", "প্রথমে"))
            put("shesh", listOf("শেষ", "শেষে"))
            put("shuru", listOf("শুরু", "শুরুতে"))
            put("suru", listOf("শুরু"))
            put("subheccha", listOf("শুভেচ্ছা"))
            put("shubheccha", listOf("শুভেচ্ছা"))
            put("shuvo", listOf("শুভ"))
            put("shubh", listOf("শুভ"))
            put("computer", listOf("কম্পিউটার"))
            put("keyboard", listOf("কীবোর্ড", "কিবোর্ড"))
            put("software", listOf("সফটওয়্যার", "সফটওয়্যার"))
            put("native", listOf("নেটিভ"))
            put("apple", listOf("অ্যাপল", "আপেল"))
            put("silicon", listOf("সিলিকন"))
            put("mac", listOf("ম্যাক"))
            put("macos", listOf("ম্যাকওএস"))
            put("macbook", listOf("ম্যাকবুক"))
            put("font", listOf("ফন্ট"))
            put("download", listOf("ডাউনলোড"))
            put("install", listOf("ইনস্টল"))
            put("free", listOf("ফ্রি"))
            put("typing", listOf("টাইপিং"))
            put("bengali", listOf("বাঙালি", "বেঙ্গলি"))
            put("mehedi", listOf("মেহেদি", "মেহেদী"))
            put("shakeel", listOf("শাকিল", "শাকীল"))
            put("hya", listOf("হ্যাঁ", "হইয়া", "হ্যা"))
            put("hea", listOf("হ্যাঁ", "হেয়া"))
            put("cad", listOf("চাঁদ"))
            put("chad", listOf("চাঁদ", "ছাদ"))
            put("chada", listOf("চাঁদা", "ছাদা"))
            put("pac", listOf("পাঁচ"))
            put("pach", listOf("পাঁচ", "পাছ"))
            put("hata", listOf("হাঁটা", "হাতা", "হাটা"))
            put("hatchi", listOf("হাঁটছি"))
            put("hatte", listOf("হাঁটতে"))
            put("hatahati", listOf("হাঁটাহাটি"))
            put("khuj", listOf("খুঁজ"))
            put("khuja", listOf("খোঁজা", "খুঁজা"))
            put("khoja", listOf("খোঁজা"))
            put("khuje", listOf("খুঁজে", "খুজে"))
            put("khuji", listOf("খুঁজি"))
            put("khujchi", listOf("খুঁজছি"))
            put("khujcho", listOf("খুঁজছো"))
            put("khujchen", listOf("খুঁজছেন"))
            put("khujte", listOf("খুঁজতে", "খুজতে"))
            put("khujbo", listOf("খুঁজব", "খুঁজবো"))
            put("dhadha", listOf("ধাঁধা", "ধাধা"))
            put("aka", listOf("আঁকা", "আকা"))
            put("aki", listOf("আঁকি"))
            put("ake", listOf("আঁকে"))
            put("akchi", listOf("আঁকছি"))
            put("akte", listOf("আঁকতে"))
            put("akbo", listOf("আঁকব", "আঁকবো"))
            put("bash", listOf("বাঁশ", "বাস", "বাশ"))
            put("has", listOf("হাঁস", "হাস"))
            put("hash", listOf("হাঁস", "হাশ"))
            put("hasi", listOf("হাসি", "হাঁসি"))
            put("fapa", listOf("ফাঁপা"))
            put("fad", listOf("ফাঁদ"))
            put("fak", listOf("ফাঁক"))
            put("fashi", listOf("ফাঁসি", "ফাসি"))
            put("jhap", listOf("ঝাঁপ"))
            put("chapa", listOf("চাঁপা", "চাপা"))
            put("dhoya", listOf("ধোঁয়া", "ধোয়া"))
            put("jhok", listOf("ঝোঁক"))
            put("bothe", listOf("বঁটি"))
            put("boti", listOf("বঁটি", "বটি"))
            put("kacha", listOf("কাঁচা", "কাচা"))
            put("shakha", listOf("শাঁখা", "শাখা"))
            put("ghata", listOf("ঘাঁটা", "ঘাটা"))
            put("chata", listOf("ছাঁটা", "ছাটা"))
            put("gaye", listOf("গাঁয়ে", "গায়ে"))
            put("badha", listOf("বাধা", "বাঁধা"))
            put("dat", listOf("দাঁত"))
            put("idur", listOf("ইঁদুর"))
            put("katha", listOf("কাঁথা", "কথা"))
            put("kathal", listOf("কাঁঠাল"))
            put("baka", listOf("বাঁকা", "বাকা"))
            put("khocha", listOf("খোঁচা"))
            put("radha", listOf("রাঁধা", "রাধা"))
            put("tak", listOf("টাক", "টাঁক"))
            put("chuch", listOf("ছুঁচ", "ছুচ"))
            put("jak", listOf("ঝাঁক", "যাক"))
            put("taka", listOf("টাকা"))
            put("paka", listOf("পাকা"))
        }
    }
}
