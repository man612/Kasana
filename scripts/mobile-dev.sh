#!/usr/bin/env bash
# Lajur. Synthetic Expo services only. Never consume an existing installation's env.
set -euo pipefail
cd "$(dirname "$0")/.."
state=.expo-lajur
umask 077
mkdir -p "$state"
if [[ ! -e "$state/env" ]]; then
  cat >"$state/env" <<ENV
NODE_ENV=development
APPLICATION_HOST=127.0.0.1
APPLICATION_PORT=8090
APPLICATION_DB_HOST=127.0.0.1
APPLICATION_DB_PORT=55439
APPLICATION_DB_USERNAME=lajur
APPLICATION_DB_DATABASE=lajur_expo_dev
APPLICATION_DB_PASSWORD=$(openssl rand -hex 32)
APPLICATION_REDIS_HOST=127.0.0.1
BETTER_AUTH_SECRET=$(openssl rand -hex 48)
APP_SESSION_ID_SECRET=$(openssl rand -hex 32)
APPLICATION_JWT_SECRET=$(openssl rand -hex 32)
BETTER_AUTH_URL=http://127.0.0.1:8090
AUTH_ORIGIN=http://127.0.0.1:8091
AUTH_RP_ID=localhost
AUTH_RP_NAME=Lajur.
ALLOWED_ORIGINS=http://127.0.0.1:8091
TZ=Asia/Jakarta
ENV
fi
set -a
export APPLICATION_DB_DIALECT=postgres LAJUR_DEV_BIND=127.0.0.1
source "$state/env"
[[ "$APPLICATION_DB_HOST" == 127.0.0.1 && "$APPLICATION_DB_PORT" == 55439 && "$APPLICATION_DB_DATABASE" == lajur_expo_dev && "$APPLICATION_REDIS_HOST" == 127.0.0.1 ]] || exit 1
set +a
start_service() {
  local name="lajur-expo-dev-$1"
  shift
  if docker inspect "$name" >/dev/null 2>&1; then
    [[ $(docker inspect --format '{{index .Config.Labels "id.lajur.synthetic"}}' "$name") == expo ]] || exit 1
    docker start "$name"
  else
    docker run -d --label id.lajur.synthetic=expo --name "$name" "$@"
  fi
}
export POSTGRES_PASSWORD="$APPLICATION_DB_PASSWORD"
start_service pg -e POSTGRES_PASSWORD -e POSTGRES_USER=lajur -e POSTGRES_DB=lajur_expo_dev -p 127.0.0.1:55439:5432 postgres:16
start_service redis -p 127.0.0.1:6379:6379 redis:7
for attempt in {1..30}; do
  if docker exec lajur-expo-dev-pg pg_isready -U lajur -d lajur_expo_dev -h 127.0.0.1 >/dev/null; then break; fi
  sleep 1
done
cd packages/backend
export TS_NODE_TRANSPILE_ONLY=true
npx --no-install sequelize-cli db:migrate
exec node -r ts-node/register -r tsconfig-paths/register src/app.ts
