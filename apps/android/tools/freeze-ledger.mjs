// Replay the web generator, never rewrite the live source or copy the whole mock session.
import { createHash } from 'node:crypto';
import { mkdirSync, mkdtempSync, readFileSync, writeFileSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { dirname, join, resolve } from 'node:path';
import { fileURLToPath, pathToFileURL } from 'node:url';
import assert from 'node:assert/strict';

process.env.TZ = 'Asia/Jakarta';
const asOf = '2026-12-15T11:00:00.000Z';
const root = fileURLToPath(new URL('../../../', import.meta.url));
const out = resolve(process.argv[2] || 'app/build/generated/fixtures/lab');
const scratch = mkdtempSync(join(tmpdir(), 'lajur-fixture-'));
const producer = 'scripts/lab/worthful/native-fixtures.mjs';
const sha = (s) => createHash('sha256').update(s).digest('hex');
const sources = {
  [producer]: '0ecccad12aecf6297e699f86bba9e53a28fe4719fd382f0b841efae585ddd79e',
  'scripts/lab/worthful/native-planning-fixtures.mjs': '96cb27730940db97d746029f315e653754bc80cc24271f679bf8287222dc7fd1',
  'packages/shared/src/goals/goal-math.ts': '5538fc31ca948244239ee7009410c1f281970b88c3456df6e7cc9312a892cb04',
};
for (const [file, digest] of Object.entries(sources)) {
  let text = readFileSync(join(root, file), 'utf8').replaceAll('\r\n', '\n');
  assert.equal(sha(text), digest, 'Web fixture source changed; review before refreshing');
  if (file === producer) {
    const anchor = 'const now=new Date();';
    assert.equal(text.split(anchor).length, 2);
    text = text.replace(anchor, 'const now=new Date(' + JSON.stringify(asOf) + ');');
  }
  mkdirSync(dirname(join(scratch, file)), { recursive: true });
  writeFileSync(join(scratch, file), text);
}
await import(pathToFileURL(join(scratch, producer)));
const data = JSON.parse(readFileSync(join(scratch, dirname(producer), 'native-fixture.json'), 'utf8'));
assert.equal(data.synthetic, true);
assert.equal(data.transactions.length, 572);
assert.equal(data.accounts.length, 6);
const select = (rows, keys) => rows.map((row) => Object.fromEntries(keys.map((k) => [k, row[k]])));
const fields = ['id', 'amount', 'note', 'time', 'transactionType', 'paymentType', 'accountId', 'categoryId', 'transferId'];
for (const row of [...data.transactions, ...data.planned]) {
  assert.equal(row.currencyCode, 'IDR');
  assert.equal(row.refAmount, row.amount);
  assert.ok(Number.isSafeInteger(row.amount) && row.amount > 0);
}
const ledger = {
  asOf,
  accounts: select(data.accounts, ['id', 'name', 'logoColor', 'logoInitials', 'initialBalance', 'currentBalance']),
  categories: select(data.categories, ['id', 'name', 'color', 'icon']),
  transactions: select(data.transactions, fields),
  planned: select(data.planned, fields),
  subscriptions: select(data.subscriptions, ['id', 'name', 'expectedAmount', 'dueDate']),
};
const text = JSON.stringify(ledger);
assert.equal(sha(text), 'a395191ea0e5834bce023ebae8f8e861043bdac5eacc508836fbab9f6b32d0f9');
console.log('Lajur. Lab projection SHA-256:', sha(text));
mkdirSync(out, { recursive: true });
writeFileSync(join(out, 'ledger.json'), text);
