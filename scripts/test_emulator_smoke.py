"""Tests of the parts of emulator_smoke.py that need no emulator."""

import unittest

import emulator_smoke as smoke

DUMP = """<?xml version='1.0' encoding='UTF-8' standalone='yes' ?><hierarchy rotation="0">
<node text="" resource-id="" package="dev.milo.minimal" content-desc="" checked="false" selected="false" bounds="[0,0][1080,2400]">
<node text="" resource-id="" package="dev.milo.minimal" content-desc="All apps" checked="false" selected="false" bounds="[0,0][63,2400]" />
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
        self.assertEqual(node.center, (31, 1200))

    def test_only_a_whole_label_matches(self):
        self.assertIsNone(smoke.find(smoke.parse_nodes(DUMP), "Files"))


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


if __name__ == "__main__":
    unittest.main()
