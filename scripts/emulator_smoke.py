"""Drives Minimal on a running Android emulator over adb and reports what works.

usage: emulator_smoke.py <app-debug.apk> <output folder>

Writes report.md, screenshots, UI dumps and logcat to the output folder. Exits with 1 when an item failed.
"""

import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ElementTree
from pathlib import Path
from typing import NamedTuple

PACKAGE = "dev.milo.minimal"
ACTIVITY = f"{PACKAGE}/.MainActivity"
SETTINGS_PACKAGE = "com.android.settings"

PASSED = "passed"
FAILED = "failed"
NOT_TESTABLE = "not testable"

DEVICE_DUMP = "/data/local/tmp/ui.xml"
ERROR_DIALOG = re.compile(r"(isn.t responding|keeps stopping|has stopped)$")


class CheckFailed(Exception):
    """The emulator does not show what an item asks for."""


class NotTestable(Exception):
    """The emulator has nothing to check an item with."""


class Node(NamedTuple):
    text: str
    description: str
    resource_id: str
    clickable: bool
    chosen: bool
    bounds: tuple[int, int, int, int]

    @property
    def center(self):
        left, top, right, bottom = self.bounds
        return (left + right) // 2, (top + bottom) // 2


class Result(NamedTuple):
    item: str
    status: str
    note: str


def parse_nodes(dump):
    """The nodes of a uiautomator dump, those drawn last at the end."""
    return [
        Node(
            text=node.get("text", ""),
            description=node.get("content-desc", ""),
            resource_id=node.get("resource-id", ""),
            clickable=node.get("clickable") == "true",
            chosen="true" in (node.get("checked"), node.get("selected")),
            bounds=tuple(int(number) for number in re.findall(r"-?\d+", node.get("bounds"))),
        )
        for node in ElementTree.fromstring(dump).iter("node")
    ]


def find(nodes, label):
    """The first node whose whole text or description is [label], or None."""
    return next((node for node in nodes if label in (node.text, node.description)), None)


def app_problems(logcat):
    """The logcat lines that tell of a crash, native crash or ANR of Minimal."""
    name = re.escape(PACKAGE)
    problem = re.compile(
        rf"AndroidRuntime: Process: {name},"
        rf"|>>> {name} <<<"
        rf"|ANR in {name}(?![\w.])"
        rf"|am_(crash|anr)\s*: \[[^\]]*,{name},"
    )
    return [line for line in logcat.splitlines() if problem.search(line)]


def render_report(title, results):
    rows = [f"| {item} | {status} | {note} |" for item, status, note in results]
    return "\n".join([f"## {title}", "", "| Item | Result | How it was checked, or why not |", "|---|---|---|", *rows, ""])


def exit_code(results):
    return int(any(status == FAILED for _, status, _ in results))


def adb_bytes(*arguments, timeout=60):
    done = subprocess.run(["adb", *arguments], capture_output=True, timeout=timeout)
    if done.returncode != 0:
        output = (done.stdout + done.stderr).decode(errors="replace").strip()
        raise CheckFailed(f"adb {' '.join(arguments)} exited with {done.returncode}: {output[-300:]}")
    return done.stdout


def shell(command, timeout=60):
    return adb_bytes("shell", command, timeout=timeout).decode(errors="replace")


def wait_for(what, probe, seconds=30):
    """The first true answer of [probe]."""
    deadline = time.monotonic() + seconds
    while not (answer := probe()):
        if time.monotonic() > deadline:
            raise CheckFailed(f"{what}: not within {seconds} s")
        time.sleep(0.5)
    return answer


def front_package():
    """The package of the activity in front, or None while there is none."""
    match = re.search(r"ResumedActivity[:=] ?ActivityRecord\{\S+ u\d+ ([\w.]+)/", shell("dumpsys activity activities"))
    return match and match[1]


def wait_for_front(package):
    wait_for(f"{package} in front", lambda: front_package() == package)


def press(key):
    shell(f"input keyevent {key}")


def go_home():
    press("KEYCODE_HOME")
    wait_for_front(PACKAGE)


def tap(node):
    x, y = node.center
    shell(f"input tap {x} {y}")


