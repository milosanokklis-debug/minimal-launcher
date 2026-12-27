"""Stops a release that phones could not install over the one before, or that has no key to sign with.

usage: release_guard.py <new versionCode> <tag of the latest release, or "" when there is none>

Reads the RELEASE_* secrets from the environment. Exits with 1 and names what is wrong; never prints a secret.
"""

import os
import re
import sys

SECRETS = ("RELEASE_KEYSTORE_BASE64", "RELEASE_KEYSTORE_PASSWORD", "RELEASE_KEY_ALIAS", "RELEASE_KEY_PASSWORD")


def problems(version_code, latest_tag, environment):
    """What stops the release, one line each."""
    found = [f"The secret {name} is missing or empty" for name in SECRETS if not environment.get(name)]
    released = re.fullmatch(r"v\d+\.\d+\.(\d+)", latest_tag, re.ASCII)
    if not re.fullmatch(r"\d+", version_code, re.ASCII):
        found.append(f"The versionCode {version_code!r} is not a number")
    elif latest_tag and not released:
        found.append(f"The latest release has the tag {latest_tag!r}, which does not end in a versionCode")
    elif released and int(version_code) <= int(released[1]):
        found.append(f"The versionCode {version_code} is not higher than that of the latest release, {latest_tag}")
    return found


def main(arguments):
    if len(arguments) != 2:
        sys.exit(__doc__)
    found = problems(*arguments, os.environ)
    for problem in found:
        print(f"::error::{problem}")
    return int(bool(found))


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
