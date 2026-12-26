"""Exercise only the disposable CI AVD, with the offline debug sample."""
import io
import os
from pathlib import Path
import re
import subprocess
import time
import xml.etree.ElementTree as ET

from PIL import Image, ImageChops

PACKAGE = "id.lajur.lab"
SERIAL = "emulator-5554"


def adb(*args):
    return subprocess.check_output(["adb", "-s", SERIAL, *args], timeout=60, stderr=subprocess.STDOUT)


def tree():
    # On a cold boot Android can briefly expose no active window while the
    # sample replaces the welcome screen. Never read a stale dump on error.
    path = "/data/local/tmp/sample.xml"
    adb("shell", "rm", "-f", path)
    try:
        report = adb("shell", "uiautomator", "dump", path)
    except subprocess.CalledProcessError as error:
        if error.returncode != 255:
            raise
        # UiAutomation can lose its binder during a window transition.
        # A failure is never a match. Retry only the read, not the tap.
        print("dump returned 255:", error.output[:250], flush=True)
        return []
    if b"null root node" in report or b"could not get idle state" in report:
        return []
    root = ET.fromstring(adb("exec-out", "cat", path))
    return [n for n in root.iter("node") if n.get("package") == PACKAGE]


def target(nodes, tag):
    for node in nodes:
        if tag == "sample":
            if node.get("text") not in ("Explore sample data", "Jelajahi data contoh"):
                continue
        elif node.get("resource-id") != tag:
            continue
        x, y, right, bottom = map(int, re.findall(r"-?\d+", node.get("bounds")))
        if right > x and bottom > y:
            return ((right+x)//2, (bottom+y)//2, node.get("selected") == "true")


def wait(tag, selected=False):
    for attempt in range(4):
        nodes = tree()
        result = target(nodes, tag)
        print(tag, "attempt", attempt + 1, "nodes", len(nodes), "match", result, flush=True)
        if result and (not selected or result[2]):
            return result
        if nodes and tag == "sample":
            adb("shell", "input", "swipe", "290", "990", "290", "300", "300")
        time.sleep(2)
    raise RuntimeError(f"Missing {tag}, selected={selected}")


def require_runner():
    if (os.getenv("GITHUB_ACTIONS") != "true" or os.getenv("RUNNER_ENVIRONMENT") != "github-hosted"
            or os.getenv("GITHUB_REPOSITORY") != "man612/Kasana"):
        raise SystemExit("Disposable GitHub runner required")
    if adb("shell", "getprop", "ro.kernel.qemu").strip() != b"1":
        raise SystemExit("Android emulator required")


def open_sample():
    require_runner()
    apk = Path("apps/android/app/build/outputs/apk/lab/debug/app-lab-debug.apk")
    # Keep the same 390 dp viewport as the host while reducing SwiftShader
    # work on a CPU-only runner. Do not disable the app's motion.
    adb("shell", "wm", "size", "585x1266")
    adb("shell", "wm", "density", "240")
    adb("install", str(apk))
    adb("shell", "am", "start", "-W", "-n", PACKAGE + "/.MainActivity")
    x, y, _ = wait("sample")
    adb("shell", "input", "tap", str(x), str(y))
    time.sleep(6)


def main():
    open_sample()
    previous = None
    for tab in ("Dashboard", "Accounts", "Journal", "Analysis", "Dashboard"):
        x, y, selected = wait(tab)
        if not selected:
            adb("shell", "input", "tap", str(x), str(y))
            time.sleep(3)
            wait(tab, selected=True)
        time.sleep(.6)
        frame = Image.open(io.BytesIO(adb("exec-out", "screencap", "-p"))).convert("RGB")
        # Exclude status bar and dock so an indicator change alone cannot pass.
        body = frame.crop((0, frame.height//6, frame.width, frame.height*4//5))
        sample = body.resize((64, 96), Image.Resampling.BOX)
        if sample.getcolors(15) is not None:
            raise RuntimeError(f"{tab}: flat content")
        if previous is not None:
            diff = ImageChops.difference(previous, sample).convert("L")
            if sum(diff.histogram()[8:]) < 62:
                raise RuntimeError(f"{tab}: body did not change")
        previous = sample
        print(tab, "selected, rendered and distinct", flush=True)


if __name__ == "__main__":
    main()
