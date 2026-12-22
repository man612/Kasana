# Native-first design evolution

> For Android UI the [Living Ledger design system](../../design-system/README.md) and [LL-00–09 decision register](../../design-system/decisions.md) supersede conflicting earlier visual defaults and experiments below. Financial, route and release gates remain binding. The 23 Dec governance-only task does **not** authorize UI implementation, APK, integration-branch push, merge or deployment; later implementation/distribution requires separate scope. Preserve this history.

Android is the exploration platform. A working native treatment can become the
cross-platform reference **after** comparison, evidence and owner approval. It
does not need to reproduce the web's renderer or constraints. Vue, its API and
financial behavior remain unchanged. This record supplements the
[design contract](DESIGN-CONTRACT.md), not the release or cutover authority.

## Reference anatomy and tokens

Source-observed on the first KMP candidate
[2496817c](https://github.com/man612/Kasana/commit/2496817cc9175f4e5398d7bf0b838b3b82dea871).
Native dp/sp describe roles and scaling, not fixed CSS pixel conversions.

| Role | Lab implementation | Compare / preserve |
| --- | --- | --- |
| Canvas and solid cards | Dark #0B0B0B / #1A1A1A; light #EDEDE9 / #FFFFFF; fields dark #2B2B2B and light #EFEFEF. | Visual hierarchy of amounts, section headings and state; separate solid surfaces from floating surfaces. |
| Foreground and typography | Primary dark #FAFAFA / light #151515, supporting #B5B5B5 / #626262. System font, normal and semibold roles, tabular amounts, label line height 1.27, visible direction signs and testable semantics. | Contrast for labels, values, disabled and active; long IDR strings, language and accessibility type without forced clipping. Native typeface need not become the web typeface. |
| Field and actions | Amount entry: 30sp, 52dp minimum, 17dp corner, 14dp padding, prefix and numeric keyboard. Standard primary: solid, 48dp minimum, 24dp radius. | Empty, valid, invalid, focused, pressed, pending and disabled; invalid must not submit, input survives nested selection, no unexpected focus or write. |
| Floating navigation | Four destinations, one active indicator, separate 60dp Add, 52dp row (64dp compact), compact under 273dp of dock space or font scale over 1.2. | Hit targets and click independence, safe area, reverse motion, selected state and per-route scroll. Do not assume mobile width scales to tablet/landscape. |
| One overlay owner | Graphite #181818 / light #FAFAFC, face 0.92, default 4dp backdrop blur plus 25% dim; 20–32dp lab radius; hairline directional rim, no colored glow. | Covered material stays solid; correct z-order, nested picker, outside tap, modal focus and return, hardware Back, IME and opaque fallback. Shader fidelity, large type and true composed contrast remain unverified. |

### Motion source baseline, not measured timings

| Intent | Source-level spec | Correctness and comparison |
| --- | --- | --- |
| Dock travel and slot positions | spring damping ratio 0.84, stiffness 310; duration and easing are emergent, not fixed keyframes. | Target changes immediately; indicator and touch targeting must stay coherent on rapid reversals. Retain one active semantic tab. |
| Dock glyph | spring 0.75 / 250. | Glyph respects selected state; motion must remain optional, not the only cue. |
| Standard press | scale 1.0 → 0.96 → 1.0, spring 0.85 / 700; handling tap never waits for scale. | Verify down, release, and cancel. Reduce-motion must retain immediate feedback without travel. |
| Sheet content resize | spring 0.93 / 500; one dialog and one IME focus owner. | Switch amount editor → picker → back without corrupting draft, leaving a stuck IME, or firing an extra dismiss. Observe layout cost while resizing. |
| Theme and exploratory transitions | Canvas uses Compose color animation defaults; no claimed duration/easing. Shared elements, gesture-driven cancellation and backdrop optics are candidates, not proven behavior. | Don't adopt if hit testing, layout, accessibility or frame pacing regress. Document actual keyframes/duration only if explicitly set. |

## Witness to promote a native interaction

1. Use exact builds and the same frozen 572-record lab where the surface is
   supported, same phone orientation/theme/font scale and actual refresh.
   Record equivalent cold and warm situations separately; compare correctness
   first. For Cupertino motion, compare on its own target rather than claim
   equivalence from the Android baseline.
2. Target representative flows: rapid tabs then genuine per-tab scroll
   restoration; tap Add and immediately type; open and cancel nested picker;
   rotate/large font; reduce motion and reduce transparency. Check purpose,
   affordance, errors, focus and keyboard as well as visual composition.
3. Host clock tests compare before/intermediate/settled states and interruption;
   the host PNG compares settled appearance only. Real device screen capture
   or approved instrumented reproduction must be linked by commit/variant,
   viewport/density/theme and input trace. Contrast, memory, thermal and
   actual presented frames require the [performance gate](PERFORMANCE-REPORT.md).
4. Compare against the proven web behavior, not a re-created web mockup. Record
   what improved, what became worse, and what stayed materially equal. Do not
   promote novelty at the expense of one-tap operations, exact values or real
   accessibility. Label chosen pattern as a candidate until owner approval.

Primary implementation references: [Compose animation specifications](https://developer.android.com/develop/ui/compose/animation/customize),
[deterministic Compose motion tests](https://developer.android.com/develop/ui/compose/animation/testing),
[shared elements](https://developer.android.com/develop/ui/compose/animation/shared-elements),
and [CSS reduced-motion preference](https://www.w3.org/TR/mediaqueries-5/#prefers-reduced-motion).

## Portability across Android and iOS, not a Vue rewrite

The primary consumers are Android and iOS; a future desktop may consult the
same contract but is not a target or a new acceptance gate today. Carry the
reviewed design state table, reference video, geometry ranges, typography roles,
contrast results and interaction traces. Share KMP/CMP components when the
result is good on both platforms. A platform-specific control is preferred
when measured UX, performance, security or accessibility is meaningfully
better. Equivalent behavior, semantic hierarchy and financial outputs matter
more than identical pixels. Keep OS-specific input, back gestures, safe areas,
accessibility services, display properties and secure platform boundaries.

Vue is the legacy functional oracle, performance comparator and temporary
fallback. It is not a design consumer that must be updated. A web translation
is optional future work only if separately requested; it is neither a
deliverable nor an acceptance gate. No token generation, cross-renderer state
infrastructure or blanket wrappers without a demonstrated need.

Label each new treatment **EXPERIMENT** until compared and measured,
**CANDIDATE RECOMMENDATION** when its benefits and residuals are recorded, and
**OWNER-ACCEPTED** only with an explicit owner decision for that treatment.
Do not silently replace accepted D039/D040 and related design requirements.
See the [consolidated execution mandate](EXECUTION-MANDATE.md).
