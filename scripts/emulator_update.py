"""Updates Minimal from inside the app on a running Android emulator, with releases served from this computer.

usage: emulator_update.py <folder with the APKs> <output folder>

The folder holds lower.apk and higher.apk, signed with one key, and other-key.apk, signed with another. All are release
builds with -PupdateUrl=http://10.0.2.2:8099/latest. Writes the same files as emulator_smoke.py. Exits with 1 when an
item failed.
"""

import json
import re
import sys
import threading
import time
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path

from emulator_icon import open_from_phone_launcher, phone_launcher
from emulator_smoke import (
    ACTIVITY,
    FAVORITES,
    FOLDER,
    FOLDER_APPS,
    PACKAGE,
    CheckFailed,
    NotTestable,
    Smoke,
    clear_error_dialogs,
    find,
    front_package,
    is_chosen,
    long_press,
    press,
    run_and_report,
    shell,
    swipe_sideways,
    tap,
    wait_for,
    wait_for_front,
    wait_until_calm,
)
from emulator_swipe import OPTION

PORT = 8099
BUTTON = "Update Minimal"
# v0.1.288, the first release, still has these two buttons instead.
OLD_BUTTONS = ("Check for updates", "Download and install")
LOOK = ("Text color: Blue",)
# Older versions could replace the alignment of the theme. The choice has no effect in newer ones.
OLD_ALIGNMENT = "Alignment: Center"
NEW_NAME = "Renamed"
# v0.1.364, the first release with this choice, names it after the other direction.
FIRST_WITH_SWIPE_APP = 364
OLD_OPTION = "Swipe left opens"
# The first release whose app list comes from the right. In v0.1.364 it came from the left only, before that from either side.
FIRST_WITH_LIST_AT_THE_RIGHT = 384
LOWER, HIGHER, OTHER_KEY = 1001, 1002, 1003


