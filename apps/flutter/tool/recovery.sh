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
LAJUR_TEST_MAIL="$(mktemp -d "$PWD/.expo-lajur/recovery.XXXXXX")"
export LAJUR_TEST_MAIL LAJUR_TEST_ORIGIN=https://127.0.0.1:8092
cleanup() {
  if [[ -n "${pid:-}" ]]; then
    kill "$pid" 2>/dev/null || true
    wait "$pid" 2>/dev/null || true
  fi
  rm -rf -- "$LAJUR_TEST_MAIL"
}
trap cleanup EXIT
openssl req -x509 -newkey rsa:2048 -noenc -days 1 -subj /CN=127.0.0.1 \
  -addext subjectAltName=IP:127.0.0.1 \
  -keyout "$LAJUR_TEST_MAIL/key.pem" -out "$LAJUR_TEST_MAIL/cert.pem" >/dev/null 2>&1
if [[ -n "${LAJUR_TEST_BROWSER:-}" ]]; then
  LAJUR_TEST_CERT_PIN="$(openssl x509 -in "$LAJUR_TEST_MAIL/cert.pem" -pubkey -noout |
    openssl pkey -pubin -outform der | openssl dgst -sha256 -binary | openssl base64 -A)"
  export LAJUR_TEST_CERT_PIN
fi
(
  cd packages/backend
  export LAJUR_DEV_BIND=127.0.0.1 TS_NODE_TRANSPILE_ONLY=true APPLICATION_DB_DIALECT=postgres APPLICATION_PORT=8093
  export AUTH_ORIGIN="$LAJUR_TEST_ORIGIN" BETTER_AUTH_URL="$LAJUR_TEST_ORIGIN"
  export RESEND_API_KEY=''
  exec node -r ts-node/register -r tsconfig-paths/register - <<'JS'
const fs = require('node:fs');
const http = require('node:http');
const https = require('node:https');
const { LAJUR_TEST_MAIL: inbox, LAJUR_TEST_ORIGIN: origin } = process.env;
const email = require('@services/email');
if (email.resend || email.isEmailEnabled) throw Error('External mail must be off');
email.isEmailEnabled = true;
require('@services/email/send-email').sendEmail = async ({ to, html }) => {
  if (!/^reset-[0-9a-f-]+@example\.invalid$/.test(to)) return null;
  const link = Array.from(html.matchAll(/href="([^"]+)"/g), (match) => match[1])
    .find((url) => url.startsWith(`${origin}/api/v1/auth/`));
  const kind = link && new URL(link).pathname.split('/')[4];
  if (kind === 'reset-password' || kind === 'verify-email') fs.writeFileSync(`${inbox}/${to}-${kind}`, link);
  return null;
};
require('./src/app');
https.createServer({
  key: fs.readFileSync(`${inbox}/key.pem`), cert: fs.readFileSync(`${inbox}/cert.pem`),
}, (request, response) => {
  const upstream = http.request({
    hostname: '127.0.0.1', port: 8093, path: request.url,
    method: request.method, headers: request.headers,
  }, (result) => {
    response.writeHead(result.statusCode, result.headers);
    result.pipe(response);
  });
  upstream.on('error', () => { response.writeHead(502); response.end(); });
  request.pipe(upstream);
}).listen(8092, '127.0.0.1');
JS
) >"$LAJUR_TEST_MAIL/api.log" 2>&1 &
pid=$!
for attempt in {1..60}; do
  kill -0 "$pid" || { echo 'API uji pemulihan gagal dimulai'; exit 1; }
  if curl -fs --max-time 2 --cacert "$LAJUR_TEST_MAIL/cert.pem" "$LAJUR_TEST_ORIGIN/api/v1/auth/features" | grep -q '"emailEnabled":true'; then
    kill -0 "$pid"
    cd apps/flutter
    flutter --no-version-check test --no-pub -r expanded tool/recovery_test.dart
    exit
  fi
  sleep 1
done
exit 1
