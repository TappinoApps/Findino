#!/usr/bin/env python3
"""Prüft auf einem Emulator das Update der Test-Version, die Startseite und den Release-Build.

  updatetest.py <gruppe> <ordner mit den APKs>

Die APKs: alt.apk (dieser Stand, versionCode 1), neu.apk (dieser Stand, versionCode 9000), store.apk (Release-Build),
master.apk (eine ältere veröffentlichte Test-Version mit dem Updater von master).
Heruntergeladen wird die echte neueste Test-Version von GitHub. Fotos und Protokolle landen in fotos/.
"""
import os, re, subprocess, sys, time, traceback
import xml.etree.ElementTree as ET

P = "ch.findino.app"
APKS = sys.argv[2] if len(sys.argv) > 2 else "apks"
FILES = f"/sdcard/Android/data/{P}/files/Download"
results = []
shots = 0


def adb(*args, timeout=90, check=False):
    r = subprocess.run(["adb", *args], capture_output=True, text=True, timeout=timeout)
    if check and r.returncode:
        raise RuntimeError(f"adb {' '.join(args)}: {r.stdout}{r.stderr}")
    return r.stdout.strip()


def sh(cmd, **kw):
    return adb("shell", cmd, **kw)


def foto(name):
    global shots
    shots += 1
    with open(f"fotos/{shots:02d}_{name}.png", "wb") as f:
        f.write(subprocess.run(["adb", "exec-out", "screencap", "-p"], capture_output=True, timeout=60).stdout)


def nodes():
    """Everything on the screen as (text, package, class, bounds, checked)."""
    for _ in range(4):
        sh("rm -f /data/local/tmp/ui.xml; uiautomator dump /data/local/tmp/ui.xml")
        xml = sh("cat /data/local/tmp/ui.xml")
        if xml.startswith("<?xml"):
            out = []
            for n in ET.fromstring(xml).iter("node"):
                b = list(map(int, re.findall(r"-?\d+", n.get("bounds"))))
                out.append((n.get("text") or n.get("content-desc") or "", n.get("package"), n.get("class"), b, n.get("checked") == "true"))
            return out
        time.sleep(1)
    return []


def texts():
    return [n[0] for n in nodes() if n[0]]


def find(pattern):
    return next((n for n in nodes() if re.search(pattern, n[0])), None)


def wait(pattern, secs=20):
    end = time.time() + secs
    while True:
        n = find(pattern)
        if n:
            return n
        if time.time() > end:
            foto("fehlt")
            raise AssertionError(f"«{pattern}» fehlt nach {secs} s. Zu sehen: {texts()[:14]}")
        time.sleep(0.5)


def absent(pattern, secs=4):
    time.sleep(secs)
    n = find(pattern)
    if n:
        foto("unerwartet")
        raise AssertionError(f"«{pattern}» ist unerwartet zu sehen")


def tap(pattern, secs=20):
    b = wait(pattern, secs)[3]
    sh(f"input tap {(b[0] + b[2]) // 2} {(b[1] + b[3]) // 2}")


def start():
    sh(f"am start -W -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -n {P}/.MainActivity")


def home():
    sh("input keyevent HOME")
    time.sleep(1.5)


def back():
    sh("input keyevent BACK")
    time.sleep(1)


def kill():
    """Ends the process like Android does for memory; unlike force-stop, the app stays a normal one."""
    home()
    for _ in range(10):
        sh(f"am kill {P}")
        time.sleep(1)
        if not sh(f"pidof {P}"):
            return
    sh(f"kill -9 $(pidof {P})")
    time.sleep(1)


def net(on):
    sh(f"cmd connectivity airplane-mode {'disable' if on else 'enable'}")
    end = time.time() + 60
    while time.time() < end:
        # CI blocks ping, so open a connection instead.
        if ("da" in sh("nc -w 3 api.github.com 443 < /dev/null > /dev/null 2>&1 && echo da")) == on:
            time.sleep(1)
            return
        time.sleep(1)
    if on:
        print(sh("settings get global airplane_mode_on; nc -w 3 api.github.com 443 < /dev/null; dumpsys connectivity | grep -m3 NetworkAgentInfo"))
        raise RuntimeError("Der Emulator kommt nicht ins Netz")
    raise RuntimeError("Der Emulator ist trotz Flugmodus im Netz")


def rotate(r):
    """0 is upright, 1 sideways (on a phone)."""
    sh(f"settings put system accelerometer_rotation 0; settings put system user_rotation {r}")
    sh(f"cmd window user-rotation lock {r} || cmd window set-user-rotation lock {r}")
    time.sleep(2.5)


