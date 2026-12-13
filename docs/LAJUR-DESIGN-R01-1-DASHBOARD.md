# Lajur. — R01.1 / D-015 refinement: Adaptive Intelligence Bento

Date: 14 December 2026 WIB. Status: **OWNER_ACCEPTED_DIRECTION**.
Owner selected option 2 (B — Adaptive Intelligence Bento) in the structural dashboard redesign study. Selected preview state: B, dark theme, no expanded details. This record refines D-015; it does not replace D-001–D-040 or consume an unresolved decision ID. The rejected alternatives for this review were A (Financial Editorial, full-width analytical stack) and C (Activity-first Workspace, compressed balance then transactions). Do not put the selected layout back to a choice vote absent material evidence or an owner request.

## 1. Design intent and scope

Structural redesign, not a recolor of the old dashboard. Make the balance trend the dominant visual anchor, place two complementary insights (spending composition and recurring obligations) beside each other, then place recent activity beneath. Use progressive disclosure so the first view shows essential information without losing the ability to inspect underlying data. Preserve the existing product, Vue stack, financial semantics, navigation, actual widgets and preferences.

This is the accepted composition for the four-widget illustrative starting layout, not approval of an arbitrary new default persistence policy, a forced migration of existing layouts, or complete design of all 18 widgets. The original source default sequence is balance-trend, latest-records, subscriptions-overview, spending-categories; the selected visual reference deliberately reorders these as balance-trend, spending-categories, subscriptions-overview, latest-records. Any change to default initialization versus existing saved arrangements must be explicitly distinguished. Preserve existing user-defined order, widget selection, per-user ownership and saved sizing; do not reset saved layouts.

## 2. Exact selected mobile reference

The approved interactive SVG study used a 390 CSS-pixel-wide reference canvas, dark mode, with the following geometry (x/y/width/height in reference units). These are reproducible review measurements, not production-frozen tokens or mandatory fixed heights.

| Region | x | y | width | height |
| --- | ---: | ---: | ---: | ---: |
| Canvas | 0 | 0 | 390 | 878 |
| Balance trend hero | 16 | 110 | 358 | 210 |
| Spending composition | 16 | 332 | 173 | 208 |
| Recurring obligations | 201 | 332 | 173 | 208 |
| Recent transactions | 16 | 552 | 358 | 232 |
| Floating navigation dock | 16 | 801 | 287 | 61 |
| Active navigation capsule | 22 | 807 | 100 | 49 |
| Add action | 314 | 801.5 | 60 | 60 |

Canvas corners 25px in the study; cards 20px; outer gutters 16px; inter-card gutter 12px; hero and activity full width; paired insight cards equal width and aligned at top/bottom. Balance hero and both insights have sufficient separation from activity; no decorative borders around each row. Dock floats above safe area in actual runtime; its location in the SVG is the bottom of a static scroll-length illustration, not a sticky positioning implementation.

```text
Lajur.                                         [directory]
Dasbor              [< Desember 2026 >]        [edit]

+----------------------------------------------------+
| Tren saldo                               [settings]|
| Rp24.850.000                                       |
| +Rp1.930.000   vs periode sebelumnya                |
| [Total]             [Akun]            [Portofolio]  |
|            smooth balance trend curve              |
| Detail tren                                      > |
+----------------------------------------------------+
+-------------------------+ +------------------------+
| Pengeluaran          ↗  | | Biaya berulang       ↗ |
| Rp4,18 jt               | | Rp850.000              |
| -4,2% vs sebelumnya     | | 3 aktif / annual cost  |
|       donut chart       | | income ratio           |
|                         | | 30-day payment strip   |
| Rincian kategori      > | | next due / amount      |
|                         | | Lihat pembayaran     > |
+-------------------------+ +------------------------+
+----------------------------------------------------+
| Transaksi Terbaru                     Ringkas / ↗  |
| 14 Desember                                        |
| [entity] Makan siang       -45.000                 |
| [entity] Gaji bulanan      +5.500.000               |
| [entity] Isi bensin        -70.000                 |
| Lihat semua transaksi                            > |
+----------------------------------------------------+

         [Dasbor | Akun | Transaksi | Analitik] [+]
```

## 3. Region-by-region composition

### Header and period

- Lajur. wordmark, 25px / weight 700 study, x19 baseline y35; directory control x343 y19 with Precision Thin 2x2 tile glyph.
- Page title Dasbor 19/600 at x20 baseline y76. Period capsule x139 y52 width191 height37 radius18.5; centered period label 11/500, previous/next chevrons. Edit icon at x348 y59. Do not use these exact coordinates when localization, touch targets, or text scale requires adaptation.
- Keep existing sticky period bar, previous/next, disabled future navigation, custom date/presets, payday-based periods, reset-to-current, swipe behavior, period-loading feedback, and edit mode restrictions. This review did not redesign the date picker or approve replacing existing period behavior.

### Balance trend (balance-trend)

