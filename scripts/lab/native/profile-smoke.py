"""Fail-closed real-device-runtime smoke of the exact signed offline sample.

Only a disposable API 35 CI emulator is allowed; no phone, stable channel,
production data, networking permission, test keys, or debug APK.
"""
import argparse
import hashlib
import os
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET
from pathlib import Path

PACKAGE = "id.lajur.lab.profile.sample"
ACTIVITY = PACKAGE + "/id.lajur.lab.MainActivity"
SERIAL = "emulator-5554"
DUMP = "/data/local/tmp/lajur-profile-smoke.xml"


def adb(*args, timeout=30, check=True):
    result = subprocess.run(["adb", "-s", SERIAL, *args], capture_output=True,
                            text=True, timeout=timeout, check=False)
    if check and result.returncode:
        raise RuntimeError(f"adb {args[0]} failed: {result.stderr.strip()[:400]}")
    return result.stdout.strip()


def matches(node, labels):
    # Compose text and content descriptions may be merged into a single
    # accessibility node. Never use substring matches for actionable controls.
    tag = DOCK_IDS.get(labels)
    if tag and node.get("resource-id") == tag:
        return True
    return any(node.get(attr, "") in labels for attr in ("text", "content-desc"))


def resolve(nodes, labels, clickable, selected):
    # Compose can place a tab's description on a virtual child while its
    # parent owns selected and click. Never pair siblings or infer selection
    # from a title, position or the absence of a crash.
    parents = {child: parent for parent in nodes for child in parent}
    tagged = DOCK_IDS.get(labels)
    if tagged and any(n.get("resource-id") in DOCK_IDS.values() for n in nodes):
        candidates = [n for n in nodes if n.get("resource-id") == tagged]
    else:
        candidates = [n for n in nodes if matches(n, labels)]
    for node in candidates:
        if selected:
            while node is not None and node.get("selected") != "true":
                node = parents.get(node)
            if node is None:
                continue
        if clickable:
            if node.get("enabled") != "true":
                continue
            if tagged and node.get("clickable") != "true":
                continue
        try:
            return center(node.get("bounds", ""))
        except ValueError:
            continue
    return None


