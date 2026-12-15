# Native Android lab: security scope and exit gate

## Trust and isolation

The lab is deliberately not a second client for production. It owns temporary
synthetic UI state; production PostgreSQL and backend authorization remain
authoritative. No live endpoint, user identity, auth token, production
configuration, upload or telemetry belongs in a lab fixture or debug build.
The fixture projection must be deterministic and only carry data needed by the
UI. Do not publish original host paths, user-specific fixture identity records
or raw logs.

| Boundary | Control expected | Proof that is still required |
| --- | --- | --- |
| Lab network | Lab app has no Internet permission or endpoint configuration; no cleartext; keep lab and production packaging separate | Inspect merged manifest and packaged APK; exercise offline; inspect actual calls on a future instrumented candidate |
| Device files and backup | No persisting sensitive transaction drafts; disable cloud backup for lab; no broad storage permission | Test process death, update and fresh install; if persistence is introduced, review backup/restore and logout |
| Loader and overlays | All editing is local to lab; validation does not authorize a server write; only the top dialog owns dismiss/input | Tests for picker back, canceled write, duplicate save attempt, and error handling; check TalkBack separately |
| Actor transitions | Server auth and owner/resource checks cannot be replaced with client gating | Run isolated multi-user HTTP tests; reject stale response/cached data following sign-out/account switch |
| Expense / transfer / refund | Exact decimal semantics; backend owns atomicity, balance and financial status | Compare persisted rows in isolated DB after success, denial, rollback and overlapping operations |
| Dependencies | Pin versions/wrapper distribution; stage small changes; minimum GitHub permissions and no PR secrets | Record dependency graph, review declared licenses and integrity, check security reports at exact source; no blanket claim from tool defaults |
| Installation | Same app ID, signer and higher version for in-place update; lab signer separated from production | Verify APK manifest, digest, signer and update behavior; no production credentials or signing keys in Actions PR CI |
| Evidence | Screenshot, test receipt and logs use simulated data and name their renderer/variant | Verify exact SHA and verify archive digest; neither a mock nor a render is financial assurance |

A future real native transport requires review of approved origins and OAuth
callback identity, secure token/cookie custody and logout, timeouts/cancellation
and session refresh, credential rotation, Android backup policy, and permission
denials in isolated backend tests. A native client must not bypass TLS, CSRF or
server authorization. Do not connect to a live environment to diagnose the
synthetic candidate.

## Verification exclusions

No certification, penetration-test claim, real device validation, store
approval or shareable signing authority follows from the candidate source.
[Financial parity requirements](FEATURE-PARITY.md) and
[distribution test requirements](DISTRIBUTION-UPDATE.md) remain separate.
