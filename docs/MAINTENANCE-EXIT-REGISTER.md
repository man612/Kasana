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
