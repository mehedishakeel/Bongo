package app.getbongo.ime.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.zip.GZIPInputStream

class LexiconAssetLoadTest {

    private fun resolveAssetFile(name: String): File {
        val candidates = listOf(
            File("src/main/assets/$name"),
            File("app/src/main/assets/$name"),
            File("platforms/android/app/src/main/assets/$name")
        )
        return candidates.first { it.isFile }
    }

    @Test
    fun compileTimeAvroRulesProduceExpectedTransliterationWithoutJson() {
        val engine = AvroPhoneticEngine()
        assertEquals("আমি", engine.convertWord("ami"))
        assertEquals("বাংলাদেশ", engine.convertWord("bangladesh"))
        assertEquals("ক্ষমা", engine.convertWord("kkhoma"))
        assertEquals("হাঁটা", engine.getCandidates("hata").first())
    }

    @Test
    fun compressedBanglaLexiconLoadsAndResolvesExpandedWordsAndAutocorrect() {
        val gzFile = resolveAssetFile("bn_lexicon.tsv.gz")
        val engine = AvroPhoneticEngine()
        gzFile.inputStream().use { raw ->
            GZIPInputStream(raw).use { gz ->
                engine.loadLexiconStream(gz)
            }
        }

        // Core priority preserved
        assertEquals("আমি", engine.getCandidates("ami").first())
        // Expanded dictionary lookup from riti dictionary
        assertTrue(engine.getCandidates("abad").contains("আবাদ"))
        // Expanded autocorrect rule from riti autocorrect.json (.bd -> .বিডি)
        assertTrue(engine.getCandidates(".bd").any { it.contains("বিডি") })
    }

    @Test
    fun compressedEnglishLexiconLoadsAndServesFastPrefixAndFuzzyMatches() {
        val gzFile = resolveAssetFile("en_lexicon.txt.gz")
        gzFile.inputStream().use { raw ->
            GZIPInputStream(raw).use { gz ->
                EnglishLexicon.loadLexiconStream(gz)
            }
        }

        assertTrue(EnglishLexicon.isKnownWord("keyboard"))
        assertTrue(EnglishLexicon.isCodeSwitchMatch("meeting"))
        val progHits = EnglishLexicon.getSuggestions("progr", 5)
        assertTrue(progHits.any { it.startsWith("program") || it.startsWith("progress") })
        val fuzzyHits = EnglishLexicon.getSuggestions("teh", 5)
        assertTrue(fuzzyHits.contains("the"))
    }
}
