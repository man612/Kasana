/**
 * Optional, local-only feedback for interactive UI chrome on desktop and mobile.
 * Do not play for typing, read-out amounts, failed requests or user data.
 * No external audio requests; playback still requires a direct user gesture. Users may disable it in Appearance settings.
 */
const STORAGE_KEY = 'lajur:mobile-interaction-sound';
const MIN_SOUND_INTERVAL_MS = 100;
const MAX_RESUME_DELAY_MS = 250;

export const getMobileInteractionSoundEnabled = (): boolean => {
  try {
    return window.localStorage.getItem(STORAGE_KEY) !== 'off';
  } catch {
    return true;
  }
};

export const setMobileInteractionSoundEnabled = (enabled: boolean): void => {
  try {
    window.localStorage.setItem(STORAGE_KEY, enabled ? 'on' : 'off');
  } catch {
    // Private browsing may disable persistence; the app remains usable.
  }
  if (enabled) preparePlayer();
  else cancelPending();
};

// Lab candidate: a small PCM tone prepared before the first click, instead
// of constructing a Web Audio graph in the document capture handler.
let player: HTMLAudioElement | null = null;
let isInstalled = false;
let requestGeneration = 0;
let lastRequestedAt = -Infinity;
let pendingTimeout: number | undefined;

const toneDataUrl = () => {
  const rate = 24000;
  const count = Math.round(rate * 0.075);
  const bytes = new Uint8Array(44 + count * 2);
  const view = new DataView(bytes.buffer);
  const text = (offset: number, value: string) => {
    for (let i = 0; i < value.length; i++) bytes[offset + i] = value.charCodeAt(i);
  };
  text(0, 'RIFF'); view.setUint32(4, bytes.length - 8, true);
  text(8, 'WAVE'); text(12, 'fmt '); view.setUint32(16, 16, true);
  view.setUint16(20, 1, true); view.setUint16(22, 1, true);
  view.setUint32(24, rate, true); view.setUint32(28, rate * 2, true);
  view.setUint16(32, 2, true); view.setUint16(34, 16, true);
  text(36, 'data'); view.setUint32(40, count * 2, true);
  let phase = 0;
  for (let i = 0; i < count; i++) {
    const time = i / rate;
    const frequency = 680 * (480 / 680) ** Math.min(1, time / 0.05);
    const gain = 0.1 * 0.001 ** Math.min(1, time / 0.07);
    // Same descending triangle cue and exponential envelope as the Web Audio tone.
    const sample = 2 / Math.PI * Math.asin(Math.sin(phase)) * gain;
    view.setInt16(44 + 2 * i, Math.round(sample * 32767), true);
    phase += 2 * Math.PI * frequency / rate;
  }
  return 'data:audio/wav;base64,' + btoa(String.fromCharCode(...bytes));
};

const preparePlayer = () => {
  if (player || typeof window.Audio !== 'function' || !getMobileInteractionSoundEnabled()) return player;
  try {
    const audio = new window.Audio();
    audio.preload = 'auto';
    audio.src = toneDataUrl();
    player = audio;
  } catch {
    // Playback is optional; a failed media pipeline must not block navigation.
  }
  return player;
};

const cancelPending = () => {
  requestGeneration++;
  if (pendingTimeout !== undefined) window.clearTimeout(pendingTimeout);
  pendingTimeout = undefined;
  try { player?.pause(); } catch { /* unavailable media */ }
};

export const previewInteractionSound = () => {
  if (document.hidden || !getMobileInteractionSoundEnabled()) return;
  if (navigator.userActivation?.isActive === false) return;
  const requestedAt = performance.now();
  if (requestedAt - lastRequestedAt < MIN_SOUND_INTERVAL_MS) return;
  const audio = preparePlayer();
  if (!audio) return;
  cancelPending();
  const generation = requestGeneration;
  lastRequestedAt = requestedAt;
  try {
    if (audio.currentTime > 0) audio.currentTime = 0;
    // Keep play() within the user gesture, not an async autoplay attempt.
    const started = audio.play();
    pendingTimeout = window.setTimeout(() => {
      if (generation === requestGeneration) {
        cancelPending();
        lastRequestedAt = -Infinity;
      }
    }, MAX_RESUME_DELAY_MS);
    void started.then(() => {
      if (generation !== requestGeneration) return;
      if (pendingTimeout !== undefined) window.clearTimeout(pendingTimeout);
      pendingTimeout = undefined;
      if (document.hidden || !getMobileInteractionSoundEnabled() ||
          performance.now() - requestedAt >= MAX_RESUME_DELAY_MS) cancelPending();
    }).catch(() => {
      if (generation === requestGeneration) {
        cancelPending();
        lastRequestedAt = -Infinity;
      }
    });
  } catch {
    cancelPending();
    lastRequestedAt = -Infinity;
  }
};

export const installMobileInteractionSounds = (): void => {
  if (isInstalled) return;
  isInstalled = true;
  // The browser may disregard preload, but no sound starts here.
  preparePlayer();
  document.addEventListener('visibilitychange', () => {
    if (document.hidden) cancelPending();
  });

  document.addEventListener(
    'click',
    (event) => {
      if (!getMobileInteractionSoundEnabled()) return;
      const target = event.target;
      if (!(target instanceof Element)) return;
      const control = target.closest<HTMLElement>('button, a[href], [role="button"], [role="tab"], [role="menuitem"]');
      if (
        !control ||
        control.closest(':disabled, [disabled], [aria-disabled="true"], [inert], [data-interaction-sound-toggle]')
      )
        return;
      // Preview plays its own sound; the document click must not replay it.
      if (control.closest('[data-interaction-sound-preview]')) return;
      previewInteractionSound();
    },
    { capture: true, passive: true },
  );
};
