import { bridge, brokenSpan, marketGate, marketStall, streetDetails } from './bridge.mjs';
import { alley, forge, gallery, lampSites, scaffolds } from './city.mjs';
import { fogPark } from './fog-park.mjs';
import { sewerLanding, tavern } from './lower-street.mjs';

// Fixed scenery for the two City_TileB streets. Coordinates below are in half tiles (blocks).
// Keep the event frame in atlas 2. Sample the painted side, planks and canvas separately.
export function wagon(frame, frames, picture, quads) {
  const { ev } = frame;
  // x, floor, z, length, width, end-on. The eastern row has just two cells up to the map edge.
  const layout = {
    2: [183, 0, 42, 5.9, 3.8], 25: [189, 0, 37, 5.9, 1.94],
    // On the raised landing, between the passable approach at row 22 and chest 11 at row 25.
    4: [189, 4, 48, 3.94, 1.94, true],
    29: [202, 0, 37, 3.94, 1.94], 31: [202, 0, 42, 3.94, 3.7],
    30: [202, 0, 47, 3.94, 3.7, true], 32: [202, 0, 51, 3.94, 1.94],
  }[ev.id];
  if (!layout) return false;
  const [x, y, z, length, width, end] = layout;
  const dx = (end ? width : length) / 2, dz = (end ? length : width) / 2;
  const height = length * 0.96;
  // The east and west frames include a transparent 48 px margin and a 16 px shaft.
  const side = end ? frames.find(f => f.ev.id === 2) : frame;
  const front = end ? frame : frames.find(f => f.ev.id === 30);
  if (!side || !front) return false;
  const left = side.ax + (side.g.direction === 4 ? 16 : 0);
  const body = [left, side.ay + 48, left + 96, side.ay + 144];
  // Both wheel sets share a world axis. Opposite face tangents run in opposite directions.
  const reverse = [body[2], body[1], body[0], body[3]];
  const panel = [front.ax + 27, front.ay, front.ax + 85, front.ay + 107];
  const wood = [left + 26, side.ay + 110, left + 69, side.ay + 116];
  const canvas = [left, side.ay + 50, left + 96, side.ay + 78];
  const up = [0, 1, 0];
  const face = (...args) => quads.push({ ...picture(...args, 2), detail: true });
  const sill = height * 0.27;
  // Recessed chassis behind the cutouts in the side art.
  const insetX = dx * (end ? 0.70 : 0.90), insetZ = dz * (end ? 0.90 : 0.70);
  for (const sign of [-1, 1]) {
    const wheels = sign === 1 ? body : reverse;
    const east = [sign, 0, 0], south = [0, 0, sign];
    face([x, y + height * 0.10, z + sign * insetZ], east, up, south, 2 * insetX, height * 0.17, wood);
    face([x + sign * insetX, y + height * 0.10, z], [0, 0, -sign], up, east, 2 * insetZ, height * 0.17, wood);
    face([x, y + (end ? sill : 0), z + sign * dz], east, up, south, dx * 2,
      end ? height - sill : height * 0.91, end ? panel : wheels);
    face([x + sign * dx, y + (end ? 0 : sill), z], [0, 0, -sign], up, east, dz * 2,
      end ? height * 0.91 : height - sill, end ? wheels : panel);
  }
  // picture() takes the centre of the bottom edge, not the centre of the quad.
  // Three spans follow the curved canopy on the end panel, turning with the wagon.
  const along = end ? [0, 0, -1] : [1, 0, 0];
  const across = end ? [-1, 0, 0] : [0, 0, -1];
  const half = width / 2;
  for (const [a, b, ha, hb] of [[-1, -.62, .91, 1], [-.62, .62, 1, 1], [.62, 1, 1, .91]]) {
    const run = (b - a) * half, rise = (hb - ha) * height;
    const span = Math.hypot(run, rise);
    const slope = [across[0] * run / span, rise / span, across[2] * run / span];
    const normal = [-across[0] * rise / span, run / span, -across[2] * rise / span];
    face([x + across[0] * a * half, y + ha * height, z + across[2] * a * half],
      along, slope, normal, length, span, canvas);
  }
  face([x, y + sill, z + dz], [1, 0, 0], [0, 0, -1], up, dx * 2, dz * 2, wood);
  face([x, y + height * .1, z + insetZ], [1, 0, 0], [0, 0, -1], up, insetX * 2, insetZ * 2, wood);
  return true;
}

