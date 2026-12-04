# CodeQL triage — 4 December 2026

The initial default CodeQL analysis reported 33 JavaScript/TypeScript findings (11 critical, 21 high, one medium). The analysis was performed on the previously deployed source ac47d40c655918d746bc63d72cd99cd777a30b36. At integration baseline 96192dd2687396c9fe564f85010a670c181aeb4d, GitHub reported all 62 earlier Dependabot alerts as fixed and zero open dependency alerts; both full and runtime npm lockfile audits reported zero advisory matches.

## Disposition and scope

- Binary-file input/type findings and the legacy parser loop: existing HTTP boundaries already validate raw Buffer bodies or decode schema-validated strings. The follow-up adds defensive service-level Buffer checks, bounds the legacy per-page cipher operation and includes malformed-input regressions. Re-scan and run application tests before calling these fixed.
- Cross-origin access: separate credentialed first-party requests from public discovery and token-based requests. Reject cross-origin session-cookie requests on the MCP/OAuth paths, and include regression tests for preflights and public discovery.
- Request budgets: use existing atomic Redis-backed limits before the relevant authentication/database operations, plus a separate test-route limit. Verify 429 and fail-closed behavior. The session-ID middleware alert needs separate classification: the identifier is for request correlation, not authentication, and its verification does not query the database.
- TLS and mock findings: remove global Node TLS validation bypasses in Playwright helper files; trust the local development CA explicitly. Use exact host matchers and cryptographic mock identifiers. CI uses an isolated HTTP stack. Other test-specific HTTPS settings have not been comprehensively reviewed.
- Login-method preference: storage contains an allow-listed provider label, not a token or credential; validate writes as well as reads. Re-scan and retain the evidence before classifying remaining storage alerts.
- The two token-fingerprint alerts require provider/queue compatibility review; the existing digest serves as a cache/queue identifier, not a password verifier. Do not change persistent queue identity or discard pending jobs just to silence an alert.
- Two offline documentation/identity-script findings need contextual review; they are not HTML rendering or URL authorization boundaries. Do not suppress alerts without verifying the actual dataflow.

## Dependency maintenance

The five new Dependabot PRs 70–74 propose optional version updates, not fixes for currently open dependency alerts. The four major upgrades and the broad 61-update batch are deferred pending a dedicated compatibility review. The follow-up limits npm version-update proposals to one, delays newly released versions by 14 days and ignores major *version* updates only. Security updates remain enabled. See the [official Dependabot options](https://docs.github.com/en/code-security/reference/supply-chain-security/dependabot-options-reference).

## Verification boundaries

Source inspection, lockfile audit (full and runtime), 27 lockfile regression tests, documentation links, identity and Compose checks passed on the initial local worktree. A disposable Node 24 install and provider compatibility patches succeeded. InstaBox entered free-plan cooldown before the new application regression tests could run, so the changes were reconstructed against exact main using GitHub's Git object API. Full required CI and the subsequent CodeQL results remain mandatory. No alert was dismissed, no public signup or live data was changed, and no new image has been deployed.
