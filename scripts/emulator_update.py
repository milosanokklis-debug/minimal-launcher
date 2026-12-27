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
        pass


def installed_version(dumpsys):
    """The versionCode in the output of `dumpsys package`."""
    return 0


def install_button(nodes):
    """The button that goes on in Android's installer, or None. Older versions write it in capitals."""
    return None


def says(nodes, part):
    """Whether a text on screen contains [part]."""
    return False


if __name__ == "__main__":
    sys.exit(__doc__)
