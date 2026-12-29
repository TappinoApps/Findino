#!/usr/bin/env python3
"""Macht im Emulator die Bilder für Google Play aus dem Release-Build: storebilder.py <release.apk>, Ergebnis in fotos/.

Handy 1080 x 1920 (hoch), Tablet 1920 x 1080 (quer): beides 9:16 wie von Google Play verlangt.
"""
import json, os, sys, time
from xml.sax.saxutils import escape

APK = sys.argv[1]
sys.argv = [sys.argv[0]]
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from updatetest import P, adb, nodes, sh, start, tap, wait  # noqa: E402
import subprocess  # noqa: E402

LEVELS = {p["id"]: p for p in json.load(open("app/src/main/assets/levels/levels.json"))}
DATA = f"/data/data/{P}/shared_prefs"


def state(theme="light"):
    """Some progress, in the form that Store.kt saves, so that the album and the bars are not empty."""
    done = [i for i in LEVELS if i[-1] in "1258"]
    s = {"stars": {i: 3 for i in done}, "seen": list(LEVELS), "solved": done, "chapters": list(range(14)), "part": 2,
         "set": {"voice": True, "mute": True, "theme": theme}}
    xml = "<?xml version='1.0' encoding='utf-8' standalone='yes' ?>\n<map><string name=\"state\">" + escape(json.dumps(s), {'"': "&quot;"}) + "</string></map>"
    open("state.xml", "w").write(xml)
    sh(f"am force-stop {P}")
    adb("push", "state.xml", "/data/local/tmp/state.xml")
    sh(f"mkdir -p {DATA}; cp /data/local/tmp/state.xml {DATA}/findino.xml; chown -R $(stat -c %u:%g /data/data/{P}) {DATA}; restorecon -R {DATA}")


def shoot(name, wait_s=3):
    time.sleep(wait_s)
    with open(f"fotos/{name}.png", "wb") as f:
        f.write(subprocess.run(["adb", "exec-out", "screencap", "-p"], capture_output=True, timeout=60).stdout)


def game(name, pair, found):
    """Opens a picture and finds the first [found] differences with real taps."""
    sh(f"am start -W -n {P}/.GameActivity --es mode pair --es pair {pair}")
    time.sleep(6)
    p = LEVELS[pair]
    # The two pictures are the biggest views without children on the screen.
    views = sorted((n for n in nodes() if n[1] == P and n[2] == "android.view.View"), key=lambda n: -(n[3][2] - n[3][0]) * (n[3][3] - n[3][1]))
    b = views[0][3]
    print(name, [v[3] for v in views[:3]], flush=True)
    for d in sorted(p["diffs"], key=lambda d: -d["r"])[:found]:
        x = b[0] + (b[2] - b[0]) * d["x"] / p["w"]
        y = b[1] + (b[3] - b[1]) * d["y"] / p["h"]
        sh(f"input tap {x:.0f} {y:.0f}")
        time.sleep(1.5)
    shoot(name, 2)
    sh("input keyevent BACK")


def tidy():
    """The status bar for pictures: 9:30, full battery, no notifications."""
    sh("settings put global sysui_demo_allowed 1")
    for c in ("enter", "clock -e hhmm 0930", "battery -e level 100 -e plugged false", "network -e wifi show -e level 4", "notifications -e visible false"):
        sh(f"am broadcast -a com.android.systemui.demo -e command {c}")


def device(kind, size, density, games):
    sh(f"wm size {size}; wm density {density}")
    time.sleep(10)
    tidy()
    state()
    start()
    wait("^Suchbilder$", 40)
    shoot(f"{kind}-1-start", 4)
    for i, (pair, found) in enumerate(games):
        game(f"{kind}-{i + 2}-{pair}", pair, found)
    n = len(games) + 2
    sh(f"am start -W -n {P}/.PicturesActivity")
    shoot(f"{kind}-{n}-suchbilder", 7)
    sh(f"am start -W -n {P}/.StoryActivity")
    shoot(f"{kind}-{n + 1}-geschichten", 7)
    sh(f"am force-stop {P}")
    start()
    tap("^Sticker-Album")
    shoot(f"{kind}-{n + 2}-album", 7)
    state("dark")
    game(f"{kind}-{n + 3}-nacht", "all1", 2)


os.makedirs("fotos", exist_ok=True)
adb("root")
time.sleep(3)
adb("wait-for-device")
print(adb("install", "-r", APK, timeout=240))
sh("settings put system accelerometer_rotation 0; settings put secure immersive_mode_confirmations confirmed")
for w in ("window_animation_scale", "transition_animation_scale"):
    sh(f"settings put global {w} 0")
device("handy", "1080x1920", 420, [("hof1", 3), ("meer1", 2), ("dsch1", 3)])
# Just under 600 dp high: from there on, Android shows a taskbar with the logos of other apps.
device("tablet", "1920x1080", 300, [("hof1", 3), ("meer1", 2), ("dsch1", 3)])
