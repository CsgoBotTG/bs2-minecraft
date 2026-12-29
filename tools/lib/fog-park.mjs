import { beamBuilder } from './city.mjs';

// VXTileB and Outside_B. Each column starts with the tile underfoot.
const shapes = new Map([
  [49, [[49], notice]],
  [102, [[102], tubs]],
  [103, [[103], tubs]],
  [109, [[109], cabbage]],
  [98, [[98, 90, 82], [99, 91, 83], well]],
  [636, [[636, 628], crate]],
  [227, [[227, 218], [228, 220], hay]],
  [233, [[233, 226], planter]],
  [617, [[617], burrow]],
  [612, [[612], hollowLog]],
  [615, [[615], heap]],
  [796, [[796], remains]],
  [58, [[58, 50], cypress]],
  [46, [[46, 38], [47, 39], oak]],
  [61, [[61, 53], evergreen]],
  [64, [[64, 56], [65, 57], snag]],
  [688, [[688, 680], snag]],
]);

// The oak against the north wall is a fixed box. Its rear columns
// are reversed, and each end repeats the nearest front column.
function exitOak(input, X, Z) {
  function face(nx, nz, x, y, z) {
    const matches = input.filter(q => !q.solid && !q.detail && q.atlas === 0 && q.both &&
      q.n[0] === nx && q.n[2] === nz && Math.abs(q.c[0] - x) < .001 &&
      q.c[1] === y && Math.abs(q.c[2] - z) < .001);
    return matches.length === 1 ? matches[0] : null;
  }
  return [-1, 1].flatMap(s => [1, 3].map(y => [
    face(0, 1, X + s * .99, y, Z + .98),
    face(0, -1, X - s * .99, y, Z - .98),
    face(s, 0, X + s * 1.98, y, Z),
  ]));
}

// Match both halves of each turning VR picture, including the side's reversed
// column order. Leave other fixed, incomplete and passable stacks alone.
export function fogPark(grid, input, picture, prepare) {
  if (grid.w !== 75 || grid.h !== 75) return input;
  const byPosition = new Map(), removed = new Set(), added = [];
  for (const q of input) {
    if (q.solid || q.detail || q.atlas !== 0 || !q.both || (q.n[0] !== 1 && q.n[2] !== 1)) continue;
    const key = [q.n[0], ...q.c].join();
    byPosition.set(key, byPosition.has(key) ? null : q);
  }
  for (let z = 0; z < grid.h; z++) for (let x = 0; x < grid.w; x++) {
    const id = grid.tile(x, z, 2);
    if (!shapes.has(id)) continue;
    // Only the northern haystack carries a pitchfork.
    const shape = id === 227 && z && grid.tile(x, z - 1, 2) === 219 ?
      [[227, 219], [228, 220], hay] : shapes.get(id);
    const build = shape.at(-1), columns = shape.slice(0, -1);
    if (x + columns.length > grid.w || columns.some((tiles, i) => grid.anyPassable(x + i, z) ||
        tiles.some((t, j) => z < j || grid.tile(x + i, z - j, 2) !== t))) continue;
    const X = x * 2 + columns.length, Z = z * 2 + 1;
    const drop = id === 64 ? .0625 : id === 58 ? .25 : id === 612 || id === 796 ? .125 : 0;
    const pairs = id === 46 && x === 31 && z === 3 ? exitOak(input, X, Z) : columns.flatMap((tiles, i) => tiles.map((_, j) => {
      const dx = 2 * i + 1 - columns.length, y = 2 * j + 1 - drop;
      return [byPosition.get([0, X + dx, y, Z].join()), byPosition.get([1, X, y, Z - dx].join())];
    }));
    if (pairs.some(([a, ...sides]) => !a || sides.some(b => !b || a.uv.some(([u, v], i) =>
      u !== b.uv[i][0] || v !== b.uv[i][1])))) continue;
    for (const q of pairs.flat()) removed.add(q);
    const crop = (index, l, t, r, b) => {
      const [u, v] = pairs[index][0].uv[0].map(Math.round);
      return [u + l, v + t, u + r, v + b];
    };
    const section = (pos, right, up, n, w, h, tile, atlas) =>
      picture(pos, right, up, n, w, h, typeof tile === 'function' ? tile(n) : tile, atlas);
    const beam = beamBuilder(added, section, prepare, X, Z);
    const face = (points, [u, v, r, b], cutout = false) => {
      const p = points.map(([a, h, c]) => [X + a, h, Z + c]);
      const [a, h, c] = p[1].map((n, i) => n - p[0][i]);
      const [d, e, f] = p[3].map((n, i) => n - p[0][i]);
      const n = [h * f - c * e, c * d - a * f, a * e - h * d];
      added.push(prepare({ p, n, uv: [[u,v],[u,b],[r,b],[r,v]], atlas: 0,
        solid: false, detail: true, decal: true, both: false, lampGain: cutout ? 0 : 1 }));
    };
    build({ crop, beam, face, id, x, z, fork: columns[0][1] === 218, seed: x * 31 + z * 17 });
  }
  return input.filter(q => !removed.has(q)).concat(added);
}

