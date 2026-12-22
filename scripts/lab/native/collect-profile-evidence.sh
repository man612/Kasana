#!/usr/bin/env bash
# Sign only the isolated Profile APK. Never use or expose a production key.
set +x
set -euo pipefail
umask 077

if (( $# != 3 )) || [[ ! "$1" =~ ^(sample|stable)$ ]]; then
  echo "usage: $0 sample|stable VERSION_CODE NEW_ARTIFACT_DIRECTORY" >&2
  exit 2
fi
track=$1 version=$2 output=$3
[[ "$version" =~ ^[1-9][0-9]{0,9}$ ]] && (( version <= 2100000000 )) || {
  echo 'Invalid Profile build versionCode.' >&2; exit 2;
}
[[ ! -e "$output" ]] || { echo 'Use a new artifact directory.' >&2; exit 2; }
repo=$(git -C "$(dirname -- "${BASH_SOURCE[0]}")" rev-parse --show-toplevel)
sha=$(git -C "$repo" rev-parse HEAD)
tree=$(git -C "$repo" rev-parse HEAD^{tree})
if [[ -n "${LAJUR_ANDROID_EXPECTED_SHA-}" && "$sha" != "$LAJUR_ANDROID_EXPECTED_SHA" ]]; then
  echo 'Cannot sign a different revision than the expected CI checkout.' >&2; exit 1
fi
[[ -z "$(git -C "$repo" status --porcelain --untracked-files=no)" ]] || {
  echo 'Refusing to sign tracked worktree changes.' >&2; exit 1;
}
sdk="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
tools="${sdk:?Preflight-verified Android SDK is required}/build-tools/35.0.0"
for binary in "$tools/apksigner" "$tools/zipalign"; do test -x "$binary"; done
# GitHub's prepared image uses latest (or its versioned command-line tools dir).
analyzer="$sdk/cmdline-tools/latest/bin/apkanalyzer"
if [[ ! -x "$analyzer" ]]; then
  mapfile -t analyzers < <(find "$sdk/cmdline-tools" -path '*/bin/apkanalyzer' -type f | LC_ALL=C sort -Vr)
  analyzer="${analyzers[0]-}"
fi
[[ -x "$analyzer" ]] || { echo 'Prepared SDK is missing apkanalyzer.' >&2; exit 1; }

build="$repo/apps/android/app/build/outputs"
unsigned="$build/apk/lab/profile/app-lab-profile-unsigned.apk"
debug="$build/apk/lab/debug/app-lab-debug.apk"
mapping="$build/mapping/labProfile/mapping.txt"
if [[ "$track" == sample && "${LAJUR_COMPARE_MERGED_DEBUG:-0}" == 1 ]]; then
  # The sample-only workflow may merge the comparison manifest, never package Debug.
  debug="$repo/apps/android/app/build/intermediates/merged_manifest/labDebug/processLabDebugMainManifest/AndroidManifest.xml"
  [[ ! -e "$build/apk/lab/debug" ]]
  if [[ "$GITHUB_REF" != refs/heads/lab/lajur-android-motion-integration-20261216 ]]; then
    # Distinct, owner-authorized trial-only branch. Never relax the release gate.
    [[ "${GITHUB_REPOSITORY-}" == man612/Kasana && "$GITHUB_REF" == refs/heads/lab/lajur-ui-prototype-20261222 &&
       "${GITHUB_WORKFLOW-}" == "Lajur UI Prototype Offline" && "${GITHUB_ACTIONS-}" == true ]]
  fi
fi
for file in "$unsigned" "$debug" "$mapping"; do
  [[ -s "$file" && ! -L "$file" ]] || { echo "Missing required build output: ${file##*/}" >&2; exit 1; }
done

tmp=$(mktemp -d "${RUNNER_TEMP:-${TMPDIR:-/tmp}}/lajur-profile.XXXXXXXX")
trap 'rm -rf -- "$tmp"' EXIT
if [[ "$track" = sample ]]; then
  # Compare only. This key cannot update older or later sample APKs.
  key="$tmp/disposable-sample.p12"
  alias=lajur-profile-sample
  LAJUR_PROFILE_STORE_PASSWORD=$(od -An -N24 -tx1 /dev/urandom | tr -d ' \n')
  LAJUR_PROFILE_KEY_PASSWORD=$LAJUR_PROFILE_STORE_PASSWORD
  export LAJUR_PROFILE_STORE_PASSWORD LAJUR_PROFILE_KEY_PASSWORD
  keytool -genkeypair -noprompt -storetype PKCS12 -keystore "$key" -alias "$alias" \
    -storepass:env LAJUR_PROFILE_STORE_PASSWORD -keypass:env LAJUR_PROFILE_KEY_PASSWORD \
    -keyalg RSA -keysize 2048 -validity 30 -dname 'CN=Lajur Lab Disposable Profile Sample'
  fingerprint=$(keytool -exportcert -keystore "$key" -alias "$alias" -storepass:env LAJUR_PROFILE_STORE_PASSWORD | sha256sum)
  fingerprint=${fingerprint%% *}
else
  # Deliberately out of repository CI until a separately owner-approved
  # signing channel, credential scope and custody plan exist.
  [[ "${GITHUB_ACTIONS-}" != true && "${CI-}" != true ]] || {
    echo 'Stable owner signing is not enabled in CI.' >&2; exit 1;
  }
  key=$(realpath -e "${LAJUR_PROFILE_KEYSTORE:?Supply the approved owner keystore outside Git}")
  [[ -f "$key" && "$key" != "$repo/"* ]] || {
    echo 'Owner key must not be stored in the source checkout.' >&2; exit 1;
  }
  alias=${LAJUR_PROFILE_KEY_ALIAS:?Supply the approved lab-only key alias}
  : "${LAJUR_PROFILE_STORE_PASSWORD:?Supply password through approved secret injection}"
  : "${LAJUR_PROFILE_KEY_PASSWORD:?Supply password through approved secret injection}"
  fingerprint=${LAJUR_PROFILE_EXPECTED_CERT_SHA256:?Supply the approved lab certificate fingerprint}
  previous=${LAJUR_PROFILE_PREVIOUS_VERSION_CODE:?Supply last verified same-channel versionCode, or 0 on the first build}
  [[ "$fingerprint" =~ ^[0-9a-f]{64}$ && "$previous" =~ ^(0|[1-9][0-9]{0,9})$ ]] && (( version > previous )) || {
    echo 'Stable Profile is missing a valid expected fingerprint or newer build version.' >&2; exit 1;
  }
  if [[ "$previous" != 0 ]]; then
    prior=${LAJUR_PROFILE_PREVIOUS_APK:?Supply the last signed stable lab APK for comparison}
    [[ -s "$prior" && -f "$prior" && ! -L "$prior" ]] || exit 1
    # Freeze the bytes so the verifier and manifest reader inspect the same file.
    cp -- "$prior" "$tmp/previous.apk"
    "$tools/apksigner" verify --verbose --print-certs "$tmp/previous.apk" > "$tmp/prior-signature.txt"
    prior_cert=$(awk '/^Signer #[0-9]+ certificate SHA-256 digest: /{print $NF}' "$tmp/prior-signature.txt")
    [[ "$prior_cert" = "$fingerprint" ]] || { echo 'Previous signer mismatch.' >&2; exit 1; }
    "$analyzer" manifest print "$tmp/previous.apk" > "$tmp/previous.xml"
    prior_hash=$(sha256sum "$tmp/previous.apk")
  fi
fi

"$tools/zipalign" -P 16 -f 4 "$unsigned" "$tmp/aligned.apk"
"$tools/apksigner" sign --ks "$key" --ks-key-alias "$alias" \
  --ks-pass env:LAJUR_PROFILE_STORE_PASSWORD --key-pass env:LAJUR_PROFILE_KEY_PASSWORD \
  --out "$tmp/lajur-lab-profile-$track.apk" "$tmp/aligned.apk"
signed="$tmp/lajur-lab-profile-$track.apk"
"$tools/zipalign" -c -P 16 4 "$signed"
"$tools/apksigner" verify --verbose --print-certs "$signed" > "$tmp/signature.txt"
actual_fingerprint=$(awk '/^Signer #[0-9]+ certificate SHA-256 digest: /{print $NF}' "$tmp/signature.txt")
[[ "$actual_fingerprint" = "$fingerprint" ]] || {
  echo 'Profile APK certificate mismatch. Do not publish.' >&2; exit 1;
}
"$analyzer" manifest print "$signed" > "$tmp/profile-manifest.xml"
if [[ "$debug" == *.xml ]]; then
  cp -- "$debug" "$tmp/debug-manifest.xml"
else
  "$analyzer" manifest print "$debug" > "$tmp/debug-manifest.xml"
fi
python3 "$repo/scripts/lab/native/check-profile-apk.py" "$track" "$version" "$tmp/profile-manifest.xml" "$tmp/debug-manifest.xml" "$mapping" > "$tmp/profile.txt"

python3 "$repo/scripts/lab/native/check-native-pages.py" "$signed" >> "$tmp/profile.txt"
if [[ "$track" = stable && "$previous" != 0 ]]; then
  python3 - "$repo/scripts/lab/native/check-profile-apk.py" "$tmp/previous.xml" "$tmp/profile-manifest.xml" "$previous" "$prior_cert" "$actual_fingerprint" <<'PYTHON'
import runpy, sys, xml.etree.ElementTree as ET
script, prior, candidate, version, expected, actual = sys.argv[1:]
checks = runpy.run_path(script)
checks["verify_pair"](ET.parse(prior).getroot(), ET.parse(candidate).getroot(), int(version), expected, actual)
PYTHON
  printf 'previous_apk_sha256=%s\nprevious_code=%s\n' "${prior_hash%% *}" "$previous" >> "$tmp/profile.txt"
fi
entries=$(unzip -Z1 "$signed")
if grep -Eiq '(^|/)([.]env[^/]*|[^/]+[.](pem|key|jks|p12|keystore))$' <<< "$entries"; then
  echo 'Unexpected credential-shaped entry in Profile APK.' >&2; exit 1
fi
grep -Fxq 'assets/ledger.json' <<< "$entries"
test "$(du -m "$signed" | cut -f1)" -le 48
mapping_hash=$(sha256sum "$mapping")
test "$(printf '%s\n' "${mapping_hash%% *}" | wc -c)" -eq 65
mkdir -p "$output"
cp -- "$signed" "$tmp/signature.txt" "$tmp/profile-manifest.xml" "$tmp/profile.txt" "$output/"
{
  printf 'sha=%s\ntree=%s\nrun_id=%s\ntrack=%s\ncertificate_sha256=%s\nr8_mapping_sha256=%s\n' \
    "$sha" "$tree" "${GITHUB_RUN_ID-}" "$track" "$fingerprint" "${mapping_hash%% *}"
  grep -Fxq 'assets/dexopt/baseline.prof' <<< "$entries" &&
    echo 'packaged_profile_detected=true' || echo 'packaged_profile_detected=false'
  printf 'app_generated_baseline_profile=NOT_VERIFIED\nphysical_performance=NOT_RUN\nproduction=NO\n'
} > "$output/provenance.txt"
(
  cd "$output"
  sha256sum ./* > sha256sums.txt
  sha256sum -c sha256sums.txt
)
cat "$output/profile.txt" "$output/provenance.txt"
