# Android lab profile sample — 16 December 2026 WIB

Owner device feedback on debug `433e294`: visual and perceptual performance
**not accepted**. The current round targets the Android foundation and preserves
Vue, iOS readiness, accepted design decisions and financial functions.
[Audit and changes](PERFORMANCE-AUDIT.md) · [phone test guide](PHONE-PERFORMANCE-CHECK.md).

## Exact build evidence

- Source [2ee1317ca9349fb1a569316641af6210f06ea2f0](https://github.com/man612/Kasana/commit/2ee1317ca9349fb1a569316641af6210f06ea2f0),
  tree `79d3b8216c0402245d525579ba8bf95562fada1b`. Hosted
  [run 49598439980, job 152734754171](https://github.com/man612/Kasana/actions/runs/49598439980/job/152734754171)
  **SUCCESS**: Debug assemble, lint and 18 app + 3 shared host tests, zero
  failures/errors/skips; Profile assemble and lint **1m23s** for its combined
  Gradle invocation. Executed `minifyLabProfileWithR8` and
  `optimizeLabProfileResources`; mapping shows 86 renamed lab classes.
- [Profile evidence artifact 16907807842](https://github.com/man612/Kasana/actions/runs/49598439980/artifacts/16907807842):
  1,130,904 bytes, ZIP SHA-256
  `e193e977824893213ce244a7f961769c22ee929c3400e79002fa549b26822ed4`.
  ZIP checksum, CRC and every listed member hash independently checked.
- Signed APK `lajur-lab-profile-sample.apk`: 1,124,972 bytes,
  SHA-256 `e95df69ecf07735b44c8ce18ac2986c35c7ed9bf2db7c148f6ae4f0e2efed94f`;
  signer SHA-256 `3be7c8ca8bda1ebae18b59e331636e1e5e9956b8f923d316c9e32427a2e1937c`.
  R8 mapping SHA-256 `090367e8a3d3c1148a3deea6b019bdb8b6436f5bbf2a53e71ba3ca3b49c1648e`.
  Final manifest: `id.lajur.lab.profile.sample`, version `0.1.6` (code 6),
  non-debuggable, shell-profileable, no Internet, no backup. It installs
  separately from the Debug app. Signer is disposable; stable signing/update
  is **not set up**, and no production/lab stable signing key was created.
- [Debug/Compose host evidence artifact 16907218219](https://github.com/man612/Kasana/actions/runs/49598439980/artifacts/16907218219):
  SHA-256 `467c1e6e712f6b424f677d753dee9c27b2ebb6cc7ff6540d03587391cbdb4b5c`.
  Matched before/after host PNGs are from real Compose with the same fictional
  fixture; these are not recordings, GPU blur evidence, or physical results.
- Earlier [d22 Android run 49597794795](https://github.com/man612/Kasana/actions/runs/49597794795)
  produced host evidence but failed the Profile manifest label merge.
  The narrow label merge fix and default-false debugging verification passed
  on the successor, not retroactively on the failed run.

## Open acceptance

Embedded profile material was detected; an app-specific generated Baseline
Profile and its impact are **not verified**. Phone install and release-like
physical A/B, Perfetto/jank metrics, perceived responsiveness, visual owner
review and in-place update evidence are **not passed**. Profile sample is
only for fictional data; do not use it as a production app or ask users to
disable Play Protect. No App Store/Play release, spend or Vue cutover.
