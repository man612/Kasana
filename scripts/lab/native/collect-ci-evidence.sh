#!/usr/bin/env bash
# Package explicitly selected synthetic outputs only. Build/log directories
# aren't uploaded wholesale. This also rejects a misconfigured/non-lab APK.
set -euo pipefail

if (( $# != 1 )); then
  echo "usage: $0 <new-artifact-directory>" >&2
  exit 2
fi
output=$1
[[ ! -e "$output" ]] || { echo 'Use a fresh output directory.' >&2; exit 2; }
repo=$(git -C "$(dirname -- "${BASH_SOURCE[0]}")" rev-parse --show-toplevel)
sdk=${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}
build_tools="${sdk:?A preflight-verified Android SDK must be selected}/build-tools/35.0.0"
build="$repo/apps/android/app/build"
apk="$build/outputs/apk/lab/debug/app-lab-debug.apk"
[[ -f "$apk" && -s "$apk" && ! -L "$apk" ]] || { echo 'Lab debug APK missing or invalid.' >&2; exit 1; }
mapfile -d '' previews < <(find "$build/previews" -maxdepth 1 -type f -name '*.png' -print0 | sort -z)
mapfile -d '' results < <(find "$build/test-results/testLabDebugUnitTest" -maxdepth 1 -type f -name 'TEST-*.xml' -print0 | sort -z)
shared_results_dir="$repo/apps/android/shared/build/test-results/testAndroidHostTest"
mapfile -d '' shared_results < <(find "$shared_results_dir" -maxdepth 1 -type f -name 'TEST-*.xml' -print0 | sort -z)
(( ${#previews[@]} >= 2 && ${#results[@]} > 0 && ${#shared_results[@]} > 0 )) || {
  echo 'Compose renders and separate app/shared Android JUnit results are required.' >&2
  exit 1
}
mkdir -p "$output/previews"
"$build_tools/aapt2" dump badging "$apk" >"$output/apk-badging.txt"
grep -Eq '^package: name=.id[.]lajur[.]lab. versionCode=.[1-9][0-9]*. versionName=.' "$output/apk-badging.txt"
grep -Fx "sdkVersion:'26'" "$output/apk-badging.txt"
grep -Fx "targetSdkVersion:'35'" "$output/apk-badging.txt"
grep -Fx 'application-debuggable' "$output/apk-badging.txt"
# The only allowed permission is AndroidX's app-private receiver permission.
if grep -E '^uses-permission[^:]*:' "$output/apk-badging.txt" | grep -Ev "name='id[.]lajur[.]lab[.]DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION'"; then
  echo 'Unexpected permission in the synthetic-only APK. Do not distribute.' >&2
  exit 1
fi
if unzip -Z1 "$apk" | grep -Ei '(^|/)([.]env[^/]*|[^/]+[.](pem|key|jks|p12|keystore))$' >/dev/null; then
  echo 'Unexpected credential-shaped entry in Lab APK. Do not distribute.' >&2
  exit 1
fi
"$build_tools/apksigner" verify --verbose --print-certs "$apk" > "$output/apk-signature.txt"
grep -F 'certificate SHA-256 digest:' "$output/apk-signature.txt"
python3 - "$output" "${results[@]}" --shared "${shared_results[@]}" --png "${previews[@]}" <<'PY'
import html
import pathlib
import re
import shutil
import struct
import sys
import xml.etree.ElementTree as ET

output = pathlib.Path(sys.argv[1])
shared_separator = sys.argv.index("--shared")
png_separator = sys.argv.index("--png")
reports = {
    "app": sys.argv[2:shared_separator],
    "shared_android": sys.argv[shared_separator + 1:png_separator],
}
previews = sys.argv[png_separator + 1:]
summary = []
for scope, paths in reports.items():
    counts = {key: 0 for key in ("tests", "failures", "errors", "skipped")}
    for report in paths:
        suite = ET.parse(report).getroot()
        if suite.tag != "testsuite":
            raise SystemExit(f"{scope}: Expected JUnit testsuite results")
        for key in counts:
            counts[key] += int(suite.attrib.get(key, "0"))
    if counts["tests"] <= counts["skipped"] or counts["failures"] or counts["errors"]:
        raise SystemExit(f"{scope}: Cannot publish failed or skip-only tests: {counts}")
    summary.extend(f"{scope}.{key}={value}\n" for key, value in counts.items())
(output / "test-summary.txt").write_text("".join(summary), encoding="utf-8")
if not {"lajur-shared-before.png", "lajur-shared-after.png"} <= {source.name for source in map(pathlib.Path, previews)}:
    raise SystemExit("Cross-platform Android evidence requires before/after renders of the shared Compose entry")


figures = []
for source in map(pathlib.Path, previews):
    if not re.fullmatch(r"[A-Za-z0-9_-]+[.]png", source.name):
        raise SystemExit(f"Unexpected screenshot name: {source.name}")
    # Basic file and dimensions check; never substitute a generated mock.
    with source.open("rb") as image:
        png = image.read(24)
    if png[:16] != b"\x89PNG\r\n\x1a\n\x00\x00\x00\rIHDR":
        raise SystemExit(f"Not a PNG: {source.name}")
    width, height = struct.unpack(">II", png[16:24])
    if min(width, height) < 64:
        raise SystemExit(f"Invalid render dimensions: {source.name} {width} x {height}")
    shutil.copyfile(source, output / "previews" / source.name)
    label = html.escape(source.stem)
    figures.append(f'<figure><img src="previews/{source.name}" width="{width}" height="{height}" '
                   f'alt="{label}"><figcaption>{label} ({width} × {height} px)</figcaption></figure>')
(output / "index.html").write_text(
    '<!doctype html><html lang="id"><meta charset="utf-8"><meta name="viewport" content="width=device-width">'
    '<title>Lajur. Lab — hasil render pengujian</title>'
    '<style>body{font:1rem system-ui,sans-serif;margin:1rem;color:#181818}main{display:grid;gap:1rem;'
    'grid-template-columns:repeat(auto-fit,minmax(min(100%,16rem),1fr))}figure{margin:0}img{max-width:100%;'
    'height:auto;object-fit:contain}figcaption{margin:.4rem 0}</style>'
    '<h1>Lajur. Lab</h1><p>Gambar UI Compose dari pengujian di komputer cloud dengan data fiktif. '
    'Bukan foto HP, bukti performa fisik, atau rilis produksi.</p><main>'
    + "".join(figures) + "</main></html>\n",
    encoding="utf-8"
)
PY
cp -- "$apk" "$output/lajur-lab-debug.apk"
printf 'sha=%s\ntree=%s\nrun_id=%s\nrun_attempt=%s\nvariant=labDebug\nrenderer=Robolectric host\nphysical_test=NOT_RUN\nproduction=NO\n' \
  "$(git -C "$repo" rev-parse HEAD)" "$(git -C "$repo" rev-parse HEAD^{tree})" "${GITHUB_RUN_ID-}" "${GITHUB_RUN_ATTEMPT-}" \
  >"$output/provenance.txt"
test "$(du -sm -- "$output" | cut -f1)" -lt 64
(
  cd "$output"
  find . -type f ! -name sha256sums.txt -print0 | LC_ALL=C sort -z | xargs -0 sha256sum > sha256sums.txt
  sha256sum -c sha256sums.txt
)
