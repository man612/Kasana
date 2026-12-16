# Native reconstruction gate — 16 December 2026
This branch is an isolated synthetic lab, not Lajur release. Owner rejected the previous profile candidate.
The web router at oracle 3f19afa12a51723886f3807238986538edc23b91 and the prior integration head
06d3d157bccd7ccad8cbdc7dfb72a3835ea4a879 have identical router blob bff4764c6403540bafcf903acb06f3f8c698ed0c.
See route-reconstruction.json: 96 records, 89 component bindings, 88 unique Vue files.
Seven redirect-only records plus two layout records: structural-open. 29 partial and 58 missing.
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
