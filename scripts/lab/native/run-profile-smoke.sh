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
if [[ -z "$sdk" ]]; then
  for candidate in /usr/local/lib/android/sdk "$HOME/.local/share/lajur-android/android-sdk"; do
    if [[ -d "$candidate/cmdline-tools" ]]; then sdk="$candidate"; break; fi
  done
fi
[[ -d "$sdk/cmdline-tools" ]] || { echo 'Android SDK command-line tools missing.' >&2; exit 1; }
export ANDROID_HOME="$sdk" ANDROID_SDK_ROOT="$sdk"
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
image='system-images;android-35;google_apis;x86_64'
# Runner image may intentionally omit emulator or platform-tools. Install
# the required official SDK components rather than mistaking it for app FC.
timeout 480 "$cli/sdkmanager" --sdk_root="$sdk" --install "platform-tools" "emulator" "$image" >&2
[[ -x "$sdk/emulator/emulator" && -x "$sdk/platform-tools/adb" ]] || exit 1
export PATH="$sdk/platform-tools:$sdk/emulator:$PATH"
"$sdk/emulator/emulator" -accel-check >&2
work=$(mktemp -d "${RUNNER_TEMP:?}/lajur-smoke.XXXXXXXX")
emulator_pid=''
cleanup() {
  local result=$?
  trap - EXIT
  if [[ -n "$emulator_pid" ]]; then
    timeout -k 2s 4s adb -s emulator-5554 emu kill >/dev/null 2>&1 || true
    kill "$emulator_pid" 2>/dev/null || true
    # Never wait indefinitely on an emulator that ignores graceful shutdown.
    for _ in {1..20}; do
      kill -0 "$emulator_pid" 2>/dev/null || break
      sleep .25
    done
    if kill -0 "$emulator_pid" 2>/dev/null; then
      kill -KILL "$emulator_pid" 2>/dev/null || true
    fi
  fi
  rm -rf -- "$work"
  exit "$result"
}
trap cleanup EXIT
# Old and new SDK tools must agree on the AVD registry. Explicitly set it,
# provide a hardware profile to avoid interactive creation, and fail now
# rather than waiting on adb if no AVD was actually written.
export ANDROID_AVD_HOME="$work/avd"
mkdir -p "$ANDROID_AVD_HOME"
"$cli/avdmanager" create avd --force -n lajur-profile-smoke --package "$image" \
  --device pixel_5 --path "$ANDROID_AVD_HOME/lajur-profile-smoke.avd" </dev/null >&2
test -s "$ANDROID_AVD_HOME/lajur-profile-smoke.ini"
test -s "$ANDROID_AVD_HOME/lajur-profile-smoke.avd/config.ini"
"$sdk/emulator/emulator" -list-avds | grep -Fx lajur-profile-smoke >&2
"$sdk/emulator/emulator" -avd lajur-profile-smoke -port 5554 -no-window -no-audio \
  -no-boot-anim -no-snapshot -gpu swiftshader_indirect -accel on -memory 2048 \
  >"$work/emulator.log" 2>&1 &
emulator_pid=$!
sleep 2
if ! kill -0 "$emulator_pid" 2>/dev/null; then
  tail -60 "$work/emulator.log" >&2
  exit 1
fi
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
    grep -E 'ERROR|Boot completed|PANIC' "$work/emulator.log" | tail -8 >&2 || true
  fi
  exit 1
fi
cp -- "$work/receipt" "$receipt"
