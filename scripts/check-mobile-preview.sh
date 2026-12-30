#!/usr/bin/env bash
# Windows offline test slot only. No installation or remote requests.
set -euo pipefail
cd "$(dirname "$0")/.."
apk=apps/mobile/android/app/build/outputs/apk/release/app-release.apk
slot=id.lajur.lab.preview
tools="${ANDROID_HOME:?Set ANDROID_HOME}/build-tools/37.0.0"
[[ -s "$apk" && $(wc -c < "$apk") -le 125829120 ]]
[[ $("$tools/aapt2" dump packagename "$apk") == "$slot" ]]
badging=$("$tools/aapt2" dump badging "$apk")
grep -Fq "launchable-activity: name='id.lajur.lab.MainActivity'" <<<"$badging"
grep -Fq 'application-debuggable' <<<"$badging"
manifest=$("$tools/aapt2" dump xmltree --file AndroidManifest.xml "$apk")
for flag in allowBackup usesCleartextTraffic; do
  grep -Eq "android:$flag[(]0x[0-9a-f]+[)]=false$" <<<"$manifest"
done
perms=$("$tools/aapt2" dump permissions "$apk")
if grep -Ev "^(package: id[.]lajur[.]lab[.]preview|permission: id[.]lajur[.]lab[.]preview[.]DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION|uses-permission: name='id[.]lajur[.]lab[.]preview[.]DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION')$" <<<"$perms"; then
  echo 'Unexpected permission in offline APK' >&2
  exit 1
fi
unzip -tq "$apk" assets/index.android.bundle
"$tools/apksigner" verify --print-certs "$apk" | grep 'certificate SHA-256 digest'
sha256sum "$apk"
