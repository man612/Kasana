"""Measure the isolated Lajur sample on a single Moto G45 over local ADB."""
import csv
import hashlib
import os
from pathlib import Path
import re
import shutil
import statistics
import subprocess
import time
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parent
APK = ROOT / "lajur-lab-profile-sample.apk"
PACKAGE = "id.lajur.lab.profile.sample"
ACTIVITY = PACKAGE + "/id.lajur.lab.MainActivity"
ADB = Path(os.environ.get("LOCALAPPDATA", "")) / "Android/Sdk/platform-tools/adb.exe"
if not ADB.is_file():
    ADB = shutil.which("adb")
FIELDS = ("scenario frames late over50 total_p50_ms issue_p50_ms ui_p50_ms layout_p50_ms "
          "draw_p50_ms input_p50_ms vsync120 intervals intervals_120 present_p50_ms "
          "present_max_ms ui_max_ms").split()


def check(ok, reason):
    if not ok:
        raise RuntimeError(reason)


def adb(*args):
    return subprocess.check_output([str(ADB), *args], timeout=90).decode("utf8", "replace").strip()


def shell(command):
    return adb("shell", command)


def foreground():
    check(PACKAGE + "/" in shell("dumpsys window | grep 'mCurrentFocus=' || true"),
          "Lajur Profile tidak aktif. Pengujian dihentikan.")


def nodes():
    foreground()
    xml = shell('f=/data/local/tmp/lajur-profile-$$.xml; uiautomator dump "$f" >/dev/null && cat "$f"; rm -f "$f"')
    tree = ET.fromstring(xml[xml.index("<hierarchy"):xml.rindex("</hierarchy>")+12])
    return [n for n in tree.iter("node") if n.get("package") == PACKAGE]


def target(labels, bottom=False):
    for n in nodes():
        if n.get("content-desc") in labels or n.get("text") in labels:
            x, y, right, base = map(int, re.findall(r"\d+", n.get("bounds")))
            if right > x and base > y and (not bottom or y >= 1370):
                return f"tap {(x+right)//2} {(y+base)//2}"
    raise RuntimeError("Kontrol tidak terlihat: " + labels[0])


def frames():
    raw = shell("dumpsys gfxinfo " + PACKAGE + " framestats")
    header = next(x for x in raw.splitlines() if x.startswith("Flags,")).split(",")
    check((header[2], header[9], header[16], header[21]) ==
          ("IntendedVsync", "FrameDeadline", "FrameCompleted", "DisplayPresentTime"),
          "Format framestats berubah.")
    out = {}
    for line in raw.splitlines():
        if re.match(r"^\d+,", line):
            row = list(map(int, line.rstrip(",").split(",")))
            if len(row) >= 22:
                out[row[2]] = row
    return out


def summarize(label, rows):
    rows = [a for a in rows if a[0] == 0 and a[9] > a[2] and 0 < a[16]-a[2] < 5_000_000_000]
    check(rows, "Tidak ada frame baru untuk " + label)
    stamps = sorted(set(a[21] for a in rows if a[2] < a[21] < a[2]+5_000_000_000))
    gaps = [(b-a)/1e6 for a,b in zip(stamps,stamps[1:])]
    def med(i,j):
        return round(statistics.median(a[i]-a[j] for a in rows)/1e6,2)
    # Android 15 on this phone labels indices 10 and 11 in reverse order.
    fast = sum(any(7_900_000 < ns < 8_800_000 for ns in a[10:12]) for a in rows)
    return [label, len(rows), sum(a[16] > a[9] for a in rows),
            sum(a[16]-a[2] > 50_000_000 for a in rows),
            *[med(i,j) for i,j in [(16,2),(15,14),(12,5),(8,7),(12,8),(7,5)]],
            fast, len(gaps), sum(7.7 < gap < 9 for gap in gaps),
            round(statistics.median(gaps),2) if gaps else "",
            round(max(gaps),2) if gaps else "", round(max(a[12]-a[5] for a in rows)/1e6,1)]


def measure(writer, label, action):
    old = max(frames(), default=0)
    foreground()
    shell("input " + action)
    time.sleep(1.18)
    foreground()
    r = summarize(label, [a for k,a in frames().items() if k > old])
    writer.writerow(r)
    print(f"{label:25} terlambat {r[2]}/{r[1]}   UI {r[6]} ms   interval 120 Hz {r[12]}/{r[11]}", flush=True)


def main():
    check(ADB, "ADB tidak ditemukan.")
    devices = [s for s in adb("devices", "-l").splitlines() if re.search(r"\sdevice\s",s)]
    check(len(devices) == 1 and "model:moto_g45_5G" in devices[0],
          "Hubungkan hanya satu Moto G45 5G melalui ADB.")
    check("720x1600" in shell("wm size"), "Ukuran layar tidak cocok.")
    check("mWakefulness=Awake" in shell("dumpsys power | grep mWakefulness=") and
          "showing=true" not in shell("dumpsys window policy | grep showing= || true"),
          "Buka kunci HP terlebih dahulu.")
    digest = (ROOT/"signed.sha256").read_text().strip()
    check(hashlib.sha256(APK.read_bytes()).hexdigest() == digest, "APK tidak cocok.")
    def installed():
        return shell("pm path " + PACKAGE + " || true").removeprefix("package:")
    if not installed():
        check("Success" in adb("install", str(APK)), "Pemasangan gagal.")
    path = installed()
    check(re.fullmatch(r"/data/app/[a-zA-Z0-9_~/=.-]+/id\.lajur\.lab\.profile\.sample-[a-zA-Z0-9_~=-]+/base.apk",path)
          and shell("sha256sum " + path).split()[0] == digest,
          "Paket Profile lain terdeteksi. Paket lama tidak ditimpa.")
    dest = ROOT / time.strftime("hasil-%Y%m%d-%H%M%S.csv")
    tabs = [("Akun","Accounts"), ("Jurnal","Journal"), ("Analisis","Analysis"), ("Dasbor","Home")]
    with dest.open("x", newline="", encoding="utf8") as f:
        writer = csv.writer(f)
        writer.writerow(FIELDS)
        for run in (1,2):
            shell("am start -S -W -n " + ACTIVITY)
            time.sleep(1.7)
            demo = target(("Jelajahi data contoh","Explore sample data","Explore sample"))
            foreground()
            shell("input " + demo)
            time.sleep(2.4)
            for cycle in range(3):
                for tab in tabs:
                    measure(writer, f"{run}-{cycle}-{tab[0]}", target(tab, True))
                    f.flush()
            for tab in tabs:
                action = target(tab, True)
                foreground()
                shell("input " + action)
                time.sleep(1.25)
                for direction,start,end in [("turun",1245,514),("naik",514,1245)]:
                    measure(writer, f"{run}-{tab[0]}-{direction}", f"swipe 348 {start} 348 {end} 520")
                    f.flush()
    print("Selesai. Hasil tersimpan di", dest.name)


if __name__ == "__main__":
    main()
