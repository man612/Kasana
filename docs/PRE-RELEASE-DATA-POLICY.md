# Pre-release data policy — owner decision 7 December 2026

Decision ID: OWNER-FRESH-20261207-FIN. Target: 7 December 2026, 22:00 WIB
(target is not a waiver of verification). Lajur. / man612/Kasana is
pre-release; dummy test data is disposable. Validate from an empty
**isolated** database. This authorizes source retirement, not deletion of
any hosted/shared database, credentials, volumes, or real user data.

## Scope and classification

| Area / historical ID | Active disposition |
| --- | --- |
| Product backup and restore; #150 and #151 | OWNER_SCOPE_REMOVED (restore-only); source removal pending |
| #152 stalled non-import journal isolation | MIXED: restore-only portion OWNER_SCOPE_REMOVED; import-batch delete isolation RETAINED |
| #153 live batch-delete write lock | RETAINED |
| Old-data-only migrations, backfill, cross-version/legacy queue recovery | OWNER_SCOPE_REMOVED; inspect each path; preserve fresh schema and current-operation integrity |
| Normal import/export, undo, refund, financial atomicity, tenant/auth, current security | RETAINED |
| #83 Monobank, Enable Banking, SimpleFIN, Akahu, Walutomat | Owner-approved retirement ACTIVE; not implemented until source/test proof |
| Lunch Flow | Inactive; no live activation or research credentials |
| #81 reference-only Monobank transition | Obsolete if exclusively retiring-provider transition; no close or implemented claim before verification |
| GHSA-c6wh-w8c3-cv3g dependency advisory and P002 | Recheck dependency graph after retirement; no incompatible override or repeated P002 |

OWNER_SCOPE_REMOVED is a scope disposition, not a test pass. MIXED work
requires retained-contract evidence. Preserve all historical exact
commits/logs and classifications. Keep the frozen review lineage; do not
rewrite historical commits or evidence. Preserve legal attribution and
operational identifiers.

## Required implementation and verification

Trace and disconnect active provider registrations, routes/callbacks,
UI entrypoints, workers, schedulers, outbound clients and configuration.
Remove provider-only packages/lockfile edges after proving references,
then re-run npm tree and advisory checks. Do not activate Lunch Flow.
Provider-only tests may be retired with explicit classification; shared
finance/security tests must be retained or replaced with equivalent
neutral synthetic fixtures. No environment-only test bypass. Preserve
required CI names and checks; do not count skipped or removed tests as
passing. Fresh isolated install from empty DB must prove schema/model
initialization, login, manual account, core financial operations,
import/export and undo/refund. Do not remove schema creation or current
security merely because it is in a migration. Verify exact cumulative CI
and record actual evidence, separate from source inspection.

## Authority boundaries

Provider retirement and package/lockfile work belongs to this maintenance
writer. P003F keyboard/focus patch was released to this sole integrator on 7 December; other Codex G5.2 work remains disjoint. Re-fetch head
and ownership before writes; no duplicate candidates. No merge, deploy,
shared/hosted reset, real data or credentials, new features, costs,
required-check weakening or owner-gate waiver. Design direction remains
owner-controlled after G6. Follow [engineering](ENGINEERING.md),
[priorities](MAINTENANCE-PRIORITIES.md) and the
[exit register](MAINTENANCE-EXIT-REGISTER.md). Historical documents
describe the scope that existed then; this decision supersedes their
old-data and provider-hold prerequisites only.
