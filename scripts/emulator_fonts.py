"""Tries the Font setting, with every font and on several themes, on a running Android emulator.

usage: emulator_fonts.py <app-debug.apk> <wallpapers-debug.apk> <output folder> <themes or screens>

Writes the same files as emulator_smoke.py. Exits with 1 when an item failed.
"""

import re
import sys
from pathlib import Path

from emulator_smoke import PACKAGE, adb_bytes, find, raw_screen, run_and_report, shell, wait_for
from emulator_screens import GROUPS, Screens

STRINGS = Path(__file__).parent.parent / "app/src/main/res/values/strings.xml"
OPTION = "Font"
OWN = "Theme default"
THEMES = {"Paper": "Playfair Display", "Ink": "Special Elite", "Wallpaper": "Caveat", "Jellyfish": "Orbitron"}

# The widest font and the narrowest one.
EXTREMES = ("Orbitron", "Caveat")
# The screens of each part of the test; the themes are tried on the emulator's own.
PARTS = {"themes": (), "screens": GROUPS["font-scales"]}


def font_names(strings):
    """The names in the Font setting, from the app's texts, those of the phone first."""
    names = dict(re.findall(r'<string name="(font_\w+)"[^>]*>([^<]+)</string>', strings))
    return [name for key, name in names.items() if key not in ("font_smaller", "font_larger", "font_percent")]


class Fonts(Screens):
    font = OWN

    def pick_font(self, name):
        self.open_home_menu("Settings")
        self.wait_for_label("Background")
        self.open_list(f"{OPTION}: {self.font}")
        self.scroll_in_list(name)
        self.tap_label(name)
        self.wait_for_label(f"{OPTION}: {name}")
        self.font = name

    def scroll_in_list(self, name):
        """Scrolls the open list down until [name] is in it."""

        def look():
            nodes = self.dump()
            if not find(nodes, name):
                left, top, right, bottom = nodes[0].bounds
                x, height = (left + right) // 2, bottom - top
                shell(f"input swipe {x} {top + height * 65 // 100} {x} {top + height * 35 // 100} 800")
            return find(nodes, name)

        wait_for(f"“{name}” in the list", look, seconds=60)

    def list_of_fonts(self):
        adb_bytes("install", "-r", self.wallpapers, timeout=300)
        self.open_home_menu("Settings")
        self.wait_for_label("Background")
        self.open_list(f"{OPTION}: {OWN}")
        self.screenshot("font-list-top")
        names = font_names(STRINGS.read_text())
        self.scroll_in_list(names[-1])
        self.screenshot("font-list-end")
        return f"{len(names)} fonts; screenshots of both ends of the list"

    def with_font(self, name):
        self.show_home()
        before = raw_screen()
        self.pick_font(name)
        self.show_home()
        # The default theme has this font already.
        if name != "Phone sans serif":
            wait_for(f"home in {name}", lambda: raw_screen() != before)
        file = name.lower().replace(" ", "-")
        self.screenshot(f"font-{file}-home")
        self.open_drawer()
        self.screenshot(f"font-{file}-app-list")
        return "picked in Settings, where its name shows; screenshots of home and the app list"

    def on_theme(self, theme, font):
        self.pick_lower_theme(theme)
        self.pick_font(font)
        self.check_pages(f"{theme.lower()}-{font.lower().replace(' ', '-')}", lambda raw: True)
        return f"screenshots of every page in {font}"

    def kept(self):
        shell(f"am force-stop {PACKAGE}")
        self.open_home_menu("Settings")
        self.wait_for_label(f"{OPTION}: {self.font}")
        return f"after a force stop, Settings still names {self.font}"

    def in_backup(self):
        font = self.font
        self.export_backup()
        self.pick_font(OWN)
        self.restore_backup()
        self.open_home_menu("Settings")
        self.wait_for_label(f"{OPTION}: {font}")
        self.font = font
        return f"exported, {OWN} picked, restored: Settings names {font} again"

    def on_other_screen(self, screen, font):
        self.set_screen(screen)
        self.pick_font(font)
        pages = self.check_pages(f"{screen.name}-{font.lower().replace(' ', '-')}", lambda raw: True)
        return f"{font} on {screen.name}: screenshots of {pages}"

    def run(self):
        self.set_up()
        self.check("Add a favorite", self.add_favorite)
        if self.screens:
            self.check_screens()
        else:
            self.check_themes()
        self.check("No crash or ANR", self.no_problems)

    def check_themes(self):
        self.check("List of fonts", self.list_of_fonts)
        for name in font_names(STRINGS.read_text()):
            self.check(f"Font {name}", lambda: self.with_font(name))
        for theme, font in THEMES.items():
            self.check(f"Theme {theme} in {font}", lambda: self.on_theme(theme, font))
        self.check("Font kept after a force stop", self.kept)
        self.check("Backup keeps the font", self.in_backup)

    def check_screens(self):
        for screen in self.screens:
            for font in EXTREMES:
                self.check(f"{font} on {screen.name}", lambda: self.on_other_screen(screen, font))


def main(arguments):
    if len(arguments) != 4 or arguments[3] not in PARTS:
        sys.exit(__doc__)
    return run_and_report(Fonts(arguments[0], arguments[1], Path(arguments[2]), PARTS[arguments[3]]))


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
