"""Tries the swipe to the left, which opens the camera or a chosen app, on a running Android emulator.

usage: emulator_swipe.py <app-debug.apk> <wallpapers-debug.apk> <output folder>

Writes the same files as emulator_smoke.py. Exits with 1 when an item failed.
"""

import re
import sys
import time
from pathlib import Path

from emulator_smoke import (
    PACKAGE,
    CheckFailed,
    Smoke,
    adb_bytes,
    clear_error_dialogs,
    find,
    front_package,
    navigation,
    run_and_report,
    shell,
    swipe_sideways,
    tap,
    wait_for,
    wait_for_front,
    wait_until_calm,
)

TEST_APP = "Another test app"
TEST_PACKAGE = f"{PACKAGE}.wallpapers"
OPTION = "Swipe left opens"
CAMERA = "Camera (default)"
BACKUP_FILE = "minimal-backup.json"
# So that the first start of the camera app asks nothing. It may not want all of them.
CAMERA_PERMISSIONS = ("CAMERA", "RECORD_AUDIO", "ACCESS_FINE_LOCATION", "ACCESS_COARSE_LOCATION", "WRITE_EXTERNAL_STORAGE")
# How long, in seconds, a window that has just opened may still fade in.
ANIMATION = 1


def packages_of(activities):
    """The packages in the output of `cmd package query-activities --brief`."""
    return sorted(set(re.findall(r"^\s*([\w.]+)/", activities, re.MULTILINE)))


def button(nodes, name):
    """The node whose text is [name] in any case, as Android versions write their buttons differently."""
    return next((node for node in nodes if node.text.lower() == name.lower()), None)


class Swipe(Smoke):
    cameras = ()

    def swipe_left(self, from_edge=False):
        left, right, y = self.edge_places() if from_edge else self.middle_places()
        swipe_sideways(right, left, y)

    def wait_for_camera(self):
        wait_for("the camera app in front", lambda: front_package() in self.cameras)

    def opens_camera(self):
        self.cameras = packages_of(shell("cmd package query-activities --brief -a android.media.action.STILL_IMAGE_CAMERA"))
        if not self.cameras:
            raise CheckFailed("the emulator image has no camera app")
        for package in self.cameras:
            for permission in CAMERA_PERMISSIONS:
                shell(f"pm grant {package} android.permission.{permission} 2>/dev/null || true")
        for from_edge in (True, False, False):
            self.swipe_left(from_edge)
            self.wait_for_camera()
        time.sleep(ANIMATION)
        self.screenshot("swipe-camera")
        return f"nothing chosen; 3 of 3 slow swipes, one from the right edge, open {front_package()}, {navigation()}"

    def open_option(self, name):
        """Goes to the swipe's app in Settings, which has to be [name], and returns the nodes of the page."""
        self.open_home_menu("Settings")
        self.wait_for_label("Font size")
        self.scroll_to(f"{OPTION}: {name}")
        return self.dump()

    def open_list(self, option):
        """Taps [option] in Settings, which has to be open, until its list shows."""

        def is_open():
            if find(self.dump(), "Cancel"):
                return True
            # The note about an update comes late to Settings and moves the option: the tap may miss it.
            self.scroll_to(option)
            self.tap_label(option)
            time.sleep(ANIMATION)
            return find(self.dump(), "Cancel")

        wait_for(f"the list of “{option}”", is_open, seconds=60)

    def choose_app(self, current, app):
        self.open_option(current)
        self.open_list(f"{OPTION}: {current}")
        self.wait_for_label(CAMERA)
        self.screenshot("swipe-app-list")
        self.scroll_to(app)
        self.tap_label(app)
        self.wait_for_label(f"{OPTION}: {'Camera' if app == CAMERA else app}")

    def opens_chosen_app(self):
        adb_bytes("install", "-r", self.wallpapers, timeout=300)
        self.choose_app("Camera", TEST_APP)
        self.screenshot("swipe-app-chosen")
        self.swipe_left()
        wait_for_front(TEST_PACKAGE)
        shell(f"am force-stop {PACKAGE}")
        self.swipe_left()
        wait_for_front(TEST_PACKAGE)
        return f"{TEST_APP} chosen in Settings; the swipe opens it, also after a force stop"

    def tap_button(self, name):
        tap(wait_for(f"“{name}” on screen", lambda: button(self.dump(), name)))

    def export_backup(self):
        self.open_home_menu("Settings")
        self.scroll_to("Export backup")
        self.tap_label("Export backup")
        self.tap_button("Save")
        wait_for_front(PACKAGE)

    def restore_backup(self):
        self.open_home_menu("Settings")
        self.scroll_to("Restore backup")
        self.tap_label("Restore backup")
        self.tap_label(BACKUP_FILE)
        self.tap_label("Restore")
        self.wait_for_label("Backup restored")
        self.tap_label("Done")

    def backup_keeps_app(self):
        self.export_backup()
        self.choose_app(TEST_APP, CAMERA)
        self.restore_backup()
        self.open_option(TEST_APP)
        return f"exported, Camera chosen, restored: Settings names {TEST_APP} again"

    def wait_for_message(self, name):
        wait_for("a message on screen", lambda: re.search(r"Window #\d+ .*Toast", shell("dumpsys window windows")), seconds=5)
        time.sleep(ANIMATION)
        self.screenshot(name)
        if front_package() != PACKAGE:
            raise CheckFailed(f"{front_package()} is in front")

    def says_app_is_gone(self):
        adb_bytes("uninstall", TEST_PACKAGE)
        self.swipe_left()
        self.wait_for_message("swipe-app-gone")
        self.choose_app("App not installed", CAMERA)
        self.swipe_left()
        self.wait_for_camera()
        return "uninstalled: the swipe shows a message on home; Settings says “App not installed”, and Camera chosen there opens"

    def says_no_camera(self):
        for package in self.cameras:
            shell(f"pm disable-user --user 0 {package}")
        try:
            self.swipe_left()
            self.wait_for_message("swipe-no-camera")
        finally:
            for package in self.cameras:
                shell(f"pm enable {package}")
        return f"with {' and '.join(self.cameras)} disabled, the swipe shows a message on home"

    def set_up(self):
        shell("logcat -G 16M")
        wait_until_calm()
        clear_error_dialogs()
        self.check("Install", self.install)
        self.check("Start", self.start)
        self.check("Set as home app", self.become_home_app)
        self.check("Swipe left opens the camera", self.opens_camera)

    def run(self):
        self.set_up()
        self.check("Swipe left opens a chosen app", self.opens_chosen_app)
        self.check("Backup keeps the chosen app", self.backup_keeps_app)
        self.check("Chosen app uninstalled", self.says_app_is_gone)
        self.check("No camera app", self.says_no_camera)
        self.check("No crash or ANR", self.no_problems)


def main(arguments):
    if len(arguments) != 3:
        sys.exit(__doc__)
    return run_and_report(Swipe(arguments[0], arguments[1], Path(arguments[2])))


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
