# Lajur. — Owner design addendum D-039

Date: 14 December 2026 (WIB). Status: **OWNER_ACCEPTED — design direction only**. This additive decision record is not implementation, merge, deployment, or release authorization. D-038 remains B — Adaptive Data Bento for Import & Export Workspace. The latest owner approval in the Balanced Chromatic preview was “nah sip aku suka, itu yaapppp”; the owner explicitly requested recording the details in the repository.

## Approved direction

- Balanced Chromatic: rich, recognizable, moderately saturated financial/entity colors, neither washed-out pastel nor neon/vivid. Neutral-first shell and high-contrast typography; do not lower foreground opacity to create glass. Preserve semantic and user-selected colors, custom icons and existing accent/theme preferences.
- Material-aware cards/widgets/panels as well as existing popup surfaces. This supersedes the earlier ordinary-card solid-only restriction for eligible cards. Four selectable presets: Solid, Soft Edge (default), Frosted Glass, Polished Glass. Soft Edge is an opaque face with restrained asymmetric rim light; Frosted is controlled translucent blur; Polished adds more defined optical edges. No blanket glass on dense rows/tables, controls, or text. Pure Solid Buttons (D-013) remain unchanged. Theme, accent, overlay color and material remain independent. Keep one shared material system, opaque fallback, contrast, reduced transparency/motion and performance. No heavy per-row blur or perpetual glow.
- Strong text contrast independent of icon saturation. Keep Poppins (D-002), white primary action in dark / dark primary action in light, numeric precision and readable hierarchy.
- Organic curved charts: continuous rounded lines, restrained area fill where meaningful, rounded bars where appropriate, smooth state-driven reveal. Use shape-preserving interpolation through actual observations (no false extrema or invented financial data); preserve raw values, tooltip/axis semantics, gaps, negative values and accessibility.
- Modal hero icon container: rounded square, strict 1:1 aspect ratio, centered; maintain D-011 anatomy and role-specific Precision Thin animated functional glyphs (D-009). Preserve D-008 Soft Extruded 2.5D for colored entity/category icons; container tint 6%, not glyph opacity. Contextual hero color retains semantic meaning. No global forced recoloring of user assets.
- Soft Focus (D-004/D-010): 4 CSS px background blur, 25% black dim behind interactive overlays, foreground sharp; do not stack excessive blur or change modality. Neutral Graphite #181818 remains default dark modal color (D-001), alternatives via Appearance. D-012 Animated UI Demo Guidance remains.

## Latest accepted preview references (not frozen production tokens)

| Role | Dark sample | Light sample |
| --- | --- | --- |
| Canvas | #0B0B0B | #EDEDE9 |
| Card | #1A1A1A | #FFFFFF |
| Primary text | #FAFAFA | #151515 |
| Secondary text | #DEDEDE | #353535 |
| Supporting text | #B5B5B5 | #626262 |
| Blue | #467FE0 | #306AC5 |
| Green | #35B779 | #218755 |
| Red | #E45C61 | #C84049 |
| Orange | #E39740 | #B76C20 |
| Purple | #9069D8 | #7951BB |
| Yellow | #D9AF35 | #997116 |

The selected interactive study used card radius 18px, popup radius 24px, hero 76 x 76px / radius 23px / glyph 38px; tint 6%; curve stroke approximately 2.7px with rounded cap; Soft Edge inset light, Frosted card study 88% opacity / 12px blur, Polished card study 84% / 12px blur / saturation 1.14. These are reference values for visual reproduction, not validated production tokens; historical overlay patch used 95%/92% surface opacity for Frosted/Polished, 12px desktop and 8px mobile blur, not automatically overridden by card study. Distinguish modal and card roles. Validate contrast of semantic text on actual composed backgrounds, long amounts, typography weights, focus and device frame pacing. No blanket recoloring or new dependencies.

## Navigation continuity — separate exploration pending

D-005 Adaptive Capsule: Dashboard, Accounts, Transactions, Analytics; active expands with icon and label; separate circular Add control. D-006 coordinated, slower, slightly elastic, object-specific animated icons, immediate input/navigation response, interruption/reversal and reduced motion. Historical concept at 390 CSS px: 284 x 68 capsule, 64px add, nominal 16px outer margin, 22–24px icons, >=48px effective touch target; illustrative timings capsule 380–450ms, icon 450–550ms, label 220–300ms, page 300–400ms. Preserve actual route/action contracts, secondary routes, desktop adaptive dual rail direction. New navigation refinement is not yet owner-approved; no new decision inferred.

## Engineering boundary

Read AGENTS.md and [design readiness](DESIGN-SYSTEM-READINESS.md), [motion system](KASANA-MOTION-SYSTEM.md), [pre-release data policy](PRE-RELEASE-DATA-POLICY.md). Preserve retained product functions, security, financial math, data contracts, import/export, accessibility and existing CI. Do not revive owner-removed backup/restore or legacy recovery. Reconcile exact active integrated candidate with Artemis; avoid writer overlap. This documentation-only branch is based on main 86d901d39f03668ab4f02100f0aa4dfbcd6d1d56; it does not establish runtime implementation, source parity, CI or engineering acceptance. Verify 320/390/768/1280 CSS px, themes, materials, actual interaction and financial semantics before accepting implementation. No merge/deploy/release or paid capacity.
