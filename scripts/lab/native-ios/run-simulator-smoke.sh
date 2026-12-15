#!/usr/bin/env bash
# ARM simulator only. No Apple account, signing, provisioning, IPA, or uploads.
set -euo pipefail
umask 077

if (( $# != 1 )); then
  echo "usage: $0 <new-synthetic-evidence-directory>" >&2
  exit 2
fi
output=$1
[[ ! -e "$output" ]] || { echo 'Use a fresh output directory.' >&2; exit 2; }
if [[ "$(uname -s)" != Darwin || "$(uname -m)" != arm64 ]]; then
  echo 'I-R1 requires an actual standard macOS arm64 host and installed Xcode/simulator.' >&2
  exit 3
fi
repo=$(git -C "$(dirname -- "${BASH_SOURCE[0]}")" rev-parse --show-toplevel)
sha=$(git -C "$repo" rev-parse HEAD)
tree=$(git -C "$repo" rev-parse HEAD^{tree})
test "$sha" = "${LAJUR_IOS_EXPECTED_SHA:?An exact workflow checkout SHA is required}"
export DEVELOPER_DIR=/Applications/Xcode_26.0.1.app/Contents/Developer
test -d "$DEVELOPER_DIR"
xcodebuild -version | tee /dev/stderr | grep -Fx 'Xcode 26.0.1'
test "$(xcrun --sdk iphonesimulator --show-sdk-version)" = 26.0
sw_vers
uname -m
xcode-select -p
xcodebuild -showsdks
xcrun simctl list runtimes
xcrun simctl list devices available
java -version
javac -version
node --version
df -h "$repo" "${RUNNER_TEMP:-/tmp}"

tmp=$(mktemp -d "${RUNNER_TEMP:-/tmp}/lajur-ios.XXXXXXXX")
udid=
booted_here=false
cleanup() {
  local rc=$?
  if [[ "$booted_here" = true ]]; then xcrun simctl shutdown "$udid" || true; fi
  rm -rf -- "$tmp"
  return "$rc"
}
trap cleanup EXIT
xcrun simctl list devices available --json > "$tmp/devices.json"
selector=$(python3 - "$tmp/devices.json" <<'PY'
import json
import re
import sys

runtime = "com.apple.CoreSimulator.SimRuntime.iOS-26-0"
devices = json.load(open(sys.argv[1]))["devices"].get(runtime, [])
iphones = [
    d for d in devices
    if d.get("isAvailable") is True and d.get("name", "").startswith("iPhone ")
    and d.get("state") in ("Booted", "Shutdown")
    and re.fullmatch(r"[0-9a-fA-F-]{36}", d.get("udid", ""))
]
if not iphones:
    raise SystemExit("iOS 26.0 iPhone simulator not preinstalled; no OS/runtime was downloaded")
device = min(iphones, key=lambda row: (row["name"] != "iPhone 17", row["name"], row["udid"]))
print(device["udid"] + "\t" + device["state"] + "\t" + device["name"])
PY
)
IFS=$'\t' read -r udid device_state device_name <<< "$selector"
if [[ "$device_state" = Shutdown ]]; then
  xcrun simctl boot "$udid"
  booted_here=true
fi
xcrun simctl bootstatus "$udid" -b
printf 'Simulator: %s (iOS 26.0, arm64)\n' "$device_name"

cd "$repo/apps/android"
./gradlew --version
time ./gradlew --no-daemon --max-workers=1 --stacktrace \
  :shared:iosSimulatorArm64Test --device "$udid" :shared:linkDebugFrameworkIosSimulatorArm64
framework=shared/build/bin/iosSimulatorArm64/debugFramework/LajurShared.framework
test -s "$framework/LajurShared"
test "$(xcrun lipo -archs "$framework/LajurShared")" = arm64

project="$repo/apps/iosApp/LajurLab.xcodeproj"
test -d "$project"
xcodebuild -project "$project" -list
time xcodebuild -project "$project" -scheme LajurLab -configuration Debug \
  -destination "platform=iOS Simulator,id=$udid" -derivedDataPath "$tmp/derived" \
  -resultBundlePath "$tmp/smoke.xcresult" -parallel-testing-enabled NO -jobs 2 \
  CODE_SIGNING_ALLOWED=NO LAJUR_SOURCE_SHA="$sha" test

app="$tmp/derived/Build/Products/Debug-iphonesimulator/LajurLab.app"
test -d "$app"
plist="$app/Info.plist"
test "$(/usr/libexec/PlistBuddy -c 'Print :CFBundleIdentifier' "$plist")" = id.lajur.lab.ios
test "$(/usr/libexec/PlistBuddy -c 'Print :LajurSourceSHA' "$plist")" = "$sha"
app_binary=$(/usr/libexec/PlistBuddy -c 'Print :CFBundleExecutable' "$plist")
test "$(xcrun lipo -archs "$app/$app_binary")" = arm64
xcrun xcresulttool get test-results summary --path "$tmp/smoke.xcresult" >"$tmp/summary.json"
xcrun xcresulttool export attachments --path "$tmp/smoke.xcresult" --output-path "$tmp/attachments"

python3 - "$tmp" "$output" "$repo/apps/android/shared/build/test-results/iosSimulatorArm64Test" <<'PY'
import json
from pathlib import Path
import re
import shutil
import struct
import sys
import xml.etree.ElementTree as ET

tmp, output, native_results = map(Path, sys.argv[1:])
summary = json.loads((tmp / "summary.json").read_text())
counts = {key: int(summary[key]) for key in ("totalTestCount", "passedTests", "failedTests", "skippedTests")}
if counts["passedTests"] < 1 or counts["failedTests"] or counts["skippedTests"]:
    raise SystemExit(f"Expected executed XCTest success: {counts}")

native_counts = {key: 0 for key in ("tests", "failures", "errors", "skipped")}
for report in native_results.glob("TEST-*.xml"):
    xml = ET.parse(report).getroot()
    if xml.tag != "testsuite":
        raise SystemExit("Expected Kotlin/Native JUnit testsuite results")
    for key in native_counts:
        native_counts[key] += int(xml.attrib.get(key, "0"))
if native_counts["tests"] <= native_counts["skipped"] or native_counts["failures"] or native_counts["errors"]:
    raise SystemExit(f"Expected executed Kotlin/Native tests: {native_counts}")

# Only test-owned named PNGs enter the artifact. Raw XCResult, diagnostics,
# automatic captures and runner paths are not published.
attachment_dir = tmp / "attachments"
attachments = json.loads((attachment_dir / "manifest.json").read_text())
previews = {}
for test in attachments:
    if not re.search(r"(?:^|/)LajurLabUITests/testSharedEntry\(\)$", test.get("testIdentifier", "")):
        continue
    for item in test.get("attachments", []):
        human = item.get("suggestedHumanReadableName", "")
        stem = re.match(r"^(lajur-[a-z0-9-]+)(?:[._ ]|$)", human, flags=re.IGNORECASE)
        name = item.get("exportedFileName", "")
        if stem is None or not re.fullmatch(r"[A-Za-z0-9_.-]+[.]png", name, flags=re.IGNORECASE):
            continue
        source = attachment_dir / name
        if source.is_symlink() or not source.is_file():
            raise SystemExit("Invalid XCTest attachment path")
        with source.open("rb") as image:
            png = image.read(24)
        if png[:16] != b"\x89PNG\r\n\x1a\n\x00\x00\x00\rIHDR" or min(struct.unpack(">II", png[16:24])) < 64:
            raise SystemExit("Expected actual simulator PNG")
        key = f"{stem[1].lower()}.png"
        if key in previews:
            raise SystemExit("Ambiguous duplicate synthetic XCTest attachment name")
        previews[key] = source
if not {"lajur-shared-before.png", "lajur-shared-after.png"} <= previews.keys():
    raise SystemExit("Expected named before/after PNG attachments for the shared entry XCTest")
(output / "previews").mkdir(parents=True)
for name, source in sorted(previews.items()):
    shutil.copyfile(source, output / "previews" / name)
(output / "test-summary.json").write_text(
    json.dumps({"xctest": counts, "kotlinNative": native_counts}, indent=2) + "\n",
    encoding="utf-8",
)
figures = "".join(
    f'<figure><img src="previews/{name}" alt="{name[:-4]}"><figcaption>{name[:-4]}</figcaption></figure>'
    for name in sorted(previews)
)
(output / "index.html").write_text(
    '<!doctype html><html lang="id"><meta charset="utf-8"><meta name="viewport" content="width=device-width">'
    '<title>Lajur Lab: uji simulator iOS</title><style>body{font:1rem system-ui;margin:1rem}'
    'main{display:grid;gap:1rem;grid-template-columns:repeat(auto-fit,minmax(min(100%,16rem),1fr))}'
    'figure{margin:0}img{width:100%;height:auto}</style><h1>Lajur. Lab</h1>'
    '<p>Hasil XCTest pada simulator dengan data fiktif. Ini bukan foto iPhone, hasil performa, '
    'atau aplikasi yang sudah ditandatangani untuk distribusi.</p><main>' + figures + "</main>",
    encoding="utf-8",
)
PY
printf 'sha=%s\ntree=%s\nrun_id=%s\nrun_attempt=%s\nxcode=26.0.1\nsimulator_os=26.0\nsimulator_device=%s\narch=arm64\nphysical=NOT_RUN\nrelease=NO\n' \
  "$sha" "$tree" "${GITHUB_RUN_ID-}" "${GITHUB_RUN_ATTEMPT-}" "$device_name" >"$output/provenance.txt"
test "$(du -sm "$output" | cut -f1)" -lt 16
(
  cd "$output"
  shasum -a 256 index.html provenance.txt test-summary.json previews/*.png > sha256sums.txt
  shasum -a 256 -c sha256sums.txt
)
