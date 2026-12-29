import { beamBuilder } from './city.mjs';

const face = (quads, x, y, z) => quads.find(q => q.solid && q.atlas === 0 &&
  q.c[0] === x && q.c[1] === y && q.c[2] === z);
const crop = (q, l = 0, t = 0, r = 32, b = 32) => {
  const [u, v] = q.uv[0].map(Math.round);
  return [u + l, v + t, u + r, v + b];
};

// The high blank wall and low returns at the Library landing are VR filler.
// Continue the adjoining masonry and dress the end of the parapet at (66,25).
export function bridge(grid, input, picture, prepare) {
  if (grid.w !== 75 || grid.h !== 65 || grid.tile(66, 25, 2) !== 736 ||
      grid.tile(65, 26, 2) !== 754 || grid.anyPassable(66, 25)) return input;
  const ashlar = face(input, 67, 3, 52), stone = face(input, 129, 1, 92);
  const window = face(input, 123, 1, 92), coping = face(input, 61, 5, 110);
  const end = input.filter(q => !q.solid && q.c[0] === 133 && q.c[1] === 1 && q.c[2] === 51);
  if (!ashlar || !stone || !window || !coping || end.length !== 2 ||
      !end.some(q => q.n[0] === 1) || !end.some(q => q.n[2] === 1)) return input;
  const quads = input.filter(q => !end.includes(q));
  const beam = beamBuilder(quads, picture, prepare);
  const rock = crop(stone), trim = crop(coping, 1, 10, 31, 19);
  const pier = (x, z, lo, hi, w, d, uv) => beam([x, lo, z], [x, hi, z], w, d, uv);
  for (const q of quads) {
    if (!q.solid || q.n[1] !== 0) continue;
    const [x, y, z] = q.c;
    const south = q.n[2] === -1 && z === 52 && x >= 85 && x <= 145;
    const landing = x === 146 && z >= 45 && z <= 51 || (x === 140 || x === 142) && (z === 53 || z === 55)
      || x === 141 && z === 56;
    // The facing of the straight descent to e60 repeats a side view of steps.
    const descent = (x === 62 || x === 64) && z >= 51 && z < 90 || z === 90 && (x === 61 || x === 65);
    if (!south && !landing && !descent) continue;
    const light = south && y === 7 && x < 132 && (x - 87) % 8 === 0;
    q.uv = (light ? window : y === 1 || y === 11 ? stone : ashlar).uv;
  }
  for (let x = 84; x < 132; x += 8) {
    for (const y of [0, 10]) pier(x + 4, 51.93, y + .52, y + .82, 8, .2, trim);
    for (let y = 0; y < 12; y += 2) pier(x + .52, 51.85, y, y + 2, .98, .38, rock);
    for (const y of [0, 3.74, 10.42]) pier(x + .52, 51.8, y, y + .42, 1.21, .49, trim);
    pier(x + 3, 51.84, 5.86, 6.08, 2.29, .39, trim);
  }
  // No new collision: all six sides fit inside the original blocked tile.
  for (const [lo, hi, width, uv] of [[0,.43,1.98,trim], [.43,2.31,1.71,rock],
    [2.31,4.1,1.71,rock], [4.1,4.48,1.98,trim], [4.48,4.79,1.63,rock]]) {
    pier(133, 51, lo, hi, width, width, uv);
  }
  // The door drawn during e60 is four blocks high. Leave both its sides and
  // the forced step to row 45 clear, including on the repeat visit with I47.
  if (grid.anyPassable(31, 44) && grid.tile(30, 44, 2) === 752 && grid.tile(32, 44, 2) === 755) {
    pier(63, 89, 4.02, 4.42, 2.1, 2.1, trim);
    pier(63, 89, 4.42, 6.42, 2, 2, rock);
    pier(63, 89, 6.42, 6.73, 2.2, 2.21, trim);
    // The chase runs through a two-block-wide slot. Tie the tall walls
    // above the actors, keeping the view from e58 to Holmes (e20) open.
    for (const [z, spring] of [[57, 6.3], [65, 5.2], [79, 5.2], [85, 6.3]]) {
      for (const side of [-1, 1]) {
        const x = 63 + side;
        pier(x, z, spring - .43, spring, .46, .74, trim);
        beam([x, spring - .05, z], [63, spring + .84, z], .36, .62, rock);
      }
      pier(63, z, spring + .52, spring + 1.16, .43, .71, trim);
    }
  }
  return quads;
}

