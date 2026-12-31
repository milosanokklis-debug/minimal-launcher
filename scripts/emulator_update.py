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
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path

from emulator_smoke import (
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
    wait_until_calm,
)

PORT = 8099
LOWER, HIGHER, OTHER_KEY = 1001, 1002, 1003


class Releases:
    """Answers like GitHub's API with one release, whose APK and versionCode can be changed."""

    def __init__(self, port=PORT):
        self.apk = b""
        self.version_code = 0
        self.checks = 0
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


class Update(Smoke):
    """The items of one run; the app starts as the lower version."""

    def __init__(self, apks, output):
        super().__init__(str(apks / "lower.apk"), None, output)
        self.apks = apks
        self.releases = Releases()

    def version(self):
        return installed_version(shell(f"dumpsys package {PACKAGE}"))

    def scroll_to(self, label):
        """Scrolls down in Settings to [label]."""

        def look():
            node = find(self.dump(), label)
            if not node:
                shell("input swipe 540 1600 540 800 500")
            return node

        return wait_for(f"“{label}” in Settings", look, seconds=90)

    def check_for_updates(self, apk, version_code):
        """Offers [apk] as the newest release and finds it from Settings."""
        self.releases.publish((self.apks / apk).read_bytes(), version_code)
        self.open_home_menu("Settings")
        self.wait_for_label("Font size")
        checks = self.releases.checks
        tap(self.scroll_to("Check for updates"))
        wait_for("the check for updates", lambda: self.releases.checks > checks)
        wait_for("the new version in Settings", lambda: says(self.dump(), f"Version 0.1.{version_code} is available."))
        self.scroll_to("Check once a day")

    def refuse_other_key(self):
        self.check_for_updates("other-key.apk", OTHER_KEY)
        self.screenshot("updates-section")
        tap(self.scroll_to("Download and install"))
        wait_for("the refusal", lambda: says(self.dump(), "not signed with the key of this app"), seconds=90)
        self.screenshot("refused-other-key")
        if self.version() != LOWER:
            raise CheckFailed(f"the versionCode is now {self.version()}")
        return f"the app refuses versionCode {OTHER_KEY} with another key and stays {LOWER}"

    def update(self):
        self.check_for_updates("higher.apk", HIGHER)
        tap(self.scroll_to("Download and install"))
        tap(wait_for("the permission text", lambda: find(self.dump(), "Open Android settings"), seconds=90))
        allow = self.wait_for_label("Allow from this source")
        self.screenshot("permission")
        tap(allow)
        press("KEYCODE_BACK")
        self.install_from_android()
        return f"from {LOWER} to {HIGHER}, by Settings, Android's permission screen and Android's installer"

    def install_from_android(self):
        wait_for("Android's installer", lambda: front_package() not in (None, PACKAGE) and install_button(self.dump()), 60)
        self.screenshot("installer")

        def is_updated():
            if self.version() == HIGHER:
                return True
            button = front_package() != PACKAGE and install_button(self.dump())
            if button:
                tap(button)
            return False

        wait_for(f"versionCode {HIGHER}", is_updated, seconds=180)

    def kept(self):
        if self.version() != HIGHER:
            raise CheckFailed("there was no update")
        if not self.is_home_app():
            raise CheckFailed("Minimal is no longer the home app")
        self.show_home()
        self.wait_for_label(self.favorite)
        self.check_background("Paper")
        self.screenshot("home-after-update")
        return f"{self.favorite} is still on home, with the Paper theme"

    def run(self):
        shell("logcat -G 16M")
        wait_until_calm()
        clear_error_dialogs()
        self.releases.publish((self.apks / "lower.apk").read_bytes(), LOWER)
        self.check("Install the lower version", self.install)
        self.check("Start", self.start)
        self.check("Set as home app", self.become_home_app)
        self.check("Add a favorite", self.add_favorite)
        self.check("Theme colour background", self.theme_color_background)
        self.check("Theme Paper", lambda: self.pick_theme("Paper"))
        self.check("Refuse another key", self.refuse_other_key)
        self.check("Update in the app", self.update)
        self.check("Settings kept", self.kept)
        self.check("No crash or ANR", self.no_problems)


def main(arguments):
    if len(arguments) != 2:
        sys.exit(__doc__)
    return run_and_report(Update(Path(arguments[0]), Path(arguments[1])))


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
