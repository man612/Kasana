# Lajur. Native Android — candidate lane

> For Android UI the [Living Ledger design system](../../design-system/README.md) and [LL-00–09 decision register](../../design-system/decisions.md) supersede conflicting earlier visual defaults and experiments below. Financial, route and release gates remain binding. The 23 Dec governance-only task does **not** authorize UI implementation, APK, integration-branch push, merge or deployment; later implementation/distribution requires separate scope. Preserve this history.

This branch is an isolated Kotlin/Jetpack Compose lab. The web app remains the
fallback; this work does not change main, PR #163, Greenfield, backend, deployments
or live data. Any lab APK is synthetic-only and is not a release.

Start with the [consolidated owner directions and gates](EXECUTION-MANDATE.md).
Android is the design exploration platform; KMP/CMP targets Android and iOS.
The legacy Vue app is a functional oracle, comparator and temporary fallback,
not an implementation target for the shared design contract.

## Recovery receipt (G-N0)

Verified 15 December 2026 WIB with the public GitHub ref and a clean checkout
before the first native change. Main and all comparison refs are read-only.

| Role | Exact source |
| --- | --- |
| Candidate base | [Native handoff fffd7b52](https://github.com/man612/Kasana/commit/fffd7b52a8b935c7c27cc2724a8d18eec430648e), tree `1c30b69c12030a9bae7c803d22f0ae75ea3d4bcc` |
| Accepted maintenance baseline | [Main 86d901d](https://github.com/man612/Kasana/commit/86d901d39f03668ab4f02100f0aa4dfbcd6d1d56); 15/15 maintenance disposition does not qualify Android |
| Web experiment baseline | [3f19afa](https://github.com/man612/Kasana/commit/3f19afa12a51723886f3807238986538edc23b91); production-mode build was local web, not Android initialization |
| Prior lab | [da2f322](https://github.com/man612/Kasana/commit/da2f3227301f00fabc8ad4aedf5adffb1a7949b1); hosted ~60 Hz browser evidence, not physical Android |
| Design authority | [D039 documentation ref b98904ce](https://github.com/man612/Kasana/tree/b98904ce616659172d7a3193a0cb4bd032baaa55/docs), separate history, plus the owner's newer native decisions in the master handoff |
| G7 | [Draft PR #163](https://github.com/man612/Kasana/pull/163), review-only, distinct writer and branch |

Git ancestry checks returned 0 for main, the web experiment, and the prior lab
as ancestors of the candidate base. The handoff's two commits beyond the tested
web snapshot only touch the lab documentation and archive. There was no Android
application, Gradle build, or Android candidate ref at recovery; the handoff
preview is HTML. A separate local candidate ref, `lab/lajur-android-native`,
is the only intended writing branch. No copied historical patch was reapplied.

## Evidence and authority

- Repository rules: [AGENTS](../../../AGENTS.md), [engineering](../../ENGINEERING.md),
  [pre-release policy](../../PRE-RELEASE-DATA-POLICY.md), [maintenance exit](../../MAINTENANCE-EXIT-REGISTER.md).
- [Native master handoff](../native-handoff/START-HERE.md), [R04 evidence](../evidence),
  [prior technical handoff](../WORTHFUL-UI-NATIVE-HANDOFF.md).
- Tracked archive is not a re-verification of the 173 original machine files.
  Private host configuration, large original traces and any expired hosted
  archives are not required to build the isolated synthetic candidate and must
  not be copied into the public repository.
- Sol Medium: recovery/setup/build logistics. Astra 6.3 High: Kotlin/Compose
  implementation and technical decisions. One isolated checkout; disjoint
  source scopes; lead integration. Model assignment is not acceptance.
- [First verified Android APK and preview receipt](ANDROID-HOSTED-RECEIPT.md).
- [Physical phone test and performance evidence](PHONE-PERFORMANCE-CHECK.md).
- [Verified release-like Android Profile APK receipt](ANDROID-PROFILE-RECEIPT.md).
- [Latest owner gate: reconstructed Compose render before another trial APK](COMPOSE-RECONSTRUCTION-PREVIEW.md).
- [Feature parity and integration gates](FEATURE-PARITY.md) track what the lab
  must not imply. Main remains protected; no public tag, release, or deploy.
