# Large UI module dispositions

Baseline source: `36adb05bf2dee4b56fc2d5160a81c18aaff06225`
(tree `669a6da8419b4a22e1ddefa7468360fcbe18ce45`).
[Candidate runtime evidence](https://github.com/man612/Kasana/actions/runs/48204601741):
20 successful jobs and 119 Chromium checks on that baseline. These are not
proof of physical-device accessibility or of a later commit.

| Task | Disposition and ownership | Regression boundary |
| --- | --- | --- |
| G2.1a Transaction editor | Retain coordinated form and nested overlay rendering. Separate validation, draft, submit/permission context, attachment preview and multi-account helpers already own their narrower state. | Preserve exact payment/split/refund amounts, account/direction identity, permission, attachment failure and retry, dirty dismissal, and focus after nested close. |
| G2.1b Balance trend | Retain D3 geometry and anchors as one lifecycle; keep series, projections, axes, headlines, pointer and animation ownership in existing helpers. | Test calendar/FX/loan signs, missing versus zero, touch, resize and reduced motion; independently derived expected values, not chart snapshots alone. |
| G2.1c Subscription detail | Retain page coordination and focus handoff; existing helpers own actions, suggestions, editor mutations and stale preview. | Delayed writes must target the initiating subscription, retain schedule and financial values, and never close a later editor. The existing no-write editor check does not cover all save payloads. |
| G2.1d Budget grid/plan | Retain shared card/row templates with focus and drawer events; actions, line editing and selection have independent boundaries. | Preserve line/group identity and IDR totals; selection itself must not write. Existing drawer proof is not full partial-failure coverage. |
| G2.1e Holdings table | Retain row display and expansion with the table; action intents, row projection and precision helpers own the narrower seams. | Preserve portfolio-and-security identity, native versus display currency, fractional holdings and historical sorting. Do not silently change tie policy. |
| G2.1f Other large UI source | Retain same-owner geometry and dispatch; lower-level store and parser work belongs to G2.2. CSS ownership is documented in [UI foundation inventory](UI-FOUNDATION-INVENTORY.md). | Cash-flow chart input parity remains separate from geometry. Invoice preview, receipt and transaction identity must not diverge across dialog sessions. |

The refreshed blob-size inventory locates candidates; size is not a refactor
threshold. Reviewed UI candidates include Records, virtualized transaction
rows, CSV and portfolio column mapping (distinct contracts), D3 annual and
cash-flow chart renderers, invoice attachment, FIRE settings, vehicle,
household, payees, portfolio transaction forms, spending pace, and category
selection. Source-backed retention is not approval to alter acceptance or to
reopen retired paths. Preserve existing tests and verify any new candidate
on its own commit.