// Bevelled outline, clockwise looking up. Adjacent courses share exact edges.
function ring(x, y, z, w, d, cut = .56) {
  const a = w * (1 - cut), b = d * (1 - cut);
  return [[-a,d],[a,d],[w,b],[w,-b],[a,-d],[-a,-d],[-w,-b],[-w,b]]
    .map(([u, v]) => [x + u, y, z + v]);
}

function course(face, bottom, top, material) {
  for (let i = 0; i < 8; i++) {
    const j = (i + 1) % 8;
    face([top[i], bottom[i], bottom[j], top[j]], material);
  }
}

function cap(face, points, material) {
  for (const part of [[0,1,2,7], [7,2,3,6], [6,3,4,5]]) face(part.map(i => points[i]), material);
}

// The writing is the original board. Both pages of e15 remain on its cell.
function notice({ beam, crop }) {
  const wood = crop(0, 4, 28, 8, 31), plank = crop(0, 15, 5, 30, 14);
  for (const x of [-.61, .61]) {
    beam([x, 0, -.12], [x, 1.53, -.12], .24, .24, wood);
    beam([x, .08, -.84], [x, .08, .93], .32, .16, wood);
    beam([x, .76, -.12], [x, .14, -.76], .15, .16, wood);
  }
  beam([0, .2, .1], [0, 1.41, .1], 1.94, .2, n => n[2] === 1 ? crop(0, 0, 4, 32, 27) : plank);
  for (const y of [.21, 1.4]) beam([-.99, y, .1], [.99, y, .1], .092, .27, wood);
}

function crate({ beam, crop }) {
  const box = crop(0, 0, 0, 32, 32), wood = crop(0, 1, 2, 4, 27);
  beam([0, 0, 0], [0, 1.9, 0], 1.88, 1.88, n => n[1] === 1 ? crop(1, 0, 0, 32, 28) : box);
  for (const x of [-.896, .896]) for (const z of [-.896, .896])
    beam([x, 0, z], [x, 1.96, z], .16, .16, wood);
}

