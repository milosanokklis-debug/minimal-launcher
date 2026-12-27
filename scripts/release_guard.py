"""Stops a release that phones could not install over the one before, or that has no key to sign with.

usage: release_guard.py <new versionCode> <tag of the latest release, or "" when there is none>

Reads the RELEASE_* secrets from the environment. Exits with 1 and names what is wrong; never prints a secret.
"""

import sys


def problems(version_code, latest_tag, environment):
    """What stops the release, one line each."""
    return []


if __name__ == "__main__":
    sys.exit(__doc__)
