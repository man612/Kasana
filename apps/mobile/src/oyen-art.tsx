import { memo, useId } from 'react';
import Svg, { Circle, Defs, Ellipse, G, LinearGradient, Path, Stop } from 'react-native-svg';

import type { Look } from './oyen';

// Coordinates follow the 540 × 360 source artwork. The head uses the first 372 pixels.
const irises = {
  jade: ['#113F42', '#61E4A3'],
  sky: ['#182550', '#75DDFB'],
  honey: ['#702D15', '#FFC64C'],
};
function Iris({ x, color }: { x: number; color: Look['left'] }) {
  const id = 'iris' + useId().replace(/[^a-z0-9]/gi, '');
  if (color === 'cocoa') return null;
  const [shade, light] = irises[color];
  const side = x < 180 ? -1 : 1;
  return (
    <G transform={'translate(' + x + ' 196) rotate(' + side * -6 + ')'}>
      <Defs>
        <LinearGradient id={id} x1="0%" y1="0%" x2="0%" y2="100%">
          <Stop offset="0%" stopColor="#180F18" />
          <Stop offset="48%" stopColor={shade} />
          <Stop offset="100%" stopColor={light} />
        </LinearGradient>
      </Defs>
      <Ellipse rx={24} ry={32} fill={'url(#' + id + ')'} stroke="#331916" strokeWidth={4} />
      <Ellipse cy={-4} rx={15} ry={24} fill="#140E17" />
      <Path d="M-13 21Q-3 30 10 23" stroke={light} fill="none" strokeWidth={3} strokeLinecap="round" />
      <Ellipse cx={-8 * side} cy={-16} rx={7} ry={9} fill="#FFFDF7" />
      <Circle cx={10 * side} cy={2} r={3} fill="#FFFFFE" />
    </G>
  );
}

// Two paths for all stitches, with a clear margin around the eyes, cheeks and muzzle.
const stitches = Array.from({ length: 16 }, (_, row) => {
  const y = 71 + row * 16;
  return Array.from({ length: 19 }, (_, col) => {
    const x = 24 + col * 18;
    if (((x - 186) / 159) ** 2 + ((y - 192) / 132) ** 2 > 1) return '';
    if (y > 147 && y < 281 && x > 47 && x < 325) return '';
    return 'M' + (x - 6) + ' ' + (y - 5) + 'q6 2 6 10q0 -7 6 -10';
  }).join('');
}).join('');
const texture = {
  knit: stitches,
  fleck:
    'M55 145l6 -4M68 129l6 -5M84 139l2 -2M115 103l3 4M135 133l1 2M39 197l6 -1M48 177l2 -1M76 283l4 2M101 293l6 1M122 304l2 1M297 130l7 6M283 118l1 1M271 144l2 1M314 158l6 6M328 191l3 3M310 212l2 1M281 287l5 -3M249 302l8 -2',
};

export const Fur = memo(function Fur({ size, kind }: { size: number; kind: Look['texture'] }) {
  if (kind === 'plush') return null;
  const knit = kind === 'knit';
  return (
    <Svg width={size} height={size * 0.98} viewBox="0 0 372 365" style={{ position: 'absolute' }}>
      <G fill="none" strokeLinecap="round" strokeLinejoin="round" strokeWidth={knit ? 5 : 11}>
        <Path d={texture[kind]} transform="translate(0 3)" stroke="#9A3D13" opacity={0.32} />
        <Path d={texture[kind]} stroke="#FFF1BA" opacity={knit ? 0.44 : 0.9} />
      </G>
    </Svg>
  );
});

