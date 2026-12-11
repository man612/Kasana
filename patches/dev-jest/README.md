# Jest development-only rebuild

This recipe is intended for review against Kasana public base `b7d6b35dbc8eea2f44bf9d0b8bc6496ed69cb4f5`. It does not build, install, patch, or validate either production adapter. Do not use private archives, locks, caches, or sources as inputs.

Fetch exactly these official npm archives and use the exact final filenames shown below. The recipe verifies the pinned official SHA-512 before extracting, even when the original source was fetched from a cache:

| Public input                                                                                 | Pin                                                                | License |
| -------------------------------------------------------------------------------------------- | ------------------------------------------------------------------ | ------- |
| [jest-config-30.5.0.tgz](https://registry.npmjs.org/jest-config/-/jest-config-30.5.0.tgz)    | jestjs/jest `912baa37afaa979e8179240c238cb493f960527a`             | MIT     |
| [reporters-30.5.0.tgz](https://registry.npmjs.org/@jest/reporters/-/reporters-30.5.0.tgz)    | same Jest revision                                                 | MIT     |
| [jest-runtime-30.5.0.tgz](https://registry.npmjs.org/jest-runtime/-/jest-runtime-30.5.0.tgz) | same Jest revision                                                 | MIT     |
| [test-exclude-7.0.2.tgz](https://registry.npmjs.org/test-exclude/-/test-exclude-7.0.2.tgz)   | istanbuljs/test-exclude `80dde47391d49bd64f39bfd0db3df2dcf3df07dd` | ISC     |

Use Node 24, GNU tar and gzip. Generate into a fresh directory with an explicit fixture root, not a shared npm cache:

```sh
node patches/dev-jest/rebuild.mjs "$PUBLIC_ARCHIVE_DIR" patches/dev-jest-packages
```

The only package-content change is the direct, scoped glob dependency in each manifest. Upstream code and notices remain unchanged. Generated archives are adaptations, not upstream npm distributions, despite retaining the peer-compatible release version. Do not commit archives or distribute as stock releases. The output has reproducible archive metadata and separate regenerated integrity; bind the regenerated hashes in the reviewed lock without replacing or relaxing package verification. Historical private lock hashes do not apply. Retain a fresh, independently verified offline reproduction and lock binding before publication.

The root Jest pin and backend versions must move together: `jest@30.5.0`, `jest-environment-node@30.5.0`, `@types/jest@30.0.0`, `ts-jest@29.4.15`; only the four corresponding reviewed parent overrides should point at these generated files. Do not apply a global cross-major override and do not suppress peer errors. Verify test discovery identities, custom matchers and typed mocks, representative parser/real-ESM and coverage paths, and the existing canonical multiworker natural exits on the integrated candidate. Build inputs must be scoped to install layers and excluded from the final production image; do not modify production package resolution from this recipe.
