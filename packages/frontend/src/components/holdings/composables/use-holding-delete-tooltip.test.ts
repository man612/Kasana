import { effectScope, ref } from 'vue';

import { useHoldingDeleteTooltip } from './use-holding-delete-tooltip';

const setup = () => {
  const scope = effectScope();
  const dialog = ref(false);
  const hover = ref(true);
  const state = scope.run(() =>
    useHoldingDeleteTooltip({ dialogOpen: () => dialog.value, hasHover: () => hover.value }),
  )!;
  return { scope, dialog, hover, state };
};

describe('holding delete tooltip focus ownership', () => {
  it('closes on activation and refuses the restored focus without disabling a later keyboard focus', () => {
    const { scope, dialog, state } = setup();
    try {
      state.requestOpen(true);
      expect(state.open.value).toBe(true);
      state.beginConfirmation({ focused: true });
      expect(state.open.value).toBe(false);
      dialog.value = true;
      state.onBlur();
      state.requestOpen(true);
      expect(state.open.value).toBe(false);
      dialog.value = false;
      state.onFocus();
      state.requestOpen(true);
      expect(state.open.value).toBe(false);
      state.onBlur();
      state.onFocus();
      state.requestOpen(true);
      expect(state.open.value).toBe(true);
    } finally {
      scope.stop();
    }
  });

  it('rearms on new pointer movement but not while a confirmation is open', () => {
    const { scope, dialog, state } = setup();
    try {
      state.beginConfirmation({ focused: true });
      dialog.value = true;
      state.onPointerMove();
      state.requestOpen(true);
      expect(state.open.value).toBe(false);
      dialog.value = false;
      state.onFocus();
      state.requestOpen(true);
      expect(state.open.value).toBe(false);
      state.onPointerMove();
      state.requestOpen(true);
      expect(state.open.value).toBe(true);
    } finally {
      scope.stop();
    }
  });

  it('does not suppress a new focus when the click did not own focus, and keeps touch help closed', () => {
    const { scope, dialog, hover, state } = setup();
    try {
      state.beginConfirmation({ focused: false });
      dialog.value = true;
      state.requestOpen(true);
      expect(state.open.value).toBe(false);
      dialog.value = false;
      state.onFocus();
      state.requestOpen(true);
      expect(state.open.value).toBe(true);
      hover.value = false;
      expect(state.open.value).toBe(false);
      state.requestOpen(true);
      expect(state.open.value).toBe(false);
    } finally {
      scope.stop();
    }
  });
});
