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
