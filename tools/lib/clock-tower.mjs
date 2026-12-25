// Lower to upper: left edge, first row and last row of each flight.
export const flights = [[33,58,60], [50,49,54], [44,41,45], [29,33,37], [23,23,29], [41,11,19]];

// The gold and dark flights are VX A5 floor art, not flagged ladders.
// Use the VR terrace solver's one tile per row, including its level landings.
export function clockStairs(mapId, grid) {
  if (grid.map.tileset_id !== 85) return;
  if (mapId === 157 && grid.w === 79 && grid.h === 79) {
    // All six flights must agree: a changed edge tile could join two landings.
    for (const [x, first, last] of flights) {
      for (let y = first; y <= last; y++) for (let i = 0; i < 3; i++)
        if (grid.tile(x + i, y, 0) !== 1621 + i || !grid.anyPassable(x + i, y)) return;
    }
    return { terraces: { stairs: [85,86,87] } };
  }
  if (mapId === 160 && grid.w === 60 && grid.h === 30) {
    // e6 goes straight to 43. There is no upper landing on this map for the solver to detect.
    for (let y = 0; y < 14; y++) if (grid.tile(36, y, 0) !== 1612 || !grid.anyPassable(36, y)) return;
    return { floorHints: [[36,0,36,13,14,0]] };
  }
}

// Wheels out over the void have no floor of their own. Keep their original horizontal
// positions, sampling the centre lane of the adjacent stairs or the nearest landing.
// The hangers meet the upper teeth, slightly inside the edge of each animated frame.
const rimHeight = new Map([['!$水車9',7.68],['!$水車14',4.77],['!歯車1',3.74],['!歯車2',1.81]]);

export function clockGears(grid, living, view) {
  if (!clockStairs(157, grid)) return;
  const rims = new Map();
  for (const place of living) {
    const ev = grid.map.events.get(place.id);
    const height = rimHeight.get(ev?.pages[0]?.graphic?.character_name);
    if (!height || place.y !== 0) continue;
    const [x, first, last] = flights.find(([, y]) => y <= ev.y) ?? flights.at(-1);
    place.y = 2 * view.floorAt(x + 1, Math.max(first - 1, Math.min(last + 1, ev.y)));
    rims.set(place.id, [place.x, place.z, place.y + height]);
  }
  return rims;
}

// VR mapgen/solids.js leaves clear cells invisible. The original still supports the player
// between the towers. Add a single collision layer AFTER faces, never across the R7 drop.
export function hiddenWalk(grid, fillCore) {
  if (grid.map.tileset_id !== 86 || grid.w !== 70 || grid.h !== 30) return;
  for (let x = 18; x <= 32; x++) {
    if (grid.tile(x,14,2) !== 120 || grid.tile(x,14,0) || grid.tile(x,14,1) || grid.region(x,14) ||
        grid.region(x,13) !== 7 || grid.region(x,15) !== 7 || !grid.anyPassable(x,14)) return;
  }
  fillCore(36,28,30,2,-1,0);
}

// Mesh vertices are float32. Consecutive samples of the same grade may straddle
// an exact half block, creating a false three-block change between tile centres.
export function rampHeight(y) {
  const half = Math.floor(y) + 0.5;
  return Math.abs(y - half) < 1e-5 ? half : y;
}