- Full width primary anchor. Title 14/600 at local (17,27), settings glyph at top right, amount 31/600 at (17,59), tight tracking -0.8 reference; comparison amount at (17,81) in appropriate semantic tone; secondary comparison label remains readable. Amount is a real selected metric, not automatically cash, total assets, or net worth.
- Selected components below the headline in the reference: Total, Akun, Portofolio. Three solid/neutral tabs (102x27, gap6, radius14; active foreground fill/inverse text); preserve conditional Ventura, Kendaraan, Pinjaman, user preference and horizontal scrolling/swiping instead of hiding extra options. Tabs must remain usable at narrow widths.
- Organic rounded sparkline below tabs, restrained area shading (blue 24–27% top fading to transparent), reference line width 2.7px, terminal marker, no heavy grid or decorative glow. Draw/update from actual observations with shape-preserving interpolation, no invented extrema or discontinuity bridging. Preserve true negative values and tooltip/keyboard/pointer/gesture contracts. The illustrative curve has no financial authority.
- Footer Detail tren at lower left and chevron at lower right. Preserve actual detail dialog, date table, chart window navigation, spike marker settings and significant transactions, projections/include planned, component inclusion settings and stale/retry behavior. No fake comparison or projected value when source has no valid data.
- Preview deliberately did not expose all settings or conditional fields; review these later in R01 widget detail.

### Spending composition (spending-categories)

- Left insight card, 173x208. Heading Pengeluaran (compact label for Struktur Pengeluaran), 11/600 at (15,25), open action at right. Headline Rp4,18 jt 19/600 at (15,54), comparison -4,2% at (15,73), positive tone only if genuinely favorable under the selected metric.
- Compact donut centered (86.5,133), radius37, stroke13, rounded arc ends and modest segment spacing, total label centered. Example categories: Makanan Rp1,80 jt / 43.06%, Transportasi Rp1,25 jt / 29.90%, Belanja Rp750 rb / 17.94%, Lainnya Rp380 rb / 9.10%. The exact synthetic values sum to Rp4,18 jt; display rounding is illustrative only. Preserve true user/category colors and accessible legends/readouts.
- Footer Rincian kategori at baseline194. Selected prototype exposed details below the preview via a separate selector: category name, precise currency amount, colored progress bar. This demonstrates progressive disclosure, not approval of a new route, mandatory separate modal or replacement for existing donut drill-down.
- Retain actual expense/income selection, category exclusions, include planned, nested category drill-down/back, filtered transactions deep link, analytics deep link, stale/error/loading/empty semantics. Compact composition must still provide access to every applicable control; do not remove them to fit. On larger cards expose legend/details alongside chart where space permits.

### Recurring obligations (subscriptions-overview)

- Right insight card, 173x208. Heading Biaya berulang (compact generic label; actual selected subtype/title must follow source), 11/600, open action at right. Headline Rp850.000 21/600 at (15,54); 3 aktif / Rp10,2 jt per tahun and 11,7% dari pemasukan below, with actual currency and percent-of-income semantics.
- 30-day upcoming-payment strip at y104, h13, 30 small rounded cells, neutral idle days and meaningful colored payment-day indications. Honor actual showStrip setting, real dates, amount encoding and outflow data; example strip is illustrative, not an approved new date/bucket calculation.
- Next due block: label at y138, name at y157 (12/600), due date and amount at y175; footer Lihat pembayaran at y195. Example: Internet, 18 Des, Rp250.000; Cicilan, 21 Des, Rp500.000; Langganan, 28 Des, Rp100.000. Expanded illustration listed all three with dates and values.
- Preserve existing subscriptions/bills/installments/all filters, income-only or mixed-income summary, lookback 1/3/6/12 months, percent of income, overdue/due/nothing-due status, mark-paid dialog, links to item detail/list and underlying payment semantics. Never mark paid as side effect of a visual preview. Compact display of nearest due item is not permission to remove additional rows; allow access through existing interaction or a separately reviewed expansion.

### Recent activity (latest-records)

- Full-width card after the insights, x16 y552, height232 reference. Heading 14/600 at (17,28); Ringkas and open action on right. Date grouping label at (17,51); rows start y62 with 43px pitch in reference.
- Row identity: 35x35 rounded square (radius11), semantic entity tint 6%, Soft Extruded 2.5D object glyph, title 12/600, supporting category/account 10, amount 12/600 aligned right. Income green; normal outgoing amount neutral in this preview with explicit minus; actual semantic colors follow existing transaction roles. No opacity wash over text or icon. Example: Makan siang -45.000, Gaji bulanan +5.500.000, Isi bensin -70.000.
- Footer Lihat semua transaksi / chevron. Preserve current compact summary toggle, settings, scheduled/overdue rows, mark-paid path, groups, tags, account/time options, scroll bounds, transaction navigation, pending and stale/error/empty states. Row examples are not permission to cap real record count, flatten groups, remove upcoming items or suppress settings.
- No new financial actions or product data contract.

## 4. Visual and motion contract

