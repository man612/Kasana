#!/usr/bin/env bash
# Synthetic, single-worker domain tests. Keep the existing development DB intact.
set -euo pipefail
cd "$(dirname "$0")/.."
[[ $(docker inspect --format '{{index .Config.Labels "id.lajur.synthetic"}}' lajur-expo-dev-pg) == expo ]]
[[ $(docker inspect --format '{{index .Config.Labels "id.lajur.synthetic"}}' lajur-expo-dev-redis) == expo ]]
set -a
source .expo-lajur/env
set +a
[[ "$APPLICATION_DB_HOST" == 127.0.0.1 && "$APPLICATION_DB_PORT" == 55439 && "$APPLICATION_REDIS_HOST" == 127.0.0.1 ]]
export FMP_API_KEY=test POLYGON_API_KEY=test ALPHA_VANTAGE_API_KEY=test COINGECKO_API_KEY=test
export APPLICATION_DB_DIALECT=postgres JEST_WORKERS_AMOUNT=1 NODE_ENV=test TS_NODE_TRANSPILE_ONLY=true TZ=UTC
APPLICATION_DB_DATABASE="lajur_expo_test_$(openssl rand -hex 6)"
export APPLICATION_DB_DATABASE
docker exec lajur-expo-dev-pg createdb -U lajur "$APPLICATION_DB_DATABASE-template"
cd packages/backend
npx --no-install ts-node src/tests/run-template-migrations.ts
docker exec lajur-expo-dev-pg createdb -U lajur -T "$APPLICATION_DB_DATABASE-template" "$APPLICATION_DB_DATABASE-1"
suites=(
  reviewed-command refund-recommendations signup-flow auth.controller.e2e list-auth-sessions.e2e
  transfer-pair-mutation payees.e2e get-spendings-by-categories.e2e period-view-numbers.e2e
  subscription-mark-paid.e2e subscription-period-actions.e2e get-combined-balance-history.e2e
  get-net-worth-history.e2e get-cash-flow.e2e get-cumulative-data.e2e get-pivot.e2e patch-settings.e2e
)
pattern=$(IFS='|'; printf '%s' "${suites[*]}")
npx --no-install jest -c jest.config.e2e.ts --runInBand "$pattern"
