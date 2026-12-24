"""Temporary: how often does the first swipe after a cold start open the drawer, and what does the app see?"""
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
s.adb_bytes("root"); time.sleep(5); s.adb_bytes("wait-for-device")

info = s.shell("getevent -p")
device = None
for block in re.split(r"add device \d+: ", info)[1:]:
    x = re.search(r"\b0035\s+: value -?\d+, min 0, max (\d+)", block); y = re.search(r"\b0036\s+: value -?\d+, min 0, max (\d+)", block)
    if x and y:
        name = re.search(r'name:\s+"(.*)"', block)[1]
        say("touch device", block.split()[0], name, x[1], y[1])
        if device is None or name.endswith("multi_touch_1"):
            device = (block.split()[0], int(x[1]), int(y[1]))
path, mx, my = device
W, H = 1080, 2400

def kernel(side, ms):
    n = max(6, ms // 20)
    a, b = (5, 805) if side == "left" else (1075, 275)
    y = int(H * .66 * my / H)
    e = lambda t, c, v: f"sendevent {path} {t} {c} {v}"
    X = lambda px: int(px * mx / W)
    lines = [e(3,47,0), e(3,57,7), e(3,53,X(a)), e(3,54,y), e(3,58,100), e(1,330,1), e(0,0,0)]
    for i in range(1, n + 1):
        lines += [e(3,53,X(a + (b - a) * i / n)), e(0,0,0)]
    lines += [e(3,57,4294967295), e(1,330,0), e(0,0,0)]
    Path("swipe.sh").write_text("\n".join(lines) + "\n")
    s.adb_bytes("push", "swipe.sh", "/data/local/tmp/swipe.sh")
    s.shell("sh /data/local/tmp/swipe.sh")

def tool(side, ms):
    a, b = (5, 807) if side == "left" else (1075, 272)
    s.shell(f"input swipe {a} 1584 {b} 1584 {ms}")

for name, swipe, ms in (("input", tool, 300), ("kernel", kernel, 300), ("input", tool, 1000)):
    opened = 0
    for i in range(8):
        side = ("left", "right")[i % 2]
        s.shell(f"am force-stop {s.PACKAGE}"); smoke.show_home(); time.sleep(2)
        s.shell("logcat -c"); started = time.monotonic(); swipe(side, ms); took = time.monotonic() - started
        time.sleep(3)
        ok = s.find(smoke.dump(), "Search") is not None; opened += ok
        lines = [l.split("DrawerDiag: ")[1] for l in s.shell("logcat -d -s DrawerDiag").splitlines() if "DrawerDiag: " in l]
        say(f"{name} {ms} {side} opened={ok} took={took:.2f}s drags={len(lines)}: " + " | ".join(lines[:3] + ["..."] + lines[-4:]))
    say(f"== {name} {ms}: {opened} of 8 opened")