// The invisible 336 tiles behind the carts are blockers in the original. VR interpreted them
// as tall buildings. Replace only this yard's stacks with street paving under the wheels.
export function yard(grid, quads, prepare) {
  const ground = quads.find(q => q.c[0] === 193 && q.c[2] === 41 && q.n[1] === 1);
  if (!ground) return quads;
  const cells = new Set();
  for (let z = 18; z <= 25; z++) for (let x = 89; x <= 101; x++) {
    if (grid.tile(x, z, 2) === 336) cells.add(x + z * grid.w);
  }
  const result = quads.filter(q => {
    const x = Math.floor((q.c[0] - q.n[0] * 0.1) / 2);
    const z = Math.floor((q.c[2] - q.n[2] * 0.1) / 2);
    return !cells.has(x + z * grid.w);
  });
  for (const cell of cells) {
    const x = cell % grid.w, z = Math.floor(cell / grid.w);
    const paving = ground.p.map(([u, v, w]) => [u + 2 * x - 192, v, w + 2 * z - 40]);
    result.push(prepare({ ...ground, p: paving }));
    // The wagon cores hide the floor block faces. Keep the paving visible between the wheels.
    result.push(prepare({ ...ground, solid: false, detail: true, decal: true,
      p: paving.map(([u, v, w]) => [u, v + 0.02, w]) }));
  }
  return result;
}

