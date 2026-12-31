"""Opens Minimal by its icon in the phone's own launcher and makes it the home app from there, on a running emulator.

usage: emulator_icon.py <app-debug.apk> <wallpapers-debug.apk> <output folder>

Writes the same files as emulator_smoke.py. Exits with 1 when an item failed.
"""

import re
import sys
from pathlib import Path

from emulator_smoke import (
    ACTIVITY,
    PACKAGE,
    CheckFailed,
    Smoke,
    clear_error_dialogs,
    find,
    front_package,
    press,
    run_and_report,
    shell,
    tap,
    wait_for,
    wait_for_front,
    wait_until_calm,
)

NAME = "Minimal"
HINT = "Make Minimal your home app"
HOME_APP_ROW = "Home app"
THEMES = ("Ink", "Paper", "Wallpaper", "Aquatic", "Minimal")
HOME_INTENT = "-a android.intent.action.MAIN -c android.intent.category.HOME"


def other_home_apps(answer):
    """The activities in the output of `cmd package query-activities --brief`, without Minimal and Android's stopgap."""
    found = re.findall(r"^\s*([\w.]+/[\w.$]+)\s*$", answer, re.MULTILINE)
    return [activity for activity in found if not activity.startswith((f"{PACKAGE}/", "com.android.settings/"))]


def phone_launcher():
    """The home activity that came with the phone."""
    answer = shell(f"cmd package query-activities --brief {HOME_INTENT}")
    found = other_home_apps(answer)
    if not found:
        raise CheckFailed(f"no launcher but Minimal in: {answer}")
    return found[0]


def open_home_screens(activities):
    """How many home screens of Minimal the output of `dumpsys activity activities` has."""
    return len(set(re.findall(rf"Hist\s+#\d+: ActivityRecord\{{(\S+) u\d+ {re.escape(PACKAGE)}/\.MainActivity", activities)))


def open_from_phone_launcher(smoke, launcher):
    """Finds Minimal in the app list of [launcher], which is the home app, takes a screenshot and opens it."""
    press("KEYCODE_HOME")
    wait_for_front(launcher.partition("/")[0])
    left, top, right, bottom = smoke.dump()[0].bounds
    x, start, end = (left + right) // 2, top + (bottom - top) * 80 // 100, top + (bottom - top) * 25 // 100
    shell(f"input swipe {x} {start} {x} {end} 300")

    def icon():
        nodes = smoke.dump()
        node = find(nodes, NAME)
        if not node:
            shell(f"input swipe {x} {start} {x} {end} 800")
        return node

    wait_for(f"{NAME} in the app list of {launcher}", icon, seconds=90)
    smoke.screenshot("phone-launcher")
    smoke.tap_label(NAME)
    wait_for_front(PACKAGE)


