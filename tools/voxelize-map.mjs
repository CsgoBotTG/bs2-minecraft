// Phase 1b: BLACK SOULS II map -> Minecraft blocks, by voxelizing the VR mod's own 3D scene.
//
//   cd tools && npm install
//   node --import ./lib/register.mjs voxelize-map.mjs 1 44 161 ...   (map ids)
//
// The VR mod builds each map as textured quads (vendor/bs2vr .../mapgen/geometry.js) with every hand-made hint of
// maphints.js applied (side views, stairs, lips, boxes...). Here the same build runs in Node (as export-map.mjs does,
// past its analysis this time) and its scene is cut into blocks of half a tile (1 tile = 1.5 m = 2 blocks):
//  - solid blocks: every column of blocks is filled from each surface facing up down to the next surface under it;
//  - each face of a solid block open to the air shows the VR mod's quad the face lies on (or the nearest one in front
//    of / behind it along the face's normal): its piece of the VR mod's texture atlas;
//  - every quad no face took (pictures standing free, grilles, billboards, bits of wall art off the block grid) is kept
//    as it is, a free quad drawn by the block it stands in (a see-through block without collision if that one is air).
// Output (out/maps/, git-ignored, made from the player's own copy of the game, never shipped):
//  MapNNN.vox (gzip, big-endian; read by the Minecraft mod, dev.bs2mc.map.VoxMap) and MapNNN_vox0.png / _vox1.png
//  (the VR mod's atlases: static tiles, and frame 0 of the animated ones), which the mod puts in its generated pack;
//  and MapNNN.json as export-map.mjs writes it (the mod reads entrances and bonfires from it).
import { clockGears, hiddenWalk, rampHeight } from './lib/clock-tower.mjs';
import { sewer } from './lib/sewer.mjs';
import { riverBoat, riverEdges } from './lib/water.mjs';
import { clockTreads, panelDoor, standingProps, tableware } from './lib/standing-props.mjs';
import { movesOnPage } from './lib/event-route.mjs';
import { underBridge } from './lib/bridge131.mjs';
import { isolation } from './lib/isolation.mjs';
import { canopy } from './lib/canopy.mjs';
import { cottage, cottageInside, roofEdge } from './lib/cottage.mjs';
import { cityArt } from './lib/city.mjs';
import { street, streetCores, wagon, passage } from './lib/lutwidge.mjs';
import { clinic } from './lib/clinic.mjs';
import { plush } from './lib/plush.mjs';
import { lunarSurface } from './lib/lunar.mjs';
import { clockNest } from './lib/clock-nest.mjs';
import { oxward } from './lib/oxward.mjs';
import { regionFor } from './lib/regions/index.mjs';
import { finishArt } from './lib/art/index.mjs';
import { teaParty } from './lib/tea-party.mjs';
import { clockHall } from './lib/clock-hall.mjs';
import { clockwork } from './lib/clockwork.mjs';
import { towerGallery } from './lib/tower-gallery.mjs';
import { clockExterior } from './lib/clock-exterior.mjs';
import { portraitHall } from './lib/portrait-hall.mjs';
import { dorothyFence, dorothyCores } from './lib/dorothy.mjs';
import { nursery, nurseryCores } from './lib/nursery.mjs';
import { wallWalk, isolationWard, wardFittings } from './lib/ward-corridors.mjs';
import { reception, ceramic, wardCeiling, treatmentRooms } from './lib/ward.mjs';
import fs from 'node:fs';
import path from 'node:path';
import zlib from 'node:zlib';
import crypto from 'node:crypto';
import { START_MAPS, WORLD_MAPS } from './lib/start-maps.mjs';
import { fileURLToPath } from 'node:url';
import { createCanvas } from '@napi-rs/canvas';

const SRC = '../vendor/bs2vr/BLACKSOULS_VR/app/src/';
const { initAssets } = await import(SRC + 'assets.js');
const { $data, loadDatabase, loadMap, mapName } = await import(SRC + 'data.js');
const { MapGrid, render2D } = await import(SRC + 'mapmesh.js');
const { T, PAD, SLOT } = await import(SRC + 'mapgen/common.js');
const TS = SLOT - 2 * PAD;          // (a tile: 32 px)
const { buildGeometry } = await import(SRC + 'mapgen/geometry.js');
const { buildMeshes } = await import(SRC + 'mapgen/meshes.js');
const { loadImage } = await import(SRC + 'assets.js');
const { sheetInfo } = await import(SRC + 'sprites.js');
await import('./lib/atlas-fix.mjs');            // (the atlas built right in Node - see there)
const { analyzeMapState, shortDoor } = await import('./lib/mapstate.mjs');
const { scanArrivals, exportMap } = await import('./export-map.mjs');
const { loadScriptData } = await import(SRC + 'scriptdata.js');

const here = path.dirname(fileURLToPath(import.meta.url));
const OUT = path.resolve(process.env.BS2_OUT_DIR || path.join(here, '../out/maps'));
export const VOX_VERSION = 2;
const TILES = path.join(OUT, 'tiles');     // every map's tiles, one picture each, named by their pixels (shared)
const BLOCK = T / 2;                // metres per block: 1 tile = 2 blocks
const NO_TOP = -2147483648;

// Minecraft's directions (Direction ordinal): their normals and a face's corners (unit block), in the order of the mod's
// quads (FaceInfo: top left, bottom left, bottom right, top right as seen from outside) - dev.bs2mc.client.VoxModel
const DIRS = [[0, -1, 0], [0, 1, 0], [0, 0, -1], [0, 0, 1], [-1, 0, 0], [1, 0, 0]];
const CORNERS = [
  [[0, 0, 1], [0, 0, 0], [1, 0, 0], [1, 0, 1]],   // down
  [[0, 1, 0], [0, 1, 1], [1, 1, 1], [1, 1, 0]],   // up
  [[1, 1, 0], [1, 0, 0], [0, 0, 0], [0, 1, 0]],   // north
  [[0, 1, 1], [0, 0, 1], [1, 0, 1], [1, 1, 1]],   // south
  [[0, 1, 0], [0, 0, 0], [0, 0, 1], [0, 1, 1]],   // west
  [[1, 1, 1], [1, 0, 1], [1, 0, 0], [1, 1, 0]],   // east
];
const sub = (a, b) => [a[0] - b[0], a[1] - b[1], a[2] - b[2]];
const dot = (a, b) => a[0] * b[0] + a[1] * b[1] + a[2] * b[2];
const cross = (a, b) => [a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]];