// Give the passable upper-layer shop fronts a lintel above head level and narrow end posts.
// Their texture stays on the VR box. None of the posts take a full block out of the street.
export function street(mapId, grid, input, picture, prepare, art) {
  let quads = mapId === 6 ? fogPark(grid, input, picture, prepare) : marketGate(grid, input, picture, prepare);
  if (mapId === 2) {
    quads = bridge(grid, quads, picture, prepare);
    marketStall(grid, quads, picture, prepare);
  }
  if (mapId === 5) {
    quads = yard(grid, quads, prepare);
    quads = alley(grid, quads, prepare);
    quads = scaffolds(grid, quads, picture, prepare);
    quads = streetDetails(grid, quads, picture, prepare);
    quads = forge(grid, quads, picture, prepare, art);
    quads = tavern(grid, quads, picture, prepare);
  }
  const detail = (...args) => quads.push(prepare({ ...picture(...args, 0), decal: true, detail: true }));
  const post = (x, z, y, h, width, tex) => {
    for (const sign of [-1, 1]) {
      detail([x, y, z + sign * width / 2], [sign, 0, 0], [0, 1, 0], [0, 0, sign], width, h, tex);
      detail([x + sign * width / 2, y, z], [0, 0, -sign], [0, 1, 0], [sign, 0, 0], width, h, tex);
    }
  };
  const spans = mapId === 6 ? [] : mapId === 2 ? [[57, 60, 58, 1], [61, 61, 60, 1]]
    : [[19, 20, 36, 1], [18, 18, 38, 1], [43, 48, 10, 3], [43, 48, 24, 3]];
  for (const [left, right, row, lift] of spans) {
    const group = quads.filter(q => !q.solid && !q.detail && q.c[0] > left * 2 && q.c[0] < right * 2 + 2
      && q.c[2] > row * 2 && q.c[2] < row * 2 + 2 && q.n[1] === 0);
    if (!group.length) continue;
    if (lift === 3 && gallery(grid, group, row, quads, picture, prepare)) {
      quads = quads.filter(q => !group.includes(q));
      continue;
    }
    for (const q of group) {
      for (const p of q.p) p[1] += lift;
      prepare(q).decal = true;
    }
    const [u, v] = (group.find(q => q.n[2] === 1) ?? group[0]).uv[0];
    const trim = lift === 3 ? [u + 6, v + 22, u + 20, v + 30] : [u + 2, v + 2, u + 5, v + 28];
    for (const x of [left * 2 + 0.2, right * 2 + 1.8]) post(x, row * 2 + 1, 0, 3.1, 0.4, trim);
    detail([left + right + 1, 3, row * 2 + 2], [1, 0, 0], [0, 0, -1], [0, 1, 0],
      (right - left + 1) * 2, 2, trim);
  }

  // City_TileB lamps and the stone-footed VXTileB lamps in the fog park.
  const park = mapId === 6;
  const removed = new Set();
  const sites = mapId === 5 ? lampSites(grid, quads, prepare, removed) : new Map();
  for (let z = 2; z < grid.h; z++) for (let x = 0; x < grid.w; x++) {
    const id = grid.tile(x, z, 2);
    if (park ? id !== 100 : id !== 126 && id !== 127) continue;
    if (grid.tile(x, z - 1, 2) !== id - 8 || grid.tile(x, z - 2, 2) !== id - 16) continue;
    const X = 2 * x + 1, Z = 2 * z + 1;
    const stack = quads.filter(q => !q.solid && !q.detail && q.c[0] === X && q.c[2] === Z);
    const site = sites.get(x + z * grid.w);
    const front = site ?? stack.filter(q => q.n[2] === 1).sort((a, b) => a.c[1] - b.c[1]);
    if (!site && (stack.length !== 6 || front.length !== 3 || !front.every((q, i) =>
      q.c[1] === front[0].c[1] + 2 * i && stack.some(r => r.n[0] === 1 && r.c[1] === q.c[1])))) continue;
    for (const q of stack) removed.add(q);
    const tex = (row, l, t, r, b) => {
      const [u, v] = front[row].uv[0].map(Math.round);
      return [u + l, v + t, u + r, v + b];
    };
    const iron = park ? tex(1, 13, 5, 19, 30) : tex(1, 15, 11, 17, 26);
    const rim = park ? tex(0, 12, 12, 20, 15) : tex(0, 13, 14, 19, 19);
    const base = park ? tex(0, 5, 23, 27, 31) : tex(0, 11, 24, 21, 28);
    const glass = park ? tex(2, 8, 17, 24, 23) : tex(2, 12, 10, 20, 18);
    const roof = park ? tex(2, 9, 8, 23, 16) : tex(2, 10, 5, 22, 10);
    const floor = Math.round(front[0].c[1] - 1);
    // Closed sections. Single-sided faces keep adjacent caps from fighting each other.
    const box = (cx, bottom, top, width, depth, material) => {
      const face = (pos, right, up, normal, w, h) => quads.push(prepare({
        ...picture(pos, right, up, normal, w, h, material, 0), both: false, decal: true, detail: true,
        lampGain: park && material === glass ? 2.4 : 1, lit: material === glass && normal[1] === 0,
      }));
      const y = floor + bottom, h = top - bottom;
      for (const sign of [-1, 1]) {
        face([cx, y, Z + sign * depth / 2], [sign, 0, 0], [0, 1, 0], [0, 0, sign], width, h);
        face([cx + sign * width / 2, y, Z], [0, 0, -sign], [0, 1, 0], [sign, 0, 0], depth, h);
        face([cx, sign > 0 ? floor + top : y, Z + sign * depth / 2],
          [1, 0, 0], [0, 0, -sign], [0, sign, 0], width, depth);
      }
    };
    const section = (lo, hi, size, material) => box(X, lo, hi, size, size, material);
    section(front[0].c[1] - 1 - floor, .32, park ? 1.28 : .68, base);
    section(.32, .94, park ? .58 : .42, rim);
    section(.94, 1.08, park ? .65 : .48, base);
    section(1.08, 4.12, park ? .36 : .23, iron);
    section(4.12, 4.31, park ? .55 : .34, rim);
    const lantern = (cx, y, scale) => {
      const band = (lo, hi, size, material) =>
        box(cx, y + lo * scale, y + hi * scale, size * scale, size * scale, material);
      band(0, .16, .54, rim);
      band(.16, .78, .52, glass);
      band(.78, .94, .7, roof);
      band(.94, 1.08, .48, roof);
      band(1.08, 1.23, .22, iron);
    };
    lantern(X, 4.31, park ? 1.32 : 1);
    if (id === 127) {
      box(X, 3.51, 3.66, 1.82, .15, iron);
      for (const sign of [-1, 1]) lantern(X + sign * .72, 3.66, 1);
    }
  }
  const out = quads.filter(q => !removed.has(q));
  if (mapId === 5) sewerLanding(grid, out, prepare);
  return mapId === 5 ? brokenSpan(grid, out, picture, prepare, art) : out;
}