def turn(r):
    """Turns the phone with the app in front and makes sure that the app really turned."""
    rotate(r)
    b = next(n[3] for n in nodes() if n[1] == P)
    assert (b[2] - b[0] > b[3] - b[1]) == bool(r), f"Nicht gedreht: {b}"


def version():
    return int(re.search(r"versionCode=(\d+)", sh(f"dumpsys package {P}")).group(1))


def downloads():
    """Findino's downloads in Android's list: (id, status, file); 200 is finished, 4xx is failed."""
    out = "\n".join(l for l in sh("content query --uri content://downloads/all_downloads --projection _id:status:_data:title").splitlines()
                    if "title=Findino" in l)
    return [(int(i), int(s), d) for i, s, d in re.findall(r"_id=(\d+), status=(\d+), _data=(.*?), title=", out)]


def downloaded(secs=240):
    end = time.time() + secs
    while time.time() < end:
        d = downloads()
        if d and d[-1][1] == 200:
            time.sleep(3)
            return d[-1]
        time.sleep(1)
    raise AssertionError(f"Download nicht fertig: {downloads()}")


def files():
    return [f for f in sh(f"ls {FILES} 2>/dev/null").split() if f]


def install(apk, *flags):
    out = adb("install", "-r", "-d", *flags, f"{APKS}/{apk}", timeout=240)
    assert "Success" in out, out
    time.sleep(5)  # Android still ends the old version for a moment.


def fresh(apk="alt.apk", allow=True):
    """A new installation without data or downloads, in the menu."""
    net(True)
    rotate(0)
    adb("uninstall", P)
    for i, _, _ in downloads():
        sh(f"content delete --uri content://downloads/all_downloads/{i}")
    install(apk)
    if allow:
        sh(f"appops set {P} REQUEST_INSTALL_PACKAGES allow")
    start()


def offered():
    """Waits for the offer; GitHub sometimes refuses the shared address of CI, then the app has to look again."""
    for _ in range(6):
        try:
            return wait("ist da. Du hast", 12)
        except AssertionError:
            github()
            home()
            start()
    raise AssertionError("Kein Update angeboten (hat GitHub mit 403 geantwortet?)")


def github():
    """Tells whether GitHub refuses to answer (at most 60 requests an hour for each address)."""
    url = "https://api.github.com/repos/TappinoApps/Findino/releases?per_page=1"
    pc = subprocess.run(["curl", "-sI", "-m", "10", url], capture_output=True, text=True).stdout
    print("  GitHub vom PC:", re.findall(r"(?i)^(?:HTTP.*|x-ratelimit-(?:remaining|reset).*)$", pc, re.M),
          flush=True)
    return "x-ratelimit-remaining: 0" not in pc.lower()


def solve(ok=True):
    a, b = map(int, re.search(r"(\d+) × (\d+)", wait(r"Bitte rechne")[0]).groups())
    time.sleep(0.5)
    sh(f"input text {a * b if ok else 1}")
    sh("input keyevent ENTER")
    time.sleep(0.7)


def begin_paused():
    """Starts the download from the menu and cuts the network, so it is certainly still loading."""
    offered()
    tap("^Herunterladen$")
    solve()
    net(False)
    wait("Wird geladen")
    assert downloads() and downloads()[-1][1] != 200, f"Schon fertig: {downloads()}"


def ready_offline():
    """A finished download, the app closed."""
    fresh()
    begin_paused()
    home()
    net(True)
    downloaded()


INSTALLER = r"(?i)update this app|install this app|do you want to (update|install)"


# ---------- Update ----------

def t_full_update():
    fresh(allow=False)
    assert version() == 1
    offered()
    foto("angebot")
    tap("^Herunterladen$")
    wait("Nur für Eltern")
    assert not downloads(), "Download ohne Rechenaufgabe"
    foto("rechenaufgabe")
    solve(ok=False)
    wait("Nur für Eltern")
    assert not downloads(), "Download trotz falscher Antwort"
    solve()
    wait("Wird geladen")
    foto("wird_geladen")
    downloaded()
    # Android first asks whether Findino may install apps.
    tap(r"(?i)^settings$", 30)
    n = wait(r"(?i)allow from this source")
    foto("erlaubnis")
    tap(r"(?i)allow from this source")
    time.sleep(1)
    if not find(INSTALLER):
        back()
    wait(INSTALLER, 30)
    foto("installer")
    tap(r"(?i)^(update|install)$")
    end = time.time() + 120
    while time.time() < end and version() == 1:
        time.sleep(2)
    assert version() > 1, "Nicht installiert"
    print("  installiert: test-%d" % version())
    # The next version finds the finished download and has to delete it.
    assert files(), "Die APK fehlt schon"
    install("neu.apk")
    start()
    time.sleep(6)
    assert not files() and not downloads(), f"Übrig: {files()} {downloads()}"


