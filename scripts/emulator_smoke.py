"""Drives Minimal on a running Android emulator over adb and reports what works.

usage: emulator_smoke.py <app-debug.apk> <wallpapers-debug.apk> <output folder>

Writes report.md, screenshots, UI dumps and logcat to the output folder. Exits with 1 when an item failed.
"""

import json
import re
import struct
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

THEMES = Path(__file__).parent.parent / "themes"
WALLPAPER_ACTIVITY = f"{PACKAGE}.wallpapers/.SetWallpaperActivity"
# Those that the checks pick, as in LookOptions.kt.
TEXT_COLORS = {"Amber": "#FFB300", "Blue": "#64B5F6"}
WALLPAPERS = ("dark", "light", "busy")
FAVORITES = ("Clock", "Files", "Messages", "Phone")
FOLDER_APPS = ("Calendar", "Camera", "Chrome", "Contacts")
FOLDER = "Tools"
WIDGET_QUESTIONS = ("Create", "CREATE", "Allow", "Done", "Save")

# How long, in seconds, a window that has just opened may still move or fade in.
ANIMATION = 1

KNOWN_ISSUES: dict[str, int] = {}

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
    """The nodes of a uiautomator dump, those drawn last at the end. One below the screen has the bounds [0,0][0,0]."""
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
        if node.get("bounds") != "[0,0][0,0]"
    ]


def find(nodes, label):
    """The first node whose whole text or description is [label], or None."""
    return next((node for node in nodes if label in (node.text, node.description)), None)


def around(nodes, node):
    """The nodes that [node] is drawn in, itself included."""
    x, y = node.center
    return [outer for outer in nodes if outer.bounds[0] <= x < outer.bounds[2] and outer.bounds[1] <= y < outer.bounds[3]]


def is_chosen(nodes, label):
    """Whether the radio button or check box named [label] is on."""
    node = find(nodes, label)
    return node is not None and any(outer.chosen for outer in around(nodes, node))


def clickable_labels(nodes):
    return [node.text for node in nodes if node.text and any(outer.clickable for outer in around(nodes, node))]


def shows_widget(nodes):
    """Whether there are views of another app, which Minimal only has in a widget."""
    owners = {node.resource_id.partition(":id/")[0] for node in nodes}
    return bool(owners - {"", "android", PACKAGE})


def pixel(raw, x, y):
    """The color at [x], [y] of a raw screencap: a header of 12 or 16 bytes that starts with the size, then RGBA."""
    width, height = struct.unpack_from("<2I", raw)
    start = len(raw) - 4 * width * height + 4 * (y * width + x)
    return "#" + raw[start : start + 3].hex().upper()


