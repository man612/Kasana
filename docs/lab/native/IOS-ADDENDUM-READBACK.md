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
