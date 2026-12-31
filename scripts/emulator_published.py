"""Updates a published release of Minimal from inside the app to the newest one, on a running Android emulator.

usage: emulator_published.py <tag of an older release, such as v0.1.288> <output folder>

Both APKs come from their public links and the app asks GitHub itself. Writes the same files as emulator_smoke.py.
Exits with 1 when an item failed.
"""

import hashlib
import re
import sys
import urllib.request
from pathlib import Path

from emulator_smoke import PACKAGE, CheckFailed, adb_bytes, run_and_report, shell
from emulator_update import InAppUpdate

RELEASES = "https://github.com/milosanokklis-debug/minimal-launcher/releases"


def version_code(tag):
    match = re.fullmatch(r"v0\.1\.(\d+)", tag)
    if not match:
        sys.exit(f"{tag!r} is no release tag such as v0.1.288")
    return int(match[1])


def check_order(older, newest):
    if older >= newest:
        sys.exit(f"The newest release is v0.1.{newest}, so there is no update from v0.1.{older}.")


def fetch(url):
    with urllib.request.urlopen(url, timeout=60) as answer:
        return answer.read()


def newest_tag():
    """The tag that the public page of the newest release leads to. It does not count for the API's limit."""
    with urllib.request.urlopen(f"{RELEASES}/latest", timeout=60) as answer:
        return answer.url.rpartition("/")[2]


class PublishedUpdate(InAppUpdate):
    """The items of one run between two published releases."""

    def __init__(self, older, newest, output):
        output.mkdir(parents=True, exist_ok=True)
        apk = output / "older.apk"
        apk.write_bytes(fetch(f"{RELEASES}/download/v0.1.{older}/minimal.apk"))
        self.newest_apk = fetch(f"{RELEASES}/latest/download/minimal.apk")
        super().__init__(str(apk), output, older, newest)

    def install(self):
        super().install()
        if self.version() != self.lower:
            raise CheckFailed(f"the versionCode is {self.version()}")
        return f"v0.1.{self.lower} from its public link"

    def update(self):
        self.open_updates()
        self.screenshot("updates-section")
        taps = self.start_update()
        self.allow_and_install()
        return f"from {self.lower} to {self.higher}, by {taps} in Settings, Android's permission screen and Android's installer"

    def same_file(self):
        path = shell(f"pm path {PACKAGE}").strip().removeprefix("package:")
        installed = hashlib.sha256(adb_bytes("exec-out", f"cat {path}")).hexdigest()
        published = hashlib.sha256(self.newest_apk).hexdigest()
        if installed != published:
            raise CheckFailed(f"the installed APK has SHA-256 {installed}, the published one {published}")
        return f"the installed APK is the one behind the public link, SHA-256 {published}"

    def run(self):
        self.set_up()
        self.check("Update in the app", self.update)
        self.check("Settings kept", self.kept)
        self.check("App for the swipe kept", self.swipe_app_kept)
        self.check("Icon in the phone's launcher", self.icon)
        self.check("The published APK", self.same_file)
        self.check("No crash or ANR", self.no_problems)


def main(arguments):
    if len(arguments) != 2:
        sys.exit(__doc__)
    older, newest = version_code(arguments[0]), version_code(newest_tag())
    check_order(older, newest)
    return run_and_report(PublishedUpdate(older, newest, Path(arguments[1])))


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
