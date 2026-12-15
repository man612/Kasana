import { afterAll, beforeAll, beforeEach, describe, expect, it, vi } from 'vitest';
import { installMobileInteractionSounds, previewInteractionSound, setMobileInteractionSoundEnabled } from './mobile-interaction-sound';

const play = vi.fn(async () => {});
const pause = vi.fn();
let clock = 0;
class FakeAudio {
  static last: FakeAudio | undefined;
  preload = '';
  src = '';
  currentTime = 0;
  constructor() { FakeAudio.last = this; }
  play = play;
  pause = pause;
}
const click = () => {
  const button = document.createElement('button');
  document.body.append(button);
  button.click();
  return button;
};

describe('Local media interaction cue candidate', () => {
  beforeAll(() => {
    vi.spyOn(performance, 'now').mockImplementation(() => clock);
    vi.stubGlobal('Audio', FakeAudio);
    installMobileInteractionSounds();
  });
  beforeEach(() => {
    clock += 500;
    localStorage.clear();
    document.body.innerHTML = '';
    play.mockClear();
    pause.mockClear();
  });
  afterAll(() => {
    setMobileInteractionSoundEnabled(false);
    vi.restoreAllMocks();
    vi.unstubAllGlobals();
  });
  it('prepares a valid local PCM clip without playing on install', () => {
    expect(FakeAudio.last?.preload).toBe('auto');
    const bytes = atob(FakeAudio.last!.src.split(',')[1]!);
    expect(bytes.slice(0, 4)).toBe('RIFF');
    expect(bytes.slice(8, 12)).toBe('WAVE');
    expect(bytes.length).toBe(3644);
    expect(play).not.toHaveBeenCalled();
  });
  it('plays first enabled click in the gesture', async () => {
    click();
    expect(play).toHaveBeenCalledTimes(1);
    await Promise.resolve();
  });
  it('honors off and stops pending playback', () => {
    setMobileInteractionSoundEnabled(false);
    expect(pause).toHaveBeenCalled();
    click();
    expect(play).not.toHaveBeenCalled();
  });
  it('does not replay explicit preview', async () => {
    const button = document.createElement('button');
    button.dataset.interactionSoundPreview = '';
    button.addEventListener('click', previewInteractionSound);
    document.body.append(button);
    button.click();
    expect(play).toHaveBeenCalledTimes(1);
    await Promise.resolve();
  });
  it('rate-limits closely spaced gestures', async () => {
    click();
    clock += 50;
    click();
    expect(play).toHaveBeenCalledTimes(1);
    clock += 100;
    click();
    expect(play).toHaveBeenCalledTimes(2);
    await Promise.resolve();
  });
  it('recovers after play rejects', async () => {
    play.mockRejectedValueOnce(new Error('blocked'));
    click();
    await Promise.resolve();
    await Promise.resolve();
    clock += 500;
    click();
    expect(play).toHaveBeenCalledTimes(2);
    await Promise.resolve();
  });
  it('ignores disabled controls', () => {
    const button = document.createElement('button');
    button.disabled = true;
    document.body.append(button);
    button.click();
    expect(play).not.toHaveBeenCalled();
  });
  it('cancels delayed playback on timeout', async () => {
    // Keep the manually controlled performance.now() clock intact.
    // Faking performance would reset it behind the last gesture and
    // make the rate limiter reject the very click this test needs.
    vi.useFakeTimers({ toFake: ['setTimeout', 'clearTimeout'] });
    try {
      play.mockImplementationOnce(() => new Promise<void>(() => {}));
      click();
      expect(play).toHaveBeenCalledTimes(1);
      pause.mockClear();
      await vi.advanceTimersByTimeAsync(249);
      expect(pause).not.toHaveBeenCalled();
      await vi.advanceTimersByTimeAsync(1);
      expect(pause).toHaveBeenCalledTimes(1);
      clock += 250;
      click();
      expect(play).toHaveBeenCalledTimes(2);
      await Promise.resolve();
    } finally { vi.useRealTimers(); }
  });
});