// Join the arches in the two shopping streets. The image standing in
// the next cell includes a black throat. Keep the actual path through e43 open.
export function marketGate(grid, input, picture, prepare) {
  const shop = grid.w === 75 && grid.h === 65;
  if (!shop && (grid.w !== 102 || grid.h !== 72)) return input;
  const X = shop ? 63 : 41, Z = shop ? 110 : 46;
  if (![710, 718, 726, 734].every((id, i) => grid.tile((X-1)/2, Z/2 - 4 + i, 2) === id)) return input;
  const stack = input.filter(q => !q.solid && q.atlas === 0 && q.c[0] === X && q.c[2] === Z+1);
  const stone = shop ? face(input, 129, 1, 92) : face(input, 109, 1, 94);
  const iron = face(input, X-2, 1, Z);
  const courses = [7, 9].map(y => stack.find(q => q.n[2] === 1 && q.c[1] === y));
  if (stack.length !== 8 || !courses.every(Boolean) || !stone || !iron) return input;
  const quads = input.filter(q => !stack.includes(q));
  const beam = beamBuilder(quads, picture, prepare);
  const add = (p, n, uv) => quads.push(prepare({ p, n, uv, detail: true, decal: true, atlas: 0, solid: false, both: false }));
  for (const q of quads) {
    const [x, y, z] = q.c;
    if (!q.solid || (z !== Z-3 && z !== Z-1)) continue;
    if (Math.abs(x-X) === 1 && y <= 5) q.uv = stone.uv;
    if (Math.abs(x-X) === 2 && y === 8) q.uv = courses[1].uv;
  }
  // Use the original central courses at the height of the side piers.
  for (const [j, q] of courses.entries()) {
    const low = j ? 6 : 4.5, high = j ? 8 : 6;
    for (const [z, sign] of [[Z, 1], [Z-4, -1]]) {
      const l = X - sign, r = X + sign;
      add([[l,high,z], [l,low,z], [r,low,z], [r,high,z]], [0,0,sign], q.uv);
    }
  }
  for (const z of [Z-4,Z-2]) {
    add([[X-1,8,z], [X-1,8,z+2], [X+1,8,z+2], [X+1,8,z]], [0,1,0], courses[1].uv);
  }
  const height = x => 3.27 + Math.sqrt(Math.max(0, 1 - (x-X) ** 2));
  for (let i = 0; i < 10; i++) {
    const l = X-1 + i / 5, r = X-1 + (i + 1) / 5, a = height(l), b = height(r);
    const [u,v] = stone.uv[0];
    const uv = [[0,0],[0,14],[6,14],[6,0]].map(([s,t]) => [u + s + (i%4)*8, v + 2 + t]);
    add([[l,4.5,Z],[l,a,Z],[r,b,Z],[r,4.5,Z]], [0,0,1], uv);
    add([[r,4.5,Z-4],[r,b,Z-4],[l,a,Z-4],[l,4.5,Z-4]], [0,0,-1], uv);
    const slope = (b - a) * 5;
    for (const z of [Z-4,Z-2]) {
      add([[l,a,z+2],[l,a,z],[r,b,z],[r,b,z+2]], [slope,-1,0], uv);
    }
  }
  if (!shop) return quads;
  // Brackets support the event sprites at y=2. Keep the S14 graphic change.
  const metal = crop(iron, 8, 15, 17, 21);
  for (const x of [61,65]) {
    beam([x,1.26,110.06], [x,2.24,110.06], .25, .17, metal);
    beam([x,1.55,110.08], [x,2.2,110.39], .14, .13, metal);
    beam([x,2.17,110.21], [x,2.38,110.21], .72, .49, metal);
  }
  return quads;
}

