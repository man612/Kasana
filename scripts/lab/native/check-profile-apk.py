"""LabProfile packaging invariants (not a performance benchmark)."""

import re
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

ANDROID = "{http://schemas.android.com/apk/res/android}"
PACKAGE = {"sample": "id.lajur.lab.profile.sample", "stable": "id.lajur.lab.profile"}


def check_update(previous, candidate):
    """Compare independently verified metadata, never substitute for apksigner.

    Conservative same-certificate lab track. Key rotation needs separate review.
    A sample uses a disposable signer and is never an update channel.
    """
    for data in (previous, candidate):
        if data["package"] != PACKAGE["stable"]:
            raise ValueError("not the stable lab package")
        if type(data["version"]) is not int or not 1 <= data["version"] <= 2_100_000_000:
            raise ValueError("invalid build version")
        if not re.fullmatch("[a-f0-9]{64}", data["certificate"]):
            raise ValueError("invalid certificate digest")
    if previous["certificate"] != candidate["certificate"]:
        raise ValueError("incompatible certificate")
    if previous["version"] >= candidate["version"]:
        raise ValueError("update must advance the version")


def standalone_version(root):
    if root.tag != "manifest" or root.get(ANDROID + "versionCodeMajor", "0") != "0":
        raise ValueError("unsupported manifest or extended version code")
    if "split" in root.attrib or ANDROID + "sharedUserId" in root.attrib or root.findall("uses-split"):
        raise ValueError("expected one independent lab package")
    if (root.get(ANDROID + "isSplitRequired", "false") != "false"
            or root.get(ANDROID + "isFeatureSplit", "false") != "false"
            or root.get(ANDROID + "requiredSplitTypes", "").strip()
            or "configForSplit" in root.attrib):
        raise ValueError("package must install without companion splits")
    raw = root.get(ANDROID + "versionCode", "")
    if not re.fullmatch("[1-9][0-9]{0,9}", raw) or int(raw) > 2_100_000_000:
        raise ValueError("invalid version code")
    return int(raw)


def verify_pair(prior, candidate, expected_version, prior_cert, candidate_cert):
    def identity(root, certificate):
        return dict(package=root.get("package"), version=standalone_version(root), certificate=certificate)

    old = identity(prior, prior_cert)
    if old["version"] != expected_version:
        raise ValueError("predecessor differs from declared channel version")
    proposed = identity(candidate, candidate_cert)
    check_update(old, proposed)
    # Both ends must be standalone builds of this offline Profile channel.
    verify_manifest(prior, "stable", old["version"])
    verify_manifest(candidate, "stable", proposed["version"])


def verify_manifest(root, track, code):
    if root.tag != "manifest" or root.get("package") != PACKAGE[track]:
        raise ValueError("wrong synthetic Profile package")
    if standalone_version(root) != code or root.get(ANDROID + "versionName") != f"0.1.{code}":
        raise ValueError("APK version does not match the requested build version")
    sdk = root.findall("uses-sdk")
    if len(sdk) != 1 or sdk[0].get(ANDROID + "minSdkVersion") != "26" or sdk[0].get(ANDROID + "targetSdkVersion") != "36":
        raise ValueError("APK does not carry the admitted min/target SDKs")
    expected_private = PACKAGE[track] + ".DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION"
    for permission in root:
        if permission.tag.startswith("uses-permission") and permission.get(ANDROID + "name") != expected_private:
            raise ValueError("unexpected requested permission in synthetic Profile APK")
    apps = root.findall("application")
    if len(apps) != 1:
        raise ValueError("expected one APK application")
    app = apps[0]
    # Android defaults debuggable to false. Gradle explicitly sets it off;
    # hardcoding it in a manifest source is a fatal Android lint error.
    if app.get(ANDROID + "debuggable", "false") != "false":
        raise ValueError("APK application must not be debuggable")
    for attr in ("allowBackup", "usesCleartextTraffic"):
        if app.get(ANDROID + attr) != "false":
            raise ValueError(f"APK application must declare {attr}=false")
    if app.get(ANDROID + "testOnly", "false") != "false" or app.get(ANDROID + "enabled", "true") != "true":
        raise ValueError("Profile must be enabled and installable outside adb test mode")
    profiles = app.findall("profileable")
    if len(profiles) != 1 or profiles[0].get(ANDROID + "shell") != "true" or profiles[0].get(ANDROID + "enabled", "true") != "true":
        raise ValueError("Profile APK must explicitly permit shell profiling")
    return PACKAGE[track]


def verify_debug_is_not_profileable(root):
    if root.tag != "manifest" or root.get("package") != "id.lajur.lab":
        raise ValueError("unexpected Debug comparison package")
    if list(root.iter("profileable")):
        raise ValueError("shell-profileable manifest overlay escaped the Profile variant")


def verify_r8_mapping(path):
    header = False
    renamed = 0
    with path.open(encoding="utf-8") as mapping:
        for line in mapping:
            if line.rstrip() == "# compiler: R8":
                header = True
            match = re.fullmatch(r"(id[.]lajur[.]lab[.]\S+) -> (\S+):\s*", line)
            if match and match[1] != match[2]:
                renamed += 1
    if not header or not renamed:
        raise ValueError("R8 mapping does not prove actual optimization of a Lab class")
    return renamed


if __name__ == "__main__":
    if len(sys.argv) != 6 or sys.argv[1] not in PACKAGE:
        raise SystemExit("usage: check-profile-apk.py sample|stable VERSION PROFILE_XML DEBUG_XML R8_MAPPING")
    track, code, profile, debug, mapping = sys.argv[1:]
    try:
        pkg = verify_manifest(ET.parse(profile).getroot(), track, int(code))
        verify_debug_is_not_profileable(ET.parse(debug).getroot())
        renamed = verify_r8_mapping(Path(mapping))
    except (OSError, ValueError, ET.ParseError) as error:
        raise SystemExit(f"Profile APK verification failed: {error}") from error
    print(f"package={pkg}\nversion_code={code}\nversion_name=0.1.{code}")
    print("debuggable=false\nshell_profileable=true\ninternet=false\nbackup=false")
    print(f"r8=true\nobfuscated_lab_class_count={renamed}")