class Icon(Smoke):
    """The way of a new user from the icon to the home app, and back to the phone's launcher."""

    def __init__(self, apk, wallpapers, output):
        super().__init__(apk, wallpapers, output)
        self.launcher = None

    def show_home(self):
        """As in Smoke. While Minimal is not the home app, it starts anew by its icon."""
        if self.is_home_app():
            return super().show_home()
        shell(f"am force-stop {PACKAGE}")
        self.start_by_icon()
        return self.wait_for_bare_home()

    def start_by_icon(self):
        """What a launcher does for a tap on the icon."""
        answer = shell(f"am start -W -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -f 0x10200000 -n {ACTIVITY}")
        wait_for_front(PACKAGE)
        return answer

    def wait_for_launcher(self):
        wait_for_front(self.launcher.partition("/")[0])

    def wait_for_choice(self):
        """Android's page for the home app, or its list of default apps on Android 8.0."""

        def choice():
            nodes = self.dump()
            return front_package() != PACKAGE and (find(nodes, NAME) or find(nodes, HOME_APP_ROW))

        return wait_for("Android's choice of the home app", choice)

    def is_one_home_screen(self):
        return open_home_screens(shell("dumpsys activity activities")) == 1

    def check_no_hint(self):
        if find(self.wait_for_bare_home(), HINT):
            raise CheckFailed(f"“{HINT}” is still there")

    def icon(self):
        self.launcher = phone_launcher()
        # Android 8.0 forgets the home app when another one is installed, and asks at the next press of Home.
        shell(f"cmd package set-home-activity {self.launcher}")
        open_from_phone_launcher(self, self.launcher)
        self.wait_for_label(HINT)
        self.screenshot("opened-by-icon")
        return f"{NAME} is in the app list of {self.launcher}; a tap opens it, with “{HINT}”"

    def ways_out(self):
        for key in ("KEYCODE_BACK", "KEYCODE_HOME"):
            self.start_by_icon()
            self.wait_for_label(HINT)
            press(key)
            self.wait_for_launcher()
        return f"back and Home each lead to {self.launcher}"

    def hint_on(self, theme):
        self.pick_lower_theme(theme)
        self.show_home()
        self.wait_for_label(HINT)
        self.screenshot(f"hint-{theme.lower()}")
        return "the hint is on home; see the screenshot"

    def hint_on_small_phone(self):
        shell("wm size 720x1280; wm density 320; settings put system font_scale 2.0")
        try:
            nodes = self.show_home()
            hint = find(nodes, HINT)
            self.screenshot("hint-small-phone-font-2")
            left, top, right, bottom = hint.bounds if hint else (0, 0, 0, 0)
            if not (0 < left < right < 720 and 0 < top < bottom < 1280):
                raise CheckFailed(f"the hint has the bounds {left}, {top}, {right}, {bottom}")
            tap(hint)
            self.wait_for_choice()
        finally:
            shell("wm size reset; wm density reset; settings put system font_scale 1.0")
        return f"360 x 640 dp, font scale 2.0: the hint is at {left}, {top} to {right}, {bottom} of 720 x 1280, and a tap works"

    def leave_choice(self):
        self.show_home()
        self.tap_label(HINT)
        self.wait_for_choice()
        press("KEYCODE_BACK")
        wait_for_front(PACKAGE)
        self.wait_for_label(HINT)
        return "back from Android's choice without a change leads to Minimal, and the hint is still there"

    def become_home_app(self):
        self.show_home()
        self.tap_label(HINT)
        choice = self.wait_for_choice()
        self.screenshot("android-home-app-choice")
        if choice.text == HOME_APP_ROW:
            tap(choice)
        self.tap_label(NAME)
        wait_for("Minimal as the home app", self.is_home_app)
        for _ in range(3):
            if front_package() == PACKAGE:
                break
            press("KEYCODE_BACK")
        wait_for_front(PACKAGE)
        self.check_no_hint()
        self.screenshot("home-app")
        return "by a tap on the hint and on Minimal in Android's list; the hint is gone right after it"

    def home_and_back(self):
        for key in ("KEYCODE_HOME", "KEYCODE_BACK"):
            press(key)
            wait_for_front(PACKAGE)
            self.check_no_hint()
        self.home_returns()
        wait_for("one home screen", self.is_one_home_screen)
        return "Home and back stay on Minimal, Home returns to it from Android's Settings, and it is open once"

    def icon_as_home_app(self):
        shell("am start -W -a android.settings.SETTINGS")
        self.start_by_icon()
        self.check_no_hint()
        wait_for("one home screen", self.is_one_home_screen)
        return f"opened by its icon as the home app; {self.home_and_back()}"

    def not_in_own_list(self):
        nodes = self.open_drawer("left")
        tap(find(nodes, "Search"))
        shell("input text minim")
        wait_for("the list filtered", lambda: not find(self.dump(), "Settings"))
        if find(self.dump(), NAME):
            raise CheckFailed(f"{NAME} is in its own app list")
        self.screenshot("own-list-search")
        return f"the search for “minim” does not find {NAME}"

    def switch_away(self):
        shell(f"cmd package set-home-activity {self.launcher}")
        wait_for("the phone's launcher as the home app", lambda: not self.is_home_app())
        press("KEYCODE_HOME")
        self.wait_for_launcher()
        self.start_by_icon()
        self.wait_for_label(HINT)
        wait_for("one home screen", self.is_one_home_screen)
        return f"with {self.launcher} as the home app again, the hint is back; {self.ways_out()}"

    def run(self):
        shell("logcat -G 16M")
        wait_until_calm()
        clear_error_dialogs()
        self.check("Install", self.install)
        self.check("Icon in the phone's launcher", self.icon)
        self.check("Back and Home lead out", self.ways_out)
        for theme in THEMES:
            self.check(f"Hint on the theme {theme}", lambda: self.hint_on(theme))
        self.check("Hint on a small phone with large text", self.hint_on_small_phone)
        self.check("Leave Android's choice", self.leave_choice)
        self.check("Make it the home app by the hint", self.become_home_app)
        self.check("Home and back as the home app", self.home_and_back)
        self.check("The icon of the home app", self.icon_as_home_app)
        self.check("Not in its own app list", self.not_in_own_list)
        self.check("Switch back to the phone's launcher", self.switch_away)
        self.check("No crash or ANR", self.no_problems)


def main(arguments):
    if len(arguments) != 3:
        sys.exit(__doc__)
    return run_and_report(Icon(arguments[0], arguments[1], Path(arguments[2])))


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
