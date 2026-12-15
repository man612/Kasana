# Native Compose reconstruction: preview gate

At 04:39 WIB on 16 December 2026, the owner rejected Profile build
`2ee1317` visually and ended incremental visual restyling. It is an
engineering reference, not the foundation or an owner-accepted UI.
The new presentation stays on `lab/lajur-android-preview`; the hosted
gate renders Compose before the team builds another trial APK.
No main/Vue/iOS source cutover, deployment, store release, or new spend.

## Principles from the approved record

- [D039 and D040](https://github.com/man612/Kasana/tree/b98904ce616659172d7a3193a0cb4bd032baaa55/docs)
  define Balanced Chromatic, one floating four-destination capsule and
  separate direct Add. The [native handoff](../native-handoff/START-HERE.md)
  confirms solid dominant surfaces, system typography, logical touch sizes,
  and selective chrome/material; the sheet starts at a **92% opaque face**,
  restrained rim and 4dp/25% Soft Focus starting point. Opacity is not a
  substitute for contrast. Exact sketches do not freeze every dimension.
- R01.1 preserves balance-first reasoning, paired spending and upcoming
  obligations, and direct Journal access. R01.2.01 retains the actual
  timeline/drill behavior. D018/019/020/023 guide journal, assets, editor,
  and pickers. No fabricated totals, new features or data model for styling.
- The recorded Worthful reference contributes identity-rich account rows,
  compact contextual actions and grouped readable statements; not its
  assets, bank branding, exact typography, or proprietary logic.
  Apple-inspired responsive feedback is a treatment, not a copied system
  material or promise of GPU-equivalent glass.
- [JetNews actual app](https://github.com/android/compose-samples/blob/main/JetNews/app/src/main/java/com/example/jetnews/ui/JetnewsApp.kt)
  changes navigation presentation at an adaptive size boundary but retains a
  single navigation state. Its
  [home state source](https://github.com/android/compose-samples/blob/main/JetNews/app/src/main/java/com/example/jetnews/ui/home/HomeViewModel.kt)
  separates a source state owner from the UI projection. Apply those ideas
  while keeping D040, not the sample's Material visual system.
  [JetLagged's actual drawer source](https://github.com/android/compose-samples/blob/main/JetLagged/app/src/main/java/com/example/jetlagged/JetLaggedDrawer.kt)
  resolves drag/velocity without coupling visuals to business state. For this
  lab the relevant gesture stays bounded to UI, respects cancellation/back
  and never commits or discards a draft on its own.
  [Now in Android scaffold source](https://github.com/android/nowinandroid/blob/main/app/src/main/kotlin/com/google/samples/apps/nowinandroid/ui/NiaApp.kt)
  and [JetNews home composition](https://github.com/android/compose-samples/blob/main/JetNews/app/src/main/java/com/example/jetnews/ui/home/HomeScreens.kt)
  are further witnesses for separate chrome/insets and a single lazy viewport
  with distinct lead and sections, not for their visual language.

## What the visual decision can establish

Show real Compose outputs on populated synthetic fixtures (same 572 records,
six accounts): Dashboard, Accounts, Journal and Analysis in both themes;
editor, account picker, narrow localized 320dp and normal 390dp. Inspect
reading order, deliberate density, unclipped money, accessibility names
and touch geometry. Keep separate assets for modal windows: Robolectric
renders the real foreground but cannot verify optical composition behind a
real Android dialog. Dark/light and localized widths are requirements,
not premium-design acceptance from an image alone.

**Interaction gate:** existing exact test behavior and targeted tests for
tab/dock reversal, reduced motion, shared input and amount retention. Use
lifecycle/layout/draw phase optimizations already verified where possible.
Animated affordances should not queue a tap, hide a label as the only cue,
or move responsibility out of the model. Previews can include test-clock
states; label them accurately instead of calling them physical playback.

**Physical gate:** unchanged and open. Compare same-device release-like
builds with matched fixture, app state and power/refresh/scale, after the
owner can assess the reconstruction. Host tests, screenshot quality, and
compilation do not establish optical GPU cost, responsiveness, frame pacing,
or visual approval. Keep the existing signers and measurement custody.
