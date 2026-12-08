#!/usr/bin/env python3
"""
Builds compact offline Bengali & English lexicons and compile-time Kotlin phonetic
rule tables from vendor/rust/riti/data/ and /usr/share/dict/words.
"""

import gzip
import json
import re
from collections import defaultdict
from pathlib import Path

ROOT = Path(__file__).resolve().parents[3]
ASSETS_DIR = ROOT / "platforms" / "android" / "app" / "src" / "main" / "assets"
AVRO_ENGINE_KT = (
    ROOT / "platforms" / "android" / "app" / "src" / "main" / "java" / "app" / "getbongo" / "ime" / "engine" / "AvroPhoneticEngine.kt"
)
RULES_KT = (
    ROOT / "platforms" / "android" / "app" / "src" / "main" / "java" / "app" / "getbongo" / "ime" / "engine" / "AvroPhoneticRules.kt"
)

# Deterministic Bengali -> Avro-style lowercase phonetic stem mapper for indexing
# vendor/rust/riti/data/dictionary.json offline without guessing user intent.
BN_MAP = {
    "অ": "o", "আ": "a", "ই": "i", "ঈ": "i", "উ": "u", "ঊ": "u", "ঋ": "ri",
    "এ": "e", "ঐ": "oi", "ও": "o", "ঔ": "ou",
    "া": "a", "ি": "i", "ী": "i", "ু": "u", "ূ": "u", "ৃ": "ri",
    "ে": "e", "ৈ": "oi", "ো": "o", "ৌ": "ou",
    "ক": "k", "খ": "kh", "গ": "g", "ঘ": "gh", "ঙ": "ng",
    "চ": "c", "ছ": "ch", "জ": "j", "ঝ": "jh", "ঞ": "n",
    "ট": "t", "ঠ": "th", "ড": "d", "ঢ": "dh", "ণ": "n",
    "ত": "t", "থ": "th", "দ": "d", "ধ": "dh", "ন": "n",
    "প": "p", "ফ": "ph", "ব": "b", "ভ": "bh", "ম": "m",
    "য": "j", "র": "r", "ল": "l", "শ": "sh", "ষ": "sh", "স": "s", "হ": "h",
    "ড়": "r", "ঢ়": "rh", "য়": "y", "ৎ": "t",
    "ং": "ng", "ঃ": "h", "ঁ": "", "্": "",
    "০": "0", "১": "1", "২": "2", "৩": "3", "৪": "4",
    "৫": "5", "৬": "6", "৭": "7", "৮": "8", "৯": "9",
    "\u200c": "", "\u200d": "",
}


def bn_to_phonetic_key(word: str) -> str:
    out = []
    n = len(word)
    for i, ch in enumerate(word):
        mapped = BN_MAP.get(ch)
        if mapped is None:
            continue
        out.append(mapped)
        # Inherent 'o' heuristic omitted for compact consonant+kar matching; add 'a' fallback separately if needed
        _ = i
        _ = n
    return "".join(out)


def kt_escape(s: str) -> str:
    return (
        s.replace("\\", "\\\\")
        .replace('"', '\\"')
        .replace("\n", "\\n")
        .replace("\r", "\\r")
        .replace("\u200d", "\\u200D")
        .replace("\u200c", "\\u200C")
    )


