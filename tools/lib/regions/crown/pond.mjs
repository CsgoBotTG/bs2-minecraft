import { sample, workshop } from '../../workshop.mjs';

// The missing panels are real openings in the causeway. In particular the
// eastern gap on 37 lines up on both sides, three cells before the last run.
// Runs use [first, last, row]. Returns use [column, first, last, side].
// The first row of a return can be a cap painted on the wall behind the rail.
const layouts = new Map([
  [37, {w:65, h:65, floor:10,
    runs:[[8,18,14], [6,18,19], [26,27,14], [33,52,14], [26,52,19], [56,64,14], [56,64,19]],
    returns:[[28,4,14,0], [32,4,14,1], [25,13,19,0], [7,6,14,1],
      [5,6,14,0], [2,15,64,0], [6,22,64,1], [64,4,12,1], [64,20,32,0]]}],
  [64, {w:40, h:30, floor:0,
    runs:[[0,19,12], [0,23,17]], returns:[[20,9,12,0], [24,9,17,1]]}],
  [65, {w:45, h:110, floor:0,
    runs:[[1,19,1], [23,43,1], [1,19,39], [23,43,39]], returns:[[0,0,39,0], [44,0,39,1]]}],
]);

export function pond(mapId, grid, quads, picture, prepare) {
  const layout = layouts.get(mapId);
  if (!layout || layout.w !== grid.w || layout.h !== grid.h || grid.map.tileset_id !== 34) return quads;
  const {runs, returns, floor} = layout;
  const shop = workshop(quads, picture, prepare);
  const old = new Set();
  const art = quads.filter(q => !q.solid && !q.detail && q.atlas === 0 && !q.n[1] &&
    (q.c[1] === floor+1 || q.c[1] === floor+3));

  // The straight section of the ironwork has a blue coping above the recessed
  // panel. End tiles have different crops and can also contain a return face.
  const [a,,row] = runs[0];
  const source = art.filter(q => q.n[2] === 1 && q.c[0] === 2*a+5 && Math.floor(q.c[2]/2) === row);
  const panel = source.find(q => q.c[1] === floor+1);
  const head = source.find(q => q.c[1] === floor+3);
  if (!panel || !head || grid.tile(a+2,row,2) !== 395) return quads;
  const metal = {
    face:sample(panel), dark:sample(panel,11,2,20,10),
    edge:sample(panel,0,20,8,26), cap:sample(head,9,16,23,25),
    foot:sample(panel,8,13,24,20),
  };
  const corners = new Set();
  for (const [x,start,end,side] of returns) {
    const first = start + (mapId === 65 || (mapId === 37 && start < 15) ? 1 : 0);
    const cells = Array.from({length:end-start+1}, (_,i) => i+start);
    if (!cells.every(z => grid.tile(x,z,2) ===
        (z === start ? 376 : z === end && z !== grid.h-1 ? 392 : 384)+side &&
        !grid.anyPassable(x,z))) continue;
    const panels = art.filter(({c}) => Math.floor(c[0]/2) === x &&
      c[2] >= 2*first && c[2] < 2*(end+1));
    if (!panels.some(q => q.n[0])) continue;
    for (const q of panels) {
      // These small end faces are decals on the north retaining wall.
      if (mapId === 37 && start < 7 && q.n[2] === -1 && q.c[2] < 2*first+.1) continue;
      old.add(q);
    }
    // At the west edge VR alternates between the height of the bridge and
    // the water ten blocks below. Keep the low panels mapped onto the
    // embankment, and support the new rail at the level of the timber deck.
    if (mapId === 37 && (x === 2 || x === 5)) {
      for (let z=first; z<=end; z+=2) {
        shop.post(2*x+1,2*z+1,0,floor,1,1,metal.dark);
        shop.post(2*x+1,2*z+1,floor-.5,floor,1.58,1.3,metal.foot);
      }
    }
    railing(shop, metal, floor, first, end, x, true);
    if (mapId === 64) corners.add(end);
  }
  for (const [left,right,z] of runs) {
    const cells = Array.from({length:right-left+1}, (_,i) => left+i);
    // The south-east run on 65 meets its return without an end tile.
    const openEnd = right === grid.w-1 || (mapId === 65 && z === 39 && right === 43);
    if (!cells.every(x => !grid.anyPassable(x,z) &&
      grid.tile(x,z,2) === (x === left && x !== 0 ? 394 : x === right && !openEnd ? 396 : 395))) continue;
    const fronts = art.filter(({c}) => c[0] >= 2*left && c[0] < 2*(right+1) && Math.floor(c[2]/2) === z);
    if (!cells.every(x => [1,3].every(h => fronts.some(q =>
      q.n[2] === 1 && q.c[1] === floor+h && Math.floor(q.c[0]/2) === x)))) continue;
    for (const q of fronts) old.add(q);
    railing(shop, metal, floor, left, right, z, false, corners.has(z));
    if ((mapId === 37 && z === 19) || (mapId === 64 && z === 17))
      deckEdge(grid, shop, floor, cells, z);
  }

  if (mapId === 64 && old.size) forestMouth(grid, quads, shop);
  return old.size ? quads.filter(q => !old.has(q)) : quads;
}

