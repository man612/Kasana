// Offline samples from CardArtwork.kt at 29a65798c. A cover is not a verified bank tier.
export function issuerArt(name: string, category: string) {
  if (!['current-account', 'saving'].includes(category)) return;
  const n = name
    .toLowerCase()
    .trim()
    .replace(/[-_.]+/g, ' ');
  if (
    /\b(blu|syariah|bri|btn|bni|bsi|jago|cimb|bjb|danamon|permata|jenius|ovo|gopay|livin paylater|kartu kredit|credit)\b/.test(
      n,
    )
  )
    return;
  const bca = /\bbca\b|\bbank central asia\b/.test(n);
  const mandiri = /\bmandiri\b/.test(n);
  if (mandiri === bca) return;
  if (bca) {
    if (/\bplatinum\b/.test(n)) return 'paspor_platinum';
    if (/\bgold\b/.test(n)) return 'paspor_gold';
    return 'paspor_blue';
  }
  if (/\b(bisnis|business)\b/.test(n)) return 'mandiri_6';
  if (/\bvisa\b/.test(n)) return /\bgold\b/.test(n) ? 'mandiri_4' : 'mandiri_5';
  if (/\bgold\b/.test(n)) return 'mandiri_1';
  if (/\bsilver\b/.test(n)) return 'mandiri_3';
  return 'mandiri_2';
}
