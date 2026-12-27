"""Tests of release_guard.py."""

import os
import subprocess
import sys
import unittest
from pathlib import Path

import release_guard as guard

GUARD = Path(guard.__file__)
SECRETS = {
    "RELEASE_KEYSTORE_BASE64": "keystore-value",
    "RELEASE_KEYSTORE_PASSWORD": "store-password-value",
    "RELEASE_KEY_ALIAS": "alias-value",
    "RELEASE_KEY_PASSWORD": "key-password-value",
}


class VersionCode(unittest.TestCase):
    def test_higher_than_the_latest_release_passes(self):
        self.assertEqual(guard.problems("220", "v0.1.219", SECRETS), [])

    def test_is_compared_as_a_number(self):
        self.assertEqual(guard.problems("1000", "v0.1.999", SECRETS), [])

    def test_the_first_release_passes(self):
        self.assertEqual(guard.problems("220", "", SECRETS), [])

    def test_equal_or_lower_fails_with_both_numbers(self):
        for code in ("219", "218"):
            with self.subTest(code):
                (problem,) = guard.problems(code, "v0.1.219", SECRETS)
                self.assertIn(code, problem)
                self.assertIn("v0.1.219", problem)

    def test_an_unreadable_tag_or_version_code_fails(self):
        for code, tag in (("220", "nightly"), ("220", "v0.1.219-beta"), ("220", "v0.1."), ("", ""), ("2x", "v0.1.1")):
            with self.subTest(code=code, tag=tag):
                self.assertEqual(len(guard.problems(code, tag, SECRETS)), 1)


class Secrets(unittest.TestCase):
    def test_a_missing_or_empty_one_is_named(self):
        for name in SECRETS:
            without = {other: value for other, value in SECRETS.items() if other != name}
            for environment in (without, {**SECRETS, name: ""}):
                with self.subTest(name, empty=name in environment):
                    (problem,) = guard.problems("220", "v0.1.219", environment)
                    self.assertIn(name, problem)

    def test_the_command_fails_with_the_names_and_prints_no_value(self):
        done = self.run_guard("219", "v0.1.219", {**SECRETS, "RELEASE_KEY_ALIAS": ""})
        self.assertEqual(done.returncode, 1)
        output = done.stdout + done.stderr
        self.assertIn("RELEASE_KEY_ALIAS", output)
        self.assertIn("v0.1.219", output)
        for value in SECRETS.values():
            self.assertNotIn(value, output)

    def test_the_command_passes_a_good_release(self):
        self.assertEqual(self.run_guard("220", "v0.1.219", SECRETS).returncode, 0)

    def run_guard(self, code, tag, secrets):
        environment = {"PATH": os.environ["PATH"], **secrets}
        return subprocess.run([sys.executable, GUARD, code, tag], env=environment, capture_output=True, text=True)


if __name__ == "__main__":
    unittest.main()
