# Lajur. documentation

This index separates maintained instructions from historical evidence. The product is an independent, Indonesia-first personal finance application. Check the source revision and CI before acting on a guide. No draft PR or historical report authorizes production deployment.

## Aplikasi Android saat ini

Mulai dari [panduan Expo dan backend](EXPO.md), [serah terima](EXPO-HANDOFF.md) dan [aturan tim](../AGENTS.md). Pada branch `product/expo-indonesia`, aplikasi web lama dipensiunkan. Referensi web dan layanan self-hosting di bawah disimpan untuk riwayat. Pengujian iOS ditunda.

## Start here

| Topic                                                              | Maintained reference                                                                                                                                                                           |
| ------------------------------------------------------------------ | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Product, installation and current baseline                         | [Project README](../README.md), [4 December main integration](MAIN-INTEGRATION-2026-12-04.md)                                                                                                  |
| Architecture, financial integrity and test standards               | [Engineering conventions](ENGINEERING.md)                                                                                                                                                      |
| Contribution workflow                                              | [Contributing](../CONTRIBUTING.md)                                                                                                                                                             |
| Private installation                                               | [Self-hosting](../self-hosting/README.md), [Windows/VPS setup](LOCAL-VPS-ID.md)                                                                                                                |
| Private trial and rollback                                         | [Verified main image packaging](VERIFIED-TRIAL-PACKAGING.md), [historical InstaBox trial](INSTABOX-TRIAL-ID.md)                                                                                |
| Frontend container behavior                                        | [Frontend deployment](frontend-deployment-flow.md)                                                                                                                                             |
| Backup and restore                                                 | [Offsite Restic guide](../self-hosting/docs/offsite-backup-restic.md)                                                                                                                          |
| Identity and artwork                                               | [Branding](BRANDING.md), [repository presentation](GITHUB-PRESENTATION.md)                                                                                                                     |
| Maintenance and retired tooling                                    | [Repository hygiene](REPOSITORY-HYGIENE.md)                                                                                                                                                    |
| Current maintenance execution (start here before maintenance work) | [Canonical operational roadmap](MAINTENANCE-PRIORITIES.md), [exit register and evidence](MAINTENANCE-EXIT-REGISTER.md)                                                                         |
| UI maintenance and design-system preparation                       | [Frontend reachability audit](FRONTEND-MAINTENANCE-AUDIT.md), [large UI module dispositions](LARGE-UI-MODULE-DISPOSITIONS.md), [design-system readiness inventory](DESIGN-SYSTEM-READINESS.md) |
| Final cleanup                                                      | [Supported locales and development hygiene](FINAL-REPOSITORY-CLEANUP.md)                                                                                                                       |
| Financial test maintenance                                         | [Vehicle depreciation reference tests](VEHICLE-DEPRECIATION-REFERENCE-TESTS.md)                                                                                                                |
| CI performance                                                     | [CI latency optimization](CI-LATENCY-OPTIMIZATION.md)                                                                                                                                          |
| Licensing and attribution                                          | [Licensing](../LICENSING.md)                                                                                                                                                                   |
| Security reporting                                                 | [Security policy](../.github/SECURITY.md)                                                                                                                                                      |
| Dependency status                                                  | [4 December maintenance review](security/2026-12-04-dependency-maintenance.md)                                                                                                                 |
| Public release gates                                               | [Clean-bootstrap gates](security/2026-11-17-public-clean-bootstrap-gates.md), [issue 49](https://github.com/man612/Kasana/issues/49)                                                           |

## Domain references

These specifications describe design and implementation decisions at their recorded revisions. Source and tests remain authoritative for current behavior.

- [Account and vehicle UX](UX-AKUN-KENDARAAN-ID.md)
- [Budget and loan guide](PANDUAN-ANGGARAN-PINJAMAN-ID.md)
- [Simple loan mode](loan-simple-mode-architecture.md)
- [Foreign-currency balance history](specifications/foreign-currency-balance-history.md)
- [Transaction editing](transaction-editing-flows.md)
- [Indonesia UI](UI-INDONESIA.md)
- [IDR beta policy](LAJUR-BETA-IDR-POLICY.md)

## Historical evidence

Keep historical URLs stable so old issues, PRs and release evidence remain traceable. Reports are not additional roadmaps and must not override current source, owner decisions or engineering policy.

- [14 November integration](INTEGRATION-2026-11-14.md), [15 November rehearsal](INTEGRATION-REHEARSAL-2026-11-15.md)
- [20 November mobile and PWA audit](audit-lanjutan-mobile-pwa-2026-11-20.md), [performance audit](audit-mobile-performance-2026-11-20.md)
- [21 November mobile findings](audit-mobile-10-temuan-2026-11-21.md), [investment optimization](lajur-audit-performa-investasi-optimasi-2026-11-21.md)
- [22 November UI audit](audit-uiux-mobile-2026-11-22.md)
- [23 November regression audit](audit-uiux-regresi-2026-11-23.md), [13 findings](audit-mobile-13-temuan-2026-11-23.md), [14 findings](audit-uiux-mobile-14-2026-11-23.md)
- [24 November mobile work](audit-mobile-11-pekerjaan-2026-11-24.md), [automation optimization](audit-terencana-optimasi-otomatisasi-2026-11-24.md)
- [25 November investment and mobile audit](audit-detail-investasi-17-2026-11-25.md)
- Historical security evidence: the dated records in [security/](security/).
- Upstream attribution and archived contribution agreement: [upstream CLA](upstream/CLA.md).

The old marketing and documentation website packages and development-assistant configuration are no longer part of the active tree. For provenance only, they remain in the [pre-cleanup revision](https://github.com/man612/Kasana/tree/7cb6890d6e8c8e52f6caa7f9c8b3e0208c6e78aa) and its ancestors. Do not republish inherited claims or copy historical configuration into a new release.