function Pin({ kind }: { kind: Look['pin'] }) {
  if (kind === 'bow')
    return (
      <G transform="rotate(-25)">
        <Path
          d="M0 0 Q-56 -52 -50 1 Q-53 49 0 10 Q51 49 50 0 Q55 -50 0 0Z"
          fill="#E34650"
          stroke="#91262F"
          strokeWidth={5}
        />
        <Path d="M-43 -11Q-44 -24 -17 -6M20 -7Q46 -26 43 -9" stroke="#FF9593" strokeWidth={6} fill="none" />
        <Path d="M-28 12L-5 3L-23 0M30 9L9 3L22 0" fill="#9F2034" />
        <Circle cy={3} r={13} fill="#FF6971" stroke="#A8253E" strokeWidth={4} />
        <Circle cx={-4} cy={-2} r={4} fill="#FFD4BB" />
      </G>
    );
  if (kind === 'blossom')
    return (
      <G>
        {[0, 72, 144, 216, 288].map((angle) => (
          <G key={angle} transform={'rotate(' + angle + ')'}>
            <Ellipse cy={-22} rx={15} ry={24} fill="#FFFAE8" stroke="#D79266" strokeWidth={3} />
            <Path d="M-7 -9 Q-10 -22 0 -30 L2 -10Z" fill="#FFE5B4" />
          </G>
        ))}
        <Circle r={16} fill="#FFB21C" stroke="#BE681D" strokeWidth={4} />
        <Circle cx={-4} cy={-6} r={5} fill="#FFF8B0" />
      </G>
    );
  if (kind === 'star')
    return (
      <G transform="rotate(-14)">
        <Path
          d="M0 -48L15 -16L49 -11L23 13L28 46L0 29L-30 43L-24 10L-48 -14L-14 -18Z"
          fill="#FFCD48"
          stroke="#A3541E"
          strokeWidth={5}
          strokeLinejoin="round"
        />
        <Path d="M0 -36L3 1L-34 -10L-9 -12Z" fill="#FFF5B0" />
        <Path d="M0 1L21 34L0 22L-21 32Z" fill="#F4921E" />
        <Circle r={7} fill="#FFF8DE" />
      </G>
    );
  return null;
}

export const earColors = { rose: '#FC8295', lilac: '#C5A0FA', mint: '#79DBBD' };
export const noseColors = { rose: '#E66572', plum: '#763864' };
function Ear({ color }: { color: Look['earLeft'] }) {
  if (color === 'natural') return null;
  return (
    <G>
      <Path
        d="M33 129Q24 87 44 56Q55 38 81 79Q52 96 33 129Z"
        fill={earColors[color]}
        stroke="#662B2E"
        strokeOpacity={0.5}
        strokeWidth={4}
      />
      <Path d="M34 111Q34 16 77 77Q49 46 34 111Z" fill="#652939" opacity={0.35} />
      <Path
        d="M39 101Q48 88 66 78"
        stroke="#FFF6EA"
        strokeWidth={4}
        strokeDasharray="5 6"
        fill="none"
        strokeLinecap="round"
      />
    </G>
  );
}

function Cheek({ kind }: { kind: Look['cheeks'] }) {
  if (kind === 'heart')
    return (
      <Path
        d="M75 258Q48 241 64 233Q70 230 75 238Q82 227 90 235Q99 245 75 258Z"
        fill="#DA3755"
        stroke="#FFBE90"
        strokeWidth={3}
      />
    );
  if (kind === 'glint')
    return (
      <Path
        d="M75 223Q77 240 93 242Q78 245 75 262Q72 245 57 242Q72 239 75 223Z"
        fill="#FFF6BF"
        stroke="#D17D30"
        strokeWidth={2}
      />
    );
  if (kind === 'freckles')
    return (
      <G fill="#8E3826">
        <Circle cx={65} cy={240} r={4} />
        <Circle cx={83} cy={238} r={4} />
        <Circle cx={76} cy={251} r={4} />
      </G>
    );
  return null;
}

export const TailTie = memo(function TailTie({ kind, size }: { kind: Look['tie']; size: number }) {
  if (kind === 'none') return null;
  return (
    <Svg width={size * 0.44} height={size * 0.92} viewBox="0 0 164 342" style={{ position: 'absolute' }}>
      <G transform="translate(107 111) rotate(12)">
        <Path d="M-42 -7Q0 5 45 -7L46 10Q0 22 -42 10Z" fill="#267F77" stroke="#154346" strokeWidth={3} />
        <Path d="M-39 0Q0 10 44 0" stroke="#A4F3D3" strokeDasharray="6 4" strokeWidth={3} fill="none" />
        <G transform="scale(.85)">
          <Pin kind={kind} />
        </G>
      </G>
    </Svg>
  );
});
export function PinSample({ kind }: { kind: Look['pin'] }) {
  return (
    <Svg width={26} height={26} viewBox="-58 -58 116 116">
      <Pin kind={kind} />
    </Svg>
  );
}

