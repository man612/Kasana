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
