#!/usr/bin/env bash
# Read-only measurement on a GitHub-hosted runner. Cleanup remains a separate,
# pinned workflow action and runs only when either relevant filesystem is low.
set -euo pipefail

minimum_kib=$((40 * 1024 * 1024))
cleanup=true
available_kib() {
  df -Pk -- "$1" | awk 'NR == 2 { print $4 }'
}

if docker_root="$(docker info --format '{{.DockerRootDir}}')" &&
   workspace_free="$(available_kib "${GITHUB_WORKSPACE:-.}")" &&
   docker_free="$(available_kib "$docker_root")" &&
   [[ "$workspace_free" =~ ^[0-9]+$ && "$docker_free" =~ ^[0-9]+$ ]]; then
  printf 'Workspace free KiB: %s; Docker free KiB: %s; threshold KiB: %s\n' \
    "$workspace_free" "$docker_free" "$minimum_kib"
  if (( workspace_free >= minimum_kib && docker_free >= minimum_kib )); then
    cleanup=false
  fi
else
  echo 'Unable to measure build disk reliably; retaining existing cleanup.'
fi

echo "cleanup=$cleanup" >> "${GITHUB_OUTPUT:?GITHUB_OUTPUT is required}"
