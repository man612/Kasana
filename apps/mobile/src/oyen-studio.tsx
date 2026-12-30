import { Eye, EyeOff, RotateCcw } from 'lucide-react-native';
import { useContext, useState } from 'react';
import { View } from 'react-native';

import { Companion, Oyen } from './mascot';
import { original, styles, type Part } from './oyen';
import { Button, Choices, Notice, Senja, T, Tap, colors, s, space } from './ui';

const sections = {
  fur: 'Bulu',
  eyes: 'Mata',
  tail: 'Ekor',
  pins: 'Aksesori',
  motion: 'Gerak',
};
const swatches: Record<string, string> = {
  orange: '#FF9838',
  silver: '#C0C6CA',
  mocha: '#AE724D',
  cocoa: '#713A26',
  jade: '#61E4A3',
  sky: '#75DDFB',
  honey: '#FFC64C',
};

export function OyenStudio() {
  const { look, update, ready, failed } = useContext(Companion);
  const [section, select] = useState<keyof typeof sections>('fur');
  function options(part: Part, label: string) {
    return (
      <View style={s.compact}>
        <T face="caption" tone={colors.muted}>
          {label}
        </T>
        <View
          accessibilityRole="radiogroup"
          accessibilityLabel={label}
          style={{ flexDirection: 'row', flexWrap: 'wrap', gap: space.sm }}
        >
          {Object.entries(styles[part]).map(([key, name]) => {
            const selected = look[part] === key;
            return (
              <Tap
                key={key}
                feedback
                accessibilityRole="radio"
                accessibilityLabel={label + ', ' + name}
                aria-checked={selected}
                onPress={() => update({ [part]: key })}
                style={[
                  s.touch,
                  {
                    borderRadius: 28,
                    paddingHorizontal: space.md,
                    borderWidth: 1,
                    borderColor: selected ? colors.accent : colors.border,
                    backgroundColor: selected ? colors.goldWash : 'transparent',
                  },
                ]}
              >
                {!!swatches[key] && (
                  <View style={{ width: 16, height: 16, borderRadius: 8, backgroundColor: swatches[key] }} />
                )}
                <T face="caption" tone={selected ? colors.accent : colors.text}>
                  {name}
                </T>
              </Tap>
            );
          })}
        </View>
      </View>
    );
  }
  return (
    <View style={s.stack}>
      <View style={s.spread}>
        <T face="section" style={s.grow}>
          Gaya Oyen
        </T>
        <Button
          iconOnly
          variant="link"
          title="Kembalikan gaya awal"
          icon={RotateCcw}
          disabled={!ready}
          onPress={() => update({ ...original, lively: look.lively, hidden: look.hidden })}
        />
        <Button
          iconOnly
          variant="soft"
          title={look.hidden ? 'Tampilkan Oyen' : 'Sembunyikan Oyen'}
          icon={look.hidden ? EyeOff : Eye}
          disabled={!ready}
          onPress={() => update({ hidden: !look.hidden })}
        />
      </View>
      <Senja>
        <View style={[s.grow, { alignItems: 'center', justifyContent: 'center' }]}>
          <Oyen panel size={116} />
          {look.hidden && <Button title="Tampilkan Oyen" onPress={() => update({ hidden: false })} />}
        </View>
      </Senja>
      {failed && <Notice message="Gaya Oyen belum tersimpan. Coba pilih lagi." />}
      {!look.hidden && ready && (
        <>
          <View style={{ flexDirection: 'row', flexWrap: 'wrap' }}>
            {Object.entries(sections).map(([key, name]) => (
              <Tap
                key={key}
                accessibilityRole="tab"
                aria-selected={section === key}
                feedback
                onPress={() => select(key as keyof typeof sections)}
                style={[
                  s.touch,
                  {
                    flexGrow: 1,
                    paddingHorizontal: space.xs,
                    borderRadius: 0,
                    borderBottomWidth: 2,
                    borderColor: section === key ? colors.accent : colors.border,
                  },
                ]}
              >
                <T face="button" tone={section === key ? colors.accent : colors.muted}>
                  {name}
                </T>
              </Tap>
            ))}
          </View>
          {section === 'fur' && (
            <>
              {options('coat', 'Warna bulu')}
              {options('texture', 'Tekstur')}
              {options('whiskers', 'Kumis')}
            </>
          )}
          {section === 'eyes' && (
            <>
              {options('left', 'Mata kiri')}
              {options('right', 'Mata kanan')}
            </>
          )}
          {section === 'tail' && (
            <>
              {options('tail', 'Warna ekor')}
              {options('length', 'Panjang ekor')}
            </>
          )}
          {section === 'pins' && (
            <>
              {options('pin', 'Jepit telinga')}
              {look.pin !== 'none' && options('side', 'Posisi jepit')}
            </>
          )}
          {section === 'motion' && (
            <Choices
              title="Gerak spontan"
              items={{ play: 'Berkeliaran', calm: 'Tenang' }}
              value={look.lively ? 'play' : 'calm'}
              select={(v) => update({ lively: v === 'play' })}
            />
          )}
        </>
      )}
      <View style={s.line} />
    </View>
  );
}
