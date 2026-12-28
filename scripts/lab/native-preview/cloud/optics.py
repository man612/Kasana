"""Check the real debug sample on a fresh API 35 AVD. No stored images."""
import io
import re
import subprocess
import time

from PIL import Image, ImageChops

from emulator import PACKAGE, SERIAL, adb, open_sample, wait, require_runner, tree


def rendered(pid, roles):
    # Events come from drawBackdrop's surface pass after its filtered layer,
    # never from composition, a mock, a software canvas or a solid fallback.
    for _ in range(12):
        lines = adb("logcat", "-b", "main", "-d", "-v", "raw", "--pid=" + pid,
                    "-s", "LajurOptics:I").decode()
        seen = set(re.findall(r"^Backdrop draw (\w+)$", lines, re.MULTILINE))
        if roles <= seen:
            print("Hardware Backdrop draws:", sorted(seen), flush=True)
            return
        time.sleep(1)
    raise RuntimeError(f"No hardware draw for {sorted(roles - seen)}")


def dock(y):
    frame = Image.open(io.BytesIO(adb("exec-out", "screencap", "-p"))).convert("RGB")
    # Interior of the 390 dp sample rail, away from system bars and shadows.
    return frame.crop((42, y - 26, frame.width - 137, y + 26))


def menu_action(labels, resource=None):
    for attempt in range(5):
        nodes = tree()
        # The localized description can appear on a child of the clickable
        # semantics node. Target only the static ID exported by the sample.
        candidates = [n for n in nodes if (n.get("resource-id") == resource if resource else
                      n.get("content-desc") in labels)]
        buttons = [n for n in candidates if n.get("enabled") == "true" and n.get("clickable") == "true"]
        print("Menu selector", resource or "open", attempt+1, "nodes", len(nodes),
              "matches", len(candidates), "clickable", len(buttons), flush=True)
        if len(buttons) == 1:
            left, top, right, bottom = map(int, re.findall(r"-?\d+", buttons[0].get("bounds")))
            if right > left and bottom > top:
                adb("shell", "input", "tap", str((left + right) // 2), str((top + bottom) // 2))
                return
        time.sleep(1)
    raise RuntimeError("Expected a unique menu control in the synthetic app")


def perimeter(frame):
    # Fixed CI portrait at 390 dp / density 1.5. Ignore exterior antialiasing,
    # text, the first 84 dp, rounded ends, status and gesture navigation bars.
    if frame.size != (585, 1266):
        raise ValueError("Unexpected menu viewport")
    counts = []
    for right in (False, True):
        def column(x):
            return frame.width - x - 1 if right else x
        rows = 0
        for y in range(320, 940):
            body = frame.getpixel((column(30), y))
            rows += any(max(abs(a-b) for a, b in zip(frame.getpixel((column(x), y)), body)) >= 3
                        for x in range(16, 22))
        counts.append(rows)
    if min(counts) == 0:
        raise RuntimeError("Menu has no distinguishable side material")
    return counts


def main():
    require_runner()
    if adb("shell", "getprop", "ro.build.version.sdk").strip() != b"35":
        raise RuntimeError("Expected API 35")
    # A cold image can report boot_completed during package optimization.
    # Emit only our debug markers while the sample runs. A lost AVD would
    # otherwise erase all evidence before the first PID-scoped assertion.
    time.sleep(20)
    with subprocess.Popen(["adb", "-s", SERIAL, "logcat", "-b", "main",
                           "-v", "raw", "-s", "LajurOptics:I"]) as events:
        try:
            check_sample()
        finally:
            events.terminate()


def check_sample():
    open_sample()
    _, y, _ = wait("Dashboard", selected=True)
    pid = adb("shell", "pidof", PACKAGE).decode().strip()
    if not pid.isdecimal():
        raise RuntimeError("No single foreground sample")
    rendered(pid, {"Rail", "Selection", "Add", "Toolbar"})
    before = dock(y)
    adb("shell", "input", "swipe", "320", "940", "320", "380", "620")
    time.sleep(4)
    wait("Dashboard", selected=True)
    delta = ImageChops.difference(before, dock(y)).convert("L")
    changed = sum(delta.histogram()[3:])
    if not changed:
        raise RuntimeError("Rail unchanged after scroll")
    print("Rail pixels changed after scrolling:", changed, flush=True)
    x, y, _ = wait("add")
    adb("shell", "input", "tap", str(x), str(y))
    rendered(pid, {"Close", "Header"})
    time.sleep(2)
    adb("shell", "input", "keyevent", "BACK")
    time.sleep(2)
    wait("Dashboard", selected=True)
    menu_action({"Menu"})
    time.sleep(4)
    frame = Image.open(io.BytesIO(adb("exec-out", "screencap", "-p"))).convert("RGB")
    print("Menu side rows distinct from body (left, right):", perimeter(frame), flush=True)
    menu_action({"Close", "Tutup"}, resource="close")
    time.sleep(3)
    wait("Dashboard", selected=True)
    wait("add")
    if any(node.get("resource-id") == "close" for node in tree()):
        raise RuntimeError("Menu still covering Dashboard")
    if adb("shell", "pidof", PACKAGE).decode().strip() != pid:
        raise RuntimeError("Sample process did not survive the sheet")


if __name__ == "__main__":
    main()
