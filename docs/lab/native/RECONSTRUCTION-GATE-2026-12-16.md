# Native reconstruction gate — 16 December 2026
This branch is an isolated synthetic lab, not Lajur release. Owner rejected the previous profile candidate.
The web router at oracle 3f19afa12a51723886f3807238986538edc23b91 and the prior integration head
06d3d157bccd7ccad8cbdc7dfb72a3835ea4a879 have identical router blob bff4764c6403540bafcf903acb06f3f8c698ed0c.
See route-reconstruction.json: 96 records, 89 component bindings, 88 unique Vue files.
Initial baseline: seven redirect-only records plus two layout records structural-open, 29 partial and 58 missing. Current counts come from route-reconstruction.json: 87 partial, nine structural-open and zero missing.
No route is production-verified. A menu, generic placeholder, or read-only fixture does not establish route parity.

## Non-route contracts (all open until route/action evidence)
- Transaction create/edit/duplicate/delete/undo/trash, planned/posting, transfer, split, payment legs,
  account/category/payee/tag creation, attachments, dates, reconciliation, bulk actions, keyboard, invalid/error/discard, draft.
- All account/inventory/vehicle/investment/venture/loan operations and entity detail forms; all reporting, budgets,
  recurring payments, goals, trackers, automations and optimization operations.
- Settings, localization, imports/exports, sync, permissions, security, billing, household/sharing, authentication,
  onboarding, offline/error/retry/empty/loading and deep-link behavior.
- System navigation, edge-to-edge, font scaling, contrast, TalkBack focus, safe destructive confirmation, IME, landscape.
- Real GPU rounded-rect lens, fallback contrast, actual sheet-to-sheet height retargeting, all route/overlay transitions,
  integrated icon response, number roll, scroll, rapid interruption and Reduced Motion.
- Host renders are not hardware shader, touch, or frame pacing evidence. Device evidence at supported refresh modes must
  measure frame deadlines; at 120Hz the budget is 8.33ms. Do not claim universal 120 FPS.

## Integration changes in this checkpoint
Indonesian default; separate sample/debug capture policy, stable stays secure; same-window overlay, bounded optical
backdrop and edge material, height spring, content stagger, responsive original outline icons and semantic alert actions,
page transitions retaining tab scrolls, digit roll, fixture-backed goal/tracker/payee detail.
Do not claim these visual changes passed until exact-head tests and physical acceptance.

## Packaging
The integration workflow is host-only. It must not assemble, sign, or publish any new APK.
Run `python3 scripts/lab/native/check-route-reconstruction.py --require-complete` before considering
a later packaging workflow. It fails unless every route status is verified, every non-route flow is verified,
and actual handset acceptance has been recorded. Do not flip booleans to satisfy the gate without evidence.

## Overlay inventory and visual source anchors
The exact oracle subtree inventories comprised 970 Vue blobs across components/pages/ui-next/layouts;
237 dialog/sheet/picker/popover/alert/dropdown candidate source files are listed by path and SHA in
overlay-source-inventory.json. This is not a count of unique popup instances. Every caller/state must still be audited.

Native geometry follows the project's existing mobile DashboardPage (12px horizontal spacing and compact header)
and NxGlassDock (57px glass controls, 8px gap, selected expanding caption; neutral floating add). Use an original
Android implementation with familiar Lajur layout, not an exact clone of Apple proprietary interfaces.

Official references: 
- https://developer.apple.com/design/human-interface-guidelines/materials — functional glass above solid content.
- https://developer.apple.com/design/human-interface-guidelines/typography — default iOS type 17pt, minimum 11pt.
  Translate to Android scalable sp, not literal point conversion; compact table metadata still needs real legibility tests.
- https://developer.android.com/develop/ui/compose/accessibility/api-defaults — 48dp target minimum.
- https://developer.android.com/topic/performance/benchmarking/macrobenchmark-metrics — FrameTimingMetric.

## Follow-up checkpoint — modal and metadata

