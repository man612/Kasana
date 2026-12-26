"""Check the real debug sample on a fresh API 35 AVD. No stored images."""
import io
import re
import subprocess
import time

from PIL import Image, ImageChops

from emulator import PACKAGE, SERIAL, adb, open_sample, wait, require_runner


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
    if adb("shell", "pidof", PACKAGE).decode().strip() != pid:
        raise RuntimeError("Sample process did not survive the sheet")


if __name__ == "__main__":
    main()