// Solid cores inside painted scenery. Do not let the face sampler pull their outsides into
// nearby walls, or seal the arches above the walkable street.
export function streetCores(grid, fill) {
  for (const [x, z, height] of [[84, 55, 12], [85, 55, 12], [97, 54, 8], [100, 54, 8],
    [101, 54, 8], [96, 59, 8], [96, 65, 8]]) {
    if (grid.anyPassable(x, z)) continue;
    const floor = z === 55 ? 0 : -4;
    fill(x * 2, z * 2, 2, 2, floor, floor + height);
  }
  fill(188, 46, 2, 4, 4, 7);
  fill(180, 40, 6, 4, 0, 4);
  fill(186, 36, 6, 2, 0, 4);
  for (const [z, depth] of [[36, 2], [40, 4], [46, 4], [50, 2]]) fill(200, z, 4, depth, 0, 3);
}

// 4/e18. The two crossed pictures in the alley carry a baked black interior.
// Keep their parapet, build a barrel vault and leave the full path open under it.
export function passage(grid, quads, prepare) {
  if (grid.w !== 80 || grid.h !== 30 || ![718, 726, 734].every((t, i) => grid.tile(65, i+9, 2) === t)) return quads;
  const stack = quads.filter(q => !q.solid && q.atlas === 0 && q.c[0] === 131 && q.c[2] === 23);
  const cap = stack.find(q => q.n[2] === 1 && q.c[1] === 4.75);
  const stone = quads.find(q => q.solid && q.c[0] === 129 && q.c[1] === 3 && q.c[2] === 24);
  const paving = quads.find(q => q.solid && q.c[0] === 131 && q.c[1] === 0 && q.c[2] === 25);
  if (stack.length !== 6 || !cap || !stone || !paving) return quads;
  const out = quads.filter(q => !stack.includes(q));
  southRoad(out);
  const add = (p, n, uv, extra = {}) => out.push(prepare({
    p, n, uv, atlas: 0, solid: false, detail: true, decal: true, both: false, ...extra
  }));
  const front = (l, r, low, high, z, uv, extra) =>
    add([[l,high,z],[l,low,z],[r,low,z],[r,high,z]], [0,0,1], uv, extra);
  const [u,v] = stone.uv[0];
  const trim = [[u+2,v+1],[u+2,v+14],[u+10,v+14],[u+10,v+1]];
  front(130,132,4,6,24,cap.uv);
  const rise = x => 2.45 + Math.sqrt(Math.max(0, 1 - (131-x)**2));
  for (let i=0; i<10; i++) {
    const l=130+i/5, r=130+(i+1)/5, a=rise(l), b=rise(r);
    const uv = trim.map(([s,t]) => [s+(i%3)*10,t]);
    add([[l,4,24],[l,a,24],[r,b,24],[r,4,24]], [0,0,1], uv);
    const slope = (b-a)*5, length = Math.hypot(slope,1);
    for (let z=20; z<24; z++) {
      add([[l,a,z+1],[l,a,z],[r,b,z],[r,b,z+1]], [slope/length,-1/length,0], uv);
    }
  }
  // Narrow borders visibly continue the paving from the street to the transfer.
  for (let z=18; z<28; z+=2) {
    for (const x of [130.02,131.80]) {
      add([[x,0.015,z],[x,0.015,z+2],[x+0.18,0.015,z+2],[x+0.18,0.015,z]], [0,1,0], trim);
    }
  }
  // The neighbouring roof art starts at street level. Continue the shadowed
  // masonry around the bend, behind the exit, instead of exposing the roof.
  for (let x=128; x<134; x+=2) {
    for (let y=0; y<4; y+=2) front(x,x+2,y,y+2,18.02,stone.uv,{lampGain:0.62});
    front(x,x+2,4,6,18.02,cap.uv);
  }
  // One recessed lantern behind the trigger. Its glass borrows the warm paving swatch.
  const [s,t] = paving.uv[0];
  const glass = [[s+4,t+5],[s+4,t+10],[s+9,t+10],[s+9,t+5]];
  front(130.72,131.28,1.96,2.88,18.05,stone.uv);
  front(130.93,131.07,2.88,3.98,18.05,trim);
  front(130.82,131.18,2.10,2.73,18.08,glass,{lit:true,lampGain:1.55});
  front(130.97,131.03,2.10,2.73,18.11,trim);
  return out;
}

