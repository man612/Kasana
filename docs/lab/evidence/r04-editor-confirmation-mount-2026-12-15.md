# R04 editor confirmation lifecycle and mount work - 15 December 2026

Parent e89cb9e2f5af4e9b5194a65e8b78a7876744d7b1. Synthetic loopback Vite development lab, installed headless Chromium, 390x844 mobile emulation. No production or native acceptance.

## Implementation
Four closed confirmation dialogs in manage-transaction/dialog-content.vue (template apply, duplicate, disable multi-account, optional field removal) mounted eagerly on every new form. Each now mounts on first existing open-state request and remains mounted for the rest of the form session, including exit animation and future opens. Existing authority, validation, open-state handlers and destructive confirmation actions are unchanged. No delay timer, no new dependency. Delete dialog and host discard guard intentionally unchanged. New form instances reset the visited state.

## Measured before/after
Three fresh browser contexts per condition, two opens each; sound off to isolate audio initialization, sequential baseline then variant; same scoped readiness to enabled amount. Small samples, not a physical or statistically controlled benchmark.
- Vue instance traversal within record-form: 220 -> 188 (32 fewer, 14.5% reduction), 4 -> 0 initially mounted ResponsiveAlertDialog instances, no initial AlertDialog/Root/Content/Portal instances in that subtree.
- First opening readiness before 173/159/182ms; after 163/165/154ms (median 173 -> 163ms).
- Repeat before 92/89/80ms; after 82/100/84ms (median 89 -> 84ms).
- First long tasks before 113/107/109ms; after 106/108/103ms. Repeat before 66/59/53ms; after 55/70/56ms. Style first 32/28/32 -> 30/34/30ms; variable. Modal focus inside on all twelve opens, no page errors. The verified benefit is reduced initial component construction; no reliable whole-app speedup claim.

## Verification
- verify-editor-confirm-lifecycle-r04.mjs PASS: eight first/repeat open-cancel cycles via existing reactive state, one visible alert, mount count retained through exit, focus inside alert on open, editor preserved; dirty guard cancel retains 12.345, discard resets fresh session. Multi-account actual toggle with synthetic draft leg amount 5000, cancellation preserves amount, confirmation disables multi-account; optional-reference handler with synthetic value, cancellation preserves it, confirmation removes it. No financial writes (blocked by QA), zero JS errors. Template and duplicate actions were not actually applied; desktop and edit-mode full interaction coverage remain open.
- Entry focus QA PASS: isolated enabled/disabled autofocus, 3 editor opens, amount formatting, dirty confirmation. Sample tasks 140/61/51ms.
- Scoped rendering QA PASS: glass restoration and nested overlay, Dashboard exit; five style 33/34/36/33/32ms, long tasks up to 79ms.
- Strict frame diagnostic returned exit 1 (UNSUPPORTED_CADENCE, 59.88Hz). Journal first max gap 117.1ms, Accounts 50.1ms, Journal warm 67ms, entry open 133.7ms and 160ms long task, continuous Journal scroll max 16.9ms (zero estimated missed slots), entry close 17.1ms (zero estimated missed slots). This separate run was worse for editor than the earlier checkpoint; no causal improvement established across runs. Target 120Hz not reached. Need isolate dominant mount/forced style work, not simply continue removing small components.
- Raw before/after JSON in ignored .runs; production build/typecheck/lint and physical acceptance remain open. No main, PR163, live PWA, real data or infrastructure changes.