export const Details = memo(function Details({ size, look }: { size: number; look: Look }) {
  const { left, right, pin, side, whiskers } = look;
  if (
    left === 'cocoa' &&
    right === 'cocoa' &&
    pin === 'none' &&
    whiskers === 'plain' &&
    look.earLeft === 'natural' &&
    look.earRight === 'natural' &&
    look.nose === 'cocoa' &&
    look.cheeks === 'plain' &&
    look.mouth === 'smile'
  )
    return null;
  return (
    <Svg width={size} height={size * 0.98} viewBox="0 0 372 365" style={{ position: 'absolute' }}>
      <Ear color={look.earLeft} />
      <G transform="translate(365 0) scale(-1 1)">
        <Ear color={look.earRight} />
      </G>
      <Iris x={105} color={left} />
      <Iris x={269} color={right} />
      {look.nose !== 'cocoa' && (
        <G>
          <Path
            d="M173 206C173 197 201 197 201 206Q200 213 187 221Q174 213 173 206Z"
            fill={noseColors[look.nose]}
            stroke="#632E26"
            strokeWidth={3}
          />
          <Path d="M179 205Q183 202 190 204" stroke="#FFCDC2" strokeLinecap="round" strokeWidth={3} fill="none" />
        </G>
      )}
      {look.mouth === 'tongue' && (
        <Path
          d="M177 236Q184 234 187 229Q191 235 198 236C199 261 175 261 177 236Z"
          fill="#FC8A88"
          stroke="#743223"
          strokeWidth={4}
        />
      )}
      {look.mouth === 'surprised' && (
        <G>
          <Path d="M151 227Q187 216 222 227Q221 257 186 258Q151 256 151 227" fill="#FFE0B9" />
          <Ellipse cx={187} cy={241} rx={11} ry={14} fill="#562A21" />
          <Path d="M180 248Q186 239 194 248Q187 257 180 248" fill="#FC8A88" />
        </G>
      )}
      {whiskers !== 'plain' && (
        <Path
          d="M80 240Q55 230 23 232M79 251L30 259M293 240Q318 230 350 232M294 251L343 259"
          stroke={whiskers === 'cream' ? '#FFF2CD' : '#753B2E'}
          strokeWidth={5}
          fill="none"
          strokeLinecap="round"
        />
      )}
      <Cheek kind={look.cheeks} />
      <G transform="translate(372 0) scale(-1 1)">
        <Cheek kind={look.cheeks} />
      </G>
      <G transform={side === 'left' ? 'translate(65 86)' : 'translate(307 86) scale(-1 1)'}>
        <Pin kind={pin} />
      </G>
    </Svg>
  );
});

// Keep these cues inside the gesture frame and clear of the tail on the right.
export function Signal({ mood, size }: { mood: ReturnType<typeof import('./oyen').expression>; size: number }) {
  if (mood === 'idle' || mood === 'focused' || mood === 'checking') return null;
  return (
    <Svg
      width={size * 0.32}
      height={size * 0.32}
      viewBox="0 0 32 32"
      style={{ position: 'absolute', left: -size * 0.12, top: -size * 0.09 }}
    >
      {mood === 'waiting' ? (
        <G fill="#FFE4A5" stroke="#4A2E27" strokeWidth={1.3}>
          <Circle cx={6} cy={16} r={3.5} />
          <Circle cx={16} cy={16} r={3.5} />
          <Circle cx={26} cy={16} r={3.5} />
        </G>
      ) : mood === 'curious' ? (
        <G fill="#FFE4A5">
          <Path d="M11 1Q12 12 21 13Q12 15 11 25Q10 15 1 13Q10 12 11 1M24 15L26 21L31 23L26 25L24 31L22 25L17 23L22 21Z" />
        </G>
      ) : (
        <Path
          d="M16 20H23L16 28H23M3 4H15L3 16H15"
          fill="none"
          stroke="#FFEFCE"
          strokeWidth={3}
          strokeLinecap="round"
          strokeLinejoin="round"
        />
      )}
    </Svg>
  );
}

export const Ripples = memo(function Ripples({ size }: { size: number }) {
  return (
    <Svg
      width={size * 1.42}
      height={size * 0.25}
      viewBox="0 0 142 25"
      style={{ position: 'absolute', left: -size * 0.2, top: size * 0.78 }}
    >
      <Ellipse cx={70} cy={10} rx={45} ry={6} fill="#06181F" opacity={0.58} />
      <Path
        d="M8 10Q2 14 34 16M117 7Q145 11 116 15M44 21Q75 24 97 21"
        stroke="#FFE2AA"
        opacity={0.75}
        strokeWidth={2}
        fill="none"
        strokeLinecap="round"
      />
      <Path d="M24 11Q54 19 106 13" stroke="#FAFAE8" opacity={0.5} strokeWidth={1.5} fill="none" />
    </Svg>
  );
});
