"""Drives Minimal on a running Android emulator over adb and reports what works."""


def parse_nodes(dump):
    raise NotImplementedError


def find(nodes, label):
    raise NotImplementedError


def app_problems(logcat):
    raise NotImplementedError
