#!/usr/bin/env bash
# Package an already-built image; never build or deploy here.
set -euo pipefail
kind="${1:-}"
source_sha="${2:-}"
case "$kind" in
  frontend) built_image=local/budget-tracker-fe:latest ;;
  backend) built_image=local/budget-tracker-be:latest ;;
  *) echo "Expected frontend or backend" >&2; exit 2 ;;
esac
[[ "$source_sha" =~ ^[0-9a-f]{40}$ ]]
test "$(git rev-parse HEAD)" = "$source_sha"
: "${RUNNER_TEMP:?runner temporary directory required}"
: "${GITHUB_RUN_ID:?workflow run required}"
: "${GITHUB_RUN_ATTEMPT:?workflow attempt required}"
[[ "$GITHUB_RUN_ID" =~ ^[0-9]+$ && "$GITHUB_RUN_ATTEMPT" =~ ^[0-9]+$ ]]
preview_image="lajur-instabox-$kind:preview-${source_sha:0:12}"
docker tag "$built_image" "$preview_image"
image_id=$(docker image inspect "$preview_image" --format '{{.Id}}')
[[ "$image_id" =~ ^sha256:[0-9a-f]{64}$ ]]
cd "$RUNNER_TEMP"
archive="lajur-instabox-$kind.tar.gz"
docker save "$preview_image" | gzip -1 > "$archive"
test -s "$archive"
sha256sum "$archive" > "$archive.sha256"
printf 'SOURCE_SHA=%s\nCHECKOUT_SHA=%s\nIMAGE=%s\nIMAGE_ID=%s\nCI_RUN_ID=%s\nCI_RUN_ATTEMPT=%s\n' \
  "$source_sha" "$source_sha" "$preview_image" "$image_id" "$GITHUB_RUN_ID" "$GITHUB_RUN_ATTEMPT" \
  > "lajur-instabox-$kind-info.txt"
sha256sum -c "$archive.sha256"