def center(bounds):
    match = re.fullmatch(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", bounds)
    if not match:
        raise ValueError("Invalid UI bounds")
    x1, y1, x2, y2 = map(int, match.groups())
    if x2 <= x1 or y2 <= y1:
        raise ValueError("Empty UI bounds")
    return str((x1 + x2) // 2), str((y1 + y2) // 2)


def crash_buffer():
    return adb("logcat", "-b", "crash", "-d", "-v", "threadtime", check=False)


def assert_no_crash():
    if PACKAGE in crash_buffer():
        raise RuntimeError("The exact Profile sample appears in Android's crash buffer")


def process():
    assert_no_crash()
    pid = adb("shell", "pidof", PACKAGE, check=False)
    if not pid or not pid.isdigit():
        raise RuntimeError("Profile sample process not running")
    return pid


def wait_boot():
    adb("wait-for-device", timeout=180)
    deadline = time.monotonic() + 240
    while time.monotonic() < deadline:
        if adb("shell", "getprop", "sys.boot_completed", check=False) == "1":
            break
        time.sleep(3)
    else:
        raise RuntimeError("API 35 boot timeout")
    if (adb("shell", "getprop", "ro.kernel.qemu") != "1" or
            adb("shell", "getprop", "ro.build.version.sdk") != "35"):
        raise RuntimeError("Refusing anything except the disposable API 35 emulator")


def profile_focused(window_state):
    # A running process is not proof that UIAutomator can see its foreground
    # window. Match the current focused window, never a background window.
    return bool(re.search(r"^\s*mCurrentFocus=Window\{[^}\n]*\s" +
                          re.escape(PACKAGE) + r"/", window_state, re.MULTILINE))


def wait_foreground(pid):
    deadline = time.monotonic() + 30
    while time.monotonic() < deadline:
        if process() != pid:
            raise RuntimeError("Unexpected process restart during launch")
        if profile_focused(adb("shell", "dumpsys", "window", "windows")):
            return
        time.sleep(.75)
    raise RuntimeError("Profile activity not in foreground after launch")


def start():
    assert_no_crash()
    # Only called after wait_boot verifies the disposable API 35 emulator.
    # Keep its display awake across installation, cold restarts and hierarchy
    # inspection. A lock screen can otherwise yield zero package nodes despite
    # an alive process and am start returning Status: ok.
    adb("shell", "input", "keyevent", "KEYCODE_WAKEUP")
    adb("shell", "wm", "dismiss-keyguard")
    adb("shell", "am", "force-stop", PACKAGE)
    result = adb("shell", "am", "start", "-W", "-n", ACTIVITY, timeout=60)
    if "Status: ok" not in result:
        raise RuntimeError("Activity did not start")
    pid = process()
    wait_foreground(pid)
    return pid


def dump():
    # Remove only our own temporary synthesized XML; stale dumps cannot pass.
    adb("shell", "rm", "-f", DUMP)
    adb("shell", "uiautomator", "dump", DUMP, timeout=22, check=False)
    xml = adb("shell", "cat", DUMP, check=False)
    if not xml:
        return []
    try:
        root = ET.fromstring(xml)
    except ET.ParseError:
        return []
    return [node for node in root.iter("node") if node.get("package") == PACKAGE]


def locate(labels, pid, *, clickable=False, selected=False, scroll=False, timeout=45):
    deadline = time.monotonic() + timeout
    attempts = 0
    nodes = []
    timeouts = 0
    while time.monotonic() < deadline:
        if process() != pid:
            raise RuntimeError("Unexpected process restart")
        try:
            nodes = dump()
        except subprocess.TimeoutExpired:
            timeouts += 1
            continue
        xy = resolve(nodes, labels, clickable, selected)
        if xy is not None:
            if process() != pid:
                raise RuntimeError("Process crashed during hierarchy inspection")
            return xy
        attempts += 1
        if scroll and attempts in (2, 4):
            adb("shell", "input", "swipe", "360", "1280", "360", "500", "350")
        time.sleep(.6)
    process_id = process()
    if process_id != pid:
        raise RuntimeError("Unexpected process restart at timeout")
    # Allowlisted synthetic controls only. No XML, arbitrary user text or IDs.
    controls = [key[0] for key in KNOWN if any(matches(n, key) for n in nodes)]
    active = [key[0] for key in DOCK_IDS if resolve(nodes, key, False, True)]
    focused = profile_focused(adb("shell", "dumpsys", "window", "windows", check=False))
    print(f"PROFILE STATE nodes={len(nodes)} attempts={attempts} timeouts={timeouts} foreground={focused} "
          f"controls={controls} selected={active}", file=sys.stderr, flush=True)
    raise RuntimeError("Expected visible control/state absent: " + " / ".join(labels))


def tap(labels, pid, *, scroll=False):
    print('PROFILE TOUCH: ' + labels[0], file=sys.stderr, flush=True)
    x, y = locate(labels, pid, clickable=True, scroll=scroll)
    # A genuine down/hold/up sequence; semantics performClick alone skips
    # the press animation that owners actually exercise on a touchscreen.
    adb("shell", "input", "swipe", x, y, x, y, "180")
    time.sleep(.35)
    if process() != pid:
        raise RuntimeError("Unexpected process restart after touch")


def expect(labels, pid, *, selected=False):
    print('PROFILE EXPECT: ' + labels[0], file=sys.stderr, flush=True)
    locate(labels, pid, selected=selected)


def dismiss_keyboard(pid):
    ime = adb("shell", "dumpsys", "input_method")
    if re.search(r"\b(?:mInputShown|mIsInputViewShown|isInputViewShown)=true\b", ime):
        adb("shell", "input", "keyevent", "4")
        time.sleep(.4)
        assert process() == pid


EMPTY = ("Create empty book", "Buat buku kosong")
DEMO = ("Explore sample data", "Jelajahi data contoh")
TEMP = ("Use temporarily", "Gunakan sementara")
SAVE = ("Save on this device", "Simpan di HP ini")
BACK = ("Back", "Kembali")
HOME = ("Home", "Dasbor")
JOURNAL = ("Journal", "Jurnal")
ACCOUNTS = ("Accounts", "Akun")
ANALYSIS = ("Analysis", "Analisis")
ADD = ("Add transaction", "Tambah transaksi")
CLOSE = ("Close", "Tutup")
ZERO = ("Rp0",)
NO_ENTRIES = ("No entries yet", "Jurnal masih kosong")
AMOUNT = ("Amount in rupiah", "Jumlah rupiah")
RECORD_EXPENSE = ("Record expense", "Catat pengeluaran")
OPENING = ("Opening cash", "Saldo awal tunai")
OPENING_TOTAL = ("Rp125,000", "Rp125.000")
# Use positive balances for the final exact check; an expense is never accepted
# as a negative closing balance in this journey.
POSITIVE_TOTAL = ("Rp112,500", "Rp112.500")


DOCK_IDS = {HOME: "Dashboard", ACCOUNTS: "Accounts", JOURNAL: "Journal",
            ANALYSIS: "Analysis", ADD: "add"}
KNOWN = [*DOCK_IDS, EMPTY, DEMO, TEMP, SAVE, BACK, CLOSE, ZERO, NO_ENTRIES,
         AMOUNT, RECORD_EXPENSE, OPENING, OPENING_TOTAL, POSITIVE_TOTAL,
         ("Retry", "Coba lagi"), ("New book", "Buku baru")]


def journey(apk):
    wait_boot()
    adb("shell", "svc", "power", "stayon", "true")
    adb("shell", "wm", "size", "720x1600")
    adb("shell", "wm", "density", "320")
    adb("shell", "settings", "put", "system", "font_scale", "1.0")
    for key in ("window_animation_scale", "transition_animation_scale", "animator_duration_scale"):
        adb("shell", "settings", "put", "global", key, "1")
    adb("shell", "cmd", "uimode", "night", "yes")
    adb("shell", "input", "keyevent", "82")
    if adb("shell", "pm", "path", PACKAGE, check=False):
        raise RuntimeError("Expected a pristine emulator, refusing existing installation")
    if "Success" not in adb("install", str(apk), timeout=120):
        raise RuntimeError("Signed sample failed to install")
    pid = start()

    # Exercise initial-screen back/re-entry and demo before any disk book exists.
    tap(EMPTY, pid)
    locate(SAVE, pid, scroll=True)
    tap(BACK, pid, scroll=True)
    tap(DEMO, pid, scroll=True)
    expect(HOME, pid, selected=True)
    tap(ACCOUNTS, pid)
    expect(ACCOUNTS, pid, selected=True)
    tap(JOURNAL, pid)
    expect(JOURNAL, pid, selected=True)
    tap(ANALYSIS, pid)
    expect(ANALYSIS, pid, selected=True)
    tap(HOME, pid)
    expect(HOME, pid, selected=True)
    tap(ADD, pid)
    expect(AMOUNT, pid)
    tap(CLOSE, pid)
    expect(HOME, pid, selected=True)

    # Demo / temporary sessions must disappear on a cold process restart.
    pid = start()
    expect(EMPTY, pid)
    tap(EMPTY, pid)
    tap(TEMP, pid, scroll=True)
    expect(HOME, pid, selected=True)
    expect(ZERO, pid)
    tap(JOURNAL, pid)
    expect(JOURNAL, pid, selected=True)
    expect(NO_ENTRIES, pid)
    pid = start()
    expect(EMPTY, pid)

    # Platform AndroidKeyStore: no test Application / injected key. Enter
    # a nonzero balance, save encrypted, restart, post, restart, verify exact.
    tap(EMPTY, pid)
    tap(OPENING, pid)
    adb("shell", "input", "text", "125000")
    dismiss_keyboard(pid)
    tap(SAVE, pid, scroll=True)
    expect(OPENING_TOTAL, pid)
    pid = start()
    expect(OPENING_TOTAL, pid)
    tap(JOURNAL, pid)
    expect(JOURNAL, pid, selected=True)
    expect(NO_ENTRIES, pid)  # Opening balance must not be posted as income.
    tap(ADD, pid)
    tap(AMOUNT, pid)
    adb("shell", "input", "text", "12500")
    dismiss_keyboard(pid)
    tap(RECORD_EXPENSE, pid)
    tap(HOME, pid)
    expect(POSITIVE_TOTAL, pid)
    pid = start()
    expect(POSITIVE_TOTAL, pid)
    tap(JOURNAL, pid)
    expect(JOURNAL, pid, selected=True)
    expect(("−Rp12,500", "−Rp12.500"), pid)
    assert_no_crash()


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("apk", type=Path)
    parser.add_argument("--diagnostic", type=Path, required=True)
    args = parser.parse_args()
    if (os.environ.get("GITHUB_ACTIONS") != "true" or
            os.environ.get("RUNNER_ENVIRONMENT") != "github-hosted"):
        raise SystemExit("This test is restricted to the GitHub-hosted synthetic emulator")
    if args.apk.name != "lajur-lab-profile-sample.apk" or not args.apk.is_file():
        raise SystemExit("Expected an already signed offline sample APK")
    digest = hashlib.sha256(args.apk.read_bytes()).hexdigest()
    try:
        journey(args.apk)
    except Exception as error:
        # Only the disposable emulator's crash buffer; no real device, book,
        # broad logcat, credential, screenshot, or public mapping artifact.
        try:
            crash = crash_buffer()
            args.diagnostic.write_text(crash if PACKAGE in crash else "", encoding="utf-8")
        except Exception:
            pass
        print(f"PROFILE_SMOKE_FAILED: {error}", file=sys.stderr)
        return 1
    print("profile_smoke_result=PASS")
    print(f"profile_smoke_apk_sha256={digest}")
    print("profile_smoke_api=35")
    print("profile_smoke_renderer=emulator-swiftshader")
    print("profile_smoke_motion=enabled-real-touch")
    print("profile_smoke_journeys=onboarding,demo,tabs,sheet,temporary,cold-reopen,encrypted-save,exact-expense,cold-reopen-journal")
    print("profile_smoke_physical=NOT_RUN")
    return 0


if __name__ == "__main__":
    sys.exit(main())
