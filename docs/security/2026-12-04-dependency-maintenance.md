# Dependency maintenance — 4 December 2026

The application-only lockfile initially returned nine npm advisory matches (one critical, two high, six moderate). Targeted compatible updates address [cross-spawn command injection on Windows](https://github.com/advisories/GHSA-ghv9-86vm-4v8m), [DOMPurify template sanitization](https://github.com/advisories/GHSA-hrxw-jjj6-2g2j), [ws memory exhaustion](https://github.com/advisories/GHSA-37g9-w4hg-h9qr), and [fast-xml-parser CPU exhaustion](https://github.com/advisories/GHSA-7cfw-w2rf-f3jc). The Windows advisory does not by itself demonstrate exploitation on the Linux VPS.

The backend directly depends on i18next. Pin the minimum patched 26.3.4 release for [GHSA-6jcc-5g8w-32mx](https://github.com/advisories/GHSA-6jcc-5g8w-32mx) rather than applying an unrestricted major upgrade. The existing backend tests and TypeScript checks must verify compatibility.

The runtime-only audit on the updated lockfile reported four moderate matches, zero critical and zero high. The remaining matches involve the js-beautify/editorconfig/glob/minimatch chain pulled by Sequelize CLI and Vue test utilities. Their upstream dependency ranges do not all permit patched majors. Do not globally override glob/minimatch, downgrade patched packages, disable audit, or apply npm audit fix --force. Review compatible upstream releases or a separately tested migration-tool boundary. The reported counts are advisory matches, not demonstrated runtime exploitability.

## Follow-up on default-branch integration

A second targeted lockfile experiment advances only affected glob 9–14 and minimatch 7–11 families to 14.0.6 and 11.0.10, respectively. It preserves glob 7 and minimatch 3/5 consumers. These are deliberate cross-major overrides, not proof that all upstream ranges support the new versions. Remove the overrides when compatible upstream releases provide the patched graph. The candidate application lockfile reported zero npm advisory matches in both full and production-only audits on 4 December 2026.

A separate Node 24 probe exercised js-beautify 1.15.4 file formatting, editorconfig 1.0.7 configuration parsing, glob and minimatch matching, Sequelize CLI help, and module loading for Sentry bundler core and Vue Test Utils. This probe was not the complete application lockfile; full frontend/backend tests, builds and database migration smoke checks remain mandatory. Do not infer that all possible application vulnerabilities are resolved from npm audit alone.

GitHub still displayed 62 older Dependabot alerts after main promotion. Of those, 44 had patched version/range evidence (including Zod ~4.6.7), 16 referred to removed manifests/packages and two affected glob/minimatch before this follow-up. GitHub must reconcile its dependency graph; do not manually dismiss fixed alerts or classify them as false positives solely to reduce the displayed count.

## Routine update isolation

PR [#80](https://github.com/man612/Kasana/pull/80) combines 76 manifest updates
and a large lockfile rewrite. Its CI fails on a missing ws lockfile entry and
TS2339 in the Enable Banking instructions template. Do not merge the batch or
weaken the advisory guard to make it green.

Comparison of the exact lockfiles at main 36079509eb9df29a449d3ae6807d068fa5c3ac08
and PR head ad33962655283a041628a50d81fc97b44023d590 found 1,659 vs 1,586
packages entries. On main, @unhead/bundler depends on @vitejs/devtools-kit,
which depends on devframe, which depends on ws 8.23.1. The candidate changes
@unhead/bundler's devtools-kit dependency to a peer declaration and has no
installed devframe or ws entries, nor a ws dependency declaration in any
dependency, optional, peer or dev dependency map. This is consistent with
dependency removal, not proof of a successful clean install. Verify a focused
Unhead update and installed graph before deciding how the advisory guard
should handle a genuinely absent package. No guard is modified here.

The npm configuration now limits routine open version-update PRs to three and
groups only related Vue compiler/runtime, Vue localization, Better Auth, AI SDK
and Sentry families. Unmatched packages are proposed separately. No catch-all
npm group, auto-merge, security-update group or new ignored dependency is added.
The existing major-version exclusion, cooldown, monthly schedule, labels and
GitHub Actions policy remain unchanged. GitHub documents the version-update
limit and group behavior in its
[Dependabot options reference](https://docs.github.com/en/code-security/reference/supply-chain-security/dependabot-options-reference).
Security updates are not subject to the version-update PR limit.

The Vue template error is specific to the unverified batch: main accesses
APP_BRAND.name and EXTERNAL_URLS.enableBankingHttpsSetup directly, without
.value. Do not add .value or alter unrelated UI code to compensate for a
toolchain regression. Verify the Vue compiler/runtime family separately.
Review new Dependabot PRs and run required checks before merging. Close the
superseded #80 only after the replacement policy is active on main; preserve
its failure logs and history.

## 5 December follow-up: CVE-2026-144291 and legacy glob

[GHSA-c6wh-w8c3-cv3g](https://github.com/advisories/GHSA-c6wh-w8c3-cv3g)
lists glob <=14.0.5 as affected; 14.0.6 is the first patched version.
The technical report tested 14.0.4, not earlier versions. The previous
zero-match npm audit is historical. [Dependabot #65](https://github.com/man612/Kasana/security/dependabot/65)
is open for runtime transitive 7.2.0.

Baseline [12d8906](https://github.com/man612/Kasana/tree/12d89062631a4031b8a8f6210d42d272cb7cdd58):
two patched 14.0.6 copies (Sentry and js-beautify), root 7.2.3
(ExcelJS archive/stream dependencies and Jest), and 7.2.0 under
sequelize-typescript. Registry latest on the audit date: sequelize-typescript
2.1.6 (glob 7.2.0), ExcelJS 4.4.0 (archiver ^5, unzipper ^0.10).
No compatible patched glob 7 release was found. Do not force all consumers
across major versions without a separately tested migration.

Inspected installed source in an isolated Windows lab (Node 24.21.0).
Glob 7 creates ignore matchers before resolving cwd/root; the modern root
interpolation mechanism differs. Sequelize TypeScript getModels calls
glob.sync/hasMagic for string paths, while Lajur models/index.ts passes
an explicit class array. ExcelJS streaming WorkbookWriter generates ZIP
entries; its archive utilities also expose legacy file expansion functions.
No user-supplied absolute glob ignore path was identified in reviewed
application source.

Two isolated tests passed with synthetic files and data:

| Package | Relative ignore, both roots | Absolute ignore, plain root | Absolute ignore, brace root |
| --- | --- | --- | --- |
| glob 7.2.0 | excludes dummy file | includes dummy file | includes dummy file |
| glob 7.2.3 | excludes dummy file | includes dummy file | includes dummy file |
| glob 14.0.4 | excludes dummy file | excludes dummy file | includes dummy file |
| glob 14.0.6 | excludes dummy file | excludes dummy file | excludes dummy file |

The modern regression and patch were reproduced. The legacy result is
not brace-specific in this Windows fixture; it is not proof of immunity
or a real Lajur exposure. A separate instrumented CommonJS test recorded
zero legacy glob calls during explicit model resolution and a streaming
ExcelJS write/read roundtrip with a synthetic numeric cell. The lab used
exact top-level versions, not the full committed dependency graph; no
database or application startup was performed. These are sampled paths.

Decision: retain existing overrides and floors; report unpatched legacy
glob entries as UNRESOLVED. Keep alert #65 open. No dismissal, suppression,
audit bypass, dependency upgrade or risk acceptance is implied. The
selected-floor checker is not a full security clearance. Reassess with
upstream releases and a separately tested migration (database startup
and migrations, Excel export, Jest, production-only audit) before public
release. Do not add user-controlled glob patterns or roots.

### Repository CI follow-up

At baseline [d715d48](https://github.com/man612/Kasana/tree/d715d48cc96d46fd11c844394c38261943046f69),
the lockfile still contains two modern 14.0.6 entries (Sentry and
js-beautify) and two legacy entries (7.2.3 and 7.2.0). Both legacy
entries are non-dev in the lockfile; Jest's use alone does not make
the production ExcelJS and Sequelize TypeScript paths dev-only.
The production Dockerfile prunes dev dependencies but retains these
runtime consumers.

Rechecked the upstream [7.2.3 ignore implementation](https://github.com/isaacs/node-glob/blob/v7.2.3/common.js)
and [7.2.0 implementation](https://github.com/isaacs/node-glob/blob/v7.2.0/common.js).
Both create matchers from supplied patterns directly, not from the
modern interpolated root string. The upstream advisory's broad
version range is retained; this source difference is not an exemption.
The [Sequelize TypeScript model resolver](https://github.com/sequelize/sequelize-typescript/blob/v2.1.6/src/sequelize/sequelize/sequelize-service.ts)
only invokes glob for string model paths; the application's model
registry uses explicit classes. The XLSX writer uses in-memory streams
rather than directory expansion. Official [ExcelJS releases](https://github.com/exceljs/exceljs/releases)
and [Sequelize TypeScript npm metadata](https://www.npmjs.com/package/sequelize-typescript)
still show the installed parent releases; the [glob changelog](https://github.com/isaacs/node-glob/blob/main/changelog.md)
documents a significant API rewrite, so an unrestricted major override
is not a safe compatibility assumption.

Add scripts/glob-advisory.test.mjs to the existing Prepare local deps
runtime tests: verify installed modern versions match the lockfile and
exercise both ordinary and brace-containing temporary directories,
with relative and absolute ignores. Instrument legacy entrypoints in
an isolated test process, prove the instrumentation with a positive
control, and check explicit Sequelize model registration plus an
in-memory streaming XLSX roundtrip. These are representative dependency
paths, not exhaustive reachability or proof of production immunity.
No real user files, database connection or dependency changes.
CI must execute the new tests; no local run claimed.
Alert #65 remains unresolved and must not be dismissed on this basis.