// ---------------------------------------------------------------------------
// The VR mod's scene as quads, in blocks: {p: 4 corners (TL, BL, BR, TR from the front), uv: 4 atlas pixel coords,
// n: unit normal, atlas: 0 static / 1 animated, solid: from the static/animated buffers (faces of the world, not pictures)}
function sceneQuads(M) {
  const atlases = [M.staticAtlas, M.animAtlas];
  const quads = [];
  const take = (buf, atlas, solid, billboard) => {
    const A = atlases[atlas];
    for (let q = 0; q < buf.n / 4; q++) {
      const p = [], uv = [];
      for (let k = 0; k < 4; k++) {
        const i = q * 4 + k;
        p.push([buf.pos[3 * i], buf.pos[3 * i + 1], buf.pos[3 * i + 2]]);
        uv.push([buf.uv[2 * i] * A.W, (1 - buf.uv[2 * i + 1]) * A.H]);
      }
      const n = [buf.nrm[12 * q], buf.nrm[12 * q + 1], buf.nrm[12 * q + 2]];
      if (billboard) {
        // a picture turning to the viewer: stood as a cross of two fixed planes through its centre (x along the
        // first, the second north-south), both seen from either side
        const c = [buf.center[12 * q], buf.center[12 * q + 1], buf.center[12 * q + 2]];
        const ew = p.map(v => [c[0] + v[0], v[1], c[2]]);
        const ns = p.map(v => [c[0], v[1], c[2] - v[0]]);
        quads.push({ p: ew.map(scale), standee: true, uv, n: [0, 0, 1], atlas, solid: false, both: true });
        quads.push({ p: ns.map(scale), standee: true, uv, n: [1, 0, 0], atlas, solid: false, both: true });
        continue;
      }
      quads.push({ p: p.map(scale), uv, n, atlas, solid, both: true });
    }
  };
  const scale = v => [v[0] / BLOCK, v[1] / BLOCK, v[2] / BLOCK];
  take(M.bufs.static, 0, true, false);
  take(M.bufs.anim, 1, true, false);
  take(M.bufs.obj, 0, false, false);
  take(M.bufs.objAnim, 1, false, false);
  take(M.bufs.bbStatic, 0, false, true);
  take(M.bufs.bbAnim, 1, false, true);
  for (const q of quads) prepare(q);
  return quads;
}

// a quad's own frame: origin TL, s along TL->TR, t along TL->BL (a parallelogram); its centre; unit normal
function prepare(q) {
  q.o = q.p[0]; q.es = sub(q.p[3], q.p[0]); q.et = sub(q.p[1], q.p[0]);
  q.ss = dot(q.es, q.es); q.tt = dot(q.et, q.et); q.st = dot(q.es, q.et);
  q.c = [0, 1, 2].map(a => (q.p[0][a] + q.p[1][a] + q.p[2][a] + q.p[3][a]) / 4);
  const nl = Math.hypot(...q.n) || 1;
  q.n = q.n.map(v => v / nl);
  // the plane's own normal, from its corners: the mod gives a ramp (a stair drawn as a slope) the normal straight up,
  // for its light - the plane must still slope (which way it points does not matter to hitAlong)
  const g = cross(q.es, q.et), gl = Math.hypot(...g);
  q.gn = gl > 1e-9 ? g.map(v => v / gl) : q.n;
  q.used = false;
  // a ramp (a stair the VR mod draws as one slope): drawn whole as a free quad over steps of blocks that show nothing
  // (they only carry the player) - laid on the steps' faces it was a saw of stretched pieces
  q.ramp = !!q.solid && q.n[1] > 0.3 && Math.abs(q.gn[1]) > 0.2 && Math.abs(q.gn[1]) < 0.97;
  return q;
}

// (s, t) of point x (on or near the quad's plane) in the quad's frame
function paramOf(q, x) {
  const d = sub(x, q.o);
  const a = dot(d, q.es), b = dot(d, q.et);
  const det = q.ss * q.tt - q.st * q.st;
  if (Math.abs(det) < 1e-12) return null;
  return [(a * q.tt - b * q.st) / det, (b * q.ss - a * q.st) / det];
}
function uvAt(q, s, t) {
  s = Math.min(1, Math.max(0, s)); t = Math.min(1, Math.max(0, t));
  const [tl, bl, , tr] = q.uv;
  return [tl[0] + s * (tr[0] - tl[0]) + t * (bl[0] - tl[0]), tl[1] + s * (tr[1] - tl[1]) + t * (bl[1] - tl[1])];
}
// where the ray x + d·k meets the quad's plane: k, or NaN when it runs along it
function hitAlong(q, x, d) {
  const dn = dot(d, q.gn);
  if (Math.abs(dn) < 1e-6) return NaN;
  return dot(sub(q.o, x), q.gn) / dn;
}

