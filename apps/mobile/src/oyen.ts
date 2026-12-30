export const coats = { orange: 'Oren', mocha: 'Moka', silver: 'Perak' };
export const eyes = { cocoa: 'Cokelat', jade: 'Giok', sky: 'Langit', honey: 'Madu' };
const ears = { natural: 'Asli', rose: 'Mawar', lilac: 'Ungu', mint: 'Mint' };
const pins = { none: 'Lepas', bow: 'Pita ceri', blossom: 'Melati', star: 'Bintang' };
export const styles = {
  coat: coats,
  texture: { plush: 'Beludru', knit: 'Rajut', fleck: 'Bintik' },
  left: eyes,
  right: eyes,
  whiskers: { plain: 'Polos', cream: 'Krem', dark: 'Gelap' },
  tail: { match: 'Ikuti bulu', ...coats },
  length: { short: 'Pendek', normal: 'Sedang', long: 'Panjang' },
  earLeft: ears,
  earRight: ears,
  nose: { cocoa: 'Cokelat', rose: 'Mawar', plum: 'Plum' },
  cheeks: { plain: 'Polos', freckles: 'Bintik', glint: 'Kilau', heart: 'Hati' },
  mouth: { smile: 'Senyum', tongue: 'Melet', surprised: 'Takjub' },
  pin: pins,
  tie: pins,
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
  earLeft: 'natural',
  earRight: 'natural',
  nose: 'cocoa',
  cheeks: 'plain',
  mouth: 'smile',
  pin: 'none',
  tie: 'none',
  side: 'left',
  lively: true,
  hidden: false,
};

// Presets change only the drawing. Visibility and movement are personal preferences.
export const collection = [
  {
    name: 'Melati',
    parts: {
      coat: 'silver',
      left: 'jade',
      right: 'sky',
      earLeft: 'mint',
      earRight: 'lilac',
      nose: 'rose',
      cheeks: 'glint',
      pin: 'blossom',
      tail: 'mocha',
      length: 'long',
    },
  },
  {
    name: 'Kopi susu',
    parts: {
      coat: 'mocha',
      texture: 'knit',
      left: 'honey',
      right: 'honey',
      whiskers: 'cream',
      cheeks: 'freckles',
      tie: 'bow',
      tail: 'orange',
      mouth: 'tongue',
    },
  },
  {
    name: 'Kembang api',
    parts: {
      texture: 'fleck',
      earLeft: 'rose',
      earRight: 'rose',
      pin: 'star',
      side: 'right',
      tie: 'blossom',
      cheeks: 'heart',
      nose: 'plum',
      mouth: 'surprised',
      length: 'long',
    },
  },
] as const satisfies readonly { name: string; parts: Partial<Omit<Look, 'lively' | 'hidden'>> }[];

export function dress(look: Look, parts: Partial<Look>): Look {
  return { ...original, ...parts, lively: look.lively, hidden: look.hidden };
}

export const albumLimit = 3;
export type Outfit = Pick<Look, Part>;
const parts = Object.keys(styles) as Part[];
export function sameOutfit(a: Outfit, b: Outfit) {
  return parts.every((key) => a[key] === b[key]);
}

// The album contains only appearance. Never restore old privacy or movement preferences.
export function toggleFavorite(album: Outfit[], look: Look): Outfit[] {
  const index = album.findIndex((item) => sameOutfit(item, look));
  if (index >= 0) return album.filter((_, i) => i !== index);
  if (album.length >= albumLimit) return album;
  const { hidden: _hidden, lively: _lively, ...outfit } = look;
  return [...album, outfit];
}

export function readWardrobe(raw: string | null) {
  const look = { ...original };
  const favorites: Outfit[] = [];
  const wardrobe = { look, favorites };
  if (!raw) return wardrobe;
  if (!raw.startsWith('{')) {
    // Older Expo installs saved only "coat/motion".
    const [coat, mode] = raw.split('/');
    if (Object.hasOwn(coats, coat)) look.coat = coat as Look['coat'];
    look.hidden = coat === 'off';
    look.lively = mode !== 'calm';
    return wardrobe;
  }
  try {
    const saved = JSON.parse(raw);
    for (const key of parts) {
      const value = saved[key];
      if (typeof value === 'string' && Object.hasOwn(styles[key], value)) Object.assign(look, { [key]: value });
    }
    if (typeof saved.lively === 'boolean') look.lively = saved.lively;
    if (typeof saved.hidden === 'boolean') look.hidden = saved.hidden;
    if (Array.isArray(saved.favorites)) {
      for (const item of saved.favorites) {
        if (!item || typeof item !== 'object') continue;
        const outfit = {} as Outfit;
        for (const key of parts) {
          const value = item[key];
          if (typeof value === 'string' && Object.hasOwn(styles[key], value)) Object.assign(outfit, { [key]: value });
        }
        if (Object.keys(outfit).length === parts.length && !favorites.some((other) => sameOutfit(other, outfit))) {
          favorites.push(outfit);
          if (favorites.length === albumLimit) break;
        }
      }
    }
  } catch {
    // A malformed record leaves the original look available.
  }
  return wardrobe;
}

export function readLook(raw: string | null) {
  return readWardrobe(raw).look;
}

// Keep space for the longest tail on both sides, even on the smallest phone.
export function roamingSpace(width: number, size: number) {
  return Math.max(0, width - Math.max(48, size * 1.25) - size * 0.5);
}

export function nextStop(current: number, seed: number) {
  return current > 0.5 ? 0.05 + seed * 0.32 : 0.63 + seed * 0.32;
}

export type Attention = 'field' | 'private' | 'none';
export function expression({
  privateMode,
  pending,
  attention,
  review,
  empty,
  resting,
}: {
  privateMode: boolean;
  pending: boolean;
  attention: Attention;
  review: boolean;
  empty: boolean;
  resting: boolean;
}) {
  if (privateMode || attention === 'private') return 'asleep';
  if (pending) return 'waiting';
  if (attention === 'field') return 'focused';
  if (review) return 'checking';
  if (resting) return 'asleep';
  return empty ? 'curious' : 'idle';
}