// The original 387 top tile is passable. VR paints water there, leaving a red
// strip between the last board and the parapet. Extend only the timber deck,
// keeping the same surface height and the four exit cells at the seam.
function deckEdge(grid, {paint,face}, floor, cells, z) {
  for (const x of cells) {
    const id = grid.tile(x,z-2,2);
    if (![19,20,21,22].includes(id) || !grid.anyPassable(x,z-1)) continue;
    const wood = paint(2*x+1,floor,2*z-3);
    // Lap the edge over the last board: from a low camera even the small
    // vertical offset of the overlay exposes a bright line of water.
    if (wood) face([2*x+1,floor+.016,2*z],[1,0,0],[0,0,-1],[0,1,0],2,2.075,wood);
  }
}

function railing({beam,post,face,turned}, metal, floor, first, last, row, turn=false, corner=false) {
  const middle = 2*row+1;
  const at = (u,h,v=0) => turn ? [middle-v,floor+h,u] : [u,floor+h,middle+v];
  const start = 2*first, end = 2*last+2;
  for (let u=start; u<end; u+=4) {
    const stop = Math.min(end,u+4);
    // beam() uses X as its width for north-south runs.
    const bar = (h,w,d,mat) => {
      const joint = corner && stop === end && d < 2 ? .5 : 0;
      beam(at(u,h),at(stop+joint,h),turn ? d : w,turn ? w : d,mat);
    };
    bar(.11,.22,2,metal.foot);
    bar(.69,.9,.68,metal.dark);
    bar(1.19,.17,.92,metal.edge);
  }
  for (let u=start+1; u<end; u+=2) {
    for (const s of [-1,1]) {
      const right = turn ? [0,0,s] : [s,0,0];
      const normal = turn ? [-s,0,0] : [0,0,s];
      face(at(u,.21,s*.352),right,[0,1,0],normal,2,.92,metal.face);
    }
    const terminal = u === start+1 || (!corner && u === end-1);
    if (!terminal && (u-start)%4 !== 1) continue;
    const [x,,z] = at(u,0);
    const top = floor + (terminal ? 1.94 : 1.37);
    const w = terminal ? .91 : .56;
    post(x,z,floor,top,turn ? 1.06 : w,turn ? w : 1.06,metal.dark);
    post(x,z,top-.12,top+.02,turn ? 1.15 : w+.12,turn ? w+.12 : 1.15,metal.edge);
    post(x,z,top+.02,top+.21,turn ? 1.21 : w+.21,turn ? w+.21 : 1.21,metal.cap);
    if (terminal) {
      post(x,z,floor,floor+.38,1.18,1.28,metal.foot);
      turned(x,z,top+.21,.47,[[top+.38,.34,metal.dark],[top+.78,.055,metal.cap]],metal.cap);
    }
  }
}

