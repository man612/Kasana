// Four bands on either side of zero. Even the smallest nonzero flow
// lights a dot, but a quiet month stays empty above and below the centre.
export function flowBands(net: number[]) {
  const peak = Math.max(1, ...net.map(Math.abs));
  return net.map((value) => Math.sign(value) * Math.ceil((Math.abs(value) / peak) * 4));
}

// Group equal dots into three paths instead of mounting 54 individual SVG nodes.
export function flowPaths(net: number[]) {
  const dots = ['', '', ''];
  flowBands(net).forEach((steps, column) => {
    for (let row = -4; row <= 4; row++) {
      const lit = row > 0 ? row <= steps : row < 0 && row >= steps;
      const kind = lit ? 2 : row === 0 ? 1 : 0;
      const r = [1.6, 2.35, 4.15][kind];
      const x = 10.5 + column * 21;
      const y = 46 - row * 10;
      dots[kind] += `M${x - r} ${y}a${r} ${r} 0 1 0 ${2 * r} 0a${r} ${r} 0 1 0 ${-2 * r} 0`;
    }
  });
  return dots;
}

// Half-step dots give the unlit surface a square pitch. Only full columns
// represent months. The focus follows the terminal dot of the last month.
export function flowFocus(net: number[]) {
  const steps = flowBands(net).at(-1);
  if (!steps) return undefined;
  const x = 10.5 + 21 * (net.length - 1),
    y = 46 - steps * 10;
  return { x, y };
}
export function matrixBacking(count: number) {
  let path = '';
  for (let col = 1; col < count; col++) {
    for (let row = 0; row < 9; row++)
      path += 'M' + (21 * col - 1.4) + ' ' + (6 + 10 * row) + 'a1.4 1.4 0 1 0 2.8 0a1.4 1.4 0 1 0 -2.8 0';
  }
  return path;
}