def generate_kotlin_rules():
    src = AVRO_ENGINE_KT.read_text(encoding="utf-8")
    m = re.search(r'const val PATTERNS_JSON = """(.*?)"""', src, re.S)
    d = re.search(r'const val DICTIONARY_JSON = """(.*?)"""', src, re.S)
    if not m or not d:
        if RULES_KT.is_file():
            print(f"Skipping {RULES_KT.name} regeneration (source JSON already stripped).")
            return
        raise RuntimeError("Could not find PATTERNS_JSON / DICTIONARY_JSON in AvroPhoneticEngine.kt")
    patterns = json.loads(m.group(1))
    core_dict = json.loads(d.group(1))

    buckets = defaultdict(list)
    for p in patterns:
        buckets[p["find"][0]].append(p)

    lines = [
        "package app.getbongo.ime.engine",
        "",
        "/**",
        " * Compile-time Avro phonetic transliteration rule tables generated from riti/Avro spec.",
        " * Eliminates runtime org.json parsing on keyboard startup.",
        " */",
        "internal object AvroPhoneticRules {",
        "    private fun r(find: String, def: String, rules: List<AvroPhoneticEngine.Rule> = emptyList()) =",
        "        AvroPhoneticEngine.PatternRule(find, def, rules)",
        "",
        "    private fun rule(replace: String, vararg matches: AvroPhoneticEngine.Condition) =",
        "        AvroPhoneticEngine.Rule(matches.toList(), replace)",
        "",
        "    private fun c(type: String, scope: String, value: String? = null) =",
        "        AvroPhoneticEngine.Condition(type, scope, value)",
        "",
        "    val PATTERNS_BY_FIRST_CHAR: Map<Char, List<AvroPhoneticEngine.PatternRule>> by lazy {",
        "        HashMap<Char, List<AvroPhoneticEngine.PatternRule>>(64).apply {",
    ]

    for ch, plist in buckets.items():
        ch_lit = "'\\\\'" if ch == "\\" else ("'\\''" if ch == "'" else f"'{ch}'")
        lines.append(f"            put({ch_lit}, listOf(")
        for p in plist:
            find_s = kt_escape(p["find"])
            def_s = kt_escape(p["default"])
            rules = p.get("rules", [])
            if not rules:
                lines.append(f'                r("{find_s}", "{def_s}"),')
            else:
                rule_exprs = []
                for rl in rules:
                    rep_s = kt_escape(rl["replace"])
                    conds = []
                    for cond in rl.get("matches", []):
                        val_part = f', "{kt_escape(cond["val"])}"' if "val" in cond else ""
                        conds.append(f'c("{cond["type"]}", "{cond["scope"]}"{val_part})')
                    rule_exprs.append(f'rule("{rep_s}", {", ".join(conds)})')
                lines.append(f'                r("{find_s}", "{def_s}", listOf({", ".join(rule_exprs)})),')
        lines.append("            ))")

    lines.extend([
        "        }",
        "    }",
        "",
        "    val CORE_DICTIONARY: Map<String, List<String>> by lazy {",
        "        HashMap<String, List<String>>(320).apply {",
    ])
    for dk, dv in core_dict.items():
        vals = ", ".join(f'"{kt_escape(w)}"' for w in dv)
        lines.append(f'            put("{kt_escape(dk)}", listOf({vals}))')
    lines.extend([
        "        }",
        "    }",
        "}",
        "",
    ])
    RULES_KT.write_text("\n".join(lines), encoding="utf-8")
    print(f"Generated {RULES_KT.name} with {len(patterns)} compile-time pattern rules across {len(buckets)} buckets.")


def generate_bn_lexicon():
    ASSETS_DIR.mkdir(parents=True, exist_ok=True)
    dict_path = ROOT / "vendor" / "rust" / "riti" / "data" / "dictionary.json"
    ac_path = ROOT / "vendor" / "rust" / "riti" / "data" / "autocorrect.json"

    dict_data = json.loads(dict_path.read_text(encoding="utf-8"))
    ac_data = json.loads(ac_path.read_text(encoding="utf-8"))

    # Collect compact Bengali entries grouped by phonetic skeleton key
    # Prioritize concise root words (2..10 chars) + include high-value Avro autocorrect keys
    key_to_words = defaultdict(list)
    seen_per_key = defaultdict(set)

    # First index all root words from dictionary.json sorted by length (short high-frequency forms first)
    all_words = []
    for words in dict_data.values():
        for w in words:
            if 1 <= len(w) <= 14:
                all_words.append(w)
    all_words.sort(key=lambda w: (len(w), w))

    for w in all_words:
        k = bn_to_phonetic_key(w)
        if not k or len(k) > 14:
            continue
        if len(key_to_words[k]) < 5 and w not in seen_per_key[k]:
            key_to_words[k].append(w)
            seen_per_key[k].add(w)
        # Also stop once we have a rich ~45k unique Bengali mappings so asset load stays fast (~25ms)
        if len(key_to_words) >= 35000:
            break

    # Build clean autocorrect map (lowercase ASCII -> raw pattern token for Avro or direct non-ASCII if needed)
    out_path = ASSETS_DIR / "bn_lexicon.tsv.gz"
    count_dict = 0
    count_ac = 0
    with gzip.open(out_path, "wt", encoding="utf-8") as gz:
        for k, words in sorted(key_to_words.items()):
            gz.write(f"D\t{k}\t{'|'.join(words)}\n")
            count_dict += len(words)
        for raw_k, val in sorted(ac_data.items()):
            lk = raw_k.strip().lower()
            if lk and val and "\t" not in lk and "\t" not in val:
                gz.write(f"A\t{lk}\t{val}\n")
                count_ac += 1
    print(f"Generated {out_path.name}: {len(key_to_words)} phonetic keys ({count_dict} BN words) + {count_ac} autocorrect rules ({out_path.stat().st_size // 1024} KB).")


