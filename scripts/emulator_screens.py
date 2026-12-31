"""Tries Minimal on many screen sizes and system font sizes on a running Android emulator.

usage: emulator_screens.py <app-debug.apk> <wallpapers-debug.apk> <output folder> <small, upright, landscape or font-scales>

Writes the same files as emulator_smoke.py. Exits with 1 when an item failed.
"""

import sys
from itertools import cycle
from pathlib import Path
from typing import NamedTuple

from emulator_smoke import (
    TEXT_COLORS,
    find,
    press,
    raw_screen,
    run_and_report,
    shell,
    shows_art,
    shows_text_in,
    theme_background,
    wait_for,
)
from emulator_swipe import CAMERA, OPTION, Swipe


# Android 8 makes a screen at most twice as wide as the real one, which has 1080 pixels.
WIDEST = 2160
# The emulator's apps do not fit on a screen of at most this height in dp.
SURELY_SCROLLS = 640


class Screen(NamedTuple):
    name: str
    width: int
    height: int
    density: int
    font_scale: float = 1.0

    @property
    def landscape(self):
        """The same size in dp on its side, with fewer pixels where it would be wider than [WIDEST]."""
        scale = min(1, WIDEST / self.height)
        return self._replace(
            name=f"{self.name}-landscape",
            width=round(self.height * scale),
            height=round(self.width * scale),
            density=round(self.density * scale),
        )


UPRIGHT = (
    Screen("small-phone", 720, 1280, 320),
    Screen("tall-phone", 1080, 2640, 420),
    Screen("wide-phone", 1440, 2560, 480),
    Screen("fold-closed", 904, 2316, 420),
    Screen("fold-open", 1812, 2176, 420),
    Screen("tablet", 1600, 2560, 320),
)
GROUPS = {
    "small": (UPRIGHT[0], UPRIGHT[0]._replace(name="small-phone-font-2.0", font_scale=2.0)),
    "upright": UPRIGHT,
    "landscape": tuple(screen.landscape for screen in UPRIGHT),
    "font-scales": tuple(
        screen._replace(name=f"{screen.name}-font-{scale}", font_scale=scale)
        for screen in (UPRIGHT[0], UPRIGHT[0].landscape, UPRIGHT[-1])
        for scale in (0.85, 2.0)
    ),
}


def fills(bounds, screen):
    """Whether a page with [bounds] is as large as [screen], except for the bars that Android may keep free of it."""
    left, top, right, bottom = bounds
    return all(0.8 * size <= shown <= size for shown, size in ((right - left, screen.width), (bottom - top, screen.height)))


class Screens(Swipe):
    def __init__(self, apk, wallpapers, output, screens):
        super().__init__(apk, wallpapers, output)
        self.screens = screens

    def set_screen(self, screen):
        # Settings that are open while the size changes keep their scroll position for the next time.
        self.show_home()
        shell(f"wm size {screen.width}x{screen.height}")
        shell(f"wm density {screen.density}")
        shell(f"settings put system font_scale {screen.font_scale}")

        def is_drawn():
            # Android drops the key while it still changes the page to the new size.
            press("KEYCODE_HOME")
            nodes = self.dump()
            return find(nodes, "All apps") and fills(nodes[0].bounds, screen)

        wait_for(f"home on {screen.width}x{screen.height}", is_drawn, seconds=60)

    def slide_along_the_letters(self, screen):
        """Slides down the letters at the right of the open app list and returns what that did."""
        if screen.height * 160 // screen.density > SURELY_SCROLLS:
            return "which may fit without scrolling"

        def names(nodes):
            return [node.text for node in nodes if len(node.text) > 1]

        nodes = self.dump()
        left, top, right, bottom = nodes[0].bounds
        height = bottom - top
        # Android 8 still reports the old width of the navigation bar here, so this stays 20 dp away from it.
        x = right - 20 * screen.density // 160
        shell(f"input swipe {x} {top + height * 40 // 100} {x} {top + height * 85 // 100} 2000")
        wait_for("other apps after a slide along the letters", lambda: names(self.dump()) != names(nodes))
        self.wait_for_label("Search")
        self.screenshot(f"{screen.name}-letters")
        return "a slide along the letters scrolls them"

    def on_screen(self, screen):
        """Tries both swipes and the choice of the app on [screen]."""
        self.set_screen(screen)
        self.screenshot(f"{screen.name}-home")
        self.open_drawer()
        self.screenshot(f"{screen.name}-app-list")
        letters = self.slide_along_the_letters(screen)
        self.swipe_right()
        self.wait_for_camera()
        self.open_option("Camera")
        self.screenshot(f"{screen.name}-settings")
        self.open_list(f"{OPTION}: Camera")
        self.wait_for_label(CAMERA)
        self.screenshot(f"{screen.name}-swipe-app-list")
        self.tap_label("Cancel")
        size = f"{screen.width * 160 // screen.density} x {screen.height * 160 // screen.density} dp, font scale {screen.font_scale}"
        return f"{size}: swipe left opens all apps, {letters}, swipe right the camera; Settings reaches the choice of the app"

    def on_jellyfish(self, screen):
        """Picks the theme with a drawing on [screen], which has to fill it."""
        self.pick_lower_theme("Jellyfish")
        self.screenshot(f"{screen.name}-jellyfish-themes")
        self.show_home()
        size = screen.width, screen.height
        water = theme_background("Jellyfish")
        wait_for("the drawing at all four sides of home", lambda: shows_art(raw_screen(), water, size))
        self.screenshot(f"{screen.name}-jellyfish-home")
        self.open_drawer()
        self.screenshot(f"{screen.name}-jellyfish-app-list")
        return "the drawing is at all four sides of home"

    def on_wallpaper(self, screen, color):
        """Picks the Wallpaper theme and a text color for it on [screen]."""
        self.pick_lower_theme("Wallpaper")
        self.pick_text_color(color)
        self.screenshot(f"{screen.name}-wallpaper-text-color")
        self.show_home()
        wait_for(f"{color} text on home", lambda: shows_text_in(raw_screen(), TEXT_COLORS[color]))
        self.screenshot(f"{screen.name}-wallpaper-home")
        self.open_drawer()
        self.screenshot(f"{screen.name}-wallpaper-app-list")
        return f"picked in Themes, with the text color {color} below it, which home has"

    def run(self):
        self.set_up()
        for screen, color in zip(self.screens, cycle(TEXT_COLORS)):
            self.check(f"Screen {screen.name}", lambda: self.on_screen(screen))
            self.check(f"Wallpaper theme on {screen.name}", lambda: self.on_wallpaper(screen, color))
            self.check(f"Jellyfish theme on {screen.name}", lambda: self.on_jellyfish(screen))
        self.check("No crash or ANR", self.no_problems)


def main(arguments):
    if len(arguments) != 4 or arguments[3] not in GROUPS:
        sys.exit(__doc__)
    apk, wallpapers, output, group = arguments
    return run_and_report(Screens(apk, wallpapers, Path(output), GROUPS[group]))


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
