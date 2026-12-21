#!/usr/bin/env bash
# One disposable backend per Android integration run. Never use an existing database.
set -euo pipefail
umask 077
[[ ${GITHUB_ACTIONS:-} == true && ${RUNNER_ENVIRONMENT:-} == github-hosted ]]
[[ $GITHUB_REPOSITORY == man612/Kasana && $GITHUB_WORKFLOW == 'Lajur Motion Integration Preview' ]]
[[ $GITHUB_REF == refs/heads/lab/lajur-android-motion-integration-20261216 ]]
cd "$GITHUB_WORKSPACE"
[[ ! -e .env.test && ! -e node_modules && ${1:-} == "$RUNNER_TEMP"/lajur-api-* ]]
export LAJUR_EXCHANGE="$1"
phase=
start=$SECONDS
stage() {
    if [[ -n $phase ]]; then
        printf '%s %d\n' "$phase" "$((SECONDS-start))" >> "$LAJUR_EXCHANGE/timing"
    fi
    phase=$1
    start=$SECONDS
    echo "$phase" > "$LAJUR_EXCHANGE/stage"
}
pg= redis= fixture=
cleanup() {
    if [[ -n $fixture ]]; then rm -f -- "$fixture"; fi
    if [[ -n $redis ]]; then docker stop -t 3 "$redis" >/dev/null; fi
    if [[ -n $pg ]]; then docker stop -t 3 "$pg" >/dev/null; fi
}
trap cleanup EXIT
trap 'exit 1' TERM INT
# Verify the full checkout before opening an isolated database. Never print
# rendered Compose configuration or attach package-manager logs.
stage public-identity
node scripts/check-public-identity.mjs
stage documentation
node scripts/check-doc-links.mjs
stage scope
python3 -B apps/android/tools/roadmap/beta_scope.py
python3 -B -m unittest discover -s apps/android/tools/roadmap -p "test_beta_scope.py"
stage compose-boundaries
node scripts/check-compose-boundaries.mjs
stage dependencies
bash patches/runtime-dependencies/stage-ci.sh
npm ci --cache "$RUNNER_TEMP/lajur-npm-cache" --no-audit --no-fund
node scripts/check-provider-runtime.cjs
stage source-lint
npm run lint
stage source-types
npm -w budget-tracker-be run typecheck

# Check the frozen Vue fallback separately from Android admission. Report
# diagnostics even on successful Android runs. Fail on tooling faults and
# on anything beyond the two pre-existing locations recorded in STATUS.md.
stage legacy-web-types
web_log="$LAJUR_EXCHANGE/web-types.log"
if npm -w budget-tracker-fe run typecheck >"$web_log" 2>&1; then
    echo 0 > "$LAJUR_EXCHANGE/web-errors"
else
    node - "$web_log" <<'NODE'
const fs = require('node:fs');
const log = fs.readFileSync(process.argv[2], 'utf8');
const errors = log.split(/\r?\n/).filter(line => /error TS\d+/.test(line));
const locations = [
  /(?:^|\/)immediate-section-transition\.vue\(24,\d+\): error TS2304:/,
  /(?:^|\/)subscriptions-overview\.vue\(414,\d+\): error TS2532:/,
];
if (errors.length === 0 || errors.length > 6 ||
    errors.some(line => !locations.some(location => location.test(line))) ||
    /out of memory|heap limit|SIGKILL|uncaught exception/i.test(log)) {
  throw Error('Unexpected legacy web diagnostics');
}
fs.writeFileSync(process.env.LAJUR_EXCHANGE + '/web-errors', String(errors.length));
NODE
fi
stage postgres
export APPLICATION_DB_USERNAME=test APPLICATION_DB_DATABASE=android_lab APPLICATION_DB_DIALECT=postgres
export APPLICATION_DB_HOST=127.0.0.1 APPLICATION_REDIS_HOST=127.0.0.1
APPLICATION_DB_PASSWORD=$(openssl rand -hex 24)
export APPLICATION_DB_PASSWORD
pg=$(docker run -d --rm -p 127.0.0.1::5432 -e POSTGRES_USER=test \
    -e POSTGRES_PASSWORD="$APPLICATION_DB_PASSWORD" -e POSTGRES_DB=android_lab-template postgres:16)
APPLICATION_DB_PORT=$(docker port "$pg" 5432/tcp | cut -d: -f2)
[[ $APPLICATION_DB_PORT =~ ^[0-9]+$ ]]
export APPLICATION_DB_PORT
stage redis
# The backend's Redis client uses the default port. A collision must fail closed.
redis=$(docker run -d --rm -p 127.0.0.1:6379:6379 redis:7-alpine)
for n in {1..60}; do
    if docker exec "$pg" pg_isready -h 127.0.0.1 -U test -d android_lab-template &&
        docker exec "$redis" redis-cli ping | grep -q PONG; then break; fi
    sleep 1
