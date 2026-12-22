# Android lab

Start at the [active design system](../../docs/design-system/README.md). Read the relevant [behavior row](../../docs/design-system/components.md) and its actual Kotlin caller. See [scope and evidence](../../docs/lab/native/EXECUTION-MANDATE.md) for product work. Preserve root invariants.

- Trace the session through the shell, feature state, modifiers and draw path. A default argument alone cannot establish runtime behavior. Identify local, connected, hidden, lightweight and unsupported cases.
- Reuse the registered component. Use slot content or an explicit shared variant before adding any new primitive. Keep screen logic out of design primitives. An unregistered role needs its own row, usage and regression example in the same change.
- Keep both palettes, account colors, SVG/PNG provenance, locale and amounts intact. Do not sample money, apply a lens to text actions, use a content layer as its own backdrop or bypass gesture cancellation. Honor reduced motion without delaying domain writes.
- Check the ordinary populated state as well as empty, loading, validation, error, pending, disabled, private and narrow/large-type states where applicable. Never store customer data, credentials or screenshots in examples.
- Run `python3 -B scripts/design-system/check.py` from the repo root and inspect the diff. A failed guard calls for fixing the source. Do not regenerate references or broaden exceptions just to pass.
- Check branch triggers before publishing. The integration branch generates an installer on push. This design-only task excludes installers, merges, releases and deployments. Preserve the existing release gates.
- Report code, host results, rendered behavior, owner approval and physical measurements separately. Never infer 120 FPS, blur fidelity or route acceptance from check counts.
