#!/usr/bin/env bash
# Deploy one previously built offline Lab preview to an explicitly selected bridge.
set -euo pipefail
umask 077

usage() {
  printf 'Usage: %s <bridge-origin> <preview.apk>\n' "${0##*/}"
}

fail() {
  printf '%s\n' "$*" >&2
  exit 1
}

if [[ ${1-} == --help ]]; then
  usage
  exit 0
fi
if (( $# != 2 )); then
  usage >&2
  exit 2
fi

bridge=${1%/}
[[ "$bridge" =~ ^https?://[[:alnum:]][[:alnum:].-]*(:[0-9]{1,5})?$ ]] ||
  fail 'Pass the HTTP(S) bridge origin, including its port when needed.'
[[ -f "$2" && -s "$2" ]] || fail 'Pass one existing preview APK.'

script_dir=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)
sdk=${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}
[[ -n "$sdk" ]] || fail 'Set ANDROID_HOME or ANDROID_SDK_ROOT to the prepared Android SDK.'
signer="$sdk/build-tools/35.0.0/apksigner"
analyzer="$sdk/cmdline-tools/latest/bin/apkanalyzer"
if [[ ! -x "$analyzer" && -d "$sdk/cmdline-tools" ]]; then
  mapfile -t analyzers < <(find "$sdk/cmdline-tools" -path '*/bin/apkanalyzer' -type f | LC_ALL=C sort -Vr)
  analyzer=${analyzers[0]-}
fi
[[ -x "$signer" && -x "$analyzer" ]] || fail 'The prepared SDK must provide apkanalyzer and apksigner.'

work=$(mktemp -d "${TMPDIR:-/tmp}/lajur-preview.XXXXXXXX")
trap 'rm -rf -- "$work"' EXIT
# Verify and upload a private snapshot so a concurrent build cannot replace it.
apk="$work/preview.apk"
cp -- "$2" "$apk"
package=id.lajur.lab.preview
"$signer" verify --print-certs "$apk" > "$work/signature.txt"
grep -Eq '^Signer #1 certificate DN: .*CN=Android Debug(,|$)' "$work/signature.txt" ||
  fail 'The APK must have an Android Debug signer.'
"$analyzer" manifest print "$apk" > "$work/manifest.xml"

version=$(python3 -B - "$script_dir" "$work/manifest.xml" "$apk" "$package" <<'PY'
import hashlib
import runpy
import sys
import xml.etree.ElementTree as ET
import zipfile
from pathlib import Path

script_dir, manifest_path, apk, package = sys.argv[1:]
checks = runpy.run_path(str(Path(script_dir) / "check-profile-apk.py"))
android = checks["ANDROID"]
# The admitted synthetic fixture digest is also pinned in Android's freeze-ledger.mjs.
fixture_sha256 = "b15798ccfbb2e1e9d7bc07118ff076c4eaba57bcd6bcd52f216cfdb20f029d16"

try:
    manifest = ET.parse(manifest_path).getroot()
    version = checks["standalone_version"](manifest)
    if manifest.get("package") != package:
        raise ValueError(f"expected the {package} package")
    apps = manifest.findall("application")
    if len(apps) != 1 or apps[0].get(android + "debuggable") != "true":
        raise ValueError("expected one debuggable application")
    for attribute in ("allowBackup", "usesCleartextTraffic"):
        if apps[0].get(android + attribute) != "false":
            raise ValueError(f"expected {attribute}=false")
    for permission in manifest:
        if (permission.tag.startswith("uses-permission")
                and permission.get(android + "name") == "android.permission.INTERNET"):
            raise ValueError("offline preview requests INTERNET permission")
    with zipfile.ZipFile(apk) as archive, archive.open("assets/ledger.json") as fixture:
        if hashlib.file_digest(fixture, "sha256").hexdigest() != fixture_sha256:
            raise ValueError("packaged ledger differs from the pinned synthetic fixture")
except (OSError, ValueError, ET.ParseError, KeyError, zipfile.BadZipFile) as error:
    raise SystemExit(f"Preview APK verification failed: {error}") from error
print(version)
PY
)

digest=$(sha256sum < "$apk")
digest=${digest%% *}
size=$(stat --format=%s "$apk")
curl --disable -fsS --max-time 15 --output "$work/health.json" "$bridge/v1/health"
python3 -B - "$work/health.json" "$package" "$size" <<'PY'
import json
import sys
from pathlib import Path

filename, package, size = sys.argv[1:]
try:
    health = json.loads(Path(filename).read_text())
except ValueError as error:
    raise SystemExit("Bridge health response is invalid JSON.") from error
if (not isinstance(health, dict)
        or health.get("ok") is not True
        or health.get("bridge") != "lajur-preview-v1"
        or health.get("device_ready") is not True
        or health.get("deploy_busy") is not False
        or health.get("package") != package):
    raise SystemExit("The selected bridge is not ready for the Lab preview.")
limit = health.get("max_bytes")
if type(limit) is not int or int(size) > limit:
    raise SystemExit("The APK exceeds the bridge upload limit or the limit is missing.")
PY

status=$(curl --disable -sS --connect-timeout 15 --max-time 180 \
  --header 'Content-Type: application/vnd.android.package-archive' \
  --header 'X-Lajur-Preview: deploy-v1' \
  --header "X-Lajur-SHA256: $digest" \
  --data-binary "@$apk" \
  --output "$work/result.json" --write-out '%{http_code}' "$bridge/v1/deploy")
python3 -B - "$work/result.json" "$status" "$package" "$version" "$digest" <<'PY'
import json
import sys
from pathlib import Path

filename, status, package, version, digest = sys.argv[1:]
try:
    result = json.loads(Path(filename).read_text())
except ValueError as error:
    raise SystemExit(f"Bridge returned invalid JSON (HTTP {status}).") from error
print(json.dumps(result, indent=2))
if (not isinstance(result, dict)
        or not 200 <= int(status) < 300
        or result.get("ok") is not True
        or result.get("installed") is not True
        or result.get("launched") is not True
        or result.get("package") != package
        or str(result.get("version_code")) != version
        or result.get("sha256") != digest):
    raise SystemExit(f"Bridge did not confirm installation and launch of the verified APK (HTTP {status}).")
PY
