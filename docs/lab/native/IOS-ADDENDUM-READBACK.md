# IOS-ADDENDUM-READBACK — 15 December 2026 WIB

## I-R0: current checkpoint, not a restart

At receipt of the addendum, both local and remote native refs started at
`fffd7b52a8b935c7c27cc2724a8d18eec430648e`, tree
`1c30b69c12030a9bae7c803d22f0ae75ea3d4bcc`. The candidate branch already
existed, with uncommitted Android Gradle/build, Compose screen/editor, model,
synthetic fixture generator, CI and evidence scripts in the isolated worktree.
Whole-app compile using Kotlin/Compose against host jars had been diagnostic
only. No installed or released APK, physical Android or iOS proof was
established at receipt. Preserve that Android work and its actual check
results; do not transfer a passing result to a changed commit.

The current Android private environment draft is reused. Sol Medium handles
tooling/CI; GPT-6.3 Astra High handles shared implementation. The separately
paused Greenfield web track, main, #163 and the handoff ref remain untouched.

## Portability seam and alternatives

| Observed Android boundary | Keep or extract |
| --- | --- |
| Activity, Bundle, launcher, back and window setup | Keep as thin Android host; Swift/UIKit entry owns the iOS equivalent. |
| Shared Compose content and state-shaped interactions | Extract a working slice incrementally to common Kotlin/Compose. A balance-to-editor round trip must prove one shared implementation; a second Swift screen does not qualify. |
| Java date/locale formatting, Android JSON, asset load, Android glass capability | Keep adapters at platform edges initially. Do not move JVM/Android imports to common or copy a business rule into both hosts. |
| Money/analytics | Only checked integer math for the deliberately bounded IDR lab contract; do not generalize it to FX or investment precision. Require golden parity on JVM and Native before real integration. |
| Android flavor, resources, permissions, APK tooling and host tests | Leave owned by Android. Keep existing manifests and tests while adding the shared foundation; share rules, not build packaging. |

Start with a minimal shared native Compose slice plus thin Swift host; keep
deep glass/navigation interop optional until physical input, contrast and
latency are proved. Alternative iOS SwiftUI shell is appropriate only for a
localized platform control with measured benefit and clear navigation
ownership. Retaining a working Android-only seam is acceptable when a specific
iOS blocker is reported honestly. Neither a metadata build nor a folder tree
is I-R1.

Evidence basis: [KMP version compatibility](https://kotlinlang.org/docs/multiplatform-compatibility-guide.html),
[Compose compatibility](https://kotlinlang.org/docs/multiplatform/compose-compatibility-and-versioning.html),
[direct Xcode integration](https://kotlinlang.org/docs/multiplatform/multiplatform-direct-integration.html),
[GitHub public standard runner specs](https://docs.github.com/en/actions/reference/runners/github-hosted-runners).
A standard public macOS ARM runner is documented; choose actual Xcode/runtime
from the job inventory. Linux does not run Xcode or prove Apple binaries.

## What counts

- **I-R1 OPEN:** same source SHA for Android and Apple, nonzero shared test
  executions on JVM/Native, actual linked iOS app launch, visible expected
  balance, interaction with shared editor and persisted-in-session display,
  real PNG/receipt with exact image and Xcode/runtime. Retained Android CI
  must still run. Size of the smoke does not imply full cross-platform UI.
- **I-R2 OPEN:** migrate the four Android destinations and editor in safe
  increments, all with the same synthetic fixture, then prove keyboard,
  focus, overlay, accessibility and Android regressions on both hosts.
- **I-R3–I-R5 OPEN:** no signing, fees, enrollment, review submissions, beta,
  App Store release or Vue cutover. See the [iOS release policy matrix](IOS-RELEASE-READINESS.md).

The Vue app remains the source of comparison and the usable fallback. Retire
its presentation only after complete measured parity, recovery and rollout
planning, and a separate owner decision. Backend, authentication, tenancy,
database, API and public support/privacy/recovery paths are not retired by a
frontend decision.

## Standard macOS lane, no Mac required from the owner

[GitHub documents](https://docs.github.com/en/actions/reference/runners/github-hosted-runners#standard-github-hosted-runners-for-public-repositories)
the standard `macos-15` ARM64 public runner (three M1 vCPUs,
7 GB RAM and 14 GB nominal SSD). Standard public compute is free
per [GitHub billing](https://docs.github.com/en/actions/concepts/billing-and-usage);
disk available to the process and job queue delay are measured, not
promised. No larger runner, third-party remote Mac or Apple membership.

The [ARM macOS 15 runner inventory](https://github.com/actions/runner-images/blob/main/images/macos/macos-15-arm64-Readme.md)
observed 15 December lists image version `20261207.0585.1`, exact
Xcode 26.0.1 build 17A400, and an installed matching iOS 26.0 simulator
with iPhone 17. We prefer this to macOS 26 because its
[ARM inventory](https://github.com/actions/runner-images/blob/main/images/macos/macos-26-arm64-Readme.md)
on the same date lists the Xcode 26.0.1 application but not an installed
26.0 iPhone runtime. Kotlin 2.2.21's Xcode 26
[support notes](https://kotlinlang.org/docs/whatsnew2220.html)
admit this conservative first candidate, not Xcode 27 or every
future minor. Any pinned item missing in the real runner will fail
admission; it will not silently download macOS tools or Apple assets.

The [iOS simulator workflow](../../../.github/workflows/ios-native-smoke.yml)
checks out the exact revision, validates the Gradle wrapper, checks
available tools and free disk, starts an installed simulator, runs
Kotlin/Native tests and links the Apple silicon simulator framework.
It then uses the actual Xcode scheme and runs XCTest without provisioning.
Expected evidence is a UI interaction on the shared Compose screen,
including before/after attachments and a source SHA stamped in the
simulator bundle. **Raw XCResult, signed binaries, provisioning,
API credentials and IPA files are not uploaded.** The workflow
publishes only assertion summaries, checked PNGs, exact source provenance
and SHA-256 checksums in a bounded one-day evidence ZIP. GitHub only
[enables new manually dispatched workflows on the default branch](https://docs.github.com/en/actions/how-tos/manage-workflow-runs/manually-run-a-workflow);
we use the authorized candidate branch push without altering main.
The first simulator run is cold; caches and repeated proof require
evidence on the same source, not a generic claim from Gradle setup.

At I-R0: source/design/provenance and the supported runner route
identified; physical iPhone, real app security, finance parity and
App Store evidence not run. Signing, distribution readiness and
license/rights are separate open gates; see the [actual license](../../../LICENSE),
[Apple terms](https://developer.apple.com/support/terms/) and
[review guidelines](https://developer.apple.com/app-store/review/guidelines/).
No compatibility conclusion, relicense, store login, signing identity,
app publication or fee is authorized. Actual I-R1 run SHA, toolchain,
test counts, screenshot digests and remaining scope belong in the CI
receipt.
