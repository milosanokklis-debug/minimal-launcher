"""Tests of the parts of emulator_icon.py that need no emulator."""

import unittest

import emulator_icon as icon

HOME_APPS = """3 activities found:
  Activity #0:
    priority=0 preferredOrder=0 match=0x108000 specificIndex=-1 isDefault=true
    dev.milo.minimal/.MainActivity
  Activity #1:
    priority=0 preferredOrder=0 match=0x108000 specificIndex=-1 isDefault=true
    com.google.android.apps.nexuslauncher/.NexusLauncherActivity
  Activity #2:
    priority=-1000 preferredOrder=0 match=0x108000 specificIndex=-1 isDefault=true
    com.android.settings/.FallbackHome
"""

ACTIVITIES = """
    * Hist  #0: ActivityRecord{1a2b3c u0 dev.milo.minimal/.MainActivity t12}
      mActivityComponent=dev.milo.minimal/.MainActivity
    * Hist #0: ActivityRecord{4d5e6f u0 dev.milo.minimal/.MainActivity t9}
    * Hist #0: ActivityRecord{777777 u0 com.android.settings/.Settings t8}
"""


class HomeApps(unittest.TestCase):
    def test_only_the_launcher_of_the_phone(self):
        self.assertEqual(
            icon.other_home_apps(HOME_APPS), ["com.google.android.apps.nexuslauncher/.NexusLauncherActivity"]
        )


class HomeScreens(unittest.TestCase):
    def test_counts_each_open_one_once(self):
        self.assertEqual(icon.open_home_screens(ACTIVITIES + ACTIVITIES), 2)


if __name__ == "__main__":
    unittest.main()
