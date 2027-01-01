#!/usr/bin/env bash
# Run after scripts/mobile-dev.sh has prepared the isolated synthetic services.
set -euo pipefail
cd "$(dirname "$0")/../../.."
umask 077
set -a
source .expo-lajur/env
set +a
[[ "$NODE_ENV" == development && "$APPLICATION_HOST" == 127.0.0.1 &&
   "$APPLICATION_DB_HOST" == 127.0.0.1 && "$APPLICATION_DB_PORT" == 55439 &&
   "$APPLICATION_DB_DATABASE" == lajur_expo_dev && "$APPLICATION_REDIS_HOST" == 127.0.0.1 ]]
LAJUR_TEST_MAIL="$(mktemp -d)"
export LAJUR_TEST_MAIL
cleanup() {
  if [[ -n "${pid:-}" ]]; then
    kill "$pid" 2>/dev/null || true
    wait "$pid" 2>/dev/null || true
  fi
  rm -rf -- "$LAJUR_TEST_MAIL"
}
trap cleanup EXIT
(
  cd packages/backend
  export LAJUR_DEV_BIND=127.0.0.1 TS_NODE_TRANSPILE_ONLY=true APPLICATION_DB_DIALECT=postgres APPLICATION_PORT=8092
  export AUTH_ORIGIN=https://synthetic.invalid BETTER_AUTH_URL=https://synthetic.invalid
  export RESEND_API_KEY=''
  exec node -r ts-node/register -r tsconfig-paths/register - <<'JS'
const fs = require('node:fs');
const email = require('@services/email');
if (email.resend || email.isEmailEnabled) throw Error('External mail must be off');
email.isEmailEnabled = true;
require('@services/email/send-email').sendEmail = async ({ to, html }) => {
  if (!/^reset-[0-9a-f-]+@example\.invalid$/.test(to)) return null;
  const link = html.match(/href="(https:\/\/synthetic\.invalid\/api\/v1\/auth\/(reset-password|verify-email)[^"]+)"/);
  if (link) fs.writeFileSync(process.env.LAJUR_TEST_MAIL + '/' + to + '-' + link[2], link[1]);
  return null;
};
require('./src/app');
JS
) >"$LAJUR_TEST_MAIL/api.log" 2>&1 &
pid=$!
for attempt in {1..60}; do
  kill -0 "$pid" || { echo 'API uji pemulihan gagal dimulai'; exit 1; }
  if curl -fs --max-time 2 http://127.0.0.1:8092/api/v1/auth/features | grep -q '"emailEnabled":true'; then
    kill -0 "$pid"
    cd apps/flutter
    flutter --no-version-check test --no-pub -r expanded tool/recovery_test.dart
    exit
  fi
  sleep 1
done
exit 1