def generate_en_lexicon():
    ASSETS_DIR.mkdir(parents=True, exist_ok=True)
    # Seed high-frequency core English + Banglish/tech terms first so ranking stays sharp
    priority_path = ROOT / "platforms" / "android" / "app" / "src" / "main" / "java" / "app" / "getbongo" / "ime" / "engine" / "EnglishLexicon.kt"
    src = priority_path.read_text(encoding="utf-8")
    core_words = re.findall(r'"([A-Za-z\']+)"', src.split("WORDS: List<String>")[1].split("private data class")[0])

    # Everyday high-frequency words & connectives
    connectives_file = Path("/usr/share/dict/connectives")
    everyday_seed = [
        "program", "progress", "project", "problem", "process", "product", "provide",
        "student", "teacher", "developer", "weather", "education", "important", "different",
        "possible", "remember", "understand", "experience", "government", "national",
        "international", "language", "sentence", "paragraph", "article", "reading", "writing",
        "speaking", "listening", "learning", "practice", "exercise", "homework", "assignment",
        "breakfast", "afternoon", "tomorrow", "yesterday", "tonight", "weekend", "vacation",
        "library", "hospital", "pharmacy", "market", "restaurant", "station", "airport",
        "ticket", "booking", "payment", "receipt", "delivery", "package", "tracking",
        "message", "notification", "conversation", "meeting", "schedule", "calendar",
        "android", "linux", "windows", "macos", "keyboard", "terminal", "browser",
    ]

    seen = set()
    ordered = []

    def add_word(w: str):
        lw = w.lower()
        if lw and lw not in seen:
            seen.add(lw)
            ordered.append(w)

    for w in core_words:
        add_word(w)
    if connectives_file.is_file():
        for line in connectives_file.read_text(encoding="utf-8", errors="ignore").splitlines():
            w = line.strip()
            if 2 <= len(w) <= 12 and w.isalpha() and w.islower():
                add_word(w)
    for w in everyday_seed:
        add_word(w)

    dict_file = Path("/usr/share/dict/words")
    if dict_file.is_file():
        # Group extras by initial letter & length so all a..z prefixes get balanced coverage
        by_len_letter = defaultdict(lambda: defaultdict(list))
        for line in dict_file.read_text(encoding="utf-8", errors="ignore").splitlines():
            w = line.strip()
            if 3 <= len(w) <= 10 and w.isalpha() and w.islower() and w not in seen:
                by_len_letter[len(w)][w[0]].append(w)

        target_total = 25000
        for wlen in sorted(by_len_letter.keys()):
            if len(ordered) >= target_total:
                break
            letters = sorted(by_len_letter[wlen].keys())
            per_letter_iters = {ch: iter(by_len_letter[wlen][ch]) for ch in letters}
            active = list(letters)
            while active and len(ordered) < target_total:
                next_active = []
                for ch in active:
                    nxt = next(per_letter_iters[ch], None)
                    if nxt is not None:
                        add_word(nxt)
                        next_active.append(ch)
                        if len(ordered) >= target_total:
                            break
                active = next_active

    out_path = ASSETS_DIR / "en_lexicon.txt.gz"
    with gzip.open(out_path, "wt", encoding="utf-8") as gz:
        gz.write("\n".join(ordered) + "\n")
    print(f"Generated {out_path.name}: {len(ordered)} English words ({out_path.stat().st_size // 1024} KB).")


if __name__ == "__main__":
    generate_kotlin_rules()
    generate_bn_lexicon()
    generate_en_lexicon()
