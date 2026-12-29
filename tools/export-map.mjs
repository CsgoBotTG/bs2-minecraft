// Phase 1: BLACK SOULS II map -> per-cell JSON (+ PNG previews), using the VR mod's own 2D->3D analysis.
//
//   cd tools && npm install
//   node --import ./lib/register.mjs export-map.mjs --list [filter]      list maps (id, size, name)
//   node --import ./lib/register.mjs export-map.mjs 5 12 ...             export maps by id
//   node --import ./lib/register.mjs export-map.mjs --all                export every map
//   --no-2d: skip MapNNN_2d.png (the full-size 2D render is large: ~300 MB for all maps)
//
// Output (out/maps/, git-ignored): MapNNN.json, MapNNN_heights.png (heat map of floor heights), MapNNN_2d.png (the map as
// the original draws it, from the mod's renderer - to compare the two side by side).
// Game folder: BS2_GAME_DIR, or gamedata/ at the repository root; RPG Maker VX Ace RTP: BS2_RTP_DIR (optional - maps drawn
// with RTP tilesets list them under missingSheets without it). The mod's code (vendor/bs2vr) is used as is, read-only.
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { createCanvas } from '@napi-rs/canvas';

const SRC = '../vendor/bs2vr/BLACKSOULS_VR/app/src/';
const { initAssets, resolveImage } = await import(SRC + 'assets.js');   // (-> lib/assets-node.mjs, see lib/hooks.mjs)
const { $data, loadDatabase, loadMap, mapName } = await import(SRC + 'data.js');
const { MapGrid, render2D, loadTilesetImages } = await import(SRC + 'mapmesh.js');
const { TileDrawer, TS } = await import(SRC + 'tiles.js');
const { analyzeMapState } = await import('./lib/mapstate.mjs');
const { PLAYER_BLOCK_REGIONS } = await import(SRC + 'mapanalysis.js');
const { loadScriptData } = await import(SRC + 'scriptdata.js');

const here = path.dirname(fileURLToPath(import.meta.url));
const OUT = path.resolve(process.env.BS2_OUT_DIR || path.join(here, '../out/maps'));
export const FORMAT_VERSION = 1;

// ---------------------------------------------------------------------------
// Where the player arrives on each map: every Transfer Player (command 201, direct) in every event and common event,
// plus the game's start - the same scan the mod's map editor does (editor/mapedit.js scanArrivals). The cells walkable
// from there decide which wall tops count as solid.
export async function scanArrivals() {
  const out = new Map();
  const put = (id, x, y) => { if (!out.has(id)) out.set(id, []); const l = out.get(id); if (!l.some(([a, b]) => a === x && b === y)) l.push([x, y]); };
  const scan = list => { for (const c of list || []) if (c.code === 201 && c.parameters[0] === 0) put(c.parameters[1], c.parameters[2], c.parameters[3]); };
  for (const ce of $data.commonEvents) if (ce) scan(ce.list);
  const sys = $data.system;
  if (sys) put(sys.start_map_id, sys.start_x, sys.start_y);
  for (const id of $data.mapInfos.keys()) {
    try { const m = await loadMap(id); for (const [, ev] of m.events) for (const p of ev.pages) scan(p.list); } catch { /* a missing map */ }
  }
  return out;
}
function centerCell(grid) {
  let best = [0, 0], bd = Infinity;
  for (let y = 0; y < grid.h; y++) for (let x = 0; x < grid.w; x++) {
    if (!grid.anyPassable(x, y)) continue;
    const d = (x - grid.w / 2) ** 2 + (y - grid.h / 2) ** 2;
    if (d < bd) { bd = d; best = [x, y]; }
  }
  return best;
}

// ---------------------------------------------------------------------------
// Events: what the Minecraft side will want to know about each one (first page only - a rough kind, not the interpreter)
const firstText = list => {
  const lines = [];
  for (const c of list || []) { if (c.code === 401) lines.push(String(c.parameters[0])); else if (lines.length) break; }
  return lines.join('\n');
};
function describeEvent(ev, ana, w) {
  const p = ev.pages?.[0] || {};
  const list = p.list || [];
  const codes = new Set(list.map(c => c.code));
  const i = ev.x + ev.y * w;
  const exit = ana.exits.find(e => e.kind === 'event' && e.eventId === ev.id);
  const kinds = [];
  if (exit) kinds.push('exit');
  if (ana.doors.has(i)) kinds.push('door');
  if (ana.pits.has(i)) kinds.push('pit');
  if (ana.falls.some(f => f.x === ev.x && f.y === ev.y)) kinds.push('fall');
  if (codes.has(301)) kinds.push('battle');
  if (codes.has(401)) kinds.push('talk');
  if (codes.has(302)) kinds.push('shop');
  if ((ev.pages || []).some(pg => /篝火/.test(pg.graphic?.character_name || ''))) kinds.push('bonfire');   // the bonfire sprite (!_篝火)
  return {
    id: ev.id, name: ev.name, x: ev.x, y: ev.y, pages: ev.pages?.length || 0, kinds,
    graphic: p.graphic ? { character: p.graphic.character_name || '', index: p.graphic.character_index || 0, tile: p.graphic.tile_id || 0, direction: p.graphic.direction } : null,
    trigger: p.trigger, priority: p.priority_type, through: !!p.through,
    exit: exit ? { mapId: exit.mapId, label: exit.label } : null,
    text: firstText(list) || undefined,
  };
}

