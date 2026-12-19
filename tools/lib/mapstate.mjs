// The VR mod's map build up to its analysis (opts.analysisOnly), keeping the build state M.
// Mirrors, step for step, vendor/bs2vr/BLACKSOULS_VR/app/src/mapbuild.js buildMapView() and mapmesh.js buildMapMesh():
// the mod's analysisOnly report leaves out what Minecraft needs most (how tall each solid stands: solidBase/solidTop, what kind
// of solid it is, which cells are empty void), so the stages are run here directly. If the mod's buildMapView/buildMapMesh
// change, update this file to match.
import { clockStairs } from './clock-tower.mjs';

const SRC = '../../vendor/bs2vr/BLACKSOULS_VR/app/src/';
const { withEventTiles, viewGrid, eventPieces, meshHintOptions } = await import(SRC + 'mapbuild.js');
const { analyzeMap, reachableCells } = await import(SRC + 'mapanalysis.js');
const { doorPictureHeight } = await import(SRC + 'sprites.js');
const H = await import(SRC + 'maphints.js');
const { prepareBuild } = await import(SRC + 'mapgen/setup.js');
const { classifyCells } = await import(SRC + 'mapgen/solids.js');
const { raiseLevels } = await import(SRC + 'mapgen/heights.js');
const { applyFalls } = await import(SRC + 'mapgen/falls.js');
const { placeStandees } = await import(SRC + 'mapgen/standees.js');
const { analysisReport } = await import(SRC + 'mapgen/report.js');

// Short VX door sheets, including secret bookcases. Match SpriteScale.DOOR_HEIGHT in the client.
export function shortDoor(name) { return /^!door1?$/i.test(name); }

// -> { M, report, ana, walk }  (report: what buildMapMesh(..., { analysisOnly: true }) returns)
export async function analyzeMapState({ map, grid, mapId, events, pageOf, seeds = [], open = null, extra = {} }) {
  // --- mapbuild.js buildMapView
  const laid = withEventTiles(grid, events, pageOf);
  const meshGrid = viewGrid(laid, mapId, events, open);
  map.__id = mapId;
  const ana = pageOf ? analyzeMap(map, grid, pageOf) : analyzeMap(map, grid);
  const walk = seeds.length ? reachableCells(map, laid, ana, [...seeds, ...H.walkedTo(mapId)]) : null;
  const doorH = new Map();
  await Promise.all([...ana.doorPics].map(async ([i, d]) => doorH.set(i,
    shortDoor(d.name) ? 1.5 : await doorPictureHeight(d.name, d.index).catch(() => 0))));
  const opts = {
    pits: ana.pits, gaps: ana.gaps, isDoorCell: (x, y) => ana.doors.has(x + y * grid.w), falls: ana.falls, lifts: ana.lifts, reach: walk?.reach,
    eventPieces: eventPieces(grid, events, pageOf),
    doorHeight: (x, y) => doorH.get(x + y * grid.w) || 0, ...meshHintOptions(mapId), ...clockStairs(mapId, grid), ...extra, analysisOnly: true,
  };
  // --- mapmesh.js buildMapMesh, up to `if (opts.analysisOnly) return analysisReport(M)`
  const M = { grid: meshGrid, opts };
  await prepareBuild(M);
  classifyCells(M);
  raiseLevels(M);
  applyFalls(M);
  placeStandees(M);
  return { M, report: analysisReport(M), ana, walk };
}
