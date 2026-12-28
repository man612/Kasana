#!/usr/bin/env bash
# Local sample only. No installation, ADB, remote service or release signing.
set -euo pipefail
umask 077
root=$(git rev-parse --show-toplevel)
cd "$root"
revision=$(git rev-parse --verify "${1:-HEAD}^{commit}")
out=$(mktemp -d "${TMPDIR:-/tmp}/g45-lab47.XXXXXXXX")
echo "Profile source $revision in $out"
git archive "$revision" apps/android scripts/lab/worthful scripts/lab/native-preview/g45 packages/shared packages/backend/src/tests/fixtures/lajur-transfer.json | tar -x -C "$out"
cd "$out"
src=apps/android/app/src/lab/kotlin/id/lajur/lab
tools=scripts/lab/native-preview/g45
sed -e "s/model.exploreSample()/model.exploreSample(includeExamples=false)/" -e 's/\.profile\.g45"/.profile.g45.m23u.cp47"/' "$tools/ProfileSweep.kt" > "$src/Sweep.kt"
sed -i '/^                LabApp(model)$/a\                Sweep()' "$src/MainActivity.kt"
test "$(grep -c '^                Sweep()$' "$src/MainActivity.kt")" = 1
sed "s/\.profile\.g45'/.profile.g45.m23u.cp47'/" "$tools/g45.init.gradle" > g45.init.gradle
sed 's/Lajur\. G45 120/Lajur. CP47 G45/' "$tools/AndroidManifest.xml" > AndroidManifest.xml
unset LAJUR_APPROVED_SYNTHETIC_ORIGIN
cd apps/android
flags=(--offline)
if [[ ${LAJUR_FETCH_BUILD_DEPS:-0} == 1 ]]; then flags=(); fi
./gradlew "${flags[@]}" --no-daemon --max-workers=2 -I "$out/g45.init.gradle" \
  -Dorg.gradle.jvmargs="-Xmx6g -XX:ActiveProcessorCount=4" \
  -Pkotlin.compiler.execution.strategy=in-process -PlabProfileTrack=sample :app:assembleLabProfile
cd "$out"
bt="${ANDROID_HOME:?}/build-tools/35.0.0"
apk=Lajur-CP47-G45.apk
"$bt/zipalign" -P 16 4 app-build/outputs/apk/lab/profile/app-lab-profile-unsigned.apk aligned.apk
# Ephemeral sample key. Keep the package/hash allowlist strict for physical runs.
keydir=$(mktemp -d "$out/key.XXXXXXXX")
trap 'rm -f "$keydir/sample.p12"; rmdir "$keydir"' EXIT
export G45_PASS
G45_PASS=$(python3 -c 'import secrets; print(secrets.token_hex(24))')
keytool -genkeypair -storetype PKCS12 -keystore "$keydir/sample.p12" -storepass:env G45_PASS \
  -alias lab -keyalg RSA -keysize 3072 -validity 365 -dname "CN=Lajur synthetic G45"
"$bt/apksigner" sign --ks "$keydir/sample.p12" --ks-pass env:G45_PASS --out "$apk" aligned.apk
"$bt/apksigner" verify --verbose --print-certs "$apk"
"$bt/zipalign" -c -P 16 4 "$apk"
"$bt/aapt" dump badging "$apk" > package.txt
grep "^package: name='id.lajur.lab.profile.g45.m23u.cp47'" package.txt
if grep -E 'application-debuggable|android.permission.INTERNET' package.txt; then exit 1; fi
sha256sum "$apk"