// Upper Lutwidge. The bracket tile is drawn one row above its walkable
// cell. Its left/right variant determines which wall carries the lamp.
export function wallLanterns(grid, quads, { beam, post }) {
  const removed = new Set();
  for (const front of quads) {
    if (front.solid || front.detail || front.atlas !== 0 || !front.both || front.n[2] !== 1) continue;
    const [x, y, z] = front.c;
    if (y !== 3 || x % 2 !== 1 || z % 2 !== 1 || z < 3) continue;
    const i = (x - 1) / 2, j = (z - 1) / 2;
    const tile = grid.tile(i, j - 1, 2);
    if ((tile !== 213 && tile !== 214) || !grid.anyPassable(i, j)) continue;
    const side = tile === 213 ? 1 : -1;
    const wall = x + side;
    if (!quads.some(q => q.solid && q.n[0] === -side && q.c[0] === wall &&
        q.c[1] === y && q.c[2] === z)) continue;
    const pair = quads.filter(q => !q.solid && !q.detail && q.atlas === 0 && q.both &&
      q.c[0] === x && q.c[1] === y && q.c[2] === z);
    const cross = pair.find(q => q.n[0] === 1);
    if (pair.length !== 2 || !cross || front.uv.some(([u,v], k) =>
        u !== cross.uv[k][0] || v !== cross.uv[k][1])) continue;
    removed.add(front);
    removed.add(cross);
    const [u,v] = front.uv[0].map(Math.round);
    const crop = (l,t,r,b) => side < 0 ? [u+l,v+t,u+r,v+b] : [u+32-r,v+t,u+32-l,v+b];
    const iron = crop(0, 5, 3, 23), rim = crop(15, 13, 22, 16);
    const glass = crop(14, 17, 23, 20);
    const lamp = x - side * .15;
    post(wall - side * .05, z, 2.56, 3.75, .13, .22, iron);
    beam([wall, 3.54, z], [lamp, 3.54, z], .13, .14, iron);
    beam([wall, 2.85, z], [x + side * .32, 3.54, z], .09, .09, iron);
    post(lamp, z, 3.22, 3.59, .13, .13, iron);
    post(lamp, z, 3.1, 3.26, .6, .6, rim);
    post(lamp, z, 2.67, 3.1, .44, .44, glass);
    post(lamp, z, 2.56, 2.67, .49, .49, iron);
  }
  return quads.filter(q => !removed.has(q));
}

// Map 4, road south. VR stacked horizontal strips of the building art
// vertically here (including shingles at ankle height). Reuse intact
// courses from the opposite gallery. Leave its doors and this road's
// collision, cap faces and any incomplete stacks alone.
export function southRoad(quads) {
  const walls = new Map(quads.filter(q => q.solid && q.atlas === 0 && !q.n[1])
    .map(q => [q.c.join(), q]));
  const texture = (x,y,z) => walls.get([x,y,z].join())?.uv;
  const ashlar = texture(116,9,45);
  const roof = texture(116,1,45);
  const plinth = [texture(135,1,26),texture(139,1,26)];
  const gallery = Array.from({length:6}, (_, i) =>
    [texture(135+i*2,5,26), texture(135+i*2,7,26)]);
  if (![ashlar, roof, ...plinth, ...gallery.flat()].every(Boolean)) return;
  for (const q of walls.values()) {
    const [x,y,z] = q.c;
    if (z < 38 || z >= 58 || x < 104 || x > 136 ||
        !(q.n[2] === -1 || q.n[0] !== 0)) continue;
    if (![1,3,5,7,9,11].every(h => texture(x,h,z))) continue;
    // Unroll each side towards the right as seen from the road.
    const col = Math.floor((q.n[0] ? -q.n[0]*z : -x)/2);
    const bay = (col % 6 + 6) % 6;
    const courses = [plinth[bay % 2], ashlar, ...gallery[bay], roof, roof];
    q.uv = courses[(y-1)/2] ?? q.uv;
  }
}
