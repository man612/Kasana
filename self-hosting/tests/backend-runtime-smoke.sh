#!/usr/bin/env bash
# CI-only production image verification; no real database or provider secrets.
set -Eeuo pipefail
image="$1"
startup="${2:-}"
[[ -z "$startup" || "$startup" == --startup ]]
phase=runtime-inventory
trap 'printf "runtime_phase_failed=%s\n" "$phase" >&2' ERR
suffix="lajur-runtime-ci-$RANDOM-$$"
network="$suffix-net"
db="$suffix-db"
redis="$suffix-redis"
backend="$suffix-backend"
password="lajur_ci_disposable_only"
cleanup() {
  docker rm -f -v "$backend" "$redis" "$db" >/dev/null 2>&1 || true
  docker network rm "$network" >/dev/null 2>&1 || true
}
trap cleanup EXIT

docker run --rm --network none --entrypoint sh "$image" -ec '
  test -x /app/node_modules/.bin/sequelize-cli
  test "$(id -u)" = 1001
  test ! -e /usr/local/lib/node_modules/npm
  test ! -e /usr/local/bin/npm && test ! -L /usr/local/bin/npm
  test ! -e /usr/local/bin/npx && test ! -L /usr/local/bin/npx
  if command -v npm || command -v npx; then exit 1; fi
  test -w /app/packages/backend/data/attachments
  node -e '\''const {createCanvas}=require("@napi-rs/canvas");const c=createCanvas(2,2);const x=c.getContext("2d");x.fillStyle="#ff0000";x.fillRect(0,0,2,2);if(x.getImageData(0,0,1,1).data[0]!==255||c.toBuffer("image/png").length<8)process.exit(1)'\''
  echo "PASS: non-root native canvas render, npm/npx absent."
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

phase=postgres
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
    --entrypoint sh "$image" -ec 'cd /app/packages/backend && NODE_ENV=production node /app/node_modules/sequelize-cli/lib/sequelize db:migrate'
}
migration_count() {
  docker exec "$db" psql -X -U lajur_ci -d lajur_ci -tAc 'SELECT COUNT(*) FROM "SequelizeMeta"'
}
phase=fresh-migration
migrate
before=$(migration_count)
test "$before" -gt 0
if [[ "$startup" == --startup ]]; then test "$before" = 175; fi
phase=repeat-migration
migrate
after=$(migration_count)
test "$before" = "$after"
docker exec "$db" psql -X -U lajur_ci -d lajur_ci -v ON_ERROR_STOP=1 \
  -tAc 'SELECT COUNT(*) FROM "Accounts"; SELECT COUNT(*) FROM "Transactions";'
echo "PASS: production-only image, $after migrations, repeated migration is stable."

if [[ "$startup" == --startup ]]; then
  phase=redis
  docker run -d --name "$redis" --network "$network" --network-alias redis redis:7 >/dev/null
  ready=false
  for _ in $(seq 1 60); do
    if docker exec "$redis" redis-cli ping 2>/dev/null | grep -qx PONG; then
      ready=true
      break
    fi
    sleep 1
  done
  test "$ready" = true
  phase=backend-startup
  docker run -d --name "$backend" --network "$network" \
    -e NODE_ENV=production -e APPLICATION_HOST=0.0.0.0 -e APPLICATION_PORT=8081 \
    -e APPLICATION_DB_HOST=db -e APPLICATION_DB_PORT=5432 \
    -e APPLICATION_DB_USERNAME=lajur_ci -e APPLICATION_DB_DATABASE=lajur_ci \
    -e APPLICATION_DB_DIALECT=postgres -e "APPLICATION_DB_PASSWORD=$password" \
    -e APPLICATION_REDIS_HOST=redis \
    -e APPLICATION_JWT_SECRET=synthetic-ci-jwt-secret-not-for-production \
    -e APP_SESSION_ID_SECRET=synthetic-ci-session-secret-not-for-production \
    -e BETTER_AUTH_SECRET=synthetic-ci-better-auth-secret-not-for-production \
    -e BETTER_AUTH_URL=http://localhost:8081 -e AUTH_ORIGIN=http://localhost:8081 \
    -e IS_SELF_HOST=true -e SYSTEM_DEMO_DISABLED=true -e OFFLINE_MODE=true \
    -e ATTACHMENTS_DIR=/app/packages/backend/data/attachments \
    "$image" >/dev/null
  test "$(docker inspect --format '{{.Image}}' "$backend")" = "$(docker image inspect --format '{{.Id}}' "$image")"
  healthy=false
  for _ in $(seq 1 180); do
    test "$(docker inspect --format '{{.State.Running}}' "$backend")" = true
    if docker exec "$backend" node -e 'fetch("http://127.0.0.1:8081/health",{signal:AbortSignal.timeout(2000)}).then(async r=>{const b=await r.json();if(r.status!==200||b.status!=="ok"||Object.keys(b).length!==1)process.exit(1)}).catch(()=>process.exit(1))' >/dev/null 2>&1; then
      healthy=true
      break
    fi
    sleep 1
  done
  test "$healthy" = true
  docker exec "$backend" sh -ec 'test "$(id -u)" = 1001; test "$NODE_ENV" = production; test "$(pwd)" = /app/packages/backend'
  test "$(migration_count)" = 175
  phase=backend-stop
  docker stop --time 15 "$backend" >/dev/null
  test "$(docker inspect --format '{{.State.ExitCode}}' "$backend")" = 0
  echo 'PASS: real entrypoint, health, non-root, stable 175 migrations and graceful stop.'
fi