Inherit D-039 Balanced Chromatic and D-040 Floating Adaptive Capsule, Poppins D-002, Precision Thin D-009, D-008 entity language, D-013 Pure Solid Buttons. Reference dark canvas #0B0B0B, card #1A1A1A, raised #282828, primary #FAFAFA, secondary #DEDEDE, support #B5B5B5; blue #467FE0, green #35B779, red #E45C61, orange #E39740, purple #9069D8, yellow #D9AF35. Light counterpart follows D-039; study light raised #E5E5E1. Poppins was selected previously, but SVG did not prove font load or exact glyph metrics.

Soft Edge default opaque subtle asymmetrical rim; study used 0.8px gradient stroke, top #8B8B8B at .55 opacity fading into card at .35, bottom #565656 at .4. Light rim uses white and #CCCCCC. This is a reference optical treatment, not a demand for a hard border. Preserve Solid, Frosted, Polished and independent theme/accent/modal tone. Real backdrop-filter and material contrast must be verified. No gradients on filled buttons, no broad decorative gradients or perpetual animation.

Nav dock study has radius31, active radius25, four neutral-first Precision Thin destinations, active icon+label and separate Add. Follow D-040 real navigation and object-specific motion. Do not freeze these slightly different illustrative measurements over D-040 reference. Keep navigation safe area and sticky/floating behavior.

Motion direction inherited: continuous position/height/reflow and responsive changes, subtle overlap/stagger on meaningful entry, smooth chart reveals and value changes tied to real values; state-specific icon animation, reduced motion, no delay to action, interruption/reversal. Actual SVG review changed state without implementing CSS choreography, material blur, or runtime transitions. No independent timing acceptance inferred.

## 5. Adaptive layout and preservation constraints

- Two-column compact insights on mobile are the distinguishing new proposal approved in B direction. Existing source grid is one column on mobile; md two, xl three. Do not merely change global grid columns and break existing allowed sizes. Use actual widget capabilities, intrinsic minimum content widths and accessible controls; collapse to one column when insufficient width, large text, long localized amount or unsupported widget combination. Breakpoint threshold and desktop arrangement not frozen by this mobile selection.
- Retain all 18 registry IDs, allowed sizes and existing edit mode behavior; new compact composition is presentation, not arbitrary mutation of persisted colSpan/rowSpan. Preserve saved ordering, widget visibility, resize/config contracts, per-user cache/API save, cancellation, failure/retry and minimum-one-widget rule.
- Desktop reference direction: wider bento grid with full-size content as available and Adaptive Dual Rail; exact desktop composition not reviewed in this selected study. No blanket half-width rule for every widget. Existing size controls below md remain as source unless separately reviewed.
- Preserve no-account onboarding, loading, empty, stale, errors/retry, permissions, actual currency precision, internationalization, focus, screen reader, touch/keyboard and pending state. Avoid fixed-height clipping and unsupported deep-links. No real data, no new dependency by default.
- Use existing source and UI primitives where suitable; structural changes permitted in visual/layout layer, not financial logic. Keep owner-approved scope retirements, no backup/restore resurrection.

## 6. Verification and next review

Source anchor: [PR #163 historical inspected head 6a4bafb](https://github.com/man612/Kasana/tree/6a4bafbab3010d8ee624496f66064d20f59d6e20). Registry and actual default sequence in [widget-registry.ts](https://github.com/man612/Kasana/blob/6a4bafbab3010d8ee624496f66064d20f59d6e20/packages/frontend/src/components/widgets/widget-registry.ts). Source files: pages/dashboard/dashboard.vue; pages/dashboard/components/period-selector.vue, dashboard-grid.vue, dashboard-widget-slot.vue; pages/dashboard/composables/use-dashboard-layout.ts; components/widgets/balance-trend.vue, latest-records.vue, subscriptions-overview.vue, expenses-structure/index.vue; i18n/locales/chunks/id/pages/dashboard.json (all under packages/frontend/src). Read actual integrated successor before engineering.

Review checklist (proposed verification, not tests executed):
- Reference at 390px: hero → paired insight cards → activity, clearly visible semantic hierarchy, 16/12px reference gutters, rounded chart and neutral solid primary, no lost control.
- 320/390/412/550/768/1024/1440 CSS px, portrait/landscape, text zoom, long Indonesian labels/amounts, all themes/materials, actual font, accessible contrast and target sizes. Inspect chart and number correctness, negative and zero amounts, actual saved layouts across viewport changes, no account/empty/error/loading, pending failures and retry.
- Compare before/after using synthetic data only. Verify real user-setting persistence and cancellation, no financial mutation, navigation/accessibility and gesture isolation. Actual Vue screenshots/recording and exact candidate CI are separate engineering acceptance.
- Next R01.2: review individual dashboard widget designs using the 18 real registry entries, including responsive expanded/compact content; then edit/catalog and system states. Do not ask owner to select B again. Subsequent actual menus follow [design register](LAJUR-DESIGN-REGISTER.md).

Documentation only. No source implementation, no merge/deploy, no dispatch, no CI claim, Rp0. Owner selected layout B; new proposed verification details and guardrails above are engineering interpretation, not separate approved features or frozen numerical tokens.
