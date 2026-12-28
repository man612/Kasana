#!/bin/bash
set -eo pipefail
test -f apps/android/AGENTS.md
test "$#" -gt 0 || { echo "Jalankan dari root repo dan berikan nama tes."; exit 1; }
export LAJUR_AUDIT_DIR="$(mktemp -d "${TMPDIR:-/tmp}/lajur-audit.XXXXXXXX")"
echo "$LAJUR_AUDIT_DIR"
mkdir -p "$LAJUR_AUDIT_DIR"
args=()
for t in "$@";do args+=(--tests "id.lajur.lab.$t"); done
cloud="$PWD/scripts/lab/native-preview"
cd apps/android
./gradlew --max-workers=2 --offline --console=plain --no-build-cache -I "$cloud/preview-only.gradle" -I "$cloud/cloud/isolated.gradle" :app:testLabDebugUnitTest "${args[@]}" >"$LAJUR_AUDIT_DIR/log" 2>&1