def t_leave_with_loading_open():
    fresh()
    begin_paused()
    home()
    net(True)
    downloaded()
    start()
    wait("^Jetzt installieren$")
    foto("jetzt_installieren")
    assert not find("Wird geladen"), "Alte Box noch da"
    n = len(downloads())
    tap("^Jetzt installieren$")
    solve()
    wait(INSTALLER, 30)
    assert len(downloads()) == n == 1


def t_leave_with_loading_closed():
    fresh()
    begin_paused()
    tap("^OK$")
    home()
    net(True)
    downloaded()
    start()
    wait("^Jetzt installieren$")


def t_leave_and_kill():
    fresh()
    begin_paused()
    kill()
    net(True)
    downloaded()
    start()
    wait("^Jetzt installieren$")
    # Closed again: the next start offers the same file.
    tap("^Später$")
    absent("Jetzt installieren")
    kill()
    start()
    wait("^Jetzt installieren$")
    assert len(downloads()) == 1


def t_kill_while_loading():
    fresh()
    begin_paused()
    kill()
    start()
    wait("Wird geladen")
    net(True)
    # In front, the finished download opens the installer by itself.
    downloaded()
    wait(INSTALLER, 30)


# ---------- Rotation ----------

def turned(pattern, name):
    for r in (1, 0):
        turn(r)
        wait(pattern, 12)
        foto(f"{name}_{'quer' if r else 'hoch'}")


def t_rotate_offer_and_gate():
    fresh()
    offered()
    turned("^Herunterladen$", "angebot")
    tap("^Herunterladen$")
    wait("Nur für Eltern")
    turn(1)
    wait("^Herunterladen$", 12)
    foto("aufgabe_quer")
    turn(0)
    wait("^Herunterladen$", 12)
    # Declined: it does not come back by turning.
    tap("^Später$")
    absent("^Herunterladen$")
    turn(1)
    absent("^Herunterladen$")


def t_rotate_loading_and_ready():
    fresh()
    begin_paused()
    turned("Wird geladen", "laden")
    home()
    net(True)
    downloaded()
    start()
    wait("^Jetzt installieren$")
    turned("^Jetzt installieren$", "bereit")
    tap("^Jetzt installieren$")
    wait("Nur für Eltern")
    turn(1)
    wait("^Jetzt installieren$", 12)


def t_rotate_failed():
    failed()
    for r in (1, 0):
        turn(r)
        wait("^Nochmals versuchen$|^Herunterladen$", 20)
        foto(f"fehler_{r}")


# ---------- Installer ----------

def t_cancel_installer():
    ready_offline()
    start()
    for again in range(2):
        tap("^Jetzt installieren$")
        solve()
        wait(INSTALLER, 30)
        tap(r"(?i)^cancel$")
        time.sleep(2)
        foto("abgebrochen")
        # Leave and open the app again, the process still running.
        home()
        start()
        wait("^Jetzt installieren$", 12)
    kill()
    start()
    wait("^Jetzt installieren$")
    assert len(downloads()) == 1 and downloads()[0][1] == 200


def t_cancel_automatic_installer():
    fresh()
    begin_paused()
    net(True)
    downloaded()
    wait(INSTALLER, 30)
    tap(r"(?i)^cancel$")
    time.sleep(2)
    home()
    start()
    wait("^Jetzt installieren$", 12)
    assert len(downloads()) == 1


# ---------- Without a connection, failures ----------

def t_start_offline():
    fresh()
    kill()
    net(False)
    start()
    absent("Neue Version|Hat nicht geklappt", 6)
    # Another page and back to the menu.
    tap("^Suchbilder$")
    time.sleep(2)
    net(True)
    back()
    offered()


def fill():
    """Leaves too little room for the APK (about 125 MB), but enough for Android itself, so that Android really fails the download."""
    free = int(sh("df -k /data | tail -1").split()[3])
    sh(f"fallocate -l {free - 110 * 1024}K /data/local/tmp/voll", timeout=120)


def failed():
    sh("rm -f /data/local/tmp/voll")
    fresh()
    offered()
    fill()
    tap("^Herunterladen$")
    solve()
    try:
        wait("Hat nicht geklappt", 60)
    except AssertionError as e:
        raise AssertionError(f"{e} {downloads()} {sh('df -k /data | tail -1')}")
    finally:
        sh("rm -f /data/local/tmp/voll")


