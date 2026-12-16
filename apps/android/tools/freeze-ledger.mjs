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
    // Read the same frozen planning inputs the Vue fixture uses. Instrument only
    // the verified scratch copy; neither the web generator nor its data changes.
    const planningAnchor = 'budgetPlan:planning.plan},null,2)';
    assert.equal(text.split(planningAnchor).length, 2);
    text = text.replace(planningAnchor,
      'budgetPlan:planning.plan,budgetView:planning.budgetView(planning.periods.find(p=>p.isCurrent))},null,2)');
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
  assert.equal(row.splits.length, 0, "Review expanded split projection if seed data changes");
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
console.log('Lajur. Lab core projection SHA-256:', sha(text));
// Preserve the exact core projection above, then extend with fixture-backed
// metadata. Store only mapped fields and checked IDs, never a mock session.
const details = {
  schema: 5,
  defaultCategoryId: data.user.defaultCategoryId,
  subscriptionMetadata: select(data.subscriptions, ['id','name','dueDate','expectedAmount','type','frequency','transactionType',
    'isActive','startDate','endDate','anchorDay','accountId','categoryId','payeeId','tagIds','notes','logoColor','maxOccurrences',
    'paidPeriodsCount','linkedTransactionsCount']),
  categoryMetadata: select(data.categories, ['id', 'parentId', 'type', 'defaultTagIds', 'applyDefaultTagsOnAiCategorization']),
  accounts: select(data.accounts, ['id', 'accountCategory', 'creditLimit']),
  payees: select(data.payees, ['id', 'name', 'logoColor', 'logoInitials', 'defaultCategoryId', 'defaultTagIds']),
  tags: select(data.tags, ['id', 'name', 'color']),
  records: [...data.transactions, ...data.planned].map(row => ({
    id: row.id, payeeId: row.payeeId, tagIds: row.tags.map(tag => tag.id),
    externalReference: row.externalReference, externalUrl: row.externalUrl
  })),
  groups: data.groups.map(row => ({id: row.id, name: row.name, note: row.note,
    transactionIds: row.transactions.map(tx => tx.id)})),
  budget: {id: data.budgetPlan.id, name: data.budgetPlan.name, start: data.budgetView.period.startDate,
    end: data.budgetView.period.endDate,
    groups: select(data.budgetView.groups, ['id','name','sortOrder']),
    lines: select(data.budgetView.lines, ['lineId', 'name', 'categoryIds', 'assigned','groupId'])},
  goals: data.goals.map(row => ({id: row.id, name: row.name, target: row.targetAmount,
    due: row.targetDate, color: row.logoColor, current: row.insights.currentValue,
    plannedMonthly: row.plannedMonthly, status: row.status, holdDays: row.reachedHoldDays,
    // The fixture uses percent-only account allocation. Keep it explicit.
    shares: row.accounts.map(a => ({accountId: a.accountId, percent: a.sharePercent}))})),
  trackers: data.trackers.map(row=>({
    ...select([row], ['id', 'name', 'startDate', 'endDate', 'limitAmount', 'categoryIds', 'logoColor', 'limitKind', 'status', 'rulesEnabled', 'rulesCleanup'])[0],
    tagIds: row.tags.map(tag=>tag.id),
    // Exact source fixture's linked row definition. Seed has no split rows.
    ruleLinks: data.transactions.filter(tx=>!tx.transferId && tx.time.slice(0,10)>=row.startDate &&
      tx.time.slice(0,10)<=row.endDate && row.categoryIds.includes(tx.categoryId)).map(tx=>tx.id)
  })),
};
assert.equal(details.records.length, 575);
assert.equal(details.payees.length, 14);
assert.equal(details.tags.length, 5);
assert.equal(details.groups.length, 2);
assert.equal(details.budget.lines.length, 8);
assert.equal(details.budget.groups.length, 2);
assert.ok(details.budget.lines.every(line=>details.budget.groups.some(group=>group.id===line.groupId)));
assert.equal(details.goals.length, 3);
assert.equal(details.trackers.length, 3);
for (const row of details.goals) {
  assert.ok(Number.isSafeInteger(row.target) && Number.isSafeInteger(row.current));
  for (const share of row.shares) assert.ok(Number.isSafeInteger(share.percent));
}
const extended = JSON.stringify({...ledger, details});
assert.equal(sha(extended), 'b15798ccfbb2e1e9d7bc07118ff076c4eaba57bcd6bcd52f216cfdb20f029d16');
console.log('Lajur. Lab expanded SHA-256:', sha(extended));
mkdirSync(out, { recursive: true });
writeFileSync(join(out, 'ledger.json'), extended);
