"""Tests of the parts of emulator_screens.py that need no emulator."""

import unittest

import emulator_screens as screens


class ScreenSet(unittest.TestCase):
    def test_has_each_size_both_ways_and_the_font_scales(self):
        every = [screen for group in screens.GROUPS.values() for screen in group]
        names = [screen.name for screen in every]
        for group in screens.GROUPS.values():
            self.assertEqual(len({screen.name for screen in group}), len(group))
        for screen in screens.UPRIGHT:
            self.assertLess(screen.width, screen.height)
            self.assertIn(f"{screen.name}-landscape", names)
        self.assertLessEqual({0.85, 1.0, 2.0}, {screen.font_scale for screen in every})

    def test_a_page_fills_its_screen_beside_the_navigation_bar_only(self):
        small = screens.UPRIGHT[0].landscape
        self.assertTrue(screens.fills((0, 0, 1280, 720), small))
        self.assertTrue(screens.fills((0, 0, 1184, 720), small))
        self.assertFalse(screens.fills((0, 0, 720, 1280), small))

    def test_landscape_swaps_the_sides_and_keeps_the_size_in_dp(self):
        self.assertEqual((1280, 720, 320), screens.UPRIGHT[0].landscape[1:4])
        for screen in screens.UPRIGHT:
            turned = screen.landscape
            self.assertLessEqual(turned.width, screens.WIDEST)
            self.assertAlmostEqual(screen.height / screen.density, turned.width / turned.density, delta=0.02)
            self.assertAlmostEqual(screen.width / screen.density, turned.height / turned.density, delta=0.02)


if __name__ == "__main__":
    unittest.main()
