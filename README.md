<div align="center">

<img src="packages/frontend/public/web-app-manifest-192x192.png" width="88" alt="Lajur. icon">

# Lajur.

**A clearer view of your money.**

Keuangan pribadi untuk Indonesia di Android. Semua nominal dalam rupiah.

[![CI Flutter](https://github.com/man612/Kasana/actions/workflows/flutter-indonesia.yml/badge.svg?branch=product%2Fflutter-indonesia)](https://github.com/man612/Kasana/actions/workflows/flutter-indonesia.yml?query=branch%3Aproduct%2Fflutter-indonesia)
[![AGPL-3.0](https://img.shields.io/badge/license-AGPL--3.0-blue)](LICENSE)

[Jalankan Flutter](apps/flutter/README.md) · [Status aplikasi](docs/EXPO-HANDOFF.md) · [Contribute](CONTRIBUTING.md) · [Issues](https://github.com/man612/Kasana/issues) · [Security](.github/SECURITY.md)

</div>

## Lanjutkan LAJUR

Pilih `man612/Kasana` di Codex dari akun yang punya akses repo, lalu ketik **lanjut lajur paling baru**. Pintasan ini mengikuti [AGENTS.md](AGENTS.md) dan [handoff terbaru](docs/EXPO-HANDOFF.md) di HEAD GitHub cabang `product/flutter-indonesia`.

Aplikasi utama ada di [apps/flutter](apps/flutter). Cakupan produk, bukti uji dan pekerjaan tersisa ada di [PRODUCT.md](PRODUCT.md), [matriks paritas](docs/FLUTTER-PARITAS.md) dan [handoff](docs/EXPO-HANDOFF.md). Jalur Expo terdahulu tersimpan di `product/expo-indonesia` beserta [panduan Expo](docs/EXPO.md).

The app display name is **Lajur.** (including the period). The historical GitHub repository path remains `man612/Kasana` to preserve existing links. Brand assets are maintained using the [branding guide](docs/BRANDING.md); upstream copyright and AGPL-3.0 obligations remain intact.

<details>
<summary>Arsip web terdahulu · fitur, instalasi dan dokumentasi pemeliharaan lama</summary>

## Overview

**Lajur.** brings accounts, spending, budgets, and your wider financial picture into one place. It prioritizes Indonesian language and currency defaults while retaining the multi-currency capabilities of its upstream codebase.

Lajur. is an **independent adaptation** of [MoneyMatter](https://github.com/letehaha/moneymatter), initially based on **v0.33.14**. It is not an official MoneyMatter release, hosted service, or affiliated product. Original copyright notices and the [AGPL-3.0-only license](LICENSE) are preserved.

### What you can manage

- **Everyday finances:** accounts, transactions, categories, transfers, and data imports.
- **Planning:** budgets, recurring payments, and savings goals.
- **The bigger picture:** reports, investments, vehicles, loans, and net worth.
- **Multiple currencies:** Indonesian rupiah as a starting default for new users, without converting existing balances.

### Designed for Indonesia

- Bahasa Indonesia as the initial interface language; other supported languages remain available.
- IDR-first onboarding and Indonesian-style number formatting.
- Improvements to manual account management and everyday expense tracking.

> **Current limitations:** Indonesia-first does **not** imply automatic Indonesian bank or e-wallet integration. The independent app is under active development; some inherited translations and internal compatibility identifiers still need review. The [consolidated integration (PR #68)](https://github.com/man612/Kasana/pull/68) is now on `main`. The CI badge tracks main, while the pinned private trial below identifies the actual deployed source. Neither constitutes a public release.

## Getting started

Before any public release, see the [clean-install public launch gates](docs/security/2026-11-17-public-clean-bootstrap-gates.md). The [15 November rehearsal](docs/INTEGRATION-REHEARSAL-2026-11-15.md) is historical, not the current release target.

Build Lajur. **from this repository's source**. The base Compose file uses intentionally non-pullable placeholder images for the finance frontend and backend; it is **not** a standalone deployment. Always combine the base, build, and private-instance overlays as shown below.

**Prerequisites:** Git, a Linux container runtime (Podman preferred on Windows; Docker supported), Docker Compose v2, and sufficient memory and storage for a frontend source build.

These commands check out the **verified 4 December 2026 private trial** (`ac47d40c655918d746bc63d72cd99cd777a30b36`, [source tag](https://github.com/man612/Kasana/tree/trial/instabox-20261204), [CI run](https://github.com/man612/Kasana/actions/runs/47294976291)). This revision passed all 20 CI jobs and was deployed to the private InstaBox trial. The tag is a reproducible testing baseline, not a published production release. Keep public registration closed until the operator and release gates are satisfied.

### Linux / VPS

```bash
git clone --branch trial/instabox-20261204 --single-branch https://github.com/man612/Kasana.git
cd Kasana
git checkout --detach ac47d40c655918d746bc63d72cd99cd777a30b36
cd self-hosting
cp .env.example .env
# Edit .env: replace every __REPLACE_ME__ placeholder.
# For a public server, configure your actual HTTPS origin.
docker compose -f docker-compose.yml -f docker-compose.build.yml -f docker-compose.private.yml config --quiet
docker compose -f docker-compose.yml -f docker-compose.build.yml -f docker-compose.private.yml up -d --build
docker compose -f docker-compose.yml -f docker-compose.build.yml -f docker-compose.private.yml ps
```

For a local test installation, open `http://localhost:8080`; use `-BaseUri` with the verifier if you configured another port. Read the [self-hosting guide](self-hosting/README.md) and [Windows/VPS setup notes](docs/LOCAL-VPS-ID.md) before deploying.

### Windows / Podman (preferred) or Docker

Install **PowerShell 7.2+**, Podman with a running Linux machine, and **Docker Compose v2** as its external Compose provider. Docker Engine/Desktop with its Compose plugin is also supported (`-Engine Docker`). See the [runtime preflight and storage cautions](docs/LOCAL-VPS-ID.md).

From the repository root in PowerShell 7 (`pwsh`), after checking out the same verified commit:

```powershell
.\scripts\setup-local-private.ps1
.\scripts\run-local-private.ps1 -Engine Podman -ValidateOnly
.\scripts\run-local-private.ps1 -Engine Podman
.\scripts\verify-local-private.ps1 -Engine Podman
```

These scripts generate local configuration, build Lajur. from source, and perform a non-destructive health check. The historical `-private` filenames do **not** imply that this GitHub repository is private.

**Never commit** `.env`, database dumps, credentials, or actual financial data. Before exposing an instance to the internet, verify HTTPS, authentication, access controls, and backup **restoration**.

## Repository structure

| Path                 | Purpose                                                              |
| -------------------- | -------------------------------------------------------------------- |
| `packages/frontend/` | Vue 3, TypeScript, Vite, application UI                              |
| `packages/backend/`  | Node.js API, authentication, and financial services                  |
| `packages/shared/`   | Shared types and utilities                                           |
| `self-hosting/`      | Docker Compose configuration and build files                         |
| `docs/`              | [Engineering, product and operational documentation](docs/README.md) |

## Development status

### Maintainer navigation

Start with the [documentation index](docs/README.md). Dated audit reports are evidence of their stated revisions, not current release instructions.

| Topic                                           | Reference                                                                                                                                            |
| ----------------------------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------- |
| Current trial baseline and integration          | [4 December source integration](docs/MAIN-INTEGRATION-2026-12-04.md)                                                                                 |
| Private trial operations                        | [InstaBox trial guide](docs/INSTABOX-TRIAL-ID.md)                                                                                                    |
| Repository cleanup boundaries                   | [Repository hygiene](docs/REPOSITORY-HYGIENE.md)                                                                                                     |
| Maintenance scope and design-system preparation | [Maintenance priorities](docs/MAINTENANCE-PRIORITIES.md)                                                                                             |
| Current security maintenance                    | [4 December dependency review](docs/security/2026-12-04-dependency-maintenance.md)                                                                   |
| Public release gates                            | [Clean-bootstrap gates](docs/security/2026-11-17-public-clean-bootstrap-gates.md) and [release tracking](https://github.com/man612/Kasana/issues/49) |
| Dependency review                               | [Security tracking](https://github.com/man612/Kasana/issues/25)                                                                                      |

Main contains the consolidated trial source. New changes should use focused pull requests against main; preserve the deployed source tag, historical evidence, migrations and rollback artifacts. The trial is not a public release.

Lajur. is **under active development**. A passing build does not establish data integrity, safe backups, or production readiness. Check [open pull requests](https://github.com/man612/Kasana/pulls), [CI runs](https://github.com/man612/Kasana/actions), and [tracking issues](https://github.com/man612/Kasana/issues) for the latest status.

Internal package names such as `budget-tracker-*` and the Docker Compose project name `moneymatter-private` are kept for compatibility. **Renaming the Compose project without a migration may make existing database volumes appear missing.** A public GitHub name does not need to match internal identifiers.

</details>

## Contributing and security

Contributions are welcome through [issues](https://github.com/man612/Kasana/issues) and pull requests. Read [CONTRIBUTING.md](CONTRIBUTING.md) and the [Code of Conduct](CODE_OF_CONDUCT.md). Lajur. does **not** require signing the upstream MoneyMatter CLA; its historical copy is archived in [docs/upstream/CLA.md](docs/upstream/CLA.md).

For vulnerabilities, follow the [Security Policy](.github/SECURITY.md). Do not publish credentials, personal finance records, or undisclosed exploit details in public issues.

## Branding and repository housekeeping

The current app icon is generated from `packages/frontend/assets/app-icon-source.png`. Use the documented [asset regeneration command](docs/BRANDING.md) rather than any inherited logo generator. Review the [repository hygiene guide](docs/REPOSITORY-HYGIENE.md) before removing tests, fixtures, migrations, localization assets, or legacy compatibility paths.

## License and acknowledgments

Lajur. is derived from **MoneyMatter by its original author and contributors**, with independent modifications. See [LICENSE](LICENSE) and [LICENSING.md](LICENSING.md) for the GNU Affero General Public License v3.0 and upstream licensing history.

Lajur. is not affiliated with MoneyMatter's commercial cloud service, documentation domain, or external communities. Upstream URLs identify the original project only.
