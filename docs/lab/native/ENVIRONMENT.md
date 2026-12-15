# Lajur. Native Android: cloud setup and recovery

Scope: an Android Kotlin/Compose lab with synthetic data only. No real
backend, credential, upload to an app store, or change to the shipping web
client. No owner's computer, Android Studio, WSL, Docker, or emulator is
needed for host CI. This page describes the first setup checkpoint, not
acceptance of the app or release pipeline.

## Exact recovery (G-N0, 15 December 2026 WIB)

| Purpose | Verified commit | Verified tree |
| --- | --- | --- |
| Accepted maintenance, protected `main` | `86d901d39f03668ab4f02100f0aa4dfbcd6d1d56` | `9c823fbb0ca51f6506127b3e1252b3ebc400abb8` |
| Native handoff and isolated candidate base | `fffd7b52a8b935c7c27cc2724a8d18eec430648e` | `1c30b69c12030a9bae7c803d22f0ae75ea3d4bcc` |
| Last locally built web comparison source, not native | `3f19afa12a51723886f3807238986538edc23b91` | `b37531d6716cf3e2bfb18272c05bf299128abb12` |
| Owner's design sources (read-back, separate branch) | `b98904ce616659172d7a3193a0cb4bd032baaa55` | `20cdc1f28889ecdc2f4471eea5201e240f276136` |
| Previous R04 synthetic web CI | `da2f3227301f00fabc8ad4aedf5adffb1a7949b1` | `e3414a476bef143091256a792c935d10e3f306cf` |

