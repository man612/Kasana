#!/usr/bin/env bash
# Verify only. No bootstrapping, license acceptance, or backend connection.
set -euo pipefail

usage() { printf '%s\n' "usage: $0 [--require-sdk]"; }
case "${1-}" in ''|--require-sdk) ;; -h|--help) usage; exit 0 ;; *) usage >&2; exit 2 ;; esac
(( $# <= 1 )) || { usage >&2; exit 2; }

repo=$(git -C "$(dirname -- "${BASH_SOURCE[0]}")" rev-parse --show-toplevel)
printf 'checkout=%s\ntree=%s\n' "$(git -C "$repo" rev-parse HEAD)" "$(git -C "$repo" rev-parse HEAD^{tree})"
if [[ -n ${LAJUR_ANDROID_EXPECTED_SHA-} ]]; then
  [[ "$(git -C "$repo" rev-parse HEAD)" = "$LAJUR_ANDROID_EXPECTED_SHA" ]] || {
    echo 'Wrong source revision for this Android run.' >&2
    exit 1
  }
fi
git -C "$repo" status --short --branch --untracked-files=no
printf 'host=%s/%s\nvisible_cpus=%s\n' "$(uname -s)" "$(uname -m)" "$(getconf _NPROCESSORS_ONLN)"
for counter in memory.max cpu.max; do
  [[ ! -r "/sys/fs/cgroup/$counter" ]] || printf 'cgroup.%s=%s\n' "$counter" "$(<"/sys/fs/cgroup/$counter")"
done
df -hP "$repo"
if command -v free >/dev/null; then free -h; fi
java -version
jdk_status=ready
if command -v javac >/dev/null && command -v jlink >/dev/null; then
  javac -version
  jlink --version
else
  echo 'jdk=runtime_only_or_incomplete (requires javac and jlink)' >&2
  jdk_status=missing
fi
node --version
node -e 'const [major,minor] = process.versions.node.split(".").map(Number); if (major < 22 || (major === 22 && minor < 18)) { console.error("The unchanged fixture input requires Node >= 22.18."); process.exit(1) }'

if [[ -n ${ANDROID_HOME-} && -n ${ANDROID_SDK_ROOT-} && "$ANDROID_HOME" != "$ANDROID_SDK_ROOT" ]]; then
  echo 'ANDROID_HOME and ANDROID_SDK_ROOT must name the same SDK.' >&2
  exit 1
fi
sdk=${ANDROID_HOME:-${ANDROID_SDK_ROOT:-"$HOME/.local/share/lajur-android/android-sdk"}}
if [[ -s "$sdk/platforms/android-36/android.jar" && -x "$sdk/build-tools/35.0.0/aapt2" && -x "$sdk/build-tools/35.0.0/apksigner" ]]; then
  echo 'sdk=android-36 build_tools=35.0.0'
  "$sdk/build-tools/35.0.0/aapt2" version
  "$sdk/build-tools/35.0.0/apksigner" version
else
  echo 'sdk=missing_or_incomplete (requires platforms;android-36 and build-tools;35.0.0)' >&2
  jdk_status=missing
fi
[[ ${1-} != --require-sdk || "$jdk_status" = ready ]] || exit 3
