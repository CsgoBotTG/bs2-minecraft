import { beamBuilder } from './city.mjs';
import { mesh, swatch } from './sewer.mjs';

function crop(tile, l = 0, t = 0, r = 32, b = 32) {
  const [u, v] = tile.uv[0].map(Math.round);
  return [u + l, v + t, u + r, v + b];
}

// At 5/e22 the mug, bracket and left window form one VR tower. The rest of
// the oriel stands two cells away on a walkable road. Reassemble the three
// columns on the tavern wall, keeping the passage under them unobstructed.
export function tavern(grid, input, picture, prepare) {
  if (grid.w !== 102 || grid.h !== 72) return input;
  const ids = [[995,1003,1011,1019,996,73], [948,956,964,972], [411,419,427,435]];
  if (ids.some((column, i) => column.some((t, j) => grid.tile(18+i, 32+j, 2) !== t)) ||
      !grid.anyPassable(18,38) || !grid.anyPassable(19,36) || !grid.anyPassable(20,36) ||
      grid.anyPassable(17,36)) return input;
  const group = input.filter(q => {
    const [x,,z] = q.c;
    return !q.solid && !q.detail && q.atlas === 0 && q.n[1] === 0 &&
      (x > 36 && x < 38 && z > 76 && z < 78 || x > 38 && x < 42 && z > 72 && z < 74);
  });
  const panels = ids.map((column, i) => column.map((_, j) => group.find(q =>
    q.n[2] === 1 && Math.abs(q.c[0] - 37 - 2*i) < .02 && q.c[1] === 3 + j*2)));
  if (group.length !== 48 || !panels.flat().every(Boolean)) return input;
  const [mug, brace, left, window, roof] = panels[0];
  const timber = crop(window, 0, 0, 4, 31), board = crop(brace, 0, 0, 12, 6);
  const shingles = crop(roof), iron = crop(mug, 8, 11, 12, 12);
  const quads = input.filter(q => !group.includes(q));
  const beam = beamBuilder(quads, picture, prepare);
  const wall = (base, n, w, h, tile) => quads.push(prepare({
    ...picture(base, [n[2],0,-n[0]], [0,1,0], n, w, h, tile, 0),
    detail: true, decal: true, both: false, lampGain: 1,
  }));
  // The actual side view belongs on the narrow end of the bay.
  for (const sign of [-1, 1]) {
    const z = 73 + sign*1.56;
    for (let i = 0; i < 2; i++) {
      const tiles = panels[i].slice(i ? 0 : 2);
      wall([38 + sign*(2*i-1), 3.09, z], [0,0,sign], 2, 1.53, crop(tiles[0],0,0,32,25));
      wall([38 + sign*(2*i-1), 4.62, z], [0,0,sign], 2, 2, crop(tiles[1]));
    }
    beam([38,8.54,73], [38,6.54,73+sign*1.86], 4.4, .21, shingles);
    beam([35.96,6.44,73+sign*1.78], [40.22,6.44,73+sign*1.78], .16, .22, timber);
    const edge = 73 + sign*1.56;
    const a = sign > 0 ? edge : 73, b = sign > 0 ? 73 : edge;
    const h = z => 8.53 - Math.abs(z - 73) * 2 / 1.86;
    quads.push(prepare({
      p: [[40,h(a),a],[40,6.62,a],[40,6.62,b],[40,h(b),b]], n:[1,0,0],
      uv: roof.uv, atlas:0, solid:false, both:false, detail:true, decal:true,
    }));
  }
  wall([40,3.09,73], [1,0,0], 3.12, 1.53, crop(panels[2][0],0,0,32,16));
  wall([40,4.62,73], [1,0,0], 3.12, 2, crop(panels[2][1]));
  beam([35.96,8.54,73], [40.24,8.54,73], .23, .31, timber);
  beam([38,2.88,73], [38,3.11,73], 4.15, 3.31, board);
  for (const z of [71.52,73,74.48]) {
    beam([35.95,2.76,z], [40.11,2.76,z], .23, .22, timber);
    beam([35.95,2.16,z], [37.92,2.72,z], .22, .21, timber);
  }

  // The sign remains beside the corner at (18,38). Its two chains now hang
  // from a bracket instead of supporting a roof on either side of the lane.
  beam([35.95,4.15,77], [37.97,4.15,77], .17, .2, timber);
  beam([35.97,4.99,77], [37.31,4.2,77], .14, .14, timber);
  for (const x of [36.59,37.57]) beam([x,3.6,77], [x,4.11,77], .067, .069, iron);
  beam([37.08,2.55,77], [37.08,3.62,77], 1.72, .16, crop(mug, 6, 13, 30, 30));

  // Return the balcony to its painted frontage. Keep the 2 x 3 opening
  // at z=78.02 completely clear of the !Door1 sprite and the forced step.
  const front = (x, y) => input.find(q => q.solid && q.n[2] === 1 &&
    q.c[0] === x && q.c[1] === y && q.c[2] === 78);
  const balusters = [19,21,23,25].map(x => front(x,5));
  const stone = front(19,1);
  if (!stone || !balusters.every(Boolean) || grid.tile(9,38,2) !== 322 ||
      grid.tile(11,38,2) !== 322 || !grid.anyPassable(10,38)) return quads;
  for (const panel of balusters) panel.uv = stone.uv;
  beam([22,4.04,78.49], [22,4.28,78.49], 8.12, 1.1, board);
  for (const x of [18.19,19.74,22.26,23.94,25.81]) {
    beam([x,2.98,77.97], [x,4.07,78.92], .19, .23, timber);
    beam([x,4.27,78.94], [x,5.72,78.94], .16, .16, timber);
  }
  for (let i = 0; i < 16; i++) {
    const x = 18.39 + i*.48;
    beam([x,4.27,78.94], [x,5.56,78.94], .078, .09, timber);
  }
  beam([18.06,5.6,78.94], [25.94,5.6,78.94], .14, .18, timber);
  for (const x of [18.19,25.81]) beam([x,5.6,78], [x,5.6,78.94], .15, .12, timber);
  beam([19.75,3.44,78.1], [22.25,3.44,78.1], .23, .32, timber);
  return quads;
}

