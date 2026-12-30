export const coats = { orange: 'Oren', mocha: 'Moka', silver: 'Perak' };
export const eyes = { cocoa: 'Cokelat', jade: 'Giok', sky: 'Langit', honey: 'Madu' };
export const styles = {
  coat: coats,
  texture: { plush: 'Beludru', knit: 'Rajut', fleck: 'Bintik' },
  left: eyes,
  right: eyes,
  whiskers: { plain: 'Polos', cream: 'Krem', dark: 'Gelap' },
  tail: { match: 'Ikuti bulu', ...coats },
  length: { short: 'Pendek', normal: 'Sedang', long: 'Panjang' },
  pin: { none: 'Lepas', bow: 'Pita ceri', blossom: 'Melati', star: 'Bintang' },
  side: { left: 'Kiri', right: 'Kanan' },
};
export type Part = keyof typeof styles;
export type Look = { [K in Part]: keyof (typeof styles)[K] } & { lively: boolean; hidden: boolean };

export const original: Look = {
  coat: 'orange',
  texture: 'plush',
  left: 'cocoa',
  right: 'cocoa',
  whiskers: 'plain',
  tail: 'match',
  length: 'normal',
  pin: 'none',
  side: 'left',
  lively: true,
  hidden: false,
};

export function readLook(raw: string | null): Look {
  const result = { ...original };
  if (!raw) return result;
  if (!raw.startsWith('{')) {
    // Older Expo installs saved only "coat/motion".
    const [coat, mode] = raw.split('/');
    if (Object.hasOwn(coats, coat)) result.coat = coat as Look['coat'];
    result.hidden = coat === 'off';
    result.lively = mode !== 'calm';
    return result;
  }
  try {
    const saved = JSON.parse(raw);
    for (const key of Object.keys(styles) as Part[]) {
      const value = saved[key];
      if (typeof value === 'string' && Object.hasOwn(styles[key], value)) Object.assign(result, { [key]: value });
    }
    if (typeof saved.lively === 'boolean') result.lively = saved.lively;
    if (typeof saved.hidden === 'boolean') result.hidden = saved.hidden;
  } catch {
    return { ...original };
  }
  return result;
}

// Keep space for the longest tail on both sides, even on the smallest phone.
export function roamingSpace(width: number, size: number) {
  return Math.max(0, width - Math.max(48, size * 1.25) - size * 0.5);
}

export function nextStop(current: number, seed: number) {
  return current > 0.5 ? 0.05 + seed * 0.32 : 0.63 + seed * 0.32;
}