// Match the painted counter and joists. No extra plane over Cheshire (2/e46)
// or the interaction at e47. The candle faces are taken from this shop.
export function marketStall(grid, quads, picture, prepare) {
  if (grid.w !== 75 || grid.h !== 65 || grid.tile(25, 54, 2) !== 251 || grid.tile(29, 54, 2) !== 255) return;
  const post = face(quads, 45, 1, 110), rail = face(quads, 51, 1, 110), wick = face(quads, 49, 3, 110);
  if (!post || !rail || !wick) return;
  // A diagonal beam was painted across the middle of this otherwise continuous roof.
  for (const x of [55,57]) {
    const roof = face(quads,x,5,110), donor = face(quads,x-4,5,110);
    if (roof && donor) roof.uv = donor.uv;
  }
  const beam = beamBuilder(quads, picture, prepare);
  const timber = crop(post, 1, 1, 8, 30), edge = crop(rail, 0, 1, 32, 7);
  for (const x of [44.29, 48, 52, 56, 59.71]) {
    beam([x,0,110.09], [x,3.93,110.09], .33, .29, timber);
    for (const sign of [-1,1]) if (x + sign > 44 && x + sign < 60) {
      beam([x,2.97,110.11], [x+sign*.94,3.91,110.11], .21, .22, timber);
    }
  }
  for (let x = 44; x < 60; x += 4) {
    beam([x+2,3.85,110.15], [x+2,4,110.15], 4, .39, edge);
    if (x < 56) beam([x+2,1.63,110.17], [x+2,1.91,110.17], 4, .43, edge);
  }
  for (const x of [46.44, 48.9, 53.06, 55.31]) {
    beam([x,1.91,110.08], [x,2.73,110.08], .11, .13, timber);
    beam([x,2.73,110.12], [x,2.87,110.12], .34, .27, edge);
    const first = quads.length;
    beam([x,2.87,110.08], [x,3.26,110.08], .21, .15, crop(wick, 13, 11, 16, 18));
    for (const q of quads.slice(first)) q.lit = q.n[1] === 0;
  }
}