The candidate branch is `lab/lajur-android-native`; one integrator writes its
ref. The clean isolated checkout was first opened at `fffd7b52`, with
`main`, `3f19afa`, and `da2f322` all confirmed ancestors. The handoff is
also 22 commits beyond the live `lab/worthful-ui` head `2bb1adc`; there is
no newer branch to merge on that basis. The last two commits beyond
`3f19afa` add archive, visual study and study QA, not application runtime
or API source. D039 is a separate authority for design (its branch is not
merged). [Draft #163](https://github.com/man612/Kasana/pull/163) remained
review-only at `6a4bafbab3010d8ee624496f66064d20f59d6e20` and was not
touched. No branch, PR, test or report from those tracks establishes native
parity. [R04 CI](https://github.com/man612/Kasana/actions/runs/49486644721)
is browser evidence only.

Repository instructions used: [root AGENTS](../../../AGENTS.md),
[engineering](../../ENGINEERING.md), [pre-release policy](../../PRE-RELEASE-DATA-POLICY.md),
[maintenance exit](../../MAINTENANCE-EXIT-REGISTER.md),
and the later [native handoff](../native-handoff/START-HERE.md) over
the [historical Worthful handoff](../WORTHFUL-UI-NATIVE-HANDOFF.md).
The base had no nested AGENTS files or Android/Gradle project. Inventory
checked: 173 manifest rows have SHA-256 metadata; 157 screened originals
correspond to 115 JSON and 42 JavaScript archive entries, plus an archive
README; 10 raw traces and six host configs are deliberately local-only.
The 23 Markdown reports and nine companion JSON files are historical
evidence, not replays. No read of the original workstation files or
independent original-byte verification was done for this setup. The
separate unresolved default-branch advisory context and latest exact
device proof are not certified here. The app lane owns the full route,
widget, domain and finance evidence; this checkpoint does not waive it.

## What the cloud can actually run (G-N1)

The reusable private Codex configuration is **Lajur. — Android Native**.
Setup verified access **Only me**, sole **man612/Kasana** repository,
no registered secrets, no SSH against the owner's computer, and no
unrestricted internet. The Sol Medium setup draft is unpublished while
tools and smoke are verified. The private setup probe observed Debian 13
Linux x86-64, four CPU quota, 32 GiB memory limit, approximately 60 GiB
disk, Java 21 runtime but no full JDK (`javac` and `jlink` absent), no
SDK. A separate cloud working host observed nine visible logical CPUs,
9.7 GiB memory, approximately 58 GiB free disk, Java 21.0.13.1, Node
24.24.0, and no CLI Android SDK or KVM. These are different hosts.
A saved configuration must not be marked accepted until a separate task
started from the published configuration actually runs the smoke.

The first CI target uses JDK 17, Android SDK platform 35 and build-tools
35.0.0, and the repo-pinned Node 24.22.1. See pinned Gradle and dependency
files under `apps/android`. [Google's AGP 8.10 compatibility
table](https://developer.android.com/build/releases/agp-8-10-0-release-notes)
specifies Gradle 8.11.1 and JDK 17 as its baseline; this is not proof of
resolution for this project. The existing
[Ubuntu 24.04 runner inventory](https://github.com/actions/runner-images/blob/main/images/ubuntu/Ubuntu2404-Readme.md)
lists the Android components; the job verifies the installed binaries
rather than guessing. CI does not install an SDK or accept terms.

For a **dedicated** Linux x86-64 Codex environment the repository provides
these setup hooks from its root. They are not scripts for the owner's phone
or computer.

```bash
bash scripts/lab/native/install-jdk.sh
bash scripts/lab/native/install-android-sdk.sh
```

The full [Temurin JDK 17.0.21.1+2 archive](https://github.com/adoptium/temurin17-binaries/releases/tag/jdk-17.0.21.1%2B2)
and [Google command-line tools archive](https://developer.android.com/studio/)
15859902 are checksum-pinned in their respective scripts. Hooks use
dedicated home paths and do not touch a shared SDK or global packages.
Keep the cloud's network restricted to needed HTTPS repositories and
download redirects; no production origin or API credential is required.

A pre-provisioned SDK with the selected platform/tools is reused. If a
fresh private SDK is needed, the SDK hook verifies its command-line
archive, then exits **4** if the dedicated SDK does not contain the
Android SDK license. It does not script license acceptance, copy another
installation's licenses, or force tool downloads through a policy denial.
An authorized operator may review the terms in the exact setup environment
using the printed `sdkmanager --licenses` command if necessary. Do not
request a password, certificate, raw token, or acceptance on someone
else's machine. This does not block the independent public standard
runner that already provides the SDK.

For a new task after publication, copy no old working files. Verify the
exact branch/SHA then run a smoke under the installed tool paths:

```bash
export LAJUR_ANDROID_EXPECTED_SHA="$(git rev-parse HEAD)"
bash scripts/lab/native/start-environment.sh bash -c '
  cd apps/android
  ./gradlew --version
  ./gradlew --no-daemon --max-workers=2 :app:assembleLabDebug :app:testLabDebugUnitTest
'
```

Use the expected candidate SHA from the GitHub receipt for strict replay
(rather than taking whatever local revision happens to be present).
Private configuration controls are in
[Settings → Codex Cloud → Environments](https://learn.chatgpt.com/docs/environments/cloud-environments).
Publish the checked private configuration only after setup/smoke succeeds.
Then start a **new** private task to verify reuse. Neither publication
nor new-task reuse had been proven at this checkpoint.

## Candidate CI and evidence (G-N2)

The [Android Native Lab workflow](../../../.github/workflows/android-native-ci.yml)
runs on standard public Ubuntu 24.04 for Android-only paths on the sole
candidate branch and matching internal PRs. A PR merge revision is not
the push commit; the workflow records the actual checked revision and
tree. The public standard-runner rule is documented in
[GitHub Actions billing](https://docs.github.com/en/actions/concepts/billing-and-usage);
no larger runner, paid API, emulator, external signing service, or
production credential is used. Existing required checks are unchanged.
The CI token is read-only, no production signing secrets are attached,
and archives have one-day retention.

The wrapper validates startup. Assemble, host-rendered Compose/UI tests,
and lint must succeed before publishing. The collector verifies expected
package, SDK versions, lab/debug variant indicators, signature, permission
absence except the private receiver declaration, actual APK bytes, JUnit
summary, and real PNG files. The archive deliberately includes only the APK,
rendered previews, an offline index, and public provenance/checksums.
Job and artifact receipts belong with their exact SHA, not with an
uncommitted checkout or another run. The first fresh runner and a repeat
demonstrating cache reuse must be recorded separately; dependency caches
are not equivalent to saving a complete environment. Android install,
activity behavior on hardware, renderer/shader parity, TalkBack, frame
pacing, widths, JDK+SDK rerun and stable in-place update each require
their own evidence.

On a phone, after a successful run, open **Actions → Android Native Lab
→ run → Artifacts**, download the ZIP and extract it. Open `index.html`
and its neighboring `previews` together if the file viewer supports it.
It is an index for real renders, not an online preview or APK emulator.
The included `lajur-lab-debug.apk` is synthetic, debug-signed for that
runner, and not an installable production release. This workflow does
not prove successive ephemeral debug builds share a signing certificate,
and users should not uninstall an app to bypass a signature mismatch.

### Checkpoint verification and limits

- Scope: setup/startup scripts, synthetic evidence collector, Android-only
  CI. No remote changes were performed by the setup lane itself.
- Actual model for this batch: GPT-6.2 Sol, Medium.
- Local setup validation: Bash syntax; inventory reports missing SDK;
  strict startup blocks missing SDK (exit 3); wrong expected revision
  rejected (exit 1); invalid collector invocation rejected (exit 2).
- Fresh/warm hosted build, lint, host PNG collection, signed APK readback
  and phone download: **not yet evidenced by the setup checkpoint**. A
  subsequent success receipt must state the actual run, SHA and digest.
- No native security/financial parity, device measurements, stable signing
  key, update channel, or publication is established by these scripts.

### Actual isolated hook rehearsal (15 December 2026 WIB)

A new disposable Linux cloud home was used, not the owner's machine and
not the private reusable configuration. The full JDK17.0.21.1+2 archive
matched its published SHA-256. `java`, `javac`, and `jlink` executed,
and the installer exited 0 at 23.749 s cold and 0.336 s on repeat.
The Google command-line tools archive matched its published SHA-256
and staged successfully; setup intentionally exited 4 at 16.501 s
cold and 0.057 s on repeat because the disposable home had no reviewed
SDK license. No license directory or acceptance was created. Startup
then used the installed full JDK and correctly exited 3 for the missing
Android platform and build-tools. This proves setup, repeatability and
the license stop, not a working platform SDK, Android build, or reuse
from a published Codex configuration. `actionlint` v1.7.12 validated the
Android CI workflow locally. No Docker executable was available for the
unrelated Compose-boundaries script; no Compose source was changed.
