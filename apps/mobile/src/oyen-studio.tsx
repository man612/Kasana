import { Check, ChevronLeft, ChevronRight, Eye, EyeOff, Heart, RotateCcw, Undo2 } from 'lucide-react-native';
import { useContext, useState } from 'react';
import { View, useWindowDimensions } from 'react-native';

import { Companion, Oyen, Portrait } from './mascot';
import { albumLimit, collection, dress, sameOutfit, original, styles, type Look, type Part } from './oyen';
import { earColors, noseColors, PinSample } from './oyen-art';
import { Hoop } from './oyen-hoop';
import { Button, Choices, Notice, T, Tap, TabSurface, glass, colors, radius, s, space } from './ui';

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
  const { look, favorites, favorite, update, ready, failed, retry } = useContext(Companion);
  const { width, fontScale } = useWindowDimensions();
  const [section, select] = useState<keyof typeof sections>('fur');
  const [saved, remember] = useState<{ look: Look; cycling?: boolean }>();
  const matches = (parts: Partial<Look>) => sameOutfit(look, dress(look, parts));
  const active = favorites.findIndex((item) => sameOutfit(item, look));
  const full = favorites.length === albumLimit && active < 0;
  const preset = collection.findIndex(({ parts }) => matches(parts));
  function tryOn(step: number) {
    if (!saved?.cycling) remember({ look, cycling: true });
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
                onPress={() => {
                  if (!selected) remember({ look });
                  update({ [part]: key });
                }}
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
              update(dress(look, saved.look));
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
            remember({ look });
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
            <Oyen panel customize size={120} />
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
      {failed && (
        <>
          <Notice message={ready ? 'Gaya Oyen belum tersimpan.' : 'Gaya Oyen belum bisa dibaca.'} />
          <Button title="Coba lagi" variant="soft" onPress={retry} />
        </>
      )}
      {!look.hidden && ready && (
        <>
          <View style={s.compact}>
            <View style={s.spread}>
              <T face="label" tone={colors.accent} accessibilityLiveRegion="polite" style={s.grow}>
                {(collection[preset]?.name ?? (matches(original) ? 'Oyen asli' : 'Racikan sendiri')).toUpperCase()}
              </T>
              <Tap
                feedback
                accessibilityRole="checkbox"
                aria-checked={active >= 0}
                accessibilityLabel="Gaya favorit"
                accessibilityHint={
                  full
                    ? 'Tiga gaya tersimpan. Pilih satu untuk melepasnya.'
                    : active >= 0
                      ? 'Lepas gaya ini dari favorit'
                      : 'Simpan gaya ini di perangkat'
                }
                onPress={favorite}
                disabled={full}
                style={[
                  s.touch,
                  {
                    flexDirection: 'row',
                    gap: space.sm,
                    paddingHorizontal: space.md,
                    borderRadius: radius.round,
                    backgroundColor: active >= 0 ? colors.goldWash : colors.panel,
                  },
                ]}
              >
                <Heart size={19} color={colors.accent} fill={active >= 0 ? colors.accent : 'none'} />
                <T face="caption">
                  {favorites.length}/{albumLimit}
                </T>
              </Tap>
            </View>
            {favorites.length > 0 && (
              <View style={[s.row, { justifyContent: 'center', gap: space.sm, flexWrap: 'wrap' }]}>
                {favorites.map((item, i) => (
                  <Tap
                    key={JSON.stringify(item)}
                    feedback
                    accessibilityRole="button"
                    aria-selected={active === i}
                    accessibilityLabel={
                      'Pakai favorit ' + (i + 1) + ', ' + styles.coat[item.coat] + ', ' + styles.texture[item.texture]
                    }
                    onPress={() => {
                      if (active === i) return;
                      remember({ look });
                      update(dress(look, item));
                    }}
                    style={[
                      s.touch,
                      {
                        width: 62,
                        height: 54,
                        borderRadius: radius.control,
                        backgroundColor: active === i ? colors.goldWash : colors.panel,
                        borderColor: active === i ? colors.accent : colors.border,
                        borderWidth: 1,
                      },
                    ]}
                  >
                    <Portrait outfit={item} />
                    {active === i && (
                      <View style={{ position: 'absolute', right: space.xs, bottom: space.xs }}>
                        <Check size={13} strokeWidth={3} color={colors.accent} />
                      </View>
                    )}
                  </Tap>
                ))}
              </View>
            )}
            {full && (
              <T face="caption" tone={colors.muted}>
                Favorit penuh. Pilih satu gaya lalu ketuk hati untuk melepasnya.
              </T>
            )}
            <View
              accessibilityRole="tablist"
              accessibilityLabel="Bagian Oyen"
              style={{ flexDirection: 'row', flexWrap: 'wrap', padding: glass.inset }}
            >
              <TabSurface />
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
                      maxWidth: '100%',
                    },
                  ]}
                >
                  {section === key && <TabSurface selected />}
                  <T
                    face={width / fontScale < 375 ? 'caption' : 'body'}
                    tone={section === key ? colors.ink : glass.label}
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
