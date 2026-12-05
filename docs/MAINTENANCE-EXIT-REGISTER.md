# Maintenance exit register — 5 December 2026

Owner decision: complete identified engineering maintenance before approving a
visual design system. This register supersedes the earlier minimum gate for
starting visual direction, but does not replace the detailed evidence in
[maintenance priorities](MAINTENANCE-PRIORITIES.md),
[repository cleanup](FINAL-REPOSITORY-CLEANUP.md), or
[design readiness](DESIGN-SYSTEM-READINESS.md). Batch related work, avoid
repeated full CI for tiny unrelated edits, and never waive required checks.
No feature addition, visual redesign, real-data test, deployment, destructive
database operation, or public-registration change is authorized here.

Status is evidence-based: closed = verified disposition; open = remaining
work; blocked = an identified prerequisite or decision is missing. A retained
intentional implementation may close a code-hygiene finding, but does not
close its separate security, provider-retirement or behavior issue.

## Exact baseline

Main [4538485](https://github.com/man612/Kasana/tree/4538485a81915fdebb187560df529f20807bd6be)
contains #102. The [#102 candidate workflow](https://github.com/man612/Kasana/actions/runs/47476162542)
passed all 20 jobs, documentation and CodeQL. Its frontend test log reports
4,473 passed / 33 skipped, backend unit log 3,927 passed / 15 skipped, and
browser smoke 70 passed. These are different test suites, not interchangeable
counts. The main push has its own run and must be verified separately.

## Exit gates

| Domain | Status | Evidence / acceptance |
| --- | --- | --- |
| Branding, documented identity, obsolete locales and tracked artifacts | Closed at prior snapshot | Re-run identity, docs, locale and committed-tree inventory on final candidate |
| Open pull requests | Open | #81 held: resolve provider/data disposition before closing or promoting; no unfinished batch merged |
| Knip diagnostics | Reviewed below; candidate changes pending | Re-run diagnostic; retain explicit decisions, not an artificial zero count |
| Token clones | Open | All 745 endpoints grouped; manual semantics review still required; fix harmful duplication only, preserve deliberate wrappers/schema boundaries |
| Large files and boundaries | Open | Inspect largest modules, identify ownership and safe extraction seams; tests before financial refactoring |
| npm advisory and transitive compatibility | Blocked | GHSA-c6wh-w8c3-cv3g / #65 still open; validated upstream or independently tested compatible migration required |
| Authentication, authorization, privacy | Open | Verify ownership/isolation, permission checks, session and outbound data contracts, not just CodeQL |
| Active transaction tests | Improved by #102 and this candidate | All 33 legacy browser contracts still need explicit replacements or reviewed justification |
| Backend skipped tests | Open | Replace Redis-dependent unit suite with deterministic tests; review skipped backup, demo and bank E2E separately |
| Financial correctness | Open | Characterize high-risk history/FX, payment, transfer, import and loan rules with independent expected values |
| Provider retirement | Blocked | #83 / #81: preserve stored account/transaction data, callbacks and schema compatibility; owner-approved retirement plan |
| Performance and CI | Open | Measure representative startup, data queries and resource consumption; preserve mandatory checks |
| CSS/tokens, responsive and motion foundation | Open | Review real token consumers, breakpoints and overlay contracts without picking new values |
| Accessibility and device behavior | Open | Verify keyboard, focus, reduced motion, screen readers and physical devices; no compliance claim |
| Final baseline | Open | Verify current main, all findings, remaining explicitly approved risks, and clean test status before design authorization |

Separate public-release issues remain: #49 infrastructure/privacy, #51 atomic
signup cap, #45 migration snapshots, #56 release UX gate, and #25 dependency
triage. Do not confuse a maintenance disposition with public-release approval.

## Complete file-candidate triage from #102 expanded Knip

The [#102 diagnostic](https://github.com/man612/Kasana/actions/runs/47476162542/job/145536135202)
reported 24 files, 39 exports, 16 exported types, two enum members and one
configuration hint. Tracked text search examined all 24 file candidates using
basename and PascalCase variants across frontend, scripts, workflows and docs.
Literal references are not a full runtime dependency graph.

| Candidate files (frontend src) | Count | Disposition |
| --- | ---: | --- |
| components/dialogs/add-currency-dialog.vue; exchange-currency-dialog.vue; components/fields/display-currency-select.vue; components/forms/exchange-currency-form.vue; pages/settings/subpages/currencies/add-new-currency.vue | 5 | Retain locked/dormant multi-currency functionality; current currency settings explicitly disables adding currencies. Exchange form is imported by its dormant dialog. Removing behavior is a separate decision. |
| components/dialogs/feedback-dialog.vue | 1 | Retain: public-identity script explicitly inspects privacy contract; no active UI consumer established |
| components/external-link.vue | 1 | Retain: used in provider instruction components; string references elsewhere can also refer to an icon |
| components/accounts-relink-warning.vue; sync-confirmation-dialog.vue; sync-status-tooltip.vue; pages/account/components/account-link-section.vue | 4 | Retain pending provider retirement; relink warning has a scroll-area enum reference, not proof of rendered use |
| pages/accounts/integrations/components/account-selection-list.vue; add-integration-dialog.vue; akahu-connector.vue; enable-banking-connector.vue; enable-banking/instructions-dialog.vue; lunchflow-connector.vue; monobank-connector.vue; shared/credentials-help-trigger.vue; shared/instruction-step.vue; shared/instructions-dialog.vue; simplefin-connector.vue; walutomat-connector.vue; walutomat/instructions-dialog.vue | 13 | Retain provider graph pending #83; add-integration root appears inactive, internal imports exist, bank-callback route still exists. Do not infer every connector is actively used. |

Review all exports/types by consumer category: keep bank API and enum members
with deferred provider/currency behavior; keep existing UI family barrels
(Combobox/HoverCard/RangeCalendar have concrete consumers; Select and Sheet
are supported primitives), not a generated redesign. Keep update-check helper
because its version comparator is actively tested and outbound endpoint is
checked by public-identity; query is explicitly disabled for this independent
copy. Keep exchange mutation with dormant exchange form. The configuration
hint reflects inactive source paths, not permission to hide warnings.
Ten module-internal declarations have no external reference in tracked source:
BalanceHistoryEntity, CORE_TAG_NAMES, ParsedDateInput, DisplayItem,
TagAnalysisPercentBase, TagAnalysisConfig, TagShare, TagSharesSummary,
ApiAvailability, Slice. Narrow their exports without changing implementations.
Remove unused loan solid badge and emoji helpers/maps; retain active bar,
tinted chip and icon mappings and existing tokens. No source family deleted
on a Knip warning alone. Actual post-change counts require a fresh diagnostic.

## Clone map and prioritization

Historical #100 scan at 4f8848e, 745 clone pairs, 2.0170% lines.
All pair endpoints grouped by package and first domain directory (services,
controllers, pages, components and composable use the next directory).
152 distinct scope pairs, 582 same-scope pairs and 163 cross-scope pairs,
zero unmatched paths. This is a directory classification, not semantic
review of all clones; do not use it as a deletion list.

| Largest same-scope groups | Pairs |
| --- | ---: |
| Frontend analytics pages | 86 |
| Backend models | 52 |
| Backend bank provider services | 51 |
| Frontend import/export pages | 42 |
| Backend import/export services | 28 |
| Frontend dialog components | 24 |
| Frontend widgets | 23 |
| Backend sharing services | 20 |
| Backend statistics services | 20 |
| Frontend stores | 20 |

Largest examples, including cross-domain pairs: net-worth/history preparation and FX
(573 tokens), vehicle/loan chart rendering (331 tokens), combined
balance/history preparation (305/302 tokens), vehicle/venture history
(269 tokens), import store/execute workflows (232/212 tokens).
Prioritize financial characterization before extraction. Model fields,
schemas, import/provider adapters and visual wrappers can legitimately repeat
similar structure. Current scan predates this candidate; no new percentage
claimed. Report is retained outside checkout.

## Dependency status

Fresh production-only npm audit at #102 content returned seven moderate
package findings, zero high/critical: glob, archiver-utils, archiver,
zip-stream, exceljs, rimraf, sequelize-typescript. The sole direct advisory
in that report is [GHSA-c6wh-w8c3-cv3g](https://github.com/advisories/GHSA-c6wh-w8c3-cv3g);
other findings are transitive effects. npm's proposed ExcelJS 0.3.0 and
Sequelize TypeScript 0.6.0 are incompatible major downgrades, not approved
remediation. See the [vendor audit semantics](https://docs.npmjs.com/cli/audit/)
and [previous lab evidence](security/2026-12-04-dependency-maintenance.md).
Retain #65, selected floors and existing dependency graph; no dismissal or
forced override. Re-audit full and production scopes after any migration.

## Behavioral test batch and UI foundations

The 15 new mutation tests exercise actual Vue Query and production payload
and optimistic-cache utilities with mocked transport and side effects:
income/expense, account transfer, out-of-wallet, missing category, attachment
failure, four linking directions/source types, failed edit rollback,
two existing-cash portfolio choices, unlink success/failure. The one
additional real mounted alert test covers disabled pending confirmation,
aria-busy, no repeat activation and unchanged label. Replace the inert
loading attribute with aria-busy on the confirmation button only; no visual
change or general Button API expansion. This is a scoped accessibility
correction, not a new loading spinner. Update the stale presentation
documentation to say the runtime fallback is blue; no theme value changes.

Backend skip inventory: backup concurrent restore (423), bank connection
transaction-sync suite, recent-sync cooldown, sync-status suite, two demo
cleanup cases, and 15 skipped exchange-rate ApiKeyRateLimitService unit
cases. The last currently depends on real Redis and uses clock-sensitive
TTL assertions. Replace with a deterministic mocked Redis boundary and
separate integration tests, including expiry/clock boundary and provider
isolation. Review existing suffix-only key identity as a separate correctness
and migration question; do not change persisted keys without a transition.

CI currently uses exact Node/OS/architecture/lockfile cache keys and
reapplies patches and verifies provider runtime on cache hits.
Common-file edits intentionally cause both frontend and backend checks;
retain this conservative dependency rule. Batch related changes, not
weaken path filters. Measure critical path from actual job duration before
changing scheduling. Local preflight uses 4 GiB process-only Node heap for
vue-tsc (default 2 GiB exhausted previously), limited Vitest workers, and
isolated checkout with lifecycle scripts disabled during frontend install.
No live application or service was started.

Local candidate validation: whole-frontend vue-tsc passed, 559 targeted Vitest tests passed across 36 active files (33 legacy tests still skipped), 11 changed source files had zero oxlint warnings/errors, and 290 local documentation links/anchors in 82 files passed. Expanded Knip reports 24 files, 36 exports, seven types, two enum members and one hint (70 findings versus 82 on #102). No warning suppression was added. Full CI and browser validation remain required.

## Module-boundary batch after #103

Baseline [218ce82](https://github.com/man612/Kasana/tree/218ce82c665e65d1940187d3180c023773753ce3)
is the merged #103; its main push CI and Docs workflows completed
successfully. Use the same source candidate filter as the inventory
(exclude named tests, fixtures, translations, migrations, and mocks).
A local line-count scan covered all 3,496 preexisting tracked candidates,
including changed parents in this working tree but excluding newly
created modules and tests. There are 3,241 files below 300 lines,
175 at 300–499, 72 at 500–999, six at 1,000–1,999, and two at 2,000+
after these extractions. These ranges are review priorities, not limits;
line count is not a complexity metric.

| Existing parent | Before | Candidate |
| --- | ---: | ---: |
| manage-transaction/dialog-content.vue | 2814 | 2646 |
| balance-trend.vue | 1722 | 1650 |
| subscription-details.vue | 1118 | 1015 |
| stores/import-export.ts | 1004 | 859 |

488 fewer lines in these four parents. This is not a net reduction in
repository source lines: explicit interfaces, extracted modules and
regression tests add lines. Five new production modules (97–205 lines)
keep the existing orchestration and template contracts:

- use-transaction-validation.ts: dynamic Vuelidate schema, amount presence,
  transfer target and loan overpayment rules, coordinate/URL validation.
  Pass the existing reactive inputs and formatter instead of creating a
  second form or validation instance. The pre-anchor exemption is unchanged.
- use-transaction-details.ts: clipboard, safe preview URL, location/map
  actions and picker state; original notification and map opt-in boundaries
  retained. No physical location or external map service used in tests.
- balance-trend-series.ts: date/selected balance transformation, loan
  sign convention, mini geometry, summary and sampled table rows. D3
  scaling and local day normalization preserved.
- use-csv-mapping-decisions.ts: reactive type coverage, mapping validity,
  account-skip-aware category/tag visibility and resolved predicates.
  Existing import store remains responsible for API orchestration and
  job progress. Retain positional headers and whole-file row scanning.
- use-subscription-period-presentation.ts: schedule and installment
  presentation, same shared clock, status and month grouping. Keep paid
  and skipped distinct; completed schedule still renders full progress.

Verified by exact text comparison that every non-script part (template,
style) of the three touched Vue files is unchanged. No design values,
financial formulas, API shapes, package versions, CI rules, database or
deployment changed. Extraction follows
[Vue composables](https://vuejs.org/guide/reusability/composables.html),
[Vuelidate reactive rules](https://vuelidate-next.netlify.app/api/rules.html)
and [D3 linear scales](https://d3js.org/d3-scale/linear).

21 new tests: 10 balance series, four transaction validation, three
transaction details, four subscription period presentation. Initial
targeted test runs passed 94 cases (21 new, 73 existing import store).
The remaining large-file review stays open. Highest remaining tracked
parents: transaction dialog 2646, Enable Banking provider 2260,
balance trend 1650, transaction model 1623, global CSS 1401, budget
helpers 1143, SimpleFIN provider 1045, subscription detail 1015.
Additional 500+ candidates include budget grid/plan, Monobank sync queue,
base currency migration service, transaction update/create services,
monthly comparison chart and CSV mapping page. Preserve transaction
model hooks/association ordering, provider data compatibility and CSS
cascade when reviewing those; don't split mechanically for a metric.

CI critical-path measurement (#103 candidate run 47477814771): elapsed 7m35s, disposable browser smoke 7.52m, longest backend shard 6.23m, frontend tests 3.05m, backend unit tests 2.25m, dependency cache preparation 0.40m. Jobs already run concurrently. Preserve checks; investigate disposable stack startup and shard balance rather than remove short lint/typecheck jobs. No workflow change made. Initial full candidate typecheck caught a locale-specific translation fixture type mismatch; replaced fixture with the actual useI18n context and the repeated whole-frontend typecheck passed.

Final local preflight: whole frontend typecheck passed, 933 regression tests passed across 55 active files (33 legacy cases still skipped), targeted lint passed on all 13 changed source/test files. The initial full candidate run caught a test fixture type issue before push; the final mounted test passed. No browser/device or backend suite claimed locally.

## Budget domain and lint hygiene batch after #104

Baseline [b842757](https://github.com/man612/Kasana/tree/b84275770bda1327f2cb3e2a00f130012b425e12)
contains merged #104. Its candidate CI passed 20 jobs and documentation;
frontend unit tests reported 4,510 passed / 33 legacy skipped.
The budget helper file previously contained 1,143 lines. Keep its stable
feature entry point (six lines, five re-exports), preserving all existing
imports, and separate the implementation by responsibility:

| Implementation | Lines | Matching regression file | Cases |
| --- | ---: | --- | ---: |
| helpers/plan.ts | 230 | plan.test.ts | 36 |
| helpers/assignment.ts | 92 | assignment.test.ts | 24 |
| helpers/reporting.ts | 325 | reporting.test.ts | 56 |
| helpers/goals.ts | 434 | goals.test.ts | 43 |
| helpers/layout.ts | 77 | layout.test.ts | 7 |

The former 1,629-line helpers.test.ts was moved into the five test files.
All 42 describe suites, 166 test cases and the one top-level fixture
are preserved. The TypeScript parser/scanner compared the multisets of
non-import/non-re-export top-level statement tokens before and after
formatting: 90 identical production statements and 43 identical test
statements. This is strong evidence that formulas, literals and assertions
were moved rather than rewritten; it is not proof of full runtime
equivalence. Typecheck and regression execution verify module resolution.
No additional budget behavior, new financial formulas, or visual decisions.

Seven preexisting frontend oxlint warnings were resolved: private theme
state names (three), legacy literal debug/test property access (three),
and shadowed browser-test variable (one). Keep the externally visible
debug/test property names, dev-only guard and browser-test behavior.
No rule changes or suppressions. The full frontend lint command on 2,002
files reported zero warnings and zero errors. Initial and split-suite
regression runs both passed all 213 cases, including all 166 budget
helper cases, accent settings, base-currency-change status and other
budget composables. Existing 33 legacy transaction and backend skips
are unaffected. Backend dependencies are absent in this frontend-only
checkout; do not claim backend or live browser testing locally.

The budget module and test file size findings are dispositioned; the
larger file review, provider retirement, glob #65, backend skipped
suites and CSS/design foundations remain open. No CI weakening, package
change, production deployment or design system change.

Final whole-frontend vue-tsc passed after the test split. The first test-split precondition counted 41 instead of 42 suites and stopped before writing any files; after correcting the count, the token equivalence and all 166 budget cases passed. No tests were dropped.

## CSS ownership, query boundary and rate-limit regression batch after #105

Baseline [79a0b02](https://github.com/man612/Kasana/tree/79a0b021580cd6be7409cd43cfc185c10d5e99d1)
contains merged #105; its candidate CI passed all 20 jobs and Docs.

Keep global.css as the stable entry point (15 lines; still used by main.ts,
components.json, and vehicle-details.vue's reference). Split the original
1,401-line file into eight ordered imports at PostCSS root-node boundaries:
theme-bridge (141), base-density (133), motion-core (193), scrollbars (78),
overlay-motion (138), theme-tokens (254), utilities-focus (125),
motion-components (325). The original initial imports stay first.
Each extracted range was initially unmodified, including comments, and reassembling
the ranges and original prefix reproduced the old CSS exactly. The final staged whitespace check required trimming seven trailing blank lines; compiler equivalence passed again.
Using the installed Tailwind node compiler and oxide scanner with the
same 28,158 utility candidates, both entry-point versions generated
exactly 423,985 identical bytes. The real vehicle-details scoped style
also compiled identically (2,722 bytes) when referencing either entry.
These checks prove equivalence for the measured compiler inputs;
full Vite build and browser checks remain necessary. Do not alphabetize
or regroup imports: the cascade and relative ordering matter.
No token, radius, theme, motion timing or breakpoint changed.
See [Tailwind imports and reference](https://tailwindcss.com/docs/functions-and-directives)
and [compatibility](https://tailwindcss.com/docs/compatibility).
Documentation now identifies the actual token and motion files.

Extract 11 top-level statements (eight public expressions plus three
internal helpers/constants) from transactions.model.ts into model-free
transactions-query/filter-expressions.ts. The model shrinks from 1,623
to 1,504 lines; preserve buildOrderClause as a named model re-export.
Token comparison after formatting, ignoring only the new export modifiers
and imports, matched all 11 statements. Existing decorated model class,
hooks, balances, associations and findWithFilters orchestration are
unchanged. Nine active Jest cases check stable sort, null handling,
refund policy, junction membership, invalid UUID rejection, refund
direction/pivot, and payment-leg/attachment conditions. Actual SQL
execution and authorization regressions require the existing PostgreSQL CI.

Replace the 15 skipped ApiKeyRateLimitService unit cases with 20 active
Redis-contract cases using Jest fake timers, including independent expected
UTC February/leap-year TTLs, missing keys, default/supplied reason,
provider/key-suffix separation, clear/filter behavior and Redis errors.
Use explicit mocks and original production service; no service code or
persistent key format changed. A real Redis SETEX rejects zero expiration:
the sub-second month-end behavior is now characterized, not silently fixed.
Suffix collisions and the actual Redis expiry/integration contract remain
open. See [Jest 29 timer controls](https://jestjs.io/docs/29.7/jest-object)
and [Redis SETEX](https://redis.io/docs/latest/commands/setex/).
No real API key, Redis or database connection used.

Local isolated lab installed Jest 29.7.0, ts-jest 29.1.2, TypeScript 5.9.3,
Sequelize 6.37.8 and date-fns 4.3.0 with lifecycle scripts disabled.
Used repository source, existing unit setup, actual Sequelize literals
and a narrow Jest config matching the repository transform/aliases.
Both runs passed 29/29 with --detectOpenHandles. This is a targeted
transpile-only lab, not the full backend installation/typecheck or full
repository Jest config. Four changed backend files lint clean.
Frontend Vite production build passed (8,019 modules, 93 seconds);
full vue-tsc/backend typecheck and real browser/database tests remain CI
requirements. The build reported circular re-export/chunk and large-bundle
warnings, plus third-party annotation warnings; these were also present
in the #105 baseline build log (42 circular warnings). Do not suppress
them: measure and resolve dependency cycles and bundle ownership as a
separate performance gate. No production deployment or dependency changes.

## Store import ownership after #106

Baseline [ab1170e](https://github.com/man612/Kasana/tree/ab1170e956f6243903c797de092da6006ee07228)
contains merged #106. Its main push CI and Docs succeeded. The #106 candidate
build emitted 42 circular chunk re-export warnings, all naming
src/stores/index.ts and the actual owning store (auth, root, onboarding or
tags). Remove the eight-store re-export entry point and use direct imports
throughout the frontend. Preserve all store definitions and call sites.
Local comparison of every changed source path against the original tree
verified 207 import declarations with 281 bindings, 206 files whose only
changes are import declarations, four test files with explicit mock-boundary
adjustments, and one removed barrel (211 source paths total). The four mock
files preserve the existing mock factories, including the real user store in
the auth suite. No production logic, API, template, style or finance changes.
Oxlint now rejects the two old alias entry points; an isolated negative
fixture produced the expected restricted-import error, and the full lint
passed on 2,001 files with zero warnings/errors. Whole frontend vue-tsc and
53 targeted cases passed (auth, demo, AI feature access, transaction
templating and balance adjustment). This does not prove the absence of all
cycles; the specific Rollup warnings must be remeasured from a complete build.

Baseline largest JS chunk was 830.20 kB minified / 255.57 kB gzip; Sentry's
dynamic chunk was 449.85 kB / 149.63 kB gzip. Source-map original source
lengths suggest the largest initial chunk contains mixed application code
and framework dependencies; these are not minified contribution measurements.
Sentry is already conditionally imported when a DSN exists. Do not disable
telemetry or change vendor chunk placement merely to lower a size warning.
Build graph, initial transfer and lazy chunk costs need separate evaluation.
The first local build was interrupted when the remote session disconnected;
the working tree survived intact. Repeat sequentially, not concurrently
with vue-tsc. No deployment or live data used.

Sequential build retry transformed 8,018 modules, emitted zero of the 42 baseline circular re-export warnings, but retained the preexisting index -> lucide-icons -> index cycle and two third-party VueUse annotation warnings. Rendering subsequently exhausted the default Node heap (fatal JavaScript heap out of memory); no completed bundle or final size comparison is claimed. CI frontend jobs already allocate 4 GiB. Publish as draft for full CI rather than repeat heavy local builds after the remote interruption. All 53 targeted tests, frontend typecheck, full lint, negative lint fixture and exact import-only comparison passed. The large-bundle and Lucide cycle findings remain open.