done
docker exec "$pg" pg_isready -h 127.0.0.1 -U test -d android_lab-template
export NODE_ENV=test APPLICATION_HOST=127.0.0.1 APPLICATION_PORT=8081 APPLICATION_JWT_SECRET=test-jwt
export JEST_WORKERS_AMOUNT=1 SHOW_LOGS_IN_TESTS=false LOGO_DEV_SECRET_KEY=test ADMIN_USERS=test1
export POLYGON_API_KEY=test ALPHA_VANTAGE_API_KEY=test API_LAYER_API_KEYS=test,test FMP_API_KEY=test COINGECKO_API_KEY=test
stage migrations
node_modules/.bin/ts-node packages/backend/src/tests/run-template-migrations.ts
docker exec "$pg" createdb -U test -T android_lab-template android_lab-1
# Separate migrated clone and test-only credentials. Exercise the web contracts
# and the versioned commands before starting the interactive fixture.
stage reviewed-writes
docker exec "$pg" createdb -U test -T android_lab-template android_review-1
APPLICATION_DB_DATABASE=android_review JEST_WORKER_ID=1 node_modules/.bin/jest \
    -c packages/backend/jest.config.e2e.ts --runInBand --forceExit --json \
    --outputFile="$LAJUR_EXCHANGE/review.json" --runTestsByPath \
    packages/backend/src/services/user-settings/patch-settings.e2e.ts \
    packages/backend/src/services/transactions/reviewed-command.e2e.ts \
    packages/backend/src/services/transactions/trash/trash.e2e.ts \
    packages/backend/src/services/tags/transaction-tags.e2e.ts \
    packages/backend/src/services/budget-plans/merge-lines-on-category-delete.e2e.ts \
    packages/backend/src/services/payees/bulk-delete-payees.e2e.ts \
    packages/backend/src/services/payees/payee-stats.e2e.ts \
    packages/backend/src/services/tag-reminders/tag-reminders.e2e.ts \
    packages/backend/src/services/categories/categories.e2e.ts \
    packages/backend/src/services/transactions/payment-legs/payment-legs.e2e.ts \
    packages/backend/src/services/payees/payees.e2e.ts \
    packages/backend/src/services/sharing/shared-resource-visibility.service.e2e.ts \
    packages/backend/src/services/sharing/shared-account-writes.service.e2e.ts \
    packages/backend/src/services/payees/payee-default-location.e2e.ts \
    packages/backend/src/services/payees/payee-tags.e2e.ts \
    packages/backend/src/services/categories/category-tags.e2e.ts \
    packages/backend/src/services/accounts/balance-adjustment.e2e.ts
node - "$LAJUR_EXCHANGE" <<'NODE'
const fs = require('node:fs');
const dir = process.argv[2];
const suite = JSON.parse(fs.readFileSync(dir + '/review.json', 'utf8'));
const tests = suite.testResults.flatMap(test => test.assertionResults);
for (const test of suite.testResults) {
  if (!test.assertionResults.length) throw Error('Empty package suite');
}
const reviewed = suite.testResults.find(test => test.name.endsWith('/reviewed-command.e2e.ts'));
if (!suite.success || suite.testResults.length !== 17 || !reviewed || reviewed.assertionResults.length < 10 ||
    suite.numPassedTests !== suite.numTotalTests || tests.length !== suite.numTotalTests ||
    tests.some(test => test.status !== 'passed' || test.invocations > 1)) throw Error('Incomplete review tests');
fs.writeFileSync(dir + '/review-passed', String(tests.length), { mode: 0o600 });
NODE
stage jest
fixture=$(mktemp packages/backend/src/tests/native-XXXXXXXX.e2e.ts)
cp apps/android/tools/isolated-api.e2e.ts "$fixture"
LAJUR_ISOLATED_FREE_BETA=1 node_modules/.bin/jest -c packages/backend/jest.config.e2e.ts --runInBand --forceExit --runTestsByPath "$fixture"
# Exercise the repository's actual signup trigger in a separate disposable
# clone. Neither the first financial book nor the auth book is a test target.
stage signup-capacity
docker exec "$pg" createdb -U test -T android_lab-template android_capacity-1
APPLICATION_DB_DATABASE=android_capacity JEST_WORKER_ID=1 node_modules/.bin/jest \
    -c packages/backend/jest.config.e2e.ts --runInBand --forceExit --json \
    --outputFile="$LAJUR_EXCHANGE/capacity.json" --runTestsByPath \
    packages/backend/src/services/user/signup-capacity.e2e.ts
node - "$LAJUR_EXCHANGE" <<'NODE'
const fs = require('node:fs');
const dir = process.argv[2];
const suite = JSON.parse(fs.readFileSync(dir + '/capacity.json', 'utf8'));
const cases = suite.testResults.flatMap(test => test.assertionResults);
if (!suite.success || suite.numTotalTests < 8 || suite.numPassedTests !== suite.numTotalTests ||
    cases.length !== suite.numTotalTests || cases.some(test => test.status !== 'passed' || test.invocations > 1))
  throw Error('Signup capacity evidence incomplete');
fs.writeFileSync(dir + '/capacity-passed', String(cases.length), { mode: 0o600 });
NODE
stage auth-bootstrap
docker exec "$pg" createdb -U test -T android_lab-template android_lab-2
export JEST_WORKER_ID=2 AUTH_ORIGIN=https://localhost:8100 LAJUR_ISOLATED_FREE_BETA=1
BETTER_AUTH_SECRET=$(openssl rand -hex 32)
export BETTER_AUTH_SECRET
(
    cd packages/backend
    ../../node_modules/.bin/ts-node --project tsconfig.json -T -r tsconfig-paths/register ../../apps/android/tools/isolated-auth.ts
)
stage complete
