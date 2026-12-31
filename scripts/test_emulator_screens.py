"""Tests of the parts of emulator_screens.py that need no emulator."""

import unittest

import emulator_screens as screens


class ScreenSet(unittest.TestCase):
    def test_has_each_size_both_ways_and_the_font_scales(self):
        every = [screen for group in screens.GROUPS.values() for screen in group]
        names = [screen.name for screen in every]
        self.assertEqual(len(set(names)), len(names))
        for screen in screens.UPRIGHT:
            self.assertLess(screen.width, screen.height)
            self.assertIn(f"{screen.name}-landscape", names)
        self.assertLessEqual({0.85, 1.0, 2.0}, {screen.font_scale for screen in every})

    def test_a_page_fills_its_screen_beside_the_navigation_bar_only(self):
        small = screens.UPRIGHT[0].landscape
        self.assertTrue(screens.fills((0, 0, 1280, 720), small))
        self.assertTrue(screens.fills((0, 0, 1184, 720), small))
        self.assertFalse(screens.fills((0, 0, 720, 1280), small))

    def test_landscape_swaps_the_sides(self):
        self.assertEqual((1280, 720), screens.UPRIGHT[0].landscape[1:3])


if __name__ == "__main__":
    unittest.main()
