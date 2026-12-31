"""Tests of the parts of emulator_fonts.py that need no emulator."""

import unittest

import emulator_fonts as fonts


class FontNames(unittest.TestCase):
    def test_are_those_of_the_setting(self):
        names = fonts.font_names(fonts.STRINGS.read_text())
        self.assertEqual(16, len(names))
        self.assertEqual("Phone sans serif", names[0])
        self.assertLessEqual(set(fonts.THEMES.values()), set(names))


if __name__ == "__main__":
    unittest.main()
