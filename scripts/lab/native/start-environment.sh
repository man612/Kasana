#!/usr/bin/env bash
# Entry point for reusable private Codex sessions. This performs no installs.
set -euo pipefail

here=$(cd "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)
root="$HOME/.local/share/lajur-android"
if [[ -x "$root/jdk-17/bin/javac" && -x "$root/jdk-17/bin/jlink" ]]; then
  export JAVA_HOME="$root/jdk-17"
  export PATH="$JAVA_HOME/bin:$PATH"
fi
if [[ -z ${ANDROID_HOME-} && -z ${ANDROID_SDK_ROOT-} ]]; then
  export ANDROID_HOME="$root/android-sdk"
  export ANDROID_SDK_ROOT="$ANDROID_HOME"
fi
"$here/preflight.sh" --require-sdk
if (( $# )); then
  exec "$@"
fi
