import { beamBuilder } from './city.mjs';

// Crimea. Sample the surfaces already packed for this map, never fixed atlas offsets.
function paint(q, l, t, r, b) {
  const [u, v] = q.uv[0].map(Math.round);
  return [u + l, v + t, u + r, v + b];
}

export function clinic(grid, input, picture, prepare) {
  if (grid.w !== 28 || grid.h !== 25 || grid.tile(7, 23, 2) !== 25) return input;
  const output = [], removed = new Set(), beam = beamBuilder(output, picture, prepare);
  const stack = (x, z, id, count, build) => {
    if (grid.anyPassable(x, z)) return;
    const X = 2*x + 1, Z = 2*z + 1;
    const pair = input.filter(q => !q.solid && !q.detail && q.both && q.atlas === 0 && q.c[0] === X && q.c[2] === Z);
    if (pair.length !== 2*count) return;
    const art = [];
    for (let j = 0; j < count; j++) {
      if (grid.tile(x, z-j, 2) !== id - 8*j) return;
      const front = pair.find(q => q.c[1] === 2*j+1 && q.n[2] === 1);
      const side = pair.find(q => q.c[1] === 2*j+1 && q.n[0] === 1);
      if (!front || !side || front.uv.some(([u,v], i) => side.uv[i][0] !== u || side.uv[i][1] !== v)) return;
      art.unshift(front);
    }
    build(beamBuilder(output, picture, prepare, X, Z), art, z === 18 ? -1 : 1, X, Z);
    pair.forEach(q => removed.add(q));
  };
  function trolley(bar, [top, mid, hem], sign, X, Z) {
    const steel = paint(top, 21, 9, 23, 22), light = paint(top, 16, 24, 29, 27);
    const rubber = paint(top, 20, 29, 25, 32);
    const x = .39*sign;
    bar([x, .19, 0], [x, 3.46, 0], .085, .085, steel);
    bar([x-.31, 3.29, 0], [x+.31, 3.29, 0], .055, .055, steel);
    bar([x, .19, 0], [x, .26, 0], .86, .66, steel);
    for (const dx of [-.31,.31]) for (const dz of [-.22,.22])
      bar([x+dx, 0, dz], [x+dx, .2, dz], .12, .15, rubber);
    bar([x, .84, 0], [x, 1.43, 0], .72, .57, paint(mid, 18, 6, 27, 11));
    bar([x, 1.44, 0], [x, 2.12, 0], .86, .62, light);
    const panel = (h, width, height, uv) => output.push(prepare({
      ...picture([X+x, h, Z+.317*sign], [sign,0,0], [0,1,0], [0,0,sign], width, height, uv, 0),
      detail: true, decal: true, both: false,
    }));
    panel(1.47, .83, .61, paint(top, 16, 24, 29, 32));
    panel(.86, .68, .54, paint(mid, 17, 4, 28, 14));
    // The folded screen beside each bed hangs from a ceiling rail.
    const cloth = paint(hem, 3, 10, 9, 22);
    bar([-.61*sign, 5.81, -.93], [-.61*sign, 5.81, .93], .09, .12, steel);
    for (let i = 0; i < 5; i++) {
      const px = (-.56 - .095*(i%2))*sign, pz = -.68 + .34*i;
      bar([px, .1, pz], [px, 5.79, pz], .16, .37, cloth);
      bar([px, 2.16, pz], [px, 2.28, pz], .18, .38, paint(mid, 4, 9, 7, 14));
    }
  }
  for (const x of [6,10,14,18,22]) {
    stack(x, 7, 445, 3, trolley);
    if (x > 6) stack(x, 18, 445, 3, trolley);
  }
  stack(6, 20, 102, 2, (bar, [top, base]) => {
    const seat = paint(base, 17, 9, 25, 14), timber = paint(base, 10, 18, 19, 20);
    bar([0, .52, 0], [0, .84, 0], 1.45, 1.54, seat);
    bar([-.57, .81, 0], [-.83, 2.06, 0], .25, 1.52, paint(top, 4, 23, 8, 29));
    for (const z of [-.7,.7]) {
      for (const x of [-.51, .51]) bar([x,0,z], [x,1.08,z], .115, .12, timber);
      bar([-.65,1.1,z], [.62,1.1,z], .14, .14, timber);
    }
  });
  const wall = h => input.find(q => q.solid && q.atlas === 0 && q.n[0] === 1 &&
    q.c[0] === 12 && q.c[1] === h && q.c[2] === 43);
  const base = wall(1), stone = wall(3), door = input.find(q => q.solid && q.atlas === 0 &&
    q.n[1] === 1 && q.c[0] === 15 && q.c[1] === 0 && q.c[2] === 47);
  if (base && stone && door) {
    const plaster = paint(stone, 1, 1, 31, 31), sill = paint(base, 2, 24, 30, 30);
    const enamel = paint(door, 3, 4, 29, 28);
    function ceiling(x0, x1, z0, z1) {
      for (let x = x0; x < x1; x += 2) for (let z = z0; z < z1; z += 2) {
        output.push(prepare({ ...picture([x+1, 6, z], [1,0,0], [0,0,1], [0,-1,0], 2, 2, plaster, 0),
          detail: true, decal: true, both: false }));
      }
    }
    ceiling(8,48,12,38);
    ceiling(12,18,38,50);
    for (let x = 10; x < 48; x += 8) {
      beam([x,5.75,12], [x,5.75,38], .34, .48, sill);
      for (const z of [12.06,37.94]) beam([x,0,z], [x,5.55,z], .36, .18, plaster);
      for (const z of [20,30]) {
        beam([x,5.38,z-1.6], [x,5.38,z+1.6], .62, .25, sill);
        for (const dx of [-.14,.14]) beam([x+dx,5.22,z-1.47], [x+dx,5.22,z+1.47], .1, .1, enamel);
      }
    }
    // Three adjacent transfers fire at z=48. Keep the end wall behind all three.
    for (const z of [38.15,43.9,49.51]) {
      beam([12,5.7,z], [18,5.7,z], .48, .36, sill);
      for (const x of [12.08,17.92]) beam([x,0,z], [x,5.51,z], .19, .36, plaster);
    }
    beam([15,0,49.91], [15,6,49.91], 6,.14,plaster);
    for (const x of [13,15,17]) beam([x,0,49.68], [x,4.52,49.68], .13,.24,sill);
    beam([12.93,4.5,49.68], [17.07,4.5,49.68], .18,.26,sill);
    for (const x of [14,16]) {
      beam([x,0,49.79], [x,4.47,49.79], 1.95,.13,enamel);
      beam([x,2.46,49.68], [x,3.98,49.68], 1.15,.12,sill);
      const handle = 15 + (x-15)*.36;
      beam([handle,1.18,49.57], [handle,2,49.57], .09,.32,sill);
    }
  }
  return input.filter(q => !removed.has(q)).concat(output);
}
