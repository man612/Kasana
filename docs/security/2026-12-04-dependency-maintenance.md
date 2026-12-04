# Dependency maintenance — 4 December 2026

The application-only lockfile initially returned nine npm advisory matches (one critical, two high, six moderate). Targeted compatible updates address [cross-spawn command injection on Windows](https://github.com/advisories/GHSA-ghv9-86vm-4v8m), [DOMPurify template sanitization](https://github.com/advisories/GHSA-hrxw-jjj6-2g2j), [ws memory exhaustion](https://github.com/advisories/GHSA-37g9-w4hg-h9qr), and [fast-xml-parser CPU exhaustion](https://github.com/advisories/GHSA-7cfw-w2rf-f3jc). The Windows advisory does not by itself demonstrate exploitation on the Linux VPS.

The backend directly depends on i18next. Pin the minimum patched 26.3.4 release for [GHSA-6jcc-5g8w-32mx](https://github.com/advisories/GHSA-6jcc-5g8w-32mx) rather than applying an unrestricted major upgrade. The existing backend tests and TypeScript checks must verify compatibility.

The runtime-only audit on the updated lockfile reported four moderate matches, zero critical and zero high. The remaining matches involve the js-beautify/editorconfig/glob/minimatch chain pulled by Sequelize CLI and Vue test utilities. Their upstream dependency ranges do not all permit patched majors. Do not globally override glob/minimatch, downgrade patched packages, disable audit, or apply npm audit fix --force. Review compatible upstream releases or a separately tested migration-tool boundary. The reported counts are advisory matches, not demonstrated runtime exploitability.

## Follow-up on default-branch integration

A second targeted lockfile experiment advances only affected glob 9–14 and minimatch 7–11 families to 14.0.6 and 11.0.10, respectively. It preserves glob 7 and minimatch 3/5 consumers. These are deliberate cross-major overrides, not proof that all upstream ranges support the new versions. Remove the overrides when compatible upstream releases provide the patched graph. The candidate application lockfile reported zero npm advisory matches in both full and production-only audits on 4 December 2026.

A separate Node 24 probe exercised js-beautify 1.15.4 file formatting, editorconfig 1.0.7 configuration parsing, glob and minimatch matching, Sequelize CLI help, and module loading for Sentry bundler core and Vue Test Utils. This probe was not the complete application lockfile; full frontend/backend tests, builds and database migration smoke checks remain mandatory. Do not infer that all possible application vulnerabilities are resolved from npm audit alone.

GitHub still displayed 62 older Dependabot alerts after main promotion. Of those, 44 had patched version/range evidence (including Zod ~4.6.7), 16 referred to removed manifests/packages and two affected glob/minimatch before this follow-up. GitHub must reconcile its dependency graph; do not manually dismiss fixed alerts or classify them as false positives solely to reduce the displayed count.
