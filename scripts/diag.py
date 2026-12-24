"""Temporary: does a right swipe work after left ones, and who takes the touch when it does not?"""
import re, sys, time
from pathlib import Path
import emulator_smoke as s

out = Path("report"); out.mkdir(exist_ok=True)
log = (out / "diag.txt").open("w")
def say(*a):
    print(*a, flush=True); print(*a, file=log, flush=True)

s.shell("logcat -G 16M"); s.wait_until_calm()
smoke = s.Smoke(sys.argv[1], out)
smoke.install(); smoke.start(); smoke.become_home_app()

def back_log(lines=6):
    text = s.shell("dumpsys activity service com.android.systemui/.SystemUIService")
    (out / "sysui.txt").write_text(text)
    hits = re.findall(r"(?m)^.*(?:Gesture \\[|allowed=|mExcludeRegion|mUnrestrictedExcludeRegion).*$", text)
    return hits[-lines:]

def swipe(side, ms=1000):
    nodes = smoke.show_home()
    a, b = (5, 807) if side == "left" else (1075, 272)
    region = re.findall(r"(?m)^.*mSystemGestureExclusion.*$", s.shell("dumpsys window displays"))
    s.shell("logcat -c"); began = time.monotonic()
    s.shell(f"input swipe {a} 1584 {b} 1584 {ms}")
    took = time.monotonic() - began
    time.sleep(3)
    ok = s.find(smoke.dump(), "Search") is not None
    lines = [l.split("DrawerDiag: ")[1] for l in s.shell("logcat -d -s DrawerDiag").splitlines() if "DrawerDiag: " in l]
    say(f"  {side} opened={ok} took={took:.2f}s lines={len(lines)}: " + " | ".join(lines if not ok else lines[:2] + ["..."] + lines[-3:]))
    if not ok:
        say("   exclusion before:", region)
        for line in back_log(): say("   sysui:", line.strip())
    return ok

for name, order in (("LLLR", "LLLR"), ("LR", "LR"), ("RL", "RL"), ("LLLRRR", "LLLRRR")):
    for i in range(3):
        s.shell(f"am force-stop {s.PACKAGE}")
        say(f"{name} #{i + 1}")
        say(f"  => {''.join('+' if swipe({'L': 'left', 'R': 'right'}[side]) else '-' for side in order)}")