// ---------------------------------------------------------------------------
export async function voxelizeMap(mapId, arrivals, bonfires) {
  // The final wall fit decides which cells in the companion JSON can open.
  const layout = mapId === 175 ? await exportMap(mapId, arrivals, {
    png2d: false, bonfires: bonfires ?? (await loadScriptData()).bonfires, deferLayout: true
  }) : undefined;
  const map = await loadMap(mapId);
  map.__id = mapId;
  const tileset = $data.tilesets[map.tileset_id];
  const grid = new MapGrid(map, tileset);
  const events = [...map.events.values()];
  const seeds = arrivals.get(mapId)?.length ? arrivals.get(mapId) : [];
  const { M, report: rep } = await analyzeMapState({ map, grid, mapId, events, seeds });
  buildGeometry(M);
  const streetArt = mapId === 5 ? cityArt(M) : null;
  const view = await buildMeshes(M);              // (builds the atlases; and says where the VR mod sets its sprites)
  let quads = sceneQuads(M);
  let surfaceAtlas;
  if (mapId === 17 && map.parallax_name === '月面') {
    const image = await loadImage('Graphics/Parallaxes', map.parallax_name).catch(() => null);
    const surface = lunarSurface(grid, image, picture);
    if (surface) {
      surfaceAtlas = createCanvas(704, 560);
      surfaceAtlas.getContext('2d').drawImage(image, 0, 0);
      quads = surface.map(prepare);
    }
  }
  if (mapId === 172 && map.parallax_name === '') {
    const image = await loadImage('Graphics/Tilesets', '子供部屋').catch(() => null);
    if (image?.width === 512 && image.height === 512) {
      const toys = plush(grid, quads, prepare);
      if (toys !== quads) {
        surfaceAtlas = createCanvas(96, 128);
        surfaceAtlas.getContext('2d').drawImage(image, 352,384,96,128,0,0,96,128);
        quads = toys;
      }
    }
  }
  if (mapId === 43) clockNest(grid, quads, picture, prepare);
  oxward(mapId, grid, quads, picture, prepare);
  if (mapId === 156) quads = teaParty(grid, quads, picture, prepare);
  if (mapId === 24) quads = clockHall(grid, quads, picture, prepare);
  if (mapId === 158) towerGallery(grid, quads, picture, prepare);
  if (mapId === 159) clockExterior(grid, quads, picture, prepare);
  if (mapId === 160) portraitHall(grid, quads, picture, prepare);
  if (mapId === 310) quads = clinic(grid, quads, picture, prepare);
  // The crossed arch reaches a quarter block below the road. Retain the original foundation.
  const foundation = mapId === 4 ? Math.min(...quads.map(q => Math.min(...q.p.map(v => v[1])))) : Infinity;
  if (mapId === 4) quads = passage(grid, quads, prepare);
  if (mapId === 12) reception(grid, quads, prepare);
  if (mapId === 21) cottageInside(grid, quads, prepare);
  if (mapId === 22 || mapId === 85) isolation(mapId, grid, quads, prepare);
  canopy(mapId, grid, quads, prepare);
  if (mapId === 66) wardCeiling(grid, quads, prepare);
  if (mapId === 67) treatmentRooms(grid, quads, prepare);
  const projectTiles = mapId === 68 && wallWalk(grid, quads, prepare) || mapId === 20 && cottage(grid, quads, prepare);
  const projected = projectTiles ? (await render2D(grid, 1)).getContext('2d') : null;
  if (mapId === 20 && projectTiles) quads = dorothyFence(grid, quads, picture, prepare);
  if (mapId === 172) quads = nursery(grid, quads, picture, prepare);
  if (mapId === 69) isolationWard(grid, quads, prepare);
  if (mapId >= 66 && mapId <= 69) wardFittings(mapId, grid, quads, prepare);
  if (mapId === 2 || mapId === 5 || mapId === 6) quads = street(mapId, grid, quads, picture, prepare, streetArt);
  // The blocked corner below the cart yard has a four-block gap on its east side.
  // Extend the masonry from the next row behind the existing north-facing trim.
  const blockedCorner = mapId === 5 && !grid.anyPassable(95, 32) && !grid.anyPassable(96, 32)
    && grid.tile(95, 32, 2) === 58 && grid.tile(96, 32, 0) === 2652;
  const courses = blockedCorner ? quads.filter(q => q.solid && q.n[2] === -1 && q.c[0] === 193
    && q.c[2] === 66 && q.c[1] >= -3 && q.c[1] <= 7) : [];
  if (courses.length === 6) {
    const wall = (q, p, n) => quads.push(prepare({ ...q, p, n, solid: false, decal: true, detail: true }));
    for (const q of courses) {
      for (const dx of [-2, 0]) wall(q, q.p.map(([x, y]) => [x + dx, y, 64.05]), DIRS[2]);
      wall(q, q.p.map(([x, y]) => [193.95, y, 64.05 + (x - 192) * 0.975]), DIRS[5]);
    }
    // Carry the adjacent roof edge around to the return wall.
    const trim = quads.filter(q => !q.solid && q.n[2] === -1 && Math.abs(q.c[0] - 191) < 0.1
      && Math.abs(q.c[2] - 64) < 0.1 && (q.c[1] === 5 || q.c[1] === 7));
    for (const q of trim) {
      wall(q, q.p.map(([x, y, z]) => [x + 1.98, y, z]), DIRS[2]);
    }
  }
  const scenery = regionFor(mapId);
  if (scenery) quads = scenery(mapId, grid, quads, picture, prepare);
  quads = finishArt(mapId, grid, quads, picture, prepare, layout);
  // more atlases: [2] the events' pictures (never a face's layer: always free quads), [3] the parallax floor
  const nScene = quads.length;
  const living = [];
  const { atlas: evAtlas, originalTop, panels, settings } = await eventPictures(map, view, quads, living, M);
  for (let k = nScene; k < quads.length; k++) prepare(quads[k]).decal = true;
  if (mapId === 157) clockwork(grid, quads, picture, prepare, clockGears(grid, living, view));
  if (mapId === 56) quads = sewer(grid, quads, prepare);
  if (mapId === 131) underBridge(grid, quads, prepare);
  const nEv = quads.length;
  const parAtlas = surfaceAtlas ?? await parallaxFloor(map, grid, quads);
  for (let k = nEv; k < quads.length; k++) prepare(quads[k]);

  // ---- the block grid: x 0..sx (east), z 0..sz (south), y from y0 up
  const sx = grid.w * 2, sz = grid.h * 2;
  let ylo = foundation, yhi = originalTop;
  for (const q of quads) for (const v of q.p) { ylo = Math.min(ylo, v[1]); yhi = Math.max(yhi, v[1]); }
  if (!quads.length) { ylo = 0; yhi = 1; }
  const y0 = Math.floor(ylo) - 2;                 // (two blocks of ground under the lowest surface)
  const sy = Math.ceil(yhi) - y0 + 1;
  const solid = new Uint8Array(sx * sy * sz);
  const vi = (x, y, z) => x + sx * (z + sz * (y - y0));
  const isSolid = (x, y, z) => x >= 0 && z >= 0 && x < sx && z < sz && y >= y0 && y < y0 + sy && solid[vi(x, y, z)] === 1;

  // ---- solids: the surfaces each column crosses (facing up or down), filled down from each top
  const surf = Array.from({ length: sx * sz }, () => []);
  // The Fall Room's brick flights have two-block drops between some treads.
  // Show the actual stepped outline, including those risers, instead of an open slope.
  const steps = new Map();
  const rampY = new Float32Array(sx * sz).fill(-Infinity);
  for (const q of quads) {
    if (q.detail || Math.abs(q.n[1]) < 0.3) continue;            // walls: they bound solids, they do not fill them
    if (!q.solid && q.n[1] < 0) continue;             // (a picture's underside)
    const xs = q.p.map(v => v[0]), zs = q.p.map(v => v[2]);
    const xa = Math.max(0, Math.floor(Math.min(...xs))), xb = Math.min(sx - 1, Math.ceil(Math.max(...xs)));
    const za = Math.max(0, Math.floor(Math.min(...zs))), zb = Math.min(sz - 1, Math.ceil(Math.max(...zs)));
    for (let z = za; z <= zb; z++) for (let x = xa; x <= xb; x++) {
      const c = [x + 0.5, 0, z + 0.5];
      const k = hitAlong(q, c, [0, 1, 0]);
      if (!Number.isFinite(k)) continue;
      const st = paramOf(q, [c[0], k, c[2]]);
      if (!st || st[0] < -1e-4 || st[0] > 1 + 1e-4 || st[1] < -1e-4 || st[1] > 1 + 1e-4) continue;
      const y = q.ramp && (mapId === 56 || mapId === 157 || mapId === 160) ? rampHeight(k) : k;
      surf[x + z * sx].push({ y, up: q.n[1] > 0 });
      if (mapId === 1 && q.ramp) {
        steps.set(x + z * sx, q);
        q.used = true;
      } else if (q.ramp) rampY[x + z * sx] = Math.max(rampY[x + z * sx], k);
    }
  }
  for (let z = 0; z < sz; z++) for (let x = 0; x < sx; x++) {
    const list = surf[x + z * sx].sort((a, b) => b.y - a.y);
    let i = 0;
    while (i < list.length) {
      const s = list[i];
      if (!s.up) { i++; continue; }
      const top = Math.round(s.y);
      let j = i + 1;
      while (j < list.length && list[j].y > s.y - 0.5) j++;           // (the same surface drawn twice, layers)
      let bottom = y0, next = list.length;
      if (j < list.length) {
        bottom = Math.round(list[j].y);
        // a floor high over another one with room under it (a bridge, a gallery): a slab, not a pillar to the ground
        if (list[j].up && top - bottom >= 4) bottom = top - 1;
        next = list[j].up ? j : j + 1;
      }
      for (let y = Math.max(bottom, y0); y < top; y++) solid[vi(x, y, z)] = 1;
      i = next;
    }
  }

  // ---- faces: each solid face open to the air takes its texture from the quads along its normal
  // index the quads by direction (axis and sign of their normal) and by the cells of the plane across it they cover
  const AX = [[1, 0, 2], [1, 0, 2], [2, 0, 1], [2, 0, 1], [0, 2, 1], [0, 2, 1]];   // [normal axis, in-plane a, b] per dir
  const index = DIRS.map(() => new Map());
  for (let qi = 0; qi < quads.length; qi++) {
    const q = quads[qi];
    if (q.decal || q.ramp) continue;
    // The two brick flights have a single repeating wall tile. The slanted VR
    // courses shear its UVs across square faces and end above the foundation.
    if (steps.size && q.solid && Math.abs(q.n[0]) === 1) {
      const step = steps.get(Math.floor(q.c[0] - q.n[0] * 0.5) + Math.floor(q.c[2]) * sx);
      if (step) {
        step.brick = q;
        q.used = true;
        continue;
      }
    }
    for (let d = 0; d < 6; d++) {
      if (dot(q.n, DIRS[d]) < 0.5 && !(q.both && !q.solid && dot(q.n, DIRS[d]) < -0.5)) continue;
      const [, a, b] = AX[d];
      const as = q.p.map(v => v[a]), bs = q.p.map(v => v[b]);
      for (let u = Math.floor(Math.min(...as)); u <= Math.ceil(Math.max(...as)) - 1 || u === Math.floor(Math.min(...as)); u++) {
        for (let w = Math.floor(Math.min(...bs)); w <= Math.ceil(Math.max(...bs)) - 1 || w === Math.floor(Math.min(...bs)); w++) {
          const key = u * 65536 + w;
          let l = index[d].get(key);
          if (!l) index[d].set(key, l = []);
          l.push(qi);
        }
      }
    }
  }
  const REACH = 1.6;                                 // how far along the normal a face looks for its quad (blocks)
  if (process.env.BS2_DEBUG_RAMPS) {
    const cols = []; for (let i = 0; i < sx * sz; i++) if (rampY[i] > -Infinity) cols.push([i % sx, (i / sx) | 0, +rampY[i].toFixed(1)]);
    console.log('ramps', JSON.stringify(cols.slice(0, 40)));
  }
  const faces = [];
  let bare = 0, ramped = 0;
  for (let y = y0; y < y0 + sy; y++) for (let z = 0; z < sz; z++) for (let x = 0; x < sx; x++) {
    if (!solid[vi(x, y, z)]) continue;
    // a step under a ramp: its top and the faces between steps are under the slope (they would poke through it); its
    // underside and the stair's outer sides show (else the stair is seen through from below and from the side)
    const underRamp = rampY[x + z * sx] > -Infinity && y + 1 > rampY[x + z * sx] - 1.01;
    if (underRamp) ramped++;
    for (let d = 0; d < 6; d++) {
      const D = DIRS[d];
      if (isSolid(x + D[0], y + D[1], z + D[2])) continue;
      if (underRamp) {
        if (D[1] > 0) continue;
        if (D[1] === 0) {
          const nx = x + D[0], nz = z + D[2];
          if (nx >= 0 && nz >= 0 && nx < sx && nz < sz && rampY[nx + nz * sx] > -Infinity) continue;
        }
      }
      const step = steps.get(x + z * sx);
      if (step?.brick && (d === 0 || d === 4 || d === 5)) {
        const uv = CORNERS[d].map(([i, j, k]) => {
          const u = d === 0 ? x % 2 + i : d === 4 ? z % 2 + k : 2 - z % 2 - k;
          const v = d === 0 ? 2 - z % 2 - k : 2 - (y & 1) - j;
          return uvAt(step.brick, u / 2, v / 2);
        });
        faces.push({ x, y, z, d, layers: [{ atlas: step.brick.atlas, uv }] });
        continue;
      }
      if (step && (d === 1 || d === 3) && Math.abs(y + 1 - step.c[1]) < 2.6) {
        const uv = CORNERS[d].map(([i, j, k]) => {
          const pt = [x + i, 0, d === 1 ? z + k : z + 1 - j * 0.5];
          pt[1] = hitAlong(step, pt, [0, 1, 0]);
          return uvAt(step, ...paramOf(step, pt));
        });
        faces.push({ x, y, z, d, layers: [{ atlas: step.atlas, uv }] });
        continue;
      }
      const cen = [x + 0.5 + D[0] * 0.5, y + 0.5 + D[1] * 0.5, z + 0.5 + D[2] * 0.5];
      const [, a, b] = AX[d];
      const cand = index[d].get(Math.floor(cen[a]) * 65536 + Math.floor(cen[b])) || [];
      const hits = [];
      for (const qi of cand) {
        const q = quads[qi];
        const k = hitAlong(q, cen, D);
        if (!Number.isFinite(k) || Math.abs(k) > REACH) continue;
        const st = paramOf(q, [cen[0] + D[0] * k, cen[1] + D[1] * k, cen[2] + D[2] * k]);
        if (!st || st[0] < -0.01 || st[0] > 1.01 || st[1] < -0.01 || st[1] > 1.01) continue;
        hits.push({ qi, k });
      }
      if (!hits.length) { bare++; faces.push({ x, y, z, d, layers: [] }); continue; }
      hits.sort((h1, h2) => Math.abs(h1.k) - Math.abs(h2.k));
      const best = hits[0].k;
      const layers = hits.filter(h => Math.abs(h.k - best) < 0.06).sort((h1, h2) => h1.k - h2.k).slice(0, 3).map(h => {
        const q = quads[h.qi];
        q.used = true;
        const uv = CORNERS[d].map(c => {
          const pt = [x + c[0] + D[0] * h.k, y + c[1] + D[1] * h.k, z + c[2] + D[2] * h.k];
          const st = paramOf(q, pt);
          return uvAt(q, st[0], st[1]);
        });
        return { atlas: q.atlas, uv: uv.map(([u, v]) => [u, v]) };
      });
      faces.push({ x, y, z, d, layers });
    }
  }

  const treads = clockTreads(grid, tileset.tileset_names[4], quads, picture, prepare, isSolid);
  const props = standingProps(grid, tileset.tileset_names, quads, picture, prepare, isSolid)
    + tableware(grid, settings, quads, picture, prepare, isSolid);

  // ---- free quads: what no face showed, unless it lies hidden inside the solids
  const free = [];
  for (const q of quads) {
    if (q.used) continue;
    const front = [q.c[0] + q.n[0] * 0.3, q.c[1] + q.n[1] * 0.3, q.c[2] + q.n[2] * 0.3];
    const back = [q.c[0] - q.n[0] * 0.3, q.c[1] - q.n[1] * 0.3, q.c[2] - q.n[2] * 0.3];
    const inSolid = v => isSolid(Math.floor(v[0]), Math.floor(v[1]), Math.floor(v[2]));
    if (!q.ramp && inSolid(front) && (q.solid || inSolid(back))) continue;
    // its block: the one its centre is in, nudged to the front (a picture on a wall belongs to the air before it)
    const o = [Math.floor(q.c[0] + q.n[0] * 0.01), Math.floor(q.c[1] + q.n[1] * 0.01), Math.floor(q.c[2] + q.n[2] * 0.01)];
    free.push({ o, p: q.p.map(v => [v[0] - o[0], v[1] - o[1], v[2] - o[2]]), uv: q.uv, n: q.n, atlas: q.atlas, both: q.both,
      lampGain: q.lampGain, lit: q.lit, diffuser: q.diffuser, cell: q.cell });
  }

  const fillCore = (x, z, width, depth, bottom, top) => {
    for (let i = x; i < x + width; i++) for (let j = z; j < z + depth; j++)
      for (let y = bottom; y < top; y++) solid[vi(i, y, j)] = 1;
  };
  if (mapId === 5) streetCores(grid, fillCore);
  if (mapId === 20) dorothyCores(grid, fillCore, free, isSolid);
  if (mapId === 172) nurseryCores(grid, fillCore, free, isSolid);
  if (mapId === 159) hiddenWalk(grid, fillCore);
  if (courses.length === 6) fillCore(190, 64, 4, 2, -4, 8);

  // MapBuilder omits interior blocks. A floor or chassis anchored inside a wagon core
  // would disappear with its block, even though its edges show through the wheel wells.
  if (mapId === 5) {
    const buried = (x, y, z) => isSolid(x, y, z)
      && DIRS.every(([a, b, c]) => isSolid(x + a, y + b, z + c));
    for (const q of free) {
      const [x, y, z] = q.o;
      if (x < 178 || z < 36 || z >= 52 || !buried(x, y, z)) continue;
      for (let d = 1; d <= 3; d++) {
        const shift = DIRS.slice(2).find(([a, , c]) => !buried(x + d * a, y, z + d * c));
        if (!shift) continue;
        q.o = [x + d * shift[0], y, z + d * shift[2]];
        q.p = q.p.map(([u, v, w]) => [u - d * shift[0], v, w - d * shift[2]]);
        break;
      }
    }
  }

  // ---- where one stands on each cell (the top of the solid under the VR mod's floor there), for arrivals and exits
  const tops = new Int32Array(grid.w * grid.h).fill(NO_TOP);
  for (let cy = 0; cy < grid.h; cy++) for (let cx = 0; cx < grid.w; cx++) {
    const f = rep.floorAt(cx, cy);
    if (!Number.isFinite(f) || rep.isPit(cx, cy)) continue;
    const want = Math.round(f * 2);
    let best = NO_TOP;
    for (let y = Math.min(want + 1, y0 + sy - 1); y >= y0; y--) if (isSolid(cx * 2, y, cy * 2) && !isSolid(cx * 2, y + 1, cy * 2)) { best = y; break; }
    tops[cx + cy * grid.w] = best;
  }

  if (riverEdges(M, faces, free, tops, quads)) bare = faces.filter(f => !f.layers.length).length;

  // ---- write
  const base = path.join(OUT, `Map${String(mapId).padStart(3, '0')}`);
  fs.mkdirSync(OUT, { recursive: true });
  // the pictures: each tile of the VR mod's atlases (0 static, 1 animated: its 3 frames as a strip, Minecraft animates it)
  // a sprite of its own, shared by every map that draws the same pixels; the events' pictures and the parallax floor
  // a sprite of the map's own. Layers and free quads then say which sprite, and u, v in its pixels.
  const sprites = [], spriteIx = new Map(), slotSprite = new Map();
  const addSprite = (name, sw, sh) => {
    if (!spriteIx.has(name)) { spriteIx.set(name, sprites.length); sprites.push([name, sw, sh]); }
    return spriteIx.get(name);
  };
  const pix = [M.staticAtlas, M.animAtlas].map(A => A.canvas.getContext('2d').getImageData(0, 0, A.W, A.H));
  const saveTile = (data, frames) => {
    const hash = crypto.createHash('sha1').update(Buffer.from(data.buffer)).update(String(frames)).digest('hex').slice(0, 16);
    const file = path.join(TILES, hash + '.png');
    if (!fs.existsSync(file)) {
      const c = createCanvas(TS, TS * frames);
      const id = c.getContext('2d').createImageData(TS, TS * frames);
      id.data.set(data);
      c.getContext('2d').putImageData(id, 0, 0);
      fs.writeFileSync(file, c.toBuffer('image/png'));
      // (A1 animation: 0.5 s a frame like RPG Maker, as the VR mod plays it = 10 ticks)
      if (frames > 1) fs.writeFileSync(file + '.mcmeta', JSON.stringify({ animation: { frametime: 10 } }));
    }
    return addSprite('t/' + hash, TS, TS);
  };
  const tileOf = (atlas, slot, crop, ward = false) => {
    const key = ward ? `ward/${slot}` : crop ? `lamp/${slot}/${crop}` : atlas * 1e7 + slot;
    if (slotSprite.has(key)) return slotSprite.get(key);
    const A = atlas ? M.animAtlas : M.staticAtlas, src = pix[atlas];
    const frames = atlas ? Math.max(1, Math.round(A.W / A.regionW)) : 1;
    const px = (slot % A.cols) * SLOT + PAD, py = Math.floor(slot / A.cols) * SLOT + PAD;
    const data = new Uint8ClampedArray(TS * TS * 4 * frames);
    for (let f = 0; f < frames; f++) for (let y = 0; y < TS; y++) {
      const from = ((py + y) * A.W + f * (A.regionW || 0) + px) * 4;
      data.set(src.data.subarray(from, from + TS * 4), ((f * TS + y) * TS) * 4);
    }
    // A two-pixel shaft disappears into transparent pixels on lower mip levels.
    // Give each metal, masonry or glass swatch a full, opaque tile of its own.
    if (crop) {
      const [u, v, r, b, gain] = crop;
      for (let y = 0; y < TS; y++) for (let x = 0; x < TS; x++) {
        const sx = px + u + Math.floor(x * (r - u) / TS);
        const sy = py + v + Math.floor(y * (b - v) / TS);
        const from = (sy * A.W + sx) * 4, to = (y * TS + x) * 4;
        for (let c = 0; c < 3; c++) data[to + c] = src.data[from + c] * gain;
        data[to + 3] = 255;
      }
    }
    if (ward) ceramic(data, TS);
    const ix = saveTile(data, frames);
    slotSprite.set(key, ix);
    return ix;
  };
  let offSlot = 0;
  // -> [sprite, uv in its pixels]
  const toSprite = (atlas, uv, lampGain = 0, ward = false) => {
    if (atlas >= 2) return [addSprite(voxSpriteName(mapId, atlas), atlasPics[atlas].width, atlasPics[atlas].height), uv];
    const A = atlas ? M.animAtlas : M.staticAtlas;
    const mu = uv.reduce((a, c) => a + c[0], 0) / uv.length, mv = uv.reduce((a, c) => a + c[1], 0) / uv.length;
    const col = Math.min(A.cols - 1, Math.max(0, Math.floor(mu / SLOT))), row = Math.max(0, Math.floor(mv / SLOT));
    const x0 = col * SLOT + PAD, y0s = row * SLOT + PAD;
    const local = uv.map(([u, v]) => [u - x0, v - y0s]);
    if (local.some(([u, v]) => u < -1 || u > TS + 1 || v < -1 || v > TS + 1)) offSlot++;
    if (lampGain) {
      const crop = [...local[0], ...local[2]].map(Math.round);
      return [tileOf(atlas, row * A.cols + col, [...crop, lampGain]), [[0, 0], [0, TS], [TS, TS], [TS, 0]]];
    }
    return [tileOf(atlas, row * A.cols + col, null, ward), local.map(([u, v]) => [Math.min(TS, Math.max(0, u)), Math.min(TS, Math.max(0, v))])];
  };
  fs.mkdirSync(TILES, { recursive: true });
  const atlasPics = [null, null, evAtlas, parAtlas];
  for (const k of [2, 3]) {
    const c = createCanvas(atlasPics[k].width, atlasPics[k].height);
    c.getContext('2d').putImageData(atlasPics[k].getContext('2d').getImageData(0, 0, c.width, c.height), 0, 0);
    fs.writeFileSync(`${base}_vox${k}.png`, c.toBuffer('image/png'));
  }
  for (const k of [0, 1]) fs.rmSync(`${base}_vox${k}.png`, { force: true });    // (version 1's whole atlases)
  for (const f of faces) {
    const floor = (mapId === 12 || mapId === 66 || mapId === 67 || mapId === 69) && f.d === 1 ? grid.tile(f.x >> 1, f.z >> 1, 1) : 0;
    const ward = floor >= 4304 && floor < 4352;
    for (const l of f.layers) [l.sprite, l.uv] = toSprite(l.atlas, l.uv, 0, ward && !l.atlas && l === f.layers[0]);
  }
  for (const f of free) {
    if (f.cell && projected) {
      const [x,z] = f.cell;
      const { data } = projected.getImageData(x*TS,z*TS,TS,TS);
      if (mapId === 68) ceramic(data, TS);
      if (mapId === 20) roofEdge(data, x, z, TS);
      f.sprite = saveTile(data, 1);
    } else [f.sprite, f.uv] = toSprite(f.atlas, f.uv, f.lampGain);
  }
  const w = new Writer();
  w.bytes(Buffer.from('BS2V')); w.i32(VOX_VERSION);
  w.i32(mapId); w.i32(grid.w); w.i32(grid.h); w.i32(sx); w.i32(sy); w.i32(sz); w.i32(y0);
  w.i32(sprites.length);
  for (const [name, sw, sh] of sprites) { const b = Buffer.from(name, 'utf8'); w.i16(b.length); w.bytes(b); w.i32(sw); w.i32(sh); }
  for (const t of tops) w.i32(t);
  // solids as runs per column: n, then (from, to) pairs of block y
  for (let z = 0; z < sz; z++) for (let x = 0; x < sx; x++) {
    const runs = [];
    for (let y = y0; y < y0 + sy; y++) {
      if (!solid[vi(x, y, z)]) continue;
      if (runs.length && runs[runs.length - 1][1] === y) runs[runs.length - 1][1] = y + 1;
      else runs.push([y, y + 1]);
    }
    w.i16(runs.length);
    for (const [a, b] of runs) { w.i16(a); w.i16(b); }
  }
  w.i32(faces.length);
  for (const f of faces) {
    w.i16(f.x); w.i16(f.y); w.i16(f.z); w.u8(f.d); w.u8(f.layers.length);
    for (const l of f.layers) { w.u16(l.sprite); for (const [u, v] of l.uv) { w.f32(u); w.f32(v); } }
  }
  w.i32(free.length);
  for (const f of free) {
    w.i16(f.o[0]); w.i16(f.o[1]); w.i16(f.o[2]); w.u16(f.sprite); w.u8((f.both ? 1 : 0) | (f.lit ? 2 : 0) | (f.diffuser ? 4 : 0));
    for (let k = 0; k < 4; k++) { w.f32(f.p[k][0]); w.f32(f.p[k][1]); w.f32(f.p[k][2]); w.f32(f.uv[k][0]); w.f32(f.uv[k][1]); }
    w.f32(f.n[0]); w.f32(f.n[1]); w.f32(f.n[2]);
  }
  const bin = zlib.gzipSync(w.done());
  // the living events: where the mod puts their entities (blocks from the map's corner, as the .vox)
  fs.writeFileSync(base + '_events.json', JSON.stringify({ format: 1, mapId, events: living }));
  if (mapId === 175) fs.writeFileSync(base + '.json', JSON.stringify(layout));
  fs.writeFileSync(base + '.vox', bin);
  const nSolid = solid.reduce((n, v) => n + v, 0);
  return { mapId, name: mapName(mapId), size: [sx, sy, sz], y0, solid: nSolid, faces: faces.length, bare, ramped, free: free.length,
    props, panels, treads, quads: quads.length, unused: quads.filter(q => !q.used).length, bytes: bin.length, sprites: sprites.length, offSlot, living: living.length };
}