def t_failed_download():
    failed()
    foto("fehler")
    print("  Downloads:", downloads())
    tap("^Nochmals versuchen$")
    wait("Nur für Eltern")
    solve()
    wait("Wird geladen")
    downloaded()
    wait(INSTALLER, 30)


def t_cancelled_in_front():
    """The download disappears, as when it is cancelled in the notifications."""
    fresh()
    begin_paused()
    sh(f"content delete --uri content://downloads/all_downloads/{downloads()[-1][0]}")
    net(True)
    wait("^Herunterladen$", 15)
    assert not find("Wird geladen"), "Alte Box noch da"


def t_failed_while_away():
    # 198: no room, which Android ends without a message; 498: failed for good.
    for killed, status in ((False, 198), (True, 498)):
        fresh()
        begin_paused()
        home()
        if killed:
            kill()
        # A full disk also breaks Android's own services here, so the failure is entered by hand.
        print(sh("sqlite3 /data/data/com.android.providers.downloads/databases/downloads.db "
                 f"'update downloads set status={status} where _id={downloads()[-1][0]}' 2>&1"))
        assert downloads()[-1][1] == status, downloads()
        # Still offline: with a connection, Android would try the one without room again.
        start()
        wait("Hat nicht geklappt")
        assert not find("Wird geladen"), "Alte Box noch da"
        net(True)
    tap("^Nochmals versuchen$")
    solve()
    wait("Wird geladen")
    downloaded()
    wait(INSTALLER, 30)


# ---------- Old files ----------

def t_delete_old():
    # The updater of master puts its APK into the public folder Downloads.
    fresh("master.apk")
    offered()
    tap("^Herunterladen$")
    old = downloaded()[2]
    print("  alter Download:", old)
    assert "yes" in sh(f"test -e '{old}' && echo yes")
    install("alt.apk")
    kill()
    start()
    time.sleep(8)
    assert "yes" not in sh(f"test -e '{old}' && echo yes"), f"{old} ist noch da"
    # A download that was finished but overtaken by a newer installation.
    ready_offline()
    assert files()
    install("neu.apk")
    start()
    time.sleep(6)
    assert not files() and not downloads(), f"Übrig: {files()} {downloads()}"


def t_parent_area():
    fresh()
    offered()
    tap("^Später$")
    tap("^Elternbereich$")
    solve()
    wait("^Sprechtempo$")
    for _ in range(12):
        if find("Nach Update suchen"):
            break
        sh("input swipe 500 1500 500 700 300")
    foto("elternbereich")
    tap("Nach Update suchen")
    wait("^Herunterladen$", 20)
    tap("^Herunterladen$")
    wait("Wird geladen")  # already in the parents' area: no second sum


# ---------- Start page ----------

SIZES = {  # size in pixels, density, text size: the dp sizes of real devices
    "handy_klein_320x568": ("640x1136", 320, 1.0),
    "handy_360x640": ("720x1280", 320, 1.0),
    "handy_360x780": ("1080x2340", 480, 1.0),
    "handy_411x914": ("1080x2400", 420, 1.0),
    "handy_360x780_schrift_1.3": ("1080x2340", 480, 1.3),
    "tablet_klein_600x960": ("1200x1920", 320, 1.0),
    "tablet_800x1280": ("1600x2560", 320, 1.0),
}


def t_start_page():
    fresh()
    for w in ("window_animation_scale", "transition_animation_scale", "animator_duration_scale"):
        sh(f"settings put global {w} 0")
    # Without a connection no box about an update covers the page.
    home()
    net(False)
    kill()
    start()
    bad = []
    for name, (size, density, font) in SIZES.items():
        w, h = map(int, size.split("x"))
        for way in ("hoch", "quer"):
            sw, shh = (w, h) if way == "hoch" else (h, w)
            sh(f"wm size {sw}x{shh}; wm density {density}; settings put system font_scale {font}")
            time.sleep(4)
            start()
            time.sleep(3)
            foto(f"{name}_{way}")
            seen = [n for n in nodes() if n[1] == P]
            # The lowest and the outermost things: all in view without scrolling, and nothing on top of each other.
            boxes = {}
            for label in ("Sticker-Album", "Elternbereich", "Was möchtest", "Fips' Geschichten", "10 Gesch|.* Geschichten zum", "0 von 90", "Suchbilder", ".* Welten,", "0 von 227", "Fips sucht", "Hör zu"):
                n = next((n for n in seen if re.match(label, n[0])), None)
                if n:
                    boxes[label] = n[3]
                elif label != "Was möchtest" or way == "hoch":
                    bad.append(f"{name}_{way}: {label} fehlt")
            for a, x in boxes.items():
                if x[3] - x[1] < 6 or x[2] > sw or x[3] > shh:
                    bad.append(f"{name}_{way}: {a} abgeschnitten {x}")
                for b, y in boxes.items():
                    if a < b and min(x[2], y[2]) > max(x[0], y[0]) and min(x[3], y[3]) > max(x[1], y[1]):
                        bad.append(f"{name}_{way}: {a} {x} überlappt {b} {y}")
    sh("settings put system font_scale 1.0")
    sh("wm size reset; wm density reset")
    assert not bad, "; ".join(bad)


