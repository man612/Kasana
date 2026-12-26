"""Measure the already installed G45 test build on one unlocked Moto G45."""
import csv
import os
from pathlib import Path
import re
import runpy
import time

runner = runpy.run_path(str(Path(__file__).resolve().parents[1] / "measure-g45.py"))
shell, adb, frames, summarize, check, FIELDS = (
    runner[key] for key in "shell adb frames summarize check FIELDS".split()
)
PACKAGE = "id.lajur.lab.profile.g45"
EXPECTED = {
    "9a2ccbe0c9139187e60bd3053fe99019f185bd4bf82d34192c14d55c86f94d50": "Motion21",
    "529fc65ca2abee74604809996d02f66630028edeae89313deb88941b16375c71": "Motion20",
    "7038768a577044f4058af011d3040996f3ad35a5695c313f744135bf3c1e8821": "Motion19",
    "d1c372c735e0851292dba8c0b5fbad07bd7e6ba912c08c9352f987ef576ce39f": "Motion18",
    "548f1016bcae6730de25ab0a2913c5d331281c62d07f3e0e7b5f13cc5d8f0124": "Motion17",
    "4fd3313e04f73642398e65a485689dfced683938779b760d6210d101f9319a40": "Motion16",
    "1707fff6eca58f0a82aad62061d016771a8a78a1f49747b7a2218eebf5c56e00": "Motion15",
    "c8b416e69b69508f465b71665b22f9eb837065106ef390789b4e23165e6dc825": "Motion14",
    "449d544c7c1e7b0fed8ca24128fafff0ec3e35a9225e908f2687490ae31ca2e0": "Motion13",
    "cc144bb879990bcef79a29c8ae4e04f20979337b22df3c4398281c3ebf8165e4": "Motion12",
    "cc5177e6263877db146e3569b3cade8cca4875bf04648dde2b7b2215ab103a49": "Motion11",
    "ca601a2f781c34eb706280c21f01c731b9b584c02dea7ca257a5284e295bb84a": "Motion10",
    "1ee1ed9cd3ac1af5b49b063b3c255e333b845b0dcc84960007e8d1bbabdd0040": "Motion9",
    "dbd9435b48d48d53312c5c962f7206a886a2a4851ff3783a8d9fe2c803e74c6c": "Motion8",
    "202178b98d42f5f5f014071551992b1ccb9d6a38495636c108dddf926a708c33": "Motion7",
    "584365d9271c64ecba17be3903c831fb73c8a80183d8c3c5e3f191d0e2dc638e": "Motion6",
    "2a3b5cc8f6d5474be6dbb1d273a3d1960869040e9c5bba2238420b012e80fcc9": "Motion5",
    "113d5542b50be1bed07459ae33157635b3336cf64969ce359b6c82e11160cb08": "Motion4",
    "57efbb481ec04180704a23f14e70c496971b853d7e830920a61a5e6fd5db6dd8": "Motion3",
    "4543ef232691c0ced10e5739c4a032d9184d4f38fdf13b65c42187331dd6aab1": "Motion2",
    "c9db249434c13648e8815f7ac1540b4a55a834ef5ae1e6734d80e65d8a6e1726": "Motion",
    "56618ae22d15e2d8eb0c3b5357f38f5ac936b5d37e409bec0a4f2b640fde8840": "C",
    "b7c7ec6f34b7fc35f9dafb0b5a6c7c47c9c0d4af6a7e7c40ca5fa2be284ec4e4": "B",
}


# Never probe or fall back to another installed build if the variant is wrong.
variant = os.environ.get("LAJUR_G45_VARIANT", "")
check(variant in ("", "m22b", "m23"), "Varian G45 tidak dikenal")
if variant == "m22b":
    PACKAGE += ".m22b"
    EXPECTED = {"22d54b7341ff4812c63c867f3ce2735e7d0f30261ab5e3dbc6ebdb7fec81bcf9": "Motion22b"}
elif variant == "m23":
    PACKAGE += ".m23"
    EXPECTED = {"9f9f6fb175a77a00060d034c8f0e2bbc7fc6f0096912475335b14c16e0e38d43": "Motion23"}


# run_path returns a copy. Bind the shared helpers in this private module
# instance, so gfxinfo and UI selectors both address the side-by-side APK.
frames.__globals__["PACKAGE"] = PACKAGE


def verify():
    check(runner["ADB"], "ADB tidak ditemukan")
    devices = [s for s in adb("devices", "-l").splitlines() if re.search(r"\sdevice\s", s)]
    check(len(devices) == 1 and "model:moto_g45_5G" in devices[0], "Hubungkan satu Moto G45")
    path = shell("pm path " + PACKAGE).removeprefix("package:")
    check(re.fullmatch(r"/data/app/[a-zA-Z0-9_~/=.-]+/" + re.escape(PACKAGE) + r"-[a-zA-Z0-9_~=-]+/base.apk", path),
          "Paket G45 tidak ditemukan")
    digest = shell("sha256sum " + path).split()[0]
    check(digest in EXPECTED, "APK G45 berbeda")
    check("mWakefulness=Awake" in shell("dumpsys power | grep mWakefulness=") and
          "showing=true" not in shell("dumpsys window policy | grep showing= || true"), "Buka kunci HP")
    check("720x1600" in shell("wm size"), "Resolusi tidak sesuai")
    return EXPECTED[digest]


def markers(pid):
    lines = shell(f"logcat -b main -d -v raw --pid={pid} -s LajurSweep:I")
    return [line for line in lines.splitlines() if line == "done" or
            re.fullmatch(r"(tab|panel|feature|report|close)-[A-Za-z0-9-]+,\d+,\d+,\w+,\w+", line)]


def summarize_sweep(marks, seen):
    check(len(marks) == 101 and marks[-1] == "done", "Uji menu belum lengkap")
    result = []
    labels = set()
    previous = 0
    samples = sorted(seen.items())
    check(samples and int(marks[0].split(",")[1]) >= samples[0][0], "Sampel awal tidak lengkap")
    for line in marks[:-1]:
        label, start, end, tab, panel = line.split(",")
        check(label not in labels and previous <= int(start) < int(end), "Urutan penanda tidak valid")
        labels.add(label)
        previous = int(end)
        window = [frame for k, frame in samples if int(start) <= k < int(end)]
        result.append(summarize(label, window) + [tab, panel])
    return result


def main():
    build = verify()
    dest = Path(time.strftime(f"g45-menu-{build}-%Y%m%d-%H%M%S.csv"))
    shell("am start -S -W -n " + PACKAGE + "/id.lajur.lab.MainActivity --ez g45_synthetic_sweep true")
    time.sleep(1.5)
    pid = shell("pidof " + PACKAGE)
    check(pid.isdigit(), "Proses G45 tidak ditemukan")
    seen = {}
    start = time.monotonic()
    marks = []
    for i in range(300):
        check(PACKAGE + "/" in shell("dumpsys window | grep 'mCurrentFocus=' || true"), "Fokus berpindah")
        seen.update(frames())
        if i % 5 == 0:
            marks = markers(pid)
            if marks and marks[-1] == "done":
                break
        if time.monotonic() - start > 175:
            break
        time.sleep(.55)
    rows = summarize_sweep(marks, seen)
    with dest.open("x", newline="", encoding="utf8") as stream:
        writer = csv.writer(stream)
        writer.writerow(FIELDS + ["tab", "panel"])
        writer.writerows(rows)
    print("100 skenario tersimpan di", dest)


if __name__ == "__main__":
    main()