def shows_wallpaper(raw, theme_color):
    """Whether a raw screencap is not just [theme_color] at its sides, where Minimal draws no text."""
    width, height = struct.unpack_from("<2I", raw)
    points = [(x, height * percent // 100) for x in (6, width - 7) for percent in (20, 35, 50, 65, 80)]
    return any(pixel(raw, x, y) != theme_color for x, y in points)


def side_colors(raw, heights=range(15, 85, 2)):
    """The colors of a raw screencap along its sides, where Minimal draws no text, at [heights] in percent."""
    width, height = struct.unpack_from("<2I", raw)
    return [pixel(raw, x, height * percent // 100) for x in (6, width - 7) for percent in heights]


def side_brightness(raw):
    """How bright a raw screencap is, from 0 to 1, along its sides and in the bars of Android."""
    return [sum(bytes.fromhex(color[1:])) / 765 for color in side_colors(raw, range(1, 100, 2))]


def shows_text_in(raw, color):
    """Whether a raw screencap has letters of [color]: the middle of their lines is not mixed with what is behind."""
    return raw.count(bytes.fromhex(color[1:] + "FF")) >= 20


def is_wallpaper(name, brightness):
    """Whether [brightness] along the sides fits the test wallpaper [name], with nothing painted over it."""
    dark = sum(value < 0.25 for value in brightness) / len(brightness)
    light = sum(value > 0.75 for value in brightness) / len(brightness)
    return {"dark": dark > 0.9, "light": light > 0.9, "busy": dark > 0.1 and light > 0.1}[name]


def sides_are(raw, color):
    """Whether most places along the sides of a raw screencap have [color]."""
    colors = side_colors(raw)
    return colors.count(color) > len(colors) / 2


def page_frame(raw, size):
    """Where a raw screencap has a page of [size] pixels: Android 8 shows other sizes than its own scaled, between borders."""
    width, height = struct.unpack_from("<2I", raw)
    scale = min(width / size[0], height / size[1])
    shown = round(size[0] * scale), round(size[1] * scale)
    left, top = (width - shown[0]) // 2, (height - shown[1]) // 2
    return left, top, left + shown[0], top + shown[1]


def shows_art(raw, water, size=None):
    """Whether each side of the page, a sixth of it deep, is mostly [water] with letters of other colors on it.

    [size] is that of the page in pixels, when it is not that of the raw screencap."""
    left, top, right, bottom = page_frame(raw, size or struct.unpack_from("<2I", raw))
    deep_x, deep_y = (right - left) / 6, (bottom - top) / 6
    across, down = range(left + 3, right - 1, 5), range(top + 3, bottom - 1, 7)
    sides = (
        [(x, y) for x in across if x < left + deep_x for y in down],
        [(x, y) for x in across if x > right - deep_x for y in down],
        [(x, y) for x in across for y in down if y < top + deep_y],
        [(x, y) for x in across for y in down if y > bottom - deep_y],
    )
    # Between the letters is water, but a scaled picture mixes the two.
    shares = [sum(pixel(raw, x, y) == water for x, y in side) / len(side) for side in sides]
    return all(0.4 < share < 0.998 for share in shares)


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


def failure(item, note, known_issues):
    """The result of a failed item. One with a filed issue is not a failure of the run."""
    status = f"{FAILED} (known, #{known_issues[item]})" if item in known_issues else FAILED
    return Result(item, status, note)


def exit_code(results):
    return int(any(status == FAILED for _, status, _ in results))


def idle_share(before, after):
    """The part of the CPU time that was idle between two readings of /proc/stat."""
    spent = [int(late) - int(early) for early, late in zip(*(text.splitlines()[0].split()[1:] for text in (before, after)))]
    return spent[3] / sum(spent)


def adb_bytes(*arguments, timeout=60):
    try:
        done = subprocess.run(["adb", *arguments], capture_output=True, timeout=timeout)
    except subprocess.TimeoutExpired as problem:
        raise CheckFailed(f"adb {' '.join(arguments)}: no answer within {timeout} s") from problem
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


def wait_until_calm(seconds=300):
    """Waits, at most [seconds], for the work Android does after a boot, which slows every app down."""
    started = time.monotonic()
    idle = 0
    while idle < 0.5 and time.monotonic() < started + seconds:
        before = shell("cat /proc/stat")
        time.sleep(5)
        idle = idle_share(before, shell("cat /proc/stat"))
    print(f"CPU {idle:.0%} idle after {time.monotonic() - started:.0f} s", flush=True)


def frozen_apps(events):
    """The packages that Android reports as not responding in an event log."""
    return set(re.findall(r"am_anr\s*: \[\d+,\d+,([\w.]+),", events))


def clear_error_dialogs():
    """Removes the dialogs about apps that froze during the boot, and stops new ones. They cover the app and take its
    taps, while the UI dump shows only the app. Minimal's own problems are read from the log."""
    shell("settings put global hide_error_dialogs 1")
    for package in sorted(frozen_apps(shell("logcat -d -b events"))):
        print(f"{package} froze during the boot, stopping it", flush=True)
        shell(f"am force-stop {package}")


def front_package():
    """The package of the activity in front, or None while there is none."""
    match = re.search(r"ResumedActivity[:=] ?ActivityRecord\{\S+ u\d+ ([\w.]+)/", shell("dumpsys activity activities"))
    return match and match[1]


def wait_for_front(package):
    wait_for(f"{package} in front", lambda: front_package() == package)


def press(key):
    shell(f"input keyevent {key}")


def swipe_sideways(start, end, y):
    # `input` waits until the app took each event, so on a slow emulator the app sees only part of a short swipe:
    # https://android.googlesource.com/platform/frameworks/base/+/refs/heads/main/services/core/java/com/android/server/input/InputShellCommand.java
    shell(f"input swipe {start} {y} {end} {y} 2000")


def navigation():
    mode = shell("settings get secure navigation_mode").strip()
    return "gesture navigation on" if mode == "2" else "navigation buttons"


def go_home():
    press("KEYCODE_HOME")
    wait_for_front(PACKAGE)


def tap(node):
    x, y = node.center
    shell(f"input tap {x} {y}")


def long_press(node):
    x, y = node.center
    shell(f"input swipe {x} {y} {x} {y} 1200")


def raw_screen():
    return adb_bytes("exec-out", "screencap")


def background():
    """The color of the screen in the left margin, halfway down."""
    return pixel(raw_screen(), 20, 1200)


def theme_background(theme):
    themes = (json.loads(file.read_text()) for file in THEMES.glob("*.json"))
    return next(content["colors"]["background"] for content in themes if content["name"] == theme)


class Smoke:
    """One run of all items on the emulator. An item is a method that returns how it was checked, or raises."""

    def __init__(self, apk, wallpapers, output):
        self.apk = apk
        self.wallpapers = wallpapers
        self.output = output
        self.results = []
        self.last_dump = ""
        self.favorite = None
        self.folder_app = None
        self.widget = None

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
            result = Result(item, PASSED, action())
        except NotTestable as reason:
            result = Result(item, NOT_TESTABLE, str(reason))
        except CheckFailed as problem:
            result = failure(item, " ".join(str(problem).split()), KNOWN_ISSUES)
            self.save_evidence(re.sub(r"\W+", "-", item.lower()))
        self.results.append(result)
        print(f"{result.status}: {item}: {result.note} ({time.monotonic() - started:.0f} s)", flush=True)

    def save_evidence(self, name):
        try:
            self.screenshot(f"failed-{name}")
            self.dump()
        except CheckFailed as problem:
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
        self.show_home()
        shell("am start -W -a android.settings.SETTINGS")
        wait_for_front(SETTINGS_PACKAGE)
        self.show_home()
        return "Home, Android's Settings, Home again: Minimal is in front and drawn"

    def wait_for_label(self, label, seconds=30):
        return wait_for(f"“{label}” on screen", lambda: find(self.dump(), label), seconds)

    def tap_label(self, label):
        tap(self.wait_for_label(label))

    def choose(self, label):
        """Taps the radio button or check box named [label] and waits until it is on."""
        self.tap_label(label)
        wait_for(f"“{label}” chosen", lambda: is_chosen(self.dump(), label))

    def show_home(self):
        """Presses Home and returns the nodes of the bare home screen."""
        go_home()
        return self.wait_for_bare_home()

    def wait_for_bare_home(self):
        def bare_home():
            nodes = self.dump()
            return nodes if find(nodes, "All apps") and not find(nodes, "Search") else None

        return wait_for("the bare home screen", bare_home)

    def open_home_menu(self, choice):
        left, top, right, bottom = self.show_home()[0].bounds
        x, y = (left + right) // 2, top + (bottom - top) * 85 // 100
        shell(f"input swipe {x} {y} {x} {y} 1200")
        self.wait_for_label(choice)
        # The menu still grows while it opens, so its rows move.
        time.sleep(ANIMATION)
        self.tap_label(choice)

    def edge_places(self):
        """The left and the right end of home, and a height below the middle where Android leaves the edges to Minimal."""
        strip = find(self.show_home(), "All apps").bounds
        left = min(node.bounds[0] for node in self.dump())
        return left + 5, strip[2] - 5, strip[1] + (strip[3] - strip[1]) * 66 // 100

    def open_drawer(self):
        """Swipes in from the right edge."""
        left, right, y = self.edge_places()
        swipe_sideways(right, left, y)
        self.wait_for_label("Search")
        return self.dump()

    def drawer_from_the_edge(self):
        for _ in range(3):
            self.open_drawer()
        self.screenshot("drawer-right")
        return f"3 of 3 slow swipes (2 s) from the right edge show the app list with its search, {navigation()}"

    def middle_places(self):
        """Two places on home, left and right of the middle, and the height of both."""
        left, top, right, bottom = self.show_home()[0].bounds
        return left + (right - left) * 30 // 100, left + (right - left) * 70 // 100, (top + bottom) // 2

    def drawer_from_the_middle(self):
        left, right, y = self.middle_places()
        ways_back = (
            lambda: swipe_sideways(left, right, y),
            lambda: swipe_sideways(left, right * 135 // 100, y),
            lambda: press("KEYCODE_BACK"),
            lambda: press("KEYCODE_HOME"),
        )
        for go_back in ways_back:
            swipe_sideways(right, left, y)
            self.wait_for_label("Search")
            swipe_sideways(right, left, y)
            self.wait_for_label("Search")
            go_back()
            # An app that the swipe back opened by mistake would be in front by then.
            time.sleep(ANIMATION)
            self.wait_for_bare_home()
        return (
            "4 of 4 slow swipes (2 s) to the left, 70% to 30% of the width, open the app list, and another one leaves it open; "
            "a short and a long swipe to the right, back and Home close it to home"
        )

    def phone_wallpaper(self):
        color = theme_background("Minimal")
        screens = {"home": self.show_home, "drawer": self.open_drawer}
        for name, show in screens.items():
            show()
            wait_for(f"the wallpaper behind {name}", lambda: shows_wallpaper(raw_screen(), color))
            self.screenshot(f"{name}-wallpaper")
        return f"with nothing chosen, the sides of home and of the app list are not all {color}, the theme's background"

    def theme_color_background(self):
        self.open_home_menu("Settings")
        self.choose("Theme colour")
        color = theme_background("Minimal")
        self.show_home()
        wait_for("home without the wallpaper", lambda: not shows_wallpaper(raw_screen(), color))
        return f"chosen in Settings; the sides of home are all {color}"

    def search(self):
        nodes = self.open_drawer()
        other = self.first_present(nodes, FAVORITES)
        tap(find(nodes, "Search"))
        shell("input text sett")
        row = self.wait_for_label("Settings")
        wait_for(f"“{other}” filtered out", lambda: not find(self.dump(), other))
        self.screenshot("search")
        tap(row)
        wait_for_front(SETTINGS_PACKAGE)
        return f"“sett” leaves Settings and hides {other}; a tap opens Android's Settings"

    def first_present(self, nodes, labels):
        label = next((label for label in labels if find(nodes, label)), None)
        if label is None:
            raise CheckFailed(f"none of {', '.join(labels)} in the list")
        return label

    def add_favorite(self):
        nodes = self.open_drawer()
        favorite = self.first_present(nodes, FAVORITES)
        long_press(find(nodes, favorite))
        self.tap_label("Add to favorites")
        if not find(self.show_home(), favorite):
            raise CheckFailed(f"{favorite} is not on home")
        self.favorite = favorite
        self.tap_label(favorite)
        wait_for("the favorite's app in front", lambda: front_package() not in (None, PACKAGE))
        return f"{favorite}, by a long press in the drawer; it is on home and a tap opens it"

    def add_folder(self):
        self.open_home_menu("New folder")
        self.wait_for_label("Save")
        shell(f"input text {FOLDER}")
        self.wait_for_label(FOLDER)
        self.tap_label("Save")
        wait_for("the name dialog closed", lambda: not find(self.dump(), "Save"))
        long_press(self.wait_for_label(FOLDER))
        self.tap_label("Add apps")
        self.wait_for_label("Done")
        app = self.first_present(self.dump(), FOLDER_APPS)
        self.choose(app)
        self.tap_label("Done")
        self.folder_app = app
        self.check_folder()
        self.screenshot("home-folder-open")
        return f"“{FOLDER}” by a long press on home, {app} added; the open folder shows it"

    def check_folder(self):
        self.show_home()
        self.tap_label(FOLDER)
        self.wait_for_label(self.folder_app)

    def add_widget(self):
        self.open_home_menu("Add widget")
        if "ComponentInfo{" not in shell("dumpsys appwidget"):
            raise NotTestable("the emulator image has no widgets")
        offered = wait_for("a widget in the list", lambda: clickable_labels(self.dump()))
        self.screenshot("widget-list")
        widget = next((label for label in offered if "clock" in label.lower()), offered[0])
        self.tap_label(widget)
        asked = []

        def on_home():
            nodes = self.dump()
            for question in WIDGET_QUESTIONS:
                if button := find(nodes, question):
                    asked.append(question)
                    tap(button)
                    return False
            return find(nodes, "All apps") and shows_widget(nodes)

        wait_for(f"the widget {widget} on home", on_home, seconds=60)
        self.widget = widget
        return f"{widget}; Android asked: {', '.join(asked) or 'nothing'}; its views are on home"

    def open_settings(self):
        self.open_home_menu("Settings")
        self.wait_for_label("Background")
        self.screenshot("settings")
        return "from the home menu; its first option shows"

    def pick_theme(self, theme):
        self.open_home_menu("Themes")
        self.choose(theme)
        self.show_home()
        self.check_background(theme)
        if shows_text_in(raw_screen(), TEXT_COLORS["Amber"]):
            raise CheckFailed("the text color of the Wallpaper theme shows")
        self.screenshot(f"home-{theme.lower()}")
        return f"its row is selected and home has its background {theme_background(theme)}, not the text color of the Wallpaper theme"

    def pick_lower_theme(self, theme):
        """Picks [theme] in Themes, after a scroll when it is below the screen."""
        self.open_home_menu("Themes")
        self.wait_for_label("Import theme")
        self.scroll_to(theme)
        self.choose(theme)

    def scroll_to(self, label):
        """Scrolls down until [label] is well above the navigation bar."""
        for _ in range(15):
            nodes = self.dump()
            left, top, right, bottom = nodes[0].bounds
            node = find(nodes, label)
            if node and node.center[1] < top + (bottom - top) * 80 // 100:
                return
            x, y = (left + right) // 2, (top + bottom) // 2
            shell(f"input swipe {x} {y + (bottom - top) // 5} {x} {y - (bottom - top) // 5} 1000")
        raise CheckFailed(f"“{label}” is not in the list")

    def check_pages(self, prefix, is_right):
        """Opens every page, checks its background with [is_right] and takes its screenshot."""

        def open_page(choice, label):
            self.open_home_menu(choice)
            self.wait_for_label(label)

        def open_widgets():
            self.open_home_menu("Add widget")
            wait_for("a widget in the list", lambda: clickable_labels(self.dump()))

        pages = {
            "home": self.show_home,
            "app-list": self.open_drawer,
            "settings": lambda: open_page("Settings", "Background"),
            "themes": lambda: open_page("Themes", "Import theme"),
            "widgets": open_widgets,
        }
        for page, show in pages.items():
            show()
            wait_for(f"the background of {prefix} behind {page}", lambda: is_right(raw_screen()))
            self.screenshot(f"{prefix}-{page}")
        return ", ".join(pages)

    def install_wallpapers(self):
        adb_bytes("install", "-r", self.wallpapers, timeout=300)
        self.pick_lower_theme("Wallpaper")
        return "“Wallpaper” picked in Themes with one tap, while Background is Theme colour"

    def wallpaper_theme(self, name):
        process = shell(f"pidof {PACKAGE}").strip()
        shell(f"am start -n {WALLPAPER_ACTIVITY} --es name {name}")
        # Home pressed too early keeps the activity from starting.
        wait_for(f"the {name} wallpaper set", lambda: f"{name} is set" in shell("logcat -d -s TestWallpapers"), seconds=60)
        pages = self.check_pages(f"wallpaper-{name}", lambda raw: is_wallpaper(name, side_brightness(raw)))
        if shell(f"pidof {PACKAGE}").strip() != process:
            raise CheckFailed("Minimal was restarted")
        return f"the {name} wallpaper is at the sides of {pages}; Minimal was not restarted"

    def pick_text_color(self, name):
        """Picks the text color [name] right below the Wallpaper theme, which has to be the chosen one."""
        self.open_home_menu("Themes")
        self.wait_for_label("Import theme")
        self.scroll_to(f"Text color: {name}")
        self.choose(f"Text color: {name}")

    def wallpaper_text_color(self):
        name, color = "Amber", TEXT_COLORS["Amber"]
        self.pick_text_color(name)
        pages = self.check_pages("wallpaper-amber", lambda raw: shows_text_in(raw, color) and is_wallpaper("busy", side_brightness(raw)))
        shell(f"am force-stop {PACKAGE}")
        self.show_home()
        wait_for("the text color after a force stop", lambda: shows_text_in(raw_screen(), color))
        return f"{name}, picked below the theme in Themes, colors the text of {pages}, also after a force stop"

    def wallpaper_menu(self):
        nodes = self.show_home()
        left, top, right, bottom = nodes[0].bounds
        x, y = (left + right) // 2, top + (bottom - top) * 85 // 100
        shell(f"input swipe {x} {y} {x} {y} 1200")
        self.wait_for_label("Edit home")
        self.screenshot("wallpaper-busy-menu")
        self.tap_label("Edit home")
        self.wait_for_label("Done")
        self.screenshot("wallpaper-busy-edit")
        return "screenshots of the menu and of Edit home over the busy wallpaper"

    def wallpaper_restart(self):
        shell(f"am force-stop {PACKAGE}")
        self.show_home()
        wait_for("the busy wallpaper after a force stop", lambda: is_wallpaper("busy", side_brightness(raw_screen())))
        self.screenshot("wallpaper-busy-restarted")
        return "the busy wallpaper is behind home again after a force stop"

    def folder_dialog(self, theme, colors):
        """Opens the dialog of the folder's apps over [theme] and checks that it is all one of [colors]."""
        self.show_home()
        long_press(self.wait_for_label(FOLDER))
        self.tap_label("Add apps")
        done = self.wait_for_label("Done")
        self.wait_for_label(self.folder_app)
        self.screenshot(f"{theme.lower()}-folder-dialog")
        raw = raw_screen()
        left, top, right, bottom = done.bounds
        beside = {pixel(raw, left - away, (top + bottom) // 2) for away in range(60, 400, 20)}
        if len(beside) != 1 or not beside <= colors:
            raise CheckFailed(f"beside Done the dialog has {', '.join(sorted(beside))}, not one of {', '.join(sorted(colors))}")
        self.tap_label("Done")
        self.wait_for_bare_home()
        return f"“Add apps” of {FOLDER} is a dialog of plain {beside.pop()}, with {self.folder_app} in it"

    def jellyfish_theme(self):
        self.pick_lower_theme("Jellyfish")
        water = theme_background("Jellyfish")
        pages = self.check_pages("jellyfish", lambda raw: sides_are(raw, water))
        self.open_home_menu("Themes")
        self.scroll_to("Wallpaper")
        self.screenshot("jellyfish-themes-end")
        shell(f"am force-stop {PACKAGE}")
        self.show_home()
        wait_for("the drawing after a force stop", lambda: shows_art(raw_screen(), water))
        return f"the water {water} is at the sides of {pages}; the drawing is at all four sides of home after a force stop"

    def check_background(self, theme):
        color = theme_background(theme)
        wait_for(f"the background {color} of {theme}", lambda: background() == color)

    def force_stop(self):
        shell(f"am force-stop {PACKAGE}")
        return self.check_kept()

    def reboot(self):
        self.save_logcat("logcat-before-reboot")
        shell("setprop debug.minimal.smoke before-reboot")
        adb_bytes("reboot")

        def is_up():
            try:
                return shell('echo "$(getprop sys.boot_completed)$(getprop debug.minimal.smoke)"').strip() == "1"
            except CheckFailed:
                return False

        wait_for("Android after the reboot", is_up, seconds=420)
        shell("logcat -G 16M")
        shell("wm dismiss-keyguard")
        wait_until_calm()
        wait_for("Minimal in front after the reboot", lambda: front_package() == PACKAGE, seconds=120)
        kept = self.check_kept()
        self.screenshot("after-reboot")
        return f"Android starts into Minimal; {kept}"

    def check_kept(self):
        """Checks that Minimal still has all that the items before added, with the Paper theme."""
        if not (self.favorite and self.folder_app):
            raise CheckFailed("the favorite or the folder was never added, so there is nothing to keep")
        if not self.is_home_app():
            raise CheckFailed("Minimal is no longer the home app")
        self.show_home()
        self.wait_for_label(self.favorite)
        self.check_folder()
        self.check_background("Paper")
        if not self.widget:
            raise NotTestable("all else is kept, but there was no widget to check")
        wait_for(f"the widget {self.widget}", lambda: shows_widget(self.dump()))
        return f"still the home app, with {self.favorite}, “{FOLDER}” with {self.folder_app}, widget {self.widget}, and Paper"

    def no_problems(self):
        self.save_logcat("logcat")
        logs = sorted(self.output.glob("logcat*.txt"))
        problems = [line for log in logs for line in app_problems(log.read_text(errors="replace"))]
        if problems:
            raise CheckFailed("; ".join(problems[:5]))
        return f"no crash, native crash or ANR of Minimal in {' and '.join(log.name for log in logs)}"

    def run(self):
        shell("logcat -G 16M")
        wait_until_calm()
        clear_error_dialogs()
        self.check("Install", self.install)
        self.check("Start", self.start)
        self.check("Set as home app", self.become_home_app)
        self.check("Home returns to Minimal", self.home_returns)
        self.check("Drawer from the right edge", self.drawer_from_the_edge)
        self.check("Drawer from the middle", self.drawer_from_the_middle)
        self.check("Search finds and opens an app", self.search)
        self.check("Add a favorite", self.add_favorite)
        self.check("Add a folder", self.add_folder)
        self.check("Add a widget", self.add_widget)
        self.check("Phone wallpaper by default", self.phone_wallpaper)
        self.check("Settings opens", self.open_settings)
        self.check("Theme colour background", self.theme_color_background)
        self.check("Wallpaper theme", self.install_wallpapers)
        for name in WALLPAPERS:
            self.check(f"Wallpaper theme, {name} wallpaper", lambda: self.wallpaper_theme(name))
        self.check("Wallpaper theme, text color", self.wallpaper_text_color)
        self.check("Wallpaper theme, menu and edit mode", self.wallpaper_menu)
        self.check("Wallpaper theme after a restart", self.wallpaper_restart)
        self.check("Wallpaper theme, folder dialog", lambda: self.folder_dialog("Wallpaper", {"#000000", "#FFFFFF"}))
        self.check("Jellyfish theme", self.jellyfish_theme)
        self.check("Jellyfish theme, folder dialog", lambda: self.folder_dialog("Jellyfish", {theme_background("Jellyfish")}))
        for theme in ("Ink", "Minimal", "Paper"):
            self.check(f"Theme {theme}", lambda: self.pick_theme(theme))
        self.check("Kept after a force stop", self.force_stop)
        self.check("Kept after a reboot", self.reboot)
        self.check("No crash or ANR", self.no_problems)


def run_and_report(smoke):
    """Runs all items of [smoke], writes report.md and returns the exit code."""
    smoke.output.mkdir(parents=True, exist_ok=True)
    title = f"Android {shell('getprop ro.build.version.release').strip()} (API {shell('getprop ro.build.version.sdk').strip()})"
    try:
        smoke.run()
    finally:
        (smoke.output / "report.md").write_text(render_report(title, smoke.results))
    return exit_code(smoke.results)


def main(arguments):
    if len(arguments) != 3:
        sys.exit(__doc__)
    return run_and_report(Smoke(arguments[0], arguments[1], Path(arguments[2])))


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