// e42's sparkle is at x=+1 on the ground. Keep a window on either side of
// the right-hand post, with the stone ring and winch over the western cell.
function well({ beam, face, crop }) {
  const dark = crop(0, 22, 21, 32, 27), stone = crop(3, 0, 15, 9, 23);
  const lip = crop(0, 18, 14, 29, 17), inside = crop(0, 23, 2, 31, 10);
  const post = crop(0, 4, 1, 10, 30), rail = crop(1, 4, 11, 10, 31);
  const timber = crop(2, 4, 9, 11, 18), axle = crop(2, 2, 19, 21, 23);
  const rope = crop(1, 26, 17, 28, 29);
  const x = -.59;
  let previous = ring(x, 0, 0, .93, .93);
  for (const [y, radius, material] of [[.14,.93,dark], [.14,.87,stone], [.6,.87,dark],
    [1.03,.87,stone], [1.03,.97,dark], [1.24,.97,lip], [1.24,.68,lip], [.03,.68,inside]]) {
    const next = ring(x, y, 0, radius, radius);
    course(face, previous, next, material);
    previous = next;
  }
  cap(face, previous, inside);
  for (const sign of [-1, 1]) {
    const u = sign * 1.78;
    beam([u, 0, 0], [u, 5.32, 0], .37, .44, post);
    beam([u, 0, 0], [u, .25, 0], .42, .53, rail);
    beam([u, 3.64, 0], [u * .41, 4.81, 0], .21, .29, timber);
    beam([u, 3.15, -.31], [u, 3.15, .31], .38, .39, rail);
  }
  for (const sign of [-1, 1]) {
    beam([sign * 1.78, 4.9, -.79], [sign * 1.78, 4.9, .79], .4, .36, rail);
    beam([-1.99, 5.22, sign * .63], [1.99, 5.22, sign * .63], .28, .38, timber);
    beam([sign * 1.78, 4.06, 0], [sign * 1.78, 4.78, sign * .62], .22, .17, post);
  }
  beam([-1.96, 4.93, 0], [1.96, 4.93, 0], .28, .32, rail);
  beam([-1.99, 3.15, 0], [1.99, 3.15, 0], .22, .23, axle);
  for (const u of [-.21, .21]) beam([x + u, 3.15, 0], [x + u + .08, 3.15, 0], .5, .5, rail);
  for (let i = 0; i < 4; i++) {
    const u = x - .13 + i * .085;
    beam([u, 3.15, 0], [u + .085, 3.15, 0], .38, .38, rope);
  }
  beam([x, .03, .19], [x, 3.18, .19], .083, .083, rope);
  beam([1.51, 3.15, 0], [1.51, 2.67, .57], .13, .13, timber);
  beam([1.43, 2.67, .57], [1.95, 2.67, .57], .14, .14, axle);
}

// Taper the leaf masses with different swatches for the sunlit tips and shade.
// The edge below eye level remains inside the two cells blocked by the game.
function oak({ beam, face, crop, seed }) {
  const bark = crop(0, 27, 24, 31, 29), shade = crop(2, 1, 3, 21, 17);
  const mid = crop(0, 10, 0, 32, 16), light = crop(1, 14, 14, 32, 31);
  const top = crop(3, 0, 15, 17, 31);
  const lean = ((seed % 7) - 3) * .064;
  const h = 3.9 + (seed % 5) * .082;
  const trunk = ring(0, .28, 0, .39, .39);
  course(face, ring(0, 0, 0, .84, .84), trunk, bark);
  course(face, trunk, ring(lean, 1.94, 0, .29, .29), bark);
  for (const sign of [-1, 1]) {
    beam([0, .54, 0], [1.32 * sign, .11, 0], .22, .37, bark);
    beam([0, .83, 0], [1.23 * sign, 1.85 + sign * lean, 0], .26, .34, bark);
  }
  let previous = ring(lean, 1.08, 0, .63, .315);
  cap(face, [...previous].reverse(), shade);
  for (const [y, radius, offset, material] of [[1.63,1.63,0,shade], [2.41,1.94,0,mid],
    [h-.77,1.57,lean,light], [h,.67,lean*2,top]]) {
    const next = ring(offset, y, 0, radius, radius / 2);
    course(face, previous, next, material);
    previous = next;
  }
  cap(face, previous, light);
}

function evergreen({ beam, face, crop, seed, x, z }) {
  const bark = crop(0, 13, 21, 20, 28);
  const green = crop(0, 5, 6, 21, 12), tip = crop(1, 9, 18, 19, 30);
  const lean = ((seed % 5) - 2) * .06;
  beam([0, 0, 0], [0, 1.48, 0], .43, .48, bark);
  course(face, ring(0, 0, 0, .64, .64), ring(0, .37, 0, .22, .22), bark);
  const base = ring(0, .83, 0, .67, .67), low = ring(0, 1.3, 0, .94, .94);
  // The conifer at the bend hides the lantern at (30,12) from (26,32).
  // Keep the trunk and footprint, but shorten the two upper courses.
  const scale = x === 28 && z === 22 ? .74 : 1;
  const waist = ring(0, 2.26 * scale, 0, .53, .53), shoulder = ring(0, 2.55 * scale, 0, .78, .78);
  const high = ring(lean, (3.72 + lean) * scale, 0, .28, .28);
  cap(face, [...base].reverse(), green);
  course(face, base, low, green);
  course(face, low, waist, green);
  course(face, waist, shoulder, green);
  course(face, shoulder, high, tip);
  cap(face, high, tip);
}

