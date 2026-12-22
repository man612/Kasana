#!/usr/bin/env bash
# Boot an ephemeral API 35 Android emulator only inside the isolated public lab.
set -euo pipefail
[[ "$#" = 2 && "${GITHUB_ACTIONS:-}" = true && "${RUNNER_ENVIRONMENT:-}" = github-hosted &&
   "${GITHUB_REPOSITORY:-}" = man612/Kasana && "${GITHUB_EVENT_NAME:-}" = push &&
   "${GITHUB_REF:-}" = refs/heads/lab/lajur-android-motion-integration-20261216 ]] || exit 2
apk=$1
receipt=$2
[[ -f "$apk" && ! -e "$receipt" ]] || exit 2
sdk=${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}
[[ -d "$sdk" && -x "$sdk/emulator/emulator" && -x "$sdk/platform-tools/adb" ]] || {
  echo 'Prepared SDK does not contain emulator/platform-tools.' >&2; exit 1;
}
export PATH="$sdk/platform-tools:$sdk/emulator:$PATH"
cli="$sdk/cmdline-tools/latest/bin"
if [[ ! -x "$cli/sdkmanager" ]]; then
  mapfile -t managers < <(find "$sdk/cmdline-tools" -path '*/bin/sdkmanager' -type f | LC_ALL=C sort -Vr)
  cli=$(dirname "${managers[0]:?SDK manager is not available}")
fi
[[ -x "$cli/avdmanager" ]] || exit 1
[[ -c /dev/kvm ]] || { echo 'KVM missing; cannot claim runtime validation.' >&2; exit 1; }
if [[ ! -r /dev/kvm || ! -w /dev/kvm ]]; then
  sudo chown "$(id -u):$(id -g)" /dev/kvm
  sudo chmod 0600 /dev/kvm
fi
"$sdk/emulator/emulator" -accel-check >&2
image='system-images;android-35;google_apis;x86_64'
timeout 360 "$cli/sdkmanager" --install "$image" >&2
printf 'no\n' | "$cli/avdmanager" create avd -n lajur-profile-smoke -k "$image" >&2
work=$(mktemp -d "${RUNNER_TEMP:?}/lajur-smoke.XXXXXXXX")
emulator_pid=''
cleanup() {
  if [[ -n "$emulator_pid" ]]; then
    adb -s emulator-5554 emu kill >/dev/null 2>&1 || true
    kill "$emulator_pid" 2>/dev/null || true
    wait "$emulator_pid" 2>/dev/null || true
  fi
  rm -rf -- "$work"
}
trap cleanup EXIT
"$sdk/emulator/emulator" -avd lajur-profile-smoke -port 5554 -no-window -no-audio \
  -no-boot-anim -no-snapshot -gpu swiftshader_indirect -accel on -memory 2048 \
  >"$work/emulator.log" 2>&1 &
emulator_pid=$!
script_dir=$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)
if ! python3 -B "$script_dir/profile-smoke.py" "$apk" --diagnostic "$work/crash.txt" >"$work/receipt"; then
  if [[ -s "$work/crash.txt" ]]; then
    # This is only the synthetic CI emulator's crash buffer. Retrace with the
    # mapping of the exact Profile that was just built, without publishing it.
    cat "$work/crash.txt" >&2
    mapping="$script_dir/../../../apps/android/app/build/outputs/mapping/labProfile/mapping.txt"
    if [[ -x "$cli/retrace" && -s "$mapping" ]]; then
      "$cli/retrace" "$mapping" "$work/crash.txt" >&2 || true
    fi
  else
    tail -60 "$work/emulator.log" >&2 || true
  fi
  exit 1
fi
cp -- "$work/receipt" "$receipt"
