import type { NetWorthAssetKind } from '@bt/shared/types';

// One color per asset kind for the stacked bars, legend and tooltip dots. Fixed
// mid-tone hues (Tailwind ~500 weight) that stay legible on both themes; cash keeps
// a green so it still reads as the classic "assets" color. Liabilities stay red and
// the net-worth line stays the theme foreground, so they never collide with these.
export const NET_WORTH_ASSET_KIND_COLORS: Record<NetWorthAssetKind, string> = {
  cash: 'rgb(16, 185, 129)', // emerald
  investments: 'rgb(59, 130, 246)', // blue
  vehicles: 'rgb(245, 158, 11)', // amber
  ventures: 'rgb(168, 85, 247)', // purple
};
