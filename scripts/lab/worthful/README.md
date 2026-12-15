# Worthful UI synthetic lab
Experimental source checkpoint, not release. See [engineering handoff](../../../docs/lab/WORTHFUL-UI-NATIVE-HANDOFF.md).
Run from a clean isolated checkout with repository-pinned Node and npm ci. No database, Docker, WSL, real accounts, or real backend needed. Never expose these synthetic development servers publicly.
From repository root:
```sh
npm ci
cd packages/frontend
npx vite --config vite.worthful-lab.config.mjs --mode native-lab
```
Loopback http://localhost:18766/dashboard. Separate terminal from repository root: install Chromium with the repo Playwright CLI if needed. Optional LAB_CHROME_PATH points to locally installed Chrome.
```sh
mkdir -p scripts/lab/worthful/.runs
cd scripts/lab/worthful/.runs
node ../qa/verify-native-touch-r04.mjs http://localhost:18766 r04
node ../qa/verify-journal-mount.mjs http://localhost:18766
node ../qa/verify-retained-journal.mjs http://localhost:18766
node ../qa/verify-journal-scroll-performance.mjs http://localhost:18766
node ../qa/perf-all-menus-repeat.mjs http://localhost:18766 r04
node ../qa/verify-r01-anatomy.mjs http://localhost:18766
```
Production-like build: from packages/frontend, run npx vite build --config vite.worthful-lab.config.mjs --mode native-lab-production, then npx vite preview --config vite.worthful-lab.config.mjs --mode native-lab-production (loopback 18771). Stop if memory is low; this is NOT the real production build or deploy. The isolated output directory .dist/ must not serve a real backend. Do not overwrite the stable local PWA. TLS/phone pairing is not included. Fixture generator is date-dependent, financial writes blocked, synthetic settings held in memory, unknown API returns 404. Generated data and QA runs ignored by git.
Historical evidence in docs/lab/evidence is not exact-head acceptance. journal-scroll-performance.json is a rejected measurement experiment; do not treat as accepted. Retained lifecycle test and full typecheck/build still need verification.
