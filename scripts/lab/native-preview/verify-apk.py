import hashlib
import json
import subprocess
import sys
import xml.etree.ElementTree as ET
import zipfile
from pathlib import Path

preview, sdk = map(Path, sys.argv[1:])
expected_package = "id.lajur.lab.preview"
android = "{http://schemas.android.com/apk/res/android}"
outputs = preview / "app-build/outputs/apk"

def require(condition, message):
    if not condition:
        raise SystemExit(f"APK verification failed: {message}")

def inspect(command):
    return subprocess.check_output(command, text=True)

apks = sorted(outputs.rglob("*.apk"))
require(len(apks) == 1, f"expected a single APK, found {len(apks)}")
apk, = apks
with apk.open("rb") as stream:
    digest = hashlib.file_digest(stream, "sha256").hexdigest()

metadata = json.loads(apk.with_name("output-metadata.json").read_text())
require(metadata["variantName"] == "labDebug", "Gradle variant differs from labDebug")
require(metadata["applicationId"] == expected_package, "Gradle application ID mismatch")
elements = metadata["elements"]
require(len(elements) == 1, "Gradle declared more than one APK output")
element, = elements
require(element["outputFile"] == apk.name and not element["filters"], "output is not a standalone APK")
require(element["versionCode"] == 1, "Gradle version code differs from 1")

analyzer = sdk / "cmdline-tools/24.0/bin/apkanalyzer"
manifest = ET.fromstring(inspect([analyzer, "manifest", "print", apk]))
require(manifest.get("package") == expected_package, "manifest package mismatch")
require(manifest.get(android + "versionCode") == "1", "manifest version code differs from 1")
require(not manifest.get("split"), "manifest declares a split APK")
require(not manifest.get(android + "sharedUserId"), "manifest declares a shared Android user ID")
app = manifest.find("application")
require(app is not None and app.get(android + "debuggable") == "true", "APK is not debuggable")
require(app.get(android + "allowBackup") == "false", "backup must be disabled")
require(app.get(android + "usesCleartextTraffic") == "false", "cleartext traffic must be disabled")
require(
    not any(node.get(android + "name") == "android.permission.INTERNET"
            for node in manifest if node.tag.startswith("uses-permission")),
    "manifest requests INTERNET permission",
)

signer = sdk / "build-tools/35.0.0/apksigner"
signature = inspect([signer, "verify", "--print-certs", apk])
require(
    any(line.startswith("Signer #1 certificate DN: ") and "CN=Android Debug" in line
        for line in signature.splitlines()),
    "signer is not an Android Debug certificate",
)

with zipfile.ZipFile(apk) as archive:
    ledger = archive.read("assets/ledger.json")
fixture_sha = hashlib.sha256(ledger).hexdigest()
require(
    fixture_sha == "b15798ccfbb2e1e9d7bc07118ff076c4eaba57bcd6bcd52f216cfdb20f029d16",
    "packaged data differs from the repository's pinned synthetic fixture",
)
fixture = json.loads(ledger)
report = {
    "apk": str(apk),
    "bytes": apk.stat().st_size,
    "sha256": digest,
    "package": expected_package,
    "variant": "labDebug",
    "version_code": 1,
    "debuggable": True,
    "internet_permission": False,
    "debug_signature_verified": True,
    "synthetic_accounts": len(fixture["accounts"]),
    "synthetic_transactions": len(fixture["transactions"]),
}
print(json.dumps(report, indent=2))