class Smoke:
    """One run of all items on the emulator. An item is a method that returns how it was checked, or raises."""

    def __init__(self, apk, output):
        self.apk = apk
        self.output = output
        self.results = []
        self.last_dump = ""

    def dump(self):
        """The nodes on screen; a dump that finds no idle screen is taken again."""

        def take():
            text = shell(f"rm -f {DEVICE_DUMP}; uiautomator dump {DEVICE_DUMP} >/dev/null 2>&1; cat {DEVICE_DUMP} || true")
            return text if "</hierarchy>" in text else None

        self.last_dump = wait_for("a UI dump", take, seconds=60)
        nodes = parse_nodes(self.last_dump)
        if any(ERROR_DIALOG.search(node.text) for node in nodes):
            button = find(nodes, "Wait") or find(nodes, "Close app") or find(nodes, "OK")
            if button:
                tap(button)
                return self.dump()
        return nodes

    def screenshot(self, name):
        (self.output / f"{name}.png").write_bytes(adb_bytes("exec-out", "screencap", "-p"))

    def save_logcat(self, name):
        (self.output / f"{name}.txt").write_bytes(adb_bytes("logcat", "-b", "all", "-v", "threadtime", "-d"))

    def check(self, item, action):
        started = time.monotonic()
        try:
            status, note = PASSED, action()
        except NotTestable as reason:
            status, note = NOT_TESTABLE, str(reason)
        except (CheckFailed, subprocess.TimeoutExpired) as problem:
            status, note = FAILED, " ".join(str(problem).split())
            self.save_evidence(re.sub(r"\W+", "-", item.lower()))
        self.results.append(Result(item, status, note))
        print(f"{status}: {item}: {note} ({time.monotonic() - started:.0f} s)", flush=True)

    def save_evidence(self, name):
        try:
            self.screenshot(f"failed-{name}")
            self.dump()
        except (CheckFailed, subprocess.TimeoutExpired) as problem:
            print(f"no evidence of {name}: {problem}", flush=True)
        (self.output / f"failed-{name}.xml").write_text(self.last_dump)

    def install(self):
        adb_bytes("install", "-r", self.apk, timeout=300)
        return "`adb install` of the APK from the android run"

    def start(self):
        answer = shell(f"am start -W -n {ACTIVITY}")
        if "Status: ok" not in answer:
            raise CheckFailed(f"am start answered {answer}")
        wait_for_front(PACKAGE)
        wait_for("the edge strips of home", lambda: find(self.dump(), "All apps"))
        return "started, in front, home screen drawn"

    def become_home_app(self):
        shell(f"cmd package set-home-activity {ACTIVITY}")
        wait_for("Minimal as the home app", self.is_home_app)
        return "Android names Minimal as the app for Home"

    def is_home_app(self):
        answer = shell("cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME")
        return PACKAGE in answer

    def home_returns(self):
        go_home()
        shell("am start -W -a android.settings.SETTINGS")
        wait_for_front(SETTINGS_PACKAGE)
        go_home()
        return "Home, Android's Settings, Home again: Minimal is in front"

    def no_problems(self):
        self.save_logcat("logcat")
        problems = app_problems((self.output / "logcat.txt").read_text(errors="replace"))
        if problems:
            raise CheckFailed("; ".join(problems[:5]))
        return "no crash, native crash or ANR of Minimal in logcat (all buffers)"

    def run(self):
        shell("logcat -G 16M")
        self.check("Install", self.install)
        self.check("Start", self.start)
        self.check("Set as home app", self.become_home_app)
        self.check("Home returns to Minimal", self.home_returns)
        self.screenshot("home")
        self.check("No crash or ANR", self.no_problems)
        (self.output / "last-ui.xml").write_text(self.last_dump)


def main(arguments):
    if len(arguments) != 2:
        sys.exit(__doc__)
    apk, output = arguments[0], Path(arguments[1])
    output.mkdir(parents=True, exist_ok=True)
    title = f"Android {shell('getprop ro.build.version.release').strip()} (API {shell('getprop ro.build.version.sdk').strip()})"
    smoke = Smoke(apk, output)
    try:
        smoke.run()
    finally:
        (output / "report.md").write_text(render_report(title, smoke.results))
    return exit_code(smoke.results)


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
