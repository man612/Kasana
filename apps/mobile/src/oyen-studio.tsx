import { Check, ChevronLeft, ChevronRight, Eye, EyeOff, RotateCcw, Undo2 } from 'lucide-react-native';
import { useContext, useState } from 'react';
import { View, useWindowDimensions } from 'react-native';

import { Companion, Oyen } from './mascot';
import { collection, dress, original, styles, type Look, type Part } from './oyen';
import { earColors, noseColors, PinSample } from './oyen-art';
import { Hoop } from './oyen-hoop';
import { Button, Choices, Notice, T, Tap, colors, radius, s, space } from './ui';

const sections = {
  fur: 'Bulu',
  eyes: 'Mata',
  face: 'Wajah',
  tail: 'Ekor',
  pins: 'Aksesori',
};
const swatches: Record<string, string> = {
  orange: '#FF9838',
  silver: '#C0C6CA',
  mocha: '#AE724D',
  cocoa: '#713A26',
  jade: '#61E4A3',
  sky: '#75DDFB',
  honey: '#FFC64C',
  ...noseColors,
  ...earColors,
};

export function OyenStudio() {
  const { look, update, ready, failed } = useContext(Companion);
  const { width, fontScale } = useWindowDimensions();
  const [section, select] = useState<keyof typeof sections>('fur');
  const [saved, remember] = useState<Look>();
  const matches = (parts: Partial<Look>) => {
    const candidate = dress(look, parts);
    return (Object.keys(styles) as Part[]).every((key) => look[key] === candidate[key]);
  };
  const preset = collection.findIndex(({ parts }) => matches(parts));
  function tryOn(step: number) {
    remember(saved ?? look);
    const next =
      preset < 0 ? (step > 0 ? 0 : collection.length - 1) : (preset + step + collection.length) % collection.length;
    update(dress(look, collection[next].parts));
  }
  function options(part: Part, label: string) {
    const pieces = Object.entries(styles[part]);
    const illustrated = pieces.some(([key]) => swatches[key]) || part === 'pin' || part === 'tie';
    return (
      <View style={s.compact}>
        <View style={s.spread}>
          <T face="caption" tone={colors.muted}>
            {label}
          </T>
          {illustrated && (
            <T face="caption" tone={colors.accent}>
              {pieces.find(([key]) => look[part] === key)?.[1]}
            </T>
          )}
        </View>
        <View
          accessibilityRole="radiogroup"
          accessibilityLabel={label}
          style={{
            flexDirection: 'row',
            flexWrap: 'wrap',
            gap: space.xs,
            backgroundColor: colors.panel,
            padding: space.xs,
            borderRadius: radius.control,
          }}
        >
          {pieces.map(([key, name]) => {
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
                    flexGrow: 1,
                    flexBasis: illustrated ? 48 : 'auto',
                    paddingHorizontal: space.xs,
                    gap: space.xs,
                    maxWidth: '100%',
                    borderRadius: radius.control - 3,
                    backgroundColor: selected ? colors.goldWash : 'transparent',
                    borderWidth: 1,
                    borderColor: selected ? colors.accent : 'transparent',
                  },
                ]}
              >
                {swatches[key] ? (
                  <View
                    style={{
                      width: 26,
                      height: 26,
                      borderRadius: 13,
                      backgroundColor:
                        part === 'nose' && key !== 'cocoa' ? noseColors[key as keyof typeof noseColors] : swatches[key],
                      borderWidth: 2,
                      borderColor: '#FFFFFF50',
                    }}
                  />
                ) : (part === 'pin' || part === 'tie') && key !== 'none' ? (
                  <PinSample kind={key as Look['pin']} />
                ) : (
                  <T face="caption" tone={selected ? colors.accent : colors.text} style={{ flexShrink: 1 }}>
                    {name}
                  </T>
                )}
                {selected && <Check size={15} strokeWidth={3} color={colors.accent} />}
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
        {saved && (
          <Button
            iconOnly
            title="Batalkan perubahan gaya"
            variant="link"
            icon={Undo2}
            onPress={() => {
              update(dress(look, saved));
              remember(undefined);
            }}
          />
        )}
        <Button
          iconOnly
          variant="link"
          title="Kembalikan gaya awal"
          icon={RotateCcw}
          disabled={!ready}
          onPress={() => {
            remember(saved ?? look);
            update(dress(look, original));
          }}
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
      <View
        style={{
          backgroundColor: '#142F34',
          borderRadius: radius.card,
          overflow: 'hidden',
          alignItems: 'center',
          justifyContent: 'center',
          height: 192,
        }}
      >
        <Hoop />
        {look.hidden ? (
          <Button title="Tampilkan Oyen" onPress={() => update({ hidden: false })} />
        ) : (
          <View style={[s.spread, { width: '100%', paddingHorizontal: space.sm }]}>
            <Button
              iconOnly
              title="Gaya sebelumnya"
              icon={ChevronLeft}
              variant="soft"
              disabled={!ready}
              onPress={() => tryOn(-1)}
            />
            <Oyen panel size={120} />
            <Button
              iconOnly
              title="Gaya berikutnya"
              icon={ChevronRight}
              variant="soft"
              disabled={!ready}
              onPress={() => tryOn(1)}
            />
          </View>
        )}
      </View>
      {failed && <Notice message="Gaya Oyen belum tersimpan. Coba pilih lagi." />}
      {!look.hidden && ready && (
        <>
          <View style={s.compact}>
            <T face="label" tone={colors.accent} accessibilityLiveRegion="polite" style={{ textAlign: 'center' }}>
              {(collection[preset]?.name ?? (matches(original) ? 'Oyen asli' : 'Racikan sendiri')).toUpperCase()}
            </T>
            <View
              accessibilityRole="tablist"
              accessibilityLabel="Bagian Oyen"
              style={{ flexDirection: 'row', flexWrap: 'wrap' }}
            >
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
                  <T
                    face={width / fontScale < 375 ? 'caption' : 'button'}
                    tone={section === key ? colors.accent : colors.muted}
                  >
                    {name}
                  </T>
                </Tap>
              ))}
            </View>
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
          {section === 'face' && (
            <>
              {options('nose', 'Hidung')}
              {options('cheeks', 'Pipi')}
              {options('mouth', 'Mulut')}
            </>
          )}
          {section === 'tail' && (
            <>
              {options('tail', 'Warna ekor')}
              {options('length', 'Panjang ekor')}
              {options('tie', 'Hiasan ekor')}
            </>
          )}
          {section === 'pins' && (
            <>
              {options('pin', 'Jepit telinga')}
              {look.pin !== 'none' && options('side', 'Posisi jepit')}
              {options('earLeft', 'Telinga kiri')}
              {options('earRight', 'Telinga kanan')}
            </>
          )}
          <Choices
            title="Gerak spontan"
            items={{ play: 'Berkeliaran', calm: 'Tenang' }}
            value={look.lively ? 'play' : 'calm'}
            select={(v) => update({ lively: v === 'play' })}
          />
        </>
      )}
      <View style={s.line} />
    </View>
  );
}