// Tile 261 has the caps baked into the ground. Underlay the plain forest
// floor so the raised caps won't cast a second, painted image at their feet.
function forestMouth(grid, quads, {paint,face,turned,cutout,beam}) {
  if (grid.tile(23,6,2) !== 261) return;
  const stalk = paint(47,0,13,16,27,19,30);
  const ochre = paint(47,0,13,7,15,15,18);
  const top = paint(47,0,13,10,12,13,15);
  const shadow = paint(47,0,13,10,19,13,21);
  const ground = paint(45,0,13);
  if (!stalk || !ochre || !top || !shadow || !ground) return;
  for (const [col,row] of [[23,1],[21,2],[22,4],[22,5],[23,6],[21,7],[23,8]]) {
    if (grid.tile(col,row,2) !== 261) continue;
    face([col*2+1,.012,row*2+2],[1,0,0],[0,0,-1],[0,1,0],2,2,ground);
    const side = col===23 || (col===22 && row===5) ? 1 : -1;
    for (const [u,v,r] of [[.77,.57,.22],[.77,1.21,.21],[.31,1.76,.18]]) {
      const x = col*2+1+side*u, z = row*2+v;
      turned(x,z,0,.32*r,[
        [.84*r,.2*r,stalk], [.92*r,r,shadow],
        [1.44*r,.57*r,ochre], [1.56*r,.23*r,top],
      ],top);
    }
  }

  // Break up the square treeline with overhanging fir boughs. Use the actual
  // cutout tips at the shoreline, not the opaque, ground-backed wall tiles.
  const tip = quads.find(q => !q.solid && !q.detail && !q.atlas && q.n[2] === 1 &&
    q.c[1] === 1 && Math.abs(q.c[0]-49)<.05 && Math.abs(q.c[2]-18)<.05);
  if (!tip || grid.tile(24,8,2) !== 80) return;
  const leaves = sample(tip,0,0,32,25);
  const reverse = [leaves[2],leaves[1],leaves[0],leaves[3]];
  const pine = sample(tip,14,1,31,14), deep = sample(tip,20,11,30,17);
  // The shorter fir tiles end at four blocks in an abrupt, flat cap.
  for (const [x,z,r,h] of [[43,13,1.4,3.8],[43,9,1.26,2.9],[41,3,1.58,4.4],
    [49,13,1.56,4.1],[49,9,1.31,3.2],[49,5,1.58,4.8],[49,1,1.32,3.3]]) {
    turned(x,z,3.63,r,[
      [4.1,r*.97,deep],[4+h*.38,r*.46,pine],
      [4+h*.4,r*.76,deep],[4+h*.68,r*.34,pine],
      [4+h*.7,r*.49,deep],[4+h,.05,pine],
    ],pine);
  }
  for (const [x,z,side,y,length] of [
    [41.8,15,1,5.6,2.4], [49,13,-1,4.9,2.75], [49,9,-1,5.7,3.8],
    [43,9,1,4.69,2.15], [41.8,6.9,1,6.3,3.1], [50,3.1,-1,4.85,3.2],
  ]) {
    beam([x,y,z],[x+side*length,y-.55,z],.15,.18,shadow);
    for (const s of [-1,1]) {
      // The trailing end rises back into the trunk. Both sides are visible
      // when returning from the forest.
      const along = [-s*.96,.28*s*side,0];
      const up = [.224*side,.768,-.6*s];
      const normal = [-.168*side,-.576,-.8*s];
      cutout([x+side*length*.55,y-1.62,z+s*1.03],along,up,normal,
        length*1.32,1.85,along[0]*side > 0 ? reverse : leaves);
    }
  }
}
