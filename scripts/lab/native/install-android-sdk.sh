#!/usr/bin/env bash
# An optional setup hook for an isolated Linux Codex environment, not for CI.
# It will neither accept Android SDK terms nor modify an existing shared SDK.
set -euo pipefail

[[ ${1-} != --help && ${1-} != -h ]] || {
  echo "usage: $0 (no arguments; exports are printed for the caller)"
  exit 0
}
(( $# == 0 )) || { echo 'This script takes no arguments.' >&2; exit 2; }

here=$(cd "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)
if [[ -n ${ANDROID_HOME-} && -n ${ANDROID_SDK_ROOT-} && "$ANDROID_HOME" != "$ANDROID_SDK_ROOT" ]]; then
  echo 'ANDROID_HOME and ANDROID_SDK_ROOT must name the same SDK.' >&2
  exit 2
fi
isolated_root="$HOME/.local/share/lajur-android"
if [[ -x "$isolated_root/jdk-17/bin/javac" && -x "$isolated_root/jdk-17/bin/jlink" ]]; then
  export JAVA_HOME="$isolated_root/jdk-17"
  export PATH="$JAVA_HOME/bin:$PATH"
fi
isolated_sdk="$isolated_root/android-sdk"
sdk=${ANDROID_HOME:-${ANDROID_SDK_ROOT:-"$isolated_sdk"}}
if [[ -s "$sdk/platforms/android-35/android.jar" && -x "$sdk/build-tools/35.0.0/aapt2" && -x "$sdk/build-tools/35.0.0/apksigner" ]]; then
  export ANDROID_HOME="$sdk" ANDROID_SDK_ROOT="$sdk"
  "$here/preflight.sh" --require-sdk
  exit 0
fi
if [[ "$sdk" != "$isolated_sdk" ]]; then
  echo "Existing SDK is incomplete; refusing to change it. Unset both Android SDK variables to use the dedicated Lajur SDK." >&2
  exit 3
fi
[[ "$(uname -s)" = Linux && "$(uname -m)" = x86_64 ]] || {
  echo 'Pinned command-line bundle is for Linux x86_64 only.' >&2
  exit 3
}
java -version
for bin in curl unzip sha256sum mktemp flock; do
  command -v "$bin" >/dev/null || { printf 'Tool required: %s\n' "$bin" >&2; exit 3; }
done
mkdir -p "$sdk"
exec 9>"$sdk/.lajur-setup.lock"
flock -n 9 || { echo 'Another Lajur SDK setup is active.' >&2; exit 3; }
version=15859902
sha=4e4c464f145a7512b57d088ac6c278c03c9eea610886b35a5e0804e74eedf583
tools="$sdk/cmdline-tools/$version"
if [[ ! -x "$tools/bin/sdkmanager" ]]; then
  [[ ! -e "$tools" ]] || { echo 'Existing command-line tools directory is incomplete.' >&2; exit 3; }
  tmp=$(mktemp -d "$sdk/.cmdline.XXXXXXXX")
  trap 'rm -rf -- "$tmp"' EXIT
  curl --fail --silent --show-error --location --proto '=https' --proto-redir '=https' \
    --retry 2 --connect-timeout 15 --max-time 240 \
    "https://dl.google.com/android/repository/commandlinetools-linux-${version}_latest.zip" -o "$tmp/tools.zip"
  printf '%s  %s\n' "$sha" "$tmp/tools.zip" | sha256sum -c -
  unzip -q "$tmp/tools.zip" -d "$tmp/unpacked"
  test -x "$tmp/unpacked/cmdline-tools/bin/sdkmanager"
  mkdir -p "$sdk/cmdline-tools"
  mv -- "$tmp/unpacked/cmdline-tools" "$tools"
fi
if [[ ! -s "$sdk/licenses/android-sdk-license" ]]; then
  echo 'SDK license is not present in this dedicated SDK. No terms were accepted.' >&2
  printf 'For an authorized operator to review terms interactively: %q --sdk_root=%q --licenses\n' \
    "$tools/bin/sdkmanager" "$sdk" >&2
  exit 4
fi
# Fail instead of silently accepting any new terms; no extra packages/emulator.
"$tools/bin/sdkmanager" --sdk_root="$sdk" --install 'platforms;android-35' 'build-tools;35.0.0' < /dev/null
export ANDROID_HOME="$sdk" ANDROID_SDK_ROOT="$sdk"
"$here/preflight.sh" --require-sdk
printf 'export ANDROID_HOME=%q ANDROID_SDK_ROOT=%q\n' "$ANDROID_HOME" "$ANDROID_SDK_ROOT"
