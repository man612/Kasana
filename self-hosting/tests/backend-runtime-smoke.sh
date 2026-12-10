#!/usr/bin/env bash
# CI-only production image verification; no real database or provider secrets.
set -Eeuo pipefail
image="$1"
suffix="lajur-runtime-ci-$RANDOM-$$"
network="$suffix-net"
db="$suffix-db"
password="lajur_ci_disposable_only"
cleanup() {
  docker rm -f "$db" >/dev/null 2>&1 || true
  docker network rm "$network" >/dev/null 2>&1 || true
}
trap cleanup EXIT

docker run --rm --network none --entrypoint sh "$image" -ec '
  test -x /app/node_modules/.bin/sequelize-cli
  for inputs in /app/patches/dev-jest-packages /app/packages/backend/vendor-public; do
    if [ -d "$inputs" ] && [ -n "$(find "$inputs" -type f -print)" ]; then
      echo "Unexpected staged npm input in runtime image." >&2
      exit 1
    fi
  done
  for tool in jest oxlint oxfmt; do
    test ! -e "/app/node_modules/$tool"
  done
  for tool in gcc g++ make python3; do
    if command -v "$tool" >/dev/null 2>&1; then
      echo "Unexpected build tool in runtime: $tool" >&2
      exit 1
    fi
  done
  # The lockfile alone cannot detect stale or extraneous installed packages.
  retired_sdk_paths=$(find /app/node_modules /app/packages/backend -path "*/node_modules/walutomat-sdk" -print)
  if [ -n "$retired_sdk_paths" ]; then
    echo "Unexpected retired Walutomat SDK in runtime image." >&2
    exit 1
  fi
  echo "PASS: retired Walutomat SDK absent from runtime package paths."
  node /app/scripts/check-provider-runtime.cjs
'
docker image inspect "$image" --format 'Production image bytes: {{.Size}}'

docker network create --internal "$network" >/dev/null
docker run -d --rm --name "$db" --network "$network" --network-alias db \
  -e POSTGRES_USER=lajur_ci -e POSTGRES_DB=lajur_ci \
  -e "POSTGRES_PASSWORD=$password" postgres:16 >/dev/null
ready=false
for _ in $(seq 1 60); do
  if docker exec "$db" sh -c 'test "$(cat /proc/1/comm)" = postgres' >/dev/null 2>&1 &&
    docker exec "$db" psql -U lajur_ci -d lajur_ci -tAc 'SELECT 1' >/dev/null 2>&1; then
    ready=true
    break
  fi
  sleep 1
done
test "$ready" = true

migrate() {
  docker run --rm --network "$network" \
    -e NODE_ENV=production \
    -e APPLICATION_DB_HOST=db -e APPLICATION_DB_PORT=5432 \
    -e APPLICATION_DB_USERNAME=lajur_ci -e APPLICATION_DB_DATABASE=lajur_ci \
    -e "APPLICATION_DB_PASSWORD=$password" \
    --entrypoint sh "$image" -ec 'npm run migrate'
}
migration_count() {
  docker exec "$db" psql -X -U lajur_ci -d lajur_ci -tAc 'SELECT COUNT(*) FROM "SequelizeMeta"'
}
migrate
before=$(migration_count)
test "$before" -gt 0
migrate
after=$(migration_count)
test "$before" = "$after"
docker exec "$db" psql -X -U lajur_ci -d lajur_ci -v ON_ERROR_STOP=1 \
  -tAc 'SELECT COUNT(*) FROM "Accounts"; SELECT COUNT(*) FROM "Transactions";'
echo "PASS: production-only image, $after migrations, repeated migration is stable."
