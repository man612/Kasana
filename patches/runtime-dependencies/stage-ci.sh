#!/usr/bin/env bash
# Host-side preflight. The two rebuild recipes verify all six public input
# SRIs before transforming them; stage.py then verifies the lock's output SRIs.
set -euo pipefail
repo="$(cd -- "$(dirname -- "$0")/../.." && pwd -P)"
case "$#" in
  0)
    umask 077
    inputs="$(mktemp -d "${RUNNER_TEMP:-${TMPDIR:-/tmp}}/lajur-public-npm.XXXXXXXX")"
    trap 'rm -rf -- "$inputs"' EXIT
    download() {
      curl -q --fail --silent --show-error --proto '=https' --no-location \
        --connect-timeout 15 --max-time 60 --max-filesize 8388608 \
        --output "$inputs/$2" "https://registry.npmjs.org/$1"
    }
    download 'jest-config/-/jest-config-30.5.0.tgz' 'jest-config-30.5.0.tgz'
    download '@jest/reporters/-/reporters-30.5.0.tgz' 'reporters-30.5.0.tgz'
    download 'jest-runtime/-/jest-runtime-30.5.0.tgz' 'jest-runtime-30.5.0.tgz'
    download 'test-exclude/-/test-exclude-7.0.2.tgz' 'test-exclude-7.0.2.tgz'
    download 'exceljs/-/exceljs-4.4.0.tgz' 'exceljs.tgz'
    download 'sequelize-typescript/-/sequelize-typescript-2.1.6.tgz' 'sequelize-typescript.tgz'
    ;;
  1) inputs="$1" ;; # explicit local copies, never fall back to the network
  *) echo 'Usage: stage-ci.sh [PUBLIC_ARCHIVE_DIR]' >&2; exit 2 ;;
esac
python3 -B "$repo/patches/runtime-dependencies/stage.py" "$inputs" --root "$repo"
