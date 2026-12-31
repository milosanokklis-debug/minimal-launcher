"""Tries the swipes down and up and the Settings page on a running Android emulator.

usage: emulator_gestures.py <app-debug.apk> <wallpapers-debug.apk> <output folder> <normal or small>

Writes the same files as emulator_smoke.py. Exits with 1 when an item failed.
"""

import re
import sys
import time
from pathlib import Path

from emulator_screens import Screen, Screens
from emulator_smoke import (
    ANIMATION,
    FOLDER_APPS,
    PACKAGE,
    CheckFailed,
    adb_bytes,
    front_package,
    run_and_report,
    shell,
    wait_for,
    wait_for_front,
)
from emulator_swipe import TEST_APP, TEST_PACKAGE

DOWN = "Swipe down opens"
UP = "Swipe up opens"
NOTE = "Starting at the top of the screen: still notifications"
SCREENS = {
    "normal": Screen("normal-phone", 1080, 2400, 420),
    "small": Screen("small-phone-font-2.0", 720, 1280, 320, 2.0),
}
THEMES = ("Paper", "Wallpaper", "Jellyfish", "Minimal")
# Parts of the screen's height: both sides of the line at a quarter of it, where the shade ends and the app begins.
FROM_TOP = (0.2, 0.7)
FROM_BELOW = (0.3, 0.7)
UPWARD = (0.7, 0.3)


def shade_is_open(windows):
    """Whether the notification shade has the focus, in the output of `dumpsys window`. Android 8 calls it StatusBar."""
    return bool(re.search(r"mCurrentFocus=Window\{[^}]*\b(StatusBar|NotificationShade)\}", windows))


class Gestures(Screens):
    other = None

    def swipe(self, part):
        """Swipes along the middle of the bare home screen between two parts of its height."""
        left, top, right, bottom = self.show_home()[0].bounds
        x = (left + right) // 2
        start, end = (round(top + (bottom - top) * share) for share in part)
        shell(f"input swipe {x} {start} {x} {end} 1000")

    def wait_for_shade(self, name=None):
        wait_for("the notifications", lambda: shade_is_open(shell("dumpsys window")))
        if name:
            time.sleep(ANIMATION)
            self.screenshot(name)
        shell("cmd statusbar collapse")
        wait_for("the notifications closed", lambda: not shade_is_open(shell("dumpsys window")))

    def choose_for(self, option, current, app, name):
        """Picks [app] for the swipe [option], which has [current]; Settings then names it as [name]."""
        self.open_home_menu("Settings")
        self.wait_for_label("Gestures")
        self.open_list(f"{option}: {current}")
        self.scroll_to(app)
        self.tap_label(app)
        self.scroll_to(f"{option}: {name}")

    def show_on(self, screen):
        self.set_screen(screen)
        self.screenshot(f"{screen.name}-home")
        return f"{screen.width} x {screen.height} pixels, density {screen.density}, font scale {screen.font_scale}"

    def nothing_chosen(self):
        for part in (FROM_TOP, FROM_BELOW):
            self.swipe(part)
            self.wait_for_shade()
        self.swipe(UPWARD)
        time.sleep(ANIMATION)
        if front_package() != PACKAGE or shade_is_open(shell("dumpsys window")):
            raise CheckFailed("the swipe up opened something")
        self.wait_for_bare_home()
        return "down opens the notifications from 20% and from 30% of the height; up does nothing"

    def opens_apps(self, screen):
        adb_bytes("install", "-r", self.wallpapers, timeout=300)
        other = self.other = self.first_present(self.open_drawer(), FOLDER_APPS)
        self.choose_for(DOWN, "Notifications", TEST_APP, TEST_APP)
        self.scroll_to(NOTE)
        self.choose_for(UP, "Nothing", other, other)
        self.screenshot(f"{screen.name}-gestures-chosen")
        self.swipe(FROM_BELOW)
        wait_for_front(TEST_PACKAGE)
        self.swipe(FROM_TOP)
        self.wait_for_shade(f"{screen.name}-shade-from-the-top")
        self.swipe(UPWARD)
        wait_for("the app for the swipe up", lambda: front_package() not in (None, PACKAGE, TEST_PACKAGE))
        shell(f"am force-stop {PACKAGE}")
        self.swipe(FROM_BELOW)
        wait_for_front(TEST_PACKAGE)
        return (
            f"{TEST_APP} for down and {other} for up: down opens it from 30% of the height, also after a force stop, and the "
            f"notifications from 20%; up opens {other}"
        )

    def app_gone_and_cleared(self, screen):
        adb_bytes("uninstall", TEST_PACKAGE)
        self.swipe(FROM_BELOW)
        self.wait_for_message(f"{screen.name}-down-app-gone")
        self.choose_for(DOWN, "App not installed", "Notifications (default)", "Notifications")
        self.choose_for(UP, self.other, "Nothing (default)", "Nothing")
        self.swipe(FROM_BELOW)
        self.wait_for_shade()
        self.swipe(UPWARD)
        time.sleep(ANIMATION)
        self.wait_for_bare_home()
        return "uninstalled: a message; both cleared in Settings: down opens the notifications again, up nothing"

    def settings_page(self, screen, theme):
        self.pick_lower_theme(theme)
        self.open_home_menu("Settings")
        self.wait_for_label("Gestures")
        self.screenshot(f"{screen.name}-settings-{theme.lower()}")
        for part, label in enumerate(("Text color", "Import theme", "Export backup"), 2):
            self.scroll_to(label)
            self.screenshot(f"{screen.name}-settings-{theme.lower()}-{part}")
        # The last row cannot go as far up as scroll_to wants it.
        x = screen.width // 2
        for _ in range(3):
            shell(f"input swipe {x} {screen.height * 7 // 10} {x} {screen.height * 3 // 10} 500")
        self.wait_for_label("Check once a day")
        self.wait_for_label("Show font licences")
        self.screenshot(f"{screen.name}-settings-{theme.lower()}-end")
        return "all groups can be reached"

    def run(self):
        self.set_up()
        for screen in self.screens:
            name = screen.name
            self.check(f"Screen {name}", lambda: self.show_on(screen))
            self.check(f"No apps chosen, {name}", self.nothing_chosen)
            self.check(f"Apps chosen, {name}", lambda: self.opens_apps(screen))
            self.check(f"App gone and choices cleared, {name}", lambda: self.app_gone_and_cleared(screen))
            for theme in THEMES:
                self.check(f"Settings with {theme}, {name}", lambda: self.settings_page(screen, theme))
        self.check("No crash or ANR", self.no_problems)


def main(arguments):
    if len(arguments) != 4 or arguments[3] not in SCREENS:
        sys.exit(__doc__)
    apk, wallpapers, output, screen = arguments
    return run_and_report(Gestures(apk, wallpapers, Path(output), (SCREENS[screen],)))


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
