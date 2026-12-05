# Final repository cleanup — supported locales and development hygiene

Audit baseline: [5d08154](https://github.com/man612/Kasana/tree/5d08154d54355f1faa502b32c1c027ff19e0cbad).
The baseline main check-runs reported 24 successes. This candidate is not a
public release or a visual redesign.

## Locale inventory

Shared supported locale codes: en, uk, es, de, fr, sk, id, ru, pt-BR, it.
The frontend locale registry uses a Vite glob over every locale directory
but rejects unsupported locale codes when loading or selecting a locale.
The backend i18next config uses the same shared supported list for supported
languages and preload, with English fallback. The seven retained-but-not-supported
locale codes were ar, da, nl, pl, vi, zh-CN, zh-TW.

Remove 383 frontend JSON chunks (3587442 raw bytes)
and 7 backend locale files (445041 raw bytes)
from those seven codes only. All ten supported locales and the English fallback
remain unchanged. Git history retains the removed translations. A new
inventory check compares directory/file names with the actual shared constants
after the existing Node setup; generated backend .missing.json files are excluded.
Build and full regression CI must pass before merge. Vite documentation
describes lazy glob matches being split into chunks; compare actual build output
before claiming bundle or runtime savings. Do not interpret raw bytes as Git
history, image size or RAM savings.

## Other targeted cleanup

- Remove the optional inherited Wallaby editor configuration and its Knip ignore.
  Vitest/Jest, existing test files and CI are retained.
- Remove only the retired feedback-pulse CSS declaration and keyframes;
  extend the existing source/test grep guard to include the CSS class name.
  Any surviving reference requires review before merge.
- Remove exact duplicate ignore patterns and obsolete commented Gatsby/Astro
  guidance; keep effective ignore rules and negations.
- Replace stale backend setup notes with current root commands, isolated
  development/test guidance and explicit warnings for destructive operations.
- Correct historical status notes in maintenance priorities and index this audit.

## Deliberately retained

Identical translation chunks in supported languages, generated branding copies,
MCP catalog and public skill document (used by metadata generation and identity
checks), Git blame history, tests, migrations, financial services, provider #81,
licenses and historical audit reports. Large transaction and chart components
need responsibility-based refactoring after behavioral coverage is established,
not line-count reduction. No UI appearance, provider behavior, financial logic,
dependencies, runtime configuration or deployment changes are intended.

## Sources and remaining verification

- [Shared locale contract](../packages/shared/src/i18n/locales.ts)
- [Frontend loader](../packages/frontend/src/i18n/index.ts)
- [Backend loader](../packages/backend/src/i18n/index.ts)
- [Vite glob import](https://vite.dev/guide/features.html#glob-import)
- [i18next configuration](https://www.i18next.com/overview/configuration-options)
- [Readiness handoff](DESIGN-SYSTEM-READINESS.md)

Repository-wide clone/build, full reference/duplication analysis and current
Security & Quality alerts are not independently verified by this audit.
CI must verify the candidate; do not dismiss security alerts or rewrite history.

## Verified cleanup and bounded modularity follow-up

PR #94 was merged at [de30086](https://github.com/man612/Kasana/tree/de30086d44d4d0e0008698cdc5b14a2420ed1059).
The [candidate CI](https://github.com/man612/Kasana/actions/runs/47454840171)
passed all 20 main jobs, 70 Chromium tests, the locale inventory (10/10),
documentation and CodeQL. The exact Git tree now contains 5,649 files and
36,506,696 raw bytes. The earlier [#93 frontend build](https://github.com/man612/Kasana/actions/runs/47405284345/job/145294347106)
transformed 8,390 modules; the [#94 frontend build](https://github.com/man612/Kasana/actions/runs/47454840171/job/145465757125)
transformed 8,007 (383 fewer, 4.56%). Vite reported 33.05s and 26.59s in
these individual runs; different runners and cache states prevent treating
this as a controlled speed benchmark. No measured browser bundle/RAM claim.

Source review found transaction dialog-content.vue (2,841 lines) already
uses dedicated payment-leg, split, refund, validation, template, submission
and optional-field modules. The remaining orchestration includes watchers,
shared-account prefill, permissions, unsaved-change fingerprinting, FX and
loan rules; do not move these together or change their evaluation order
without focused regression evidence. Balance-trend.vue (1,746 lines)
combines data fetch, chart calculations, D3 rendering and pointer/focus
interactions. Existing helpers already cover projection and comparison.
Seven other chart implementations were sampled for tick logic: their
granularities, axis scales and ranges differ; no identical date-tick
implementation was established. Do not unify them by appearance alone.

This candidate extracts only three existing pure chart-range calculations:
local-day endpoint ticks, selecting a visible subset of points, and advancing
the window index. The existing 31-point limit, clamp, direction behavior,
watchers, reset/focus calls and visual markup are unchanged. Seven focused
unit cases specify prior behavior, including same-day endpoints and a
shrinking data series. Fresh Vitest, typecheck/build and browser CI are
required; no independent local execution claimed. Do not infer lower
runtime memory or faster rendering from moving code.

Exact duplicate blob groups were reviewed earlier (51 translation groups
and one branding group above 1 KB). That is not source-code clone detection.
A full token/AST duplicate scan remains unexecuted because a full checkout
is unavailable; do not install another permanent dependency solely to
produce a score. Defer wider transaction/graph restructuring until the
owner's design direction and behavior-specific tests define the boundaries.

## Transaction orchestration: active characterization instead of silent skips

PR #95 is merged at [719b9d5](https://github.com/man612/Kasana/tree/719b9d5502128b7eba35ed90bbe9b65e5f43ae06).
Its [frontend test log](https://github.com/man612/Kasana/actions/runs/47456566472/job/145471602025)
reports 4,444 passed and 34 skipped tests (334 passed files, one skipped).
All seven new chart tests and 70 browser scenarios passed. The skipped tests
were traced to 33 legacy transaction dialog mount tests in index.test.ts,
marked for a Playwright rewrite, and one vehicle frontend/backend parity
scaffold blocked by backend-only money/alias dependencies. Do not delete
or simply unskip them to make a metric green. Map legacy scenarios to active
behavior-specific tests before retiring that suite; no full equivalence is
claimed. Vehicle parity needs separate shared-math/precision review.

This candidate extracts the existing form fingerprint from dialog-content.vue
into a pure helper. It compares the exact existing fields and serialization
order, without moving reactive watchers, initial prefill baseline timing,
submission, permissions or close/focus handling. Eight new characterization
cases cover existing comparisons for amount, account/date, optional values,
tags, payment legs, split/refund, linked transactions and pending attachments.
The existing browser transaction-edit-dismissal scenario covers saving,
failed requests, unsaved confirmation and retry. Its successful execution
must still be verified on the new candidate.

This is a behavior-preserving extraction, not a comprehensive dirty-state
correctness fix. The existing fingerprint does not include every form field
(e.g. portfolioCashAlreadyReflected) and compares attachments by name/size,
not content; those are follow-up audit items, not silently changed contracts.
No changes to financial arithmetic, API payloads, storage or UI appearance.


## Transaction form follow-up: portfolio cash choice and legacy coverage

Reviewed at [b6a1ced](https://github.com/man612/Kasana/tree/b6a1ced0aa6c63213585958c8162757943cba243).
The portfolio cash checkbox in dialog-content.vue changes a value read by
use-submit-transaction.ts (the link API receives its inverse as affectsCash).
The existing fingerprint ignored it. Include the effective boolean only when
a portfolio is selected; false and unset have identical submit semantics.
The watcher and the submission path are unchanged. This is a missing
fingerprint input, not evidence that an existing saved portfolio transaction
can always be edited with only this field changed: the current checkbox is
shown in an edit-to-portfolio flow, which can already be dirty from other
changes. Two unit tests cover the comparison and the irrelevant stale flag.
No browser reproduction of the isolated checkbox-only failure is claimed.

Historical inventory of the 33 expanded cases in manage-transaction/index.test.ts (later disposition in MAINTENANCE-EXIT-REGISTER.md):

| Legacy group | Cases | Replacement status |
| --- | ---: | --- |
| Create income, expense, same-account-currency transfer, out-of-wallet transfer | 4 | Verify current creation payloads and user flows |
| Edit type, amount/category, external restrictions, same/different-currency conversion, transfer reversal | 14 | Edit-dismissal browser smoke covers a normal edit/failure/retry, not all conversions |
| Delete system income/expense/transfer and reject external/payment-leg deletion | 8 | Trash smoke covers a different operation; verify current permissions and API |
| Link system/external transactions and hide unlink in creation | 5 | Fingerprint tests cover linked identity only, not linking behavior |
| Unlink and hide link action in editing | 2 | Verify current unlink flow and visibility |

The #97 [browser smoke](https://github.com/man612/Kasana/actions/runs/47463613588/job/145494875889)
also exercises transaction sheet interactions, transaction display, saved
views and investment navigation. These passing scenarios are useful but do
not establish equivalence to all legacy assertions. Retain the skipped
suite until the scenarios are individually mapped to current tests or
replaced with justified coverage. Some legacy expectations themselves may
be outdated; check against current product contracts, not old mocks.
The historical suite is not a financial ledger acceptance test.

Keep distinct test layers: pure comparison tests, component/browser flows
and backend financial/permission invariants. See
[Vue testing guidance](https://vuejs.org/guide/scaling-up/testing.html),
[Playwright best practices](https://playwright.dev/docs/best-practices)
and [Vitest test filtering](https://vitest.dev/guide/filtering.html).
The fingerprint still identifies pending attachments by name and size;
a collision between different files is possible at the helper level.
Investigate whether that is reachable through current attachment workflows
before changing identity or introducing asynchronous file hashing.

No new runtime dependency, layout, provider, financial arithmetic or CI
gate is introduced. Fresh CI is required; local execution and comprehensive
token-based clone measurement remain unverified.


## Measured source inventory after #98

Snapshot: [762fbc5](https://github.com/man612/Kasana/tree/762fbc5a06696786e7d257adcbe67781406c795c).
The three package Git trees were fetched recursively through the GitHub API;
all reported truncated=false. These measurements describe committed blobs,
not checkout allocation, compressed Git history, build output, complexity,
or runtime memory.

| Package | Tracked files | Raw blob bytes | Source candidates | Candidate bytes |
| --- | ---: | ---: | ---: | ---: |
| Backend | 2770 | 15881669 | 1847 | 5903072 |
| Frontend | 2614 | 17502476 | 1574 | 7636865 |
| Shared | 81 | 341278 | 77 | 335510 |
| Total | 5465 | 33725423 | 3498 | 13875447 |

Source candidates are JS/TS (including module and JSX/TSX extensions),
Vue and CSS under package src directories, excluding conventional test
suffixes and named test, fixture, locale, i18n, mock and migration directories.
This is a heuristic inventory, not an import graph. Some non-runtime files
can remain in the count; omitted directories are not declared disposable.
The frontend candidate set contains 953 Vue files.

Compared with the earlier raw package snapshot recorded in
[maintenance priorities](MAINTENANCE-PRIORITIES.md), there are 390 fewer
tracked files and 4,031,859 fewer raw blob bytes (approximately 10.7%).
Do not interpret this as a measured startup, network or memory improvement.

Exact whole-file duplicate review (candidate blobs larger than 100 bytes):
three pairs, all Reka UI wrappers, totaling 844 redundant raw bytes and 36
redundant lines. Dialog.vue/Sheet.vue, DialogTrigger.vue/SheetTrigger.vue,
and DialogClose.vue/SheetClose.vue deliberately present separate semantic
component surfaces. Keep these tiny wrappers; DialogContent and SheetContent
have distinct behavior and layout. Do not merge them for a numerical score.
No complete token-based or AST-based clone scan has been executed.

Largest frontend candidates by raw bytes, with source line counts reviewed:

| File | Bytes | Lines | Suggested responsibility boundary |
| --- | ---: | ---: | --- |
| dialog-content.vue (manage-transaction) | 122158 | 2814 | State orchestration, permissions, payment legs, validation and form sections |
| balance-trend.vue | 66891 | 1722 | Query/range state, chart data, rendering and pointer interaction |
| subscription-details.vue | 46954 | 1118 | Period actions, editor state and detail presentation |
| global.css | 41625 | 1401 | Tokens, base styles, shared motion and domain-specific styles |
| stores/import-export.ts | 41523 | 1004 | Import workflow phases and mapping/resolution state |

These boundaries are hypotheses, not an approved rewrite. Size alone is not
complexity. Do not split the transaction component by line count; cover
permission, payment, validation, dismissal and submit behavior first.
Defer stylesheet and shared primitive restructuring until visual direction
and behavior requirements are agreed. The largest backend source candidate
is enablebanking.provider.ts (96,288 bytes); provider retirement remains a
separate data-safe decision, not a file-size optimization.

The [#98 frontend test log](https://github.com/man612/Kasana/actions/runs/47466047781/job/145503131776)
reports 4,465 passing and 33 skipped tests, with all ten fingerprint tests
passing. [Browser smoke](https://github.com/man612/Kasana/actions/runs/47466047781/job/145502992631)
reports 70 passing scenarios. The [expanded Knip report](https://github.com/man612/Kasana/actions/runs/47466047781/job/145503131746)
reports 26 unused files, 39 exports, 16 exported types, two enum members and
one configuration hint (84 findings). Some belong to retained primitives
with verified consumers or inactive provider flows. The logo field,
feedback dialog, external-link wrapper and Safari detection were reviewed
as candidates, not proven dead code. A green Knip warning gate is not a
zero-warning or security guarantee.

A manual, dependency-free inventory utility reproduces the committed-tree
measurement without loading application dependencies, executing application
code, scanning untracked files, or changing the current checkout:

```sh
node --test scripts/audit-source-inventory.test.mjs
node scripts/audit-source-inventory.mjs HEAD
node scripts/audit-source-inventory.mjs 762fbc5a06696786e7d257adcbe67781406c795c
```

The four tests passed on Node 22.16.0 in an isolated environment, including
an actual temporary Git repository with untracked and modified files.
The published source/test blob hashes match the tested files. The snapshot
above comes from GitHub tree metadata, not a local run of the utility against
the complete Lajur checkout. Desktop terminal access was blocked before
execution by its command safety check; do not bypass it.

For a later isolated token scan, review the pinned detector version and its
distribution, scan committed source only, separate tests from production
candidates, and keep a report outside the repository. Start with 50 tokens
and five lines, then manually inspect larger matches and classify deliberate
wrappers, templates, schemas and financial rules. A token clone is not
necessarily semantically equivalent. See [jscpd detection](https://jscpd.dev/concepts/how-detection-works)
and [cross-format handling](https://jscpd.dev/guides/cross-format).
Do not add a permanent scanner dependency, percentage gate or semantic
embedding service. Do not claim a duplication percentage before measuring it.

This checkpoint is sufficient for choosing a visual direction; exhaustive
clone detection, active replacement coverage for all 33 legacy scenarios,
physical-device accessibility and release readiness remain distinct tasks.
No runtime code, UI behavior, financial rules or CI job changes are included.


## Token clone audit and verified dead-code removal after #99

Baseline [4f8848e](https://github.com/man612/Kasana/tree/4f8848ec62f894724bf82e55f33b2701956bff3d).
A clean shallow checkout on Windows was used (Git 2.54.0, Node 24.21.0,
npm 11.19.0). All four inventory utility tests passed again, and the
committed-tree totals agreed with the previous GitHub metadata measurement.

Detector: jscpd 5.4.3, temporarily invoked through npm exec, with two
workers, weak mode, minimum 50 tokens and five lines, no semantic analysis,
no failure threshold, and JSON output outside the checkout. Source scope:
packages/**/src/**/*, formats TypeScript, JavaScript, JSX, TSX, Vue and CSS.
Exclude each of locales, translations, i18n, migrations, fixtures,
__fixtures__, test-fixtures, __tests__, tests, test, testing, mocks and
__mocks__ using its own **/directory/** glob; separately exclude
**/*.spec.*, **/*.test.*, **/*.unit.* and **/*.e2e.*. Do not combine these
with comma-containing brace expansions in the comma-separated ignore flag.
The first run accidentally included tests; its statistics are discarded.

The corrected report contained 745 clone pairs, 9,269 duplicated lines
out of 459,549 scanner-counted lines (2.0170%), and 54,303 duplicated
tokens out of 2,594,444 (2.0930%). Report source count 4,801 includes
embedded Vue blocks and is not a count of unique tracked files.
All clone endpoints were checked for excluded suffixes/directories;
none matched. This is a single threshold/configuration baseline, not a
complete semantic or AST clone audit, and not a percentage of removable code.

| Pair scope | Clones |
| --- | ---: |
| Frontend to frontend | 399 |
| Backend to backend | 327 |
| Backend to frontend | 11 |
| Backend to shared | 6 |
| Shared to shared | 2 |

Review priorities from the largest matches:

- Net-worth drivers and portfolio value history (86 lines, 573 tokens):
  similar security/cash currency collection, price lookup and exchange-rate
  preparation. The missing-rate callbacks differ, including approximation
  reporting; retain those differences and obtain financial characterization
  coverage before extracting a helper.
- Vehicle depreciation chart and loan payoff chart (42 lines, 331 tokens):
  shared D3 axis rendering is a design-system candidate, but plot domains,
  tick/marker behavior and the vehicle grid class must be preserved.
- Combined balance history, vehicle/venture history, importer workflows and
  vehicle create/edit forms: further candidates, not approved deduplications.
  Do not change financial queries or merge import validation for a score.

A full tracked-tree git grep with exact component/symbol boundaries found
only the defining files for logo-field.vue and detect-safari.ts. Knip had
reported both unused. The known frontend import.meta.glob loads locale JSON;
the other glob hit is a synthetic audit fixture, not component registration.
Remove just these two unreachable files. Keep logo-search, logo-selection,
brand-logo, active service worker and all Safari/PWA behavior elsewhere.
Keep external-link.vue: bank connector instructions still import it.
Keep feedback-dialog.vue: scripts/check-public-identity.mjs explicitly
checks it against private-feedback analytics leakage, despite the Knip warning.
Do not remove bank connectors or weaken that security check.

No new permanent dependencies, CI jobs, financial calculations, data
migration or visible redesign. Full fresh CI remains required; no local
full app build or physical-device test is claimed. See
[jscpd CLI](https://jscpd.dev/reference/cli) and
[embedded-language detection](https://jscpd.dev/guides/cross-format).

## Legacy transaction coverage review after #101: deletion boundary

Baseline [9012e86](https://github.com/man612/Kasana/tree/9012e863dbc98cac2a76fd9fe7c87bd9c9e19000).
The legacy suite remains skipped (33 expanded cases). Do not count new
tests as a reduction in skipped cases without replacing the corresponding
browser contracts. Its deletion helper clicked the delete control once and
expected an API call; the current form requires an explicit confirmation
and moves transactions to Trash.

The [#101 frontend CI log](https://github.com/man612/Kasana/actions/runs/47472108481/job/145523006162)
reports 57 passing helper tests, 26 creation-payload tests and 43
update-payload tests. These active suites already exercise creation,
conversion, transfer and deletion rules; they are not equivalent to
the entire legacy component suite.

| Legacy group | Count | Current evidence and remaining gap |
| --- | ---: | --- |
| Creation | 4 | prepare-tx-creation-params.spec.ts covers the four payload shapes; real form selection/submission still needs mapping |
| Editing | 14 | prepare-tx-updation-params.test.ts covers conversions and external restrictions; transaction-edit-dismissal.spec.ts covers save failure/retry; not all UI conversion paths verified |
| Deletion | 8 | helpers.test.ts covers the policy; delete-transaction.e2e.ts and trash-guards.e2e.ts cover API guards/cascade; new mutation tests cover the request, success, failure effects; confirmation and control visibility still need browser coverage |
| Linking | 5 | prepare-tx-updation-params.test.ts covers linked payload and opposite-type validation; opposite-tx-record.test.ts covers refreshed opposite leg; link selection and visibility still need mapping |
| Unlinking | 2 | retain until current unlink API and browser behavior are mapped |

This batch adds four policy cases (system income, both primary external
directions, mixed transfer direction symmetry) and four mutation cases
(pending/success, API message, fallback error message, unexpected error).
The mutation tests mount a minimal component with the actual Vue Query
plugin, mock only API/notification/translation boundaries, and exercise
mutateAsync. They do not assert that the real dialog renders the correct
button, opens confirmation, or completes a real backend delete. The
existing production implementation remains unchanged.

Backend delete-transaction.e2e.ts already checks both transfer legs,
orphaned transfers and external account restrictions. trash-guards.e2e.ts
checks payment main and leg protection, portfolio/venture links and bulk
deletion; trash-links.e2e.ts checks restore behavior. Preserve these
independent backend contracts. No test is deleted, no skip is removed,
and no runtime or dependency change is intended.
