# Lajur. — R01.2.01 / D-015: Immersive Balance Explorer

Date: 14 December 2026 WIB. **OWNER_ACCEPTED_DIRECTION**. Owner explicitly chose option B, Immersive Balance Explorer, for the balance-trend widget and its detail experience. Refines [R01.1 Adaptive Intelligence Bento](LAJUR-DESIGN-R01-1-DASHBOARD.md); A (Editorial Balance Detail, centered hero with summary before chart) is not the selected detail layout. This does not reopen the accepted dashboard composition or authorize implementation, merge or deployment.

## 1. Selected experience and hierarchy

The existing compact widget remains the first full-width hero in R01.1: title and settings, actual selected balance headline, signed comparison with previous period, component selector, short organic sparkline and Detail tren action. Do not replace it with a different widget or move it in saved layouts. On opening the existing responsive detail dialog/drawer, use a chart-first analytical composition instead of a centered decorative hero: the user is exploring historical values, not confirming an action.

Selected study, dark mode, detail view, Portofolio selected, latest point, projection off, markers on, fit-to-latest on, spike detail closed. This was the interactive review state, not a new default preference for all users.

Detail visual order:
1. Compact top header: back/close, centered Detail tren, settings on right. Preserve real dismissal, focus restoration and accessible titles. The settings shortcut from detail is a presentation proposal; actual settings persistence must remain shared.
2. Left-aligned selected metric label and period, prominent inspected value with tabular numerals; no 76px decorative hero above the analytical content. Current selected metric and inspected date must be unambiguous. Latest actual balance and its comparison remain distinct from an inspected historical point.
3. Neutral solid segmented component selector (Total / Akun / Portofolio in the study), horizontally scrollable when actual conditional Ventura / Kendaraan / Pinjaman entries appear. Do not lose conditional options or per-user preference.
4. Chart readout above a large graph: inspected date left, exact currency value right. Curved line, restrained area shading, subtle dashed grid, selected-point guide and marker. Give the chart more vertical space than in the compact card. The study used a 320 x 204 SVG viewBox with plot x16–304, vertical y32–160, baseline approximately170, date labels y189 and month label y202. Reference line 2.7px rounded cap/join, selected dot radius5 with 1.5px contrasting outline, dashed guide 3/4, terminal/compact dot 3–3.5px. These are review references, not fixed production chart bounds.
5. When relevant, projected end-of-period balance in a distinct supporting surface with plan count and date, then contextual spike investigation. Never imply that an estimated value is actual.
6. Two equal-width summary cells below chart/conditional content: Awal periode and Perubahan periode. Neutral raised surface, supporting label above numeric amount, appropriate signed semantic tone. They refer to the full selected period, not the inspected point.
7. Lihat angka per tanggal: date left, exact amount right, selected row highlight and small check; scrollable actual date table with accessible keyboard selection, not a decorative static list.
8. Metric definition and other relevant explanatory context at lower priority.

Compact widget and detail share actual metric, data, settings and point selection. No independent duplicate authoritative financial state. D-039 palette, Poppins, Soft Edge default, Precision Thin controls and solid buttons remain. Analytical content does not require the centered confirmation anatomy from D-011; confirmation/error/guidance popups retain their approved anatomy.

## 2. Interactive study details

