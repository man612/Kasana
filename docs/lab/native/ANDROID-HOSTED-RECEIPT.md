# Verified Android lab receipt — 15 December 2026 WIB

Source [433e29463908414b8547089268d96abd51d10aaf](https://github.com/man612/Kasana/commit/433e29463908414b8547089268d96abd51d10aaf),
tree `5a231fe0210de4df0c37a1d4be91fbeeef4ca1fb`.
[GitHub run 49593021090, job 152715341185](https://github.com/man612/Kasana/actions/runs/49593021090/job/152715341185):
**SUCCESS**. Gradle built the APK, ran the Android app tests, executed shared
Kotlin tests on the Android host, rendered the real Compose activity and ran
Android lint. Warm Gradle invocation reported 17 s. The earlier exact cold
Android build reached Gradle PASS but its packaging job failed; see
[STATUS](STATUS.md). Do not inherit an exact-build pass across tree changes.

## Artefact readback

| Evidence | Verified result |
| --- | --- |
| App tests and shared Android host tests | 11 + 3 executed; failures/errors/skips all zero |
| Compose host render | 9 PNG files: dashboard light and dark; Accounts, Journal, Analysis; amount editor, account picker, shared trial before and after |
| APK | Synthetic-only debug app `id.lajur.lab`, version code 1, min SDK 26, target SDK 35; no unexpected permissions |
| APK SHA-256 | `350fdfcd116e83d1b8e028b8ce9807ae7d5f551e1385408deb91bf03875fbe74` |
| Lab signing certificate SHA-256 | `6282f80e7de3c193693c5934c416644d33cdbffeffec9f88df4372a63aff4b46` (ephemeral; no stable update proof) |
| [GitHub archive 16905387802](https://github.com/man612/Kasana/actions/runs/49593021090/artifacts/16905387802) | 9,437,503 bytes; retention through 16 December 2026, 23:44:40 WIB |
| Archive SHA-256 | `6750de07d2a0fa77d4408b47802a3dde08543691140a5978a68ca7b500b6ec31`; archive CRC and all 15 entry hashes independently rechecked |

The shell/data are real Compose rendered by Robolectric, **not** screenshots
from a physical phone. Editor/picker screenshots capture the window; they do
not prove physical glass/compositor behavior. No runtime FPS, device install,
stable upgrade, real-data support, external safety or owner visual acceptance
follows. The older iOS simulator run is separate and provides no Android or
physical-device equivalence. No public release, tags, production signing or
deployment.
