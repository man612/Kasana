# CI latency optimization

Baseline: [PR #81 run 47327008164](https://github.com/man612/Kasana/actions/runs/47327008164),
head 40ff2fe08c350fded2ecbbf9598be93ce442629d. Total elapsed 932 seconds.
All 20 application jobs passed. Browser smoke took 883 seconds: runner disk
cleanup 186 seconds, browser test execution 360 seconds (69 tests, 1 worker),
the remaining time was stack build/start/install and other overhead.
The browser runner had 85 GiB free before cleanup; the frontend runner had
87 GiB. Backend and frontend Docker jobs spent 199 and 109 seconds cleaning.

This candidate preserves all required job names, all test files, production
Docker smoke, full backup/restore, source-specific packaging, and existing
timeouts/retry limits. The cleanup action remains pinned and runs if either
the workspace or Docker filesystem has less than 40 GiB available or if
measurement fails. The threshold is deliberately conservative and must be
adjusted using actual disk measurements, not an assumed runner specification.

Browser execution uses two workers, at file granularity (fullyParallel
remains false). Suites with beforeAll fixtures retain sequential tests
within each file. The shared stack still makes this an experiment: resource
contention and cross-file state interactions must be checked. Compare all 69
tests and elapsed time, not merely green status; repeat on another genuine
change before calling the improvement stable. Do not introduce retries,
skip failures or reduce coverage to make this change pass.

Potential future work: reuse verified images between build and browser jobs
while measuring artifact transfer costs; avoid exporting competing BuildKit
caches with the same scope; profile shard imbalance. These are deliberately
not mixed into this candidate.

References: https://playwright.dev/docs/test-parallel,
https://docs.docker.com/build/cache/backends/gha/,
https://docs.github.com/en/actions/reference/runners/github-hosted-runners.

## Dependency cache correctness follow-up

The prepare job previously installed on a cache miss, but the thirteen matrix
jobs consuming the same composite action did not. An evicted, unavailable or
partially restored cache could therefore leave a job without usable dependencies.
The composite now owns installation on every miss, re-applies patches on exact
hits and verifies the provider runtime on both paths. The cache key includes
OS, architecture, pinned Node version, workspace manifests, lockfile and patch
inputs. Partial restores of installed modules are removed, and obsolete output
commands are replaced by GITHUB_OUTPUT. Automatic setup-node package-manager
caching is disabled because this composite already manages its cache.

This is a correctness change, not a measured speed improvement. The versioned
key causes a cold cache once per scope; dependent jobs may independently install
if the prepare job's cache is unavailable. Exact-hit and cold-install logs must
be verified before promotion. Existing checks and test counts stay unchanged.
References: https://github.com/actions/cache and
https://github.com/actions/setup-node/blob/main/docs/advanced-usage.md.
