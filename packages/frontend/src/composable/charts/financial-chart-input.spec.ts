import assert from 'node:assert/strict';
import { describe, it } from 'vitest';

import { createFinancialChartInput } from './financial-chart-input';

const target = Object.assign(new EventTarget(), { matches: (selector: string) => selector === ':focus-visible' });
const other = new EventTarget();
type KeyEvent = Parameters<ReturnType<typeof createFinancialChartInput>['onKeydown']>[0];

const fixture = (options?: { allowSinglePoint?: boolean }) => {
  const events: (number | string | boolean)[] = [];
  const input = createFinancialChartInput((active) => events.push(active), options);
  const bind = (count: number, focused = true, prefix = '') =>
    input.bind({
      count,
      focused,
      show: (index) => events.push(prefix ? `${prefix}${index}` : index),
      hide: () => events.push('hide'),
    });
  const focus = () => input.onFocus({ target, currentTarget: target });
  const key = (keyName: string, overrides: Partial<KeyEvent> = {}) => {
    const handled: string[] = [];
    input.onKeydown({
      target,
      currentTarget: target,
      key: keyName,
      defaultPrevented: false,
      isComposing: false,
      altKey: false,
      ctrlKey: false,
      metaKey: false,
      shiftKey: false,
      preventDefault: () => handled.push('prevent'),
      stopPropagation: () => handled.push('stop'),
      ...overrides,
    });
    return handled;
  };
  return { input, bind, focus, key, events };
};

describe('financial chart inspection cursor', () => {
  it('starts at the first point, clamps endpoints and never handles Tab or activation', () => {
    const { bind, focus, key, events } = fixture();
    bind(4);
    focus();
    assert.deepEqual(events, ['hide', true, 0]);
    for (const name of ['ArrowLeft', 'ArrowRight', 'End', 'ArrowRight', 'Home']) {
      assert.deepEqual(key(name), ['prevent', 'stop']);
    }
    assert.deepEqual(events, ['hide', true, 0, 1, 3, 0]);
    for (const name of ['Tab', 'Enter', ' ', 'ArrowUp']) assert.deepEqual(key(name), []);
    assert.deepEqual(key('ArrowRight', { shiftKey: true }), []);
    assert.deepEqual(key('Home', { target: other }), []);
    assert.deepEqual(key('End', { isComposing: true }), []);
    assert.deepEqual(key('End', { defaultPrevented: true }), []);
    assert.deepEqual(events, ['hide', true, 0, 1, 3, 0]);
  });

  it('rebinds only the focused keyboard cursor, clamps a shorter series, and preserves dismissal', () => {
    const { bind, focus, key, events, input } = fixture();
    bind(6);
    focus();
    key('End');
    bind(6, true, 'redraw:');
    bind(3, true, 'shorter:');
    assert.deepEqual(events, ['hide', true, 0, 5, 'redraw:5', 'shorter:2']);
    assert.deepEqual(key('Escape'), ['prevent', 'stop']);
    assert.deepEqual(key('Escape'), []);
    bind(3, true, 'dismissed:');
    assert.deepEqual(events.slice(-3), [false, 'hide', 'hide']);
    key('ArrowLeft');
    assert.deepEqual(events.slice(-2), [true, 'dismissed:1']);
    input.onBlur();
    bind(3, false, 'outside:');
    assert.deepEqual(events.slice(-3), [false, 'hide', 'hide']);
    focus();
    assert.deepEqual(events.slice(-2), [true, 'outside:0']);
    // Redraw also checks actual focus even if a removed node never emitted blur.
    bind(3, false, 'lost:');
    assert.deepEqual(events.slice(-2), [false, 'hide']);
  });

  it('keeps pointer and keyboard ownership separate without duplicate announcements', () => {
    const { input, bind, focus, key, events } = fixture();
    bind(5);
    const pointerTarget = Object.assign(new EventTarget(), { matches: () => false });
    input.onFocus({ target: pointerTarget, currentTarget: pointerTarget });
    assert.deepEqual(events, ['hide']);
    focus();
    input.pointerLeave();
    assert.deepEqual(events, ['hide', true, 0]);
    input.pointer(2);
    input.pointer(3);
    assert.deepEqual(events, ['hide', true, 0, false]);
    key('ArrowLeft');
    input.pointerLeave();
    assert.deepEqual(events.slice(-2), [true, 2]);
    input.pointer(4);
    input.pointerLeave();
    assert.deepEqual(events.slice(-2), [false, 'hide']);
  });

  it('does not consume navigation with no drawable series, including a one-point redraw', () => {
    const { input, bind, focus, key, events } = fixture();
    focus();
    assert.deepEqual(key('End'), []);
    bind(0);
    assert.deepEqual(key('ArrowRight'), []);
    bind(1);
    assert.deepEqual(key('Home'), []);
    bind(3);
    focus();
    key('End');
    bind(1);
    assert.deepEqual(events.slice(-3), [false, 'hide', 'hide']);
    assert.deepEqual(key('Escape'), []);
    assert.deepEqual(key('ArrowLeft'), []);
    input.clear();
    assert.deepEqual(key('End'), []);
  });

  it('allows an explicitly inspectable single point without allowing an empty series', () => {
    const { input, bind, focus, key, events } = fixture({ allowSinglePoint: true });
    bind(1);
    focus();
    for (const name of ['ArrowLeft', 'ArrowRight', 'Home', 'End']) {
      assert.deepEqual(key(name), ['prevent', 'stop']);
    }
    assert.deepEqual(events, ['hide', true, 0]);
    bind(1, true, 'redraw:');
    assert.deepEqual(events.slice(-1), ['redraw:0']);
    key('Escape');
    assert.deepEqual(events.slice(-2), [false, 'hide']);
    input.pointer(0);
    input.pointerLeave();
    assert.deepEqual(events.slice(-1), ['hide']);
    key('Home');
    assert.deepEqual(events.slice(-2), [true, 'redraw:0']);
    bind(0);
    assert.deepEqual(events.slice(-3), [false, 'hide', 'hide']);
    assert.deepEqual(key('End'), []);
  });

  it('handles focus arriving before the first render but never restores a lost focus', () => {
    const { input, bind, focus, events } = fixture();
    focus();
    bind(3);
    assert.deepEqual(events, [true, 0]);
    input.onBlur();
    input.clear();
    focus();
    bind(3, false);
    assert.deepEqual(events, [true, 0, false, 'hide', 'hide', 'hide']);
  });
});