// ---------------------------------------------------------------------------
// Colours for the block palette (phase 2), drawn by the mod's own tile painter (autotiles included):
//  - per cell: the mean colour of what the game draws beneath the characters there (render2D 'under': ground, walls,
//    low decor - no tree crowns and other tiles flagged to be drawn over the characters), opaque pixels only
//  - per tile id: the mean colour of that tile alone, and how much of the 32x32 it covers (0..1)
// A tile whose sheet is missing (RTP) draws nothing: no colour.
const mean = (px, W, x0, y0, w, h) => {
  let r = 0, g = 0, b = 0, n = 0;
  for (let y = y0; y < y0 + h; y++) for (let x = x0; x < x0 + w; x++) {
    const i = (y * W + x) * 4;
    if (px[i + 3] < 128) continue;
    r += px[i]; g += px[i + 1]; b += px[i + 2]; n++;
  }
  return n ? { rgb: [Math.round(r / n), Math.round(g / n), Math.round(b / n)], cover: n / (w * h) } : null;
};
async function cellColors(grid) {
  const c = await render2D(grid, 1, 'under');
  const px = c.getContext('2d').getImageData(0, 0, c.width, c.height).data;
  return (x, y) => mean(px, c.width, x * TS, y * TS, TS, TS);
}
async function tileColors(grid, ids) {
  const drawer = new TileDrawer(await loadTilesetImages(grid.tileset), grid.flags);
  const c = createCanvas(TS, TS), g = c.getContext('2d');
  const out = {};
  for (const id of [...ids].sort((a, b) => a - b)) {
    if (!id) continue;
    g.clearRect(0, 0, TS, TS);
    drawer.draw(g, id, 0, 0);
    const m = mean(g.getImageData(0, 0, TS, TS).data, TS, 0, 0, TS, TS);
    out[id] = m ? [...m.rgb, Math.round(m.cover * 100) / 100] : null;
  }
  return out;
}

