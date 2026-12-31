"""Tests of the parts of emulator_gestures.py that need no emulator."""

import unittest

import emulator_gestures as gestures


class Shade(unittest.TestCase):
    def test_is_open_when_it_has_the_focus(self):
        for window in ("Window{a1 u0 StatusBar}", "Window{b2 u0 NotificationShade}"):
            self.assertTrue(gestures.shade_is_open(f"  mCurrentFocus={window}\n"))

    def test_is_closed_when_an_app_has_the_focus(self):
        windows = """  Window #2 Window{b2 u0 NotificationShade}:
  mCurrentFocus=Window{c3 u0 dev.milo.minimal/dev.milo.minimal.MainActivity}
"""
        self.assertFalse(gestures.shade_is_open(windows))


if __name__ == "__main__":
    unittest.main()