// The two dry tree silhouettes use different bark and occupy one or two cells.
function snag({ beam, face, crop, id, seed }) {
  const wide = id === 64, w = wide ? 1.92 : .94;
  const wood = wide ? crop(0, 29, 1, 32, 22) : crop(0, 12, 4, 19, 26);
  const branch = wide ? crop(2, 0, 11, 5, 17) : crop(1, 13, 11, 17, 30);
  const lean = ((seed % 7) - 3) * .052, turn = seed % 2 ? 1 : -1;
  const base = ring(0, .38, 0, .32, .32);
  course(face, ring(0, 0, 0, .77, .77), base, wood);
  course(face, base, ring(lean, 2.21, 0, .19, .19), wood);
  beam([lean, 2, 0], [-lean, 3.32, 0], .24, .26, wood);
  beam([-lean, 3.2, 0], [.45 * turn, 3.92, 0], .11, .13, branch);
  for (const sign of [-1, 1]) {
    const x = w * sign, y = 2.43 + sign * .38 * turn;
    beam([0, y - .87, 0], [x * .63, y, 0], .19, .23, wood);
    beam([x * .59, y - .05, 0], [x * .95, y + .09, 0], .11, .14, branch);
    beam([x * .57, y - .06, 0], [x * .68, y + .69, 0], .093, .12, branch);
    beam([0, 1.56, 0], [0, 2.22, sign * .76], .15, .16, wood);
    beam([0, 2.17, sign * .72], [0, 2.71 + lean, sign * .86], .092, .106, branch);
  }
}

function cypress({ face, crop }) {
  const green = crop(0, 8, 0, 24, 19), tip = crop(1, 10, 20, 22, 31);
  const base = ring(0, 0, 0, .6, .6), low = ring(0, 1.05, 0, .84, .84);
  const waist = ring(0, 2.08, 0, .67, .67), high = ring(0, 3.17, 0, .12, .12);
  course(face, base, low, green);
  course(face, low, waist, green);
  course(face, waist, high, tip);
  cap(face, high, tip);
}

function planter({ face, crop }) {
  const stone = crop(0, 4, 14, 27, 24), shaft = crop(0, 6, 0, 25, 12);
  const leaves = crop(1, 5, 8, 24, 27);
  let previous = ring(0, 0, 0, .82, .82);
  for (const [y, radius, material] of [[.28,.82,stone], [.37,.61,stone],
    [1.78,.61,shaft], [1.86,.76,stone], [2.03,.76,stone], [2.7,.92,leaves], [3.58,.57,leaves]]) {
    const next = ring(0, y, 0, radius, radius);
    course(face, previous, next, material);
    previous = next;
  }
  cap(face, previous, leaves);
}

function hay({ beam, face, crop, fork }) {
  const straw = crop(0, 7, 0, 31, 21), shadow = crop(2, 0, 0, 27, 20);
  const base = ring(0, 0, 0, 1.9, .95), mid = ring(.12, 1.22, 0, 1.57, .785);
  const high = ring(.22, 2.56, 0, .83, .415), top = ring(.17, 3.14, 0, .26, .13);
  course(face, base, mid, shadow);
  course(face, mid, high, straw);
  course(face, high, top, straw);
  cap(face, top, straw);
  if (!fork) return;
  const handle = crop(1, 9, 9, 11, 10), metal = crop(1, 17, 24, 18, 28);
  beam([-1.91, 3.67, .65], [-.72, 1.97, .65], .093, .093, handle);
  beam([-.97, 1.82, .65], [-.47, 2.15, .65], .11, .13, metal);
  for (const i of [-1, 0, 1]) {
    const x = -.72 + i * .21, y = 1.99 + i * .14;
    beam([x, y, .65], [x + .43, y - .61, .65], .07, .08, metal);
  }
}

// Outside_B 617 is a blocked prop, not an actual fall or transfer tile.
function burrow({ face, crop }) {
  const rim = crop(0, 6, 10, 23, 13), interior = crop(0, 9, 15, 23, 23);
  const lip = ring(0, .34, 0, .75, .75), throat = ring(0, .27, 0, .57, .57);
  const floor = ring(0, .02, 0, .49, .49);
  course(face, ring(0, 0, 0, .97, .97), lip, rim);
  course(face, lip, throat, rim);
  course(face, throat, floor, interior);
  cap(face, floor, interior);
}

