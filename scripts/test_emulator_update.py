"""Tests of the parts of emulator_update.py that need no emulator."""

import http.client
import json
import unittest
import urllib.error
import urllib.request

import emulator_smoke as smoke
import emulator_update as update

INSTALLER = """<hierarchy><node text="" bounds="[0,0][1080,2400]">
<node text="Do you want to update this app?" bounds="[100,900][900,1000]" />
<node text="Cancel" clickable="true" bounds="[100,1100][300,1200]" />
<node text="{button}" clickable="true" bounds="[600,1100][900,1200]" />
</node></hierarchy>"""


class OldDrawer(unittest.TestCase):
    def test_opens_with_a_swipe_from_the_left_whether_or_not_there_is_a_strip_at_the_right(self):
        home = '<node text="" bounds="[0,0][1080,2400]" />'
        left = '<node text="" content-desc="All apps" bounds="[0,0][63,2400]" />'
        right = '<node text="" content-desc="All apps" bounds="[1017,0][1080,2400]" />'
        for strips in (left, left + right, right + left):
            nodes = smoke.parse_nodes(f"<hierarchy>{home}{strips}</hierarchy>")
            self.assertEqual(update.old_drawer_swipe(nodes), (5, 1075, 1584))


class Served(unittest.TestCase):
    def setUp(self):
        self.releases = update.Releases(port=0)
        self.addCleanup(self.releases.server.server_close)
        self.addCleanup(self.releases.server.shutdown)

    def get(self, path):
        with urllib.request.urlopen(f"http://127.0.0.1:{self.releases.server.server_port}{path}", timeout=5) as answer:
            return answer.read()

    def test_the_release_names_the_published_apk_as_github_does(self):
        self.releases.publish(b"apk bytes", 1002)

        release = json.loads(self.get("/latest"))

        self.assertEqual(release["tag_name"], "v0.1.1002")
        (asset,) = release["assets"]
        self.assertEqual((asset["name"], asset["size"]), ("minimal.apk", 9))
        self.assertEqual(asset["browser_download_url"], "http://10.0.2.2:8099/minimal.apk")
        self.assertEqual(self.get("/minimal.apk"), b"apk bytes")
        self.assertEqual(self.releases.checks, 1)

    def test_a_stalled_apk_stops_halfway_until_it_is_resumed(self):
        self.releases.publish(b"apk bytes!", 1002)
        self.releases.stalls.set()
        with urllib.request.urlopen(f"http://127.0.0.1:{self.releases.server.server_port}/minimal.apk", timeout=5) as answer:
            self.assertEqual(answer.read(5), b"apk b")
            self.releases.resumed.set()
            with self.assertRaises(http.client.IncompleteRead):
                answer.read()
        self.assertTrue(self.releases.stalls.is_set())

    def test_another_path_is_not_found(self):
        with self.assertRaises(urllib.error.HTTPError) as raised:
            self.get("/other")
        self.assertEqual(raised.exception.code, 404)
        raised.exception.close()


class Screen(unittest.TestCase):
    def test_the_install_button_of_old_and_new_android(self):
        for button in ("INSTALL", "Install", "Update"):
            with self.subTest(button):
                nodes = smoke.parse_nodes(INSTALLER.format(button=button))
                self.assertEqual(update.install_button(nodes).center, (750, 1150))
        self.assertIsNone(update.install_button(smoke.parse_nodes(INSTALLER.format(button="Open"))))

    def test_a_part_of_a_text_is_enough(self):
        nodes = smoke.parse_nodes(INSTALLER.format(button="Update"))
        self.assertTrue(update.says(nodes, "update this app"))
        self.assertFalse(update.says(nodes, "not signed"))


class InstalledVersion(unittest.TestCase):
    def test_is_read_from_dumpsys(self):
        self.assertEqual(update.installed_version("  Package [x]\n    versionCode=1002 minSdk=26 targetSdk=35\n"), 1002)

    def test_no_installed_app_fails_the_check(self):
        with self.assertRaisesRegex(smoke.CheckFailed, "not installed"):
            update.installed_version("Unable to find package")


if __name__ == "__main__":
    unittest.main()
