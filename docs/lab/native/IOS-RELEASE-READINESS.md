# iOS release-readiness file — not release authorization

Working classification of current scope. No Apple account action, provisioning
secret, App Store entry, fee, beta upload, public release or distribution
approval may be inferred from this file. The simulator requires no signing
membership; physical and distribution gates are separate.

| Area | Source/decision to establish | Status |
| --- | --- | --- |
| Real completeness | Actual accounts/tools/editor, no hidden lab or web wrapper; synthetic reviewer path and approved backend | OPEN; a lab is not submit-ready |
| Finance | Map recording/budgeting versus actual payment, custody, banking, lending or trading; assess entity and region requirements only from real capability | OPEN; no conclusion about regulation or eligibility |
| Login and deletion | Verify actual first/third-party methods, privacy-equivalent sign-in obligations, in-app deletion, revocation and shared-data retention | OPEN; no assumed Sign in with Apple exemption or production changes |
| Privacy and transitive SDKs | Inventory actual collection and purposes, permissions and data flows; verify required reasons/SDK manifests on final binary | OPEN; no presumed privacy label, broad ATS or telemetry |
| Cryptography and metadata | Verify actual library/Keychain/network declarations, entitlement and region policy, support/metadata/screenshots | OPEN; no export declaration or reserved bundle ID guessed |
| Rights | Preserve exact AGPL and upstream notices; audit all code/asset/dependency provenance, Corresponding Source duties and Apple terms/possible additional restrictions; seek qualified review or compatible rights where needed | OPEN; neither blanket prohibition nor clearance |
| Signing and install | Owner-controlled key custody, trusted immutable checkout, real signed entitlement/readback and actual iPhone install/update test | NOT RUN; no signed artifact or provisioning |
| Store release | Separate owner authority, review acceptance, compatible previous clients and forward-fix/rollback procedure | NOT AUTHORIZED |

Review against [Apple App Review Guidelines](https://developer.apple.com/app-store/review/guidelines/),
[privacy details](https://developer.apple.com/app-store/app-privacy-details/),
[privacy manifests](https://developer.apple.com/documentation/bundleresources/privacy-manifest-files),
[developer terms](https://developer.apple.com/support/terms/) and
[repository license](../../../LICENSE). A public repo alone does not prove that
a distribution arrangement provides all necessary rights or source.

No dynamic code loader or universal sideload. Future authorized beta and
production updates use Apple-supported channels; a new binary follows that
channel's rules. Keep the separate Android signed-APK update plan unchanged.
