# Mobile stack matrix · first portable boundary

Candidate decisions, not a release lock. Parent Android source checkpoint: tree
`ad503a4494ec80d3b2db917592d5a59edbed1673`. Compare the succeeding exact commit with that tree. Keep the application, Lab flavor, ViewModel, fixture projection and navigation on Android. Share only what both clients exercise now.

| Layer | Selected version / target | Basis, license and boundary |
| --- | --- | --- |
| Build | Gradle 8.11.1, JDK 17, AGP 8.10.1, API 35, min 26 | [AGP compatibility](https://developer.android.com/build/releases/agp-8-10-0-release-notes). Gradle and Android build plugin Apache-2.0; vendor JDK and SDK terms separate. Wrapper JAR and distribution checksums in repository/CI. No automatic license acceptance. |
| Kotlin | Kotlin/KMP and Compose compiler plugin 2.2.21, JVM target 17 | [KMP compatibility table](https://kotlinlang.org/docs/multiplatform/multiplatform-compatibility-guide.html). Apache-2.0. App keeps Android application + Kotlin Android plugins, shared library uses [Android KMP library plugin](https://developer.android.com/kotlin/multiplatform/plugin) 8.10.1 with host tests. No Android flavor/resources required inside common code. |
| Android Compose | BOM 2025.05.01, UI/Foundation 1.8.2, Material3 1.3.2, Activity 1.10.1, Lifecycle 2.8.7 | [BOM mapping](https://developer.android.com/develop/ui/compose/bom/bom-mapping). AndroidX Apache-2.0. Existing navigation state, direct Compose drawing and system controls, no WebView. JUnit 4.13.2 (EPL-1.0), Robolectric 4.14.1 (MIT), org.json 20250517 (public-domain project declaration) are test scope. |
| Shared Compose | org.jetbrains.compose 1.8.2: runtime, foundation, ui | [Upstream release](https://github.com/JetBrains/compose-multiplatform/releases/tag/v1.8.2). Apache-2.0. Chosen for the matching Android generation, not newest-version preference. Published 1.8.2 module metadata for all three lists ios_arm64 and ios_simulator_arm64. Declared dependencies include Skiko 0.9.4.2, coroutines-core 1.8.0 and JetBrains Lifecycle runtime-compose 2.8.4. Declared constraints are not a resolved graph, binary compatibility proof or a transitive license audit. |
| iOS | iosArm64 and iosSimulatorArm64, static LajurShared; simulator-only SwiftUI host, deployment setting iOS 15.0 | [Native target support](https://kotlinlang.org/docs/native-target-support.html). Xcode 26.0.1, iOS 26.0 simulator on Apple silicon requested, not a minimum user OS claim. Apple SDK/tool terms apply. No Intel artifact, CocoaPods, signing, device app, IPA or Store configuration. |
| Deferred | Ktor, serialization plugins, database, navigation framework, Haze / Backdrop | No network, token, second data authority or effect dependency is needed for this trial. Before adding any: verify release tag, exact Apple/Android artifacts, costs, advisories, licenses and both runtime paths. No effect library qualified by inference. |

### Source and test boundaries

- `apps/android/tools/freeze-ledger.mjs` validates three upstream source digests and replays the generator in a temporary location at 2026-12-15T11:00:00Z, Asia/Jakarta. The reduced synthetic asset SHA-256 is `a395191ea0e5834bce023ebae8f8e861043bdac5eacc508836fbab9f6b32d0f9`. Six accounts, 572 posted rows and IDR 101,288,000 closing total; three planned records stay outside actuals. No real account, backend, auth session or live mutation.
- `shared/src/commonMain`: Compose amount editor, deterministic trial state, strict positive ASCII 1–12 digit whole-IDR parser, checked addition, period grouping and Unicode minus. No Java, Android Context, Apple host type or platform storage. Display fractions/coordinates are not financial arithmetic. The web parser's historical scientific-notation quirk is **not** adopted as a new behavior. Do not use this lab input or JSON projection as production serializer, arbitrary currency, FX, investment scale, rounding or server validation.
- `app/src/lab`: the same editor and parser feed the expense/income/transfer draft. Android continues to own session, picker, IME, loading and temporary save. Arithmetic and ID checks in this local simulation do not replace backend rules. Process-death recovery, backend error recovery and credentials remain outside this slice.
- `shared/src/iosMain`: one ComposeUIViewController. `apps/iosApp` references the exact prelinked static simulator framework. This avoids a second implicit Gradle invocation and embedded duplicate runtimes. Build the framework from the checked-out SHA **before** Xcode; a plist SHA alone cannot prove the framework is fresh. The simulator workflow uses its booted UDID; normal local Kotlin test defaults are not changed.
- `RupiahTest` exercises checked extremes, invalid input, exact formatted before/after, repeat and signed cases. Android and XCTest check matching balances and controls in the same composable. [Compose iOS accessibility](https://kotlinlang.org/docs/multiplatform/compose-ios-accessibility.html) informs semantics; actual testTag bridging, focus, keyboard and rendering still require simulator/device evidence.

### Reproduce and interpret

Run from `apps/android` with a pre-provisioned SDK and the pinned Node/JDK:

```sh
./gradlew :shared:testAndroidHostTest :app:testLabDebugUnitTest :app:assembleLabDebug :app:lintLabDebug
```

On an authorized macOS runner use the repository smoke script under `scripts/lab/native-ios`: shared Native tests, debug simulator framework and Xcode LajurLab/LajurLabUITests. Any skipped, absent, stale or zero-test result leaves I-R1 open. A host JUnit diagnostic only proves its own scenarios; Linux cannot validate Xcode, Swift import naming, Apple linking, simulator runtime or physical responsiveness.

The wrapper is pinned; full transitive dependency locks, artifact verification, vulnerability and third-party notice review remain **open** pending real platform resolution. Upgrade one compatible layer at a time, compare exact graphs and re-run both jobs plus a deliberate visible shared-token change on the new SHA. No release, AGPL clearance, signing, compliance, production security or parity conclusion follows from this matrix.
