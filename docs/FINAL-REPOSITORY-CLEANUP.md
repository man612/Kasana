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

Inventory of the 33 expanded cases in manage-transaction/index.test.ts:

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
