# Android lab optimized build and measurement scope

The Profile app is still a synthetic isolated experiment. It is a
separate Android package and does not replace the old Debug app, web
client, data, backend, or production signing. A working APK here is
not UX acceptance, a claim that reported lag is fixed, or a release.

## What compiles and what reaches the Android phone

| Kind | Package | Signing / use |
| --- | --- | --- |
| Existing Lab Debug | `id.lajur.lab` | Existing debug tests/renders and debug-signed artifact stay unchanged. Do not uninstall it to test Profile. |
| CI Profile sample | `id.lajur.lab.profile.sample` | R8 + resource shrinking, non-debuggable, `profileable` for shell; disposable certificate per run. Installs side by side with existing Debug; one-off evidence, not an update channel. |
| Future stable Profile | `id.lajur.lab.profile` | Same release-like configuration, different ID from Debug and sample. Reserved until an owner-controlled dedicated lab certificate and fingerprint are approved. Owner key never enters the public CI lane. |

The [Android workflow](../../../.github/workflows/android-native-ci.yml)
still runs Debug assembly, its unit and Compose rendering tests, shared
JVM tests, and Debug lint. It verifies and publishes that artifact first.
The separate push-only Profile step runs `assembleLabProfile` and
`lintLabProfile`. The ordinary Release Gradle variant is disabled here.
The Profile workflow uses the existing free GitHub standard public runner,
not a remote phone, paid service, or deployment. Both outputs are one-day
lab artifacts. See [ENVIRONMENT.md](ENVIRONMENT.md) for the cloud context.

The verifier expects actual R8 `mapping.txt`, with an R8 compiler header
and at least one renamed application class; it records the mapping digest
and count. It aligns the APK, verifies the signing certificate against
the selected key, then inspects the **final signed APK's** package,
version, literal manifest, SDKs, permissions, and alignment. The signed
APK must be non-debuggable with `profileable shell=true`, request no
network permissions, disable cleartext traffic and app backup, and
contain the synthetic ledger asset. The existing Debug APK must not have
the Profile overlay. No signing passwords, key material, raw mapping,
or secret-shaped archive contents are published.

A successful Profile artifact contains the APK, inspected manifest,
public certificate/version, exact candidate SHA/tree, R8 mapping and
file digests in the receipt. The Profile sample summary links the ZIP.
For a phone run, inspect the package/version/fingerprint from that exact
receipt and install only the sample. If Android rejects an attempted
same-package update from a different disposable key, do not bypass it
or remove the Debug app; request a new approved comparison path instead.
The same-package stable channel is separate from this one-off sample.

## Stable owner signer boundary (not enabled)

No persistent key was created, requested, stored, uploaded, or substituted
for the installed Debug/sample identity. A later owner-approved lab key
must have dedicated custody and secure backup, fingerprint recorded in
the ledger, and never be reused for production. Do not send keystore
or passwords in chat or commit them to the repository.

The Profile build default is unsigned. After approval, its stable track
uses the distinct ID:

```bash
# In the approved isolated workspace, both APK variants must come from the same clean revision.
cd apps/android
./gradlew :app:assembleLabDebug
./gradlew -PlabVersionCode=NEW_CODE -PlabProfileTrack=stable :app:assembleLabProfile :app:lintLabProfile
```

From the repository root the separate collector's `stable` mode needs
the approved keystore outside the Git checkout; an alias; secure
process-only injected store/key passwords; the expected lowercase
certificate SHA-256; and the previous verified version code (or 0 for
new setup). It enforces a higher version and the approved fingerprint.
This contract is not an active workflow for importing credentials or
automating release. Stable mode refuses GitHub Actions/CI execution.
Record the source and public fingerprint, and test in-place v1→v2
continuity and negative mismatch before opening a channel.

## Profiling capability and what did not run

Google's [profileable manifest reference](https://developer.android.com/guide/topics/manifest/profileable-element)
and [profiling guidance](https://developer.android.com/studio/profile)
distinguish this release-like package from a Debug APK. Shell profiling
is available on supported Android versions (API 29+). R8 and shell
profiling are build properties; they do not establish responsiveness.

At 15 December 2026 WIB the official
[AndroidX Benchmark releases](https://developer.android.com/jetpack/androidx/releases/benchmark)
list stable `androidx.benchmark:benchmark-macro-junit4:1.5.0`, while
1.6 is still pre-release. The
[Macrobenchmark guide](https://developer.android.com/topic/performance/benchmarking/macrobenchmark-overview)
uses an instrumented benchmark module and a real target package.
[Baseline Profile generation](https://developer.android.com/topic/performance/baselineprofiles/create-baselineprofile)
requires a supported device/emulator; API 33+ can generate without
root with compatible tooling, and API 34+ avoids the documented
reinstall side effect of older Android test compilation resets. The
benchmark dependency/setup is not installed yet: verifying the
existing AGP/SDK combination and real test device should precede
adoption. Host-only Compose tests and the standard Linux build runner
are not physical-device benchmarks. A rooted device, emulator image,
or owner machine is not required or started by this workflow.

Use an admitted physical Android device later, measured with the same
synthetic fixture, focus, OS settings, refresh, temperature, and cases.
Report cold startup/warm switching and open/reverse/scroll/editor
interactions separately. Diagnostics must distinguish frame
presentation from callback pacing, and build debug overhead from actual
release-like performance. Any incidental packaged profile bytes are
reported separately from a generated/validated app-specific Baseline
Profile. No benchmark, shader/device proof, physical frame result,
stable signing, or release was performed by this setup.
