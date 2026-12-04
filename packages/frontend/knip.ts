import type { KnipConfig } from 'knip';

const config: KnipConfig = {
  // Workspace CLIs invoked by npm scripts.
  ignoreBinaries: ['knip', 'vue-tsc', 'vitest', 'playwright', 'oxlint', 'vite'],
  entry: [
    // Colocated unit tests and standalone maintenance tools.
    'src/**/*.{test,spec}.{ts,tsx}',
    'scripts/profile-startup.mjs',
    'scripts/seed-dashboard-audit.mjs',
    'scripts/audit-ui-references.mjs',
    'scripts/audit-ui-references.test.mjs',
    // Explicit secondary Knip CLI configuration, not an application import.
    'knip.audit.ts',
    // Vite reads this file as raw text and emits a versioned service-worker asset.
    'src/lib/service-worker.js',
  ],
  ignore: [
    'wallaby.js',
    'tests/**/**',
    'e2e/**/**',
    // Shared primitive retention policy; the separate audit config exposes this area.
    'src/components/lib/**/**',
    // Loaded by a <script src="/config.js"> tag in index.html, which knip does
    // not follow. The self-host container entrypoint overwrites it at boot.
    'public/config.js',
  ],
  ignoreDependencies: [
    // needed for build
    'vue-tsc',

    // peerDependency of v-calendar
    '@popperjs/core',
  ],
  rules: {
    // Existing barrel aliases may intentionally export a component under two names.
    duplicates: 'off',
    // Existing unused-code findings are warnings pending reference and runtime
    // review. Vue support is enabled by the installed Vue dependency; a green
    // job is not proof that the reported files are all used or safe to delete.
    files: 'warn',
    // Keep the existing severity until each dependency is reviewed.
    dependencies: 'warn',
    devDependencies: 'warn',
    // Preserve the existing warning policy for exported symbols.
    exports: 'warn',
    nsExports: 'warn',
    types: 'warn',
    nsTypes: 'warn',
    // International bank sync is intentionally hidden from the Indonesian-first
    // interface, but its API models remain for existing connections. Their
    // idle/completed statuses are expected to be unused by the visible UI.
    enumMembers: 'warn',
  },
};

export default config;