// Cracks in the streets, including the broken span west of the square. VR
// extruded the black autotile into towers. All 71 cells have pass=false, no pit trigger, no event and no exit.
// The five blocks of SHUT above y=-2 leave three above the road, beyond the hero's step.
export function brokenSpan(grid, input, picture, prepare, art) {
  if (grid.w !== 102 || grid.h !== 72 || grid.tile(56, 46, 2) !== 736) return input;
  const cells = new Set(), heights = new Map();
  const spans = [[46,55,42,46,36],[26,30,40,48,20],[74,75,11,13,4],
    [86,87,10,13,6],[79,79,57,59,3],[62,62,65,66,2]];
  for (const [left,right,top,bottom,count] of spans) {
    const start = cells.size;
    for (let z = top; z <= bottom; z++) for (let x = left; x <= right; x++) {
      const id = grid.tile(x, z, 1);
      if (id >= 3008 && id < 3056 && !grid.anyPassable(x, z)) cells.add(x + z * grid.w);
    }
    if (cells.size - start !== count) return input;
  }
  for (const q of input) if (q.solid && q.n[1] === 1) {
    heights.set(Math.floor(q.c[0]/2) + grid.w*Math.floor(q.c[2]/2), q.c[1]);
  }
  for (const k of cells) if (!heights.has(k)) return input;
  const house = art && grid.tile(26,39,2) === 322 && grid.tile(29,34,2) === 287;
  const course = (x,y) => art(grid.tile(x,39-Math.floor(y/2),2));
  for (let x = 45; x <= 55; x++) if (grid.anyPassable(x,47)) return input;
  const stone = face(input, 109, 1, 94), cap = face(input, 109, 3, 94);
  if (!stone || !cap) return input;
  const quads = [];
  for (const q of input) {
    if (!q.solid) {
      // Two paper-thin painted returns, previously open at the top.
      if (!q.detail && q.c[0] >= 91 && q.c[0] <= 101 && (q.c[2] === 94.02 || q.c[2] === 95.98)) continue;
      quads.push(q);
      continue;
    }
    const x = Math.floor((q.c[0] - q.n[0] * .1) / 2), z = Math.floor((q.c[2] - q.n[2] * .1) / 2);
    if (cells.has(x + z * grid.w)) {
      if (q.n[1] === 1) quads.push(prepare({ ...q, p: q.p.map(([u,,v]) => [u,-2,v]) }));
      continue;
    }
    // Rebuild previously hidden sides in full below. In the smithy street
    // the black stair-step also bled onto the north and east walls.
    if (!q.n[1] && cells.has(x+q.n[0]+(z+q.n[2])*grid.w)) continue;
    if (house && ((q.c[2] === 62 && x >= 26 && x <= 29 && q.n[2] === -1) ||
        (q.c[0] === 60 && z >= 31 && z <= 34 && q.n[0] === 1))) {
      q.uv = course(q.n[0] ? 60-z : 55-x, q.c[1]);
    }
    if (house && q.c[0] === 174 && q.n[0] === -1 && z >= 4 && z <= 9 && q.c[1] <= 7) {
      q.uv = course(26+z%4,q.c[1]);
    }
    if (q.c[0] === 61 && q.c[1] === 1 && q.c[2] === 70) q.uv = stone.uv;
    // The same black texture leaks into the three intact parapet caps.
    if (z === 47 && x >= 50 && x <= 52) {
      if (q.c[1] > 4 && !q.n[1]) continue;
      if (q.n[1] === 1) {
        quads.push(prepare({ ...q, uv: stone.uv, p: q.p.map(([u,,v]) => [u,4,v]) }));
        continue;
      }
      q.uv = stone.uv;
    }
    if ((x === 56 && z >= 46 && z <= 50) || (z === 47 && x >= 53 && x <= 55)) q.uv = stone.uv;
    quads.push(q);
  }
  const beam = beamBuilder(quads, picture, prepare);
  const rock = crop(stone), trim = crop(cap, 1, 11, 31, 19);
  for (let x = 91; x <= 99; x += 2) {
    for (const y of [0, 2]) beam([x,y,95], [x,y+2,95], 2, 2, rock);
  }
  for (let x = 91; x <= 111; x += 2) beam([x,4,95], [x,4.21,95], 2, 2, trim);
  // Dress the inside of the break, including faces formerly hidden by the
  // raised black cells. Stagger the surviving blocks along its outline.
  for (const k of cells) {
    const x = k % grid.w, z = Math.floor(k / grid.w);
    for (const [dx,dz] of [[1,0],[-1,0],[0,1],[0,-1]]) {
      if (cells.has(k + dx + dz * grid.w)) continue;
      const X = 2*x+1+dx, Z = 2*z+1+dz;
      const parapet = z+dz === 47 && x >= 48 && x <= 52;
      const high = parapet ? (x >= 50 ? 4 : 0) : Math.max(0,heights.get(k+dx+dz*grid.w) ?? 0);
      for (let y = -2; y < high; y += 2) {
        const h = Math.min(2,high-y);
        const p = [[-1,h],[-1,0],[1,0],[1,h]].map(([i,j]) => [X-dz*i, y+j, Z+dx*i]);
        const uv = house && y >= 0 && y < 12 && high > 4 ? course(z === 40 && dz === -1 ? x : 26 + (x+z)%4,y) : stone.uv;
        quads.push(prepare({ ...stone, p, uv, n: [-dx,0,-dz] }));
      }
      if (parapet || high >= 3) continue;
      const h = 1.13 + (dx ? .014 : 0) + ((x*11 + z*7 + dx - dz) % 5) * .24;
      const block = (i, lo, hi, w, d, uv) => {
        const u = X - dx*(d/2+.015) + dz*i, v = Z - dz*(d/2+.015) + dx*i;
        beam([u,lo,v], [u,hi,v], dx ? d : w, dx ? w : d, uv);
      };
      block(0, 0, h, 2, .74, rock);
      block(0, h, h+.22, 2, .84, trim);
      if ((x+z+dx)%3) block(.41, h+.22, h+.61, .94, .63, rock);
    }
  }
  return quads;
}