function hollowLog({ face, beam, crop }) {
  const wood = crop(0, 8, 10, 17, 17), cut = crop(0, 9, 9, 15, 13);
  const dark = crop(0, 19, 19, 24, 23);
  const end = (x, r) => ring(0, x, 0, r, r).map(([z, u, y]) => [u, .54+y, z]);
  const left = end(-.89, .54), right = end(.94, .54);
  course(face, left, right, wood);
  course(face, right, end(.94, .36), cut);
  course(face, end(.94, .36), end(.69, .36), dark);
  cap(face, end(.69, .36), dark);
  cap(face, left.reverse(), cut);
  beam([-.42,.61,0], [-.42,.97,.72], .28, .26, wood);
}

function heap({ face, crop }) {
  const soil = crop(0, 6, 13, 26, 25);
  for (const [x, y, z, r] of [[-.43,0,.39,.52],[.42,0,.36,.53],[0,0,-.37,.59],[0,.49,0,.57]]) {
    const base = ring(x, y, z, r, r), top = ring(x, y+r*1.35, z, r*.52, r*.52);
    course(face, base, top, soil);
    cap(face, top, soil);
  }
}

// Outside_B 796. Keep the thin, scattered limbs in the transparent
// drawing. The ribs and skull rise above the grass, below e38/e41.
function remains({ beam, crop, face }) {
  face([[-.97,.018,-.97],[-.97,.018,.97],[.97,.018,.97],[.97,.018,-.97]],
    crop(0,0,0,32,32), true);
  const bone = crop(0,17,18,22,22), shadow = crop(0,15,23,19,26);
  const x = .27, z = .36;
  const jaw = ring(x,0,z,.23,.22);
  const brow = ring(x,.25,z,.31,.29);
  const crown = ring(x,.43,z,.2,.17);
  course(face, jaw, brow, shadow);
  course(face, brow, crown, bone);
  cap(face, crown, bone);
  beam([x,.04,z+.26],[x,.32,z+.26],.36,.1,n => n[2] === 1 ? crop(0,15,20,26,29) : bone);
  beam([-.24,.08,-.48],[-.24,.08,.07],.11,.13,bone);
  for (const dz of [-.39,-.22,-.05]) for (const side of [-1,1])
    beam([-.24,.18,dz],[-.24+side*.31,.05,dz],.074,.085,bone);
}

// Tiles 102 and 103 show two tubs in front of a trough, one set full
// of straw and one empty. The two sprites are independent single cells. Keep the
// central glints of e39/e40 above the rims and forward of the straw.
function tubs({ beam, face, crop, id }) {
  const full = id === 102;
  const wood = crop(0,4,26,10,30), rim = crop(0,6,13,22,15);
  const inside = crop(0,6,5,24,11), hoop = crop(0,7,15,20,17);
  beam([-.86,.32,-.51],[.86,.32,-.51],.64,.79,n => n[1] > .9 ? inside : wood);
  for (const sign of [-1,1]) {
    const x = sign*.47;
    const foot = ring(x,0,.49,.33,.33);
    const middle = ring(x,.52,.49,.45,.44);
    const top = ring(x,.72,.49,.43,.42);
    course(face,foot,middle,wood);
    course(face,middle,top,hoop);
    cap(face,top,inside);
    beam([-.9,.745,-.51+sign*.4],[.9,.745,-.51+sign*.4],.25,.12,rim);
    beam([sign*.81,.745,-.85],[sign*.81,.745,-.17],.13,.25,rim);
  }
  if (full) {
    const straw = ring(0,.94,-.51,.63,.24);
    course(face,ring(0,.64,-.51,.76,.34),straw,inside);
    cap(face,straw,inside);
  }
}

function cabbage({ face, crop }) {
  const low = ring(0,0,0,.46,.49), mid = ring(0,.52,0,.81,.76);
  const top = ring(-.04,1.15,.06,.47,.46);
  course(face,low,mid,crop(0,5,21,24,26));
  course(face,mid,top,crop(0,5,13,24,22));
  cap(face,top,crop(0,8,10,20,16));
}
