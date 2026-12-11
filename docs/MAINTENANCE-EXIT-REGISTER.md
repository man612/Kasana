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

## 7 December — FIN-GEN9 retained closure candidate

- Provider baseline: `12d5d71b783f840e5e389a46e38c47a5e12bd8c8`, tree
  `53b5bb238d9da94f1e0a6c5828816de5db2af135`.
  [Required CI](https://github.com/man612/Kasana/actions/runs/47782247871):
  20/20 jobs; four E2E shards 319/319 suites and 4159/4159 tests.
- [Fresh native production proof](https://github.com/man612/Kasana/actions/runs/47786966430/job/146519463318):
  actual checkout `831fc0176c9dabe87b9bdcc78ba59254e41d376f` (only the proof
  script differs from the provider baseline). Fresh disposable database,
  signup/sign-in/logout/relogin, IDR expense/refund exact cents, reciprocal
  FX 0.0000625, six provider connection denials with empty catalog and
  connection state, ordinary CSV import and undo, foreign read/undo denial:
  PASS. The exact verified proof blob is integrated in `ef8c5b0`.
- Product archive export/restore is **OWNER_SCOPE_REMOVED**, not PASS for
  retired behavior. Candidate `72a7396248a2f0a2057fef19fac74faf2c9cddaf`
  retains wipe ownership and dependency order, regular data export and
  import/undo, financial fixture contracts and infrastructure backup smoke.
  [Focused E2E](https://github.com/man612/Kasana/actions/runs/47788262126/job/146523792308):
  9/9 suites, 123/123 tests, no failed/pending tests. Previous
  [driver run](https://github.com/man612/Kasana/actions/runs/47787227940)
  failed on the obsolete wipe suite filename; 8 suites and 117 tests passed.
  Driver-only fix `babf4e48a8d748b4126ad8846fc9708bfc297374`
  targets the existing retained suite. No application change to repair that
  signal.
- G4.1 remains **unresolved**, not waived: exact lockfile blob
  `c02d76baa307b10ab190c274d18888de713027a7` has glob 7.2.0 under
  sequelize-typescript 2.1.6; root glob 7.2.3 is consumed by ExcelJS 4.4.0
  via archiver 5.3.2 / archiver-utils 2.1.0 and zip-stream 4.1.1 /
  archiver-utils 3.0.4, and via unzipper 0.10.14 / fstream 1.0.12 /
  rimraf 2.7.1; Jest 29.7.0 also uses glob 7. These paths are distinct
  from the patched glob 14.0.6 instances. No incompatible override,
  downgrade, waiver, or change to the locked graph. See
  [GHSA-c6wh-w8c3-cv3g](https://github.com/advisories/GHSA-c6wh-w8c3-cv3g).
- New mobile retained-security test (`13358f9`) checks the actual session
  and password tabs, absence of the archive tab, disabled confirmation
  for incorrect wipe text, cancellation without any wipe request, and
  unchanged current IDR transaction and balance. Exact cumulative browser
  evidence pending.

No main/ref promotion, merge, deployment, operator data, or owner acceptance
is implied. Exact cumulative required CI and documentation checks must
verify the integrated candidate; any unresolved advisory stays open.

## 7 December — #156 cumulative retained closure, exact evidence

Draft [#156](https://github.com/man612/Kasana/pull/156) exact
`e73c8ac3462e86ef30d915c9d65e475f34a89b89` (tree
`b76ac1ae574a8b02d8569c5b59389b999a20b95d`):
[required CI](https://github.com/man612/Kasana/actions/runs/47789118385)
20/20 jobs, Docs 47789118339, Dependency Review 47789118433 and
Dependency Baseline Audit 47789118194 passed.

Raw test totals (not additive with earlier baselines):

| Check | Job | Suites | Tests passed |
| --- | --- | ---: | ---: |
| E2E shard 1 | 146527173791 | 80 | 1050 |
| E2E shard 2 | 146527173780 | 80 | 1022 |
| E2E shard 3 | 146527173746 | 79 | 1094 |
| E2E shard 4 | 146527173899 | 79 | 937 |
| Backend unit | 146527173942 | 238 | 3752 |
| Frontend unit | 146527174186 | 374 | 4678 |
| Chromium | 146526655636 | — | 91 |

No skipped/pending tests reported in those totals. Each E2E shard printed
a forced worker-exit warning; backend unit also reported open handles
from BullMQ imports, including brand-logo worker/queue through the
automation evaluator and MCP metadata/toolset tests. These warnings
remain distinct from assertion success; do not infer clean teardown.

[Exact cumulative browser/fresh-production job](https://github.com/man612/Kasana/actions/runs/47789118385/job/146526655636)
logged actual relogin, exact IDR expense/refund cents and persisted
owner/balance, reciprocal FX 0.0000625, six provider denials with empty
catalog/connections and no auto-sync, ordinary CSV import/undo with
foreign read/undo denial, and the named security navigation/wipe
cancellation browser case (3.9s). These checks were executed on #156,
not carried forward from #155. Infrastructure synthetic PostgreSQL +
attachments restoration also passed (146526655194). Product archive
compatibility remains OWNER_SCOPE_REMOVED, not PASS.

G4.1: the exact baseline audit (job 146526653698) reports 25 moderate
all-dependency findings / 7 runtime, zero high/critical. The exact
Prepare local deps job 146526655498 passed both legacy-glob call
instrumentation for explicit model registration and in-memory XLSX
roundtrip and modern ignore regression. These sampled paths are
not exhaustive reachability. On 7 December the official stable
[Sequelize TypeScript](https://www.npmjs.com/package/sequelize-typescript)
2.1.6 and [ExcelJS](https://www.npmjs.com/package/exceljs) 4.4.0 remain
the installed parent releases. Their declared glob/archiver/unzipper
ranges do not admit the patched graph directly. GHSA-c6wh-w8c3-cv3g
remains unresolved; no alternative unreviewed fork, forced upgrade,
override, P002, waiver or repeat dependency experiment.

Residual batch on a separate descendant of #156: isolate the pure
merchant metadata reader from the DB/queue-bearing extraction service
without changing its priority/fallback contract; add actual SQL rollback
coverage for wipe failure after cross-owner transfer conversion and
before reseed; name the icon-only session revoke control in all supported
locales, expose pending state, and characterize target selection in
mounted unit and keyboard reachability in the existing mobile scene.
These are candidate changes, not PASS until exact tests verify them.
Focused driver 47794724138 checks the two backend unit suites,
frontend session unit suite and all seven wipe E2E cases on
`a384077bfb2f165347731f64694b0b591dcb79da`.
Focused [run 47794724138](https://github.com/man612/Kasana/actions/runs/47794724138/job/146545512564)
completed PASS on that exact source: backend unit 2/2 suites, 33/33
tests (direct Jest, no forced exit or open handle warning); frontend
session unit 7/7; wipe E2E 1/1 suite, 7/7, including the actual
cross-owner rollback case. The E2E runner still printed a forced
worker-exit warning, with zero failed or pending tests. The #156
baseline unit run reported 39 open handles; other MCP/import/tracker
queue paths remain unresolved. The new browser assertion is separate
and requires cumulative verification. The earlier exact #156 browser
job checked out the synthetic PR merge commit
`1a8504664eb05908d38c856d161080865a89aff8`, whose tree is identical
to `b76ac1ae574a8b02d8569c5b59389b999a20b95d`.

No required check changed, no merge or deployment.

## Historical baseline (#102)

Main [4538485](https://github.com/man612/Kasana/tree/4538485a81915fdebb187560df529f20807bd6be)
contains #102. The [#102 candidate workflow](https://github.com/man612/Kasana/actions/runs/47476162542)
passed all 20 jobs, documentation and CodeQL. Its frontend test log reports
4,473 passed / 33 skipped, backend unit log 3,927 passed / 15 skipped, and
browser smoke 70 passed. These are different test suites, not interchangeable
counts. The main push has its own run and must be verified separately. The most recent verified candidate baseline and legacy disposition are recorded in the #111 section below.

## Exit gates

| Domain | Status | Evidence / acceptance |
| --- | --- | --- |
| Branding, documented identity, obsolete locales and tracked artifacts | Closed at prior snapshot | Re-run identity, docs, locale and committed-tree inventory on final candidate |
| Open pull requests | Open | #81 held: resolve provider/data disposition before closing or promoting; no unfinished batch merged |
| Knip diagnostics | Reviewed below; candidate changes pending | Re-run diagnostic; retain explicit decisions, not an artificial zero count |
| Token clones | Open | All 745 endpoints grouped; manual semantics review still required; fix harmful duplication only, preserve deliberate wrappers/schema boundaries |
| Large files and boundaries | Open | Inspect largest modules, identify ownership and safe extraction seams; tests before financial refactoring |
| npm advisory and transitive compatibility | Blocked | GHSA-c6wh-w8c3-cv3g still open; validated upstream or independently tested compatible migration required |
| Authentication, authorization, privacy | Open | Verify ownership/isolation, permission checks, session and outbound data contracts, not just CodeQL |
| Active transaction tests | Legacy disposition candidate | All 33 obsolete cases mapped and replaced across test layers after #111; full candidate CI required. Cross-currency/external/protected-deletion full-browser gaps explicitly retained below |
| Backend skipped tests | Open (E2E only in #111 CI) | Backend unit 3956 passed, zero skipped; E2E 31 skipped, 7 todo. Review backup, demo, bank and remaining balance/investment/refund contracts |
| Financial correctness | Open | Characterize high-risk history/FX, payment, transfer, import and loan rules with independent expected values |
| Provider retirement | Blocked | #83 / #81: preserve stored account/transaction data, callbacks and schema compatibility; owner-approved retirement plan |
| Performance and CI | Open | Measure representative startup, data queries and resource consumption; preserve mandatory checks |
| CSS/tokens, responsive and motion foundation | Open | Review real token consumers, breakpoints and overlay contracts without picking new values |
| Accessibility and device behavior | Open | Verify keyboard, focus, reduced motion, screen readers and physical devices; no compliance claim |
| Final baseline | Open | Verify current main, all findings, remaining explicitly approved risks, and clean test status before design authorization |

Separate public-release issues remain: #49 infrastructure/privacy, #51 atomic
signup cap, #45 migration snapshots, #56 release UX gate, and #25 dependency
triage. Do not confuse a maintenance disposition with public-release approval.

## G2.2a — transaction filter expressions (independent candidate)

Base: 06725ea. Extract existing transfer/refund filter resolution and the duplicate native/reference Money range expressions into the model-free transactions-query/filter-expressions.ts boundary. Retain the explicit nature-list precedence (including empty-list fallback), legacy flags, resolved enum values for the caller's OR branch, exact Sequelize operators, and Money.toCents rounding including zero and reversed ranges. Four focused unit cases cover these contracts. Query assembly, access scope, transaction writes, hooks, ordering and rollback remain unchanged. No local execution; exact-head CI required. This is a partial seam, not G2.2a closure.

Follow-up from 326c415 (Actions 47559384027, 20/20 successful jobs): isolate model-free transfer/refund OR grouping, category fragment, blank/explicit payee, account include/exclude, date-range, tag/tracker ID exclusion merge and note search. Seven focused cases characterize symbol-keyed where shape, coexistence of category/payee/transfer OR branches, empty and overlapping selections, WIB timestamps without normalization, existing exclusion merge order, and note wildcard semantics. Split lookup access scope, all lookup ordering, policy append, refund/payment/attachment SQL, Money bounds, projection, pagination/sort and write hooks remain in place. No local execution; exact-head CI and integration evidence required; no visual/device acceptance.

Follow-up from 70eea68 (Actions 47561999661, 20/20 successful jobs; unit job 145805295589, 3971 passed per handoff): extract the cohesive read-only predicate assembly into find-with-filters-where.ts, injecting the three existing junction lookup adapters from the model rather than importing association models into the builder. The predicate body is text-identical except for the three lookup call targets; retain sequential reads, creator/pre-scoped split behavior, AND/OR nesting, Money, refund/payment/attachment SQL, policy append and import index expression. Six focused tests exercise the actual builder with query-call assertions, mixed filters, blank membership, empty tracker results, pivot bindings and failure propagation. The final findAll, association includes, pagination/sorting, cap probe, write hooks and rollback remain in the model. One async boundary is introduced around read predicate assembly; no lookup parallelization. No local execution; exact-head CI required. Retain write/association boundaries pending dedicated transaction/rollback evidence, not a LOC target.

## G2.2b — CSV import review and execution selection (independent candidate)

Base: 06725ea. Extract the CSV review projection and execution-selection mapping into use-csv-import-review.ts. Share duplicate skip calculation without changing source row indices, parse-level counts, account skip filtering, visible category/tag decisions or omitted tag mapping semantics. The store retains all state refs, mapping validity, raw CSV and timezone payload, enqueuing, preset persistence, progress watchdog, cache refresh and reset; backend write/rollback behavior is unchanged. Two added store-level regressions exercise combined duplicate/account skips and non-destructive category/tag projection including unskip and deselection. Existing store suite remains intact. No local run; exact-head CI required. Transaction-update mutation boundaries remain a separate G2.2b seam.

Follow-up from 8e7921d (Actions 47570894057 20/20; Docs 47570894175; frontend job 145833325584 explicitly reports import-export.test.ts 75 passed, including the two added cases): extract resolve preparation and its cache/error/reset state into use-csv-resolve-preparation.ts. Keep the same state refs exposed to the store, mapping objects, guarded extraction, in-place pruning, link-target loading order and non-destructive auto-match. Four additional store-level cases cover retained choices, inactive category behavior, extraction failure/retry and cache reset. Execute action text is identical; no backend/policy changes. No local execution; fresh exact-head CI required. Existing in-flight extraction semantics are retained, not a new concurrency policy.

## G2.2b — Transaction update refund-state predicate (independent candidate)

Base: 06725ea. Isolate the existing refund revalidation trigger into refund-state-change.ts, with a structural read snapshot rather than an instantiated Sequelize model. Predicate body and the entire service body following the extracted declaration are unchanged, including the call to validateRefundLinks after syncPaymentLegs inside withTransaction. Eight focused unit cases characterize unrelated edits, explicit null/empty refund requests, Money equality and cent changes, actual currency changes, transaction type/nature/planned changes, split order and metadata, split mutations and empty/absent splits. This does not change refund policy, ACL/protected fields, transfer-pair handling, lock order, persistence or rollback. No local execution; exact-head CI and existing integration suites required. Do not extract write orchestration merely to reduce lines; retain pending-refund callbacks and transaction boundaries until dedicated ordering/rollback evidence supports a safe seam.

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
Retain the open advisory, selected floors and existing dependency graph; no dismissal or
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

## Static chunk graph and date-locale startup after #107

Baseline [7cc2313](https://github.com/man612/Kasana/tree/7cc2313bab3f21a5a60b4227e2fbc46afd3d0a91)
contains merged #107. Its candidate CI passed 20 jobs and Docs, the completed
frontend build emitted zero of the former 42 store re-export warnings,
one index/Lucide circular chunk warning, and 823.94 kB largest JS
(253.51 kB gzip). These were observed in CI, not inferred from the
interrupted earlier local build.

Local comparison: same isolated checkout, Vite 7.3.7 / Rollup 4.60.4,
Vue 3.5.46, Lucide 1.16.0, Node 24.21.0, 4 GiB process heap,
production mode and manifest enabled. No package upgrades. Manual
chunking retains onlyExplicitManualChunks and separates Vue runtime,
reactivity and shared helpers from the application entry; Lucide's
actual dependency on Vue and Lucide shared helpers no longer points
back into the entry. Avoid disabling explicit chunk ownership globally:
[Rollup configuration](https://rollupjs.org/configuration-options/#output-manualchunks)
documents side-effect and dependency-order risks.

| Manifest metric (bytes) | Baseline | Runtime ownership only |
| --- | ---: | ---: |
| Largest JS | 823772 | 731432 |
| Static entry JS closure | 892938 | 893090 |
| Static entry gzip estimate | 275291 | 275995 |
| Static entry JS count | 2 | 3 |
| Manifest JS total | 11577175 | 11587665 |
| Manifest JS chunks | 1053 | 1054 |
| Rollup circular chunk warnings | 1 | 0 |
| Rollup circular re-export warnings | 0 | 0 |

The baseline manifest also contained a self-edge from the entry and
an entry/icons/entry cycle; the runtime-only candidate had neither.
A smaller individual file alone is not a startup improvement: the
static entry closure increased slightly with the split. The new
scripts/audit-frontend-bundle.mjs uses Vite manifest static imports,
deduplicates shared files, checks missing dependencies and traverses
disconnected chunks to detect back edges. Five Node tests passed.
It does not execute JavaScript, count runtime dynamic imports, or
measure network/compression at a server, CPU, CSS or LCP. See
[Vite manifest integration](https://vite.dev/guide/backend-integration).
To reproduce, from repo root with installed dependencies:

```sh
npm -w packages/frontend exec -- vite build --manifest --outDir /tmp/lajur-bundle-audit
node scripts/audit-frontend-bundle.mjs /tmp/lajur-bundle-audit
node --test scripts/audit-frontend-bundle.test.mjs
```

Approximate source-map segment attribution on baseline entry
(796382 mapped UTF-16 code units, 22314 unmapped): application 227022,
date-fns 87305, reka-ui 55374, Vue runtime-core 52893, vue-i18n 43436.
The generated translation registry accounts for about 54393 attributed
units; these are approximate source-map spans, not compressed bytes.
Do not force arbitrary vendor chunks merely to meet a 500 kB threshold.

Keep English and Indonesian date locales eager; defer the other eight
date-fns locale modules until selected. The same date-fns objects and
formatters are used; no change to financial calculations, default locale,
translation files or supported languages. Date locale and translation
chunks prepare before publishing the selected locale; a rejected date
import keeps the previous locale, reports the error, and does not persist
the failed choice. Latest selection wins locally. UI language handlers
only update selection and persist to the backend when preparation
succeeds. The settings handler also allows reselecting the current
language while another is pending. Existing translation fallback behavior
and backend best-effort persistence are retained; server-write ordering
is not a new guarantee. Startup keeps the existing fallback on
initialization error. Exclude the already statically loaded English
common JSON from the dynamic glob to remove redundant import reporting.
See [date-fns internationalization](https://github.com/date-fns/date-fns/blob/main/pkgs/core/docs/i18n.md)
and [Vite glob imports](https://vite.dev/guide/features.html#glob-import).
All ten actual locale exports were checked against the installed package.

Local 95/95 Vitest regressions passed twice across nine files,
including thirteen new cases (nine actual date locale and four locale
publication cases); five additional Node analyzer tests passed.
Initial typecheck caught incompatible named subpath declaration exports
despite runtime tests passing; use the actual supported default exports,
then final whole frontend typecheck and lint passed (2004 files, zero
warnings/errors; i18n keys OK). One initial extraction script stopped
on a source marker mismatch; completed the remaining changes explicitly
before testing. No CI weakening, visual redesign, live data, or deployment.

Final locale-deferred build passed in 66 seconds: largest JS 668819
bytes, static entry closure 830477 bytes (three JS files), independent
gzip estimate 263382 bytes, total manifest JS 11590100 bytes / 1063
chunks, total gzip estimate 3862717 bytes. No detected static manifest
back edges or Rollup circular chunk/re-export warnings. Versus baseline,
largest JS fell 18.81%, static entry bytes fell 7.00%, gzip estimate
fell 4.33%; total JS increased 0.11% due to deferred chunks and wrappers.
The remaining >500 kB warning is genuine and stays visible. Two VueUse
annotation warnings are outside application ownership; no suppression.
No actual browser latency, cache hit or backend performance improvement
is claimed from these byte counts. Full CI/browser regression mandatory.

## Transaction editor and balance trend ownership after #108

Baseline [f12be17](https://github.com/man612/Kasana/tree/f12be170cec065445ccdb3082839bb59b12015db)
contains merged #108; its candidate CI passed 20 jobs and Docs, and the
completed CI build showed zero circular chunk or circular re-export
warnings (largest JS 668.98 kB, gzip 205.30 kB).

Separate five stateful domains from the two large Vue components while
preserving their setup call order, template, scoped CSS, query keys,
watcher options and existing calculation helpers.

| New composable | Lines | New regression cases |
| --- | ---: | ---: |
| use-multi-account-editor.ts | 80 | 5 |
| use-original-amount-suggestion.ts | 72 | 4 |
| use-optional-field-removal.ts | 106 | 5 |
| use-balance-trend-spike-panel.ts | 116 | 2 |
| use-balance-trend-mini-animation.ts | 38 | 3 |

Transaction dialog falls from 2650 to 2474 lines; balance trend from
1652 to 1550 (physical lines excluding final newline). The five new
modules have explicit reactive inputs and return only the externally
used state/actions. The manual-edit predicate is a deferred getter,
because its computed value is initialized later in the original setup.
Do not eagerly evaluate that getter during setup.
Vue compiler-sfc comparison verified both templates and all scoped style
contents exactly equal to baseline. TypeScript scanner compared 39
original statement token sequences after extraction, ignoring whitespace,
comments and trailing delimiter commas, and normalizing the manual-edit
getter read only; all matched. This is evidence of mechanical
extraction, not a complete behavioral proof. Keep the original Vue
component scope for watchers, query observers, animation cleanup and
DOM ownership. See [Vue composables](https://vuejs.org/guide/reusability/composables.html).

New tests exercise empty/filled/linked payment legs, preserved noneditable
bank amounts, stale row updates, optional removal and cancellation,
pending-only attachment clearing, zero original amount, disabled forms,
actual Vue Query historical-rate boundary and late results, spike panel
date range/sort/deltas/ARIA/navigation, interpolated paths, reduced
motion and unmount frame cancellation. Network functions are mocked; no
live currency service, persistent storage or account data is used.
Local Vitest targeted regression: 42 active files, 519 passed, 33 legacy
skipped in the existing inactive suite; all 19 new cases passed.
Do not count the skipped cases as covered or delete the old suite.
The two parent files remain large, especially their markup and D3
rendering. Further extraction should respect DOM ownership, and needs
browser regression rather than a mechanical line-count target. No
financial formula, design token, dependency or deployment change.

Initial whole-frontend typecheck found the optionalFieldNames template binding missing from the new return object (six references). Restored it without editing the template; final whole-frontend typecheck and lint passed (2,014 files, zero warnings/errors, i18n keys OK), and the affected five regression cases passed again. Main push CI and Docs for #108 also completed successfully. Full candidate build and browser checks remain CI gates.

## Legacy transaction contracts after #109

Baseline [60fb92e](https://github.com/man612/Kasana/tree/60fb92e05935eda5205f4dab7f5bc767b83472fd)
contains merged #109; candidate run 47491644268 passed all 20 jobs and Docs.
The old 33-case skipped suite mounts the creation host with obsolete
edit props and selectors, assumes deletion without confirmation, and
contains inconsistent direction/sign expectations. Review every original
group against the current production boundaries rather than re-enable
it unmodified or remove it to improve a skip metric.

| Legacy group | Cases | Current coverage and remaining integration gap |
| --- | ---: | --- |
| Creation: income, expense, paired transfer, out-of-wallet | 4 | Active actual mutation/payload tests from #103; new transfer field visibility/disabled tests. Full creation through selectors and real server still not covered for every variant. |
| Update: direction change (2), amount/category (1), external metadata (2), same-currency promotion (1), cross-currency promotion (2), transfer to standalone (2), external promotion (2), external transfer to standalone (2) | 14 | Fourteen new actual Vue Query mutation cases, including both directions of same-currency promotion, assert IDs, amounts and omitted protected fields; eight new transfer-form cases check field rules. Existing type-selector and payload suites and edit-dismissal browser test cover separate parts. Full form prepopulation/type-toggle/selection integration still needs explicit browser coverage. |
| Deletion: manual expense/income/pair (3); external expense/income/pair directions (4); payment leg (1) | 8 | Active canDeleteTransaction policy matrix plus deletion mutation success/failure and backend deletion/Trash tests. New browser case exercises cancellation and confirmed deletion of a manual transaction. Other guarded UI cases are not asserted in a real browser by this batch. |
| Linking: manual expense/income (2), external expense/income (2), no unlink while creating pair (1) | 5 | Four existing actual mutation link cases; seven new mounted link-section cases assert opposite-direction filter, selected model, remove, link/unlink visibility and disabled actions. Transfer-form tests cover locked inputs. Nested picker/search is stubbed in this component test. |
| Unlink: action (1), no link action for saved pair (1) | 2 | Existing unlink mutation tests plus mounted link-section persisted-pair event/visibility tests. Actual confirmation and backend integration still separate. |

The current type selector does NOT forbid every saved transfer-to-standalone
conversion. The destination kind is locked on a live pair; multi-account
payment rows have their own type-lock policy. Preserve conversion payload
tests, not the mistaken assumption that all transfers are type-locked.
The old same-currency test intentionally supplied a different target
amount; assert the normalized destination equals the source. The old
transfer conversion test filled a negative amount, inconsistent with
current nonnegative form validation; use positive input with explicit
transaction direction. The old edit host no longer accepts transaction
or oppositeTransaction props; edit uses dialog-content via its edit host.
Do not assert the exact outdated DOM or raw payload format from the old
suite. Keep the legacy file until the remaining integration gaps are
covered or explicitly dispositioned; all 33 remain skipped in this batch.

Twenty-nine new active Vitest cases (14 mutation, 8 transfer-form, 7
mounted link component). First run: 44/44 across three files, including
15 existing mutation cases. Real Vue Query mutation logic and payload
builders are used with mocked network; component children representing
the responsive modal, candidate list and linked row are stubbed.
No live bank or user data. See [Vue Test Utils stubs](https://test-utils.vuejs.org/guide/advanced/stubs-shallow-mount)
and [Playwright best practices](https://playwright.dev/docs/best-practices).
New Chromium smoke case signs up on the isolated test stack, creates
a synthetic account/transaction, opens the actual edit form, verifies
cancel sends no DELETE, then confirms and checks one successful DELETE
and removal of the row. Existing smoke script discovers all kasana
specs; no workflow change. The new browser case requires real CI.
Correct Indonesian transaction deletion title/description to explain
the 30-day Trash recovery window, matching English and
TRANSACTION_TRASH_RETENTION_DAYS = 30. No retention/deletion logic change.

Fresh backend skip inventory: former 15 rate-limit unit skips were
replaced in #106. Remaining explicit backup concurrent-restore (empty
placeholder), demo signout/cascade cleanup, provider connection-sync and
sync-flow cooldown/status skips remain separate work. MS Money unit and
E2E suites also have fixture-availability conditional skips; do not
equate those with unconditional disabled behavior. Review actual fixture
availability and provider-retirement decision before claiming backend
skip debt closed.

The existing restore-queue.unit.ts already tests the same-user LockedError/no-enqueue guard and different-user isolation; the remaining backup skip is the HTTP/worker integration contract. Initial frontend typecheck caught partial account fixtures and the UserCurrencyModel currencyCode field; switched to typed ACCOUNTS and USER_CURRENCIES. Final three suites passed 44/44 again, whole frontend typecheck and lint passed (2,017 files, zero warnings/errors, i18n keys OK). Playwright --list successfully collected one new Chromium test; no local live browser run is claimed. #109 main push CI and Docs also completed successfully. The full candidate CI must verify the new browser case.

## Transaction browser persistence after #110

Baseline [220c434](https://github.com/man612/Kasana/tree/220c4344caa3f93ebfa406d8a75c347d5261f175)
contains merged #110. Candidate CI passed 4,571 frontend unit tests
(33 skipped) and all 71 Chromium smoke tests, including cancellation and
confirmed deletion. Add eight independent real-browser scenarios to the
existing disposable-stack smoke discovery:

- Four creation cases: expense, income, same-currency paired transfer,
  and outgoing out-of-wallet transfer. Use actual mobile amount,
  account, category and payment pickers. Assert persisted account IDs,
  direction, amount, category/payment (standalone), and shared transfer
  ID plus independent paired income row (paired transfer).
- Two edit cases switch existing manual income/expense in opposite
  directions, with amount and category changes, then query the real
  server for the same row ID and exactly one row on the account.
- Two existing-record linking cases exercise the real picker from each
  direction, assert submitted IDs, then reopen the grouped pair and
  unlink. Assert original row IDs, account IDs, directions and
  amounts are retained, and transfer IDs cleared.

Extend the already-green deletion browser case with API readback from
Trash, exact 30-day expiry, restore using the selected ID, and recovered
row visibility after reload. Restore is invoked through the API, not
the Trash page UI. Each scenario uses its own synthetic account session.

Preflight uses installed Playwright 1.60.0 and separate
e2e/tsconfig.json (ordinary frontend vue-tsc excludes e2e). It identified
one preexisting type error in automation-motion.spec.ts: direct
test.use reducedMotion was rejected by installed declarations. Use
page.emulateMedia({ reducedMotion: 'no-preference' }) before navigation,
preserving the intended animation assertions. See
[Playwright media emulation](https://playwright.dev/docs/api/class-page#page-emulate-media).
Full E2E typecheck and full frontend oxlint passed; Chromium collected
79 tests across 17 smoke files (eight more than baseline).
Collection/typecheck is not browser execution. Full disposable-stack
CI still required. Keep all 33 skipped historical cases pending actual
execution and explicit disposition of remaining external/guarded
and cross-currency integration gaps. No production financial code,
visual style, dependency or CI configuration change.

## PR #111 first browser CI correction

Run [47495065544](https://github.com/man612/Kasana/actions/runs/47495065544),
job 145596204774, produced 75 passed / 4 failed browser cases.
Two category selections saw two matching options when tree/search mode
remounted keyed rows. Wait for exactly one matching option using
Playwright's auto-retrying toHaveCount assertion, retaining the exact
persisted category-ID assertion. Do not arbitrarily choose a duplicate,
force-click, disable animations, add retries or extend global timeouts.
See [Playwright assertions](https://playwright.dev/docs/test-assertions).

Both linking directions reached the selected counterpart but submit was
reported aria-disabled. The presentation-only hasRequiredMissing
computed still demanded a destination account/portfolio although the
link UI intentionally hides those controls and submits the selected
existing transaction ID. Extract its existing completeness predicate
into hasMissingRequiredTransactionFields and recognize a linked
counterpart as the transfer destination. Preserve all other existing
checks, actual Vuelidate validation, mutation logic and server-side
authorization. Six added helper cases cover linking/removal, missing
source/amount, zero amount, explicit destination/out-of-wallet,
standalone categories and multi-account completeness. Assert the
actual browser submit becomes enabled before listening for the link
response. Local targeted Vitest: 115/115 across five files. No browser
pass claimed for the corrected candidate until CI runs.

Final local whole-frontend and E2E typechecks passed, frontend lint 2018 files zero warnings/errors with i18n keys OK, all eight modified smoke cases collected, docs and identity passed.

## Transaction legacy suite disposition after #111

Merged [2b85e46](https://github.com/man612/Kasana/tree/2b85e46883c274e863616fb1d12aabee2b489bb9).
The corrected #111 [CI](https://github.com/man612/Kasana/actions/runs/47496293861)
passed all 20 jobs and Docs, 4577 frontend unit tests (33 skipped),
3956 backend unit tests (zero skips), and 79/79 Chromium smoke cases.
Backend E2E shards passed 1193 + 1115 + 1080 + 1110 = 4498 tests,
with 31 skips and 7 todo. Update, deletion, linking and Trash guard
suites were explicitly present as PASS in those shard logs.

Retire the entire obsolete, already-inactive frontend index.test.ts
(33 expanded cases). Preserve its original source at the immutable
[pre-retirement revision](https://github.com/man612/Kasana/blob/2b85e46883c274e863616fb1d12aabee2b489bb9/packages/frontend/src/components/dialogs/manage-transaction/index.test.ts).
This is a contract disposition, not a claim that 33 previously skipped
tests ran or that every old DOM assertion has a one-to-one browser
replacement. The old suite mounted the creation host using obsolete
edit props, manipulated internal component state and expected deletion
without confirmation. Its stale direction/sign/payload assumptions are
superseded by the current contract. No active test is removed.

| Old scenario (source lines) | Count | Active replacement / accepted contract |
| --- | ---: | --- |
| Create expense/income (137), transfer (168), out-of-wallet (202) | 4 | transaction-persistence.spec.ts real browser creation/readback (four passing cases); transaction-mutation-boundaries.spec.ts and prepare-tx-creation-params.spec.ts. |
| Direction switching (243), amount/category (266) | 3 | Two real browser edit/readback cases (both directions and changed category/amount), mutation tests; old direction test clicked income in both cases, corrected to actual opposite direction. |
| External metadata edit (298) | 2 | Actual mutation cases omit protected bank fields; type-selector.test.ts and new mounted type-selector.spec.ts check permitted direction; helper isTxEditableAsManual and new amount-policy tests protect synced inputs. Date/payment template continues to use that same existing predicate. |
| Promote manual income to same-currency transfer (341) | 1 | Actual mutation cases both directions normalize destination amount; real browser paired creation, transfer-form.spec.ts and backend update-transaction.e2e.ts assert same-currency paired amounts. |
| Promote manual income/expense to cross-currency transfer (389) | 2 | Actual mutation cases preserve independent destination amount, transfer-form and validation suites cover visibility/required target amount; backend update tests verify cross-currency edits/refAmount and rejection of missing destination amount. |
| Manual transfer to income/expense (431) | 2 | Actual mutation tests assert selected row ID and omission of destination fields; prepopulateForm and prepare-tx-updation-params tests; backend update/transfer tests. Use nonnegative input and explicit direction, not the obsolete negative amount. |
| External expense/income to transfer (473) | 2 | Mutation tests preserve protected bank fields and manual counterpart amount; transfer-form account and target locks, new source amount rule, type selector; backend update-transaction.e2e.ts external-to-transfer/back contract. |
| External transfer to standalone (529) | 2 | Mutation tests both directions, prepopulateForm, existing transfer-form permission tests and new source/type permission checks; backend external transfer/back contract. |
| Manual expense/income/pair deletion (617) | 3 | canDeleteTransaction matrix, use-delete-transaction.spec.ts, real browser confirmation/cancellation/Trash restore; backend delete-transaction.e2e.ts deletes both legs from either direction. |
| Reject synced expense/income/pair directions and payment leg (627) | 5 | canDeleteTransaction tests all directions/payment main/leg; backend delete-transaction.e2e.ts and trash-guards.e2e.ts enforce guards independently. |
| Link manual expense/income (655) | 2 | Two passing real-browser link/unlink persistence scenarios, existing mutation/link-section tests and new amount lock checks. |
| Link external expense/income (706) | 2 | Actual link mutation cases and mounted link-section filter/selected-state tests; transfer-form locked inputs and new source amount lock checks; backend linking E2E. |
| No unlink while creating (757), unlink saved pair (783), no link for saved pair (795) | 3 | Passing real-browser manual link lifecycle, mounted link-section visibility/emits, unlink mutation success/failure, backend link/unlink tests. |
| **Total** | **33** | Retired stale suite; preserve current coverage across layers. |

Still distinct gaps: full-browser synced/external form permission
and cross-currency conversion flows, and every protected deletion
variant, have not been exercised end-to-end in the browser. Existing
lower-layer tests and server contracts cover those behaviors; do not
claim browser parity. They remain explicit follow-up coverage items,
not hidden in a dormant suite. See [Vue testing guidance](https://vuejs.org/guide/scaling-up/testing).

Extract the existing source amount disabled predicate into a tested
helper without changing the rules, using the same five inputs. Add
seven cases for standalone synced directions, expense/income transfer
source asymmetry, linked counterpart locks, out-of-wallet and planned
row editability. Add two mounted type selector cases that check disabled
opposite direction, allowed transfer event, and state after switching.
The existing editability predicate still governs date and payment method;
no permission policy, backend mutation or styling change.
Before deleting the obsolete file, targeted local Vitest passed
509 cases across 37 active files with exactly 33 skips in one file.

After retirement, the same 509 active cases passed across 37 files
with no skipped cases. Full frontend typecheck passed; full frontend
lint 2017 files, zero warnings/errors and i18n keys OK. Source grep
found no explicit skip/todo calls in frontend src after deletion; full
frontend test count and browser regression still require candidate CI.

Replace two existing backend balance-history TODO placeholders with
three active E2E cases: same-currency transfer 1000+500 -> 875+625,
and standalone expense/income promotion to paired transfer and back.
Assert both account currentBalance and the final history point against
independently specified values (900/600 or 1100/400); assert same
transaction IDs, counterpart direction/amount and cleared transfer
IDs after unlinking through update. The existing API contract retains
both standalone rows after conversion; do not assume reversal or
deletion of the opposite entry. No ledger production code changed.
Backend targeted lint passed. These three E2E cases have not run
locally because the complete isolated backend/database test stack is
not installed in this checkout. CI must run the full backend suite;
no pass or closure of the two TODOs is claimed before that run.

## Backend finance contract closure after #112

Baseline [8b8efb9](https://github.com/man612/Kasana/tree/8b8efb93bcf6a5dd07bb6812a401bd66a6dcc30e).
The [#112 candidate CI](https://github.com/man612/Kasana/actions/runs/47498001896)
passed 20 jobs and Docs, 4586 frontend tests (zero skips), 79 Chromium
tests, and 4501 backend E2E tests (31 skipped, 5 todo). All three
balance-history transfer tests passed. The 33-case legacy frontend
disposition is now merged and verified. Main push CI was still running
when this batch began; do not substitute candidate and main runs.

Resolve the five active backend TODOs with four new test cases and a
stronger existing case:

| Contract | Candidate change |
| --- | --- |
| Refund pagination | Real HTTP test creates four linked refunds across two accounts, sets tied timestamps, verifies exact ID ordering, filtered total, disjoint pages, repeat stability, empty page and unfiltered total. |
| Duplicate holding race | Submit two concurrent HTTP creation requests for the same portfolio/security, expect one 201 and one conflict, exactly one DB row with zero initial quantity/cost. |
| Price upload range | Retain both inclusive exchange-rate range boundaries (deduplicate the fixture if there is only one date), filter the immediately preceding and following days, assert counters and stored dates/prices. |
| Create security on upload | Strengthen existing provider-verified search result test: prove security absent before upload, persisted identity and matching price foreign key after upload. |
| Preserve existing price without override | Extend existing explicit-false case with omitted override (default false); assert original persisted price and duplicate counter. |

Refund query previously used LIMIT/OFFSET without ORDER BY. Add
createdAt DESC, id DESC to guarantee a unique ordering for an unchanged
result set, including ties. This is an intentional ordering decision:
most recently created refund links first, UUID tie-breaker. Does not
change refund amounts, filters, ownership, joins, or delete visibility.
Offset pagination still cannot guarantee a fixed snapshot across requests
while the underlying rows are inserted/deleted. See
[PostgreSQL LIMIT/OFFSET](https://www.postgresql.org/docs/16/queries-limit.html)
and [Sequelize query ordering](https://sequelize.org/docs/v6/core-concepts/model-querying-basics/).

Holding creation already runs in withTransaction, and addUserCurrencies
acquires pg_advisory_xact_lock per user before the duplicate lookup.
The Holdings composite primary key also protects uniqueness. Do not
add another lock or change the error handler preemptively; the actual
parallel HTTP case must verify the expected status/row behavior.
See [PostgreSQL transaction advisory locks](https://www.postgresql.org/docs/16/explicit-locking.html).
The test exercises concurrent requests, not a forced interleaving of
every possible execution schedule.

Local backend lint for all four changed TS files: zero warnings/errors,
after moving test-only helpers out of nested scopes and using
nonmutating array sorting. TypeScript transpileModule syntax checks
passed for four files (not a semantic typecheck). In the existing
isolated lab, execute the actual getRefundTransactions service with
Sequelize 6.37.8, synthetic models/associations and intercepted SQL:
filtered/unfiltered select SQL has correct user predicate, join type,
unique ORDER BY and LIMIT 2 OFFSET 2; count SQL has no pagination.
The timestamp-update fixture also generated the expected SET createdAt.
Delete visibility SQL and database execution were stubbed. This verifies
query construction, not PostgreSQL results. Full CI E2E/typecheck required.

Only remaining literal it.todo in backend src after this candidate is
inside the already-skipped provider transaction-sync suite. Do not
count the five active TODOs as passing until CI. Remaining skipped
backup restore, demo cleanup and provider sync cases remain open.
Potential additional price-upload edge cases (duplicate dates inside
one upload and PostgreSQL upsert inserted-count semantics) need separate
contract review; this batch does not change price calculations, schema
or bulk-write behavior. No new features, deployment, dependencies,
provider removal or visual changes.

## Manual security price calendar validation after #113

Baseline [d715d48](https://github.com/man612/Kasana/tree/d715d48cc96d46fd11c844394c38261943046f69).
The #113 candidate passed all 20 required checks, Docs and CodeQL;
backend E2E: 4505 passed, 31 skipped, no active TODO results.
Post-merge CI is separate.

The bulk price upload controller accepted any YYYY-MM-DD-shaped
string, including February 30. JavaScript date parsing can normalize
some impossible dates or produce Invalid Date, and the service creates
or retrieves a security before its range checks. Reuse the existing
strict calendar dateBound() validator at the HTTP boundary. Add E2E
coverage for invalid month and invalid leap/day values with a valid
price in the same payload, in both auto-filter modes; assert validation
failure, no new security and unchanged pricing count. This distinguishes
invalid input from valid dates outside the exchange-rate range.

References: [MDN Date.parse](https://developer.mozilla.org/en-US/docs/Web/JavaScript/Reference/Global_Objects/Date/parse),
[Zod ISO dates](https://zod.dev/api#iso-dates).
No changes to valid date ranges, time-zone normalization, pricing
calculations, duplicate policy or database schema. CI must verify the
new E2E tests; no local run claimed.

Separate findings: the no-override path checks existing dates before
bulkCreate (same-payload duplicates and concurrent inserts can collide
with the unique security/date index). The override path reads Sequelize
v6's upsert created flag, which is null on PostgreSQL, so new inserts
are reported as duplicates. See [Sequelize v6 Model.upsert](https://sequelize.org/api/v6/class/src/model.js~model#static-method-upsert)
and [PostgreSQL INSERT](https://www.postgresql.org/docs/16/sql-insert.html).
Resolve these in a separate contract-focused batch; do not silently
choose a duplicate-winner or atomicity policy.

## Override price-upload counters after #114

Baseline [aa328ab](https://github.com/man612/Kasana/tree/aa328ab9afc8ae2828a4e721d4f1923c0c75abd8).
The #114 candidate passed all required checks and was merged; verify
post-merge CI separately.

The Sequelize 6.37.8 PostgreSQL adapter explicitly returns null for
the upsert created flag. The previous counter therefore classified
every override write as a duplicate, even when the database inserted a
new row. The frontend reports this counter to the administrator.

Use the existing model's UUID default to generate a candidate ID
and compare it with the stored ID returned by the atomic upsert.
Explicit conflictFields identify (securityId, date). Explicit update
fields exclude the primary key and creation timestamp, preserving
existing row identity; Sequelize adds updatedAt as before. This uses
the actual returned row, not a preceding SELECT, so a competing
insert cannot turn a stale existence check into an incorrect count.
The generated UUID is assumed unique, as elsewhere in the application.
The PostgreSQL adapter's RETURNING behavior and field selection were
reviewed against the exact vendor source:
[Model.upsert](https://sequelize.org/api/v6/class/src/model.js~model#static-method-upsert),
[Sequelize v6.37.8 model](https://github.com/sequelize/sequelize/blob/v6.37.8/src/model.js),
[query interface](https://github.com/sequelize/sequelize/blob/v6.37.8/src/dialects/abstract/query-interface.js),
[PostgreSQL adapter](https://github.com/sequelize/sequelize/blob/v6.37.8/src/dialects/postgres/query.js),
and [PostgreSQL INSERT](https://www.postgresql.org/docs/16/sql-insert.html).

Extend the HTTP/database override test to prove the first write counts
as inserted, the second counts as a duplicate/update, and ID and
createdAt are preserved. Add same-request duplicate-date coverage
for the existing sequential override semantics (last write wins).
No change to the existing per-row partial-success behavior, date
normalization, prices, schema or no-override behavior. The no-override
bulk collision and timezone audit remain separate. CI must execute
these cases; no local test run claimed.

## G2.1c — subscription suggestion ownership after #118

Baseline [a706962](https://github.com/man612/Kasana/tree/a70696273c5b8216683e2e981299c99b99fcd5bc).
#118 canonical roadmap merged with all required checks passed.
#116/#117 were green on the preceding base and are being revalidated
after integrating that roadmap. Independent UI work can proceed without
changing the financial service or its tests.

Move the suggested-transaction dialog's four refs and three actions to
use-subscription-suggestions.ts. Preserve the existing load guard,
selection reset only after successful load, Set replacement, selected-ID
payload order, notification keys, invalidation callback and retry behavior.
Inputs are the existing reactive subscription ID, invalidation function,
notifications and translation function. The page keeps rendering and
dialog ownership; the extracted module is not a new global store.
Exact source comparison of everything after the closing script tag
matched: no template or CSS changes. Parent 1015 → 981 physical
lines (trailing whitespace trimmed); not a net source-line reduction.
The load/selection/link action bodies are mechanically moved, not
rewritten. Five regression cases mount a Vue setup with actual i18n
and mocked API boundary; no live account data. Test loading guard,
failed load/retry, selection identity, empty link guard and success/failure
invalidation/closing. No local execution claimed; CI required.

Existing behavior is preserved, including the lack of a separate
in-flight link-submit guard and the lack of cancellation when the route
changes during a request. These are review candidates, not newly fixed
behavior. Remaining G2.1c period-mutation, editing and presentation
boundaries stay open; no claim that all jumbo files are resolved.

## G2.1c — subscription period mutation ownership

Baseline [06725ea](https://github.com/man612/Kasana/tree/06725ea9133180610cc54ee7b85719c202b4f99a).
#119 on 8a99c24 passed all required checks before aligning with #120.
#120 UTC write anchor candidate passed 3960 backend unit and 4515 E2E
tests (31 E2E skips), including all four fresh-process timezone tests.
Post-merge main CI remains separate.

Move the existing skip/unlink/revert useMutation blocks, confirmation
target/description and combined busy state into a feature-local
useSubscriptionPeriodActions module. Preserve the mark-paid ref in
the parent, setup order, all callback bodies, translation keys, query
invalidation timing and exact template/style text. Parent 981 → 919
physical lines; the new module is 100 lines.
No new state store, financial rule, API call or visual change.

Ten regression cases use the actual Vue Query plugin and i18n with
mocked request functions. Verify pending, success, failure, query
invalidation callback, API error message, fallback translation and
distinct confirmation consequences. This is not a backend mutation
or full browser proof. No local execution claimed; CI required.
See [Vue composables](https://vuejs.org/guide/reusability/composables.html)
and [Vue Query mutations](https://tanstack.com/query/v5/docs/framework/vue/guides/mutations).
Remaining G2.1c editing and visual sections stay open.

## G2.1d — budget grid and plan control boundaries

Baseline [06725ea](https://github.com/man612/Kasana/tree/06725ea9133180610cc54ee7b85719c202b4f99a).
Independent of draft #119 and #121. #121 at 1616e9f ran all six tiny-price
characterizations successfully in synthetic PostgreSQL (Actions 47538587663,
shard 2 job 145731619336); below-half-unit rounds to zero and override can
replace 100 with zero. This is evidence, not an approved price policy.

Move grid section projection and existing collapse controls into
use-budget-grid-sections.ts, reusing groupLines, sumLineTotals and
useCollapsedGroups unchanged. Move add/edit line dialog state and
prefill action into use-budget-line-dialog.ts; current plan metadata
continues to override period metadata. Both extracted inputs are reactive.
No assignment, goal, archive mutation, period navigation, currency formatter
or shared helper change. Exact template/style comparison for both parents
matched. Grid 992 → 969 and plan 878 → 857 physical lines;
this is responsibility separation rather than net source deletion.
Eight focused cases cover grouping/order/empty/unknown groups, base-currency
amount totals, reactive replacement, plan-scoped collapse controls and
editor reset/prefill/metadata precedence. These are composable tests, not
physical mobile or Rupiah display verification. No local run claimed.
Remaining group/line mutations, selection drawer and reusable template
boundaries are retained for review; no claim G2.1d is complete.

## G2.1d — grid action and selection-panel ownership

Candidate c252d78 passed all 20 jobs in 47539899734; frontend job
145735725639 explicitly reports 4/4 grid section and 4/4 dialog tests.
Move group menu/delete and single/bulk archive dialog state/actions to
use-budget-grid-actions.ts, preserving existing useInvalidatingMutation
calls, guards, partial-success selection handling and query keys. Keep
suggestion flow, delete dialog internals and goal editor unchanged.
Move selection/drawer/panel state and totals projection to
use-budget-selection-panel.ts, retaining page DOM refs, Escape handler
and drawer-to-grid handoff. The watchers retain their existing flush
behavior; the same useLineSelection and financial helpers remain in use.
Both parent templates/styles compared byte-for-byte and match.
Grid 969 → 889 and plan 857 → 814 lines; this is not a net LOC target.
Nine focused tests cover menu routing, group pending/guard, single archive
failure/retry, bulk full/partial success, selection order and totals,
mobile drawer close/preview, overview and desktop transition. Real Vue Query
and i18n with mocked API; no local run or physical device validation.
Retain reusable row/card templates in the parent for now: scoped slots,
focus, event propagation, context menu and responsive overlay ownership
are coupled; browser/visual evidence required before extracting. No financial
policy, currency formatter, navigation or assignment/goal changes.

## G2.1e — Holdings table row ownership

Independent candidate from [06725ea](https://github.com/man612/Kasana/tree/06725ea9133180610cc54ee7b85719c202b4f99a), not from #122. Extract existing sort refs/toggle, closed expansion and visible row projection into use-holding-table-rows.ts. Existing groupHoldings and sortHoldings helpers remain unchanged. Currency conversion/formatting, PrecisionNumber, native/display price and value calculations, gains, delete/transaction actions, row expansion, scrolling and all template/style text remain identical. Parent 724 → 670 lines. Four focused reactive tests cover sort direction, pinning, tiny nonzero holding, closed rows, filter transitions and exact input decimal/currency preservation. No precision or sorting policy change: existing Number-based helper semantics (including mixed-currency comparison and ties) remain as before. Baseline 8b3bb689: Actions 47541775074 reported 20 successful jobs; Docs 47541775077 passed per handoff. Follow-up extracts action targets, transaction dialog state and delete confirmation/mutation into use-holding-table-actions.ts, retaining the existing Vue Query mutation, translated notifications, error context and matching row collapse. A synchronous in-flight guard supplements the existing pending-disabled confirmation to reject duplicate invocation. Five focused tests cover empty/changed selection, no-target and dismissed/reopened confirmation, success and matching expansion, failure and retry, and pending/duplicate calls. Template (including focus/form/empty-state bindings) and money-formatting block are byte-identical to the preceding candidate; no new formatter or currency policy. Actual browser focus/device acceptance remains open. No local test run; exact-head CI required. Keep independent of #122. #121 tiny price evidence is not approval of any new price policy.


G2.2a fixture correction: da50d34 Actions 47564997771 failed backend typecheck (job 145814772568, TS2322: mock transactionId string is not the branded RecordId); backend unit job 145814772656 was cancelled, not a test result. Correct the fixture via the canonical generateRandomRecordId helper and derive the Jest mock signature from the actual lookup adapter parameter type. Keep all six cases and their query assertions; no production changes. Fresh exact-head typecheck, unit execution and complete CI required.


## FIN-G0.1-B001 — integration candidate receipt

Task IDs: G0.1, G2.1c–e, G2.2a–b. Base: 06725ea9133180610cc54ee7b85719c202b4f99a.

- #119: 82b11467d18463f0b6bbea8ad4ea8aa0d28607de; individual required CI 20/20 and Docs PASS.
- #122: c429318fe5a68e01dfcc0018a53d33e0d34d5989; individual required CI 20/20 and Docs PASS.
- #123: 045f373f53ac520d43621c1d6980028b9911f71b; individual required CI 20/20 and Docs PASS.
- #124: 748f47951396abd5540358de63b09d639217ab90; individual required CI 20/20 and Docs PASS.
- #125: 8b254c68ea8579df32ab4bdb8c0b5e28a5483939; individual required CI 20/20 and Docs PASS.
- #126: d8b1d9a487dbe555126a18a8cdc4ad94a4b87fdd; individual required CI 20/20 and Docs PASS.

Retain every non-document changed blob exactly from the six candidate heads; reconcile register insertions and non-overlapping priorities edits without deleting historical evidence. #121 remains separate; #81 remains held. Combined candidate is not a maintenance-exit or merge authorization. Combined exact-head required checks, Docs, relevant unit/E2E/browser evidence, review and owner acceptance remain pending. Main exposes 20 required status checks; full protection details unavailable (403); source PR reviews empty at preparation. No local/physical device execution. Author: ChatGPT (repository integration), batch FIN-G0.1-B001.


## FIN-G0.1-B002 — budget pool opening-rate fixture (G1.2/G3.2)

Combined #127 a1e422f, Actions 47578509040 shard 2 job 145857453254 failed pool.e2e.ts: expected readyToAssign 0, got -1902.23; cash 3125 and inLines 6250 matched. Source test and cash service unchanged by six candidates. Prior #126 shard 2 job 145850871581 passed the same case. getPlanCash values foreign opening at poolFrom using exact/latest stored rate; the fixture pinned only deposit five days earlier and current dates, leaving epoch exposed to intervening stored rates. Pin the epoch to the same opening rate and include it in cleanup; preserve all expected values and production logic. This is a verified fixture isolation gap, not proof of an integration-caused regression. Fresh CI must confirm the correction; #127 remains unchanged. No local execution. Author: ChatGPT.


## FIN-G0.1-B002 — refund revalidation and rollback evidence (G1.2/G2.2b/G3.2)

Base 06725ea. Existing partial-refund E2E already covers concurrent shares, amount/split/type/currency/transfer revalidation and failed replacement. Strengthen its two existing rollback cases to assert original link identity and flags, failed note/amount rollback, account balances and no residual transfer leg; add one synthetic legacy over-allocation case (direct fixture-only link update), showing metadata-only edit is accepted but a relevant amount edit fails and leaves the link, note and balance intact. This exercises the actual HTTP/updateTransaction/withTransaction consumer, not only the extracted predicate. No production code, policy, Money or ACL changes. Existing concurrency tests retained; no redundant duplicate tests. Exact-head E2E and full CI required; no local execution. Author: ChatGPT.


## FIN-G0.1-B002 — cross-user transfer ownership persistence (G1.2/G3.2)

Base 06725ea. Existing household cross-user transfer E2E covers creation ownership and balances, denial, membership break and both deletion directions. Strengthen denied unshared destination case to verify source/destination balances and no persisted transaction on either account, with destination observations authenticated as its owner. Extend destination-side deletion mirror to verify both original balances are restored. Existing status and identity assertions retained; no production or policy changes. No local execution; exact-head E2E/full CI required. Author: ChatGPT.

## FIN-G0.1-B003 — combined integration receipt

Base 06725ea9133180610cc54ee7b85719c202b4f99a; previous integration a1e422ff2148b7dde7f20c43011dcb7bf9703e6b. Actions 47578509040 completed 19/20, shard 2 FAIL; Docs 47578509062 PASS and mobile smoke 145857326486 PASS. Retain all 32 original non-document source blobs (rechecked SHA equality) and both reconciled documents; all substantive source-added lines remain present. Add exact test blobs from #128 0125b5c35d8eb0a0b79f83d7f41cc457a6b64897 (Actions 47579372234, Docs 47579372268), #129 b4b9d02a531f32a080ce1a45f3ddf3da5a12d5ae (47579457952, Docs 47579457881), #130 71ecbcf0305ffd5ac76443551c76dd798918b2bd (47579557275, Docs 47579557328). Each isolated run has 20/20 successful jobs and Docs PASS. All three test paths are unchanged between main and the prior integration; append their independent documentation verbatim. No additional production logic changes, expectation weakening, policy change or local test claim. Combined exact-head CI and owner review remain required; protection settings not established; no merge/deploy authorization. G0–G6 gates remain open. Author: ChatGPT / Gen3.


## FIN-G0.1-B003 — independent restore and demo cleanup evidence (G3.2)

Base 06725ea9133180610cc54ee7b85719c202b4f99a, separate from the in-flight combined #127 head. Prior combined shard 2 job 145857453254 skipped the restore concurrency placeholder; shard 3 job 145857453284 skipped two demo cleanup cases. Restore already has mocked enqueue-guard unit coverage. Replace the empty skipped E2E with a deterministic waiting-job HTTP case: pause only the Jest-namespaced worker, submit a valid synthetic archive, assert the second same-user request returns 423/locked with no new job or pointer replacement, resume in finally and drain accepted jobs. This proves rejection when a prior job is observable, not simultaneous enqueue atomicity: getJobs and enqueue are separate operations, so a true concurrent submission race and running-window coverage remain open. No lock or queue production changes.

Demo cascade skip used lowercase unquoted accounts/transactions SQL although actual model table names are Accounts/Transactions. Replace with model counts before and after direct cleanup, cover categories and both real ba_user/ba_account records; clear mock session and restore cookies in finally. Add direct regular-user role guard evidence. The signout-hook skip remains: mocked better-auth does not run real session hooks or create real ba_session rows. No claim that all demo-owned tables, real signout, or auth cleanup failure paths are proven. Synthetic fixtures only, no production behavior changes, no local test execution. Exact full CI and Docs required. Author: ChatGPT / Gen3.

## FIN-G0.1-B004 — combined closure evidence (G0.1/G3.2, test-level G1.2/G4.2)

Prior integration #127 3603275199f01e977fb37b8a0eada465befb5cde: Actions 47584995813 all 20 jobs PASS, Docs 47584995824 PASS. Explicit logs: shard 2 145877934890 pool and restore rollback PASS; shard 4 145877934902 refund legacy edit and rollback PASS; shard 3 145877934878 cross-user transfers PASS. E2E 4516 passed / 31 skipped / 0 todo; frontend 4633, backend unit 3985, mobile smoke 79 passed. #131 624241aada1d63a835a17a0490d387658438b924 Actions 47585250652 all 20 PASS, Docs 47585250581 PASS; job 145878756204 queued restore 423 explicitly PASS, 145878756232 demo cascade and regular role guard explicitly PASS. Preserve the prior 35 non-doc blobs, priorities and historical register; bring both exact #131 E2E blobs and append its receipt. Source PRs #119/#122–126/#128–131 are represented in the integration candidate only, not merged, closed or retired; owner disposition after exact combined evidence. #121/#65/#81/#83 held separately.

Residual tests in this batch: use existing restore-queue mocked callback harness for failed enqueue pointer rollback, denied lock acquisition (no restore or release), failed restore cause and owned lock release, and foreign-user job/pointer denial without lock release. Directly exercise createSessionHooks.delete.after with mocked model/cleanup/logger for demo dispatch, missing/regular user exclusion and cleanup error reporting. This does not emulate better-auth signout or real session deletion. The mock signout returns a cookie response and never invokes the deletion hook; retain its E2E skip until an isolated real-auth harness exists. After carrying #131, expected E2E skip disposition: 25 inherited provider transaction-sync suite cases, 3 provider cooldown/status cases (G4.3 held), 1 real demo signout (G4.2); no active TODO in prior integration logs. Fresh CI must confirm exact counts. True simultaneous enqueue remains open: getJobs and enqueue are separate, and failed enqueue unconditionally deletes the pointer (potential cross-request race). Worker lock acquisition uses Redis SET NX, release uses owned Lua comparison; mocked worker callback tests do not prove real concurrent worker scheduling, atomic enqueue, distributed lock recovery, or HTTP signout. No production, policy, scanner, CI configuration or main changes. No local execution. Exact combined full CI and owner review required. Author: ChatGPT / Gen3.


## FIN-G3-B005 — frozen integration, runtime evidence and residual contracts

Frozen review #127 7ae7619cc90c2fc1e3e6f15a542785736254c939, main 06725ea9133180610cc54ee7b85719c202b4f99a. Actions 47587637966 20/20 PASS, Docs 47587637919 PASS. E2E 4519 PASS / 29 skipped; unit 3993, frontend 4633, browser 79 PASS. Source PRs #119/#122–126/#128–131 represented, awaiting owner disposition; no merge/close or protection changes. Old CI not rerun. Separate stacked development branch based on the frozen candidate, not independently mergeable to main without prior candidate review.

G3.1 baseline from timestamp span of actual B004 job logs (not billed runner minutes): browser 145886320743 458.7s, shard 4 145886455387 431.9s, shard 2 145886455283 376.3s, shard 1 145886455307 372.2s, shard 3 145886455358 298.8s, frontend tests 145886455308 164.4s, frontend build 145886455345 110.7s, backend unit 145886455331 105.5s, prepare 145886320833 21.8s. Observed browser start to last shard finish about 460s; two parallel critical paths. Browser shell started 00:25:28Z, stack healthy 00:28:33Z, Playwright started 00:29:33Z, 79 done 00:32:49Z. Production frontend build log largest JS 668.93 kB / 205.26 kB gzip, lazy 449.85 / 149.63 kB; host frontend build 668.98 / 205.31 kB. Prior historical manifest static closure 830477 bytes / 263382 gzip; B004 did not emit its manifest closure, so not a measured current closure. Add phase timing and served HTML entry/modulepreload raw/gzip estimates to existing disposable smoke (not a full manifest traversal or actual network timing). No performance savings claimed; no check removal, cost/billing not available.

G3.2/G4.2: preserve all queued restore and demo cleanup E2E assertions. Add an actual overlapping HTTP restore test using a separate pg connection to hold a Users row lock until worker reaches wiping with the real Redis lock; second request must return 423/baseCurrencyChangeInProgress, pointer unchanged, first completes and persisted account/transaction/user identity survives. Also race two actual Redis SET NX acquisitions, assert one wins and stale release cannot drop winner. This is not proof of simultaneous enqueue atomicity; the check-then-enqueue and unconditional pointer deletion race remain open. No production queue change. Extend existing GitHub-hosted disposable stack only with demo enablement and real HTTP signout evidence, using read-only DB observations for the created synthetic identities: demo session/app/auth and owned rows removed; regular session removed but identity/data unchanged and re-login succeeds. Jest Better Auth signout skip remains until actual CI evidence can be accepted as its replacement; no mock changed. No public/demo production configuration change, no operator stack access.

G2.3: history and drivers buildDegraded functions had identical omission/truthiness semantics (empty warning arrays omitted, absent object when neither). Share a generic warning envelope builder without touching report types, FX, Money, sorting or queries. Four unit cases preserve both independent warning fields and omission/reference semantics. This is a small meaningful clone at the wire-contract edge, not a reduction in financial computation or all 745 pairs. Exact CI and actual runtime evidence required. No local E2E run. #121/#65/#81/#83 remain separate. Author: ChatGPT / Gen3.


## FIN-G3-B006 — recover disposable frontend canonical route probe

B005 #132 7e4175339cbb7217d16848444075b834fb4c1c50, Actions 47590466640 final 19/20, Docs 47590466616 PASS. Actual failed smoke job 145895398850: backend build 57s, frontend build 123s, stack-ready 73s; at 01:01:08Z Node fetch rejected unexpected redirect, and nginx access log explicitly recorded GET / HTTP/1.1 302 from node. Exact nginx.conf uses absolute_redirect off and location = / { return 302 /dashboard; }; old logs did not capture Location. Failure was before HTML asset metrics, auth/signout or Playwright execution, not proof of an auth regression. Fixture-only recovery: manual unauthenticated GET / with exact 302 and literal /dashboard assertion (no arbitrary Location logging or following), then independent strict GET /dashboard and HTML content-type assertion. All auth/data/assets keep redirect:error, origin is fixed, no production/proxy/policy or assertion removal. Actual redirect header and runtime evidence must be confirmed on new CI.

Preserve B005 backend evidence: shard 2 job 145895500221 explicitly executed queued 423 (510ms), overlapping real worker 423 (479ms), concurrent Redis acquisition/owner release (135ms), 1130 PASS / 3 skipped. Shard 1 145895500179 net-worth-history PASS; shard 4 145895500148 net-worth-drivers PASS; shard 3 145895500102 demo cascade and regular guard PASS. Four shards total 4521 PASS / 29 skipped. Unit 145895500120: 3997 PASS incl valuation warning builder, restore queue and session hooks. No simultaneous enqueue atomicity claim. #127 remains frozen at 7ae7619cc90c2fc1e3e6f15a542785736254c939, main unchanged; no repeat of old exact CI. New exact full CI required. No merge, close, deploy, security/provider disposition changes. Author: ChatGPT / Gen3.


## FIN-G3-B007 — session-scoped disposable signout evidence

B006 exact #132 26e93009a789b0311ba7954bf3b5e66ef7c5e3bf Actions 47592809276 19/20, Docs 47592809288 PASS. Smoke 145902844151 explicitly verified GET / 302 /dashboard; served entry/preload assets 668933 + 92489 + 69169 = 830591 bytes, independent gzip 205253 + 36292 + 21848 = 263393 bytes. Backend build 66s, frontend build 130s, readiness 80s. Real demo signout and all owned/auth row deletion passed; regular snapshot unchanged. Regular signout HTTP 200 and cookie-clear assertion passed, but pollSnapshot at line 164 timed out waiting for all regular sessions to be zero. Playwright and install phases not run. Old log did not expose counts or individual session IDs, so no production regression or empirically proven remaining-session cause claimed.

Exact lockfile better-auth 1.7.27; upstream tag v1.7.27 source packages/better-auth/src/api/routes/sign-up.ts lines 228–233, 442–459 creates a session when autoSignIn is not disabled and verification not required; sign-in.ts 617–620 creates another; sign-out.ts 78–100 deletes the current signed cookie token only; db/internal-adapter.ts 945–994 scopes deletion by token. App config/auth.ts sets requireEmailVerification to isEmailEnabled, does not disable autoSignIn, persists sessions; services/email/index.ts derives enablement from RESEND_API_KEY (not configured in disposable .env.example). App session-hooks.ts only cascades demo-user deletion. Previous fixture discarded the signup session cookie then explicitly logged in and expected zero sessions after one signout. Source-supported likely mismatch, not yet observed exact session rows in old run. B007 retains both real cookies and records filtered counts and existence booleans at signup, before signout, after explicit login signout, after both signouts and after relogin. Assert exactly one signup session, two distinct owned sessions, deletion of the exact signed-out row and continued usability of the other session via authoritative get-session (disableCookieCache/disableRefresh), then explicitly sign out the remaining signup session and retain zero-session and unchanged owned-row count/identity invariants; re-login same identity and compare all counts. No auth/data policy change, mock, skipped case, increased timeout, or disclosure of credentials/session identifiers/financial contents. Timeout emits only filtered counts. Actual two-session hypothesis and all assertions await new exact CI; if session deletion is disproven, stop for product policy review.

B006 backend job 145902952818 explicitly executed queued 423 (530ms), overlapping active worker 423 (536ms), concurrent Redis acquisition and owner release (188ms), 1130 PASS / 3 skipped; demo 145902952892, history 145902952872, drivers 145902952827 PASS; total E2E 4521 PASS / 29 skipped. Unit 145902953013: 3997 PASS incl valuation builder. No simultaneous enqueue atomicity claim. #127 frozen; no merge/deploy or additional candidate. Author: ChatGPT / Gen3.


## FIN-G3-B008 — frozen green closure and defensive residual tests

#127 stays at 7ae7619cc90c2fc1e3e6f15a542785736254c939; #132 frozen 2d2889bad493196700aef82deab34707dbdfb925, Actions 47595543506 20/20, Docs 47595543503 PASS. Smoke 145911543748 verified canonical redirect, real demo deletion and scoped regular session transitions 1→2→1→0→1, 79 Playwright PASS. Regular fixture one account, 80 categories, zero transactions before/after; no claim of nonempty transaction persistence or all-device signout. Shard 2 145911634583 queued 423 (531ms), active worker 423 (669ms), concurrent Redis ownership (183ms) PASS. Shards 145911634571/583/594/625: 4521 PASS / 29 skips; 145911634584 3997 unit PASS; frontend 145911634602 4633 PASS. Valuation helper, history and drivers explicitly executed. No status-only rerun; owner acceptance remains open.

Skip disposition from exact B007 logs: one obsolete demo HTTP signout skip in demo.e2e.ts is replaced by stronger required disposable real-auth evidence (actual app/auth/session and nonempty demo-owned rows removed; regular control preserved). Remove only this skipped body in descendant, leave reference to mandatory harness. Shard 2 three Monobank cooldown/status cases (4-hour cooldown, Redis status lifecycle, QUEUED→SYNCING→COMPLETED) and shard 4 25 inherited provider transaction-sync suite cases remain held G4.3, unchanged; expected 28 E2E skips after replacement, not a passing result yet. Zero skipped unit/frontend cases in reported totals; no claim of exhaustive static TODO inventory. Additional real regular financial persistence fixture now seeds a nonempty transaction and compares account balance and transaction id/account/category/amount/type in memory after demo cleanup, each signout and relogin; log only booleans and counts. Repeated demo cleanup of already-deleted identity must be a no-op (same real service E2E). Four new restore queue unit cases: normal retry after enqueue failure, independent concurrent users preserve pointer/job association, completed status without visible summary remains running until summary appears in both projections, missing/expired pointer idle without writes. Unit seam only; no same-user simultaneous enqueue reproduction, no security bypass testing. Actual same-user enqueue atomicity and pointer ownership during rollback remain open because queue lookup/pointer/submit are separate operations. Distributed worker recovery also remains open; avoid production behavior changes without agreed atomicity/idempotency contract and queue retention semantics. No live targets, no provider edits or #121/#65/#81/#83 disposition change.

Comparable phase measurements from exact smoke logs B005 145895398850 / B006 145902844151 / B007 145911543748: backend image 57/66/68s, frontend 123/130/130s, readiness 73/80/80s. B006 and B007 same entry/preload raw 830591 bytes; independent gzip 263393→263408 (+15 bytes), not network transfer; B007 npm ci 31s, Chromium install 27s, 79 Playwright tests elapsed ~258s (B004 79 tests ~196s, runner variation and different source; not performance regression proof). B007 shard 1/2/3/4 log spans ~340/319/329/417s, frontend ~162s, unit ~113s. No measured optimization; preserve required checks. Actual billing, full manifest closure and physical-device latency unverified. New descendant requires exact CI; no local execution claimed. Author: ChatGPT / Gen3.


## FIN-G5-B009 — transaction calendar overlay seam (G5.1/G5.2)

Frozen #127 7ae7619cc90c2fc1e3e6f15a542785736254c939, #132 2d2889bad493196700aef82deab34707dbdfb925, #133 82f55ce3939ee768e767239cd2f7afb09a83fa40. #133 exact Actions 47598009072 20/20, Docs 47598009184 PASS. Smoke 145919457268: real demo and regular signout, nonempty regular financial persistence at all four stages, 79 browser PASS; entry 830591 raw / 263387 gzip estimate, readiness 79s. Unit 145919591776 4001 PASS incl restore queue; demo shard 145919591814 1083 PASS and zero skips including cascade/repeated cleanup. Obsolete mock skip replaced by mandatory real evidence; 28 provider skips held. Same-user enqueue atomicity and distributed recovery remain open. No status-only rerun or owner acceptance.

Actual overlay consumer trace (exact #133): manage-transaction/index.vue uses uiMobile <=767 (window-breakpoints.ts), desktop Reka Dialog and mobile Vaul Drawer, adaptive-height + intrinsic-height-motion; dirty/saving dismissal belongs to host, ResponsiveAlertDialog is separate centered confirmation via Reka AlertDialog, not a bottom sheet. date-field.vue uses Dialog.DialogContent with intrinsic-height-motion, centered max-h 90dvh, internal scroll, explicit Cancel/Save; Calendar.vue uses a raised nested Dialog for month/year navigation, open-auto-focus targets title and saveMonth only moves calendar viewport, does not commit transaction date. DialogContent.vue and DrawerContent.vue use overlay-layer.vue (stack order and exit pointer suppression, not focus trap itself); Reka/Vaul own modal focus/escape, DrawerContent has frame focus fallback and keyboard viewport adaptation. Drawer.vue uses nested root only for nested drawers, disables background scaling and uses handle-only on mobile. Date and month use dialog, not nested drawer.

CSS ownership: main.ts imports styles/global.css in retained order. theme-bridge.css aliases --color-dialog to --dialog and defines z-dialog 50, z-over-dialog/notifications 51, z-app-lock 100. theme-tokens.css owns actual light/dark dialog values; OverlayLayer adds order over dialog/notification level. overlay-motion.css owns scrim opacity (70% dialog / 52% nested), blur and calendar-day motion/reduced-transparency, not focus scope. motion-core.css owns shared fast/normal/slow 140/210/320ms and reduced-motion CSS clamp to 0.01ms; Calendar.vue uses usePreferredReducedMotion for year scroll; animate-dialog-height.ts skips animation on reduced motion. base-density.css matches 768px wider breakpoint. Local wrapper classes own sizing and layout; AlertDialogContent has scoped confirmation animation. No token value, CSS import order, copy, IDR formatting, production state, animation or component ownership changed.

Existing actual PASS job 145919457268: modal-backdrop.spec.ts verifies one backdrop tap only closes top layer, no background click, date-trigger focus return, dirty form retained; transaction-sheet-motion.spec.ts verifies 320px footer and calendar month/year state and mocked native time picker; transaction-edit-dismissal.spec.ts verifies saving/failed draft Escape guard; automation-motion.spec.ts verifies normal motion and draft discard. Missing keyboard nested month focus/wrap, Escape/focus return between both date layers, abandoned month choice, narrow geometry and reduced-motion on same flow. B009 adds two targeted cases in existing IDR mobile spec at 320x568, one no-preference and one reduced. Assert title focus, enabled Tab wrap/Shift+Tab, bounded picker/last footer, actual media/computed durations <=0.02ms for reduced, unsaved month choice cancellation, reset on reopen, single-layer Escape and focus return, unchanged draft date, no unexpected alert. No existing tests removed, no production edits. Browser emulation only; physical iOS/Android touch keyboard, Safari/Firefox, assistive technology, other overlay families, dark theme and user acceptance remain NOT RUN. Existing focus and CSS assertions are not compliance or device acceptance. Local focused execution NOT RUN (no Docker/checkout in current runtime); existing required disposable full CI executes new focused cases along with old suite, expected 81 tests not an actual pass. Author: ChatGPT / Gen3.


## FIN-G5-B010 — deterministic live-date fixture recovery

#134 B009 exact 1cc687c999085b5392c1e1b83f4f86dc18ad0abc Actions 47600747494 final 19/20; Docs 47600747509 PASS. Mobile 145928153431 ran 81 tests: 80 PASS, one no-preference 320px nested calendar failure at transaction-sheet-motion.spec.ts:245, expected 6 Des 2026 · 10:02:15 WIB, actual 10:02:27 WIB, repeated intermediate second ticks. Reduced-motion variant PASS. Earlier focus, keyboard, geometry, Escape, month reset and return assertions in normal case reached final date assertion; not evidence of a runtime focus or calendar defect. Source exact: transaction-time-label.vue uses useIntervalFn(tick, 1000) with visibility/in-view/live guard; label uses now when live, props.value otherwise. manage-transaction/dialog-content.vue derives usesLiveTransactionTime for untouched nonplanned create without time prefill, passes live-on-open, commits onDateUpdate only on emitted date and resolves live date at submit. date-field.vue snapshots new Date on live open; saveDialogDate emits only on valid changed explicit save. Calendar navigation only changes viewport, not transaction date.

B010 fixture-only change: locked Playwright 1.60.0 documentation docs/src/clock.md and server/clock.ts tag v1.60.0 confirm setFixedTime fixes Date.now/new Date while ordinary timers continue; no pauseAt, timer fast-forward, disabled CSS or changed production clock. Both variants set exact 2026-11-23T05:11:15Z before navigation (existing spec uses same date, Asia/Jakarta). Assert complete known date/time, retain full originalDate equality and all previous assertions; after returning to sheet and no alert, change fixed time to 05:12:27Z and assert exact updated live label, distinguishing cancellation from accidental commit of same timestamp. No regex, timeout, skip, production behavior, motion or token change. Focused local minimal synthetic browser probe (Python Playwright + installed Chromium, not Lajur stack): unfixed interval changed captured timestamp PASS; fixed Date stayed identical across real 160ms Web Animation (observed ~166ms) and requestAnimationFrame PASS; second fixed Date reflected by real interval PASS. Exact application browser/required CI on new commit NOT RUN at authoring; no checkout/Docker locally. #127/#132/#133 remain frozen. No merge/deploy/G7/G8 or additional candidate. Author: ChatGPT / Gen3.


## FIN-G5-B011 — real-clock, explicit-date overlay fixture

#134 B010 ed990d6ac8abf9a2af6b7c283c8e281a9e36305a Actions 47603010547 19/20, Docs 47603010544 PASS. Smoke 145935288186 ran 79 prior tests PASS, both added cases failed at line 160 because date dialog was not found after tap. B009 had opened the same dialog in both variants; its normal variant reached final live timestamp assertion. No app event trace establishing the exact suppressed handler. Source: lockfile Vue/runtime-dom 3.5.46, upstream vuejs/core v3.5.46 packages/runtime-dom/src/modules/events.ts lines 88–115, 149–150 attaches listener with Date.now and suppresses a previously timestamped event when _vts <= attached. Vaul 0.4.1 also uses wall time for gesture guards (controls.ts 258–268); not established as the cause of this tap. Focused Chromium real-touch probe using the exact timestamp-guard logic with parent/child listeners: real clock both handlers called; fixed clock child called, parent suppressed with equal timestamps; 2/2 PASS. This is a minimal mechanism reproduction, not application event-path proof. No production change.

B011 removes both new cases' global fixed-time overrides; old 79 tests untouched. In each real-clock 320x568 variant, match the untouched live label against whole actual WIB timestamps within two seconds of browser sample and require a strictly later matching second. Real tap opens date dialog; capture browser time immediately before tap and after dialog visible, independently verify opening minute within this interval. Navigate one month back using existing header arrow, tap the 15th by full v-calendar 3.1.2 date id and in-month class (upstream src/utils/page.ts and Calendar/CalendarDay.vue). Save the changed date via existing real UI, assert complete expected past date and HH:mm:ss (seconds must belong to the measured opening interval; source DateField preserves opening seconds for unchanged minute). Capture exact full committed label; fill note to ensure dirty draft. Reopen date, test unchanged original month, title focus, Tab/Shift+Tab, geometry, reduced-motion CSS, alternative month cancellation/reset, top-only Escape, both focus returns, exact committed date/time and dirty note preserved, no unexpected alert. No fixed clock, synthetic native picker, timeout/regex relaxation, test skip, CSS/policy/source edits or new candidate. Focused app/browser test NOT RUN locally (no app checkout/Docker); full disposable required CI pending at authoring. Physical device and screen-reader acceptance remain NOT RUN. #127/#132/#133 frozen; owner priority G1/G2 after recovery. Author: ChatGPT / Gen3.


## FIN-G1-G2-B012 — explicit refund update reconciliation (G1.2/G2.2b)

Frozen baseline #134 exact 27c5fe9302e94f03ecb68733036e7d13a9d78cde Actions 47605509608 20/20, Docs 47605509621 PASS; smoke 145943076862 both 320px nested calendar cases and all 81 PASS. #127/#132/#133 stay frozen. Existing refund integration coverage on this exact baseline: controller update suite 145943166547, partial-refund-links/create-single-refund/refund-links/splits-refunds suites 145943166554, partial-refund-netting/restore/trash cases 145943166550, transfer linkage guards 145943166552 PASS. Prior #126 predicate and #129/#130 rollback/ownership tests unchanged, not new work.

Production delta: services/transactions/update-transaction/update-transaction.ts delegates the old inline unlink/relink closures to new refund-reconciliation.ts. Explicit typed unchanged/clear/replace disposition, with original/refund direction and typed link arguments. Same caller userId, getRefunds query, pre-update Promise.all unlink, base update and sequential post-update create calls; original direction preserves previous split and omitted share, explicit null and Money.zero stay distinct; refund direction uses target fields as supplied, null split normalized to undefined. Omitted/empty arrays are unchanged; null clears only when previous refundLinked flag is true. Parent authorization and both-fields ValidationError, Money conversions, transfer/split/tag/subscription/payment steps, touchesRefundState/validateRefundLinks, transaction scope and failure propagation remain unchanged. No financial policy change; previous shares use same model instances and mapping is pure. No new transaction wrapper or concurrent relink. No specific product defect claimed. Existing DB transaction rollback is an integration contract, not proven by mocks.

New refund-reconciliation.unit.ts covers write disposition (six no-op input/flag cases, both null clear directions), exact link inputs with omitted/null/zero Money and split preservation, no early creation, sequential relink with original failure propagation and unlink failure propagation. Mocked service-level behavior only; HTTP rejects zero share, not changed. Full application Jest and database cases NOT RUN at authoring; focused local check if available and exact required CI still required. Existing all-provider skips/atomic restore enqueue/distributed recovery remain deferred; G1/G2 remain open for subsequent financial/mutation boundaries. No schema, provider, UI, merge or deploy changes. Author: ChatGPT / Gen3.

Additional B012 integration cases in services/tx-refunds/partial-refund-links.e2e.ts: both directions edit 40→100 and link share 75 in one request (cannot fit old amount); assert both persisted amounts and flags, exact share/pair, independently balanced same-account expense/income, then empty-array metadata edit keeps existing link id and balance. These complement the existing rollback and ownership cases; no assertions or old suites removed. New E2E cases NOT RUN locally; exact CI required.

Focused local differential check PASS 260/260: Node 22.16 and TypeScript transpileModule execute the extracted helper (local git hash-object exactly 1dfa124e0c36f1fd4ea5e414cef2b3bef723d6f2) and old/new write-phase excerpts with synthetic refund/model I/O. Compare calls, complete arguments including null/undefined and zero/decimal sentinel identities, ordering, resulting flags/row, and same error propagation across both input directions, flags, prior rows present/absent, read/unlink/base-write/relink failures. Assert relink only after base write and at most one in progress. Synthetic mechanism check, not real Money arithmetic, Jest, DB transaction/rollback, or full typecheck; those required exact CI results remain pending. No local repository checkout or Docker. Author: ChatGPT / Gen3.


## FIN-G1-G2-B013 — recover refund reconciliation verification (G1.2/G2.2b)

B012 #135 exact 732d58a60e6e757b86e2d52d63e3454d3ecab1f6 Actions 47608355153 completed 17 success, 2 failure, 1 cancelled; Docs 47608355101 PASS. Typecheck 145952179418 rejected plain strings in branded RecordId fixtures; unit 145952179434 cancelled. E2E shard 4 job 145952179493 failed only the new refund-direction empty-array metadata request (422 versus expected 200); original direction passed. Mobile 145952073721 passed all 81. Prior synthetic probe did not check branded IDs or HTTP validation.

Exact parent #134 and B012 schemas.ts blob 7b3904d822a9897ead38a91b832197db430d923a is identical: refundedByTxIds array is nullish without a minimum; refundsTargets array is .min(1).nullish(). Existing validateRequest returns 422 with response.code, message and Zod issues before invoking the controller handler. B013 uses generateRandomRecordId() for stable fixture/expected IDs, retains all 12 service unit cases including both empty-array no-ops, null/undefined/Money.zero and sequential failures. Both HTTP directions retain 40→100, share 75, flags, pair and independent balance checks. Refund-side [] now asserts 422 and the structured too_small array issue (minimum 1, body.refundsTargets), unchanged complete fetched transaction rows, link rows and balance, followed by a 200 metadata-only edit omitting the target field. Original-side [] still requires 200; both successful edits must preserve the exact link id, pair/share, flags and balance. No production source, schema, controller, Money, authorization, transaction boundaries, existing rollback/ownership tests or UI changes. Source-based contract verification only; actual focused typecheck, Jest and PostgreSQL E2E NOT RUN locally (no checkout/dependencies or disposable DB); exact required CI on recovery commit is pending at authoring. #127/#132/#133/#134 frozen; G1/G2 remain open. No merge, deployment, new PR or status-only rerun.


## FIN-G1-G2-B014 — first security creation concurrency (G1.1)

#135 B013 exact 9168f94abdf865d0c20c0c33fc7c92e8e247af5f Actions 47611284044 20/20, Docs 47611284053 PASS, typecheck 145961443202, unit 145961443305, shard 4 145961443279 and mobile 145961312100 successful. #127/#132/#133/#134/#135 frozen; main remains 06725ea9133180610cc54ee7b85719c202b4f99a. Candidates only, no merge or owner acceptance.

Source gap: securities-manage.ts reads existing identities then bulk-creates missing verified results. Migration 20260522000000-coingecko-crypto-support.ts enforces unique providerName/providerSymbol, not the non-crypto canonical symbol/currency identity. Concurrent first requests can therefore collide on the provider index or create two cross-provider rows. Existing #116 tests deliberately pre-create the security and do not exercise this seam. Acquire sorted, deduplicated transaction-scoped PostgreSQL advisory locks only for missing verified supported identities; re-read after acquisition before the unchanged validation/refresh/create loop. Existing withTransaction/CLS owns commit and rollback; PostgreSQL default READ COMMITTED gives a new statement snapshot. No catches, suppressed constraint errors, new schema, price/provider changes, or alternate authorization. Locks coordinate this shared search-write service, not all possible independent SQL writers; unrelated unique violations still propagate. No universal deadlock guarantee or alternate isolation-level claim.

Six new disposable cases: concurrent first-ever uploads in both override modes and synthetic cross-provider canonical identity, with exact counters, one security and one UTC price row; outer transaction rollback followed by verified retry (new ID, one persisted price); direct service numeric-overflow failure for both price modes, preserving existing row ID/timestamps and exact price strings. The latter tests the real database failure boundary, not HTTP validation already covered by #117. Existing no-override single INSERT is atomic for pricing rows; override intentionally uses sequential independently committed upserts, and documented partial-success remains unchanged. Security creation is a separate committed phase of standalone upload; changing that or whole-upload atomicity requires an explicit policy decision. No historical FX date or #121 tiny-price disposition change. No local full checkout/dependencies/PostgreSQL/Docker, so actual typecheck, Jest and database tests NOT RUN at authoring; required exact CI pending. Parallel HTTP calls exercise concurrency but do not force a specific interleaving. References: https://www.postgresql.org/docs/16/explicit-locking.html and https://www.postgresql.org/docs/16/transaction-iso.html.


## FIN-G1-G2-B015 — transaction balance lifecycle boundary (G2.2a/G1.2)

Frozen #136 cd96f8ec442ceb3ad719c63689d1199609af1b68: Actions push 47612640231 20/20, Docs 47612640230 PASS; shard 2 job 145965657752 confirmed all six first-creation/rollback/partial-write cases, 1136 passed / 3 skipped. #127/#132/#133/#134/#135/#136 remain draft candidates, not merged.

Extract balance lifecycle from transactions.model.ts to transactions-balance-hooks.ts; keep decorated static hook registration, names, order and public applyRestoredBalance in the model. Consolidate equivalent create/planned-to-real effects and destroy/real-to-planned withdrawals. Preserve system versus provider gate, previous-account/new-account choice, removedTransactionId for ledger boundary, raw-cent relevance check and existing in-place Money conversion, old/new account update order, historical projection and lazy loan recompute (including planned branch's early return), group capture after withdrawal and vehicle/loan/group after-destroy ordering. No transaction wrapper added, no auth, association, schema or serializer change. Existing model guard and group/vehicle implementations retained. The module uses a type-only Transactions import; actual application startup and typecheck remain required.

Adjacent concrete defect: update HTTP schema explicitly allows zero, service distinguishes undefined from Money.zero, and balance account delta reverses the old amount. Balances.handleTransactionChange previously skipped reversing the old historical contribution when the new signed refAmount was zero and account/date/type were unchanged. Identity-rate same-base history deliberately skips spot re-pinning, so old history could survive despite currentBalance being corrected. Expand only the reversal predicate to include nonzero originalAmount; retain original nonzero path and all other conditions, order and Money arithmetic. No new zero admission or rounding policy, no historical data repair. Four new real DB/HTTP contract cases: same-base income and expense with omitted amount, explicit zero, reapply, exact row identities/decimal cents and historical cascade; combined planned flip/account move followed by confirm/trash/restore; outer transaction failure after scoped zero update, hard deletion and group dissolution, then exact balance/history, amounts and membership rollback. Existing tests retained. Local complete checkout/deps/Docker/PostgreSQL unavailable; focused actual typecheck/Jest/DB NOT RUN, required CI pending. No claim that all G1/G2 contracts are accepted. No provider/FX/tiny-price/partial-success changes.


## FIN-G1-G2-B016 — payment association write boundary (G2.2a/G1.2)

Frozen #137 99925996551adb9156c202cfb98b928173d34d9e Actions 47615389387 20/20, Docs 47615389352 PASS, shard 1 145974349319 four B015 cases passed, 1200/1200. #127/#132/#133/#134/#135/#136/#137 remain draft candidates, not merged.

Move the existing create/link/copy row-write primitives and their private field, currency, tag and account helpers from sync-payment-legs.ts into payment-leg-row-writes.ts. The public syncPaymentLegs and syncLegsOfMains exports, withTransaction scope, main-account ownership guard, current/desired shape checks, linked snapshot and row-lock predicate, removal order, link order, persisted reread before copy, and sequential create order are unchanged. No new locks, no provider or financial policy changes. The shared entrypoint serves create, update, bulk main sync, tags and other existing consumers; no new direct calls from unauthorized paths. Separate explicit tag replacement from create/update into replace-explicit-transaction-tags.ts: preserve caller-owned lookup, rejection of duplicate/foreign IDs, $set, event timing, create omission/empty no-op, update omission no-op and null/empty clear. Bulk tag add/remove/replace, payee defaults and tag endpoints have distinct scopes/errors/events and stay unchanged. No change to split/refund/transfer, association schema, stored amount/FX or serializer.

Three new disposable database/HTTP cases: late foreign account after removing linked and created legs, linking another existing row, copying metadata and creating one valid new row; compare persisted rows, balance/history, junctions before and after rejection, retry and verify new/kept/removed identities, restored snapshot, exact cents, tags and payment parts. Two explicit clear cases null/[] cover duplicate/foreign tag rejection on both create and update, omission, unchanged financial rows and snapshot, synchronized tags. Existing tests retained. Source move verified structurally; no local checkout/dependencies/PostgreSQL, actual typecheck/Jest/DB NOT RUN, required exact CI pending. No claim of concurrency serialization, global association authority or event side-effect rollback; existing event bus behavior is intentionally preserved. Residual: other transaction model/transfer and import-write boundaries, product decisions and G1/G2 owner acceptance remain open.

## FIN-G1-G2-B017 — paired transfer mutation boundary (G1.2/G2.2a)

Frozen #138 37e2489525a4f811c81d6bd184471970123e18a3: Actions 47619850421 20/20, Docs 47619850451 PASS, typecheck 145988342855 PASS, shard 3 145988342972 all three B016 regressions passed, 1086/1086. Eight draft candidates #127/#132/#133/#134/#135/#136/#137/#138 remain unmerged; cumulative comparison to main 06725ea9133180610cc54ee7b85719c202b4f99a: 35 ahead/0 behind, 60 files.

Extract pair update/unlink/classification/dispatch to transfer-pair-mutation.ts, called after the authorized base-row update and before existing association writes in the same outer transaction. Both update and unlink now use one private opposite-row lookup and per-side authorization gate; preserve creator-independent lookup, null ID no-query, missing non-null update 404 versus unlink tolerance, per-row creator write key, old/new base snapshot handling, existing create/link functions, return tuple ordering, destination validation, Money arithmetic, explicit zero/undefined, and FX calculation as-is. No additional lock or wrapper. Shared metadata clearing uses the same function for both moved legs. No source correction to cross-owner ref-currency/category semantics or unusual type-changing linked rows: those require a separate evidence-backed contract decision; no historical repair or schema changes. This is a source boundary refactor, not a claim of complete transfer integrity.

Two new disposable DB/API cases verify same-base opposite move, exact cents and identities, implicit zero, reapply and unlink without balance/history change; cross-owner linked pair rejects an inaccessible opposite during update and unlink with persisted row and balance/history rollback, then allows an authorized note edit preserving both creators and values. Existing suites unchanged. B017 patch prepared against exact #138; real npm ci/typecheck, focused lint/format, E2E and full CI NOT RUN in author environment. Apollo must validate from locked checkout before any branch publication. Keep all old refs frozen and assess cumulative review scope; import write/undo, remaining cross-owner/edge semantics, concurrency and owner acceptance remain open.

Cloud preflight: moving the direct model query outside its existing allowlisted file raised the transaction boundary lint rule. Use the established findTransactions API with the same transferId and full result policy, preserving planned and balance-adjustment rows and the separate per-side write authorization. No lint exception is added.

## FIN-G1-G2-B018 — atomic account bootstrap and undo journal (G1.2/G2.2b)

Frozen #139 d5b54a8f0ccc2e691bc43baeaf13f7d449de06c7 on #138 37e2489525a4f811c81d6bd184471970123e18a3: Actions 47624911155 20/20. Nine unmerged draft candidates; comparison to main 06725ea9133180610cc54ee7b85719c202b4f99a: 36 ahead/0 behind, 62 files. Not owner acceptance.

Confirmed source gap: createAccountsIfNeeded committed new accounts before the separate openImportBatch transaction. A batch-row or effect insertion failure left the accounts without an undo journal, contrary to the existing import-batch-record contract. Replace it with createAccountsAndOpenImportBatch in CSV, Wallet, MS Money, OFX and YNAB; keep pre-insert existing-account validation, the same ordered creation loop, actual inserted account IDs and all importer-specific currency, FX date, name, category and initial-balance callbacks. Account inserts and batch/effect writes share the existing CLS transaction. Return the exact committed batch ID for reconciliation. Statement import creates no accounts and stays unchanged. A linked-only run still opens its batch; YNAB always-create and CSV default-account fallback retain their prior meaning. No transaction spans the row loop, balance reconciliation or progress. The partial-success contract, row stamps, pairing, protected fields, permission checks, API/queue and undo implementation are unchanged.

Five proposed DB/API regressions: duplicate batch key preserves original accounts/effects and rolls back new accounts; duplicate effect composite key rolls back new accounts plus batch, retries cleanly and undoes effect-only batch idempotently; foreign mapping fails before any creation; synthetic foreign-account effect causes late undo rejection and rollback of rows, pair unlink, balances/history and journal, then succeeds after removing only the invalid fixture; fresh IDR owner CSV import with explicit target and fractional cents, foreign undo no-op, owner undo preserving later manual row and reversing exactly recorded opening-balance absorb, retry no-op. Existing tests retained. Actual npm ci/typecheck, focused lint/format, DB/CI NOT RUN in author environment. Patch only, Apollo mandatory locked prepush verification. Residual: per-row partial failure, planned-confirmation undo policy, post-commit account cleanup, queue concurrency/worker recovery, external-pair authority and cross-currency semantics remain separate; no broader policy or owner acceptance inferred.

## FIN-GEN5-147-GREEN-NEXT — Trends period keyboard ownership (G2.1f/G5.2)

Frozen cumulative draft #147 `d4fd2c359162b68030314c5351728ffd52e11b9f` (parent #144 `283aae504f5f54fe701e01da71770dc08954d985`): Actions 47672761688, 20/20 jobs; Chromium 146155476573, 85/85. Named passes: G2.1c ignores a real preview released after SPA navigation and books the active period once (4.1s); a current failed preview requires explicit confirmation and keeps keyboard dismissal usable (3.3s); G2.1d mobile budget selection preserves group identity, IDR totals and drawer selection without writes (5.6s); G2.1e sorts holding rows, retains expansion and deletes only the explicitly confirmed target (5.1s). #145 `81377ac309768bbac5b38fc5945f3003f0a7f8e5` and #146 `704f8e06098478d9257bdeffcb03b0f21abfc491` frozen; Vehicle 1280px transient prior failure not reproduced on exact #146 rerun, no causal fix claimed. Cumulative candidate evidence, not final main, physical-device, screen-reader or owner acceptance. Main last verified `06725ea9133180610cc54ee7b85719c202b4f99a`.

Review remaining large UI candidates: provider integration details held by G4.3; retain already reviewed transaction/balance/subscription/budget/holdings templates rather than re-splitting for counts. In annual-overview monthly-comparison-chart.vue the D3 single bars and both stacked-segment shapes have pointer-only readout/period activation. The parent updates selectedPeriod, the same range drives the read-only TransactionsCard; no financial calculation changes are needed. Keep the D3 geometry, filters, date bucketing, formatting, pointer/touch handlers, API, and chart data orchestration together. Bind the existing nonzero rendered shapes to named keyboard buttons with localized period/category/metric/amount/action, visible focus using existing ring token, anchored readout on keyboard focus, Escape dismissal without selection, Enter/Space activation with repeat suppression, and focus preservation by granularity/period/category identity on synchronous D3 redraw (SVG fallback if identity disappears). No zero-height phantom tab stops. Keyboard stacked focus does not start hover dimming motion. No new localization keys, visual redesign, or shared primitive changes.

Two new disposable Chromium cases seed IDR expenses in explicit months, cover single and stacked shapes, verify accessible period/amount, focus/readout/outline, Tab and Shift+Tab, Escape without selection, Space and Enter select exact UTC month, actual transaction rows, DOM replacement on viewport resize and focus identity, zero transaction writes. Local browser/full app execution NOT RUN (no checkout/dependencies/Docker; remote devices offline). Candidate CI pending, expected 87 tests if inventory unchanged; source evidence is not a pass. Remaining: touch and hybrid-device behavior, physical/screen-reader validation, zero-data readout/accessibility review, other chart families and remaining G2.1f/G5.2 scope; no compliance or final design authorization. No P002, main merge, deploy, or owner-held choices.

### FIN-148-STACKED-FOCUS-146166524453 — semantic redraw recovery

#148 exact `068814212f634a0bbd7fb7d9cb82de197c6a156f`: Actions 47676208822, 19/20 jobs; Chromium 146166524453, 86 passed / 1 failed. Single-bar case passed. Stacked case reached the correct September transaction list, but the final focus assertion failed; the logged replacement was a visible September aggregate rect with key [monthly,2026-09-01,null]. Source trace: selecting September shortens chartWindow; keepPreviousData retains old bars until new monthly data arrives; the new window excludes October and the second category, so D3 switches stacked segments to aggregate bars. The exact category key cannot match, and the previous fallback focuses the SVG. The actual old activeElement was not captured; the SVG fallback is a source inference, not measured DOM evidence. No browser trace artifact available in the run's artifact listing.

Recovery: keep original category/action key and add an independent range key derived from the actual toPeriod from/to values. Snapshot only the chart-owned focused action before synchronous SVG removal. After redraw, prefer the exact key within the same date range, then the first visible action for that range (all such actions select the same period), otherwise retain SVG fallback; restore only while focus is on body, not if another control has taken focus. No changes to financial values, selection dates, keyboard or pointer handlers, shared components, workflows or data mutation. Strengthen both existing browser cases with exact category-to-aggregate key and range assertions, retained focus/readout, external Filters focus across actual node replacement, and ordinary pointer selection of a synthetic August expense; retain previous assertions and zero writes. Expected cumulative count remains 87. Local Node synthetic focus decision probe 8/8 (simulated SVG/activeElement, not a real browser); attempted local Chromium probe twice but neither produced a result (launch/hang). No local full app/browser execution. Exact cumulative CI required; no next residual started until recovery passes. #144–#147 frozen; no P002, merge or deploy.

## FIN-148-GREEN-RESIDUAL — cumulative chart keyboard readout (G2.1f/G5.2)

Frozen #148 `aae627d7c799a19a2dcd23b40b5656b9d7dbb552`: Actions 47678936756 20/20, Docs 47678936748 PASS, isolated browser job 146175185559 87/87 (3.6m). Named PASS: single bars expose keyboard period selection and keep focus across redraw (2.7s); stacked segments expose keyboard period selection and keep focus across redraw (2.1s); both Subscription preview cases (3.5s/1.9s), Holdings targeted delete (3.8s), and Budget mobile selection (4.8s). This closes the measured semantic redraw recovery on the cumulative review stack, not main, device/screen-reader or owner acceptance. #144–#148 frozen.

Remaining source review: cumulative-chart.vue is a separate chart from the period-selection bars. Its existing hover rectangles expose selected/previous running totals only via mouse events; no keyboard equivalent. Retain paired-line geometry, axes, data, month labels, backend calculation and chart tooltip positioning. Use the same paired readout for pointer and focus, chronological focus targets with read-only image semantics and existing localized labels/currency formatting (including zero), existing ring token, Escape dismissal without selecting a date, and restore the same month-position/label identity across SVG redraw only when focus was chart-owned and removal left focus on body. Preserve dismissed state across redraw; no synthetic click action, no shared primitive or finance policy changes. Redraw also refreshes accessible labels on locale changes. Month-position identity is relative to the displayed comparison range, not an absolute date.

One new disposable Chromium case seeds real IDR transactions in two annual windows and asserts independently expected September totals 12345/7000 and October 35801/15000, zero-valued first month, keyboard entry/Tab/Shift+Tab, visible outline, readout, Escape with focus retained through actual node replacement, external Filters focus not reclaimed, pointer hover parity, unchanged selected-period state and zero transaction writes. No local complete app checkout/dependencies/disposable database stack; full browser execution NOT RUN locally. Exact cumulative CI required; expected 88 browser cases, not a pass. Remaining: physical-device and screen-reader validation, additional chart families and broader G2.1f/G5.2, owner acceptance and G6.1 exit. No P002, merge, deploy or held choices.

## FIN-GEN6-RESUME-149 — restore admission ownership (G3.2/G4.2)

Frozen #149 `434dfa5e155873cae0999fa89691dc24f2f38ac6` (parent #148 `aae627d7c799a19a2dcd23b40b5656b9d7dbb552`): exact pull_request Actions 47681918618, 20/20 jobs; Docs 47681918623 PASS; Chromium job 146184706477 88/88 (3.6m), named cumulative keyboard paired readout without selecting a period PASS (1.9s). Actual main `06725ea9133180610cc54ee7b85719c202b4f99a`; #149 latest PR at selection and draft. Candidate evidence only, not main integration or device/screen-reader/owner acceptance.

Higher-priority residual from B004: restore enqueue checks getJobs then writes the last-job pointer and enqueues independently. Two simultaneous same-user submissions can both pass, and an unowned DEL on failure can clear a newer pointer. Serialize admission with a separate per-user Redis SET NX lease (5-minute crash-recovery TTL); keep active/waiting/delayed lookup inside it, random job IDs, pre-enqueue pointer, same 423 locked response and existing worker write lock. Atomic compare-and-delete for both pointer rollback and admission release; release on lookup failure, rejection, success or enqueue error; log cleanup errors without masking the original outcome. No change to preflight, queue scaffold, restore transaction, authorization, lock-guarded routes, SSE, financial policy or existing status shapes. The TTL is an operational choice, not a guarantee against a submitter resuming after lease expiry (including prolonged Redis outage); distributed fencing, ambiguous queue acknowledgements and worker crash/recovery remain separate residuals.

Two new focused mocked unit cases control overlap before the first queue lookup completes and verify failed lookup releases without pointer mutation. Existing rollback and isolation assertions retained at the new owned Redis operation boundary. One new actual disposable HTTP/Redis/BullMQ/PostgreSQL case pauses only the test worker, concurrently submits two backups, asserts one 200/one 423, one real in-flight job and matching pointer, drains, checks exact seeded account balance and transaction identity/amount, then successfully retries after terminal completion. HTTP overlap alone does not force a particular interleaving; the unit test supplies the deterministic pre-lookup-completion seam. Local checkout/dependencies/PostgreSQL unavailable; real suite NOT RUN locally, exact cumulative CI required. No merge, deploy, P002 or owner-held changes.

## FIN-150-GREEN-READY — reconcile rejected restore enqueue acknowledgement (G3.2/G4.2)

Frozen #150 `de863edee167cba7934f3ad496fd99f1b8cdb2c2` on #149 `434dfa5e155873cae0999fa89691dc24f2f38ac6`: Actions 47691533213 20/20, Docs 47691533231 PASS, Chromium 146214915427 88/88 (3.6m); backend unit 146215073422 4015/4015 incl both new admission cases; shard 2 146215073476 1189 passed / 3 skipped, actual restore-backup.e2e.ts PASS incl concurrent HTTP admission (815ms). Main `06725ea9133180610cc54ee7b85719c202b4f99a`, #150 latest draft at selection. These establish the measured admission contracts only, not expired leases, ambiguous acknowledgements or crash recovery.

Source trace: shared createImportJobQueue.enqueue awaits the BullMQ add using the generated jobId inside withQueuePublishSpan; queued SSE emit is already best-effort after add. Queue connection uses maxRetriesPerRequest null; separate application Redis client uses maxRetriesPerRequest 3 and test key prefix. A thrown enqueue is not sufficient to distinguish an accepted job from an absent one. In #150 the catch always deletes its owned pointer even if the job is already persisted. Local extracted queueBackupRestore function probe with mocked queue/Redis and actual TypeScript transpilation: baseline 2/4 (committed and lookup-unavailable cases fail), candidate 4/4 (committed, absent, foreign, lookup-unavailable); not the repository suite or a live network fault.

On enqueue rejection only, read exact generated job id. If its owner matches, preserve pointer and return existing accepted id without another enqueue; if lookup rejects, preserve pointer and propagate original error; if no owned job found, retain owned rollback and original error. If pointer write fails before enqueue, skip reconciliation and retain original cleanup. Existing admission lease finally, worker write lock, preflight, queue scaffold, API status/authorization and restore transaction unchanged. No extra SSE publication; polling resolves the accepted job. Four new focused mock tests exercise these branches. New disposable HTTP/Redis/BullMQ/PostgreSQL case calls actual Queue.add then injects a one-time rejected acknowledgement while worker is paused; assert one committed job, successful response for its exact id, matching queued and terminal pointer and preserved account/transaction data. Drain real job even when assertion fails. This is deterministic fault injection at the add return boundary, not a real connection-partition test. Local actual Jest/DB suites NOT RUN; exact cumulative CI required.

Unproven: late commit after a successful absent lookup, unresolved/reconnecting lookup (queue client retries), expired admission lease, crash before/after pointer publication, worker fencing across processes, real transport failure and distributed recovery. No automatic retry, new policy, production change, P002, merge or deploy. Physical-device, screen-reader and owner acceptance remain separate.

## FIN-151-GREEN-NEXT — isolate stalled non-import job journal effects (G1.2/G3.2/G4.2)

Frozen #151 `8927c33a02824c2448d321769207b528921d1794` on #150 `de863edee167cba7934f3ad496fd99f1b8cdb2c2`: Actions 47694222231 20/20, Docs 47694222227 PASS; Chromium 146223398386 88/88 (3.5m), unit 146223517594 4019/4019; shard 2 146223517544 1190 passed / 3 skipped incl committed restore recovered after injected acknowledgement rejection (646ms). Other shards 146223517536/590/546: 1157/1086/1114 passed, 25 skips in shard 4, cumulative backend E2E 4547 passed / 28 skipped. Frontend 146223517549 4695/4695 (376 suites). Expanded Knip 146223517571 remains 24 files, 36 exports, 7 types, 2 enum members, 1 hint; backend 146223517575 PASS with no findings printed. Smoke phase evidence: backend build 38s, frontend 91s, readiness 59s, dependency install 16s, Chromium install 36s, served entry/modulepreload 830623 raw bytes / 263411 independent gzip estimate. Not network transfer, controlled latency or causal optimization. Main `06725ea9133180610cc54ee7b85719c202b4f99a`; latest PR #151 at selection. Previous restore limits remain, no real partition/lease-expiry/late-commit proof.

Independent concrete financial contract: createImportJobQueue's stalled failure listener marks all unfinished ImportBatches of the job's user finished. Six CSV/Wallet/MS Money/OFX/statement/YNAB queue consumers are importers, but backup restore and import-batch delete also use this scaffold without opening import records. A stalled non-import job could therefore make an unrelated running import undoable before its final balance reconciliation. Existing delete service refuses young unfinished journals (3-hour cutoff). Restrict only the shared listener's journal write with an explicit finishInterruptedImportBatches option, default true for existing import consumers, false in the two non-import consumers. Preserve existing importer behavior, error translation, logging, SSE, poll shapes, worker locks, queue admission, undo policy and financial computations. Deterministic extracted JS listener probe with mocked model/SSE: baseline non-import writes 1 journal update and emits 1 notification (FAIL); candidate writes 0, emits 1 (PASS). This is not live DB or full Jest execution.

Add focused shared listener unit regression for disabled journal update with unchanged interrupted notification; retain existing default-import journal update and ordinary failure assertions. Add disposable DB/HTTP integration case: real CSV rows and opening-balance effects, synthetic unfinished journal, verify undo 423; real paused queue fixtures for restore and unrelated delete, inject the existing failed event with stalled reason, await any observed actual model-update promises, assert no journal update, remove fixture jobs before resuming. Verify unfinished journal, exact row IDs, both balances and 423 remain, then explicitly finish synthetic journal and verify normal undo/reversal. This is deterministic listener-event injection against real queues/database, not actual worker stall or process-crash execution. Full actual suites NOT RUN locally; exact cumulative CI required.

Remaining: existing importer-side broad user-scoped stalled finalization (multiple simultaneous imports or a live stalled importer), delete worker live-lock ownership, legacy three-hour cutoff policy, physical/device/screen-reader and owner acceptance. No new policy, provider change, P002, main merge or deploy.

## FIN-152-GREEN-NEXT — protect a live import-batch delete lock (G1.2/G3.2/G4.2)

Frozen #152 `6550ca8ac20e02f812ddaea878c4e5fad890f0a8` atop #151 `8927c33a02824c2448d321769207b528921d1794`: Actions 47697492805 20/20, Docs 47697492779 PASS, Chromium 146233705960 88/88 (3.6m), backend unit 146233880999 4020/4020, including stalled non-import notification without journal write (2ms). Actual shard 4 job 146233881031: new unfinished-import protection regression PASS (1167ms), 1115 passed / 25 skipped; shards 1/2/3 146233880984/981/1008: 1157/1190/1086 passed, 3 skips in shard 2. Total E2E 4548 passed / 28 skipped. Injected event is not real crash proof. Main `06725ea9133180610cc54ee7b85719c202b4f99a`; #152 latest draft at selection.

Concrete independent worker-lock gap: delete-batch-queue's status path reads the latest user pointer and shared getImportProgress. A failed/missing snapshot calls owned Redis release even while the processor holds that same job id and is still deleting/reversing inside a DB transaction. Lua compare-and-delete only protects a *different* lock owner, not a premature release by the same id. The restore path already keeps a process-local set for this reason. Match the local ownership boundary in batch delete: add after successful acquisition, remove after the processor's finally releases, skip orphan reconciliation while that exact id is locally running. Keep status response shapes, other-owner protection, acquisition, heartbeat, import journal, thresholds, transaction, error mapping and normal undo unchanged.

Focused extracted status-body JS probe with mocked Redis/progress and local ownership: baseline 5/7 (failed and missing while locally live incorrectly release); candidate 7/7; non-live terminal/missing still reconcile, queued/running do not release. Not full Jest/DB execution. One new disposable real-worker/Redis/PostgreSQL regression pins the actual ImportBatches row with a separate connection, directly enqueues a small real batch (existing 1001-row HTTP threshold coverage unchanged), verifies exact active job id/Redis owner, injects failed then missing *poll snapshots* without mutating queue state, checks owner retained and guarded HTTP write still 423, then releases blocker and verifies normal completed undo, original balances, no batch rows. Terminal poll subsequently reconciles a synthetic orphan owned by same completed id but preserves a different owner; writes resume. No actual crash, queue lock loss, partition or full local integration run claimed; cumulative CI pending.

Process-local only: a different process cannot see this set; real distributed liveness/fencing, TTL expiry, importer-side exact journal identity and legacy cutoff remain open. No new policy, P002, merge, deployment or owner-gate changes.

### FIN-153-TYPECHECK-146242918044 — same-draft test typing recovery

#153 initial `fc8cf80bcd6106749a9d058dc42d5a1b65f8b995` atop frozen #152 `6550ca8ac20e02f812ddaea878c4e5fad890f0a8`: Actions 47700368739 completed 18 success, typecheck 146242918044 FAILED, unit 146242918035 cancelled; Docs 47700368657 PASS. Actual shard 4 146242918130 PASS: live-lock regression (624ms), 1116 passed / 25 skipped; Chromium 146242797080 88/88 (3.5m). These are initial-head results, not a green candidate.

TS2339 at delete-batch.e2e.ts:641:24: the account test helper declares non-raw Express Response (server response, no body property) but returns the Supertest-backed makeRequest response. Replace only the guarded POST with existing typed makeRequest<ErrorResponse>, same /accounts URL, default buildAccountPayload, same 423 and exact nested error code; all lock, status, balance, cleanup and normal undo assertions unchanged. No casts, suppressions, global helper/production edits, or CI changes. Isolated strict tsc 5.8.3 structural reproduction of helper signatures: initial TS2339, corrected PASS; not the repository typecheck. No local checkout/dependencies/Redis/Postgres/Docker; both remote devices offline. Actual corrected-head focused E2E and package typecheck not run locally; full exact CI required. Old head evidence retained, no duplicate PR. Non-force descendant only after current head/base/main and latest PR ownership rechecked. No merge/deploy/P002/owner gate changes.

## OWNER-FRESH-20261207-FIN — scope decision (7 December 2026)

See [pre-release data policy](PRE-RELEASE-DATA-POLICY.md). #153 frozen
`b9fa414a8fa7d7d7bbcf980dd1a860f53134766b`: Actions 47702493603 20/20, Docs 47702493664 PASS,
typecheck 146249614224 PASS, unit 146249614272 4020/4020,
Chromium 146249479183 88/88, shard 4 146249614285 1116 passed / 25 skipped,
live delete lock regression 559ms. Historical evidence remains intact.
Main `06725ea9133180610cc54ee7b85719c202b4f99a`.
#150/#151 restore-only OWNER_SCOPE_REMOVED; #152 mixed (restore side
removed, batch-delete isolation retained); #153 retained. #83 owner
approved; #81 obsolete to the extent it only stages retiring providers.
No implementation/closure claim from this policy. Provider-only
compatibility and legacy queue recovery removed; current-operation
atomicity, tenant/auth, undo/refund, normal import/export and fresh schema
remain required. Existing required checks unchanged. No production/reset,
merge, deploy, cost, P002 or Codex G5.2 scope edits.

### OWNER-FRESH-20261207-FIN — first source retirement slice

Removed the production background scheduler registration/import of the
hourly bank-account sync cron and the startup Monobank legacy queue recovery
import/call. No changes to unrelated exchange-rate/subscription jobs or
their startup. These are actual source-graph cuts, not an environment-only
test bypass. New required lint-rule suite test checks these entrypoints stay
absent while retained jobs remain present; equivalent source predicate
failed on the baseline and passed on the candidate (source-only, not the
repository Node test runner). Provider registry, manual HTTP/callbacks,
other provider workers/outbound paths, UI, package/lockfile and product
backup/restore are not yet retired. Lunch Flow still has legacy registration
in this candidate; no activation authorized. Do not deploy or treat this
partial candidate as enforcing the whole policy. Historical #81/#83 remain
open. Remaining work requires a complete reference graph and mixed-test
replacement, then actual isolated empty schema/login/manual operations and
dependency/advisory checks. Both remote devices offline; no complete local
checkout or dependency installation, no synthetic DB run on this candidate
yet. Exact cumulative CI required; no test deletion or required-check changes.

### FIN-154-KNIP-P003F-NEXT — retire dead scheduler and legacy recovery entrypoints

Exact previous #154 `63119965104bd16ca4010d2f8468231ca798d189` on frozen #153 `b9fa414a8fa7d7d7bbcf980dd1a860f53134766b`: Docs 47706277835 PASS, Actions 47706277838 FAILED at Knip 146261576916 (two unused exports, bankAccountsSyncCron and ensureMonobankQueueRecovery). Backend unit 146261576908 and typecheck 146261576932 cancelled, not PASS. All four E2E shards and lint-rule suite passed at that old head. No newer PR/head at selection; main `06725ea9133180610cc54ee7b85719c202b4f99a`.

Retire bank-accounts-sync.ts and its seven provider scheduler-specific cases as OWNER_SCOPE_REMOVED. Move the three settings-validation cases verbatim into patch-settings.e2e.ts (still active input contract). Remove the Monobank memoized legacy queue recovery wrapper and its three internal calls from progress/active-list/pending-removal; these read/cleanup paths no longer revive old queues. Preserve live bundle processing, per-user checks, and the distinct fresh discovery call in base-currency-change-drain.ts until provider graph removal; its current-operation drain must still observe live cross-process writers. That discovery can still create workers; it is NOT proof that provider retirement is complete. Existing providers remain registered in this transitional candidate; no Lunch Flow activation authorized. Extend the existing lint-rule source regression to require deleted cron and absent legacy wrapper. No Knip config, ignores, fake consumer or required-check change. Correct active advisory label from #65 to GHSA-c6wh-w8c3-cv3g; historical evidence unchanged.

P003F released by owner/Apollo to sole integrator; Library raw patch FIN-G5.2-P003F.patch materialized, 3029 ASCII bytes; SHA256 7e4d201bb9cf72e5e01ba491172ac8e5fc607d5b35d4698f27fd7a7ae7bd666e verified in container. Exact preimage 39e23eefa540ead73a308d4f78d385965a232384, exact Git postimage 3ae1714b607a75312104323a2e3e7349c50725db independently returned by create_blob. Only packages/frontend/e2e/tests/kasana/transaction-sheet-motion.spec.ts changed by P003F; two discard/cancel keyboard focus scenarios at 320px, both motion settings. Supplied local Chromium 6/6 is not remote acceptance. No other G5.2 work or P002.

No local checkout/dependency tree, Docker/Postgres/Redis executables unavailable. Actual Knip, empty-install migration/Sequelize/login/manual/import/undo verification and current advisory re-scan NOT RUN locally; do not infer success. Registry, routes/callbacks, workers, outbound/config/UI, provider-specific package/lock and backup/restore source remain open. Full exact CI required; fresh-install proof and post-retirement advisory audit remain separate acceptance evidence. No merge, deploy, hosted reset, costs, gate weakening or frozen-ref edits.

### G4.3 / G2.2c — Akahu retirement candidate (7 December 2026)

Baseline: #154 `9430417f34dadba6a41359d343fc6b645bad699a`, Actions
47710005033 (20/20), Docs 47710005007 (PASS), frozen #153 unchanged.
Remove Akahu startup registration, provider implementation/client, provider-only
test helpers and mocks, connector UI and credential-specific UI/payload.
Unconditional backend retirement policy rejects direct connect and registry
lookup, including worker callers; stale discovery is filtered in the add
dialog. No schema, shared account type, shared money, auth or required-check
changes. Shared identifiers/metadata remain until whole graph reconciliation.

The 26 Akahu flow cases and one Akahu credential-shape frontend case are
OWNER_SCOPE_REMOVED (provider-specific, not PASS). Keep existing common
transaction-sync, planned matching, connection ownership, unlink/link balance
reconciliation, and manual transaction tests. The existing
`link-balance-reconciliation.e2e.ts` covers forward-only manual history,
deduplication and unlink/relink; `merge-on-sync.e2e.ts` covers shared
planned matching and duplicate IDs. New retirement E2E cases cover both
hosting modes, registry rejection, direct HTTP/no outbound/no connection,
and manual account/transaction persistence.

This is a staged candidate, not full provider retirement. No local npm/Knip
or isolated fresh database run (remote desktop offline); exact cumulative
CI pending. Remaining provider registration, direct Enable Banking routes,
queues, UI/config, shared type and package/lockfile references require
separate source graph reconciliation. Lunch Flow legacy registration is
unchanged, not approved for use. No closure, merge, deploy, or reset.

### FIN-154-AKAHU-CI-RECOVERY — UTC reference per pending-sync fixture

Exact #154 `bd773e4d7cb8923915936230a44adf39b70b467a`: Docs
47719161773 PASS; Actions 47719161770 19/20. Shard 1 job 146302615658
failed one case (1180 passed): enablebanking-flow.e2e.ts:3046 expected
2026-12-05, received 2026-12-04 at 00:00:14 UTC on 7 December.
The describe-scoped newerBooked was built on 6 December; later assertions
read Date.now() again on 7 December, including Jest retries. Keep the
two-day booked anchor, ten-day recent pending and twenty-day stale pending
fixtures. Build each scenario inside the test/helper with one reference
instant and assert against the independently generated input dates, never
against the observed provider response. Preserve all cases, assertions,
production logic and required checks; also anchor the adjacent oldest
pending test to one instant. A standalone Node arithmetic check reproduced
the old midnight mismatch and preserved both relative offsets on either
side of midnight; this is not an executed application E2E.

Akahu retirement E2E 3/3 PASS in shard 4 job 146302615592 (771, 476,
641 ms), including no outbound/no connection and manual transaction
persistence. Backend Knip 146302615575 PASS; frontend Knip 146302615618
job PASS, with residual warnings (not zero-warning closure). All E2E
shards used a cached migrated template dump, not a fresh migration.
Browser job 146302476534 PASS 90/90; real demo/regular auth lifecycle
and B008 regular financial persistence across demo cleanup, signout and
relogin recorded unchanged. Full owner fresh-empty migration gate still
open; no actual local npm ls/Knip/fresh DB run, desktop offline.

Full Enable Banking retirement is not safe in this batch: the shared
merge-on-sync.e2e.ts uses its OAuth and fixed transaction fixtures for
planned confirmation, subscription settlement, receipt IDs, dedup,
household visibility and cancellation/split preservation. The
bank-logo-domain.e2e.ts also depends on its credentials and callback.
Replace retained mixed tests with neutral equivalents before cutting that
graph; do not remove the failing test to obtain green. No provider
activation, production change, dependency removal, frozen ref edit,
merge or deploy. Exact cumulative CI pending.

### FIN-F20-GREEN-ENABLEBANKING-NEXT — retire direct bank catalog graph

Exact #154 `f20dc998137a6400e39da73adaf81a3df8ea141e`: Actions
47721885539 all 20 PASS, Docs 47721885575 PASS, shard 1 146311312887
recovered the stale pending case. Owner assigns f20 isolated fresh acceptance
to Apollo/native only; this writer owns provider source/lockfiles.

Remove both direct Enable Banking catalog routes (countries and banks),
their controllers, ASPSP lookup service, outbound client method/response
type, frontend catalog API/type, add-dialog entry, connector and connector
instructions. The registry is not a sufficient gate for these direct routes.
New authenticated HTTP regression checks both endpoints in cloud and
self-host modes, exact 404, no provider requests and no connections created.
No environment-only behavior or shared auth middleware changes.

Neutralize the mixed bank-logo projection suite: seed synthetic persisted
connection/account records and preserve matching, unmatched, missing-name,
account-logo and empty-list assertions without provider OAuth/network
fixtures. Add second-user isolation on both projections. Existing provider
enum is only a schema discriminator, not an invocation. Keep every existing
case and all other tests. No package/lock changes.

Partial retirement only: Enable Banking remains registered, connect,
OAuth callback/reauthorization and worker sync remain reachable, and
provider config is still used. The mixed planned-matching, subscription,
transfer auto-link, financial history, pending/dedup and privacy cases
need neutral equivalents before their actual provider graph can be
deleted. Do not claim complete retirement or deploy. Local desktop is
offline; exact Knip, lint, typecheck and cumulative E2E pending.

### FIN-29FB-PUBLIC-IDENTITY-RECOVERY — identity guard and browser OAuth retirement

Exact #154 `29fb31230f0a6c6f78024df20d20a4db77b6555b`: Docs
47725630097 PASS; Actions 47725630039 FAILED at Prepare 146323130006,
ENOENT for the deliberately deleted Enable Banking instructions-dialog.vue
in check-public-identity.mjs:47. Backend/frontend task and E2E matrices
SKIPPED, not PASS. The five other successful job groups do not imply
that the new catalog/neutral projection E2E ran.

Replace the obsolete required read with an explicit retired-path absence
contract, positive required reads of retained setup and instructions,
an audited display allowlist for discovery and selection (reject unknown,
Akahu and Enable Banking), retained EN/ID provider labels, and recursive
upstream-identity scanning of integration source plus the public catalog,
API, router and provider logos. All original non-retired checks and the
existing required workflow invocation stay. The f20 Prepare 146311176935
actually ran the original full guard successfully. Compare f20 to the
candidate: no retained old guard input changed. Execute the exact new
checkBankIntegrationIdentity module against connector-fetched candidate
source/tree: zero failures; 8/8 deliberate regressions rejected (restored
file, provider in allowlist, missing discovery/click guard, missing
retained connector, changed label, restored callback, unknown selection).
All 25 integration Vue/TS files and the five newly audited source files
were scanned with the original forbidden regex: zero matches. This is
direct execution of the added predicate and a retained-input comparison,
not a full Node filesystem checkout execution of the required script.
Desktop offline; public checkout failed DNS and archive unavailable.
Full required script, npm/Knip/typecheck and exact cumulative CI pending.

Remove the browser callback route/page, OAuth completion API, consent
reauthorization action/dialog and frontend reauthorize API. Preserve
read-only consent state and the other providers' token/credential flow.
Extract shared stored counterparty/settled-status metadata from Enable
Banking to a neutral utility; the live common auto-link-transfers service
no longer imports the retiring provider. Preserve the exact existing
BOOK/OTHR/null and counterparty-direction semantics. Retained provider
consumers still use a compatibility re-export until their retirement;
add neutral unit cases, preserve all previous tests and assertions.
No backend registry/connect/callback retirement claim: these routes and
worker are still active, mixed provider E2Es still need migration.
No package/lockfile edits, test bypass, activation, reset, merge or deploy.

P006F independent durable baseline evidence: FIN-P006F-fresh-empty-evidence.txt,
Library libfile_d444b10fc3f88191a94a0bd5d5dd3717, exact f20
`f20dc998137a6400e39da73adaf81a3df8ea141e` only. Read and reviewed
the evidence: zero initial user tables, 175 SequelizeMeta migrations,
96 public tables, real backend/model/Redis startup, browser login and
manual expense 2/2, precise IDR 100000.50 -> 87500.25 after expense
12500.25 (1250025 cents), refund link one association/two rows and
balance 87600.50 unchanged by linking, JSON export 200/two rows/precise
amount. Ordinary import/bulk undo, concurrent/failure atomicity and
post-f20 source were NOT RUN. Original Docker attempt ENOSPC, isolated
fresh RAM-backed PostgreSQL fallback; initial HTTP sidecar array-envelope
error corrected on a fresh synthetic identity. No production/shared
data, credentials or remote writes in P006F. This is baseline acceptance
evidence only, not current-SHA or full owner gate closure.

### FIN-5837-BANK-FIXTURE-RECOVERY — authenticated neutral fixtures

Exact #154 `5837e44f0e89597312dcd00080694e39712bb690`: Prepare
146334126474 PASS (required identity guard), Docs 47729114820 PASS;
Actions 47729114791 17 success, 2 failure, 1 cancelled. Backend typecheck
146334270110 TS2345 missing id/createdAt/updatedAt on fixture create;
shard 4 146334270094 1102 passed, 2 failed, 25 skipped, both
bank-logo-domain.e2e.ts userId notNull; backend unit 146334270164
CANCELLED. Global integration setup seeds a user/session but does not
assign global.userId. Resolve a freshly provisioned synthetic owner
through the existing authenticated profile and persisted email lookup,
use the canonical branded UUIDv7 generator and explicit timestamps in
the typed ORM creation API. Scope account attachment by real owner ID
and assert exactly one affected row. All existing projection assertions
and foreign-session isolation retained; add exact owner record counts,
cookie restoration and anonymous 401. No production auth or schema changes.

Add neutral shared-transfer E2E at normalized transaction service boundary
using the same authenticated fixture: exact-cent confirmed pair/event
exclusion, pending-to-settled eligibility, ambiguous candidate rejection,
foreign owner exclusion. No provider calls or registration. All original
Enable Banking E2Es remain intact until neutral replacement is validated;
the fixture state transition is not evidence for provider-specific
booking/dedup. Registry, connect, backend callback, worker and provider
packages remain open, no Lunch Flow activation. No package/lock changes.

Desktop offline; container git ls-remote failed DNS. No local exact
typecheck or targeted database E2E execution available. Verify candidate
typecheck and named suites in exact cumulative required CI, not a rerun
of the failing SHA. P006F remains f20-only evidence. No freeze changes,
merge, deploy, data reset or paid resources.

### FIN-28E-GREEN-PROVIDER-NEXT — retire server OAuth renewal and move queue fixture

Exact #154 `28e045230881b8575266178fca6e8f764d6be5b5`: Actions
47732149961 20/20 PASS, Docs 47732149952 PASS, typecheck
146343872624 PASS, shard 4 146343872623 PASS (1105 passed, 25 skipped),
including the repaired bank-logo projection and anonymous check.
Neutral transfer suite is retained in the exact passing cumulative CI.

Remove the provider-specific server reauthorize route, controller and
Enable Banking renewal method. Initial connect/callback and worker sync
remain active pending the mixed contracts below. Old consent renewal and
same-session identity/UID-rotation expectations (five named old-only cases)
are OWNER_SCOPE_REMOVED, not PASS; one OAuth recovery case is replaced by
strengthened credential recovery on the remaining adapter. Retain CLOSED_SESSION revocation
coverage on the remaining disconnect path, the distinct new-connection
relink case, balance-history refresh (ordinary sync), and shared
auth-failure recovery through the existing SimpleFIN credential-update
test, extended to check auth-failure list and completed sync.
Negative direct renewal route checks both modes, no Enable Banking
outbound requests and no persisted mutation. Existing shared queue
three-case suite uses existing SimpleFIN mock protocol instead of Enable
Banking (balance-only request distinct from actual sync); keep all original
queue timing/status/failure/retrigger assertions. No new provider
registration, Lunch Flow activation, or fake references.

Newly confirmed blocker to full registry removal: general
transactions/reconciliation/reconciliation.e2e.ts (1399 lines) uses
Enable Banking for ordinary remove/merge/restore, tracker/group/subscription
links, refund/portfolio rejection, cross-user isolation, relink,
base-currency recalc and stuck-pending. Shared production
reconciliation/merge-transactions.ts and stuck-pending.ts import the
provider metadata module at the starting SHA; move stored pending status
predicates, their SQL twin, and the local keep-as-booked SQL to the shared
metadata utility without changing the ledger policy or query scopes.
The shared merge and stuck-pending services now no longer import the
provider module. Add neutral pending/hold predicate cases. Move 23
provider-independent reconciliation HTTP cases to a normalized ledger
fixture (real authenticated profile, real account and transaction service,
EUR, exact Money, synthetic connection, no OAuth or bank client).
Preserve every original test name and assertion; the protocol-specific
resync/relink, bank check and cross-user stuck-pending cases still use
the existing provider fixture. notify-stuck-pending.e2e.ts also uses its
callback. These are not safe to delete wholesale. Remaining
provider-specific direct connect/callback, registry, worker, config
and packages remain open. Source search API returned incomplete zero
results; exact tree and targeted files verified, not exhaustive grep.
No dependency/lock change: Polygon runtime guard and existing dependency
parent compatibility remain untouched. No CI gate changes.

P007F Library libfile_d6f00882c2d8819190c6d7aa458e2472 exact f20
`f20dc998137a6400e39da73adaf81a3df8ea141e` only: separate empty
PostgreSQL (0 tables), 175 migrations, real CSV worker queued/running/
completed, 2 distinct stored IDR rows 1234 and 5678 cents, matching
journal and receipt IDs, exact balance 100050 -> 93138 -> 100050 cents.
Foreign-owner undo HTTP 200 deleted zero; owner's undo deleted exact two
receipt IDs, removed journal/effects, unrelated control account remained
4775 cents. First attempt hit a leftover P003F worker on shared local Redis
and no imported rows/journal; corrected with dedicated isolated Redis
and synthetic owner. Not above-cap asynchronous undo, live-lock #153,
rollback/concurrency, UI wizard, or post-f20 proof. No backup/restore
deliverable. No merge, deploy, reset or cost.

Local git access still fails DNS; candidate typecheck/Knip/E2E await
exact cumulative CI. This batch is a partial source disconnect, not full
Enable Banking retirement.