// One road sign and four eaves on map 5 have no freestanding vertical surface
// in the 2D art. The window on the north street belongs above the pavement.
export function streetDetails(grid, input, picture, prepare) {
  if (grid.w !== 102 || grid.h !== 72) return input;
  const quads = [], removed = new Set();
  const beam = beamBuilder(quads, picture, prepare);
  const stack = (x, z, heights) => {
    const group = input.filter(q => !q.solid && !q.detail && q.atlas === 0 &&
      q.c[0] === 2*x+1 && q.c[2] === 2*z+1);
    const art = heights.map(y => group.find(q => q.n[2] === 1 && q.c[1] === y));
    if (group.length !== 2 * heights.length || !art.every(q => q &&
        group.some(r => r.n[0] === 1 && r.c[1] === q.c[1]))) return [];
    for (const q of group) removed.add(q);
    return art;
  };
  if (grid.tile(32,29,2) === 763 && !grid.anyPassable(32,29)) {
    const [sign] = stack(32,29,[1]);
    if (sign) {
      const post = crop(sign,13,22,17,31);
      beam([65,0,59], [65,1.51,59], .25,.25,post);
      for (const dx of [-.62,.62]) beam([65,.88,59], [65+dx,1.49,59], .12,.14,post);
      beam([65,1.42,59], [65,2.18,59], 1.96,.22,crop(sign,0,0,32,13));
      beam([65,2.18,59], [65,2.32,59], 2,.31,crop(sign,0,0,32,3));
    }
  }
  if (grid.tile(42,15,2) === 435 && grid.tile(42,12,2) === 411) {
    const [sill, window, , tiles] = stack(42,16,[3,5,7,9]);
    if (tiles) {
      const roof = crop(tiles,0,18,32,32), wood = crop(sill,0,9,32,15);
      const eave = (x,z,dir,y) => {
        beam([x,y+.97,z], [x+dir*1.86,y,z], .22,1.98,roof);
        beam([x+dir*.89,y-.23,z], [x+dir*.89,y,z], 1.8,1.94,wood);
        for (const edge of [z-.76,z+.76]) {
          beam([x,y-.97,edge], [x+dir*1.26,y-.27,edge], .17,.18,wood);
        }
      };
      eave(84,33,1,5.91);
      beam([84.72,3.69,33], [84.72,5.69,33], 1.45,1.85,crop(window,0,15,32,32));
      beam([84.74,3.32,33], [84.74,3.69,33], 1.59,1.98,wood);
      for (const z of [32.24,33.76]) beam([84,2.48,z],[85.07,3.35,z],.18,.2,wood);
      for (const [x,z,id,dir,heights] of [[9,28,427,1,[3,5]], [12,60,419,1,[3]], [23,33,412,-1,[3]]]) {
        if (grid.tile(x,z,2) !== id || !stack(x,z,heights).length) continue;
        if (x === 9) {
          // The adjacent wall is recessed by one tile here.
          for (const w of [56.24,57.76]) beam([17.87,1,w], [17.87,4.78,w], .29,.29,wood);
        }
        eave(2*x+1-dir,2*z+1,dir,3.91);
      }
    }
  }
  // The end tiles are recessed between solid buildings. Return their artwork
  // to the facade of the recess, clear of the neighbouring walls.
  for (const [x,z,id,y] of [[23,70,160,2],[26,70,163,2],[23,71,168,2],[26,71,171,2],[90,14,207,6]]) {
    if (grid.tile(x,z,2) !== id || grid.anyPassable(x,z)) continue;
    const [panel] = stack(x,z,[y]);
    if (panel) {
      const p = panel.p.map(([u,v]) => [u, v + (z === 70 ? 2 : 0), 2*Math.min(z,70)+.03]);
      quads.push(prepare({ ...panel, p, detail: true, decal: true, both: false }));
    }
  }
  return input.filter(q => !removed.has(q)).concat(quads);
}

// Map 130. The south stay ends inside the cap above a one-block parapet.
// Socket both stays into the existing abutments and tie the two short
// stretches of railing back to the towers, outside all five deck cells.
export function bridgeAnchors({beam, post}, x, stone, trim, iron) {
  post(x, 62, .94, 1.48, .67, .86, stone);
  const west = x < 23;
  post(west ? x - .24 : x, 62, 1.42, 1.88, west ? 1.12 : .81, .97, trim);
  post(x, 10.1, 6.17, 6.93, .69, .36, iron);
  for (const [from, to] of [[10, 17], [55, 62]])
    beam([x, 1.75, from], [x, 1.75, to], .19, .23, stone);
}

// On the west parapet e2 stands between the rail and the road. Pin the
// stay to the outside of the cap so it clears the actor at (8,30).
export function bridgeStay(beam, x, iron) {
  const pin = x < 23 ? x - .66 : x;
  beam([pin, 10, 54], [pin, 1.61, 62], .26, .26, iron);
}
