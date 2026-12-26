"""G45-only opt-in synthetic measurements. Never install, erase, save or post."""
import argparse
import csv
from pathlib import Path
import runpy
import time

tool = runpy.run_path(str(Path(__file__).with_name("measure-menus.py")))
runner = tool["runner"]
shell, target, foreground, measure, check = (
    runner[name] for name in "shell target foreground measure check".split()
)
TABS = ("Akun", "Jurnal", "Analisis", "Dasbor")


def sample():
    package = tool["PACKAGE"]
    shell("am start -S -W -n " + package + "/id.lajur.lab.MainActivity")
    time.sleep(1.7)
    action = target(["Jelajahi data contoh", "Explore sample data", "Explore sample"])
    foreground()
    shell("input " + action)
    time.sleep(2.4)
    foreground()


def measure_taps(write):
    for run in (1, 2):
        sample()
        for turn in range(3):
            for label in TABS:
                write(f"{run}-{turn}-{label}", target([label], True))
        for label in TABS:
            tap = target([label], True)
            foreground()
            shell("input " + tap)
            time.sleep(1.25)
            for direction, start, end in [("turun", 1245, 514), ("naik", 514, 1245)]:
                write(f"{run}-{label}-{direction}", f"swipe 348 {start} 348 {end} 520")


def measure_actions(click, move, amount_only=False):
    # Resolve taps by the live label and use fixed vertical swipes at 720 x 1600.
    move("pull-pocket", 540, 1160)
    move("recover-pocket", 540, 796)
    click("open-journal", "Jurnal", True)
    click("activity-map", "Peta aktivitas")
    click("activity-list", "Daftar transaksi")
    click("return-dashboard", "Dasbor", True)
    click("open-accounts", "Akun", True)
    click("hero-expand", "Saldo bersih")
    click("hero-fold", "Saldo bersih")
    click("deck-fall", "Tampilkan dompet kartu")
    suffix = "" if amount_only else " dan tindakan"
    click("privacy-on", "Sembunyikan saldo" + suffix)
    click("privacy-off", "Tampilkan saldo" + suffix)
    move("deck-stack", 1120, 595)
    move("deck-recover", 586, 1226)
    click("editor", "Tambah transaksi")
    click("select-transfer", "Transfer")
    click("select-income", "Masuk")
    click("select-expense", "Keluar")


def measure_optics(click, move):
    # Fresh local sample, Indonesian labels. Stay out of all save/submit paths.
    click("open-menu", "Menu")
    click("scope-reports", "Laporan")
    move("reports-scroll", 1180, 630)
    move("reports-return", 630, 1180)
    click("scope-settings", "Setelan")
    click("scope-book", "Buku")
    click("menu-close", "Tutup")
    move("rail-scroll", 1245, 514)
    move("rail-return", 514, 1245)
    click("open-add", "Tambah transaksi")
    click("close-add", "Tutup")


# Package and SHA must first be admitted by measure-menus.verify().
MOTION_BUILDS = {"Motion", "Motion22b", "Motion23"} | {f"Motion{n}" for n in range(2, 22)}
LEGACY_PRIVACY = {"Motion", "Motion2", "Motion3", "Motion4", "Motion5"}


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("mode", choices=("actions", "taps", "optics"))
    mode = parser.parse_args().mode
    build = tool["verify"]()
    check(build in MOTION_BUILDS, "Gunakan Profile Motion G45")
    check(mode != "optics" or build == "Motion23", "Optik memerlukan Profile Motion 23")
    foreground()
    dest = Path(time.strftime(f"g45-{build}-%Y%m%d-%H%M%S-{mode}.csv"))
    with dest.open("x", newline="", encoding="utf8") as stream:
        writer = csv.writer(stream)
        writer.writerow(runner["FIELDS"])

        def write(label, command):
            measure(writer, label, command)
            stream.flush()

        if mode == "taps":
            measure_taps(write)
        else:
            sample()
            target(["Saldo rekening"])
            target(["Jurnal"], True)

            def click(label, words, bottom=False):
                write(label, target([words], bottom))

            def move(label, start, end):
                write(label, f"swipe 348 {start} 348 {end} 530")

            if mode == "optics":
                measure_optics(click, move)
            else:
                measure_actions(click, move, amount_only=build not in LEGACY_PRIVACY)
    print("Selesai", dest)


if __name__ == "__main__":
    main()
