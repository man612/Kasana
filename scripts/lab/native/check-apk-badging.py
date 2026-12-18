"""Validate public synthetic APK metadata from aapt2 dump badging."""

from pathlib import Path
import re
import sys

LAB_PACKAGE = "id.lajur.lab"
PRIVATE_RECEIVER = f"{LAB_PACKAGE}.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION"


def check_badging(badging):
    lines = badging.splitlines()
    package_lines = [line for line in lines if line.startswith("package:")]
    if len(package_lines) != 1:
        raise ValueError("expected exactly one package record")
    package = re.fullmatch(
        r"package: name='([^']+)' versionCode='([1-9][0-9]{0,9})' "
        r"versionName='([^']+)'(?: .*)?",
        package_lines[0],
    )
    if package is None:
        raise ValueError("invalid package name/versionCode/versionName record")
    if package[1] != LAB_PACKAGE:
        raise ValueError("expected the synthetic Lab application ID")
    if int(package[2]) > 2_100_000_000:
        raise ValueError("versionCode is outside the supported Android range")

    def expect_sdk(label, accepted_names, value):
        # AOSP d228691c8c4e renamed sdkVersion -> minSdkVersion.
        # Accept either spelling, but only one unambiguous exact declaration.
        records = [line for line in lines if line.partition(":")[0] in accepted_names]
        expected = {f"{name}:'{value}'" for name in accepted_names}
        if len(records) != 1 or records[0] not in expected:
            raise ValueError(f"expected exactly one {label}={value} record")

    expect_sdk("minSdkVersion", {"sdkVersion", "minSdkVersion"}, 26)
    expect_sdk("targetSdkVersion", {"targetSdkVersion"}, 36)
    if lines.count("application-debuggable") != 1:
        raise ValueError("expected exactly one debuggable application marker")

    permissions = (line for line in lines if line.startswith("uses-permission"))
    for line in permissions:
        permission = re.fullmatch(r"uses-permission[^:]*: name='([^']+)'(?: .*)?", line)
        if permission is None:
            raise ValueError("unrecognized permission record in synthetic Lab APK")
        if permission[1] != PRIVATE_RECEIVER:
            raise ValueError(f"unexpected permission in synthetic Lab APK: {permission[1]}")

    return package[2], package[3]


if __name__ == "__main__":
    if len(sys.argv) != 2:
        raise SystemExit("usage: check-apk-badging.py <aapt2 badging report>")
    try:
        code, name = check_badging(Path(sys.argv[1]).read_text(encoding="utf-8"))
    except (OSError, ValueError) as error:
        raise SystemExit(f"APK badging verification failed: {error}") from error
    print(f"APK badging verified: lab, versionCode={code}, minSdk=26, targetSdk=36, debuggable")
