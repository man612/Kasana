# Contributing to Lajur.

Lajur. is an independent Indonesia-first adaptation of [MoneyMatter](https://github.com/letehaha/moneymatter), distributed under [AGPL-3.0-only](LICENSE). Contributions to code, documentation, accessibility, localization, and tests are welcome.

Read the [engineering conventions](docs/ENGINEERING.md) for architecture, financial correctness, localization and testing.

## Before submitting changes

1. Check [issues](https://github.com/man612/Kasana/issues) and [pull requests](https://github.com/man612/Kasana/pulls) first.
2. Confirm the intended PR base before editing. Keep unrelated cleanup separate from financial logic changes.
3. Keep changes scoped; add or update tests for behaviors you change. Do not delete unit tests, E2E tests, fixtures, migrations, or operational scripts just because their filenames are old.
4. For money flows, check IDR formatting, negative balances, rounding, multi-account transfers, empty data, errors, accessibility, and narrow viewports.
5. Use synthetic records only. Never commit secrets, `.env`, transaction exports, backups, or actual account information.
6. In the PR, report **which checks actually ran**, which failed or were skipped, remaining risks, and any required migration. Unexecuted checks are not passing checks.

Repository documentation is written in **English**; the product interface defaults to **Bahasa Indonesia**. Keep translations and fallback locales consistent.

## Architecture in pull requests

Read [module placement](docs/ENGINEERING.md#module-placement) before adding, growing, or splitting a module. For meaningful changes to ownership or boundaries, use the [architecture review note](docs/ENGINEERING.md#architecture-review): show the actual caller and owner, what grows compared with the PR base, which contracts stay fixed, and the focused evidence. Keep the note short and omit it when it does not apply.

## Clean checkout

Use the Node.js version in [`.nvmrc`](.nvmrc), npm and Git. Before a clean workspace install or a Docker build from this checkout, stage the six lockfile inputs using [the pinned public archive recipe](patches/runtime-dependencies/README.md).

From the repository root, with Bash, curl, Python 3 and GNU tar:

```bash
bash patches/runtime-dependencies/stage-ci.sh
npm ci
```

Keep npm lifecycle scripts enabled. For a synthetic development stack, follow the [developer setup guide](docs/application-setup.md); for private source deployment, see the [self-hosting guide](self-hosting/README.md).

## Verification

```bash
node scripts/check-public-identity.mjs
node scripts/check-doc-links.mjs
npm run lint
npm run typecheck
npm run format:check
```

Use the [focused test commands](docs/application-setup.md#testing) before expanding the scope. A build alone does not prove accounting correctness. See the [branding guide](docs/BRANDING.md) and [repository hygiene policy](docs/REPOSITORY-HYGIENE.md).

## Legal and conduct

Contributions must be compatible with AGPL-3.0-only and preserve upstream notices. **Lajur. has no CLA signing requirement.** The [archived upstream CLA](docs/upstream/CLA.md) is provided solely for provenance; it does not apply to contributions to this repository. See [LICENSING.md](LICENSING.md) for history.

Follow the [Code of Conduct](CODE_OF_CONDUCT.md). Report security concerns privately as described in [SECURITY.md](.github/SECURITY.md); never publish real financial data or credentials.
