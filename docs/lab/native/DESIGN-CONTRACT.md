# Native design contract · lab only

> For Android UI the [Living Ledger design system](../../design-system/README.md) and [LL-00–09 decision register](../../design-system/decisions.md) supersede conflicting earlier visual defaults and experiments below. Financial, route and release gates remain binding. The 23 Dec governance-only task does **not** authorize UI implementation, APK, integration-branch push, merge or deployment; later implementation/distribution requires separate scope. Preserve this history.

Use the [native handoff](../native-handoff/START-HERE.md) and [D039 / D040 reference history](https://github.com/man612/Kasana/tree/b98904ce616659172d7a3193a0cb4bd032baaa55/docs) together. The native decisions supersede conflicting **web** defaults. This is a source map, not a verdict on visual fidelity.

## Active U0 design evolution — 22 December 2026

[OWNER-ANDROID-DELIVERY-20261222](DELIVERY-ROADMAP-20261222.md#2-u0--complete-product-wide-ui--living-motion-package-next-execution) defines the next implementation package, typography/spacing, nine compositions, whole-product motion language, adaptive states and same-source APK proof. New dark token and timing ranges are tunable proposals in the D039 graphite direction, not a preapproved final visual result. Preserve the D039/D040 financial semantics, distinct identity, system font, navigation, direct Add, accessibility and glass safety constraints. U0 supersedes older appearance defaults only as specified; exact device/owner visual and performance review remains open.

### Owner visual refinement — 22 December 2026

Owner requested stronger neutral dark contrast, richer colors and stronger visual typography following the reference. Android native tokens: true black canvas, neutral charcoal cards, darker sheet face, bright readable ink and more saturated accents. Preserve the user's custom account/category colors; only presentation contrast may adjust. Use the platform sans-serif family (normally Roboto on Android), bold display roles, tabular monetary figures, and a measured font-size budget for long amounts. Headings target 24–30sp, balance roles 36–40sp and the focused short amount up to 44sp. Body and secondary label sizing still respect Android font scaling. Exact third-party font identification from screenshots is unverified; do not import proprietary fonts, alter financial formatting, flatten the hierarchy, or copy another app's interface. Require actual visual and physical-device review.

## Decisions and implementation

| Decision | Implementation in the synthetic candidate | Verification still required |
| --- | --- | --- |
| D039, platform type | System font, tabular figures, graphite hierarchy. Canvas/card: dark #000000/#1B1B19, light #F2F2F7/#FFFFFF (22 Dec palette revision). Solid controls, grouped journal dates, semantic green/red plus explicit signs. No borrowed artwork, SF font binaries, remote fonts or gradients. | Typography and contrast on both OSes; long values, large text, text scaling, truncation and RTL. |
| D040, direct navigation | Android MainActivity: one selected indicator, four persistent destinations and independent Add; compact mode at narrow widths / large type. Labels also in semantics. Each destination retains its own list state. Back dismisses a panel, protects a changed draft, or returns to the dashboard. | Navigation with IME, TalkBack, large type, landscape, touch targets and rapid reversals. iOS shell is **not** ported. |
| Dashboard and analysis | Workspace: closing amount and monthly movement, chart from actual daily points, category and bill drill-downs, latest entries. Short-month end clipped to observation date, not padded with predicted data. Internal transfers excluded from cash flow. A separate trend explorer exposes date/value selection. | Side-by-side runtime comparison including missing-data cases and non-lab report types. No 18-widget or full analytical parity claim. |
| D007–009 identity | Category-specific Compose drawings use a same-hue shifted backing and 6% tinted container. Separate monograms retain account identity. Navigation uses stroked, rounded functional glyphs. | Resolve unidentified IDs and optical consistency at multiple scales. Not the full asset catalog, logo picker or custom image implementation. |
| D010/11 overlays | Overlay uses one dialog with one 25% dim layer, 4dp background blur by default when supported, sharp content, soft rim and face alpha **0.92** (#181818 / #FAFAFC). Panels replace each other without nested blurs. Opaque on API <31 or explicit solid fallback. | The 8% transmission is not a second opacity or a measured optical result. A separate 12dp glass blur, Haze, Backdrop and native iOS material have **not** been qualified. Check focus/return, IME, backdrop isolation, reduced transparency, motion, GPU and contrast on physical devices. |
| Motion & semantics | Android press/release, active travel, directional state changes, sheet content size and selected chart point follow actual state. Clicks do not wait for completion. Main actions ≥48dp high. Shared amount editor ≥52dp, numeric keyboard, content label and disabled invalid submission. | Measure dropped frames, interruptibility and reduced-motion settings; VoiceOver, TalkBack, switch/keyboard and human screen-reader checks open. |
| Design Lab | Android menu → Design Lab. In-memory only. Opacity 86–100%, radius 20–32dp, backdrop blur 0–6dp and solid fallback. Strict, canonical schema version 1, bounded paste, no script/URL evaluation. | No remote config, persisted preference or production route. Optical bake-off needs one changed variable at a time on the same device/data. |

## Review paths

1. **Android:** dashboard → month and chart → back → Accounts → account → matching journal. Search, open details, back, inspect cash flow. Use the separate Add to enter an amount, change source via search, try both transfer accounts, cancel a dirty draft, then save a new synthetic expense. A save affects only the current in-memory session. Retry after an unreadable fixture must not reveal a stale session.
2. **Portable trial:** Android menu → Balance trial / Simulasi saldo; iOS simulator opens the same composable. Confirm **Rp1.250.000**, enter **12500** without changing the balance, then record once and confirm **Rp1.237.500**. Button becomes disabled again. This is a separate exercise, not a mutation of the Android ledger. Trial resets when its composition is removed.
3. **Evidence:** LabRenderTest targets the real activity and separate dialog window. View.draw software captures of the latter show **that window only**, not an OS-composited backdrop or GPU shader. XCUITest attachments target the running simulator app. Compare the same trial values, selected state, invalid-state feedback and source revision before comparing pixels. Android captures and XCTest source are not evidence that either actually ran; use the exact job and attachment manifests.

The portable trial reuses the amount component in the Android transaction editor. It is not the Android dashboard on iOS. Keep the working web experience until parity, engineering review and owner cutover approval.

## Native motion lab: interruptible tab indicator

**Status: EXPERIMENT**, Android only. Not promoted to design-system default
or owner-accepted. No iOS geometry, desktop target, web rewrite or cutover here.

- Source: Android `Dock.kt`. The foreground rail is one rounded fill and four
  logically ordered tab targets in a selectable group, plus a detached 60dp Add.
  Outer rail max 490dp including padding; edges 10dp horizontal/8dp vertical,
  gap to Add 8dp, internal rail inset 4dp. Inner content below 273dp uses the
  compact 64dp rail; otherwise 52dp. A font scale >1.2 uses compact rail with
  accessible names instead of variable-width labels. The selected tab is the
  actual destination immediately. Color remains neutral; glyphs use 1.15 strokes
  on 24 units. Existing D039 surfaces and overlay behavior are unchanged.
- One clamped visual coordinate runs from 0 (Dashboard) to 3 (Analysis). For
  width W the baseline cell C is min(48dp, W/4), extra track width is W−4C,
  and cell i receives extra × max(0, 1−|i−position|). This keeps all targets
  contiguous and at least 48dp when W≥192dp. The indicator is C+extra wide at
  x=C×position, never two pills. Labels render only near the target at phase
  ≥0.92 and width ≥76dp; the accessible label never disappears. The glyph
  phase follows the same coordinate. The edge crossing of glyph ink in flight
  still needs visual/contrast review.
- Compose spring: damping ratio **0.90** (unitless; near critical), stiffness
  **360** in the engine's spring parameter units, settle visibility threshold
  **0.01 tab units**. No fixed milliseconds or CSS easing curve. Layout widths
  and indicator are derived from the same position; tapping while in flight
  updates the destination immediately and spring retargets from its current
  state. Tap uses native selectable behavior (no swipe custom gesture), traversal
  follows tab order, and Add opens the real editor directly. Existing Back,
  pane focus, scroll restoration, empty/load retry and financial state ownership
  are not replaced. Evaluate native keyboard/assistive focus independently.
- Android system animator duration scale zero snaps directly to target and does
  not instantiate this spring. The content observer is unregistered when the
  dock leaves composition. Nonzero scale keeps the spring with Compose duration
  scaling. This is a dock-specific policy, not cross-app reduced-motion proof.
- `DockGeometryTest` covers clamping and non-overlap over a width×phase matrix.
  `LabRenderTest` dispatches actual touch targets on the paused Compose clock,
  tests immediate destination, reversal, target bounds, detached Add, and
  verifies snapping with Android setting 0. It saves indexed host screenshots
  `dock-travel-48ms.png`, `dock-retarget-32ms.png`, and
  `dock-reduced-motion.png`. Times are advances on the Compose test clock,
  not stopwatch latency. Extract them from the exact Android run only. Static
  captures are neither an animation recording nor physical performance evidence.
