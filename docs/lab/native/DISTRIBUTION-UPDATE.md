# Lab APKs and in-place updates

**G-N7: OPEN.** This document sets the test and distribution boundary; it is
not an install link or proof of an update. No public GitHub Release, tag,
Play track, production key or real financial data is authorized.

## Short path from a phone

The first reviewed artifact will be associated with an exact CI run and
candidate SHA. A GitHub Actions artifact may require sign-in and opening a
ZIP before tapping the APK. Verify the actual download path in a phone browser
before representing it as one tap. Do not install a lab build over a production
app; the lab uses its own application ID. Once an owner-approved, signed
channel is available, an accepted Android update replaces the installed
package in place; an uninstall is neither necessary nor a safe recovery step.

[Android app signing](https://developer.android.com/studio/publish/app-signing)
and [Android versioning](https://developer.android.com/studio/publish/versioning)
require compatible signing and increasing version codes for a regular update.
An Android confirmation may still be necessary; see the
[installer API](https://developer.android.com/reference/android/content/pm/PackageInstaller.SessionParams).
A throwaway CI signing key is not a continuity strategy between unrelated runs.
Existing state is expected to survive an ordinary update, but app-specific
state must be tested before making that promise.

## Disposable acceptance matrix

| Check | Required outcome |
| --- | --- |
| Clean v1 | Package, signer fingerprint, version, APK digest and fixture counts match the receipt |
| In-place v1 → v2 | Same package and disposable signer, higher version code, visible v2 marker; retained permitted preferences; no uninstall |
| Wrong signer or package | Wrong signer is rejected with v1 data intact; different package never qualifies as the update |
| Downgrade / corrupt archive | Rejected without deleting the installed app or its data |
| Cancel and retry | Existing app remains usable; retry goes through one installer session |
| Actor and sensitive drafts | No cross-actor cache/prefs and no new sensitive draft persistence |
| Lab isolation | No live backend access and no signing secrets in source, logs, caches or artifact |
| Owner handset | Actual download, first install, update, app readback and tap count recorded independently from emulator tests |

Compare the artifact SHA-256 on upload/download; keep the signing certificate
fingerprint and exact source SHA in the same evidence record. To recover a bad
version, ship a reviewed forward fix with a version code higher than the
currently installed code. Do not force a downgrade or clear app storage.

[Obtainium](https://github.com/ImranR98/Obtainium) is a candidate after approval
of a stable, lab-only signing and distribution channel. Filter only the
approved lab asset name and release channel; ignore unrelated Kasana releases.
Do not use personal tokens, silent-install promises, root or Shizuku. Test
background/manual collision, offline and cancellation rather than assuming an
app store or OS policy. Do not add an in-app APK installer or dynamic code
loading to avoid ordinary packaging.

Before public distribution, confirm
[Android developer verification](https://developer.android.com/developer-verification)
and actual regional/device behavior with the owner. An owner-approved candidate
workflow should stay dry-run/locked by default; a green hosted check is not
publication authority.