// ---------------------------------------------------------------------------
export async function exportMap(mapId, arrivals, { png2d = true, bonfires = [], deferLayout = false } = {}) {
  const map = await loadMap(mapId);
  map.__id = mapId;
  const tileset = $data.tilesets[map.tileset_id];
  const grid = new MapGrid(map, tileset);
  const events = [...map.events.values()];
  const seeds = arrivals.get(mapId)?.length ? arrivals.get(mapId) : [centerCell(grid)];
  const { M, report: rep, ana, walk } = await analyzeMapState({ map, grid, mapId, events, seeds });
  const KIND = { [M.SOLID_WALL]: 'wall', [M.SOLID_MASS]: 'mass', [M.SOLID_VOID]: 'void', [M.SOLID_RAIL]: 'rail', [M.SOLID_LOW]: 'low' };
  const r3 = v => (Number.isFinite(v) ? Math.round(v * 1000) / 1000 : null);

  const colorAt = await cellColors(grid);
  const usedTiles = new Set();
  const cells = [];
  let minF = Infinity, maxF = -Infinity, maxTop = -Infinity;
  for (let y = 0; y < grid.h; y++) for (let x = 0; x < grid.w; x++) {
    const i = x + y * grid.w;
    const f = r3(rep.floorAt(x, y));
    const solid = !!rep.isSolid(x, y), pit = !!rep.isPit(x, y), empty = !!M.empty[i];
    if (f !== null && !pit && !empty) { minF = Math.min(minF, f); maxF = Math.max(maxF, f); }
    const region = grid.region(x, y);
    const cell = {
      x, y, solid, floor: f, pit,
      tiles: [grid.tile(x, y, 0), grid.tile(x, y, 1), grid.tile(x, y, 2)], region,
      pass: grid.anyPassable(x, y) && !PLAYER_BLOCK_REGIONS.includes(region),
    };
    for (const t of cell.tiles) usedTiles.add(t);
    const col = colorAt(x, y);
    if (col) { cell.rgb = col.rgb; if (col.cover < 0.98) cell.cover = Math.round(col.cover * 100) / 100; }
    if (empty) cell.empty = true;                                   // nothing drawn here: the void around a map
    if (solid) {                                                    // how the mod stands it: kind, bottom and top (tiles)
      cell.kind = KIND[M.solid[i]] || 'solid';
      cell.base = r3(M.solidBase[i]); cell.top = r3(M.solidTop[i]);
      maxTop = Math.max(maxTop, cell.top ?? -Infinity);
    }
    if (M.slope?.[i]) cell.slope = M.slope[i];
    if (walk) cell.reach = !!walk.reach?.[i];
    if (rep.isStackCell(x, y)) cell.stack = true;
    if (rep.isRaisedTop(x, y)) cell.raisedTop = true;
    cells.push(cell);
  }
  if (minF === Infinity) minF = maxF = 0;
  const out = {
    format: FORMAT_VERSION, mapId, name: mapName(mapId), displayName: map.display_name || '',
    width: grid.w, height: grid.h, scrollType: map.scroll_type,
    tileset: { id: map.tileset_id, name: tileset.name, mode: tileset.mode, sheets: tileset.tileset_names },
    missingSheets: tileset.tileset_names.filter(n => n && !resolveImage('Graphics/Tilesets', n)),
    parallax: map.parallax_name || '', seeds, floorRange: [minF, maxF], maxTop: maxTop === -Infinity ? null : maxTop,
    units: 'heights (floor, base, top) in tiles - the mod builds 1 tile = 1.5 m; x right, y down, as in RPG Maker; floorRange leaves pits and empty cells out',
    cells,
    stacks: rep.stacks, boxes: rep.boxes, lying: rep.lying,
    exits: ana.exits, falls: ana.falls, jumps: ana.jumps, lifts: ana.lifts,
    // the bonfire travel list's places on this map (the game's script KURE ShortMove): where one arrives, its name and the
    // switch that shows it - the bonfire itself is the event with kind 'bonfire' next to it
    bonfires: bonfires.filter(b => b.mapId === mapId).map(b => ({ index: b.index, name: b.name, x: b.x, y: b.y, dir: b.dir, switchId: b.switchId })),
    events: events.map(ev => describeEvent(ev, ana, grid.w)),
    tileColors: await tileColors(grid, usedTiles),
    stats: rep.stats,
  };
  fs.mkdirSync(OUT, { recursive: true });
  const base = path.join(OUT, `Map${String(mapId).padStart(3, '0')}`);
  // A standalone 2D export cannot infer the width of an existing Dinah mesh.
  if (!deferLayout) {
    if (mapId === 175 && fs.existsSync(base + '.vox')) {
      console.warn('Keeping Map175.json with its mesh. Run voxelize-map.mjs 175 to refresh both.');
    } else {
      fs.writeFileSync(base + '.json', JSON.stringify(out));
    }
  }
  fs.writeFileSync(base + '_heights.png', heightsPng(out));
  if (png2d) fs.writeFileSync(base + '_2d.png', (await render2D(grid, 1)).toBuffer('image/png'));
  return out;
}