// ---------------------------------------------------------------------------
// A picture as a quad (blocks): foot centre b, right r, up u, normal n, w x h blocks, pixels [u0, v0, u1, v1] of atlas a
function picture(b, r, u, n, w, h, px, atlas) {
  const at = (sr, su) => [b[0] + r[0] * sr * w + u[0] * su * h, b[1] + r[1] * sr * w + u[1] * su * h, b[2] + r[2] * sr * w + u[2] * su * h];
  const [u0, v0, u1, v1] = px;
  return { p: [at(-0.5, 1), at(-0.5, 0), at(0.5, 0), at(0.5, 1)], uv: [[u0, v0], [u0, v1], [u1, v1], [u1, v0]], n, atlas, solid: false, both: true };
}
const FACING = {           // a side of a block: normal, and right as one looks at it
  S: [[0, 0, 1], [1, 0, 0]], N: [[0, 0, -1], [-1, 0, 0]], E: [[1, 0, 0], [0, 0, -1]], W: [[-1, 0, 0], [0, 0, 1]],
};

// The map's events as the game starts (every switch off: each one's last page with no condition), their pictures from
// Graphics/Characters standing where the VR mod sets them (sprites.js layMode, its view's spotOnSolid): on a wall's face
// (eyes on the side-view tower, a door in its doorway), lying on the floor (corpses, blood, things below the player),
// else upright as a cross. Still pictures: they do not move or change yet (that is the event interpreter's work).
// Adds them to quads as atlas 2; returns that atlas and the height of any replaced wall picture.
async function eventPictures(map, view, quads, living, M) {
  const frames = [], settings = [];
  let originalTop = -Infinity, panels = 0;
  const conditional = c => c.switch1_valid || c.switch2_valid || c.self_switch_valid || c.item_valid || c.actor_valid
    || (c.variable_valid && c.variable_value > 0);
  // events a move route gives a picture (Set Move Route 205 with Change Graphic 41 - the beast out of Lutwidge's mirror,
  // empty until the scene): they live too, even with no picture on any page
  const regraphed = new Set();
  for (const ev of map.events.values()) for (const p of ev.pages) for (const c of p.list) {
    if (c.code !== 205 || !c.parameters[1]?.list?.some(m => m.code === 41)) continue;
    const t = c.parameters[0];
    if (t > 0) regraphed.add(t); else if (t === 0) regraphed.add(ev.id);
  }
  for (const ev of map.events.values()) {
    let page = null;
    for (let i = ev.pages.length - 1; i >= 0 && !page; i--) if (!conditional(ev.pages[i].condition)) page = ev.pages[i];
    // what it shows can change (pages that look different, or the one it shows is on only by the story), or it is
    // someone (a person, a monster: turned to the camera): the mod's map_event entity draws it, from the page that is
    // on - here only where it stands and how
    const looks = new Set(ev.pages.map(p => { const g = p.graphic; return [g.character_name, g.character_index, g.direction, g.pattern, g.tile_id].join('|'); }));
    // (the page it shows: the unconditional one if it has a picture, else the first page that has one - an empty first
    // page left out events that only show later)
    const shown = (page?.graphic.character_name ? page : null) || ev.pages.find(p => p.graphic.character_name && !p.graphic.tile_id) || page;
    const sg = shown?.graphic;
    if (regraphed.has(ev.id) && shown && !(sg?.character_name && !sg.tile_id)) {
      living.push(placeEvent(ev, shown, view, false, true));
      continue;
    }
    // it moves or animates (a door opening by its own move route, a walking guard): it lives too
    const moves = ev.pages.some(p => movesOnPage(p, ev.id));
    // The Library's wall torches share the bonfire sheet, but their event pages switch the flame on.
    const changingTorch = sg?.character_index === 0 && looks.size > 1;
    if (sg?.character_name && !sg.tile_id && (!/篝火/.test(sg.character_name) || changingTorch)) {
      const door0 = /door|ドア|扉|門|gate/i.test(sg.character_name);
      const someone = !/^!/.test(sg.character_name) && !door0;
      // Broken armour and dropped weapons use a low entity footprint instead of a static cross.
      const debris = (map.__id === 51 || map.__id === 5 || map.__id === 2)
        && ((sg.character_name === '!Map1_a' && [2, 3].includes(sg.character_index) && sg.direction === 8)
          || (sg.character_name === '!Other3' && sg.character_index === 3 && sg.direction === 4));
      if (looks.size > 1 || !page || conditional(page.condition) || someone || moves || debris) {
        living.push(placeEvent(ev, shown, view, door0, someone));
        continue;
      }
    }
    const g = page?.graphic;
    if (!g || !g.character_name || g.tile_id > 0 || /篝火/.test(g.character_name)) continue;   // (bonfires: the mod's block)
    const img = await loadImage('Graphics/Characters', g.character_name).catch(() => null);
    if (!img) continue;
    const info = sheetInfo(g.character_name, img);
    const col = (info.single ? 0 : (g.character_index % 4) * 3) + (g.pattern ?? 1);
    const row = (info.single ? 0 : Math.floor(g.character_index / 4) * 4) + Math.max(0, ((g.direction || 2) - 2) / 2);
    frames.push({ ev, page, g, img, info, sx: col * info.fw, sy: row * info.fh });
  }
  // the atlas: each frame in a slot of whole 16-pixel blocks (mipmaps), in rows up to 1024 wide
  let x = 0, y = 0, rowH = 0;
  const up16 = v => Math.ceil(v / 16) * 16;
  for (const f of frames) {
    const w = up16(f.info.fw), h = up16(f.info.fh);
    if (x + w > 1024) { x = 0; y += rowH; rowH = 0; }
    f.ax = x; f.ay = y; x += w; rowH = Math.max(rowH, h);
  }
  const c = createCanvas(Math.max(16, frames.length ? 1024 : 16), Math.max(16, up16(y + rowH)));
  const g2 = c.getContext('2d');
  g2.imageSmoothingEnabled = false;
  for (const f of frames) {
    g2.drawImage(f.img, f.sx, f.sy, f.info.fw, f.info.fh, f.ax, f.ay, f.info.fw, f.info.fh);
    const { ev, page, info } = f;
    if (riverBoat(M, f, quads)) {
      // Retain the old build envelope even where a sail was high on a wall.
      if (view.isSolid(ev.x, ev.y)) {
        const spot = eventSpot(view, ev.x, ev.y, page);
        if (spot) originalTop = Math.max(originalTop, spot.y*2 + info.fh/16);
      }
      continue;
    }
    if (map.__id === 5 && f.g.character_name === '!$vardo' && wagon(f, frames, picture, quads)) continue;
    const w = info.fw / 16, h = shortDoor(f.g.character_name) ? 3 : info.fh / 16;
    const px = [f.ax, f.ay, f.ax + info.fw, f.ay + info.fh];
    const door = /door|ドア|扉|門|gate/i.test(f.g.character_name);
    const add = q => quads.push(q);
    const X = ev.x, Y = ev.y;
    const panel = (base, right=[1,0,0], normal=[0,0,1]) => {
      if (!door || !panelDoor(f,base,right,normal,picture,quads)) return false;
      panels++;
      return true;
    };
    if ((view.onSideWall(X, Y) || view.isSolid(X, Y)) && !(door && !view.isSolid(X, Y))) {
      const s = eventSpot(view, X, Y, page);
      if (s && FACING[s.side]) {
        const [n, r] = FACING[s.side];
        const at = [s.x * 2 + n[0] * 0.03, s.y * 2, s.z * 2 + n[2] * 0.03];
        if (panel(at,r,n)) continue;
        add(picture(at, r, [0, 1, 0], n, w, h, px, 2));
        continue;
      }
      if (s) {                                          // on top of the block
        if (panel([s.x*2,s.y*2+.02,s.z*2])) continue;
        if (map.__id === 21 && f.g.character_name === '!Other3')
          settings.push({frame:f, first:quads.length});
        add(picture([s.x * 2, s.y * 2 + 0.02, s.z * 2], [1, 0, 0], [0, 1, 0], [0, 0, 1], w, h, px, 2));
        add(picture([s.x * 2, s.y * 2 + 0.02, s.z * 2], [0, 0, -1], [0, 1, 0], [1, 0, 0], w, h, px, 2));
        continue;
      }
    }
    const f0 = view.floorAt(X, Y);
    const base = (Number.isFinite(f0) ? f0 : 0) * 2;
    if (door) {                                         // against the wall to its north, or over the front of its doorway
      const at = [X * 2 + 1, base, doorZ(view, X, Y)];
      if (panel(at)) continue;
      add(picture(at, [1, 0, 0], [0, 1, 0], [0, 0, 1], w, h, px, 2));
    } else if (page.priority_type === 0) {              // below the player: lying on the floor, its top to the north
      add(picture([X * 2 + 1, base + 0.03, Y * 2 + 1 + h / 2], [1, 0, 0], [0, 0, -1], [0, 1, 0], w, h, px, 2));
    } else {                                            // in the way, or above: upright, a cross
      const lift = page.priority_type === 2 ? 2 : 0;
      add(picture([X * 2 + 1, base + lift, Y * 2 + 1], [1, 0, 0], [0, 1, 0], [0, 0, 1], w, h, px, 2));
      add(picture([X * 2 + 1, base + lift, Y * 2 + 1], [0, 0, -1], [0, 1, 0], [1, 0, 0], w, h, px, 2));
    }
  }
  return { atlas:c, originalTop, panels, settings };
}

