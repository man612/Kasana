# Android physical-feedback candidate · performance and design audit

Disposition: **LAB EXPERIMENT**. Owner rejected the visual experience and
fluidity of the installed synthetic Android APK, SHA
`433e29463908414b8547089268d96abd51d10aaf`. That observation is the reason for
this correction, not quantitative device telemetry. The working candidate
before it was edited was remote `e82d4b7` and identical local tree
`130f72ab664e67422ea0df576a38e5a00c652f14` at `404643a2`. Android native
first; iOS/CMP and the Vue fallback are unchanged. No new library, native
permission, business rule, backend behavior, persisted state or live data.

| Area, prior implementation | Actual change | What the change does **not** prove |
| --- | --- | --- |
| Dock: spring sample was read in composition, rebuilding the rail, children and glyph parameters every frame; floating widths were independently rounded in a row. | `Dock.kt`: one `State<Float>` drives existing 0…3 interruptible spring. Width and endpoints measured in one custom track; cumulative rounding partitions all pixels. Per-tab glyph phase and ink read in draw, while widths/indicator read in measure. Navigation semantics and model are still synchronous; detached Add/modal path unchanged. | Width morph still needs measure/layout on animation frames. No claim that it is now draw-only, never clips while moving, or presents by the next physical refresh. Cross-spring overlap and visual contrast still need device inspection. |
| Whole `Session` read above workspace and overlay; every input/picker edit invalidated the parent. | `MainActivity.kt` + `Workspace.kt`: shell and workspace projections with equality policies. Panel/draft-local writes reach overlay, but unchanged shell state and journal/query projection do not reach unrelated scopes. Compare shown state in regression; read actual Compose trace to count invocations. | The UI recomposer and layout still do real work; pure projection tests do not count runtime recompositions. |
| Modal: `animateContentSize` spring laid out the whole sheet again on size changes from content and keyboard. | `Overlay.kt`: measure **real** new content/IME height immediately. On entry/panel switch only, move visual layer from +10dp to rest with damping 0.95 and stiffness 560 (Compose spring units); no resize spring on typing or resizing. One managed platform dialog, one backdrop, content focus and draft state kept. 4dp/25% defaults, approved 92% face and subtle rim retained; solid explicitly selectable or pre-31 fallback. | Layer translation does not make backdrop blur cheap. CSS blur equivalent, glass optics, GPU cost, clipping, fast keyboard/back and new motion at actual refresh are all unverified physically. |
| Charts and journal: rebuilt graph geometry/path per draw and generated throwaway candidate lists when searching. | `Workspace.kt`: chart path/stroke/coordinates cached by drawing size and inputs; selected marker read at draw. `Ledger.kt`: immutable journal day groups built during existing worker-side ledger creation, default groups reused, search avoids per-entry field lists. Same entries/order, period, graph points, shape-preserving curve and exclusion semantics. | Filter is local and O(n); no database or speculative memoization/index of user data. Remaining allocation/scroll performance and slower hardware are open. |

## Visual correction, not approval

Compared with the previous screen, Dashboard promotes the balance (system
37sp, tabular figures), uses a compact signed change chip and single solid
hero, keeps the actual sparkline and dedicates a lower edge to its period
and explorer. A new “Ringkasan” group pairs selected-period spending and upcoming obligations without implying that both cards share the same date window.
The paired cards fit at ≥326dp available width and font scale ≤1.1, with no
intrinsic pre-measure; the stacked order is retained at narrower/large-font
settings. Recent entries get an editorial section head with direct “Semua”
journey into Journal. Accounts gains a single portfolio total above the
identity-rich accounts. No new data, simulated amount, graph extrema or
decorative glass were added to primary content. These are layout experiments
within the D039/Worthful and D040 directions, not replacements for those
decisions. Let the owner assess exact-host before/after renders and then
retest on the actual phone.

## Source and delivery validation

- [Android Compose phases](https://developer.android.com/develop/ui/compose/performance/phases),
  [performance best practices](https://developer.android.com/develop/ui/compose/performance/bestpractices)
  and [graphics modifiers](https://developer.android.com/develop/ui/compose/graphics/draw/modifiers):
  composition, measure/placement and drawing are separate costs. Deferring
  reads and drawing actual unchanged work less often is preferable to an
  unsupported claim about Kotlin or another renderer.
  Also reviewed Google's [Compose performance skill and its state, layout,
  graphics, animation, lazy-list and effects implementation references at
  be1f7881](https://github.com/android/skills/tree/be1f7881aa19e20341208930ef7527eaca102d83/jetpack-compose/jetpack-compose-performance).
  No readbacks are written into state during measurement, existing lazy
  identities are retained, no new effect blocks the UI thread, and no
  annotation asserts collection stability.
- Kotlin/K2 and Compose compiler **2.2.21**, Compose Android UI/Foundation
  **1.8.2**, Android BOM **2025.05.01**, CMP **1.8.2** remain the declared
  toolchain. Kotlin is compiler/language, Compose is rendering/layout, CMP is
  the presentation portability layer; versions are not interchangeable.
  [Strong skipping](https://developer.android.com/develop/ui/compose/performance/stability/strongskipping)
  is already on by default for modern Kotlin and does not suppress a state
  read deliberately placed in composition. Use
  [KMP compatibility](https://kotlinlang.org/docs/multiplatform/multiplatform-compatibility-guide.html)
  and [Compose compatibility](https://kotlinlang.org/docs/multiplatform/compose-compatibility-and-versioning.html)
  and run Android/iOS exact compatibility before any stack upgrade. No version
  upgrade for this correction.
- Unit regressions: dock partition/terminal alignment; shell/workspace projection
  isolation; journal golden grouped/filter equivalence (six queries, same 572);
  original transaction and shared tests. CLI JDK/Kotlin source compilation
  and direct JUnit is useful when Android SDK is absent; it is not APK/build,
  Robolectric activity evidence or device performance.
- Hosted commands: from `apps/android`, `./gradlew :app:assembleLabDebug
  :app:testLabDebugUnitTest :shared:testAndroidHostTest :app:lintLabDebug`;
  use optional profileable variant only from exact CI. Reuse the real Compose
  before/after shots and the dock interrupted-clock/zero-scale test. New
  dashboard test covers month → actual explorer → close → direct Journal flow.
  Existing amount/picker/synthetic save and theme tests continue unchanged.
  See exact job report for outcomes, counts and PNG evidence, not this plan.

## Device verification still open

Use the identical fixture, same phone theme/scale/display/locale, equivalent
build type/compilation mode where possible, latest OS/app versions, and note
battery/thermal conditions. Compare cold and warm separately; earlier debug
APK vs a profile variant is useful for experience feedback but not a controlled
claim about the patch speed. On an authorized test device collect Perfetto
FrameTimeline actual presentation/CPU/GPU and Macrobenchmark startup/frames
by scenario: first load, Dashboard → Journal → Dashboard, long journal
fling, Add, account picker with IME, Back, interrupted dock and scale=0.
Record P50/P95/P99, count, actual refresh/budget, jank denominator, and lost
action/keyboard/focus/draft cases. See [PERFORMANCE-REPORT](PERFORMANCE-REPORT.md).
No local emulator/host renderer or debug timing can substitute. No telemetry
pipe, no native permission, no production content, no App Store/Play release.
