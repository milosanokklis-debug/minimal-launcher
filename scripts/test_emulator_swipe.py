"""Tests of the parts of emulator_swipe.py that need no emulator."""

import unittest

import emulator_swipe as swipe


class Cameras(unittest.TestCase):
    def test_are_the_packages_that_answer(self):
        answer = """2 activities found:
  Activity #0:
    priority=0 preferredOrder=0 match=0x108000 specificIndex=-1 isDefault=true
    com.android.camera2/com.android.camera.CameraLauncher
  Activity #1:
    priority=0 preferredOrder=0 match=0x108000 specificIndex=-1 isDefault=true
    org.example.camera/.Main
"""
        self.assertEqual(["com.android.camera2", "org.example.camera"], swipe.packages_of(answer))
        self.assertEqual([], swipe.packages_of("No activities found"))


if __name__ == "__main__":
    unittest.main()