// A light attached to a rotating standee has a pivot (about), not an x/z pair.
// The voxel standee is fixed, so use its front view and the original column.
function eventSpot(view, x, y, page) {
  const spot = view.spotOnSolid(x, y, page.priority_type === 0 && !view.onSideWall(x, y), page.priority_type === 2);
  return spot?.about ? { x: x + 0.5, y: spot.y, z: spot.about[1] + 0.06 } : spot;
}

// Where a living event stands and how the mod draws it (MapEventEntity: 0 billboard, 1 upright plane by yaw, 2 lying) -
// the same places as the pictures above: on a wall, in a doorway, on the floor, upright on its cell.
function placeEvent(ev, page, view, door, someone) {
  const X = ev.x, Y = ev.y;
  const out = { id: ev.id, x: X * 2 + 1, y: 0, z: Y * 2 + 1, mode: 0, yaw: 0, scale: 1.0, priority: page.priority_type };
  const yawOf = { S: 0, N: 180, E: -90, W: 90 };
  if ((view.onSideWall(X, Y) || view.isSolid(X, Y)) && !(door && !view.isSolid(X, Y))) {
    const s = eventSpot(view, X, Y, page);
    if (s && FACING[s.side]) {
      const n = FACING[s.side][0];
      // flat on the face, as sprites.js flatSpot (someone too: turned to the camera it went half into the wall - Cheshire
      // on the Rabbit Hole's wall)
      return { ...out, x: s.x * 2 + n[0] * 0.05, y: s.y * 2, z: s.z * 2 + n[2] * 0.05, mode: 1, yaw: yawOf[s.side] };
    }
    if (s) return { ...out, x: s.x * 2, y: s.y * 2 + 0.02, z: s.z * 2 };
  }
  const f0 = view.floorAt(X, Y);
  const base = (Number.isFinite(f0) ? f0 : 0) * 2;
  if (door) return { ...out, y: base, z: doorZ(view, X, Y), mode: 1 };
  if (page.priority_type === 0 && !someone) return { ...out, y: base + 0.03, mode: 2 };
  return { ...out, y: base + (page.priority_type === 2 ? 2 : 0) };
}

