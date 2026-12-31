"""Tests of the parts of emulator_published.py that need no emulator."""

import unittest

import emulator_published as published


class Versions(unittest.TestCase):
    def test_a_release_tag_gives_its_version_code(self):
        self.assertEqual(published.version_code("v0.1.288"), 288)

    def test_anything_else_is_refused(self):
        for tag in ("", "288", "v0.1.288/../../x", "v0.1.288\n", "releases"):
            with self.subTest(tag), self.assertRaisesRegex(SystemExit, "no release tag"):
                published.version_code(tag)

    def test_there_must_be_a_newer_release(self):
        published.check_order(288, 289)
        for newest in (287, 288):
            with self.subTest(newest), self.assertRaisesRegex(SystemExit, "no update from v0.1.288"):
                published.check_order(288, newest)


if __name__ == "__main__":
    unittest.main()
