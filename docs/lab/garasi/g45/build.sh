#!/usr/bin/env bash
# Local sample with a disposable certificate. No deployment or device access.
set -euo pipefail
umask 077
here="$(cd "$(dirname "$0")" && pwd)"
root="$(cd "$here/../../../../apps/android" && pwd)"
out="$(mktemp -d "${TMPDIR:-/tmp}/lajur-garasi.XXXXXXXX")"
apk="$out/Lajur-Garasi-50.apk"
cd "$root"
unset LAJUR_APPROVED_SYNTHETIC_ORIGIN
./gradlew --max-workers=2 -Pkotlin.compiler.execution.strategy=in-process -I "$here/garage.init.gradle" -PlabVersionCode=50 -PlabProfileTrack=sample \
  -Dorg.gradle.jvmargs="-Xmx5g -XX:ReservedCodeCacheSize=768m -XX:ActiveProcessorCount=4" :app:assembleLabProfile
bt="${ANDROID_HOME:?}/build-tools/35.0.0"
unsigned="$root/app/build/outputs/apk/lab/profile/app-lab-profile-unsigned.apk"
"$bt/zipalign" -P 16 4 "$unsigned" "$out/aligned.apk"
keydir=$(mktemp -d "$out/key.XXXXXXXX")
trap 'rm -f "$keydir/sample.p12"; rmdir "$keydir"' EXIT
export G45_PASS
G45_PASS=$(python3 -c 'import secrets; print(secrets.token_hex(24))')
keytool -genkeypair -storetype PKCS12 -keystore "$keydir/sample.p12" -storepass:env G45_PASS -alias lab -keyalg RSA -keysize 3072 -validity 365 -dname "CN=Lajur synthetic G45"
"$bt/apksigner" sign --ks "$keydir/sample.p12" --ks-pass env:G45_PASS --out "$apk" "$out/aligned.apk"
"$bt/apksigner" verify --verbose --print-certs "$apk"
"$bt/zipalign" -c -P 16 4 "$apk"
"$bt/aapt" dump badging "$apk" > "$out/package.txt"
grep "^package: name='id.lajur.lab.profile.g45.garasi50'" "$out/package.txt"
grep "^application-label:" "$out/package.txt"
if grep -E 'application-debuggable|android.permission.INTERNET' "$out/package.txt"; then exit 1; fi
sha256sum "$apk"