// Where a door picture stands across its cell (sprites.js facade): in a doorway - a walkable notch in the wall line -
// on the wall's front face, over the notch like the 2D drawing (the dark notch behind it had hidden its lower half);
// else against the wall behind.
function doorZ(view, X, Y) {
  return view.isDoorway?.(X, Y) ? Y * 2 + 1 + 0.51 * 2 : Y * 2 + 1 - 0.48 * 2;
}

// A floor drawn as the map's parallax ("yuka*" pictures: the 遠景床 script, mapgen/meshes.js): one quad per tile at the
// height of the floor (0), the picture repeated from the map's corner as the VR mod lays it. Atlas 3 (the picture).
async function parallaxFloor(map, grid, quads) {
  const name = map.parallax_name || '';
  const img = /^yuka/i.test(name) ? await loadImage('Graphics/Parallaxes', name).catch(() => null) : null;
  if (!img) return createCanvas(16, 16);
  const W = img.width, H = img.height;
  const c = createCanvas(Math.ceil(W / 16) * 16, Math.ceil(H / 16) * 16);
  c.getContext('2d').drawImage(img, 0, 0);
  // (the mod: offset so the picture's top-left corner is at the map's - whole tiles of 32 px across the picture)
  const ry = (grid.h * 32) / H, oy = (Math.ceil(ry) - ry) * H;
  for (let ty = 0; ty < grid.h; ty++) for (let tx = 0; tx < grid.w; tx++) {
    const u0 = (tx * 32) % W, v0 = ((ty * 32) + oy) % H;
    if (u0 + 32 > W || v0 + 32 > H) continue;           // (a tile across the picture's edge: none, rare)
    const q = { p: [[tx * 2, -0.03, ty * 2], [tx * 2, -0.03, ty * 2 + 2], [tx * 2 + 2, -0.03, ty * 2 + 2], [tx * 2 + 2, -0.03, ty * 2]],
      uv: [[u0, v0], [u0, v0 + 32], [u0 + 32, v0 + 32], [u0 + 32, v0]], n: [0, 1, 0], atlas: 3, solid: true, both: true };
    quads.push(q);
  }
  return c;
}

