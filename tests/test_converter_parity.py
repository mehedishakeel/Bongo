import sys
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
COMMON_DIR = ROOT / "platforms" / "common"
if str(COMMON_DIR) not in sys.path:
    sys.path.insert(0, str(COMMON_DIR))

import converter


class DesktopParityConverterTests(unittest.TestCase):
    def test_evaluate_inline_math_handles_arithmetic_and_percentages(self):
        self.assertEqual(converter.evaluate_inline_math("=250+18%"), "295")
        self.assertEqual(converter.evaluate_inline_math("=250-10%"), "225")
        self.assertEqual(converter.evaluate_inline_math("=(45+15)*2"), "120")
        self.assertEqual(converter.evaluate_inline_math("=১২৫০/৫"), "250")
        self.assertIsNone(converter.evaluate_inline_math("=10/0"))
        self.assertIsNone(converter.evaluate_inline_math("=__import__('os').system('ls')"))

    def test_extract_clipboard_entities_offline(self):
        sample = "Your OTP is 482910. Visit https://getbongo.app or email support@getbongo.app, call +8801712345678, pay ৳1,250.50"
        entities = converter.extract_clipboard_entities(sample)
        self.assertIn("482910", entities["otps"])
        self.assertEqual(entities["urls"], ["https://getbongo.app"])
        self.assertEqual(entities["emails"], ["support@getbongo.app"])
        self.assertEqual(entities["phones"], ["+8801712345678"])
        self.assertEqual(entities["amounts"], ["৳1,250.50"])

    def test_convert_probhat_matches_fixed_keymap(self):
        self.assertEqual(converter.convert_probhat("k"), "ক")
        self.assertEqual(converter.convert_probhat("K"), "খ")
        self.assertEqual(converter.convert_probhat("ki"), "কি")
        self.assertEqual(converter.convert_probhat("."), "।")

    def test_augment_candidates_preserves_phonetic_first_and_adds_english_or_math(self):
        math_cands = converter.augment_candidates("=40+2", ["=৪০+২"], limit=5, layout=0)
        self.assertEqual(math_cands[0], "42")

        eng_cands = converter.augment_candidates("meet", ["মীট", "মিট"], limit=5, layout=0)
        self.assertEqual(eng_cands[0], "মীট")
        self.assertIn("meeting", eng_cands)


if __name__ == "__main__":
    unittest.main()
