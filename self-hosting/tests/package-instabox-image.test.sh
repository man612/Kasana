#!/usr/bin/env bash
# Test the packaging contract without a Docker daemon or real images.
set -euo pipefail
root=$(git rev-parse --show-toplevel)
cd "$root"
sha=$(git rev-parse HEAD)
script="$root/self-hosting/tests/package-instabox-image.sh"
tmp=$(mktemp -d)
trap 'rm -r -- "$tmp"' EXIT
mkdir "$tmp/bin" "$tmp/archives"
export RUNNER_TEMP="$tmp/archives" GITHUB_RUN_ID=123 GITHUB_RUN_ATTEMPT=2
export MOCK_DOCKER_LOG="$tmp/docker.log"
export PATH="$tmp/bin:$PATH"
cat > "$tmp/bin/docker" <<'MOCK'
#!/usr/bin/env bash
set -euo pipefail
printf '%s\n' "$*" >> "$MOCK_DOCKER_LOG"
case "$1" in
  tag) ;;
  image) printf 'sha256:%064d\n' 1 ;;
  save) printf 'synthetic image bytes';;
  *) exit 1;;
esac
MOCK
chmod +x "$tmp/bin/docker"
for kind in frontend backend; do
  bash "$script" "$kind" "$sha"
  case "$kind" in frontend) source=local/budget-tracker-fe:latest;; backend) source=local/budget-tracker-be:latest;; esac
  tag="lajur-instabox-$kind:preview-${sha:0:12}"
  grep -Fx "tag $source $tag" "$MOCK_DOCKER_LOG"
  grep -Fx "save $tag" "$MOCK_DOCKER_LOG"
  info="$RUNNER_TEMP/lajur-instabox-$kind-info.txt"
  grep -Fx "SOURCE_SHA=$sha" "$info"
  grep -Fx "CHECKOUT_SHA=$sha" "$info"
  grep -Fx "IMAGE=$tag" "$info"
  grep -Fx "IMAGE_ID=sha256:$(printf '%064d' 1)" "$info"
  grep -Fx 'CI_RUN_ID=123' "$info"
  grep -Fx 'CI_RUN_ATTEMPT=2' "$info"
  (cd "$RUNNER_TEMP"; sha256sum -c "lajur-instabox-$kind.tar.gz.sha256")
  test "$(gzip -dc "$RUNNER_TEMP/lajur-instabox-$kind.tar.gz")" = 'synthetic image bytes'
done
before=$(wc -l < "$MOCK_DOCKER_LOG")
if bash "$script" frontend "$(printf '%040d' 0)"; then echo "Wrong commit accepted" >&2; exit 1; fi
if bash "$script" unexpected "$sha"; then echo "Wrong component accepted" >&2; exit 1; fi
test "$(wc -l < "$MOCK_DOCKER_LOG")" = "$before"
echo 'PASS: both image identities, archive checksums, run metadata and rejected invalid inputs'
