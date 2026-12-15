# First native checkpoint

**15 December 2026 WIB.** These are pre-integration checks on the first
Android source batch; use the Git history and Actions run for the exact
integrated SHA. No result below claims full native acceptance.

| Gate | Witness or limitation |
| --- | --- |
| G-N0 recovery | Exact base/tree and isolated writer assignment in [START-HERE](START-HERE.md). |
| G-N1 private cloud | Reusable Only me draft and JDK test present; standalone environment lacks an accepted Android SDK; publish/new-task reuse not demonstrated. Use the independent pre-provisioned runner for first build. |
| G-N2 Android evidence | Local Gradle configuration and host Kotlin/Compose diagnostics executed; 8 focused ledger tests passed in the host harness. Lab APK, lint, host Compose PNG and exact hosted check not yet observed at this checkpoint. |
| G-N3/4 | Source contains the four Android destinations, chart, Add editor, nested pickers, and local Design Lab. The frozen real web fixture generator projects 572 records, 6 accounts, 11 categories and 4 recurring entries. The fixture does not establish server-side writes, full route parity or physical visual quality. |
| G-N5–G-N8 | Isolated HTTP/persisted parity, physical performance, in-place update and owner acceptance remain open. No publication or cutover. |
| I-R0 | Latest [iOS addendum readback](IOS-ADDENDUM-READBACK.md) amends this checkpoint in place. Android-only code compiles on Android/JVM paths; that is not iOS evidence. |
| I-R1–5 | Actual shared app and simulator witness pending. No physical iPhone/signing, no distribution approval; App Store and license review open. |

Prior checks: official pinned wrapper and JDK/SDK command-line archive digests
verified. Bash syntax and actionlint passed; public identity and maintained
documentation checks passed. The Compose-boundaries Docker check could not
execute on the working host (no Docker); no Docker or backend configuration
was edited. Do not use host source compilation as proof of APK or iOS binary.

## Multiplatform increment

The unchanged first Android checkpoint tree `ad503a4494ec80d3b2db917592d5a59edbed1673`
is published as [d513a4df](https://github.com/man612/Kasana/commit/d513a4df5568e8061e1901092d06d6115e779df7)
and has a separate [exact Android CI run](https://github.com/man612/Kasana/actions/runs/49591385974).
It predates the shared increment and is not a result for that increment.

The minimal KMP/CMP increment keeps Android as the full lab and adds a
portable balance/editor shared by Android and a thin iOS host. Local host
compilation and 11 focused JUnit cases (8 prior ledger, 3 shared) passed in the
diagnostic harness. The configured Gradle graph listed the real Android host
test, iOS simulator test and iOS framework link tasks. This verifies source
and configuration only. The Apple lane must still execute both Native tests
and XCUITest against the same remote commit as the Android lab before I-R1
can pass. Apple distribution and the existing Vue fallback are out of scope.

### First hosted Android run

The [d513a4df Android job](https://github.com/man612/Kasana/actions/runs/49591385974/job/152709444883)
built the APK, ran the app test task and ran lint successfully in the same
Gradle invocation (3m36s, 54 actionable tasks, 52 executed and 2 from cache).
Its separate artifact collector exited 1, so the overall job failed and no
APK, PNG, exact JUnit totals or certificate digest were published.
Source diagnosis: the collector assumed a single minimum-SDK label, while
AAPT2 has used two spellings. The follow-up parser accepts both documented
spellings while requiring one exact numeric value; it retains exact lab ID,
target SDK, debuggable, permissions, signature and screenshot gates. Five
parser regression test groups ran locally. The fixed collector still needs
hosted readback and is not a backdated pass for the first job.
