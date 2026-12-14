# Lajur. — Design decision register and review sequence

Date: 14 December 2026 WIB. Design documentation only; engineering acceptance HOLD.
This index consolidates owner-approved direction, recovered historical decisions and outstanding visual reviews. It is not a new implementation roadmap superseding the maintenance roadmap, nor authorization to merge, deploy, change product behavior or modify the active engineering candidate.

## Source and custody

- Repository main at inspection: 86d901d39f03668ab4f02100f0aa4dfbcd6d1d56.
- Source reference: [draft PR #163](https://github.com/man612/Kasana/pull/163), head 6a4bafbab3010d8ee624496f66064d20f59d6e20, open/unmerged. This is remote source, not proof of local successor or runtime design.
- [Owner Worthful visual reference (14 December)](LAJUR-WORTHFUL-VISUAL-REFERENCE.md): five screenshot observations, original image hashes, Lajur-specific design translation and UI technology uncertainty; no new feature or library approval.
- Existing exact decision documents: [D-039](LAJUR-OWNER-DESIGN-D039.md), [D-040](LAJUR-OWNER-DESIGN-D040.md). Preserve them as historical evidence. D-040 supersedes D-039's pending navigation line.
- D-001–013 recovered from dated 13 Dec owner design records and addenda; D-014–029 from recovered owner mandate/register; D-038–040 from direct current owner selections. D-030–034 recovered from explicit owner selections in the 13 Dec conversation at 23:36–23:44 WIB; D-035–037 remain incomplete. Historical assistant exploration labels alone are NOT equivalent to recovered owner approvals.
- This file contains only product design requirements safe for public repository publication, not private conversations, personal data, local artifacts or credentials. Original visual assets/receipts have not been copied into the public repository. D-008 original left-wallet artwork remains an external owner reference, not a licensed production asset claim.

## 1. Foundation — owner-approved direction

| ID | Direction | Required behavior / visual intent |
| --- | --- | --- |
| D-001 | Neutral Graphite | Default dark overlay #181818; other selectable references: Pure Black #080808, Obsidian #101010, Carbon #202020, Graphite Gray #292929, Warm Charcoal #1C1B19. Separate theme, accent, material, overlay tone. Alternate/light exact tokens not frozen. |
| D-002 | Poppins | Primary typeface replaces Manrope. Reference editor amount 42/600, balance 31/600, page title 28/600, group title 19/600, body 15/400–500, row 15/600, button 14/600, supporting 13/400, nav 12/500 (CSS px / weight); verify available font weights, numeral fit and readability. |
| D-003 | Purposeful motion | All meaningful visual state changes, enter/exit, position, height, widgets, lists, controls, charts, icons, feedback; contextual dim/blur only for actual foreground separation; no perpetual loops or delayed action, preserve reduced motion, focus and drafts. |
| D-004 | B — Soft Focus | Default interactive overlay backdrop blur 4 CSS px, black dim 25%, recognizable background and sharp foreground; do not accumulate nested blur. |
| D-005 | D — Adaptive Capsule | Four primary destinations, active icon + label expands, separate circular Add; D-040 selects floating composition. |
| D-006 | Slower coordinated icon motion | Slightly elastic, interrupted/reversible, object-specific; capsule 380–450 ms, icons 450–550 ms, label 220–300 ms, page 300–400 ms starting references, not frozen timings. |
| D-007 | A — Fluent Filled, Tinted 6% | Category/entity container tint 6% independently of glyph full color; preserve IDs, custom colors, logos, monograms, images and picker. |
| D-008 | Soft Extruded 2.5D | Rounded solid filled glyph, one hue with tonal front/back/details; thin offset same-hue depth, controlled edge highlights; approved left-wallet reference, not translucent right-wallet plate. Subtle white front overlay 6% where suitable is distinct from container tint; no blanket pale coating, thick extrusion or realistic 3D. |
| D-009 | Precision Thin animated functional icons | Neutral outline reference 1.15 stroke / 24 viewBox; rounded joins/caps as appropriate. Search lens, filter knobs, pencil, trash lid, copy sheets, export tray, gear, calendar etc. semantic event-driven motion; fallback press/release. Separate from colored entity artwork. |
| D-010 | Adaptive Floating Surface | Unified interactive dropdowns, menus, popovers, dialogs, sheets and panels; D-004 focus treatment, simple informational tooltip exempt. Retain technical modality, anchoring, dismissal, keyboard, scroll and nested lifecycle. |
| D-011 | Unified Popup Content Anatomy | Centered hero, title and description; contextual detail left label/right value when appropriate; stable footer, secondary left and single primary right, one action full width. No irrelevant context box or fixed height. D-039 updates hero proportion. |
| D-012 | B — Animated UI Demo Guidance | Miniature actual Lajur controls/flows with replay, interruption and reduced motion; preserve existing inline help, examples, warnings and links. Synthetic guidance never performs real financial writes. |
| D-013 | A — Pure Solid Buttons | Filled buttons opaque; no decorative gradient, glass, extrusion, bevel, rim light or ornamental shadow. Keep ghost/outline roles, white primary dark mode / dark primary light mode, semantic destructive color, focus, disabled and pending states. |
| D-014 | Adaptive Editorial Finance / Borderless Solid Composition | Clean-sheet presentation-layer reconstruction, hierarchy driven by content, typography, spacing and proportion. Retain Vue, functionality, route/data/security contracts; not merely restyling. D-039 allows eligible card material without blanket borders or glass. |
| D-039 | Balanced Chromatic | See exact addendum: high contrast text, moderately saturated colors, material-aware cards/widgets/panels, organic curves, rounded-square 1:1 modal hero. |
| D-040 | A — Floating Adaptive Capsule | See exact addendum: floating dock, solid active indicator, object-specific motion and separate Add. Existing gestures, route contracts and secondary destinations remain. |

### Current shared visual contract (reference values, not production-frozen tokens)

| Role | Dark | Light |
| --- | --- | --- |
| Canvas | #0B0B0B | #EDEDE9 |
| Card | #1A1A1A | #FFFFFF |
| Main text | #FAFAFA | #151515 |
| Secondary | #DEDEDE | #353535 |
| Supporting | #B5B5B5 | #626262 |
| Blue | #467FE0 | #306AC5 |
| Green | #35B779 | #218755 |
| Red | #E45C61 | #C84049 |
| Orange | #E39740 | #B76C20 |
| Purple | #9069D8 | #7951BB |
| Yellow | #D9AF35 | #997116 |

Keep semantic/user-selected colors and accents; no global forced recoloring. Four material presets Solid / Soft Edge (default) / Frosted Glass / Polished Glass. Opaque Soft Edge uses restrained asymmetric rim; glass is controlled translucency and blur, never foreground opacity. D-039 card-study reference 88%/84% opacity, 12px blur; historical overlay study 95%/92%, 12px desktop / 8px mobile; these are distinct surface roles, not competing global tokens. Polished saturation 1.14. No blur on each dense list row, no blanket glass on inputs/buttons. Opaque fallback, reduced motion/transparency, composed-background contrast and device testing required.
Card radius 18px, modal 24px, hero 76×76px radius 23px glyph 38px (D-039 latest reference); 6% tint; popup title 19–20/600, footer target >=44px, secondary/primary gap ~8px. Geometry subject to responsive verification. Charts use rounded strokes (reference 2.7px), shape-preserving interpolation through actual observations, rounded bars when appropriate, distinct series/legend and accurate raw values, no invented extrema, no smoothing across missing observations. Preserve chart types and interactions (do not replace bars/pivot with lines).
D-040 study dock 64px, inner active 52px, separate Add 61px, glyph 24px, capsule 430ms/icon 520ms; reference only. At 320/390/412 widths check localized labels, >=48px effective hit targets, safe-area, keyboard and fast interruption. Desktop Adaptive Dual Rail remains separate.

## 2. Page decision register

Status definitions: OWNER_ACCEPTED_DIRECTION = explicit design direction recovered; HISTORICAL_EXPLORATION = candidate name exists but final owner selection not independently recovered here; UNKNOWN = evidence absent. A direction is not an exhaustive screen design, a production token lock, implementation or engineering acceptance.

| ID | Direction / domain | Status |
| --- | --- | --- |
| D-015 | Adaptive Bento Dashboard — refined by [R01.1 option B: Adaptive Intelligence Bento](LAJUR-DESIGN-R01-1-DASHBOARD.md); balance hero, paired spending/recurring insights, recent activity; all widget types and personalization retained | OWNER_ACCEPTED_DIRECTION |
| D-016 | Bento Directory Mobile — secondary feature discovery, real menu hierarchy | OWNER_ACCEPTED_DIRECTION |
| D-017 | Adaptive Dual Rail Desktop — primary rail and contextual navigation | OWNER_ACCEPTED_DIRECTION |
| D-018 | Grouped Bento Journal — transaction grouping and clear amount/category/date hierarchy | OWNER_ACCEPTED_DIRECTION |
| D-019 | Adaptive Asset Bento — actual account/asset identity and groups | OWNER_ACCEPTED_DIRECTION |
| D-020 | Adaptive Bento Editor — amount-first, retain existing conditional fields and modes | OWNER_ACCEPTED_DIRECTION |
| D-021 | Adaptive Bento Receipt — actual transaction identity, amount, context and actions | OWNER_ACCEPTED_DIRECTION |
| D-022 | Integrated Solid — shared control composition, preserve functionality | OWNER_ACCEPTED_DIRECTION |
| D-023 | Adaptive Bento Picker — selection, identity, search and state | OWNER_ACCEPTED_DIRECTION |
| D-024 | Adaptive Bento Calendar — date and financial context | OWNER_ACCEPTED_DIRECTION |
| D-025 | Adaptive Bento Period — existing period/range controls | OWNER_ACCEPTED_DIRECTION |
| D-026 | Adaptive Bento Charts — meaningful financial visualization modules | OWNER_ACCEPTED_DIRECTION |
| D-027 | Adaptive Analysis Workspace — retain all actual reports and controls | OWNER_ACCEPTED_DIRECTION |
| D-028 | Adaptive Planning Workspace — actual planned finance features | OWNER_ACCEPTED_DIRECTION |
| D-029 | Adaptive Budget Blocks — budget grouping, progress and numeric alignment | OWNER_ACCEPTED_DIRECTION |
| D-030 | Adaptive Goal Bento | OWNER_ACCEPTED_DIRECTION (13 Dec 23:36:56 WIB) |
| D-031 | Adaptive Monitoring Bento | OWNER_ACCEPTED_DIRECTION (13 Dec 23:38:25 WIB) |
| D-032 | Adaptive Recurring Bento | OWNER_ACCEPTED_DIRECTION (13 Dec 23:40:00 WIB) |
| D-033 | B — Adaptive Portfolio Bento | OWNER_ACCEPTED_DIRECTION (13 Dec 23:42:04 WIB) |
| D-034 | B — Adaptive Debt Bento | OWNER_ACCEPTED_DIRECTION (13 Dec 23:44:05 WIB) |
| D-035 | Adaptive Asset Garage — existing vehicle-linked inventory only | HISTORICAL_EXPLORATION |
| D-036 | Transaction Automation & Rule Builder — historical topic, not final selection | HISTORICAL_EXPLORATION |
| D-037 | Not recovered | UNKNOWN |
| D-038 | B — Adaptive Data Bento — Import & Export Workspace | OWNER_ACCEPTED_DIRECTION |
| D-039 | Balanced Chromatic / materials / curved charts / hero | OWNER_ACCEPTED_DIRECTION |
| D-040 | A — Floating Adaptive Capsule | OWNER_ACCEPTED_DIRECTION |

Do not renumber or reuse D-035–037. D-030–034 are already accepted and must not be put back to a choice vote. Recover missing explicit owner selections or revisit them only when their natural menu review arrives. Do not claim previously generated galleries are original approved screenshots or complete functional coverage.

## 3. Sequential visual review — proposed order, not new design approvals

Review one real page or coherent interaction family at a time. First read exact source and locale, identify actual controls, conditional states and route contracts; then show one integrated in-chat interactive SVG preview of the existing approved direction (mobile and desktop as relevant), with alternatives ONLY for unresolved decisions. Record specific owner feedback and accepted scope in this register or linked addendum on the documentation branch. Do not show a 34-page generic gallery, ask to choose again among settled options, or invent data/feature contracts. Use synthetic examples and disclose omitted states. Separate design review from exact Vue runtime proof.

| Review | Actual navigation / scope | Prior direction | Preview status |
| --- | --- | --- | --- |
| R01 | Dasbor: all 18 real widgets, period, widget catalog and edit mode | D-015 | R01.1 option B accepted and [specified](LAJUR-DESIGN-R01-1-DASHBOARD.md); [R01.2.01 B — Immersive Balance Explorer](LAJUR-DESIGN-R01-2-01-BALANCE-TREND.md) accepted; NEXT R01.2.02 Struktur Pengeluaran |
| R02 | Akun: overview, account/group rows, bank connections only if retained, shared/vehicle sections, account detail | D-019 | Pending detailed review |
| R03 | Transaksi: all records, list/table, filters, saved views, upcoming, receipt, editor, trash, groups | D-018–025 | Pending detailed review |
| R04 | Terencana: Anggaran, Tujuan Keuangan, Pelacak Pengeluaran, Biaya Berulang and their detail/editor flows | D-028–032 | Pending |
| R05 | Analitik: Perbandingan Tren, Arus Kas, Riwayat Kekayaan Bersih, Pivot, Pendorong Kekayaan Bersih, Kontribusi, Kalkulator Investasi, FIRE | D-026/027 | Pending |
| R06 | Akun secondary: Pinjaman, Inventaris, Investasi, Ventura (opt-in), actual detail/import flows | D-033/034; D-035 unconfirmed | Pending |
| R07 | Transaksi secondary: Optimasi and Otomatisasi, actual review/conditions/actions/preview | D-036 unconfirmed | Pending |
| R08 | Pengaturan: Pribadi (Tampilan, Bahasa, Statistik, Keamanan, conditional Plan & billing); Ruang Kerja (Mata Uang, Kategori, Tag, Penerima, Grup akun, Impor/Ekspor, AI, Dibagikan dengan saya, Rumah Tangga, conditional Admin) | D-038/039 plus foundations | Pending |
| R09 | Auth, onboarding, contextual guidance, loading/empty/error, sharing/access and remaining real routes | D-003/010–012 | Pending |

Navigation source: [nav-items.ts](https://github.com/man612/Kasana/blob/6a4bafbab3010d8ee624496f66064d20f59d6e20/packages/frontend/src/components/sidebar/nav-items.ts), [navigation-links.vue](https://github.com/man612/Kasana/blob/6a4bafbab3010d8ee624496f66064d20f59d6e20/packages/frontend/src/components/sidebar/navigation-links.vue), [analytics/index.vue](https://github.com/man612/Kasana/blob/6a4bafbab3010d8ee624496f66064d20f59d6e20/packages/frontend/src/pages/analytics/index.vue), [settings.vue](https://github.com/man612/Kasana/blob/6a4bafbab3010d8ee624496f66064d20f59d6e20/packages/frontend/src/pages/settings/settings.vue). This is a menu-family review sequence, not exhaustive route/state inventory. Source visibility does not override feature retirement, authorization, entitlement or conditional menu rules.

## 4. R01 — verified Dashboard source inventory

Source: [widget-registry.ts](https://github.com/man612/Kasana/blob/6a4bafbab3010d8ee624496f66064d20f59d6e20/packages/frontend/src/components/widgets/widget-registry.ts), [dashboard-grid.vue](https://github.com/man612/Kasana/blob/6a4bafbab3010d8ee624496f66064d20f59d6e20/packages/frontend/src/pages/dashboard/components/dashboard-grid.vue), [widget slot](https://github.com/man612/Kasana/blob/6a4bafbab3010d8ee624496f66064d20f59d6e20/packages/frontend/src/pages/dashboard/components/dashboard-widget-slot.vue), [layout composable](https://github.com/man612/Kasana/blob/6a4bafbab3010d8ee624496f66064d20f59d6e20/packages/frontend/src/pages/dashboard/composables/use-dashboard-layout.ts).
Exactly 18 registry entries, 4 default widgets in source order: balance-trend (2 columns), latest-records (1×1), subscriptions-overview (1 column), spending-categories (1 column). Mobile existing grid one column; md two; xl three; allowed span/row rules per widget. No forced reorder of saved layouts.

| Widget ID | Allowed size | Period input |
| --- | --- | --- |
| balance-trend | 1×1, 2×1, 3×1 | Yes |
| spending-pace | 1×1, 2×1 | No |
| spending-categories | 1×1, 2×1 | Yes |
| tag-analysis | 1×1, 2×1 | Yes |
| latest-records | 1×1, 1×2 | No |
| category-spending-tracker | 1×1, 1×2 | Yes |
| cash-flow | 1×1, 2×1 | Yes |
| taxes | 1×1 | No; months 3/6/12 |
| net-worth | 1×1, 2×1 | Yes |
| cash-accounts | 1×1 | No |
| assets-liabilities | 1×1 | No |
| credit-utilization | 1×1, 1×2 | No |
| planned-overview | 1×1, 2×1 | No |
| subscriptions-overview | 1×1, 2×1 | No |
| budget | 1×1, 1×2 | No |
| trackers | 1×1, 1×2 | No |
| goals | 1×1, 1×2, 2×1 | No |
| fire-progress | 1×1, 2×1 | No; ring/numbers |

Preserve sticky pay-period selector, no-account onboarding, edit toolbar, add/remove/reorder/resize/config, existing per-user cache and API persistence, draft save/cancel, minimum one widget, mobile behavior (size controls hidden below md), existing compact/empty latest-records behavior and async loading/retry. Period input means registry needsPeriod flag, not absence of internal widget period logic. Widget-specific fields and controls still require reading individual components before their previews; this table is exact registry inventory, not a full widget contract. R01.1 normal-mode composition is accepted as option B; see [detailed specification](LAJUR-DESIGN-R01-1-DASHBOARD.md). R01.2.01 balance-trend detail direction B accepted: [Immersive Balance Explorer](LAJUR-DESIGN-R01-2-01-BALANCE-TREND.md). Next R01.2.02 spending-categories; then remaining individual widgets, edit mode, catalog and system states. Avoid redoing D-015 layout choice; show how it applies to actual components.

## 5. Acceptance and remaining work

Design direction only. No Vue source change, test execution, local worktree access, deployment or merge. Read [design readiness](DESIGN-SYSTEM-READINESS.md), [motion system](KASANA-MOTION-SYSTEM.md), [pre-release policy](PRE-RELEASE-DATA-POLICY.md) and AGENTS before engineering work. Preserve approved scope removal and all retained contracts, Rp0, no unauthorized merge/deploy, one writer per conflicting scope. Exact runtime evidence, full build/typecheck/CI, actual accessibility/device behavior and visual fidelity remain separate engineering acceptance. This record may be updated with evidence; never overwrite historical decision addenda or inflate status. 