class Releases:
    """Answers like GitHub's API with one release, whose APK and versionCode can be changed.

    While [stalls] is set, an APK stops halfway and its connection stays open."""

    def __init__(self, port=PORT):
        self.apk = b""
        self.version_code = 0
        self.checks = 0
        self.stalls = threading.Event()
        self.resumed = threading.Event()
        releases = self

        class Handler(BaseHTTPRequestHandler):
            def do_GET(self):
                releases.answer(self)

        self.server = ThreadingHTTPServer(("127.0.0.1", port), Handler)
        threading.Thread(target=self.server.serve_forever, daemon=True).start()

    def publish(self, apk, version_code):
        self.apk, self.version_code = apk, version_code

    def answer(self, request):
        if request.path == "/latest":
            self.checks += 1
            asset = {
                "name": "minimal.apk",
                "size": len(self.apk),
                "browser_download_url": f"http://10.0.2.2:{PORT}/minimal.apk",
            }
            body = json.dumps({"tag_name": f"v0.1.{self.version_code}", "assets": [asset]}).encode()
        elif request.path == "/minimal.apk":
            body = self.apk
        else:
            request.send_error(404)
            return
        request.send_response(200)
        request.send_header("Content-Length", str(len(body)))
        request.end_headers()
        if request.path == "/minimal.apk" and self.stalls.is_set():
            request.wfile.write(body[: len(body) // 2])
            self.resumed.wait(120)
            return
        request.wfile.write(body)


def installed_version(dumpsys):
    """The versionCode in the output of `dumpsys package`."""
    match = re.search(r"versionCode=(\d+)", dumpsys)
    if not match:
        raise CheckFailed("Minimal is not installed")
    return int(match[1])


def install_button(nodes):
    """The button that goes on in Android's installer, or None. Older versions write it in capitals."""
    return next((node for node in nodes if node.text.lower() in ("install", "update")), None)


def says(nodes, part):
    """Whether a text on screen contains [part]."""
    return any(part in node.text for node in nodes)


def old_drawer_swipe(nodes):
    """Where a swipe that opens the app list of an old version starts and ends on home, and its height."""
    left, top, _, bottom = min(node.bounds for node in nodes if node.description == "All apps")
    return left + 5, max(node.bounds[2] for node in nodes) - 5, top + (bottom - top) * 66 // 100


class InAppUpdate(Smoke):
    """The steps of an update from inside the app, from the versionCode [lower] to [higher]."""

    def __init__(self, apk, output, lower, higher):
        super().__init__(apk, None, output)
        self.lower = lower
        self.swipe_package = None
        self.higher = higher
        self.hidden_app = None

    def version(self):
        return installed_version(shell(f"dumpsys package {PACKAGE}"))

    def open_drawer(self):
        """Swipes in from the edge that the app list of the installed version comes from."""
        if self.version() >= FIRST_WITH_LIST_AT_THE_RIGHT:
            return super().open_drawer()
        start, end, y = old_drawer_swipe(self.show_home())
        swipe_sideways(start, end, y)
        self.wait_for_label("Search")
        return self.dump()

    def scroll_to(self, *labels):
        """Scrolls down in Settings to the first of [labels] that is there."""

        def look():
            nodes = self.dump()
            node = next(filter(None, (find(nodes, label) for label in labels)), None)
            if not node:
                shell("input swipe 540 1600 540 800 500")
            return node

        return wait_for(f"“{'” or “'.join(labels)}” in Settings", look, seconds=90)

    def open_updates(self):
        self.open_home_menu("Settings")
        self.wait_for_label("Font size")
        self.scroll_to("Check once a day")

    def start_update(self):
        """Starts the update in Settings and returns how many taps that took."""
        button = self.scroll_to(BUTTON, OLD_BUTTONS[0])
        tap(button)
        if button.text == BUTTON:
            return "one tap"
        tap(self.scroll_to(OLD_BUTTONS[1]))
        return "two taps, as this old version needs,"

    def allow_and_install(self):
        """Goes from the first question for the permission to the higher version."""
        tap(self.scroll_to("Open Android settings"))
        allow = self.wait_for_label("Allow from this source")
        self.screenshot("permission")
        tap(allow)
        press("KEYCODE_BACK")
        self.install_from_android()

    def install_from_android(self):
        wait_for("Android's installer", lambda: front_package() not in (None, PACKAGE) and install_button(self.dump()), 60)
        self.screenshot("installer")

        def is_updated():
            if self.version() == self.higher:
                return True
            button = front_package() != PACKAGE and install_button(self.dump())
            if button:
                tap(button)
            return False

        wait_for(f"versionCode {self.higher}", is_updated, seconds=180)

    def change_look(self):
        self.open_home_menu("Settings")
        self.scroll_to("Larger font")
        self.tap_label("Larger font")
        self.wait_for_label("110 %")
        for choice in LOOK:
            self.scroll_to(choice)
            self.choose(choice)
        # The label after the comma comes below it on the page of every version.
        has_alignment = OLD_ALIGNMENT in self.scroll_to(OLD_ALIGNMENT, "Import theme")
        if has_alignment:
            self.choose(OLD_ALIGNMENT)
        self.screenshot("settings-before-update")
        return f"font size 110 %, {', '.join(LOOK)}{', ' + OLD_ALIGNMENT if has_alignment else ''}"

    def rename_and_hide(self):
        """Renames one app and hides another, neither of them the favorite or the one in the folder."""
        labels = [app for app in FOLDER_APPS + FAVORITES if app not in (self.favorite, self.folder_app)]
        renamed = self.first_present(self.open_drawer(), labels)
        long_press(self.wait_for_label(renamed))
        self.tap_label("Rename")
        self.wait_for_label("Save")
        shell(f"input text {NEW_NAME}")
        self.wait_for_label(NEW_NAME)
        self.tap_label("Save")
        hidden = self.first_present(self.open_drawer(), [label for label in labels if label != renamed])
        long_press(self.wait_for_label(hidden))
        self.tap_label("Hide")
        wait_for(f"{hidden} gone from the list", lambda: not find(self.dump(), hidden))
        self.hidden_app = hidden
        return f"{renamed} is now called {NEW_NAME}, and {hidden} is hidden"

    def check_apps_kept(self):
        """Checks the favorite, the folder, the new name and the hidden app."""
        if not (self.favorite and self.folder_app and self.hidden_app):
            raise CheckFailed("the favorite, folder or hidden app was never made, so there is nothing to keep")
        self.show_home()
        self.wait_for_label(self.favorite)
        self.check_folder()
        self.check_background("Paper")
        self.screenshot("home-after-update")
        nodes = self.open_drawer()
        if not find(nodes, NEW_NAME) or find(nodes, self.hidden_app):
            raise CheckFailed(f"the list has no {NEW_NAME}, or it has {self.hidden_app} again")

    def check_look_kept(self):
        for choice in ("Theme colour", *LOOK):
            self.scroll_to(choice)
            wait_for(f"{choice} still chosen", lambda: is_chosen(self.dump(), choice))
        self.wait_for_label("110 %")
        self.screenshot("look-after-update")

    def choose_swipe_app(self):
        """Chooses the favorite as the app for the swipe, and remembers its package."""
        if self.lower < FIRST_WITH_SWIPE_APP:
            raise NotTestable(f"v0.1.{self.lower} has no app for a swipe")
        self.show_home()
        self.tap_label(self.favorite)
        package = wait_for("the favorite's app in front", lambda: front_package() not in (None, PACKAGE) and front_package())
        self.open_home_menu("Settings")
        self.wait_for_label("Font size")
        tap(self.scroll_to(f"{OPTION}: Camera", f"{OLD_OPTION}: Camera"))
        self.wait_for_label("Camera (default)")
        tap(self.scroll_to(self.favorite))
        self.scroll_to(f"{OPTION}: {self.favorite}", f"{OLD_OPTION}: {self.favorite}")
        self.swipe_package = package
        return f"{self.favorite} chosen in Settings"

    def swipe_app_kept(self):
        """Checks the choice of the app for the swipe after the update."""
        if self.version() != self.higher:
            raise CheckFailed("there was no update")
        chosen = self.favorite if self.swipe_package else "Camera"
        self.open_home_menu("Settings")
        self.wait_for_label("Font size")
        self.scroll_to(f"{OPTION}: {chosen}")
        self.screenshot("swipe-app-after-update")
        if not self.swipe_package:
            return f"Settings names {chosen}, as nothing was chosen before"
        left, right, y = self.middle_places()
        swipe_sideways(left, right, y)
        wait_for_front(self.swipe_package)
        return f"Settings names {chosen}, and a swipe to the right opens {self.swipe_package}"

    def kept(self):
        if self.version() != self.higher:
            raise CheckFailed("there was no update")
        if not self.is_home_app():
            raise CheckFailed("Minimal is no longer the home app")
        self.check_apps_kept()
        self.open_home_menu("Settings")
        self.wait_for_label("Font size")
        self.check_look_kept()
        self.scroll_to(f"Installed version: 0.1.{self.higher}")
        self.scroll_to("Check once a day")
        self.screenshot("settings-after-update")
        return (
            f"Settings shows version 0.1.{self.higher}; as before: {self.favorite} and “{FOLDER}” with {self.folder_app} on "
            f"home, {NEW_NAME} in the list, {self.hidden_app} hidden, the Paper theme, “Theme colour”, font size 110 %, "
            f"{', '.join(LOOK)}"
        )

    def icon(self):
        """Makes the phone's launcher the home app for a moment, to look for Minimal in its app list."""
        launcher = phone_launcher()
        shell(f"cmd package set-home-activity {launcher}")
        open_from_phone_launcher(self, launcher)
        self.wait_for_label(self.favorite)
        shell(f"cmd package set-home-activity {ACTIVITY}")
        wait_for("Minimal as the home app", self.is_home_app)
        return f"the higher version is in the app list of {launcher} and opens from there, with {self.favorite} on it"

    def set_up(self):
        """Installs the lower version and changes all that has to survive an update."""
        shell("logcat -G 16M")
        wait_until_calm()
        clear_error_dialogs()
        self.check("Install the lower version", self.install)
        self.check("Start", self.start)
        self.check("Set as home app", self.become_home_app)
        self.check("Add a favorite", self.add_favorite)
        self.check("Add a folder", self.add_folder)
        self.check("Rename and hide an app", self.rename_and_hide)
        self.check("Theme colour background", self.theme_color_background)
        self.check("Theme Paper", lambda: self.pick_theme("Paper"))
        self.check("Font size and text color", self.change_look)
        self.check("App for the swipe", self.choose_swipe_app)


class LocalUpdate(InAppUpdate):
    """The items of one run with releases served from this computer."""

    def __init__(self, apks, output):
        super().__init__(str(apks / "lower.apk"), output, LOWER, HIGHER)
        self.apks = apks
        self.releases = Releases()

    def offer(self, apk, version_code):
        """Offers [apk] as the newest release and goes to the update button."""
        self.releases.publish((self.apks / apk).read_bytes(), version_code)
        self.open_updates()

    def no_update(self):
        self.offer("lower.apk", LOWER)
        self.start_update()
        wait_for("the newest version", lambda: says(self.dump(), "This is the newest version."))
        return f"with {LOWER} as the newest release, the app says that it is the newest version"

    def refuse_other_key(self):
        self.offer("other-key.apk", OTHER_KEY)
        self.start_update()
        wait_for("the refusal", lambda: says(self.dump(), "not signed with the key of this app"), seconds=90)
        self.screenshot("refused-other-key")
        if self.version() != LOWER:
            raise CheckFailed(f"the versionCode is now {self.version()}")
        return f"the app refuses versionCode {OTHER_KEY} with another key and stays {LOWER}"

    def cancel_stalled(self):
        self.offer("higher.apk", HIGHER)
        self.releases.stalls.set()
        try:
            self.start_update()
            wait_for("the progress", lambda: says(self.dump(), f"Downloading version 0.1.{HIGHER}: "))
            self.screenshot("downloading")
            self.tap_label("Cancel")
            button = self.scroll_to(BUTTON)
            checks = self.releases.checks
            started = time.monotonic()
            tap(button)
            wait_for("a new check after Cancel", lambda: self.releases.checks > checks, seconds=5)
            waited = time.monotonic() - started
            self.tap_label("Cancel")
            self.scroll_to(BUTTON)
        finally:
            self.releases.stalls.clear()
            self.releases.resumed.set()
        return f"the progress shows, and the tap after Cancel asks for the release again within {waited:.1f} s"

    def update(self):
        self.offer("higher.apk", HIGHER)
        self.screenshot("updates-section")
        taps = self.start_update()
        self.allow_and_install()
        return f"from {LOWER} to {HIGHER}, by {taps} in Settings, Android's permission screen and Android's installer"

    def run(self):
        self.releases.publish((self.apks / "lower.apk").read_bytes(), LOWER)
        self.set_up()
        self.check("No newer version", self.no_update)
        self.check("Refuse another key", self.refuse_other_key)
        self.check("Cancel a stalled download", self.cancel_stalled)
        self.check("Update in the app", self.update)
        self.check("Settings kept", self.kept)
        self.check("App for the swipe kept", self.swipe_app_kept)
        self.check("Icon in the phone's launcher", self.icon)
        self.check("No crash or ANR", self.no_problems)


def main(arguments):
    if len(arguments) != 2:
        sys.exit(__doc__)
    return run_and_report(LocalUpdate(Path(arguments[0]), Path(arguments[1])))


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
