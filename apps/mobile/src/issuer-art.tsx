import { Image, StyleSheet, View } from 'react-native';

import { issuerArt } from './issuer';
import type { Account } from './ledger';
const covers = {
  paspor_blue: require('../assets/cards/paspor_blue.webp'),
  paspor_gold: require('../assets/cards/paspor_gold.webp'),
  paspor_platinum: require('../assets/cards/paspor_platinum.webp'),
  mandiri_1: require('../assets/cards/mandiri_1.webp'),
  mandiri_2: require('../assets/cards/mandiri_2.webp'),
  mandiri_3: require('../assets/cards/mandiri_3.webp'),
  mandiri_4: require('../assets/cards/mandiri_4.webp'),
  mandiri_5: require('../assets/cards/mandiri_5.webp'),
  mandiri_6: require('../assets/cards/mandiri_6.webp'),
};
// Never display the sample PAN/name printed on the bottom half of the BCA source image.
export function Cover({ account }: { account: Account }) {
  const key = issuerArt(account.name, account.accountCategory);
  if (!key) return null;
  const sample = key.startsWith('paspor');
  return (
    <View
      testID={'art-' + key}
      pointerEvents="none"
      accessible={false}
      style={{ ...StyleSheet.absoluteFill, overflow: 'hidden', height: sample ? '51%' : '100%' }}
    >
      <Image
        accessible={false}
        source={covers[key]}
        fadeDuration={0}
        resizeMode="stretch"
        style={{ width: '100%', height: sample ? '196.0784%' : '100%' }}
      />
    </View>
  );
}