// ---------------------------------------------------------------------------
// Heat map: 8 px per cell. Floor height in a dark-to-bright ramp (low = dark blue, high = yellow), solid cells in grey
// shaded by their floor, pits black, unwalkable-but-not-solid cells hatched, events as dots (exits red, battles orange,
// others white), arrival points as cyan crosses. A legend strip at the bottom.
const RAMP = [[13, 8, 135], [84, 2, 163], [139, 10, 165], [185, 50, 137], [219, 92, 104], [244, 136, 73], [254, 188, 43], [240, 249, 33]];
function ramp(t) {
  t = Math.max(0, Math.min(1, t)) * (RAMP.length - 1);
  const i = Math.min(RAMP.length - 2, Math.floor(t)), f = t - i, a = RAMP[i], b = RAMP[i + 1];
  return `rgb(${a.map((v, k) => Math.round(v + (b[k] - v) * f)).join(',')})`;
}
function heightsPng(m) {
  const S = 8, LEG = 28;
  const c = createCanvas(m.width * S, m.height * S + LEG);
  const g = c.getContext('2d');
  g.fillStyle = '#111'; g.fillRect(0, 0, c.width, c.height);
  const [lo, hi] = m.floorRange;
  const span = hi > lo ? hi - lo : 1;
  for (const cell of m.cells) {
    const px = cell.x * S, py = cell.y * S, t = cell.floor === null ? 0.5 : hi > lo ? (cell.floor - lo) / span : 0.5;
    if (cell.pit) g.fillStyle = '#000';
    else if (cell.empty) g.fillStyle = '#2a1a2a';
    else if (cell.solid) { const tt = Math.max(0, Math.min(1, ((cell.top ?? lo) - lo) / Math.max(1, (m.maxTop ?? hi) - lo))); const v = Math.round(90 + 150 * tt); g.fillStyle = `rgb(${v},${v},${v})`; }
    else g.fillStyle = ramp(t);
    g.fillRect(px, py, S, S);
    if (!cell.solid && !cell.pass && !cell.pit) { g.strokeStyle = 'rgba(0,0,0,0.6)'; g.beginPath(); g.moveTo(px, py + S); g.lineTo(px + S, py); g.stroke(); }
  }
  for (const ev of m.events) {
    g.fillStyle = ev.kinds.includes('exit') ? '#ff2b2b' : ev.kinds.includes('battle') ? '#ff9500' : '#fff';
    g.beginPath(); g.arc(ev.x * S + S / 2, ev.y * S + S / 2, S * 0.3, 0, Math.PI * 2); g.fill();
  }
  g.strokeStyle = '#0ff'; g.lineWidth = 2;
  for (const [x, y] of m.seeds) { g.beginPath(); g.moveTo(x * S, y * S); g.lineTo(x * S + S, y * S + S); g.moveTo(x * S + S, y * S); g.lineTo(x * S, y * S + S); g.stroke(); }
  const y0 = m.height * S + 4, W = Math.min(200, c.width - 120);
  for (let i = 0; i < W; i++) { g.fillStyle = ramp(i / (W - 1)); g.fillRect(4 + i, y0, 1, 10); }
  g.fillStyle = '#ddd'; g.font = '10px sans-serif';
  g.fillText(`floor ${lo}..${hi}, walls up to ${m.maxTop} tiles | grey: solid (brighter = taller), black: pit, purple: empty`, 4, y0 + 22);
  return c.toBuffer('image/png');
}

// ---------------------------------------------------------------------------
async function main() {
  const flags = new Set(process.argv.slice(2).filter(a => a.startsWith('--no-')));
  const args = process.argv.slice(2).filter(a => !flags.has(a));
  await initAssets();
  await loadDatabase();
  if (args[0] === '--list') {
    const filter = (args[1] || '').toLowerCase();
    for (const [id, info] of [...$data.mapInfos].sort((a, b) => a[0] - b[0])) {
      const name = mapName(id);
      if (filter && !name.toLowerCase().includes(filter) && !String(info.name).toLowerCase().includes(filter)) continue;
      let size = '';
      try { const m = await loadMap(id); size = `${m.width}x${m.height} ts${m.tileset_id} "${m.display_name || ''}"`; } catch { size = '(missing)'; }
      console.log(`${String(id).padStart(3)}  ${size.padEnd(34)} ${name}`);
    }
    return;
  }
  const ids = args[0] === '--all' ? [...$data.mapInfos.keys()].sort((a, b) => a - b) : args.map(Number).filter(n => n > 0);
  if (!ids.length) { console.log('usage: export-map.mjs --list [filter] | --all | <mapId>...'); process.exit(1); }
  console.log('scanning arrival points...');
  const arrivals = await scanArrivals();
  const { bonfires } = await loadScriptData();
  let ok = 0, failed = 0;
  for (const id of ids) {
    const t0 = Date.now();
    try {
      const m = await exportMap(id, arrivals, { png2d: !flags.has('--no-2d'), bonfires });
      const solid = m.cells.filter(c => c.solid).length, pits = m.cells.filter(c => c.pit).length, empty = m.cells.filter(c => c.empty).length;
      console.log(`Map${String(id).padStart(3, '0')} ${m.width}x${m.height} solid=${solid} pits=${pits} empty=${empty} floor=${m.floorRange.join('..')} top<=${m.maxTop} events=${m.events.length} (${Date.now() - t0} ms) ${m.name}${m.missingSheets.length ? '  [no RTP: ' + m.missingSheets.join(', ') + ']' : ''}`);
      ok++;
    } catch (e) {
      console.error(`Map${String(id).padStart(3, '0')} FAILED: ${e.stack || e}`);
      failed++;
    }
  }
  console.log(`done: ${ok} ok, ${failed} failed -> ${OUT}`);
}

if (process.argv[1] && path.resolve(process.argv[1]) === fileURLToPath(import.meta.url)) await main();
