# Reconstructed npm inputs (Node backend and Jest)

The lock consumes six locally reproduced packages. These are adaptations, not stock npm packages. Preserve the upstream MIT or ISC license files and the notices embedded by both recipes. ExcelJS is a Node backend build; its browser bundle is not republished or used here.

Use a directory with these exact **public npm** source archives, named as listed below. Source archives are verified against embedded SHA-512 before transformation. The final six rebuilt archives must match the new lock's SRI before placement. Do not fetch or reuse any other archive from an internal source.

| Archive filename         | Official public package    |
| ------------------------ | -------------------------- |
| jest-config-30.5.0.tgz   | jest-config@30.5.0         |
| reporters-30.5.0.tgz     | @jest/reporters@30.5.0     |
| jest-runtime-30.5.0.tgz  | jest-runtime@30.5.0        |
| test-exclude-7.0.2.tgz   | test-exclude@7.0.2         |
| exceljs.tgz              | exceljs@4.4.0              |
| sequelize-typescript.tgz | sequelize-typescript@2.1.6 |

From the repository root, with the Node version in [`.nvmrc`](../../.nvmrc), Bash, curl, Python 3 and GNU tar, run the same staging entry point as CI:

```bash
bash patches/runtime-dependencies/stage-ci.sh
npm ci
```

With no arguments, the script downloads only the pinned HTTPS archives from the public npm registry. With `/absolute/path/to/public-inputs` as its sole argument, it uses those local copies without a network fallback. Both paths verify the source archive hashes and rebuilt outputs against the lock before staging. Keep npm lifecycle scripts enabled. A host-side `npm ci` is not needed just to stage inputs for a container build.

Run staging before each clean npm install or Docker build context is assembled. These generated archives are not source files and must not be committed. CI/build admission must verify how each npm consumer receives them; they are not runtime artifacts to include with the final image. An npm warm cache does not substitute for reproducing and verifying the six exact files.

The Node-only Sequelize adapter derives from patched upstream 2.1.6. The
`+lajur.public.1` build suffix identifies the reconstructed tarball without
changing SemVer precedence. Its local archive path and integrity remain
explicit in the lockfile.