// The mod's name for a map's own picture k (2 the events', 3 the parallax floor): textures/block/vox/<name>.png
function voxSpriteName(mapId, k) { return `map${String(mapId).padStart(3, '0')}_${k}`; }

class Writer {
  constructor() { this.buf = Buffer.alloc(1 << 20); this.n = 0; }
  room(k) { if (this.n + k > this.buf.length) { const b = Buffer.alloc(Math.max(this.buf.length * 2, this.n + k)); this.buf.copy(b, 0, 0, this.n); this.buf = b; } }
  bytes(b) { this.room(b.length); b.copy(this.buf, this.n); this.n += b.length; }
  i32(v) { this.room(4); this.buf.writeInt32BE(v, this.n); this.n += 4; }
  i16(v) { this.room(2); this.buf.writeInt16BE(v, this.n); this.n += 2; }
  u16(v) { this.room(2); this.buf.writeUInt16BE(v, this.n); this.n += 2; }
  u8(v) { this.room(1); this.buf.writeUInt8(v, this.n); this.n += 1; }
  f32(v) { this.room(4); this.buf.writeFloatBE(v, this.n); this.n += 4; }
  done() { return this.buf.subarray(0, this.n); }
}

async function main() {
  const args = process.argv.slice(2);
  const all = args.length === 1 && args[0] === '--all';
  if (!args.length || (!all && args.includes('--all'))) {
    console.error('usage: voxelize-map.mjs --all | world | start | <mapId>...');
    process.exitCode = 1;
    return;
  }
  const ids = [];
  for (const arg of all ? [] : args) {
    if (arg === 'world') {
      ids.push(...WORLD_MAPS);
    } else if (arg === 'start') {
      ids.push(...START_MAPS);
    } else {
      const id = Number(arg);
      if (Number.isSafeInteger(id) && id > 0) {
        ids.push(id);
      } else {
        console.error(`Invalid map ID: ${JSON.stringify(arg)}`);
        process.exitCode = 1;
      }
    }
  }
  if (!all && !ids.length) return;
  if ((args.includes('start') || args.includes('world')) && fs.existsSync(OUT)) {
    const extra = fs.readdirSync(OUT).filter(name =>
      /^Map[0-9]{3}\.vox$/.test(name) && !ids.includes(Number(name.slice(3, 6))));
    if (extra.length) console.warn(`Keeping ${extra.length} extra .vox files in ${OUT}. The client includes these maps in its atlas. For just the selected maps, back up the folder and use a clean output directory.`);
  }

  await initAssets();
  await loadDatabase();
  if (all) ids.push(...[...$data.mapInfos.keys()].sort((a, b) => a - b));
  if (!ids.length) {
    console.error('No maps found in the game database');
    process.exitCode = 1;
    return;
  }
  const arrivals = await scanArrivals();
  const { bonfires } = await loadScriptData();
  const failed = [];
  for (const id of new Set(ids)) {
    const t0 = Date.now();
    try {
      if (id !== 175) await exportMap(id, arrivals, { png2d: false, bonfires });
      const r = await voxelizeMap(id, arrivals, bonfires);
      console.log(`Map${String(id).padStart(3, '0')} ${r.size.join('x')} y0=${r.y0} solid=${r.solid} faces=${r.faces} (bare ${r.bare}) ramped=${r.ramped} free=${r.free} quads=${r.quads} unused=${r.unused} sprites=${r.sprites} living=${r.living} props=${r.props} panels=${r.panels} treads=${r.treads}${r.offSlot ? ' OFF-SLOT=' + r.offSlot : ''} ${(r.bytes / 1024).toFixed(0)} KB (${Date.now() - t0} ms) ${r.name}`);
    } catch (e) {
      console.error(`Map${String(id).padStart(3, '0')} FAILED: ${e.stack || e}`);
      failed.push(id);
    }
  }
  if (failed.length) {
    console.error(`Failed map IDs: ${failed.join(', ')}`);
    process.exitCode = 1;
  }
}

if (process.argv[1] && path.resolve(process.argv[1]) === fileURLToPath(import.meta.url)) await main();
