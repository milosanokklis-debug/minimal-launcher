"""Tests of the parts of emulator_smoke.py that need no emulator."""

import struct
import subprocess
import unittest
from unittest import mock

import emulator_smoke as smoke

DUMP = """<?xml version='1.0' encoding='UTF-8' standalone='yes' ?><hierarchy rotation="0">
<node text="" resource-id="" package="dev.milo.minimal" content-desc="" checked="false" selected="false" bounds="[0,0][1080,2400]">
<node text="" resource-id="" package="dev.milo.minimal" content-desc="All apps" checked="false" selected="false" bounds="[1017,0][1080,2400]" />
<node text="Files &amp; more" resource-id="" package="dev.milo.minimal" content-desc="" checked="false" selected="false" bounds="[63,400][363,500]" />
</node></hierarchy>"""

CRASH = """12-23 20:00:01.000  4242  4242 E AndroidRuntime: FATAL EXCEPTION: main
12-23 20:00:01.000  4242  4242 E AndroidRuntime: Process: {package}, PID: 4242
12-23 20:00:01.000  4242  4242 E AndroidRuntime: java.lang.IllegalStateException: boom
"""
NATIVE_CRASH = """12-23 20:00:01.000  4300  4300 F DEBUG   : Cmdline: {package}
12-23 20:00:01.000  4300  4300 F DEBUG   : pid: 4242, tid: 4242, name: main  >>> {package} <<<
"""
ANR = """12-23 20:00:01.000   600   700 E ActivityManager: ANR in {package} ({package}/.MainActivity)
12-23 20:00:01.000   600   700 E ActivityManager: PID: 4242
"""
CRASH_EVENT = "12-23 20:00:01.000   600   700 I am_crash: [4242,0,{package},684211780,java.lang.IllegalStateException,boom]\n"
ANR_EVENT = "12-23 20:00:01.000   600   700 I am_anr  : [0,4242,{package},684211780,Input dispatching timed out]\n"


class FindNode(unittest.TestCase):
    def test_by_text_with_its_center(self):
        node = smoke.find(smoke.parse_nodes(DUMP), "Files & more")
        self.assertEqual(node.center, (213, 450))

    def test_by_description_with_its_center(self):
        node = smoke.find(smoke.parse_nodes(DUMP), "All apps")
        self.assertEqual(node.center, (1048, 1200))

    def test_only_a_whole_label_matches(self):
        self.assertIsNone(smoke.find(smoke.parse_nodes(DUMP), "Files"))

    def test_a_node_below_the_screen_is_not_found(self):
        dump = '<hierarchy><node text="Camera" bounds="[0,0][0,0]"/><node text="Clock" bounds="[0,0][9,9]"/></hierarchy>'
        nodes = smoke.parse_nodes(dump)
        self.assertIsNone(smoke.find(nodes, "Camera"))
        self.assertIsNotNone(smoke.find(nodes, "Clock"))


class FrozenApps(unittest.TestCase):
    def test_names_each_app_that_did_not_respond_once(self):
        log = ANR_EVENT.format(package="com.android.launcher") * 2 + CRASH_EVENT.format(package="com.android.nfc")
        self.assertEqual(smoke.frozen_apps(log), {"com.android.launcher"})

    def test_a_calm_boot_has_none(self):
        self.assertEqual(smoke.frozen_apps(""), set())


class AppProblems(unittest.TestCase):
    def test_finds_each_kind_for_minimal_only(self):
        for name, sample in {
            "crash": CRASH,
            "native crash": NATIVE_CRASH,
            "ANR": ANR,
            "crash event": CRASH_EVENT,
            "ANR event": ANR_EVENT,
        }.items():
            with self.subTest(name):
                self.assertEqual(len(smoke.app_problems(sample.format(package="dev.milo.minimal"))), 1)
                self.assertEqual(smoke.app_problems(sample.format(package="com.android.systemui")), [])
                self.assertEqual(smoke.app_problems(sample.format(package="dev.milo.minimalist")), [])

    def test_starting_the_app_is_no_problem(self):
        log = "12-23 20:00:01.000 600 700 I ActivityManager: Start proc 4242:dev.milo.minimal/u0a190 for activity\n"
        self.assertEqual(smoke.app_problems(log), [])


class Pixel(unittest.TestCase):
    PIXELS = bytes.fromhex("000000ff" "faf7f0ff" "0e0e10ff" "ff8800ff" "102030ff" "405060ff")

    def test_is_read_below_the_header_of_old_and_new_android(self):
        for name, header in {
            "API 26": struct.pack("<3I", 3, 2, 1),
            "API 28 and up": struct.pack("<4I", 3, 2, 1, 1),
        }.items():
            with self.subTest(name):
                self.assertEqual(smoke.pixel(header + self.PIXELS, 1, 0), "#FAF7F0")
                self.assertEqual(smoke.pixel(header + self.PIXELS, 2, 1), "#405060")


class ShowsWallpaper(unittest.TestCase):
    WIDTH, HEIGHT = 40, 20

    def screen(self, color_at):
        pixels = (bytes.fromhex(color_at(x, y)) + b"\xff" for y in range(self.HEIGHT) for x in range(self.WIDTH))
        return struct.pack("<3I", self.WIDTH, self.HEIGHT, 1) + b"".join(pixels)

    def test_not_when_only_the_text_in_the_middle_differs(self):
        raw = self.screen(lambda x, y: "ffffff" if 10 < x < 30 else "000000")
        self.assertFalse(smoke.shows_wallpaper(raw, "#000000"))

    def test_when_a_side_differs_somewhere(self):
        raw = self.screen(lambda x, y: "102030" if x > 30 and y > 14 else "000000")
        self.assertTrue(smoke.shows_wallpaper(raw, "#000000"))


