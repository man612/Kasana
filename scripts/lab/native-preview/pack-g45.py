"""Package a verified Lab Profile sample for the offline Windows runner."""
import argparse
import hashlib
from pathlib import Path
from zipfile import ZIP_DEFLATED, ZipFile

ROOT = Path(__file__).resolve().parent
APK = "lajur-lab-profile-sample.apk"


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("evidence", type=Path, help="collect-profile-evidence.sh sample output")
    parser.add_argument("output", type=Path, help="new .zip outside the checkout")
    args = parser.parse_args()
    profile = (args.evidence / "profile.txt").read_text().splitlines()
    required = {"package=id.lajur.lab.profile.sample", "debuggable=false",
                "shell_profileable=true", "internet=false", "backup=false", "r8=true"}
    if not required.issubset(profile):
        parser.error("Expected an isolated R8 Profile sample")
    apk = (args.evidence / APK).read_bytes()
    digest = hashlib.sha256(apk).hexdigest()
    if f"{digest}  ./{APK}" not in (args.evidence / "sha256sums.txt").read_text().splitlines():
        parser.error("APK does not match the build evidence")
    cmd = (ROOT / "Uji-Lajur.cmd").read_text(encoding="ascii").replace("\n", "\r\n")
    with ZipFile(args.output, "x", compression=ZIP_DEFLATED) as archive:
        archive.writestr("Uji-Lajur.cmd", cmd)
        archive.write(ROOT / "measure-g45.py", "measure-g45.py")
        archive.writestr(APK, apk)
        archive.writestr("signed.sha256", digest + "\n")


if __name__ == "__main__":
    main()