# ---------- Release build ----------

def t_release():
    adb("uninstall", P)
    install("store.apk")
    rights = re.findall(r"android\.permission\.\w+", sh(f"dumpsys package {P} | sed -n '/requested permissions/,/User 0/p'"))
    assert not rights, f"Rechte: {rights}"
    start()
    wait("^Suchbilder$", 30)
    absent("Neue Version", 6)
    tap("^Elternbereich$")
    solve()
    wait("^Sprechtempo$")
    seen = set()
    for i in range(14):
        seen |= set(texts())
        if "Fertig" in seen:
            break
        sh("input swipe 500 1500 500 800 400")
        time.sleep(0.5)
    foto("elternbereich_release")
    assert "Fertig" in seen and "Daten" in seen, f"Ende nicht erreicht: {seen}"
    assert not [t for t in seen if re.search("Version|Update|Installiert", t)], seen


GROUPS = {
    "update": [t_full_update, t_leave_with_loading_open, t_leave_with_loading_closed],
    "beenden": [t_leave_and_kill, t_kill_while_loading, t_delete_old],
    "drehen": [t_rotate_offer_and_gate, t_rotate_loading_and_ready, t_rotate_failed],
    "abbruch": [t_cancel_installer, t_cancel_automatic_installer, t_parent_area],
    "netz": [t_start_offline, t_failed_download, t_cancelled_in_front, t_failed_while_away],
    "startseite": [t_start_page],
    "release": [t_release],
}


def main():
    os.makedirs("fotos", exist_ok=True)
    adb("root")
    time.sleep(3)
    adb("wait-for-device")
    sh("settings put system accelerometer_rotation 0; settings put secure immersive_mode_confirmations confirmed")
    # A stylus hint and the keyboard's own hints would cover the sum.
    sh("settings put secure stylus_handwriting_enabled 0; settings put secure show_ime_with_hard_keyboard 0")
    # A new Android changes its look some time after booting, which rebuilds the screens: wait until that is over.
    before, end = None, time.time() + 90
    while time.time() < end:
        now = sh("logcat -d -b events -s configuration_changed | grep -c configuration_changed")
        if now == before:
            break
        before = now
        time.sleep(20)
    sh("logcat -c; logcat -G 8M")
    if not github() and sys.argv[1] not in ("startseite", "release"):
        sys.exit("GitHub antwortet dieser Adresse gerade nicht mehr (Grenze pro Stunde): Job nochmals starten.")
    for t in GROUPS[sys.argv[1]]:
        began = time.time()
        try:
            t()
            results.append((t.__name__, "ok"))
        except Exception as e:
            foto("fehler_" + t.__name__)
            traceback.print_exc()
            results.append((t.__name__, f"FEHLER {e}"))
        sh("rm -f /data/local/tmp/voll")
        print(f"{results[-1][0]}: {results[-1][1]} ({time.time() - began:.0f} s)", flush=True)
    crashes = adb("logcat", "-d", "-s", "AndroidRuntime:E")
    with open("fotos/protokoll.txt", "w") as f:
        f.write(adb("logcat", "-d", "-v", "time", "-s", "AndroidRuntime:*", "DownloadManager:*", "ActivityTaskManager:I"))
        # Every rebuild of a screen, for example because Android changed its colors just after booting.
        f.write("\n" + adb("logcat", "-d", "-v", "time", "-b", "events", "-s", "wm_relaunch_activity", "wm_relaunch_resume_activity",
                           "am_relaunch_activity", "am_relaunch_resume_activity", "am_proc_died", "configuration_changed"))
    mine = f"Process: {P}" in crashes
    if mine:
        print(crashes)
    sys.exit(1 if mine or any(r != "ok" for _, r in results) else 0)


if __name__ == "__main__":
    main()