class BackdropTest(unittest.TestCase):
    WATER = "#04203D"

    def screen(self, *rows):
        """A raw screencap of 100 rows that repeat [rows], each one color or a list of colors that repeats."""
        pixels = b""
        for y in range(100):
            row = rows[y % len(rows)]
            colors = [row] if isinstance(row, str) else row
            pixels += b"".join(bytes.fromhex(colors[x % len(colors)][1:]) + b"\xff" for x in range(60))
        return struct.pack("<3I", 60, 100, 1) + pixels

    def fitting(self, raw):
        return [name for name in smoke.WALLPAPERS if smoke.is_wallpaper(name, smoke.side_brightness(raw))]

    def test_each_test_wallpaper_is_told_apart(self):
        self.assertEqual(["dark"], self.fitting(self.screen("#0A1030")))
        self.assertEqual(["light"], self.fitting(self.screen("#FFF6D8")))
        self.assertEqual(["busy"], self.fitting(self.screen("#FFFFFF", "#000000", "#808080")))
        self.assertEqual([], self.fitting(self.screen("#808080")))

    def test_letters_of_a_color_are_found(self):
        self.assertTrue(smoke.shows_text_in(self.screen("#000000", "#FFB300"), "#FFB300"))
        self.assertFalse(smoke.shows_text_in(self.screen("#000000", "#FFB400"), "#FFB300"))

    def test_a_page_is_found_between_the_borders_of_android_8(self):
        raw = self.screen("#000000")
        self.assertEqual((0, 0, 60, 100), smoke.page_frame(raw, (60, 100)))
        self.assertEqual((0, 35, 60, 65), smoke.page_frame(raw, (120, 60)))
        self.assertEqual((5, 0, 55, 100), smoke.page_frame(raw, (100, 200)))

    def test_art_is_water_with_letters_on_all_sides(self):
        rows = [["#8CC4E8" if x % 4 == y else self.WATER for x in range(60)] for y in range(4)]
        squeezed_to_the_left = [row[:30] + [self.WATER] * 30 for row in rows]
        self.assertTrue(smoke.shows_art(self.screen(*rows), self.WATER))
        self.assertFalse(smoke.shows_art(self.screen(*squeezed_to_the_left), self.WATER))
        self.assertFalse(smoke.shows_art(self.screen(self.WATER), self.WATER))
        self.assertFalse(smoke.shows_art(self.screen("#000000"), self.WATER))
        self.assertTrue(smoke.sides_are(self.screen(self.WATER), self.WATER))
        self.assertFalse(smoke.sides_are(self.screen("#000000"), self.WATER))


class Chosen(unittest.TestCase):
    ROWS = """<hierarchy><node bounds="[0,0][1080,2400]" checked="false" selected="false">
<node bounds="[63,100][1017,500]" checked="false" selected="false"><node text="Ink" bounds="[63,110][200,160]" /></node>
<node bounds="[63,500][1017,900]" checked="true" selected="false"><node text="Paper" bounds="[63,510][200,560]" /></node>
</node></hierarchy>"""

    def test_is_the_row_around_the_name(self):
        nodes = smoke.parse_nodes(self.ROWS)
        self.assertTrue(smoke.is_chosen(nodes, "Paper"))
        self.assertFalse(smoke.is_chosen(nodes, "Ink"))
        self.assertFalse(smoke.is_chosen(nodes, "Minimal"))


class ExitCode(unittest.TestCase):
    def test_only_a_failed_item_fails_the_run(self):
        passed = smoke.Result("Start", smoke.PASSED, "in front")
        untested = smoke.Result("Widget", smoke.NOT_TESTABLE, "the image has none")
        failed = smoke.Result("Folder", smoke.FAILED, "not on home")
        self.assertEqual(smoke.exit_code([passed, untested]), 0)
        self.assertEqual(smoke.exit_code([passed, failed]), 1)

    def test_a_known_failure_does_not_fail_the_run_but_still_reads_failed(self):
        known = smoke.failure("Widget", "not on home", {"Widget": 7})
        new = smoke.failure("Folder", "not on home", {"Widget": 7})
        self.assertEqual(smoke.exit_code([known]), 0)
        self.assertEqual(smoke.exit_code([known, new]), 1)
        self.assertIn("| Widget | failed (known, #7) | not on home |", smoke.render_report("API 35", [known]))


class IdleShare(unittest.TestCase):
    def test_is_the_idle_part_of_the_time_between_two_readings(self):
        before = "cpu  100 0 100 800 0 0 0 0 0 0\ncpu0 100 0 100 800 0 0 0 0 0 0\n"
        after = "cpu  120 0 110 870 0 0 0 0 0 0\ncpu0 120 0 110 870 0 0 0 0 0 0\n"
        self.assertAlmostEqual(smoke.idle_share(before, after), 0.7)


class Device(unittest.TestCase):
    def test_an_adb_call_that_hangs_fails_the_check(self):
        with mock.patch("subprocess.run", side_effect=subprocess.TimeoutExpired("adb", 60)):
            with self.assertRaisesRegex(smoke.CheckFailed, "adb reboot.*60 s"):
                smoke.adb_bytes("reboot")

    def test_kept_is_not_passed_without_a_widget_to_check(self):
        run = smoke.Smoke("app.apk", "wallpapers.apk", None)
        run.favorite, run.folder_app = "Clock", "Calendar"
        for name in ("is_home_app", "show_home", "wait_for_label", "check_folder", "check_background"):
            setattr(run, name, mock.Mock())
        with self.assertRaisesRegex(smoke.NotTestable, "no widget"):
            run.check_kept()


if __name__ == "__main__":
    unittest.main()