// The last eight stair tiles transfer to 56 via CE203. VR builds a wall
// immediately beyond them. Match the return vault at 56 (23,1), compressing
// the distant courses into the space AFTER the trigger plane, not the road.
export function sewerLanding(grid, input, prepare) {
  if (grid.w !== 102 || grid.h !== 72 || grid.region?.(42,39) !== 5) return;
  for (let x = 42; x < 50; x++) {
    const stair = x === 42 ? 1617 : x === 49 ? 1619 : 1618;
    if (grid.region(x,39) !== 5 || grid.tile(x,39,0) !== stair ||
        grid.tile(x,40,2) !== (x === 47 || x === 48 ? 721 : 722) || grid.anyPassable(x,40) ||
        !grid.anyPassable(x,39) || !grid.anyPassable(x,38) || !grid.anyPassable(x,37)) return;
  }
  const at = (x,y,z) => input.find(q => q.solid && q.atlas === 0 &&
    q.c[0] === x && q.c[1] === y && q.c[2] === z);
  const stair = at(93,0,79), parapet = at(93,1,80), stone = at(100,3,75);
  const glass = input.find(q => q.lit && q.atlas === 0 && q.c[0] === 143 && Math.abs(q.c[2]-11) < .3);
  const iron = input.find(q => q.detail && q.atlas === 0 && q.c[0] === 143 &&
    q.c[1] > 2.5 && q.c[1] < 2.7 && Math.abs(q.c[2]-11) < .2);
  if (!stair || !parapet || !stone || !glass || !iron) return;
  const rock = swatch(stone,.86), rim = swatch(parapet,.94,0,1,32,12);
  const arch = swatch(parapet,.72,0,13,32,31), trim = swatch(parapet,.71,0,2,32,12);
  const m = mesh(input, prepare, {
    glass: { atlas:0, uv:glass.uv, lit:true, lampGain:1.55 },
    iron: { atlas:0, uv:iron.uv, lampGain:1 }, hoop: { atlas:0, uv:iron.uv, lampGain:1.65 },
  });
  const point = (i,z,r = 0) => {
    const angle = Math.PI*i/16;
    return [92-(8+r)*Math.cos(angle), 3.9+(4+r)*Math.sin(angle), z];
  };
  // Actual barrel vault over the last two rows. The feet spring from the
  // flanking houses. There are no pillars in the eight walkable cells.
  for (let i=0; i<16; i++) {
    const a=point(i,74.18), b=point(i+1,74.18);
    m.face([point(i,73.94,.76), point(i,73.94), point(i+1,73.94), point(i+1,73.94,.76)],
      i%2 ? rim : trim, 2,-1);
    m.face([point(i,73.94),a,b,point(i+1,73.94)],trim,1,-1);
    const l=point(i,74.18,.76), r=point(i+1,74.18,.76);
    m.face([point(i,73.94,.76),l,r,point(i+1,73.94,.76)],rim,1);
    m.face([[l[0],9,l[2]],l,r,[r[0],9,r[2]]],rock,2,-1);
    for (const [front, back, mat] of [[74.18,76.1,rock], [76.1,76.49,trim], [76.49,78.32,arch]]) {
      m.face([point(i,front),point(i,back),point(i+1,back),point(i+1,front)],mat,1,-1);
    }
  }
  for (let x=84; x<100; x+=2) {
    for (const [y,high] of [[4,6], [6,8], [8,9]]) {
      m.face([[x,high,80],[x,y,80],[x+2,y,80],[x+2,high,80]],y === 8 ? rim : rock,2);
    }
    for (let z=74.18; z<79; z+=2) {
      const end=Math.min(z+2,80);
      m.face([[x,9,z],[x,9,end],[x+2,9,end],[x+2,9,z]],rim,1);
    }
  }
  for (const s of [-1,1]) {
    const x=92+8*s;
    m.box(x,3.54,74.17,1.42,.38,.77,rim);
    m.box(x,3.1,74.2,1.08,.44,.55,rock);
    m.box(x,2.7,74.2,.74,.4,.46,trim);
    m.lantern(92+6.78*s,2.69,75.11,6.25);
  }

  // The compressed staircase stays behind all eight arrival points. Shade
  // the far end with the city's own stair, masonry and street lamp crops.
  const recede = ([x,y],s) => [92+(x-92)*s, .46+(y-.46)*s, 79.96-1.64*s];
  const last=.19;
  for (let j=0; j<8; j++) {
    const a=1-(1-last)*j/8, b=1-(1-last)*(j+1)/8;
    const masonry=swatch(stone,.7*a), tread=swatch(stair,(j%2 ? .72 : .49)*a,0,0,32,12);
    for (let x=84; x<100; x+=2) {
      m.face([recede([x,0],b),recede([x,0],a),recede([x+2,0],a),recede([x+2,0],b)],tread,1);
    }
    for (const s of [-1,1]) {
      const x=92+8*s;
      for (const y of [0,1.95]) m.face([recede([x,y+1.95],a), recede([x,y],a),
        recede([x,y],b), recede([x,y+1.95],b)],masonry,0,-s);
    }
    for (let i=0; i<16; i++) {
      const l=point(i,0), r=point(i+1,0);
      m.face([recede(l,a),recede(l,b),recede(r,b),recede(r,a)],masonry,1,-1);
    }
  }
  for (let i=0; i<16; i++) {
    const a=recede(point(i,0),last), b=recede(point(i+1,0),last);
    m.face([a,[a[0],.46*(1-last),a[2]],[b[0],.46*(1-last),b[2]],b],swatch(stone,.12),2,-1);
  }
}