- Exact host proof [12a84cf](https://github.com/man612/Kasana/actions/runs/49691207673):
  41 app host tests, 0 failures; 27 source-rendered PNGs. Shrink and grow both sample multiple intermediate
  outer material heights. No APK, GPU or physical-device proof. Previous failed CI caught the modifier-order defect.
- On review, software fallback transmitted distracting legible backdrop text. Material fill now selects actual
  hardware vs software canvas, with a readable face and narrow optical edge for sheets. Dock blur and face
  treatment follow the existing project material, not transparent text over text. AGSL program is retained
  per material instance; no claim of device-frame performance until measurement.
- Payee and tag offline metadata slice follows the actual web forms and backend constraints at oracle
  3f19afa12a51723886f3807238986538edc23b91. Read source: payee-form-dialog, payee-select-field,
  tag-form-dialog/tag-details-form/tag-select-field, payees.service.ts/normalize-name.ts,
  tags/create-tag.ts/update-tag.ts/delete-tag.ts/core-tags.ts, controller shared schemas.
  Native create/rename/alias/merge/unlink and tag create/edit/delete keep actual/planned/trash and
  the transaction undo snapshot consistent. The three core tags remain protected. Financial amounts
  and transfer legs do not change. Inline creation preserves the transaction draft.
  Full server CRUD, authorization, location, category mode, default-tag rules, reminders, bulk operations,
  sharing and integration remain open. Do not mark the routes verified merely for the synthetic slice.

## Investment projection slice

Read the web investment-calculator route, its use-projection-calc.ts and use-seed-data.ts,
calculator-inputs.vue, summary-cards.vue and market-indicators.ts. New common KMP projection
uses the same monthly recurrence and inflation formula with the month-zero point.
Native input fields seed from the synthetic current balance and 3/6/12/all available history
(net excludes transfers and negative savings are floored at zero). Static market rates are assumptions,
not forecasts. Compact expandable settings, bento results and scrubbable chart are original native
adaptations. Portfolio TWR backend source, all-history outside the fixture, fractional input currency,
FIRE link/entitlement and production integration remain open. Native safeguards limit results to
safe whole-IDR display; 0–100 years, annual returns -99.99–100%, inflation 0–15%.
Status stays partial. Tests compare known JS recurrence results, zero/loss/invalid boundaries and
actual Compose interaction; verification requires exact-head CI.

## Host dependency transport remediation
Exact run 49692604078 for f52424e encountered Maven Central HTTP 429 in AGP's transitive
dependencies (gRPC, Guava, Tink, etc.) before tests. The isolated public, synthetic host-only
workflow opts into the Google-hosted Maven Central mirror documented at
https://docs.cloud.google.com/docs/buildpacks/java; normal builds keep the original repositories.
Plugin versions, dependency versions, wrapper validation, cache read-only and preview-only
task guards are unchanged. No third-party mirror, external secret or new installer. Treat the
next exact run as unverified until completed.

## Account / balance adjustment slice

Exact d00ce3718f33a8ee4dcc1c39c5cc5d36692ed8e8 (run 49694444975) passed 52 app
and 3 shared host tests, zero failures/errors/skips, 33 actual Compose PNGs (synthetic,
physical NOT_RUN, installer NOT_BUILT). Reviewed output: software modal face readable;
billion-IDR projection could wrap the last digit in a compact bento tile. Fit the amount to
the measured width with single-line auto-size, use a full-width tile if legible minimum
does not fit, and assert the actual Compose text height. This is not device optical proof.

Oracle sources: pages/accounts/accounts.vue, components/accounts-overview-card.vue,
accounts-sort.ts; pages/account/account.vue, components/header.vue, balance-adjustment-dialog.vue,
account-details-tab.vue, account-archive-section.vue, account-deletion-section.vue,
setting-toggle-visibility.vue; components/forms/create-account-form.vue; shared types/accounts.ts;
backend controllers/accounts/account-body.schema.ts and services/accounts.service.ts,
services/accounts/balance-adjustment.ts + e2e, archive-account.ts. In web, a system balance
adjustment records target minus actual current balance as a marked external transfer, with
default category and optional effective date/note; it must not affect spending/cash flow.
Native uses an explicit lab-only adjustment marker (not an internal pair) and a synthetic
adjustment category because the frozen fixture lacks the user default category. All financial
reports using ordinary non-transfer flows now exclude corrections, while ledger balance,
history, trash/restore and undo retain them. Changing account metadata rebinds live/planned/
trash row references and any existing undo ledger by ID, without changing amounts. A new manual
account's opening balance begins on the synthetic creation date, not historical months;
backdated transactions before that date are rejected deliberately. Raw IDR balance and credit
limit are separate; credit aggregation preference remains unintegrated. Native set-to and
adjust-by preserve separate amounts, support negative target and dated correction, and use
compact spring selection/expanding calendar. Account sort uses natural name, descending balance.
The exact account routes are still partial: server authorization/persistence, full account
types/credit semantics, opening/category edit side effects, archive/deletion, groups, sharing,
linked providers, visibility and editing correction rows are open. Loan/vehicle are not
generic manual accounts. The next host evidence is required before claiming this slice passed.

- Account slice follow-up: initial exact-head host compilation at 0b773f8 rejected an omitted account sort projection; correction carries only sort into WorkspaceState. Correction undo is exposed in account detail, preserves the account and prior metadata changes, and is cleared when a different ledger mutation takes over the undo snapshot. The exact-head interaction test now exercises undo. Physical evidence and packaging remain blocked.

## Transaction group synthetic flow
Oracle: pages/transaction-groups/index.vue and sort-groups.ts; components/transactions-list/transaction-group-actions.vue / group-detail dialog; backend transaction-groups create/update/add/remove/delete, validate-transactions-for-group and resolve-transfer-pairs. Create and add require eligible IDs, both sides of transfer, max 50 IDs, global exclusive membership; plans and correction rows are eligible. Removing below two live members requires explicit dissolve confirmation; trashed rows retain membership until restoration or explicit group deletion. Group changes are metadata only and clear the independent transaction-undo snapshot to avoid stale cross-mutation membership. This first native flow supports search, six sort choices, group name/note/color, paged member picker, detail, add/remove and delete. Journal bulk initiation, full original icon library, numeric collation/date fallback, grouped kind conversion, production access boundaries and multi-currency remain open. Host test and actual renders required.

## Actual account host proof / follow-up polish
Exact df07326784755faafb5bbbe15742c4eeeb819091, run 49695925022: 57 app and 3 shared tests, zero failures/errors/skips; 36 source-rendered screenshots, artifact sha256 19cc90ea0c9a92181b48825b5d6514dcf41c1afaf3341a7bdec34c661de1d7f1. Physical NOT_RUN, installer NOT_BUILT. Reviewed screenshots: compact billion-IDR amount now on one line; account and reconciliation form scroll clipped their primary action in the viewport, and editable amounts lacked locale grouping. Credit limit is intentionally retained for all manual account kinds: the web source has no condition on its FormattedAmountField. New fixed account form footer mirrors the web's non-scrolling submit action, and localized thousands separators are visual only with bidirectional caret mapping. Value-based Compose field API retained to preserve KMP session state; state-based OutputTransformation migration is a separate scope. Actual host and device evidence still required for these follow-up changes.

- Exact group slice 9fc435acb73737fc64d53aaf9d091ba6a8936b70 run 49696499552: 61 app + 3 shared tests, no failures/errors/skips; 39 actual host PNGs, verified artifact SHA256 01630ed5d1c3f17fb876aca1f418df6ab1e5e88b24ba549a7ba131218d3b076e. Readable standalone confirmation, no change to transactions/money. Review identified the group editor's long member list displaced the commit action; subsequent common FormWithPinnedAction keeps both group member count and save reachable without scrolling, with the same bounded body as accounts. Exact subsequent CI required; no APK or physical evidence.

## Source palette parity
Exact oracle styles/theme-tokens.css sets the legacy warm base; styles/worthful-lab.css overrides it for approved Lajur with #f2f2f7 / #080809 canvas, white / #1c1c1e card/dialog, #ededf0 / #29292c input, #1c1c1e / #f5f5f7 ink and inverse action ink. Use those actual overrides rather than an invented grayscale or the earlier legacy warmth. Native semantic financial accents are modestly adjusted to meet 4.5:1 on dense solid surfaces (WCAG 2.2 SC 1.4.3 used as measurable text criterion). Selected palette swatch mark adapts to luminance. This test is solid-surface math, not glass composite or TalkBack/device acceptance. Source: https://www.w3.org/WAI/WCAG22/Understanding/contrast-minimum.html.
- Exact b417f4a676396d949064a592c403be644ee0fea6, run 49696858512: 61 app + 5 shared host tests, zero failures/errors/skips; 39 actual PNGs, verified artifact SHA256 7a9ff05362be4c7167bf55e000dddfb13f1f168532543bcd4ebe16220100eece. Visual review confirms Rp 250.000 / Rp 300.000 grouped inputs and persistent visible account submit action. The long 12-digit English test intentionally opts into English and fits its editable run; default remains Indonesian. No APK, device proof or production connections.

### Category management slice

Source oracle: web settings categories directory, shared category types (maximum
three levels), categories parent validation, delete-category, repoint-splits,
and auto-tag application. The immutable lab now exposes create/edit/move,
category path search, default tags, palette, icon selection and guarded deletion
with replacement. It rebinds live/planned/trash records; same-target split
amounts merge. A single-period budget transfers assignment amounts when the
source line empties; nearest ancestor claims an allocation once. Planning
references require replacement in this synthetic scope to avoid accidental
loss of limits. Payee default-category references are cleared rather than
inventing a reassignment. The offline editor retracts only previously auto-applied
category tags and preserves independently manual tags. System transfer/adjustment
categories are protected. No claim of historical budget parity, category drag
ordering, full icon parity, AI execution, templates/automations, sync, permissions
or physical acceptance; no installer.

### Savings goal management slice

Oracle: GoalsPage, goal-details, goal-form-dialog, goal-accounts-dialog, shared
goal types and goal-math. The frozen source now retains the actual default
category ID and metadata, plus goal monthly plan, status and reached hold-days.
The original transaction core digest is unchanged. Goal CRUD uses eligible
owned fixture account kinds, percentage capacity across active/paused goals
(two decimal percent places), ordered fixed reservations ahead of percentage
shares, archive releases capacity, and restoration rechecks it. Goal operations
never change balances or transaction history. IDR-only projection rounds
displayed contributions to whole IDR; actual cross-currency precision, reached
hold lifecycle, historical pace/feasibility, what-if, access and persistence are
not implemented. No physical verification or installer.

### Tracker management slice

Source oracle: tracker creation/edit/detail, shared tracker types,
save-tracker-rules, sync-tracker-rules, add/remove-transactions and duplicate.
Rule links use the full matching record, matching primary category, split
category or tag once. Rule cleanup does not remove manual links; explicit
unlink is rejected for future auto-linking; trash keeps membership and
restore recovers it. Dates and limit are optional; support spending, income
target and income cap. Actual metrics deliberately exclude planned rows
(which may still be attached and shown) and balance adjustments/transfers.
Synthetic CRUD, duplicate, archive and restore are metadata only; tracker
mutations clear the previous ledger undo snapshot to avoid resurrecting
removed links. The live fixture has no category limit lines or AI links.
Per-line limits, AI, full statistics, shared permissions, production persistence
and physical verification remain open. No APK.

### Editor source-tag and typography refinement

Web dialog-content, use-auto-tag-apply and auto-tag-override distinguish manual
tags from category and payee auto-tag sources. Offline drafts now track both
sources, keep shared or manual selections, retract only auto-owned tags, stop
payee category fill after the user opens/selects the category picker, and
suspend/resume category auto tags during transfer switching. A payee's explicit
default wins; local most-used category is a scoped fallback. Existing saved
transaction tags start as manual. Payee default-tag management is available in
the same pinned editor; past records are unchanged. Context-only flags do not
trigger a false unsaved-content alert. Financial input hierarchy uses 32sp for
the centered primary entry amount, 25/24sp for principal goal/tracker amounts
and 21sp for ordinary money fields, without changing touch targets or IDR
grouping. Real backend payee ranking and location inference remain outside this
slice. Physical motion, optics and refresh-rate acceptance remain open.

### Trash slice

Oracle frontend transactions-trash route, entry detail and restore/remove
mutation contracts. Session batch UI now shows full transfer-pair detail,
individual restore and explicit permanent delete, confirmed restore-all and
empty-all. Pair halves are not separately actionable. Bulk restore publishes
once; permanent delete only touches already-trashed fixture records and
prunes group/tracker/record references without changing live entries or
balances. No server retention countdown is fabricated in the disposable
session. Server refund restoration, expiry scheduling, backend batch/permissions
and physical acceptance remain open.

### Optical material and motion refinement

Apple HIG Materials: use glass as the functional layer above content, not
as a universal card treatment. The Lajur palette/content surfaces remain
distinct. Android hardware glass now transmits a wider five-dp rim zone on
sheets and a narrow rim on the dock indicator, with composited center opacity
bounded separately for readable content; a second fine edge highlight makes
the material contour legible. The software fallback is intentionally solid
and does not claim optical refraction. Cache the fixed blur resource across
animated sheet bounds; shader effects may still be rebuilt when dimensions
change. One shared reveal clock now drives monotonic alpha and a bounded
underdamped geometric response, not one independent timer per list item.
The reveal wrapper is vertical to avoid overlapping text in multi-item
clusters. Unit tests measure tint math and response endpoints/overshoot.
Macrobenchmark FrameTimingMetric and physical capture remain required;
120Hz implies an 8.33ms frame interval, not a guarantee from host renders.

### Recurring schedule slice

Oracle web subscription list/detail, quick-add, schedule and mark-paid dialogs
and shared subscription types; fixture schema 4 adds the source schedule IDs,
dates, recurrence, account/category and original history counts without
changing the core ledger. The session supports list/search/type/status,
expense/income estimates, schedule edit/create/delete, pause, skipping a
current period, mark-only and creating a new cash transaction atomically.
Monthly anchors preserve month-end clamping. Old history is represented as
counts only, not fictitious linked rows. Existing-transaction linking,
payee/tag editing on schedules, automatic matching, reminders, history
reversal, full service occurrence semantics and backend/physical acceptance
remain open. New payment posts on the synthetic session date, not the due
date; it cannot reuse a ledger ID or settle a period twice.

### Budget current-period slice

Source oracle budget.vue, budget-plan.vue, line-dialog.vue, assign-popover.vue,
line-categories.ts, helpers/assignment.ts, plan-settings-sheet.vue, and
manage-layout-dialog.vue. The frozen schema 5 retains original plan, group
and line IDs, eight allocated lines in two groups and Rp5,850,000 assigned
without changing the core fixture. Current-period allocation detail uses
the same nearest-category rule as the total, aggregating only each
transaction's contributing split parts; planned/transfer and balance
adjustment rows are excluded. Session edits name, line categories/group,
nonnegative amount and deletion, with a checked collision guard on new
category branches. None of those metadata changes post cash transactions.
Current-period deletion does not stand in for server history deletion;
multiple plans, creation and plan trash, period navigation, baseline and
future assignment scopes, account coverage, carry-forward/pool, archive and
layout management, budget goals, AI suggestion and backend/physical
acceptance remain unimplemented. Do not represent this as full parity.

### Loan liability and payment slice

Oracle: pages/loans/{index,detail}.vue, the loan form/actions/payment/link
dialogs, summary and projection cards, next-scheduled-payment and api/loans,
and shared loan types. No fabricated loans are seeded into schema 5.
Create a negative IDR account opening on the session snapshot, keeping
the actual principal immutable and all prior periods unchanged. Principal
payments are paired transfers, never new cash-flow expenses; edit, trash,
restore and bulk restore enforce the outstanding cap. Linked nonsplit
post-anchor expenses retain the original source ID, original category for
unlink, and the original cash-account balance. Existing group members are
excluded; grouped linked payments must be removed from their group first.
Correction is a dated, protected noncash balance adjustment, not a historical
anchor rebase. Optional planned/minimum payment and month-end due-day
clamping are supported; fixed-rate estimated projection is a bounded
common Kotlin computation, not the lender's amortization quote. The
original web supports historical pre-anchor linking/recording, overpayment
confirmation and cross-currency; these are deliberately not emulated.
Server persistence, authorization, interest accrual, exact backend
amortization parity and physical frame/render acceptance remain open.

### Account group organization slice

Oracle: settings/subpages/accounts-groups index, list, dialogs for move,
add-accounts, rename and deletion; create-account-group dialog and API;
backend services account-groups/{create-account-group,add-account-to-group,
remove-account-from-group,delete-account-group}. No account groups seeded.
Local single-user membership mirrors the source one-group-per-account rule,
moving from an existing group instead of duplicating money. Deletion unlinks
direct accounts, promotes direct children to the deleted group's former parent,
and preserves the ledger. Nested groups and aggregate subtree balances appear
in the native accounts list; touch move selector prevents cycles. Local
monogram and palette are not server-backed brand search. Bank-linked group
badges/sync, per-user shared account authorization, server persistence and
pause-automation side-effects are open; physical acceptance remains open.

### Surface hierarchy correction

The host loan captures exposed identical dark card and sheet face tones, so
standard content cards inside sheets now use a distinct solid surface tier
in both themes. The underlying dashboard palette stays unchanged. Loan bento
metrics use equal width and intrinsic equal height. This aligns with Apple's
published Materials guidance (distinct floating control layer, standard
materials in content), without copying a particular Apple application.
No optical or frame-pacing claim can be inferred from a software screenshot.

### Vehicle inventory and valuation slice

Oracle inventory.vue, vehicle-details.vue, create-vehicle-form.vue,
shared vehicle types, backend compute-vehicle-value, valuation-timeline,
create/update/delete services. Empty fixture remains empty; no new fake
server rows. Explicit taxonomy and available valuation methods, acquisition
cost/date, profile, year, plate normalization, odometer, current valuation,
summary/activity/information and editable valuation anchor. Anniversary
calculation compounds before whole-IDR final rounding, uses actual calendar
days on partial years, caps at the anchor-relative floor, supports manual,
linear and custom methods. Method changes create a new current-date anchor;
past estimates retain the prior method. Valuation adjustments are single
protected noncash entries. The synthetic account is excluded from regular
transaction sources/destinations and goal allocation. Deletion removes only
this vehicle and its own adjustment rows if no external references remain.
The source delegates deletion to server account services and has cent-level
multi-currency valuation, permission/sharing, real historical transaction and
revision time ordering, server synchronization and account logo integration;
none of these are claimed as verified here. Chart is a local projection.
36 partial, 51 missing, 9 structural-open; none verified for production.

### Connected local general preferences

Oracle settings/subpages/general/index.vue plus account-dropdown-rows and
transaction-rows. Default source excludes system accounts, falls back
safely when no longer available; a specific account payment preference
takes precedence over user default. The journal's upcoming summary is
independently toggleable and its planned detail remains accessible. No
ledger data is removed or affected. Preferences are session-only, not
persisted to server. Payday, credit-limit statistics, savings/tax/income
classification, archived account dropdowns, bank sync, onboarding,
unavailable optional transaction fields, loss alerts and server settings
remain open; there are no inert toggles for them.
37 partial, 50 missing, 9 structural-open; none production verified.

### Vehicle visual correction based on actual host capture

The first full detail capture showed a car glyph for a scooter and overly
vertical information rows. Replace with original category glyphs (motorcycle,
bicycle, land vehicle, mobility, watercraft, aircraft), right-aligned compact
information values, a stable elastic selected tab island and per-section
content reveal on the local tab rather than only at overlay open. Keep solid
content tiers; translucent edge material belongs to floating controls and
sheet, consistent with Apple Materials HIG. Dark and light actual Compose
captures and an expanded create/edit/override/remove interaction test cover
this change. No handset frame-rate, shader, touch, or production claim.

### Data export and shared switch correction

Oracle settings/data-management index, export and export-configure pages,
shared import-export/data-export.ts. All three source format choices
implemented through local serializers: JSON, CSV ZIP (quoted UTF-8 BOM,
spreadsheet formula-leading text prefixed with apostrophe), and actual
OOXML XLSX package with explicit numeric, boolean and string cells, not
CSV renamed to XLSX. Export filters closed date interval for transaction
events and overlapping budgets, account selection for transaction/account
tables, and chosen transaction, budget and subscription groups. Native
document picker requires an explicit user-selected destination; IO occurs
outside the UI thread, duplicate results cannot trigger a second write, and
cancellation/failure never reports success. The local lab schema explicitly
marks synthetic/IDR data and is not the server's v2 import/export schema or
backup. No investments export, importers, provider sign-in, backend plan
entitlement, remote permission or physical SAF roundtrip claimed. The shared
toggle now draws a contrasting inactive track and smoothly retargets both
track and thumb shade from the same spring. No additional dependencies.
40 partial, 47 missing, 9 structural-open; no production-verified route.

### CSV import workflow slice

Oracle csv-import.vue, shared import-export/{csv-import,core}. Source
stages upload, map, conditional account/category resolution, duplicate
review and result. Local UTF-8 input from Android OpenDocument, limited to
2 MB and 2,000 records, strict quoted multiline CSV, BOM and comma/semicolon/
tab detection; header collision/forbidden names rejected. Single existing
manual account/category, signed ungrouped whole-IDR amount, descriptive
column, explicit day/month order for ambiguous dates, bounded fixture
period. Duplicate exact account/date/amount/note and intra-file duplicate
rows are deselected by default; invalid rows never selectable. Revalidated
batch commits atomically. Preserve current balance by offsetting the
account opening; opt-in recalculation moves only rows on or after the
pre-import latest transaction day, while earlier rows backfill. All old
transaction account objects are remapped consistently; batch result
reports before/after and undo restores the whole ledger. No server
worker/SSE, currency conversion, account/category creation/multi-resolution,
tag/payee mapping, fuzzy match, planned merge, import history UI or real
device/provider acceptance is claimed. This is a synthetic lab.
42 partial, 45 missing, 9 structural-open; no production-verified routes.

### Import batch history

Oracle import-history/index.vue. Native local batch result, transaction
list and guarded deletion with explicit confirmation. Delete reverses the
specific batch opening offset and removes only its still-live cash-flow
rows from the original account; unrelated records remain intact. Linked
transfers, moved/trashed rows, group, manually-linked tracker, bill and
loan references block deletion rather than performing source's separate
linked-transfer confirmations without proof. Session undo is supported.
Remote import history, pagination, linked-transfer deletion and provider
authorization remain open.
43 partial, 44 missing, 9 structural-open; no production-verified routes.

### Native transaction automation slice

Local transaction rules for CSV imports: eight condition fields, all/any,
four metadata actions, rule ordering and enable/disable, individual editor
with dirty guard and bounded match preview, history selection/recheck and undo.
Category changes require explicit import opt-in; manual edits stop automation
eligibility and original CSV identity survives note changes to avoid duplicate
imports. Financial fields and account balance policy are untouched. Rules with
missing references are paused before execution. No bank/provider data, remote
worker, FX amount modes, persisted production rule state, complete overlay
coverage or physical performance accepted. 46 partial, 41 missing, 9 structural-open.

### FIRE planner
Common Kotlin math follows web fire-math.ts and build-fire-plan.ts: purchasing
power via real annual returns, fixed liabilities, end-of-month contributions,
selected Lean/Regular/Fat threshold, Barista and Coast estimates, +/- 2 point
real-return range, 25/50/75/100% milestones and unreachable 20-year savings
requirement. Local session assumptions and seed from complete active months
(>=3); manual parameters do not modify ledger. Portfolio, venture, vehicle and
dedicated loan buckets, historical pace and settings, entitlement/backend and
physical acceptance remain open. 47 partial, 40 missing, 9 structural-open.

### Local optimization and reconciliation
Functional optimization directory, exact local duplicate grouping, explicit
survivor selection, filtered manual removal with before/after account impact,
trash-backed remove history and guarded restoration. Transfer detection uses
same-day equal/opposite IDR amounts on distinct eligible accounts; both rows
are reclassified atomically after confirmation and balances must remain equal.
Protected transaction references, dedicated accounts, split/transfer/correction
rows excluded. Provider pending/bank reconciliation, fuzzy match, FX,
AI review, remote history and authorization are not connected. 50 partial,
37 missing, 9 structural-open.

### OFX file import
Local bounded single-account IDR OFX bank/card statement parsing (SGML-style
and simple XML-style fields), exact whole-rupiah values and date-only posted
day. No entity resolution or file/network expansion. Hashed FITID and source
account identity block replays even after notes change or rows move to trash;
the existing account/category mapping, review, balance policy and batch history
are reused with an explicit OFX format label. Multi-account, other encodings,
foreign currencies, investments, full OFX status/metadata, owner permissions,
server lease/worker and device SAF acceptance remain open. 51 partial,
36 missing, 9 structural-open.

### Local manual investment portfolios
Separate IDR portfolio book with create/edit/type/active status/delete; manually
record deposit, withdrawal, whole-unit buy/sell, dividend, fee and valuation
price. Replays entire chronological event history; refuses negative cash/units,
overflow or invalid historical edits/deletions. Weighted-average whole-IDR basis
allocates residual to final disposal. Missing prices do not become market
values. Contribution report uses deposits minus withdrawals by month with
portfolio filters. No journal-linked funding, market/provider data, fractional
units, FX, holding import or production assets. No portfolio data included
automatically in existing journal/asset totals. 54 partial, 33 missing, 9 structural-open.

### Local venture book

Oracle venture.vue, platforms.vue, deal-detail.vue, venture-deal-form,
venture-platform-form, venture-event-form, metrics-summary, events-timeline
and shared types/venture/{enums,deal.model,event.model,platform.model,metrics.model}.
Local SPV single/multi-company terms, platform defaults snapshot, event lifecycle
with initial investment, capital call/refund, manual distribution/carry, fee,
NAV update, exit and writedown. Funded entry terms are locked; references and
chronological replay guard deletion. Entry fee from basis points rounded to whole IDR
unless manually entered. NAV becomes unknown after a cash movement without a new mark;
no pretend market value. Local simple net-invested multiples and P/L explicitly
not full upstream waterfall/IRR parity. No automatic carry, journal links,
production provider access, logo or FX. Never moves journal money. 57 partial,
30 missing, 9 structural-open. No APK or physical acceptance.

### Portfolio trade CSV import

Oracle portfolios/transactions-import/{page.vue,upload-step.vue,column-mapping-step.vue,
review-step.vue,parse-csv-local.ts}. Native local UTF-8 file or paste (bounded parser)
and configurable source column mapping with explicit date order, review of whole IDR
buy/sell rows, optional fee and IDR column. Invalid quantities, fractional prices,
foreign currency, unrecognized sides and exact duplicates are excluded. Replay source
hash survives edits; deletion is explicit. All selected events must replay without
negative cash or units; no auto-deposit, quote lookup, AI or real trades. Local result
reports before/after cash. No provider security resolution, support for all side
mapping values, fractional assets, FX, linked journal funding, API or physical evidence.
58 partial, 29 missing, 9 structural-open.

### Fresh-account register migration (YNAB / Wallet)

Oracle shared import-export/{ynab-import,budget-bakers-wallet-import}.ts,
wizard file-upload and store sources. Bounded UTF-8 fixed-header parser
and file/paste preview. YNAB uses separate outflow/inflow and synthetic
Starting Balance opening; reciprocal named transfers must match uniquely.
Wallet uses semicolon, positive amount with Income/Expense direction,
source currency and transfer marker. Pair only exact equal/opposite IDR
and unique shared timestamp; ambiguity or unsupported rows blocks whole batch.
Explicit user confirmation for IDR and fresh accounts, deterministic names,
duplicate batch/name protection, balances of original accounts unchanged.
Category/payee exact matches only, otherwise default category; source note,
category, payee, label and payment text retained in notes. No provider,
remote workers, existing-account linking, multi-file, automatic category/tag
hierarchy, non-IDR/fractional values or handset evidence. Microsoft Money binary
and statement AI extraction require actual backend/secure provider connection
and remain missing. 60 partial, 27 missing, 9 structural-open.

### Local payee detection settings

Oracle settings/payees/components/{settings-tab,ignored-names-section}.vue and
categorization-mode-options.ts. Actual local description detection setting
controls exact normalized full-description existing payee/alias match in CSV/OFX.
Bulk enforce/hint/off mode is explicitly confirmed. Enforce changes category
only with user's import category replacement opt-in; hint is visible in review
without rewriting mapping. Ignored name list prevents future matching and
retains existing payee records rather than server force-deletion. Explicit source
payee from register also respects ignored list. No new-payee threshold/promotion,
AI extraction, backend settings or historical mutation. 61 partial, 26 missing,
9 structural-open.

### FIRE local asset-source connection

Source composable/fire/build-fire-plan.ts buckets accounts, portfolios, ventures,
vehicles and dedicated loans; liabilities remain fixed separately from invested
assets. Native local snapshot adds explicitly selected portfolio and venture
valuations, vehicle ledger values and dedicated outstanding loans. A standalone
portfolio/venture book is not journal-linked: opt-in only to avoid counting the
same funding twice; vehicles may be illiquid. Missing portfolio price or funded
venture NAV blocks inclusion, rather than using zero. Applies selected totals
only on explicit action, preserves other assumptions, no journal mutation.
Historical asset pace, recurring actual contributions, backend and device
acceptance remain open.

### Identity flow and credential-free transport boundary

Oracle: auth login/register/verify-email/forgot-password/reset-password/welcome,
routes/guards.ts, lib/auth-client.ts, lib/reset-password-token.ts, stores/auth.ts,
shared const/auth.ts, backend config/auth.ts, better-auth middleware and
extensions/routes. Better Auth uses /api/v1/auth, signed cookies and server
authorization, conditional email verification, 8–128 password characters,
60-second web resend cooldowns, IDR-only initial base currency, and server
session revocation on password reset. The web callback handles OAuth and the
backend includes an Expo bridge but does not trust the inherited native scheme.
Do not register an unverified callback scheme or put cookies/reset tokens in
navigation state; Android passkeys require server-side challenge verification
and verified application/domain association.

The KMP IdentityFlow guards route transitions and accepts typed, matching
request replies; stale responses, wrong operation responses, missing reset
authorization and invalid inputs fail closed. Reset and verification cooldowns
are separate. Compose replaces the financial shell while the isolated identity
flow is open. Credentials are composable-local, masked, not saved and restricted
to explicitly synthetic email addresses; the only adapter is deterministic,
synchronous sample behavior. It cannot send mail, grant server access, store
or change a real password, or deliver tokens. The financial ledger is unchanged.
Six auth routes are partial, not production-verified; OAuth, actual user
sessions, secure credential transport, verified links, provider capability and
backend integration remain open. No manifest link, network permission or
packaging change. References: Android Developers unsafe deep links, Android
passkey architecture, Better Auth security documentation.

### Security management contract and confirmations

Oracle: security index, login-methods, active-sessions, password-section,
wipe-data-section and delete-account-section; frontend API user.ts and
backend user.route.ts, auth-sessions controller and list-auth-sessions service.
Actual session list is user-scoped GET /user/sessions rather than the
fresh-session-only Better Auth list endpoint; revoke one or other sessions
uses Better Auth. Real provider unlink, passkey rename/delete, fresh-session
password initialization and password change require server responses. The
web guards the last usable login method; native sample projection protects it
and never revokes its current/unknown session. KMP state uses opaque
display-only IDs, no bearer token/IP/password. Dedicated Compose methods,
sessions and password panels perform isolated fixture mutations and mask
composable-local password inputs. OAuth/passkey linking is not connected.
The danger panel validates exact WIPE MY DATA or the sample email and
simulates a separate shared-resource acknowledgement before request readiness.
It cannot wipe or delete even the disposable ledger, and does not claim
shared-resource or billing data from production. The five security routes
remain partial. No backend endpoint, live session or packaging was touched.

### OAuth/MCP consent scope contract and sample connected applications

Oracle: oauth-authorize.vue, oauth-callback.vue, toolset-selection.ts,
toolset-picker.vue, common/const/oauth-scopes.ts, API mcp.ts, shared types/mcp.ts,
backend services/mcp/oauth-scopes.ts and AI connected-apps page. Server consent
signs the raw oauth_query verbatim (including repeated keys) and relies on
Better Auth authorization and redirect validation. Native must not reconstruct
that query from parsed parameters, consume an arbitrary callback, or retain a
cookie in navigation state. No callback manifest or network transport added.
KMP ConsentOffer rejects unknown, unverified or malformed offers and limits
selected scopes to originally requested and actually offered toolsets. Core is
always counted; the compatibility warning is 128 tools, not a universal server
limit. Unlike web's initial write-on selection, native sample mutation
permissions start off deliberately; hidden claudeai is only retained if
requested. Tool counts and destination hostname are explicitly synthetic.
Compose review/deny creates only a sample projection of scopes (no token),
and connected-apps can revoke that projection. The callback contract accepts
only a matched correlation and typed server-like outcome, maps to internal
destinations, and is exercised with a one-use local scenario; does not claim
server verification or actual navigation on an external callback. Four
routes partial, live integration, AI models and feature configuration open.

### Sharing and household sample lifecycle

Oracle: shared-with-me.vue, household/index.vue, frontend API share.ts, shared
types/sharing.ts and backend share.route.ts, invitation create/accept/resend,
member update/leave and authorize-account-write/can-user-access-resource.
Household resource IDs belong to the owner; no manage permission for a
household. Account/household write scopes permit own/all transactions;
tracker write only attaches/detaches the recipient's own transaction and
does not grant account writes. Read drops the write policy. Invitation
acceptance requires the rightful recipient, active nonexpired invitation,
matching base currency and backend seat/currency locks. The common
contract tests these local predicates; the isolated fixture supports
receive/review/accept/decline/leave, member permission update/revoke, and
sample invitations with 7-day expiry, at most 10 pending, and 3 resends
per 24h. Only @example.invalid addresses are accepted. No genuine emails,
invite links, tokens, externally shared resources or financial transactions
are created/deleted/changed. No real seat entitlements, reciprocal
back-invite, cross-tenant access/cleanup, notification delivery or backend
transactions; both routes remain partial.

### AI configuration privacy and model resolution

Oracle: shared settings types, ai-connections, ai-feature-settings,
resolve-feature-model-display, ai-model resolution ladder and
ai-custom-instructions, frontend AI models and features pages. The common
projection preserves six feature types, 20-profile cap, case-insensitive
names (50 characters), model limit (200), instructions (2000), default
profile ordering and deletion clearing explicit pins. Explicit invalid
private selection remains a retry candidate; automatic selects the first
valid private profile. If any private profiles exist and none is usable,
automatic resolution refuses instead of sending data to an included
server. The pure contract also covers eligible explicit server selection
and no-private-profile server default; actual server availability is false
in native lab. Custom instructions cannot be applied to server-served
features. Native profiles contain only local sample provider/name/model
metadata; no credentials, custom provider URLs, model listing, real
connection validation, production settings, AI requests or ledger mutation.
Two additional routes partial, actual AI categorization remains missing.

### AI categorization candidate and run preparation

Oracle: optimization page, use-categorization-run, run-bar, backend
categorization-candidates, categorization-scope, trigger and history
controllers/services. Manual candidate selection and trigger share the
default-category predicate: account owner rather than transaction author,
no existing categorization metadata, no transfers, payment children or
planned rows. Native lab's owned disposable journal contains no real
categorization metadata; additionally excludes locally protected,
correction, split and linked rows conservatively. The common contract
preserves the 5,000 run cap, newest-first order and explicit subset vs
all distinction; a stale/empty subset is rejected instead of being
broadened into all candidates. Compose presents the actual projected
sample ledger, review count, model settings and truthful empty history.
No AI execution, job enqueue, costs, usage, categories or ledger balances
are changed. Server-side ownership, worker write recheck, 3/hour server
credential budget, lock, SSE and history remain unconnected.

### Statement source / Microsoft Money preflight

Oracle: import-export/statement-parser upload, store and file-validation,
MS Money index/file-upload, store/import-ms-money and shared
import-export/ms-money-import contracts. The web estimates/extracts each
document through the backend, then resolves accounts, currency conflicts,
duplicates and an import job. MNY is an encrypted binary database parsed
server-side; upload lease is 30 minutes idle, four hours absolute, with
50 MiB and 100,000-row caps. Native stages only synthetic local metadata
using bounded streams (10 MiB statement, 50 MiB MNY), no raw bytes,
URI grant, password, logs, file upload or network. PDF magic can occur in
first 1 KiB; possible signed PDF container is marked unparsed, while image
signatures are format-specific. A successful MNY preflight means extension
and measured size only, not decoding. The KMP lease contract fails closed
after expiration; no local upload ID is manufactured. Eight statement
files and 100,000 characters of tabular paste are conservative lab-only
limits. Structured CSV paste invokes the existing actual parser, mapping
and review instead of guessing free text. Existing CSV commit still
requires its normal explicit review. PDF/image AI extraction, encrypted
MNY decoding, mapping/transfer/void handling and server jobs remain open.

### Provider, billing, administration and route compatibility boundaries

Oracle: accounts integration details and rename/disconnect dialogs,
bank-data providers API and route/controller; billing guard, plan-billing
view-model and shared billing types; admin page, notification draft and
admin routes; not-found and current router. The synthetic connection uses
only existing disposable ledger account references, supports rename
(255 characters), consent expiration inspection and explicit disconnect
without deleting accounts. Actual provider capability, credentials,
entitlement, ownership and sync responses must be server verified; lab
cannot call these endpoints. Billing starts unverified and uses clearly
labeled sample projections for trial, expired period, paused, past due,
cancellation, lifetime, activation and App Store versus Stripe provider.
No price or entitlement claims for the real user, checkout, charge,
portal or plan mutations. Admin starts unauthorized, sample preview is
not a role grant; price sync/upload remain disabled, draft notification
requires explicit @example.invalid recipients (max 20), title ≤200,
message ≤1,000; no all-user or real notifications or URL. The compatibility
resolver covers nine structural aliases, the newly implemented routes and
unknown/missing resource recovery. It rejects external, query-bearing,
encoded and malformed paths and never echoes the attempted path.
Internal route check is explicitly lab-only; no intent receiver, OAuth
deep link or actual production auth/base-currency guard. Structural
records remain open pending complete navigation/guard verification.
All 87 nonstructural records now have *partial* implementations; no
production route, action-instance or device coverage claim is implied.


### Exact host evidence and overlay action inventory

Exact bf1ca92d0e4d03eab4b193f506873ab68f078e49 (tree
3c51e2dab0fd2d4da2da4fd2241a50fa498f1dc9), run
https://github.com/man612/Kasana/actions/runs/49919132702: 178 app and
44 shared host tests, zero failures/errors/skips; 173 source-rendered PNGs;
artifact SHA256 3a9d206539e6d883e05f3ed737a91d44a3d186460128d8c1f2af8d83e17d5a80.
The previous 488b307 run caught the AI categorization review's clipped
pinned action. Fixed the outer scroll ownership, then asserted the
review heading and visible disabled run button. Physical NOT_RUN,
installer NOT_BUILT, no production verification.

Scanner scripts/lab/native/scan-overlay-actions.py verified all 237 exact
Vue blob hashes against overlay-source-inventory.json at oracle
3f19afa12a51723886f3807238986538edc23b91 before scanning template
attributes/tags. 1,364 source candidate anchors (676 event, 359 model,
519 overlay, 428 native control, overlapping kinds); 28 dynamic
anchors, 18 files with no recognized anchors need manual review.
Transaction-editor dialog-content.vue alone has 91 candidates. This is
neither unique popup count nor complete runtime-action inventory.
The deterministic data includes only source locations, kinds, tag and
attribute names, never expressions or payloads. All candidate behavior
remains unverified; reviewers must resolve callers, aliases, slots,
dynamic state, navigation, negative/error cases, native equivalents
and device/host acceptance separately. No gate change.

Reproduce against a checkout of the pinned web oracle:
```sh
python3 scripts/lab/native/scan-overlay-actions.py --root /path/to/oracle   --output docs/lab/native/overlay-action-candidates.json --compact
python3 scripts/lab/native/test-scan-overlay-actions.py
```

The audit is source-only; it does not expand native runtime capability.

### Transaction editor: reusable template actions

The exact prior audit-only head 3ef5080063c64e2c2d465fd042893cfbefde00ad
passed host preview run 49920708135. Reviewed pinned web oracle
manage-transaction/components/templates/{templates-drawer,templates-panel,
template-form-dialog,template-preview,template-row-content}.vue,
use-template-list.ts, use-transaction-templating.ts, use-applied-template.ts,
template-to-form.ts, form-to-template.ts, template-staleness.ts and frontend
transaction-templates API. The inventory contains 45 candidate anchors in
those five Vue files (not 45 independent behaviors).

Local ordinary creation exposes a reusable template list: search, expand
preview, save from current draft, update applied, save as new, edit, remove,
apply and detach. Template edit pins or omits each account/amount/category/
payee/tag/payment/note field; amount requires a pinned eligible manual
account, supports zero as a saved template value (actual transaction still
requires positive amount) and keeps the whole-IDR limit. Selected category
is explicit; unspecified category resolves to the lab default. Updating an
existing template retains its unpinned account/amount choices. Names are
case-insensitively unique, max 100 characters; max 100 templates is a
conservative synthetic-session limit, not a server entitlement. Refuse
application while any pinned reference is missing, rather than silently
applying a stale or different account/category/payee/tag. Edit can repair
those references, including deleted tags. The web resolves some stale
references into blank fields instead; this conservative deviation is
intentional until full account/category validation and server parity.

Template identity is session-only and separate from the immutable journal
and its undo snapshot. Apply explicitly replaces template-carried values,
clears auto-tag ownership, and requires confirmation when splits or the
external reference/link would be dropped. No money moves; ordinary
Ledger.accepts and save remain separate. The date/time/planned status stays
as chosen in the isolated date model. Detach or delete keeps draft values;
changing transaction type drops the association. Edit cancel/dirty
discard, delete confirmation, and nested picker back preserve the parent
draft. No transfer/edit-receipt templates, actual network CRUD, tenant
scope, entitlement, durable storage, FX, original currency, multi-account,
full keyboard shortcuts, hover/prefetch/retry or physical focus/optics
parity is claimed. Software host screenshots and exact-head tests are
required before claiming this slice passes; route/action/device release
gate remains closed.

### Transaction duplication and optional detail removal

Pinned web oracle can-duplicate-transaction.ts validates picker eligibility,
transfer opposite/locked legs and writable destinations; form-to-duplicate-
prefill.ts creates a fresh draft with current time and appropriate field
subsets, excludes saved linked payment identifiers. Native now confirms
duplication from receipt or edited draft, rechecks actual manual accounts
and paired transfer direction, rejects adjustments, linked payments or
archived destinations. It always creates a new draft key and clears the
old editing ID and per-split keys; no ledger mutation until normal save.
Date/time use the frozen synthetic session; planned copy uses tomorrow
rather than a past/invalid planned date. Uncommitted editing values are
copied, not silently saved to the source. Production account permissions,
linked/multi-account payment legs, FX and external providers remain open.

Web use-optional-field-removal.ts confirms filled field removal. Native
additional details now pop a reversible confirmation to clear tags (and
their automatic ownership), external reference or URL; cancel retains
the exact draft. Unsaved changes never mutate receipt metadata until
normal save. Invalid HTTP(S) URLs automatically keep the details visible
with an accessible error and existing save gate. Unlike the web, cleared
optional fields stay available while the expanded detail section is open.
Attachments, location and original currency removal remain unimplemented.

### Transaction date and posted/planned status guard

Oracle dialog-content.vue isPlannedToggleVisible, isSavedManualPlanTogglable,
setPlannedMode, time watcher and date validation distinguish ordinary
creation from editing an existing actual record; removing a plan clamps a
future timestamp to now. Native now shares one draft-date policy between
calendar and Ledger.accepts. Existing posted rows cannot become plans
through toggle, calendar or direct draft submission; existing plans must
be explicitly switched off before a posted date is allowed. The synthetic
date floor combines history, applicable opening dates and loan anchor;
transfer dates never extend into the future. New ordinary drafts retain
the existing lab behavior of inferring planned status from a future day.
Unchecking a future plan clamps both date and clock to the frozen session.
Calendar gives explicit errors for malformed clock, unavailable day and
future time and rechecks current draft key/ledger before applying. Editor
exposes an inline date error. Existing posted/planned underlying ledgers
remain unchanged until ordinary save. This lab uses future days only
for planned rows, not the web's flexible historical/future-date behavior,
and does not claim real live clocks, time zones, device keyboard or
provider-specific planned account ownership.

### IDR refunds in the disposable Android session (17 December)

The transaction receipt links posted expenses with same-day or later
unsplit credits, in either direction of navigation. An explicit positive
share reserves one primary or split allocation per purchase/credit pair.
Several purchases can share one credit. An expense can receive multiple
credits. The picker excludes duplicate pairs and uses unreserved amounts.
Change a share atomically, or confirm removal from either receipt. The
journal offers a refund filter, gross amount, net label and one-step undo.
Closing the receipt retains saved links for this ViewModel session only.

Reference contracts checked in the web source and backend include
derive-refund-role.ts, validate-refund-links.ts, refund-share.ts,
category-allocation.ts, get-cash-flow.ts, get-plan-activity.ts,
spending-stats.ts and partial-refund-netting.e2e.ts. For a 100 expense
and a 120 credit with 30 assigned, the ledger retains -100 and +120.
Reports count 70 expense and 90 income on each row's date. Tracker
totals use only linked rows. Budget activity credits the original
allocation on the credit date when the plan contains the purchase.
Otherwise the credit remains in its own category. Account balances,
balance history and original transaction rows stay unchanged.

Trash suspends the pair until both records return. Reserved capacity
remains locked to permit safe restoration. Purge removes affected links.
Unlink before editing the underlying record, rolling back a linked CSV
batch or converting a linked record to a loan payment or transfer.
Category replacement follows the referenced split. Tests exercise
monthly boundaries, split caps, tracker scope, budget scope, restoration,
purge, invalid replacements, UI editing, undo and filtering.

Limits: synthetic whole IDR, local session and single-period lab budget.
No server persistence, cross-currency conversion, external purchases,
split credits, reversed income refunds or editable dates on linked rows.
Exports retain original entries and omit lab links. No production
acceptance, physical motion measurement or installer is implied.

## Cross-module lab checkpoint — 17 December 2026

This section supersedes earlier session-only and refund export notes for the lab.
A temporary session is still the default. General settings allow explicit opt-in
to one encrypted local book using Android Keystore and AtomicFile. Committed
financial records, trash, local books, templates and display preferences are
included. Identity scenarios, drafts, raw import buffers, undo and file handles
stay transient. A read failure blocks autosave over that copy. Storage failures
appear in the shell. This is a synthetic-data lab with no production transport.
Host crypto and injected-store tests do not prove OEM Keystore behavior, file
durability on process death, or recovery on a physical device.

- 3d1180c, run 49938054306. Local book persistence and restore checks.
- 0b5f9bb, run 49938665937. 250 tests, 194 renders. Monthly balance history,
  period reports, widget netting, stable entity keys and export of refund links
  only when both records are included by the transaction filter.
- 94c759e, run 49939574895. 254 tests, 196 renders. Journal batch selection
  restricted to eligible standalone entries. Review before changes, one undo,
  separate recoverable trash rows. Selection limit 100. Category assignment
  preserves tags and adds the category defaults. Restored books skip duplicate
  writes. A failed read never authorizes a replacement.

The following changes require their own workflow evidence. Investment positions
use only events up to the displayed date, with the current enabled book list.
Missing prices and missing venture NAV block inclusion. Net worth defaults to
account balances. Optional selections are transient and reset with the period.
FIRE uses the same valuation rules at the ledger date. Manual books can overlap
with account entries. No automatic matching, live quotes or FX are implied.
Budget comparisons reuse today's allocation structure and matching elapsed
days, including shorter months. They do not create past plans or roll balances
forward. Pivot details use the same net allocations as their displayed totals.

Keep the 96 route statuses and all device gates open pending actual acceptance.

### Bank statement and investment portability

The CSV review wizard accepts a signed amount or separate debit and credit
columns for IDR. Explicitly labeled pairs are recognized when no signed
amount column is present. Switching modes clears amount mappings. Two-sided
rows, zero-only rows, signs in split columns, grouping and fractions fail
validation. Existing duplicate review, balance policy, automation opt-in,
commit and rollback still apply. No statement ever commits on selection.

A separate investment group exports manual portfolio and venture events in
JSON, zipped CSV and XLSX. Date filters limit events and their parent records.
Account filters apply only to the ledger. No investment source fingerprints
are included. Export files are unencrypted and are not restorable snapshots.
PDF/image extraction, encrypted Money databases, provider connections and
real identity flows still need services outside this isolated lab.

### Protection and rendering notes

The journal, duplicate scan and automation rules share derived per-ledger
protection sets. Reserved refunds are excluded from automatic changes even
while one side is in trash. Rule validity is checked before scanning a set.
Security and General share the same local storage confirmation control.
Synthetic login state is independent of local persistence. Lightweight mode
is optional and combines reduced motion with solid surfaces, bypassing
backdrop capture while retaining the previous glass preset. Host screenshots
cannot establish GPU cost, pacing, or battery impact.

Verified host runs include 87cf27e (49962669845, 258 tests and 200 renders)
and 281ba8b (49963148013, 262 tests and 202 renders). Subsequent changes
must be checked against their own exact workflow run. Import review now
shares its amount, opening adjustment and resulting balance calculation
with commit. Flagged-only view does not alter selection. Distinct warnings
identify two populated columns, no populated column and malformed values.

### Journal integration and saved views

The journal groups, totals, batch selection and restricted export use the same
query against one ledger. A source is resolved again after each ledger change.
Missing budgets, trackers and import batches produce empty results. Pivot,
spending, cash flow, tag spending and category widgets use net contributions.
A fully allocated transaction no longer appears under an empty remainder.
Transfers and corrections remain searchable with zero cash-flow contribution.
Budget detail retains budget-period attribution. Trackers use whole posted
records. The displayed receipt stays at its original signed amount.

The native filter sheet previews counts and commits on Apply. Closing cancels
draft changes. Search includes split notes, references, names, aliases, tags
and exact amounts. Date bounds are inclusive. Amount ranges use the magnitude
of the original entry. The rolling windows follow the Vue saved-views.ts
calendar offsets from the synthetic as-of day. Picked months instead follow
the period rail. Named views are explicitly saved, skip temporary sources
and search text, and follow the local encrypted storage preference. Missing
references disable a view until the user removes it or restores the reference.
No remote view sync or cross-device sorting is implied.

Journal-only exports contain a summary and the matching posted entries, with
separate original and attributed amounts. Full export settings remain separate.
Device file-picker completion and large-journal timing still need measurement.
See JournalQueryTest, LocalBookTest, LabRenderTest and PreviewNarrowTest.