- Dark canvas #0B0B0B, surface #1A1A1A, modal #181818, raised #282828, text #FAFAFA / #DEDEDE / #B5B5B5; blue #467FE0 line, green #35B779 favorable, red #E45C61 adverse, orange #E39740 caution. Light canvas #EDEDE9, card/modal #FFFFFF, raised #E5E5E1, text #151515 / #353535 / #626262; blue #306AC5, green #218755, red #C84049, orange #B76C20. Respect actual accent and semantic/user settings. No forced global color changes.
- Chart gradient in study used blue opacity .26 to zero; the compact plot .25 to zero. This is a functional chart fill, not decorative panel gradient. For actual data use shape-preserving interpolation through observations, no overshoot, fabricated extrema or connecting unavailable observations. Use actual axes/domain/dates/precision; distinguish zero, missing and negative. Avoid smoothing across the actual/projected boundary as if it were historical data.
- Point inspection: guide, filled selected dot and date/amount readout update together with table selection. The study used a five-position slider outside SVG for accessible demonstration only, not a requirement to replace real pointer/touch/keyboard chart inspection with a new slider. Preserve existing pan/window controls, left/right keys, full-range reset, chart tooltip positioning and touch gesture arbitration.
- Selected historical value may become the headline in B, but explicitly label its date as the inspected date; latest actual amount and period-over-period comparison must not be mistaken for the selected date's change. Use truthful comparison labels and signed currency, not unconditional green. For loans a decrease in obligation can be favorable, unlike assets. Handle absent prior periods and zero denominator without invented percentages.
- On spike investigation, show date, signed change (and valid percentage), actual component breakdown when available, underlying significant transactions with existing drill link; portfolio price-driven state retains its existing explanatory text rather than fabricating transactions. Keep loading/no significant transactions/error as actual states. The inline expanded area in the study illustrates content hierarchy; preserve existing anchored popover behavior unless a responsive presentation change is verified. Marker focus restoration, nested dismissal and chart gesture safety remain.
- Projection uses distinctly dashed line starting at last actual observation, labeled Proyeksi, plan count and through-date; the current actual balance remains actual. Fit-to-latest control is disabled when actual projection is active per existing source. Do not force metric to Total merely because demo did, or treat demo's portfolio suppression as a production rule. Eligibility and calculations come from actual source.
- Settings preview order: Penanda lonjakan; Sertakan dalam total; Sesuaikan dengan data terbaru; Sertakan transaksi terencana. Preserve existing sliding panels, marker enable/threshold percent/absolute/max markers, valid ranges, reset/accept, component inclusion switches (Kendaraan/Ventura/Pinjaman with applicable source conditions), pending/save/error lifecycle, projection interactions. Study showed a settings panel, not the full subpanels; use D-004 4px blur/25% dim where the actual interactive overlay requires it, D-010 materials, no cumulative nested scrim.
- Motion: preserve D-003/D-006/D-009 meaningful chart transition, number update, marker reveal, settings gear, detail entry/exit, slide panels, reduced motion, no artificial delay or idle looping. Actual interactive preview was stateful SVG/UI, not a timing, blur, font or device acceptance.

## 3. Reproducible synthetic reference data

Dates 1,4,7,10,14 Dec 2026; values in million IDR:
| Metric | 1 | 4 | 7 | 10 | 14 | Previous period reference |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| Total | 22 | 22.6 | 22.2 | 24.4 | 24.85 | 22.92 |
| Akun | 16 | 16.5 | 16 | 18 | 18.4 | 17.2 |
| Portofolio | 6 | 6.1 | 6.2 | 6.4 | 6.45 | 5.72 |

Synthetic selected state Portofolio, 14 Dec: Rp6.450.000; start Rp6.000.000; period change +Rp450.000; illustrative previous-period comparison +Rp730.000. Total example latest Rp24.850.000, start Rp22.000.000, period change +Rp2.850.000, previous comparison +Rp1.930.000. Projection example +Rp500.000 across two plans until 31 Dec, where eligible; 10 Dec Total spike +Rp2.200.000 (Akun +Rp2.000.000, Portofolio +Rp200.000). Example observations and chart coordinates are not real account data or financial acceptance. Previous study used an illustrative projection endpoint rather than computing exact plot y; production must plot actual projected value against same axis. Synthetic prior-period references are independent examples, not a reconciliation fixture.

## 4. Actual source contract

Inspected historical PR #163 head 6a4bafbab3010d8ee624496f66064d20f59d6e20; verify exact active successor before engineering. Source under packages/frontend/src/components/widgets: [balance-trend.vue](https://github.com/man612/Kasana/blob/6a4bafbab3010d8ee624496f66064d20f59d6e20/packages/frontend/src/components/widgets/balance-trend.vue), balance-trend-headline.vue, balance-trend-details-summary.vue, balance-trend-point-table.vue, balance-trend-tooltip-readout.vue, components/balance-trend-settings-popover.vue, components/spike-transactions-panel.vue and associated composables. Keep actual history/projection queries, settings persistence, source-defined metric semantics, date/table formatters, conditional options/fallback when underlying data disappears, pending/stale/empty/error/retry, permissions, currency precision and no new financial writes. Detail currently uses ResponsiveDialog (desktop dialog, mobile drawer), not a new standalone route. Retain the contract.

## 5. Verification and next review

Proposed engineering checks, not executed: compare compact and detail visual reference at 320/390/412/768+ CSS px, zoom/long amounts/localized labels, dark/light and four materials, touch/keyboard/focus, rapid metric/period switching, pan/point/table synchronization, conditional metric disappearance, missing/negative values, loan comparison, projection eligibility and exact plotting, marker threshold/settings persistence, spike error/empty/price-driven state, reduced motion and screen-reader names. Preserve all R01.1 acceptance boundaries. Review exact Vue screenshots/recordings and CI separately.

Next R01.2.02: spending-categories / Struktur Pengeluaran widget, compact and expanded/drill-down composition, income mode and existing exclusion/planned settings. No new decision on that widget is inferred. Documentation only; no source change, main update, merge, deploy, agent dispatch or test claim. Rp0.
