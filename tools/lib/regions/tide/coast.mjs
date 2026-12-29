import { workshop, sample } from '../../workshop.mjs';
import { depths } from './depths.mjs';
import { sea } from './sea.mjs';
import { hotel } from './hotel.mjs';
import { wood } from './wood.mjs';

export function coast(mapId, grid, quads, picture, prepare) {
  if (mapId === 11) quads = wrecks(grid, quads, picture, prepare);
  if (mapId === 13) quads = erebus(grid, quads, picture, prepare);
  if (mapId === 14 || mapId === 15) quads = holds(mapId, grid, quads, picture, prepare);
  if (mapId === 26 || mapId === 201) return beach(mapId, grid, quads, picture, prepare);
  if (mapId === 28) quads = lagoon(grid, quads, picture, prepare);
  if (mapId === 32) return winterSquare(grid, quads, picture, prepare);
  if (mapId === 107) return snowBank(grid, quads, picture, prepare);
  if (mapId === 139) quads = reef(grid, quads, picture, prepare);
  if ([13,14,15,139,141,196,197].includes(mapId)) return depths(mapId, grid, quads, picture, prepare);
  if ([112,114,199].includes(mapId)) return hotel(mapId, grid, quads, picture, prepare);
  if ([10,11,28,117,118,119,120,122,123,124,125,140].includes(mapId)) return sea(mapId, grid, quads, picture, prepare);
  if ([31,108,109,180].includes(mapId)) return carroll(mapId, grid, quads, picture, prepare);
  return quads;
}

// Across a pair of curved sections. Keep the four corners (and the grain)
// together even when one end of the plank is narrower than the other.
function planking(quads, prepare) {
  return (a, b, c, d, [l, t, r, bottom]) => {
    const [x,y,z] = b.map((v,i) => v - a[i]);
    const [u,v,w] = d.map((k,i) => k - a[i]);
    quads.push(prepare({
      p: [a,b,c,d], n: [y*w-z*v, z*u-x*w, x*v-y*u],
      uv: [[l,t],[l,bottom],[r,bottom],[r,t]],
      atlas: 0, solid: false, detail: true, decal: true, both: true, lampGain: 1,
    }));
  };
}

function beach(id, grid, quads, picture, prepare) {
  const remove = new Set();
  const kit = workshop(quads, picture, prepare);
  const plank = planking(quads, prepare);
  const flooded = id === 201;
  // The two southern boats drift west after the flood. The one on the
  // headland faces the opposite way. All three are drawn in six pieces.
  let timber;
  for (const [x,y,dir] of [[flooded ? 9 : 11,57,1], [flooded ? 11 : 12,59,1], [18,42,-1]]) {
    const X = 2*x + 3, Z = 2*y + 2;
    const boat = quads.filter(q => !q.solid && !q.detail && q.atlas === 0 &&
      Math.abs(q.n[2]) === 1 && Math.abs(q.c[2] - Z - 1) < .06 && Math.abs(q.c[0]-X) <= 2);
    const art = [];
    for (let j = 0; j < 2; j++) for (let i = 0; i < 3; i++) {
      if (grid.anyPassable(x+i,y+j) || grid.tile(x+i,y+j,2) !== (dir > 0 ? 808 : 811) + 8*j + i) continue;
      const front = boat.find(q => q.n[2] === 1 && q.c[0] === 2*(x+i)+1 && Math.abs(q.c[1]+2*j-2.8125) < .01);
      if (front) art.push(front);
    }
    if (art.length !== 6 || boat.length !== 12) continue;
    for (const q of boat) remove.add(q);
    timber = {
      hull: sample(art[4],2,15,30,23), rail: sample(art[4],12,11,30,14),
      seat: sample(art[1],3,21,30,31), dark: sample(art[4],13,1,29,9),
    };
    skiff(kit, plank, X, Z, dir, timber, y === 59);
  }
  if (timber) landing(grid, kit.post, timber, flooded, wood(quads, prepare).limb);
  if (flooded) drownedTrees(grid, quads, prepare, remove);
  else {
    palms(grid, quads, kit, picture, prepare, remove);
    southMangrove(grid, quads, prepare, remove);
  }
  return quads.filter(q => !remove.has(q));
}

function skiff({beam}, plank, X, Z, dir, {hull, rail, seat, dark}, oar) {
  // Stations from stem to transom: distance, half-beam and sheer height.
  const stations = [[-2.93,.06,1.42],[-2.25,.84,1.17],[-1.24,1.39,.96],
    [.04,1.69,.83],[1.68,1.53,.99],[2.65,1.25,1.13]];
  function frame([x,w,h], side) {
    const point = (k,y) => [X + dir*x*k, y, Z + side*w*k];
    return [point(.64,-.14),point(.9,h*.42),point(1,h-.13),point(1,h),
      point(.91,h),point(.91,h-.13),point(.78,.26),point(.61,.14)];
  }
  function join(a,b) {
    [hull,hull,rail,rail,rail,dark,dark].forEach((mat,i) =>
      plank(a[i+1],a[i],b[i],b[i+1],mat));
  }
  const frames = stations.map(s => [frame(s,-1),frame(s,1)]);
  for (let i = 1; i < frames.length; i++) {
    const [a,b] = frames[i-1], [c,d] = frames[i];
    join(a,c);
    join(b,d);
    plank(a[7],b[7],d[7],c[7],dark);
  }
  join(...frames[0]);
  join(...frames.at(-1));
  // Leave the middle between the thwarts clear for 26/e18 and e26.
  for (const [x,w] of [[-1.21,1.13],[1.38,1.31]])
    beam([X+dir*x,.72,Z-w],[X+dir*x,.72,Z+w],.47,.14,seat);
  beam([X-dir*2.88,1.33,Z],[X-dir*2.94,1.58,Z],.16,.16,rail);
  if (oar) {
    beam([X-2.06,1.26,Z+.64],[X+1.53,.79,Z+.64],.1,.11,rail);
    beam([X+1.49,.79,Z+.64],[X+2.42,.66,Z+.64],.12,.34,seat);
  }
}

function rope(limb,a,b,sag,mat,steps=4) {
  limb(Array.from({length:steps+1}, (_,k) => {
    const t = k/steps;
    return [...a.map((v,i) => v + (b[i]-v)*t - (i === 1 ? 4*t*(1-t)*sag : 0)),.06];
  }),mat);
}

function landing(grid, post, {hull, rail, dark}, flooded, limb) {
  function pile(x,z,h) {
    if (grid.anyPassable(Math.floor(x/2),Math.floor(z/2))) return;
    post(x,z,-.18,h,.38,.38,dark);
    post(x,z,h,h+.06,.4,.4,hull);
    for (const dy of [.18,.29,.4]) post(x,z,h-dy,h-dy+.08,.45,.44,rail);
  }
  // Frame the ripple, without putting a board over the dive at (6,38).
  for (const sign of [-1,1]) {
    const z = 77 + sign*1.52;
    const high = sign < 0 ? 2.85 : 1.53;
    pile(13.45,z,high);
    pile(10.27,z,high*.52);
    rope(limb,[10.27,high*.52-.31,z],[13.45,high-.27,z],high*.46,rail,8);
  }
  if (!flooded) return;
  // Keep the breaks in the flooded pier and the transverse jump routes.
  // Pairs of sawn piles sit in water just OUTSIDE the intact sections.
  for (const [x,y] of [[15,65],[15,61],[15,57],[16,52],[12,46],[12,43],[12,40],[12,35],[12,29],[14,14]]) {
    if (grid.tile(x,y,0) !== 1556) continue;
    for (const sign of [-1,1]) pile(2*x+1+1.24*sign,2*y+1,sign < 0 ? .74 : 1.07);
  }
  for (const sign of [-1,1]) {
    const z = 77 + sign*1.26;
    for (const x of [15.1,19.1,23.1]) pile(x,z,1.24);
    for (const x of [15.1,19.1]) rope(limb,[x,.92,z],[x+4,.92,z],.43,rail);
  }
}

// The south edge cuts off the bottom row of the mangrove. The exporter
// splits the left column off as a separate cross and centres the other
// three on x=43, putting a slice through the path from 93.
function southMangrove(grid, quads, prepare, remove) {
  if (grid.anyPassable(20,69) || grid.anyPassable(21,69)) return;
  const tree = [], art = [];
  const near = quads.filter(q => !q.solid && !q.detail && q.atlas===0 && q.both &&
    q.c[2]>=137 && q.c[0]>=39 && q.c[0]<=45);
  for (let j=0; j<4; j++) for (let i=0; i<4; i++) {
    if (grid.tile(19+i,69-j,2)!==792+i-8*j) return;
    const h=1+2*j+(i===0?2:0);
    const front=near.find(q => q.n[2]===1 && q.c[0]===39+2*i && q.c[1]===h && q.c[2]===139);
    const side=near.find(q => q.n[0]===1 && q.c[0]===(i?43:39) && q.c[1]===h &&
      q.c[2]===(i?143-2*i:139));
    if (!front || !side || !front.uv.every(([u,v],k) =>
      u===side.uv[k][0] && v===side.uv[k][1])) return;
    tree.push(front,side);
    art.push(front);
  }
  for (const q of tree) remove.add(q);
  const {limb,crown}=wood(quads,prepare);
  const bark=sample(art[1],26,17,31,29), shade=sample(art[5],10,22,17,29);
  const green=sample(art[6],7,8,19,17), tip=sample(art[14],3,14,14,24);
  // Only the two blocked tiles support the trunk. Roots end before the
  // last row of walkable sand, including the easternmost transfer.
  limb([[42,.02,139,.78],[41.72,2.4,139,.58],[42.28,4.52,138.6,.41],
    [41.66,6.45,138.2,.22]],bark,6);
  for (const s of [-1,1]) {
    limb([[41.9,1.58,139,.36],[42+s*.75,.47,138.66,.28],[42+s*1.76,.04,138.37,.11]],bark,6);
    limb([[42,3.55,138.8,.38],[42+s*1.67,4.38,138.5,.28],[42+s*2.35,5.51,138,.12]],bark,6);
    crown(42+s*2.16,5.6+s*.32,138.1,1.94,1.56,1.76,green,s*.33);
  }
  crown(42,5.06,137.23,1.68,1.42,1.12,shade,-.35);
  crown(41.8,7.15,138,2.46,1.6,1.96,tip,-.62);
}

function palms(grid, quads, {turned}, picture, prepare, remove) {
  // VXTileB 107–124. Keep the two original halves of the crown, folding
  // the lower fronds away from the stem instead of crossing two flat trunks.
  for (const [x,y] of [[17,66],[17,56],[20,49],[13,43],[17,33],[17,9]]) {
    const X = 2*x+2, Z = 2*y+1;
    const tree = quads.filter(q => !q.solid && !q.detail && q.atlas === 0 &&
      (q.n[2] === 1 && q.c[2] === Z && Math.abs(q.c[0]-X) === 1 ||
       q.n[0] === 1 && q.c[0] === X && Math.abs(q.c[2]-Z) === 1));
    const front = tree.filter(q => q.n[2] === 1);
    if (tree.length !== 12 || front.length !== 6) continue;
    const tile = (side,row) => front.find(q => q.c[0] === X+side && q.c[1] === 2*row+1);
    if (![0,1,2].every(j => [0,1].every(i => grid.tile(x+i,y-j,2) === 123-8*j+i &&
      (j || !grid.anyPassable(x+i,y)) && tile(2*i-1,j)))) continue;
    for (const q of tree) remove.add(q);
    const bark = sample(tile(-1,0),29,1,32,28);
    const ring = sample(tile(1,0),0,4,4,15);
    turned(X,Z,0,.61,[[.47,.48,bark],[1,.34,ring],[2.43,.31,bark],
      [2.62,.35,ring],[3.75,.28,bark],[4.19,.46,ring]],ring);
    for (let i=0; i<6; i++) {
      const angle = x + y*.4 + i*Math.PI/3, dx = Math.cos(angle), dz = Math.sin(angle);
      const side = i%2 ? 1 : -1;
      const right = [dx*side,0,dz*side], n = [-dz*side,0,dx*side];
      const leaf = (row,d,h,w,height,slope,mat) => quads.push(prepare({
        ...picture([X+dx*d,h,Z+dz*d],right,[-dx*slope,1,-dz*slope],n,w,height,
          sample(tile(side,row),...mat),0), detail:true, decal:true, both:true,
      }));
      leaf(2,1.35,3.98,2.7,i%2 ? 2.07 : 2.6,.18,[0,0,32,32]);
      leaf(1,1.82,2.59,2.19,1.52,.38,side > 0 ? [6,0,32,28] : [0,0,26,28]);
    }
  }
}

// On 201 only the top two courses of the drowned trees break the surface.
// Fold intact 4x2 crowns around the original fork; clipped edge trees keep
// their source silhouettes.
function drownedTrees(grid, quads, prepare, remove) {
  for (const [x,y] of [[20,61],[23,56],[24,51],[19,50],[24,44],
    [18,38],[20,34],[21,28],[17,24],[24,19],[19,15]]) {
    const X = 2*x+4, Z = 2*y+3;
    const tree = quads.filter(q => !q.solid && !q.detail && q.atlas === 0 &&
      Math.abs(q.n[2]) === 1 && Math.abs(q.c[2]-Z) < .06 && Math.abs(q.c[0]-X) < 4);
    if (tree.length !== 16) continue;
    const art = [];
    for (let j=0; j<2; j++) for (let i=0; i<4; i++) {
      const t = tree.find(q => q.n[2] === 1 && q.c[0] === 2*(x+i)+1 && q.c[1] === 3-2*j);
      if (t && grid.tile(x+i,y+j,2) === 768+i+8*j && !grid.anyPassable(x+i,y+j)) art.push(t);
    }
    if (art.length !== 8) continue;
    for (const q of tree) remove.add(q);
    for (let k=0; k<4; k++) {
      const angle = k*Math.PI/2 + Math.sin(y)*.38;
      const dx = Math.cos(angle), dz = Math.sin(angle);
      const point = (i,j) => {
        const u=(i-2)*[1.19,1.66,1.81][j];
        const d=[.1,2.13,2.54][j]*(1-((i-2)/2)**2);
        return [X+u*dx-d*dz,[4.1,2.24,-.15][j],Z+u*dz+d*dx];
      };
      for (let j=0; j<2; j++) for (let i=0; i<4; i++) quads.push(prepare({
        ...art[i+4*j], p:[point(i,j),point(i,j+1),point(i+1,j+1),point(i+1,j)],
        n:[-dz,.4,dx], detail:true, decal:true, both:true,
      }));
    }
  }
}

// Leave transparent A5 barriers intact for riverEdges, which strips their
// visible faces after collision is baked. WaterMesh draws the river and
// its still fallback below the deck, at the same height as the boats.
function carroll(id, grid, input, picture, prepare) {
  const bank = id === 109 || id === 180;
  const water = input.find(q => q.solid && q.n[1] === 1 && q.c[0] === 1 && q.c[2] === 1 &&
    q.c[1] === 12 && grid.tile(0,0,0) === 1544);
  const boards = input.find(q => q.atlas === 0 && (bank
    ? !q.solid && q.n[0] === 1 && Math.abs(q.c[0]-27.98) < .01 && q.c[2] === 97
    : q.solid && q.n[1] === 1 && q.c[0] === (id === 31 ? 33 : 81) && q.c[2] === (id === 31 ? 109 : 29)));
  if (!boards || !bank && !water) return input;
  const lampFoot = id === 31 && grid.tile(30,25,2) === 100 && !grid.anyPassable(30,25)
    && input.find(q => q.c[0] === 61 && q.c[1] === 4 && q.c[2] === 51 && q.n[1] === 1);
  const tree = bank && treeArt(id,grid,input);
  const soil = bank && input.find(q => q.c[0] === 11 && q.c[1] === 4 && q.c[2] === 27 && q.n[1] === 1);
  const quads = [];
  for (const q of input) {
    if (tree?.faces?.has(q)) continue;
    const x = Math.floor((q.c[0]-q.n[0]*.05)/2), z = Math.floor((q.c[2]-q.n[2]*.05)/2);
    const base = grid.tile(x,z,0), tile = grid.tile(x,z,2);
    if (bank && !q.solid && q.atlas === 0 && q.c[2] >= 54 && q.c[1] === 1 &&
      (q.c[0] > 26 && q.c[0] < 28 && tile === 613 || q.c[0] > 34 && q.c[0] < 36 && tile === 615)) continue;
    if (id === 31 && q.solid && !grid.anyPassable(x,z)) {
      if (lampFoot && x === 30 && z === 25) {
        if (q === lampFoot) quads.push(prepare({...q,p:q.p.map(([u,,v])=>[u,0,v])}));
        continue;
      }
      // Short stone caps on the five approaches, not full-height walls.
      // Compress only the part above the adjacent curb. The lower courses
      // still follow the ramp, including differences in the bank heights.
      const curb = base >= 6562 && base <= 6572 && [869,871,884].includes(tile);
      // Where a board is missing the adjoining rail has lost the slope
      // reference. Fit its top to the previous rung of the main descent.
      const broken = (x === 54 && z === 41 || x === 50 && (z === 44 || z === 48)) &&
        [869,871,877].includes(tile);
      if (curb || broken) {
        const sill = curb ? (z >= 61 ? -3 : 1) : .7-(z-37)*4/17;
        if (q.p.some(p=>p[1]>sill)) {
          quads.push(prepare({...q,p:q.p.map(([u,h,v])=>[u,h<=sill ? h : sill+(h-sill)*.1,v])}));
          continue;
        }
      }
    }
    const ditch = bank && base >= 3680 && base < 3728;
    if (!q.solid || q.c[1] <= 0 && !ditch || grid.anyPassable(x,z)) {
      quads.push(q);
      continue;
    }
    const lantern = id === 31 && x === 30 && z === 23 && tile === 84;
    const backing = water && base === 1544 && lantern;
    if (backing || ditch) {
      const depth = ditch && soil ? -.96 : 0;
      if (q.n[1] === 1) quads.push(prepare({...q,uv:lantern ? water.uv : q.uv,p:q.p.map(([u,,v]) => [u,depth,v])}));
      continue;
    }
    quads.push(q);
  }
  const kit = workshop(quads, picture, prepare);
  if (boards) {
    const mat = bank
      ? [sample(boards,18,1,31,7),sample(boards,18,6,31,8),sample(boards,22,2,27,5)]
      : [sample(boards,0,1,32,6),sample(boards,0,5,32,8),sample(boards,5,2,18,5)];
    spans(id, grid, kit, mat, quads);
    if (id === 31 && grid.tile(30,23,2) === 84 && !grid.anyPassable(30,23)) {
      // e25 illuminates the lantern at z=48.05.
      const front = input.find(q => q.c[0] === 61 && q.c[1] === 1 && q.c[2] === 48 && q.n[2] === 1);
      if (front && lampFoot) {
        const metal = sample(lampFoot,14,1,18,8), trim = sample(lampFoot,6,26,10,29);
        const glass = sample(front,13,18,18,22);
        kit.turned(61,51,0,.62,[[.14,.62,trim],[.26,.46,metal],[.73,.39,metal],
          [.85,.39,trim],[1.04,.21,metal],[3.82,.16,metal],[3.98,.25,trim],
          [4.08,.24,metal],[4.66,.35,glass],[4.72,.44,trim],[5.16,.06,metal]],trim);
        // The tall lamp has a lower light hanging over the river. Keep
        // the grass between its foot and the bank clear for the player.
        kit.beam([61,3.8,51],[61,3.8,47.22],.16,.18,metal);
        kit.beam([61,2.54,51],[61,3.8,49.34],.16,.18,metal);
        kit.post(61,47.51,1.69,3.8,.07,.07,metal);
        kit.turned(61,47.51,.29,.12,[[.54,.39,metal],[.64,.45,trim],[1.09,.48,glass],
          [1.15,.54,metal],[1.21,.55,trim],[1.73,.11,sample(front,14,10,18,13)]],trim);
      }
    }
  }
  if (tree) clearingTree(tree, wood(quads, prepare));
  if (soil) meadow(grid, kit, soil);
  return quads;
}

// Explicit abutments and piers. Distances and elevations are in blocks.
// The rope follows each bridge's own slope, including the well descent.
function spans(id, grid, {beam,post}, [timber,iron,cord], quads) {
  function run(alongX, edge, points, foot) {
    const at = (u,h) => alongX ? [u,h,edge] : [edge,h,u];
    const valid = ([u,h]) => {
      const [x,,z] = at(u,h);
      return !grid.anyPassable(Math.floor(x/2),Math.floor(z/2));
    };
    for (let i=0; i<points.length; i++) {
      const [u,h] = points[i];
      if (!valid(points[i])) continue;
      const [x,,z] = at(u,h);
      const high = h + (i===0 || i===points.length-1 ? 1.86 : 1.54);
      post(x,z,h+foot,high,.36,.36,timber);
      post(x,z,high-.17,high-.08,.43,.43,iron);
      post(x,z,h+1.12,h+1.28,.42,.42,cord);
      if (!i || !valid(points[i-1])) continue;
      const [v,b] = points[i-1];
      beam(at(v,b+1.17),at(u,h+1.17),.16,.19,timber);
      beam(at(v,b+.46),at(u,h+.46),.2,.22,iron);
      beam(at(v,b+.48),at(v+1.1,b+1.17+(h-b)*1.1/(u-v)),.14,.16,timber);
    }
  }
  function across(edges,start,end) {
    const n = Math.ceil((end-start)/8);
    for (const edge of edges) run(true,edge,Array.from({length:n+1},(_,i) => [start+i*(end-start)/n,0]),-.13);
  }
  if (id === 108) {
    across([63.47,70.53],.52,73.45);
    // Leave the eastern rail open at the beast's leap (45,13) → (42,13).
    run(false,79.48,[[.65,0],[9,0],[17,0],[25,0],[33,0],[41,0],[49,0],[57,0]],-.14);
    run(false,86.52,[[.65,0],[9,0],[17,0],[22,0]],-.14);
    run(false,86.52,[[33,0],[41,0],[49,0],[57,0]],-.14);
    // The broken planks start at the intact centre lane. Their outer
    // ends sit inside the invisible river wall, so keep a deck anchor
    // for riverEdges when the exporter culls the buried faces.
    for (const [x,z,s] of [[17,66,-1],[65,68,1]]) {
      const col = Math.floor(x/2), row = Math.floor((z+s)/2);
      if (grid.tile(col,row,2)!==876 || grid.anyPassable(col,row) ||
          grid.tile(col,33,2)!==875 || !grid.anyPassable(col,33)) continue;
      const start = quads.length;
      beam([x-.64,-.10,z-s*.08],[x-.64,.28,z+s*1.17],.41,.15,timber);
      beam([x+.63,-.10,z-s*.08],[x+.63,.51,z+s*.85],.34,.14,timber);
      for (let i=start; i<quads.length; i++) quads[i].brokenDeck = [col,33,row];
    }
  } else if (id === 31) {
    across([21.46,28.54],24.5,91.5);
    across([55.46,62.54],36.5,51.5);
    across([55.46,62.54],70.5,91.5);
    for (const edge of [133.46,136.54]) run(true,edge,[[.5,-8],[5.5,-8]],-.2);
    for (const [a,b,start,end,top,bottom,count] of [
      [31.46,34.54,100,130,0,-8,5],[101.46,108.54,72,106,0,-4,5],[177.46,182.54,124,132,-4,-8,2],
    ]) for (const edge of [a,b]) {
      const points = Array.from({length:count+1}, (_,i) => {
        const u = start+.46+i*(end-start-.92)/count;
        return [u,top+(bottom-top)*(u-start)/(end-start)];
      });
      run(false,edge,points,-.2);
    }
  } else {
    for (const edge of [27.67,34.33]) run(false,edge,
      [55.4,61,69,77,85,93,101,109,117,125,133,139.5].map(z => [z,0]),-.15);
  }
}


// 109 and 180 share one 8x11 picture. VR cuts it into separate islands
// at three different depths, attaching parts of the canopy to the ground.
function treeArt(id,grid,input) {
  for (let j=0; j<11; j++) for (let i=0; i<8; i++) {
    if (grid.tile(12+i,2+j,2) !== 256+i+8*j) return;
    if (i>=2 && i<=4 && j>=9 && grid.anyPassable(12+i,2+j)) return;
  }
  const faces = new Set(input.filter(q => !q.solid && !q.detail && q.atlas === 0 &&
    q.c[0]>=24 && q.c[0]<=40 && q.c[1]<=18 && q.c[2]>=18 && q.c[2]<=26));
  const front = [...faces].filter(q => q.n[2]===1 && q.c[0]===31 && q.c[2]>25);
  const tile = h => front.find(q=>q.c[1]===h);
  if (![3,5,11,13,15].every(tile)) return;
  return {faces,bark:sample(tile(5)),shade:sample(tile(3),18,2,30,30),
    snow:id===180 && sample(tile(13),19,19,24,23),
    leaves:id===109 && [sample(tile(11)),sample(tile(13)),sample(tile(15))]};
}

function clearingTree({bark,shade,leaves,snow},{limb,crown}) {
  // All six roots end within the original blocked rectangle [28,34] x
  // [22,26]. Alice and the alternate encounter occupy (15,14) just south.
  limb([[31,0,24,1.77],[31.15,1.43,24.1,1.31],[30.87,4.9,24,1.07],
    [31.25,8.48,24.14,.91],[30.72,12,24,.52],[31,14.7,23.5,.29],
    [30.07,16.76,23.21,.074]],bark,8);
  for (const [x,z,r] of [[28.17,25.39,.55],[30.26,25.86,.4],[33.73,25.62,.49],
    [33.8,23.13,.53],[31.4,22.17,.39],[28.24,22.35,.42]]) {
    limb([[31,2.4,24,.95],[(x+31)/2,.65,(z+24)/2,r],[x,.03,z,.11]],shade,6);
  }
  // Following the fork of the original bare tree. Each arm carries a
  // smaller twig and either a handful of leaves or a trace of snow.
  for (const [i,[height,dx,dz,bend,out]] of [
    [6,-6.18,1.6,2.16,-.52],[7.3,7,-.55,2.1,1.58],[6.68,-1.43,-5.27,1.56,2.7],
    [8.14,2.47,5.33,1.63,1.85],[9.63,-5.62,-2.14,1.48,2],
    [10.33,4.76,-3.47,1.52,2.81],[11,-3.93,2.83,1.93,1.29],
    [11.81,3.54,2.08,1.7,2.5],
  ].entries()) {
    const n=i%2 ? 1 : -1;
    const point=(k,h,r,d=0)=>[31+dx*k-dz*d,height+h,24+dz*k+dx*d,r];
    limb([point(0,0,.64),point(.44,bend,.43,-.1),point(.88,bend+.39,.26),
      point(1,bend+out,.09)],bark,6);
    limb([point(.48,bend,.31,-.1),point(.63,bend+1.12,.16,-.21),
      point(.57,bend+2.55,.064,-.18)],shade);
    limb([point(.79,bend+.26,.24),point(.93,bend+1,.13,.21),
      point(1.11,bend+.74,.043,.27)],bark);
    if (snow) limb([point(.46,bend+.36,.082,-.1),point(.71,bend+.56,.15,-.045),
      point(.88,bend+.6,.054)],snow);
    if (leaves) {
      crown(...point(.77,bend+.54,0).slice(0,3),2.42,2.27,2.14,leaves[i>3 ? 1 : 0],n*.47);
      crown(...point(.96,bend+1,0,.18).slice(0,3),1.42,1.55,1.21,leaves[i%3],n*.25);
    }
  }
  limb([[30.93,12,24,.43],[32.6,14.29,23.28,.27],[32.33,16.71,23.45,.14],
    [33.01,17.67,23.29,.058]],bark);
  if (leaves) {
    crown(31.3,12.41,23.86,4.53,3.54,3.95,leaves[1],-.65);
    crown(30.58,15.77,23.34,3.3,2.29,3.16,leaves[2],.54);
    crown(33.47,15.65,24.12,2.24,1.84,2.63,leaves[1],-.33);
  }
}

function meadow(grid,{face,beam,paint},soil) {
  const earth = sample(soil,25,1,31,24);
  const green = paint(31,0,25,4,4,23,23), blue = paint(5,0,27,9,0,13,5);
  const cut = (x,z) => grid.tile(x,z,0)>=3680 && grid.tile(x,z,0)<3728 && !grid.anyPassable(x,z);
  for (let x=0; x<grid.w; x++) for (let z=0; z<28; z++) if (cut(x,z)) {
    for (const [dx,dz] of [[1,0],[-1,0],[0,1],[0,-1]]) {
      if (x+dx<0 || x+dx>=grid.w || z+dz<0 || z+dz>=grid.h || cut(x+dx,z+dz)) continue;
      const X=2*x+1+dx, Z=2*z+1+dz;
      face([X,-.96,Z],[-dz,0,dx],[0,1,0],[-dx,0,-dz],2,.96,earth);
      if (!green || !blue || (x+3*z+dx+dz)%3) continue;
      // Scattered blue flowers growing over the inner lip of the cut.
      const u=X-.17*dx, v=Z-.17*dz;
      const h=.31+.23*Math.sin(13*x+7*z);
      beam([X,-.12,Z],[u,h,v],.045,.055,green);
      beam([u-.09,h,v],[u+.09,h,v],.13,.16,blue);
      for (const s of [-1,1]) beam([X,-.12,Z],[X+s*dz*.15,.26,Z+s*dx*.15],.063,.09,green);
    }
  }
}

// Two stands of snow-covered firs flank the path to the landing on row
// 29. The north brickwork and the stairs at the east end are separate
// structures even where they meet the tree tiles at the same elevation.
function snowBank(grid,input,picture,prepare) {
  const tile = (x,y,z) => input.find(q => q.atlas===0 && q.solid &&
    q.c[0]===x && q.c[1]===y && q.c[2]===z);
  const frost=tile(55,8,31), branch=tile(57,8,31), dark=tile(54,3,31);
  if (!frost || !branch || !dark || grid.tile(27,15,2)!==642) return input;
  const trees=new Set(), roofs=new Map();
  for (const q of input) if (q.solid && q.n[1]===1 && q.c[1]===8) {
    const x=(q.c[0]-1)/2, z=(q.c[2]-1)/2, key=z*grid.w+x;
    roofs.set(key,q);
    if (z<8 || z===29 || grid.anyPassable(x,z)) continue;
    if (grid.tile(x,z,0)>=5936 && grid.tile(x,z,0)<5984 &&
        [640,641,642,643,645,648,649,650,651,668,677].includes(grid.tile(x,z,2))) trees.add(key);
  }
  const quads = [];
  for (const q of input) {
    const x = Math.floor((q.c[0]-q.n[0]*.05)/2), z = Math.floor((q.c[2]-q.n[2]*.05)/2);
    if (q.solid && q.c[1]>0 && trees.has(z*grid.w+x)) {
      if (q.n[1]===1) quads.push(prepare({...q,p:q.p.map(([u,,v])=>[u,0,v])}));
    } else quads.push(q);
  }
  const {face} = workshop(quads,picture,prepare);
  for (const key of trees) {
    const x=key%grid.w,z=Math.floor(key/grid.w);
    for (const [dx,dz] of [[1,0],[-1,0],[0,1],[0,-1]]) {
      const other = key+dx+dz*grid.w;
      if (trees.has(other) || !roofs.has(other)) continue;
      const wall = input.find(q => q.solid && q.n[1]===0 && q.c[1]===3 &&
        Math.abs(q.c[0]-(2*x+2*dx+1))+Math.abs(q.c[2]-(2*z+2*dz+1))===1);
      for (let h=0; h<8; h+=2)
        face([2*x+1+dx,h,2*z+1+dz],[-dz,0,dx],[0,1,0],[-dx,0,-dz],2,2,sample(wall || dark));
    }
  }
  const paint = {
    snow:sample(frost,1,2,31,20), fir:sample(branch,4,0,30,17),
    bark:sample(dark,12,3,22,28), grey:sample(dark,19,4,24,16),
  };
  const {limb}=wood(quads,prepare);
  // Offsets break up the rows without introducing random map changes.
  for (const [z,from,to] of [[8,28,40],[10,28,39],[12,28,39],[14,27,40],[16,26,40],
    [18,24,40],[20,24,41],[22,22,41],[24,22,41],[26,24,39],[28,26,35],
    [30,25,37],[32,24,37],[34,25,37],[36,22,39],[38,22,40],[40,20,41],[42,18,41],[44,20,42]]) {
    for (let x=from; x<=to; x+=2) {
      if (!trees.has(z*grid.w+x)) continue;
      const edge=x===from || x+2>to || z===28 || z===30;
      const k=Math.sin(x*31+z*13);
      spruce(limb,paint,2*x+1+.38*k,Math.min(2*z+1+.46*Math.cos(z+x*7),2*grid.h-3),0,8.48+1.79*k,edge);
    }
  }
  for (const [x,z,h] of [[24,14,5.62],[23,19,7.65],[23,27,6.12],[24,28,5.76],
    [36,27,6.04],[38,27,7.66],[40,27,6.48],[22,34,6.22],[19,41,7.1]]) {
    if (trees.has(z*grid.w+x)) spruce(limb,paint,2*x+1,2*z+1,0,h,true);
  }
  // Eight raised passable tops are left intact; wrap the existing shafts
  // with branches above the player's head instead of lowering the tops.
  for (const [x,z] of [[24,27],[41,19],[41,21],[41,23],[41,25],[40,26],[37,31],[38,34]]) {
    if (roofs.has(z*grid.w+x) && grid.anyPassable(x,z))
      spruce(limb,paint,2*x+1,2*z+1,0,11.38+.71*Math.sin(z),true);
  }
  return quads;
}

function spruce(limb,{snow,fir,bark,grey},x,z,base,height,edge) {
  const r=Math.min(2.82,height*.34);
  const point=(h,w)=>[x,base+h*height,z,w*r];
  const sides=edge ? 6 : 4;
  limb([point(0,.17),point(.58,.08)],bark,sides);
  const start=Math.max(.29,2.94/height);
  const crown=[point(start,1),point(.75,.24),point(Math.max(.51,start+.11),.81),point(.83,.19),
    point(.72,.58),point(1,.032)];
  limb(crown,snow,sides);
  if (edge) {
    limb([point(start-.034,.91),point(start+.011,1.02),point(start+.14,.71)],fir,6,.83);
    limb([point(start-.042,.51),point(start-.035,.94)],grey,6);
  }
}

// Erebus, viewed from the stone causeway. Some of the transparent tiles
// of PirateShip B–D are joined end-to-end by VR into 68-block billboards.
// Take the colours from those faces before dismantling the false stacks.
function erebus(grid,input,picture,prepare) {
  if (grid.tile(21,27,2)!==8 || grid.tile(24,26,2)!==885 || grid.tile(19,19,2)!==6) return input;
  const pick = (x,y,z) => input.find(q => q.atlas===0 && Math.abs(q.c[0]-x)<.02 &&
    Math.abs(q.c[1]-y)<.02 && Math.abs(q.c[2]-z)<.02);
  const deck=pick(45,0,43), aft=pick(33,0,57), hatch=pick(43,0,55), oak=pick(39,12,39);
  const plank=pick(35,1,51.98), iron=pick(31,0,47), cloth=pick(47,11,43.98), fold=pick(45,7,25.98);
  if (!deck || !aft || !hatch || !oak || !plank || !iron || !cloth || !fold) return input;
  const mat={
    gold:sample(deck,0,0,32,22), pale:sample(aft), oak:sample(oak,0,0,11,15),
    edge:sample(oak,14,18,31,21), wood:sample(plank,0,6,30,20), rope:sample(plank,1,23,27,26),
    iron:sample(iron,8,2,14,18), dark:sample(hatch,5,7,27,11), brass:sample(hatch,2,0,31,4),
    canvas:sample(cloth), fold:sample(fold),
  };
  const quads=[];
  for (const q of input) {
    const x=Math.floor((q.c[0]-.05*q.n[0])/2), z=Math.floor((q.c[2]-.05*q.n[2])/2);
    if (!q.solid && !q.detail && q.atlas===0) {
      // Retain the stern cargo, including the bottle and the two barrels.
      const cargo = q.c[1]<2 && q.c[0]>=32 && q.c[0]<=44 && q.c[2]>=52.3 && q.c[2]<56 &&
        (q.c[0]<=36 || q.c[0]>=40);
      if (x<28 && !cargo || x<=29 && z===16 && q.c[1]>2) continue;
      if (x>=30 && z>=15 && [862,870].includes(grid.tile(x,z,2)) && !q.n[1]) {
        quads.push(prepare({...q,p:q.p.map(([u,h,v])=>[u,h*.45-.23,v])}));
        continue;
      }
    }
    if (q.solid && q.c[1]>0 && !grid.anyPassable(x,z)) {
      const base=grid.tile(x,z,0);
      if (x<28 && base>=3584 && base<3632 ||
          x>=30 && !base && !grid.tile(x,z,1) && !grid.tile(x,z,2)) {
        if (q.n[1]===1 && x<28) quads.push(prepare({...q,p:q.p.map(([u,,v])=>[u,0,v])}));
        continue;
      }
      // The pilings below the causeway leave the long channel open for
      // e13 (33,39) → (33,25). Keep the building at the north end intact.
      if (x>=28 && base>=6464 && base<6512) {
        quads.push(prepare({...q,p:q.p.map(([u,h,v])=>[u,h<=.8 ? h : .8+(h-.8)*.047,v])}));
        continue;
      }
    }
    quads.push(q);
  }
  const kit=workshop(quads,picture,prepare), {limb}=wood(quads,prepare);
  const panel=planking(quads,prepare);
  const reef=pick(77,1,23.98);
  if (reef) {
    // The sea autotile is mostly transparent, including the silhouettes
    // of the reefs. A dark layer under it keeps the original animation.
    const water=sample(reef,26,16,27,17);
    for (let x=0;x<90;x+=6) for (let z=0;z<80;z+=8)
      kit.face([x+3,-.31,z+8],[1,0,0],[0,0,-1],[0,1,0],6,8,water);
  }
  for (const [x,a,b,c] of [[75.45,31,40,49],[60.55,35,43,51]]) {
    for (const z of [a,b,c]) {
      kit.post(x,z,-.48,1.27,.62,.62,mat.wood);
      kit.post(x,z,.98,1.11,.69,.69,mat.iron);
      kit.post(x,z,1.26,1.41,.7,.7,mat.brass);
    }
    for (const z of [a,b]) rope(limb,[x,.97,z],[x,.97,z+b-a],.57,mat.rope,6);
  }
  erebusHull(kit,panel,limb,mat);
  erebusDeck(kit,limb,mat);
  rigging(kit,panel,limb,mat);
  return quads;
}

function erebusHull({post,beam},panel,limb,mat) {
  const {wood,iron,edge,oak,dark,gold,pale,brass}=mat;
  // Half breadth, rail height and deck timber at every change of sheer.
  // Leave the starboard side open at the only gangplank, row 26.
  const stations=[[7,.3,2],[13,6.6,1.76],[20,10.43,1.48],[30,12.41,1.35],
    [40,13.4,1.29],[49.9,13.54,1.2],[51.96,13.34,1.2],[54.25,13.13,1.2],
    [56,12.89,1.2],[60,12.07,1.38],[64,9.42,1.65],[67,5.27,1.81],[68.25,.25,1.82]];
  const section=([z,w,h],s)=>{
    const point=(d,y)=>[38+s*(w-d),y,z];
    const k=Math.min(1,w/2);
    return [point(.97*k,-.79),point(0,.39),point(0,h-.19),point(-.07*k,h-.19),
      point(-.07*k,h),point(.44*k,h),point(.44*k,.07)];
  };
  for (let i=1;i<stations.length;i++) {
    const a=stations[i-1], b=stations[i];
    const segments=Math.max(1,Math.ceil((a[1]+b[1])/3.6));
    const at=([z,w],j)=>[38+w*(2*j/segments-1),.065,z];
    for (let j=0;j<segments;j++)
      panel(at(a,j),at(b,j),at(b,j+1),at(a,j+1),a[0]>=49.9 ? pale : gold);
    for (const s of [-1,1]) {
      if (s===1 && a[0]===51.96) continue;
      const A=section(a,s), B=section(b,s);
      [wood,wood,dark,brass,edge,oak].forEach((colour,k)=>panel(A[k],A[k+1],B[k+1],B[k],colour));
      if (s===1 && (i===1 || i===stations.length-1)) {
        const [z,w,h]=i===1 ? a : b;
        post(38,z,-.52,h,.62,.49,wood);
      }
      if (a[1]>3) {
        const u=38+s*(a[1]-.51);
        post(u,a[0],.02,a[2]+.16,.33,.36,wood);
        post(u,a[0],a[2]-.12,a[2],.37,.4,iron);
      }
    }
  }
  // The aft gallery sits just beyond the walkable stern (row 29).
  for (const [z,w,y] of [[60.5,8,.29],[61.5,7.77,.57],[62.5,7.5,.85],[63.5,7.12,1.13],
    [64.5,6.7,1.13],[65.5,5.9,1.13],[66.5,4.7,1.13],[67.42,2.77,1.13]])
    post(38,z,.045,y,w*2,1.01,wood);
  for (const s of [-1,1]) {
    const x=38+8.7*s;
    post(x,61,.03,2.54,.48,.48,oak);
    post(x,61,2.46,2.71,.56,.56,brass);
    limb([[x,.18,60,.15],[x,1.97,62,.13],[38+5*s,2.16,66,.14],[38,2.18,68,.16]],edge);
    for (let i=0;i<4;i++) {
      const x=38+s*(1+i*2);
      post(x,67.59-i*.91,1,2.14,.19,.19,oak);
    }
  }
  // The broken jetty is only one cell wide, so both rails are on the
  // adjacent blocked rows, with the original 885 tread left exposed.
  for (const s of [-1,1]) {
    const z=53+s*1.36;
    for (const x of [51.64,55.69]) post(x,z,-.51,1.31,.27,.25,wood);
    beam([51.64,1.16,z],[55.69,1.16,z],.18,.19,iron);
    rope(limb,[51.64,.78,z],[55.69,.78,z],.35,brass);
  }
}


function erebusDeck({beam,post,turned},limb,{iron,edge,wood,brass,dark,gold,oak}) {
  // Coamings and the two grates on the forecastle. Keep all fastenings
  // flush here: the original walkable floor runs right across the grates.
  for (const x of [32.6,43.4]) {
    post(x,45.72,.071,.104,4.52,4.46,iron);
    for (let i=-2; i<=2; i++) {
      post(x+i,45.72,.103,.15,.23,4.33,iron);
      post(x,45.72+i,.145,.19,4.41,.2,iron);
    }
    for (const s of [-1,1]) {
      post(x+2.35*s,45.72,.07,.2,.26,4.96,dark);
      post(x,45.72+2.34*s,.07,.2,4.6,.24,dark);
    }
  }
  post(38,42.4,.05,.54,3.8,8.64,oak);
  post(38,42.4,.53,.69,3.94,8.79,edge);
  for (const z of [40,42,44,46]) post(38,z,.69,.74,3.76,.18,iron);

  // The wheel and console are forward of the active hatch tile at
  // (21,27). The small inset ladder is a texture relief on that tile.
  post(38,50.7,.06,1.43,11.44,1.46,wood);
  post(38,50.7,1.43,1.68,11.61,1.61,edge);
  for (const x of [32.38,35.42,40.58,43.62]) post(x,50.72,.07,1.91,.37,1.73,oak);
  post(38,52.61,.07,1.79,.65,1.27,wood);
  beam([38,1.51,51.25],[38,1.51,53.79],.31,.31,iron);
  const spoke=(a,d,r)=>[38+Math.sin(a)*d,1.51+Math.cos(a)*d,53.53,r];
  const wheel=Array.from({length:13},(_,i)=>spoke(i*Math.PI/6,1.02,.108));
  limb(wheel,brass,6);
  for (let i=0;i<8;i++) {
    const a=i*Math.PI/4;
    limb([spoke(a,.14,.088),spoke(a,1.11,.066),spoke(a,1.31,.112)],edge);
  }
  limb([[38,1.51,53.27,.23],[38,1.51,53.86,.23]],brass,8);
  post(43,55,.07,.091,1.94,1.96,iron);
  for (const s of [-1,1]) post(43+s*.87,55,.09,.19,.2,1.96,brass);
  for (let i=0;i<4;i++) post(43,54.29+i*.47,.09,.11+.028*i,1.54,.18,gold);

  // Windlass and bowsprit, inside the narrow forward section.
  for (const s of [-1,1]) {
    const x=38+2.54*s;
    post(x,18,.06,1.94,.53,.62,wood);
    post(x,18,1.79,2,.66,.72,iron);
    turned(38+s*8.01,28,.06,.47,[[.78,.44,oak],[.89,.52,iron],[1,.52,edge]],edge);
  }
  limb([[34.44,1.35,18,.29],[41.56,1.35,18,.29]],oak,8);
  for (const x of [36,36.69,37.38,38.07,38.76,39.45])
    limb([[x,1.35,18,.5],[x+.54,1.35,18,.5]],brass,8);
  limb([[38,.12,15,1.03],[38,2.38,7,.66],[38,3.77,.68,.18]],wood,8);
}

function rigging({turned},panel,limb,{canvas,fold,oak,wood,edge,brass,iron,rope:cord}) {
  // The mast sits between the two traversable strips. Both courses of
  // canvas billow toward the bow and are laced to their yards separately.
  limb([[38,.64,42,1.36],[38,12,42,.89],[38,21,42,.66],[38,32.51,42,.37],
    [38,35.67,42,.17]],oak,8);
  for (const [y,w] of [[.72,1.52],[2,1.33],[8,1.18],[11,1.05],[17,.9],[23,.75],[27,.67],[32,.46]]) {
    turned(38,42,y,w,[[y+.27,w,iron],[y+.39,w+.02,edge]],edge);
  }
  turned(38,42,17.4,.99,[[18.28,2.81,wood],[18.54,2.85,brass],[19.85,2.59,oak],
    [20,2.67,edge]],wood);
  function course(h,drop,w,z,billow) {
    limb([[38-w-1.6,h-.76,z,.15],[38-w*.6,h-.21,z,.39],[38,h,z,.48],
      [38+w*.6,h-.21,z,.39],[38+w+1.6,h-.76,z,.15]],wood,8);
    const at=(u,v)=>[38+u*w*(1-.056*Math.sin(v*Math.PI)),
      h-.12-.51*u*u-drop*v+v*(1-u*u)*1.51,
      z-billow*Math.sin(v*2.9)*(1-.45*u*u)-.71*v-.35*u*u];
    for (let i=0; i<12; i++) for (let j=0; j<5; j++) {
      const u=i/6-1, r=(i+1)/6-1,v=j/5,b=(j+1)/5;
      panel(at(u,v),at(u,b),at(r,b),at(r,v),i%3===0 || j===0 ? fold : canvas);
    }
    for (let i=0; i<=12; i+=2) {
      const u=i/6-1;
      limb(Array.from({length:6},(_,j)=>{
        const [x,y,z]=at(u,j/5);
        return [x,y,z+.04,i%12===0 ? .086 : .043];
      }),fold);
    }
    limb(Array.from({length:13},(_,i)=>[...at(i/6-1,1),.093]),cord);
    for (const s of [-1,1]) {
      rope(limb,[38+s*(w+1.31),h-.71,z],[38,h+4.05,42],.24,cord);
      if (h>20) rope(limb,at(s,1),[38+s*14.37,15.87,40.72],.23,cord);
      else rope(limb,at(s,1),[38+s*12.69,1.21,40],.32,cord);
    }
  }
  course(16.52,10.38,13.89,40.72,3.17);
  course(29.08,8.86,10.67,41.09,2.13);
  rope(limb,[38,33.51,42],[38,3.55,1.34],1.53,cord,12);
  for (const s of [-1,1]) {
    // Paired shrouds on the two gunwales with the ratlines rising to
    // the fighting top. The aft stays leave the gangway and helm clear.
    const shroud=(u,v)=>[38+s*(12.77-10.83*v),1.2+17.29*v,39.98+u*7.11+(1.16-4.77*u)*v];
    for (const i of [0,.5,1]) limb([[...shroud(i,0),.15],[...shroud(i,.1),.145],[...shroud(i,1),.11]],iron,6);
    for (let j=1; j<=17; j++)
      limb([[...shroud(0,j/18),.077],[...shroud(1,j/18),.077]],cord);
    rope(limb,[38+s*2.15,19.89,42],[38+s*.29,33,42],.17,iron);
    rope(limb,[38+s*.28,32.9,42],[38+s*8.7,2.64,61],1.12,iron,10);
  }
}


// Decks of several wrecks are linked by two narrow walkways. In particular
// 886/887 runs between two empty cells which VR fills up to mast height.
// Keep the original tops of all walkable cells, even the isolated high ones.
function wrecks(grid,input,picture,prepare) {
  if (grid.tile(9,27,2)!==886 || grid.tile(39,27,2)!==888 || grid.tile(60,40,2)!==416) return input;
  const tile=(x,y,z)=>input.find(q=>q.solid && q.atlas===0 && q.c[0]===x && q.c[1]===y && q.c[2]===z);
  const woodwork=tile(19,0,87), tread=tile(19,0,55), strip=tile(17,6,55), bare=tile(15,4,53);
  const red=tile(93,6,49), blue=tile(75,6,53), hull=tile(25,12,49), stern=tile(29,12,49);
  const tatters=tile(11,12,51);
  if (!woodwork || !tread || !strip || !bare || !red || !blue || !hull || !stern || !tatters) return input;
  const paint={
    oak:sample(woodwork,2,2,29,25), moss:sample(tread,0,2,10,31), wood:sample(hull),
    rail:sample(strip,1,1,30,7), iron:sample(bare,8,7,18,24), cord:sample(tread,14,2,31,20),
    trim:sample(stern,2,2,16,16), red:sample(red,15,12,18,19), blue:sample(blue,14,12,17,22),
    deep:sample(bare,0,0,3,3), canvas:sample(tatters,0,1,7,20), algae:sample(tatters,16,2,23,22),
  };
  const top=new Map(), changed=new Map();
  for (const q of input) if (q.solid && q.n[1]===1 && q.c[1]>0) {
    const x=(q.c[0]-1)/2,z=(q.c[2]-1)/2,k=z*grid.w+x;
    top.set(k,q.c[1]);
    if (z<9 || grid.anyPassable(x,z)) continue;
    const base=grid.tile(x,z,0), t=grid.tile(x,z,2);
    // Keep the lift shaft, the hotel, and the dense rafts of wreckage.
    if (!base) {
      if (!t || t>=424 && t<=466) changed.set(k,grid.tile(x,z,1) || t ? .078 : 0);
      else if (t>=576 && t<=764) changed.set(k,t>=744 ? .73 : 1.14);
      else if (t<576) changed.set(k,.34);
    } else if (base===1556 && t>=634 && t<=764) changed.set(k,1.14);
    else if (x>=48 && x<=51 && z>=43 && (base>=5168 && base<5184 || base>=5552 && base<5568))
      changed.set(k,z>=46 ? 1.15 : .84);
    else if (base>=5408 && base<5424 || base>=5792 && base<5808) {
      if (x>=15 && x<=25 && z<=17 || x>=47 && z<=20 || x>=20 && x<=25 && z>=30 && z<=41) continue;
      changed.set(k,t>=424 && t<=466 ? .38 : t>=744 && t<=764 ? .73 : 1.13);
    }
  }
  const quads=[];
  for (const q of input) {
    const x=Math.floor((q.c[0]-.05*q.n[0])/2), z=Math.floor((q.c[2]-.05*q.n[2])/2), k=z*grid.w+x;
    if (q.solid && q.c[1]>0 && changed.has(k)) {
      if (q.n[1]===1) quads.push(prepare({...q,p:q.p.map(([u,,v])=>[u,changed.get(k),v])}));
      continue;
    }
    // The stone frame is a 3x4 sprite split across both walls of the lift.
    if (!q.solid && q.atlas===0 && !q.detail && q.c[0]>=120 && q.c[0]<=126 &&
        (q.c[2]>=80 && q.c[2]<82 && q.c[1]<=7 || q.c[0]===123 && q.c[1]===1 && q.c[2]===78)) continue;
    quads.push(q);
  }
  const kit=workshop(quads,picture,prepare), {limb}=wood(quads,prepare);
  for (const [k,h] of changed) {
    const x=k%grid.w,z=Math.floor(k/grid.w);
    for (const [dx,dz] of [[1,0],[-1,0],[0,1],[0,-1]]) {
      if (x+dx<0 || x+dx>=grid.w || z+dz<0 || z+dz>=grid.h) continue;
      const key=k+dx+dz*grid.w;
      const other=changed.get(key) ?? top.get(key) ?? 0;
      // Close the newly visible bit of an unchanged neighbour, up to
      // its first existing face. Never paper over the lift opening.
      const fixed=!changed.has(key) && other>h;
      const upper=fixed ? Math.min(top.get(k),other) : h;
      const lower=fixed ? h : other;
      if (upper<=lower) continue;
      const sign=fixed ? -1 : 1;
      const material=fixed && x+dx>=57 && z+dz<=39 ? tile(121,12,77) : null;
      kit.face([2*x+1+dx,lower,2*z+1+dz],[sign*dz,0,-sign*dx],[0,1,0],[sign*dx,0,sign*dz],
        2,upper-lower,material ? sample(material) : paint.wood);
    }
  }
  const wet=(x,z)=>!grid.tile(x,z,0) && !grid.anyPassable(x,z);
  for (let z=0;z<grid.h;z++) for (let x=0;x<grid.w;) {
    if (!wet(x,z)) { x++;continue; }
    const start=x;
    while (x<grid.w && x-start<5 && wet(x,z)) x++;
    kit.face([x+start,.038,2*z+2],[1,0,0],[0,0,-1],[0,1,0],2*(x-start),2,paint.deep);
  }
  liftHead(kit,input,paint);
  deckFeet(grid,quads,prepare,1556,[[6,42,673],[51,31,673]]);
  shipways(kit,limb,paint);
  wreckage(limb,paint,planking(quads,prepare));
  return quads;
}

// The two end ladders on 11 and five recesses on 14 are doorway stacks.
// VR supplies a ceiling and threshold, but omits their bottom faces.
// Copy the adjoining deck only under those exact missing tiles.
function deckFeet(grid,quads,prepare,base,cells) {
  for (const [x,z,id] of cells) {
    if (!grid.anyPassable(x,z) || !grid.anyPassable(x,z+1) || grid.region?.(x,z)!==0 ||
        grid.tile(x,z,0)!==0 || grid.tile(x,z,1)!==0 || grid.tile(x,z,2)!==id ||
        grid.tile(x,z+1,0)!==base || grid.tile(x,z+1,1)!==0 || grid.tile(x,z+1,2)!==id+8) continue;
    const X=2*x+1,Z=2*z+1;
    const tops=quads.filter(q=>q.solid && q.c[0]===X && q.c[2]===Z && q.n[1]);
    if (tops.length!==1 || tops[0].n[1]!==-1 || tops[0].c[1]!==2) continue;
    const step=quads.find(q=>q.solid && q.n[1]===1 && q.c[0]===X && q.c[2]===Z+2 && q.c[1]===0);
    if (step) quads.push(prepare({...step,p:step.p.map(([u,h,v])=>[u,h,v-2])}));
  }
}

function liftHead({post,beam,turned},input,{iron,trim,cord}) {
  const block=input.find(q=>q.atlas===0 && q.c[0]===123 && q.c[1]===7 && Math.abs(q.c[2]-81.98)<.01);
  if (!block) return;
  const stone=sample(block,2,3,31,25), shade=sample(block,12,25,24,31);
  // From (61,40) the lift is immediately north. The crossbeam is
  // overhead, the two recessed jambs are on the original blocked sides.
  for (const s of [-1,1]) {
    const x=123+s*2.15;
    turned(x,80.28,0,.84,[[.23,.81,shade],[.42,.71,stone],[.58,.78,trim],[.74,.61,shade],
      [2.26,.58,stone],[2.43,.64,iron],[3.86,.58,stone],[4.03,.64,iron],
      [4.57,.63,stone],[4.72,.79,shade],[4.88,.84,stone]],shade);
    post(x,80.28,4.88,5.08,1.69,1.56,shade);
    beam([x,3.54,80.28],[123+s*.61,5.14,80.28],.36,.71,shade);
    post(123+s*.84,78.043,.08,4.04,.1,.084,iron);
    post(123+s*.64,78.18,2.77,3.88,.1,.12,cord);
    for (const h of [2.91,3.36,3.81]) beam([123+s*.84,h,78.12],[123+s*.64,h,78.12],.09,.18,trim);
  }
  post(123,80.28,5.08,5.77,5.94,1.46,stone);
  post(123,80.28,5.77,5.94,6.2,1.62,shade);
  post(123,80.28,5.02,5.98,.76,1.67,iron);
  for (const z of [78.45,79.36]) post(123,z,.012,.08,1.96,.89,shade);
}

function shipways({post,beam},limb,{oak,wood,rail,cord,moss,iron}) {
  // The eastern span is shorter. Keep rows 25–27 open on both sides
  // of the event path; leave the transfers (51,31) and (6,42) alone.
  for (const s of [-1,1]) {
    for (const [centre,points] of [[20,[38.5,43,48,54,60,66,72,78,85.51]],
      [80,[44.47,48.76,56.72,62.75]]]) {
      const x=centre+s*2.39;
      if (centre===80) post(centre+1.91*s,53,.012,.054,.18,21.91,wood);
      for (let i=0;i<points.length;i++) {
        const z=points[i], h=i%3 ? 1.58 : 2.01;
        post(x,z,.02,h,.44,.47,wood);
        post(x,z,h-.28,h-.16,.52,.53,rail);
        post(x,z,h-.12,h,.47,.49,oak);
        if (!i || centre===80 && i===2) continue;
        const v=points[i-1];
        rope(limb,[x,1.24,v],[x,1.24,z],.41,cord);
        beam([x,.35,v],[x,.35,z],.18,.16,moss);
      }
    }
  }
  // Hull of the western wreck: the gangway continues through its
  // broken stern. The small bow beyond the other end carries a staff.
  for (const x of [13,29]) {
    for (const z of [18.5,24,30,33.55]) post(x,z,.12,1.88,.46,.59,wood);
    beam([x,1.27,18.5],[x,1.27,33.55],.45,.31,rail);
  }
  for (const [x,x2] of [[12.2,17.92],[22.08,29.8]]) beam([x,1.29,38.39],[x2,1.29,38.39],.4,.51,oak);
  limb([[8,.96,80,.51],[7.82,5.31,79.81,.27],[8,9.67,79.89,.16]],oak,6);
  for (const [x,z] of [[1.14,84.82],[14,83.5]]) {
    post(x,z,1.06,1.62,.49,.53,iron);
    rope(limb,[x,1.49,z],[7.82,5.34,79.81],.43,cord);
  }
  for (let i=0;i<4;i++) {
    const y=8.68-Math.sin(i*.65)*.32;
    beam([8+i*.85,y,79.92],[8+(i+1)*.85,y-.07,79.92],.89,.08,rail);
  }
}

function wreckage(limb,{canvas,algae,wood,cord,red,blue},panel) {
  // Torn canvas on three leaning spars west of the main deck. Each
  // hanging strip ends independently, as on the original broken yards.
  for (const [x,z,height,s] of [[10.86,47,12.85,-1],[34,49,10.38,1],[30.4,68,9.43,-1]]) {
    const at=(d,h,r=0)=>[x+s*h*.142+d,h,z+d*.31+.07*h,r];
    limb([at(0,.12,.58),at(0,height*.6,.43),at(0,height,.18)],algae,6);
    for (const [y,w,n] of [[height*.75,3.54,8],[height*.47,2.52,6]]) {
      const end=(u,h=0)=>at(u,y-s*u*.17-h).slice(0,3);
      limb([[...end(-w),.18],[...end(0),.3],[...end(w),.21]],algae,6);
      for (let i=0;i<n;i++) {
        const a=-w+.19+i*(2*w-.33)/n,b=a+(2*w-.39)/n-.08;
        if (a*b<0 || i===2) continue;
        const h=1.1+1.67*Math.abs(Math.sin(x+i*y));
        panel(end(a),end(a+.15,h),end(b+.07,h*.83),end(b),canvas);
      }
      rope(limb,at(0,height).slice(0,3),end(s*w),.56,cord);
    }
    limb([at(-.52,.62,.34),at(-1.1,2.45,.29),at(-1.53,2.72,.1)],wood);
  }
  for (const [x,z,s] of [[66.4,48,-1],[74,52,-1],[69.3,56.7,-1],[85,49,1],[92,47,1],
    [96,43,1],[90,53,1],[99,35,1],[95,28,1],[94,51,1]]) {
    const h=1.56+.51*Math.sin(x*z);
    const point=(u,y,v,r)=>[x+s*u,1.05+y*h,z+v,r];
    const branch=points=>limb(points.map(p=>point(...p)),s>0 ? red : blue,6);
    branch([[0,0,0,.24],[.03,.72,-.15,.16],[.27,1.31,-.42,.09],[.02,1.66,-.47,.04]]);
    branch([[.03,.4,0,.15],[.78,.65,.31,.13],[1.08,1.23,.27,.065]]);
    branch([[.78,.65,.31,.09],[1.36,.74,.77,.053]]);
    branch([[.13,.77,-.12,.13],[-.65,1.05,.05,.083],[-.88,1.48,.06,.05]]);
    branch([[.15,.82,-.18,.14],[.22,.96,.53,.09],[.28,1.18,.85,.047]]);
  }
}


// Three holds on 14, and a fourth, breached at the stern, on 15.
// The stairs themselves are walkable. Strip only VR's pairs of vertical
// 1.2-block fins on them and keep the original transfer tiles underneath.
function holds(id,grid,input,picture,prepare) {
  const lower=id===15;
  const at=(x,y,z)=>input.find(q=>q.solid && q.atlas===0 && q.c[0]===x && q.c[1]===y && q.c[2]===z);
  const stair=lower ? at(33,0,21) : at(29,0,59);
  const deck=lower ? at(41,0,29) : at(23,0,45);
  const timber=lower ? at(37,12,41) : at(69,12,43);
  const metal=lower ? at(37,12,33) : at(17,12,47);
  if (!stair || !deck || !timber || !metal) return input;
  if (lower ? grid.tile(16,10,2)!==608 || grid.tile(18,20,2)!==454 :
      grid.tile(14,29,2)!==303 || grid.tile(39,22,2)!==436) return input;
  const stain=lower ? at(35,12,35) : at(73,6,49);
  if (!stain) return input;
  const mat={
    deck:sample(deck), oak:sample(timber,2,2,30,23), lamp:sample(stair,2,0,5,8),
    black:lower ? sample(metal,0,0,4,30) : sample(metal,14,9,22,16),
    iron:lower ? sample(stain,16,3,22,25) : sample(metal,15,4,22,7),
    brass:sample(stair,2,4,6,24), cord:sample(stair,7,9,26,12),
    rail:lower ? sample(metal,6,0,24,31) : sample(stain,1,6,8,16),
  };
  const stairs=lower ? [[33,19]] : [[29,57],[73,15],[133,57]];
  const trim=(x,z)=>lower
    ? x>=16 && x<=19 && z>=18 && z<=20 || x>=17 && x<=18 && z>=16 && z<=17 ||
      x===15 && z>=20 && z<=22 || z===16 && [14,16,19].includes(x)
    : (x===7 || x===8 || x===16 || x===17) && z>=22 && z<=27 ||
      x>=34 && x<=35 && z>=21 && z<=24 || x>=36 && x<=37 && z>=22 && z<=24 ||
      x>=39 && x<=41 && z>=22 && z<=25 || x===42 && z>=22 && z<=23 ||
      x>=59 && x<=60 && z===27;
  const tops=new Map(), replace=new Set();
  for (const q of input) if (q.solid && q.n[1]===1 && q.c[1]>0) {
    const x=(q.c[0]-1)/2,z=(q.c[2]-1)/2,k=z*grid.w+x;
    tops.set(k,q.c[1]);
    if (trim(x,z) && !grid.anyPassable(x,z)) replace.add(k);
  }
  const quads=[];
  for (const q of input) {
    if (Math.abs(q.n[0])===1 && Math.abs(q.c[1]-.6)<.01 && stairs.some(([X,Z])=>
        Math.abs(q.c[0]-X)===1 && (q.c[2]===Z || q.c[2]===Z+2))) continue;
    if (lower && !q.solid && q.atlas===0 && !q.detail && q.c[2]>=56 && q.c[2]<=58 &&
        (Math.abs(q.c[0]-25)<1 || Math.abs(q.c[0]-47)<1) && q.c[1]>7) continue;
    const x=Math.floor((q.c[0]-.05*q.n[0])/2), z=Math.floor((q.c[2]-.05*q.n[2])/2);
    if (q.solid && q.c[1]>0 && replace.has(z*grid.w+x)) {
      if (q.n[1]===1) quads.push(prepare({...q,p:q.p.map(([u,,v])=>[u,0,v]),uv:deck.uv}));
    } else quads.push(q);
  }
  const kit=workshop(quads,picture,prepare), {limb}=wood(quads,prepare);
  for (const key of replace) {
    const x=key%grid.w,z=Math.floor(key/grid.w);
    for (const [dx,dz] of [[1,0],[-1,0],[0,1],[0,-1]]) {
      const k=key+dx+dz*grid.w;
      if (replace.has(k) || !tops.has(k)) continue;
      const h=Math.min(tops.get(k),tops.get(key));
      for (let y=0;y<h;y+=2) kit.face([2*x+1+dx,y,2*z+1+dz],[-dz,0,dx],[0,1,0],
        [-dx,0,-dz],2,Math.min(2,h-y),mat.deck);
    }
  }
  for (const [x,z] of stairs) {
    for (const s of [-1,1]) kit.post(x+s*.87,z+1,.01,.19,.23,3.98,mat.brass);
    for (let j=0;j<8;j++) kit.post(x,z-.72+j*.5,.014,.16-.016*j,1.58,.22,mat.cord);
  }
  // Square hatch covers between the three holds.
  if (!lower) for (const [x,z] of [[21,17],[81,57],[123,17]]) {
    for (const s of [-1,1]) {
      kit.post(x+.91*s,z,.01,.16,.13,1.96,mat.rail);
      kit.post(x,z+.91*s,.01,.16,1.82,.13,mat.rail);
      kit.post(x+.91*s,z-.36,.16,.19,.17,.22,mat.brass);
    }
    for (const d of [-.54,0,.54]) kit.post(x,z+d,.01,.07,1.62,.24,mat.cord);
  }
  for (const x of lower ? [36] : [25,77,127]) ribs(kit,x,mat,lower);
  if (lower) mastStep(kit,limb,mat);
  else {
    deckFeet(grid,quads,prepare,0,[[35,16,259],[41,16,361],[66,16,361],[60,21,259],[43,23,406]]);
    gunDeck(kit,limb,mat);
    mess(kit,at,mat);
  }
  return quads;
}

// The deck overhead is one-sided so that an overhead survey still shows
// all the original compartments. Solid-looking ribs spring from the hull.
function ribs({face,beam,post,lamp},x,{deck,oak,rail,iron,lamp:glass,cord},lower) {
  const zs=lower ? [18,25,32,39,46,53,57] : [14,21,28,36,43,51,59,64];
  for (let i=0;i<zs.length;i++) {
    const z=zs[i], w=!i || z===64 ? 7.65 : 10.1;
    beam([x-w,5.55,z],[x+w,5.55,z],.49,.62,oak);
    for (const s of [-1,1]) {
      beam([x+s*(w-.2),2.71,z],[x+s*(w-3.1),5.51,z],.56,.52,rail);
      post(x+s*(w-.26),z,2.52,5.65,.55,.69,oak);
      post(x+s*(w-.26),z,3.01,3.22,.64,.78,iron);
      post(x+s*4.68,z,5.21,5.85,.22,.71,iron);
    }
    if (!i) continue;
    const a=zs[i-1];
    for (const s of [-1,1]) for (let j=0;j<3;j++)
      face([x+s*(1.75+3.5*j),5.78,a],[1,0,0],[0,0,1],[0,-1,0],3.5,z-a,deck);
    if (z===64) {
      face([x,3.98,z-.03],[-1,0,0],[0,1,0],[0,0,-1],20,1.81,deck);
      continue;
    }
    if (i%2===0 || lower && i===3) continue;
    const u=x+(i===5 ? 2.26 : 0);
    post(u,z,4.52,5.36,.1,.1,cord);
    lamp(u,3.63,z,iron,glass);
  }
  for (const s of [-1,1]) beam([x+s*4.68,5.62,zs[0]],[x+s*4.68,5.62,zs.at(-1)],.39,.38,rail);
}

function mastStep({post,beam,turned},limb,{oak,rail,iron,brass,cord}) {
  // The foot of the mast interrupts the lower hold, but its deck step
  // ends before row 21. The starboard route is the narrow strip at x=20.
  post(36,38.94,.04,.32,7.92,5.91,rail);
  post(36,38.94,.31,.52,7.78,5.71,oak);
  turned(36,39,.52,1.93,[[.83,1.91,rail],[1.02,1.63,iron],[1.34,1.56,brass],
    [1.53,1.59,iron],[4.4,1.4,rail],[4.68,1.57,iron],[6.58,1.39,rail]],oak);
  for (let i=0;i<3;i++) {
    const y=1.96+i*.17;
    turned(36,39,y,1.56,[[y+.13,1.56,cord]]);
  }
  for (const s of [-1,1]) {
    beam([36+s*1.04,3.07,39],[36+s*3.47,.65,39],.37,.68,oak);
    beam([36+s*1.13,3.38,39],[36+s*3.72,5.49,39],.39,.51,rail);
    // Fractured posts at the stern frame the dive to 139, clear of the
    // animated water at (15,30) and the southernmost row of event debris.
    const x=36+s*11;
    limb([[x,.08,57,.67],[x,4.62,57,.58],[x-s*.7,6.54,57,.38]],oak,6);
    beam([x,3.09,57],[x-s*2.67,5.61,57],.67,.66,rail);
    limb([[x,5.52,57,.31],[36+s*6.05,5.5,58,.28],[36+s*4.24,4.73,58.4,.13]],oak);
  }
  for (const x of [29,33,39]) post(x,33,.01,.48,1.79,1.85,rail);
  for (const s of [-1,1]) {
    const x=36+s*1.17;
    beam([x,.32,32.46],[x,2.77,38.79],.35,.49,oak);
    post(x,33,.03,.69,.57,1.81,rail);
  }
  post(31,45,.03,1.28,1.81,1.74,rail);
  for (const y of [.22,1.11]) post(31,45,y,y+.12,1.9,1.79,iron);
  for (const z of [41,43]) turned(31,z,.04,.68,[[.28,.72,cord],[.44,.62,rail],[.61,.56,cord]],cord);
}

function gunDeck({post,turned},limb,{oak,iron,black,rail}) {
  for (const [x,s] of [[16,-1],[34,1]]) for (const z of [47,53]) {
    const point=(u,y,r)=>[x+s*u,y,z,r];
    post(x,z,.37,.81,2.83,1.31,rail);
    for (const side of [-1,1]) {
      post(x,z+side*.49,.81,1.12,2.67,.33,oak);
      for (const d of [-.95,.95]) {
        const hub=(v,r)=>[x+d,.45,z+side*v,r];
        limb([hub(.61,.43),hub(.81,.43)],oak,8);
        limb([hub(.8,.19),hub(.9,.19)],iron,6);
      }
    }
    limb([point(-1.61,1.34,.12),point(-1.46,1.35,.41),point(-.81,1.38,.47),
      point(1.37,1.51,.3),point(1.67,1.53,.39)],black,8);
    for (const [u,h,r] of [[-1.42,1.35,.51],[-.64,1.39,.51],[1.56,1.52,.42]])
      limb([point(u,h,r),point(u+.11,h+.01,r)],iron,8);
    if (z===47) for (const [dx,dz,b] of [[-.35,0,0],[.35,0,0],[0,.58,0],[0,.24,.52]])
      turned(x+s+dx,z-2.16+dz,b,.13,[[b+.26,.33,black],[b+.44,.31,iron],[b+.64,.14,black]],iron);
  }
}

// The chart and the galley's red runner are painted on the same tiles
// as their furniture. Keep the chart facing up and set the meal out on
// actual tables, leaving the central aisle (x=38) and e26 untouched.
function mess({post,turned,face},at,{oak,iron,rail,brass}) {
  const red=at(77,0,49), plate=at(79,8,45), beer=at(81,8,45), bottle=at(73,6,49);
  if (!red || !plate || !beer || !bottle) return;
  const white=sample(plate,24,11,30,18), foam=sample(beer,4,5,11,8);
  const gold=sample(beer,6,10,9,13), green=sample(bottle,15,3,17,9);
  const carpet=sample(red,1,1,20,20);
  face([76.5,.04,52],[1,0,0],[0,0,-1],[0,1,0],17,8,carpet);
  for (const s of [-1,1]) {
    post(76.5,48+s*3.86,.041,.067,16.9,.13,brass);
    post(76.5+s*8.34,48,.041,.067,.13,7.77,brass);
  }
  function table(x,z,w,d) {
    for (const s of [-1,1]) for (const v of [-1,1])
      post(x+s*(w/2-.23),z+v*(d/2-.23),.04,1.21,.26,.26,rail);
    post(x,z,1.2,1.39,w,d,oak);
    post(x,z,1.39,1.46,w+.05,d+.05,rail);
  }
  function drink(x,z,tall) {
    if (tall) turned(x,z,1.46,.125,[[1.92,.125,green],[2.04,.061,green],[2.23,.061,green]],brass);
    else turned(x,z,1.46,.146,[[1.74,.146,gold],[1.82,.15,foam]],foam);
  }
  for (const x of [79.53,82.48]) {
    table(x,45.98,1.64,3.35);
    table(x,49.94,2.77,1.24);
    for (const s of [-1,1]) {
      turned(x+s*1.13,46,.066,.31,[[.68,.22,rail],[.83,.34,oak]],oak);
      post(x+s*1.35,46,.74,1.85,.13,.81,oak);
      turned(x+s*.73,51.25,.066,.34,[[.69,.2,rail],[.81,.42,oak]],oak);
      for (const [u,v] of [[x,46+s*.75],[x+s*.74,49.95]])
        turned(u,v,1.46,.24,[[1.51,.41,white],[1.55,.39,foam]],white);
    }
    drink(x+.47,46.13,true);
    drink(x-.33,46.17,false);
    drink(x,49.84,false);
  }
  // L-shaped counter and back bar.
  post(74.96,46.71,.04,1.5,1.76,5.51,rail);
  post(71.64,49.06,.04,1.5,7.54,1.69,rail);
  post(74.96,46.12,1.5,1.61,1.91,4.14,oak);
  post(71.89,49.06,1.5,1.61,8.05,1.77,oak);
  for (const x of [69.63,71.03]) {
    turned(x,48.91,1.61,.39,[[1.74,.42,iron],[2.33,.5,rail],[2.74,.44,oak],[2.86,.43,iron]],oak);
  }
  for (const y of [.08,1.12,2.19,3.21]) post(70,43.04,y,y+.15,3.9,1.29,oak);
  for (const x of [68.13,71.87]) post(x,43.04,.08,3.28,.18,1.23,rail);
  for (const y of [.24,1.28,2.35]) for (let i=0;i<5;i++) {
    const x=68.76+i*.61;
    turned(x,43.22,y,.174,[[y+.47,.17,green],[y+.59,.08,green],[y+.78,.08,green]],gold);
  }
  const left=at(119,4,55),right=at(121,4,55);
  if (left && right) {
    table(120,55,3.91,1.87);
    for (const [u,q] of [[119.04,left],[120.96,right]])
      face([u,1.48,55.9],[1,0,0],[0,0,-1],[0,1,0],1.92,1.8,sample(q));
  }
}

// At the breach in the stern, the "blank" sides of the seabed fill
// almost the whole field of view. Work only on this northern shelf.
// Retain the pillars carrying the two tentacles, and both door stacks.
function reef(grid,input,picture,prepare) {
  if (grid.tile(72,4,2)!==357 || grid.tile(72,5,2)!==365 ||
      grid.tile(66,4,2)!==7 || grid.tile(66,4,0)!==2864) return input;
  const {paint}=workshop(input,picture,prepare);
  const hull=paint(147,10,7), rail=paint(143,10,1,1,1,26,29), seam=paint(145,8,5,3,1,22,6);
  const moss=paint(117,12,7), green=paint(117,12,7,10,12,18,18);
  const rock=paint(113,12,15,15,6,32,31), bone=paint(133,10,9,13,15,17,20);
  const ink=paint(133,10,1), slate=paint(113,12,15,14,18,24,27);
  if (!hull || !rail || !seam || !moss || !green || !rock || !bone || !ink || !slate) return input;
  const tops=new Map(), replace=new Map();
  for (const q of input) if (q.solid && q.n[1]===1 && q.c[1]>0) {
    const x=(q.c[0]-1)/2,z=(q.c[2]-1)/2;
    if (x<46 || z>22) continue;
    const k=x+z*grid.w;
    tops.set(k,q.c[1]);
    if (x<47 || z>21 || x===73 && z===12 || grid.anyPassable(x,z) || grid.tile(x,z,0)!==2864) continue;
    const tile=grid.tile(x,z,2), bed=grid.tile(x,z,1);
    const ship=x>=67 && z<=5 && tile===320+x-67+8*z;
    const hole=x>=53 && x<=55 && z>=19 && z<=20 && tile===725+x-53+8*(z-19);
    if (ship || hole || bed>=3392 && bed<=3482 && (tile===0 || [7,534,536,544,943,950,951,958,959].includes(tile)))
      replace.set(k,{x,z,art:q,reef:!ship && !hole && bed<3440});
  }
  const quads=[];
  for (const q of input) {
    const x=Math.floor((q.c[0]-.05*q.n[0])/2), z=Math.floor((q.c[2]-.05*q.n[2])/2);
    if (!q.solid && q.c[0]===145 && q.c[1]===1 && q.c[2]===10 && q.n[2]===1) continue;
    if (q.solid && q.c[1]>0 && replace.has(x+z*grid.w)) {
      if (q.n[1]===1) quads.push(prepare({...q,p:q.p.map(([u,,v])=>[u,0,v])}));
    } else quads.push(q);
  }
  const kit=workshop(quads,picture,prepare), plank=planking(quads,prepare);
  const {limb,crown}=wood(quads,prepare);
  function height(x,z) {
    const count=[0,-1,-grid.w,-grid.w-1].filter(d=>replace.get(x+z*grid.w+d)?.reef).length;
    return [.02,.02,.18,.39,2.4][count]*(1+.17*Math.sin(x*5+z*1.35));
  }
  for (const [k,{x,z,art,reef}] of replace) {
    if (reef) {
      const p=(u,v)=>[u*2,height(u,v),v*2];
      plank(p(x,z),p(x,z+1),p(x+1,z+1),p(x+1,z),sample(art));
    }
    for (const [dx,dz] of [[-1,0],[1,0],[0,-1],[0,1]]) {
      const next=k+dx+dz*grid.w;
      if (x+dx>=grid.w || replace.has(next) || !tops.has(next)) continue;
      const h=Math.min(tops.get(k),tops.get(next));
      kit.face([2*x+1+dx,0,2*z+1+dz],[-dz,0,dx],[0,1,0],[-dx,0,-dz],2,h,ink);
    }
  }
  // The unlit trench turns away to the west and south. Step the faces
  // of the two rims back into the dark without touching the eastern lane.
  for (const [x,z,r,h] of [[97.7,3,3.2,9],[98.6,9,4.3,7],[96.2,14,2.1,10],[98,22,3.6,6],
    [95.2,26,1.1,7],[97,33,2.4,8],[100,39,2.51,6],[127,42,1.95,6],[131,41,2.93,8],
    [136,42,2.91,7],[145,43,3.25,8],[148,35,1.26,6]]) {
    crown(x,h*.48,z,r,h*.53,r,slate,.47);
    crown(x+.1,h*.87,z-.21,.84*r,h*.31,.88*r,rock,-.57);
  }
  // The dark mineral clusters mark the ends of the first ledge. Buds of
  // pale coral follow the little forks and skulls in the source mosaic.
  for (const [x,z,r] of [[102,22,1.4],[106,12,1.65],[112,6,1.4],[114,16,1.6],[120,2,1.4],
    [128,6,1.26],[128,37,1.6],[134,38,1.55],[138,30,1.21],[143,34,1.33]]) {
    crown(x,1.24,z,r,1.83,r,rock,.21);
    crown(x-.33,2.9,z+.11,.73*r,1.13,.7*r,rock,-.3);
    crown(x+.67,1.54,z-.35,.65*r,1.14,.7*r,moss,.08);
  }
  for (const [x,z] of [[107,21],[114,9],[121,5],[125,7],[132,39],[141,29],[143,33],[137,37]]) {
    const point=(u,y,v,r)=>[x+u,y+.92,z+v,r];
    limb([point(0,0,0,.24),point(-.19,1.44,.14,.12),point(.14,2.81,.18,.066)],bone,6);
    for (const s of [-1,1]) {
      const v=.39*Math.sin(x);
      limb([point(-.16,1.35,.14,.12),point(.73*s,1.68,v,.076),point(.8*s,2.3,v,.044)],bone);
      limb([point(.73*s,1.68,v,.08),point(1.13*s,1.82,.26,.058),point(1.31*s,2.11,.34,.037)],bone);
    }
  }
  // Wrinkled rock beneath e31. A narrow green seam breaks up the
  // exposed face without hiding the crest at 12.02.
  for (const [y,r,d] of [[1.63,2.31,.58],[4.3,1.87,.33],[7.49,1.42,.24],[10.49,1.28,0]]) {
    crown(147+d,y,25,r,1.8,r,rock,-.24);
    crown(147+d,y+1.23,25,r*1.03,.49,r*1.07,green,.04);
  }
  stern(plank,limb,{hull,rail,seam,ink});
  return quads;
}

// Follow the underside of the stranded ship up from the keel. The
// lower belts stop at both openings, then splay out over the sand.
function stern(plank,limb,{hull,rail,seam,ink}) {
  const edge=[[134.1,.89],[135.95,2.7],[137.66,5.84],[140.34,5.84],[142.35,7.74],
    [143.64,9.57],[146.36,9.57],[147.94,9.6],[149.57,11.55]];
  const point=(i,y,d=0)=>{
    const [x,z]=edge[i], flare=Math.max(0,y-2.61);
    return [x-flare*(8-i)*.084-d*(8-i)*.11,y,z+flare*i*.059+d*i*.117+(y>=2.61 ? .66 : 0)];
  };
  const ys=[.016,1.38,2.46,2.61,4.14,5.71,7.27,8.94,9.31,11.26];
  const end=edge.length-1;
  for (let j=1;j<ys.length;j++) {
    const low=ys[j-1], high=ys[j];
    for (let i=0;i<end;i++) {
      if ((i===2 || i===5) && j<=3) continue;
      plank(point(i,high),point(i,low),point(i+1,low),point(i+1,high),
        j===9 ? rail : j===8 || j===3 ? seam : hull);
    }
    if (j>=4) {
      const r=j>=7 ? .24 : .095;
      limb(edge.map((_,i)=>[...point(i,high,.05),r]),j===8 ? rail : seam,6);
    }
  }
  for (const i of [1,2,3,5,6,8]) {
    limb([[...point(i,.11,.08),.29],[...point(i,2.56,.04),.29],[...point(i,3.31,.1),.29],
      [...point(i,8.99,.1),.29],[...point(i,11.31,.1),.35]],rail,6);
  }
  for (const i of [2,5]) {
    const [x,,z]=point(i,2.61);
    const back=i===2 ? 3.98 : 7.98, front=i===2 ? 5.94 : 9.91;
    plank([x,3.02,back],[x,0,back],[x+2.68,0,back],[x+2.68,3.02,back],ink);
    for (const u of [x+.32,x+2.36]) plank([u,2.61,front],[u,0,front],[u,0,back],[u,2.61,back],seam);
    limb([[x,2.83,z,.26],[x+1.24,2.96,z+.04,.29],[x+2.68,2.79,z,.2]],seam);
    limb([[x,1.62,front-.19,.13],[x+.19,2.63,front-.15,.19],[x+.84,2.87,z+.05,.08]],rail);
    limb([[x+2.77,.38,front-.19,.15],[x+2.7,1.96,front-.17,.12],[x+2.58,2.17,front-.12,.044]],rail);
  }
}

// The lower sand is one narrow continuous lane. Taller terraces are
// still passable on their own levels, including the shelves near e76–79.
// Fit the small reefs and shells in the blocked tiles of the lower lane.
function lagoon(grid,input,picture,prepare) {
  if (grid.tile(22,12,2)!==607 || grid.tile(12,13,2)!==574 || grid.tile(7,12,2)!==165 ||
      grid.tile(23,18,2)!==545 || grid.tile(14,17,2)!==173) return input;
  const front=(x,y,z)=>input.find(q=>!q.solid && q.atlas===0 && q.n[2]===1 &&
    Math.abs(q.c[0]-x)<.02 && q.c[1]===y && Math.abs(q.c[2]-z)<.03);
  const woodwork=front(19,1,28), coral=front(25,3,28), weed=front(27,3,28), plate=front(27,1,28);
  const rock=front(45,2.75,25), stone=front(47,2.875,37), grey=front(37,1,22), valve=front(29,1,35);
  if (!woodwork || !coral || !weed || !plate || !rock || !stone || !grey || !valve) return input;
  const dark=sample(valve,11,5,21,10), gold=sample(valve,11,0,20,3), pearl=sample(valve,11,15,20,24);
  const bark=sample(woodwork,2,12,23,20), green=sample(weed,9,16,11,19);
  const pink=sample(coral,9,17,25,24), blue=sample(plate,5,17,24,24), rim=sample(plate,11,17,22,19);
  const ochre=sample(rock,8,7,22,26), black=sample(rock,1,13,9,19), white=sample(grey,6,12,24,21);
  const moss=sample(stone,14,9,24,25);
  const shelf=workshop(input,picture,prepare).paint(9,3,24);
  if (!shelf) return input;
  const shell=[[0,11],[1,12],[11,13],[14,17],[24,13],[29,11],[23,19]].filter(([x,z])=>
    grid.tile(x,z,2)===173 && !grid.anyPassable(x,z));
  const barred=[[8,13],[9,13],[12,13],[13,13],[21,12],[22,12],[17,10],[18,10],[23,18]];
  if (barred.some(([x,z])=>grid.anyPassable(x,z))) return input;
  const quads=input.filter(q=>{
    if (q.solid || q.detail || q.atlas!==0) return true;
    const [x,y,z]=q.c;
    if (y===1 && shell.some(([u,v])=>x===2*u+1 && z===2*v+1)) return false;
    return !(x>=16 && x<=20 && z>26 && z<28 || x>=24 && x<=28 && z>26 && z<28 ||
      x>34 && x<38 && z>20 && z<22 || x>=43 && x<=45 && z>=24 && z<=26 ||
      x===47 && z===37);
  });
  const kit=workshop(quads,picture,prepare), {limb,crown}=wood(quads,prepare);
  for (const [x,z] of shell) clam(kit,limb,2*x+1,2*z+1,{dark,gold,pearl});
  // Coral on the rim grows toward the light along the lip of the
  // ledge. Keep the low points above head height, and the tall fans
  // off the upper walkable floor behind them.
  for (const [x,z,s,colour] of [[6,24,1,green],[14,24,1,green],[21,26,1,pink],
    [33,20,1,green],[46,16,1,blue],[52,18,1,green],[58,22,1,green],[9,36,-1,moss],
    [21,34,-1,blue],[26,34,-1,green],[31,36,-1,green],[36,38,-1,pink],
    [43,42,-1,blue],[49,40,-1,green],[55,36,-1,pink]]) {
    const r=1.86+.44*Math.sin(x*5);
    crown(x,3.38,z+s*.07,r,.69,.79,shelf,-.37*s);
    crown(x+.58,3.12,z+s*.06,.97,.55,.72,shelf,.39*s);
    crown(x-.56,3.89,z+s*.21,.94,.33,.51,shelf,.28*s);
    const at=(u,h,d,w)=>[x+u,h,z+d*s,w];
    const height=6.42+.71*Math.sin(z+x*.83);
    limb([at(0,3.78,.41,.18),at(-.11,4.78,.62,.14),at(.24,height,.72,.066)],colour,6);
    for (const a of [-1,1]) {
      limb([at(-.08,4.31,.53,.15),at(.51*a,4.76,.49,.11),at(.77*a,height-.22,.57,.057)],colour);
      limb([at(.51*a,4.76,.49,.1),at(1.02*a,4.86,.76,.081),at(1.23*a,5.47,.78,.04)],colour);
      limb([at(.65*a,5.15,.52,.06),at(1.02*a,5.82,.33,.04)],colour);
    }
  }

  // Splintered branch alongside the small closed shell e2.
  limb([[19.77,.4,26.67,.37],[18.06,.31,27,.29],[16.27,.64,26.77,.19]],bark,6);
  limb([[18.75,.34,26.88,.21],[17.31,.53,27.53,.17],[16.86,.97,27.64,.11]],bark);
  limb([[17.89,.41,27,.16],[17.22,1.08,26.61,.083]],bark);

  // The rock beside the arrival point stays clear of e5 (22,13).
  crown(44,.73,25,1.82,.76,.93,ochre,.06);
  crown(43.27,1.66,25.17,.95,.8,.71,black,-.17);
  crown(44.78,1.78,24.84,.93,.91,.7,ochre,.15);
  crown(44.14,2.76,25,.89,.73,.77,ochre,.17);
  limb([[47,.03,37,.76],[46.92,1.12,37,.69],[47.19,2.95,37,.49],
    [47.12,3.54,37,.36]],moss,6);
  crown(47.06,3.39,37,.43,.34,.48,white,.05);
  for (const [x,y,z,r] of [[35.35,.27,20.87,.86],[36.79,.51,21.13,.77],[35.42,1.37,21.02,.93],
    [36.35,2.07,21.06,.78],[35.9,2.74,21,.66],[27.06,.28,27,.73],[26.89,1.03,26.86,.85],
    [27.2,1.86,27.13,.62]]) {
    const cap=x>30 ? white : rim;
    kit.turned(x,z,.02,.38*r,[[y,.46*r,moss],[y+.21,r,x>30 ? moss : blue],[y+.31,r,cap]],cap);
  }
  // The collectible e83 is in the left half, at (12,13). Keep the
  // foreground and the entire lower part of that tile open.
  for (const [x,y,z,colour] of [[26.23,.12,26.75,pink],[27.38,1.16,26.79,green],[36.94,.77,20.56,green]]) {
    const p=(u,v,d,r)=>[x+u,y+v,z+d,r];
    limb([p(0,0,0,.16),p(-.05,1.48,.06,.12),p(.14,2.33,.23,.076),p(.1,2.71,.29,.036)],colour,6);
    for (const s of [-1,1]) {
      const n=s<0 && x===26.23 ? -.11 : s;
      limb([p(-.04,1.14,0,.12),p(.36*n,1.72,.21,.084),p(.46*n,2.44,.13,.06)],colour);
      limb([p(.36*n,1.72,.21,.078),p(.52*n,1.87,.46,.066),p(.54*n,2.17,.55,.035)],colour);
    }
  }
  return quads;
}

function clam({turned},limb,x,z,{dark,gold,pearl}) {
  turned(x,z,.02,.39,[[.23,.77,dark],[.39,.89,gold],[.45,.81,dark]],dark);
  turned(x,z+.06,.44,.28,[[.63,.43,pearl],[.89,.36,pearl],[1.04,.16,pearl]],pearl);
  // Ribs of the open valve fan away from the single hinge.
  for (let i=-3;i<=3;i++) {
    const d=i/3,h=1.82-.36*d*d;
    limb([[x,.35,z-.59,.069],[x+d*.49,1.16,z-.79,.18],[x+d*.71,h,z-.52,.172]],dark);
    limb([[x+d*.7,h-.1,z-.47,.17],[x+d*.72,h+.08,z-.45,.132]],gold);
  }
}

// The Old Sheep's shop. The path bends around a candle tree, between
// the two lamps and the four market stalls. Leave e8's approach to the
// player and the threshold at (17,3) on the original paving.
function winterSquare(grid,input,picture,prepare) {
  if (grid.tile(17,3,2)!==303 || grid.tile(17,13,2)!==938 || grid.tile(18,26,0)!==1599 ||
      grid.tile(8,18,2)!==1017 || grid.tile(28,18,2)!==892) return input;
  const source=(x,y,z)=>input.find(q=>q.atlas===0 && Math.abs(q.c[0]-x)<.02 &&
    Math.abs(q.c[1]-y)<.01 && Math.abs(q.c[2]-z)<.03);
  const frost=source(9,12,25), needles=source(7,12,25), snow=source(33,0,11);
  const fir=source(23,2.4375,25), candle=source(35,2.4375,27), roof=source(35,4,1);
  const shed=source(21,1,48), light=source(27,3,8), lamp=source(43,1,33);
  if (!frost || !needles || !snow || !fir || !candle || !roof || !shed || !light || !lamp) return input;
  const paint={
    snow:sample(frost,1,2,31,20), fir:sample(needles,4,0,30,17), frost:sample(snow),
    bark:sample(shed,1,2,7,30), grey:sample(lamp,10,14,17,18), wood:sample(shed,8,11,30,26),
    red:sample(fir,12,24,17,28), green:sample(candle,24,15,31,19), pine:sample(fir,27,9,31,15),
    gold:sample(fir,15,13,21,16), ivory:sample(candle,12,21,15,24), tiles:sample(roof),
    glass:sample(light,11,5,18,11), silver:sample(lamp,10,16,16,21),
  };
  const trees=[[6,12,936],[8,14,936],[11,12,936],[17,13,938],[23,12,936],[29,12,936],
    [6,22,942],[28,22,940]].filter(([x,z,id])=>[0,1].every(i=>[0,1].every(j=>
      grid.tile(x+i,z-j,2)===id+i-8*j && !grid.anyPassable(x+i,z-j))));
  const forest=new Set(), tall=new Map();
  for (const q of input) if (q.solid && q.c[1]>=4 && q.n[1]===1) {
    const x=(q.c[0]-1)/2,z=(q.c[2]-1)/2, key=x+z*grid.w;
    tall.set(key,q.c[1]);
    if (z>24 || grid.anyPassable(x,z)) continue;
    const art=grid.tile(x,z,2);
    const stack=x===32 && z>=9 && z<=12 && art===654 || x===6 && z===18 && art===697 ||
      x===7 && z===7 && art===676 || z===4 && [674,677,679].includes(art);
    if (stack || (x<=6 || x>=29) && art>=640 && art<=651 || trees.some(([X,Z])=>
        x>=X && x<X+2 && z>=Z-1 && z<=Z)) forest.add(key);
  }
  const quads=[];
  for (const q of input) {
    const [u,h,v]=q.c;
    const x=Math.floor((u-.05*q.n[0])/2), z=Math.floor((v-.05*q.n[2])/2);
    if (q.solid && h>0 && forest.has(z*grid.w+x)) {
      if (q.n[1]===1) quads.push(prepare({...q,p:q.p.map(([i,,j])=>[i,0,j]),uv:snow.uv}));
      continue;
    }
    if (!q.solid && q.atlas===0 && !q.detail) {
      if (trees.some(([X,Z])=>Math.abs(u-2*X-2)<=1 && Math.abs(v-2*Z-1)<=1 && h<5)) continue;
      if (v>=32 && v<=34 && (u>=31 && u<=33 || u>=41 && u<=43) && h<=3) continue;
      const rightEaves=v>36 && v<38 && Math.abs(u-57)<5 && (Math.abs(u-57)>3 || q.n[2]<0);
      const emptyEaves=v>46 && v<48 && Math.abs(u-23)>3 && Math.abs(u-23)<5;
      if (v===37 && u===21 || rightEaves || emptyEaves) continue;
    }
    if (q.solid && h>0 && x>=7 && x<=9 && z>=16 && z<=18 && !grid.anyPassable(x,z)) {
      // The stall beside e14 had its vendor repeated across both sides
      // and the roof. Keep the front intact under the gable.
      const [l,t,r,b]=paint.wood;
      const uv=q.n[2]===1 ? q.uv : [[l,t],[l,b],[r,b],[r,t]];
      quads.push(prepare({...q,uv,p:q.p.map(([i,y,j])=>[i,y>6 ? 8-.62*Math.abs(i-17) : y,j])}));
      continue;
    }
    quads.push(q);
  }
  const kit=workshop(quads,picture,prepare), {limb}=wood(quads,prepare);
  for (const key of forest) {
    const x=key%grid.w,z=Math.floor(key/grid.w);
    for (const [dx,dz] of [[1,0],[0,1],[-1,0],[0,-1]]) {
      const k=key+dx+dz*grid.w;
      if (x+dx<0 || x+dx>=grid.w || forest.has(k) || !tall.has(k)) continue;
      const h=Math.min(tall.get(key),tall.get(k));
      kit.face([2*x+1+dx,0,2*z+1+dz],[-dz,0,dx],[0,1,0],[-dx,0,-dz],2,h,paint.wood);
    }
    if (z%2 || x%2===0 || x===7 && z!==4 || x===29) continue;
    const offset=Math.sin(x*5+z*11);
    spruce(limb,paint,2*x+1+.21*offset,Math.max(3,2*z+1+.34*offset),0,9.87+2.32*offset,x===5 || x===31);
  }
  for (const [x,z,id] of trees) festiveFir(kit,limb,paint,2*x+2,2*z,id);
  for (const [x,z] of [[13,9],[15,15],[59,9],[13,37]]) {
    if (!forest.has(grid.w*((z-1)/2)+(x-1)/2)) continue;
    for (const [u,h] of [[-.36,.36],[.36,.36],[0,.91]])
      limb([[x+u,h,z-.81,.35],[x+u,h,z+.82,.35]],paint.wood,6);
    kit.post(x,z,1.1,1.32,1.02,1.83,paint.frost);
  }
  if ([9,10,11,12].every(z=>forest.has(z*grid.w+32))) for (const z of [19,21,23,25]) {
    kit.post(65,z,.03,.91,.54,1.99,paint.wood);
    for (const s of [-1,1]) {
      kit.beam([65+s*.61,.92,z],[65,1.54,z],.18,2,paint.wood);
      kit.beam([65+s*.62,1.07,z],[65,1.69,z],.12,2,paint.frost);
    }
    kit.post(65,z,.01,2.1,.37,.31,paint.bark);
    kit.post(65,z,2.11,2.22,.44,.43,paint.frost);
  }
  shopFront(kit,limb,paint);
  return quads;
}

function festiveFir({turned},limb,{red,green,pine,grey,gold,bark,ivory,snow},x,z,id) {
  const centre=id===938, white=id>=940, colour=id===942 ? red : gold;
  const height=centre ? 1.24 : 1;
  turned(x,z,.02,1.65,[[.27,1.85,grey],[.41,1.74,snow]],snow);
  turned(x,z,.38,.31,[[1.65,.24,bark]]);
  for (const [y,r,h] of [[.98,1.89,3.98],[2.26,1.54,4.93],[3.58,1.16,5.63]]) {
    turned(x,z,y*height,r*.33,[[height*(y+.17),r,white ? grey : pine],
      [height*(y+.36),r,white ? snow : green],[height*h,.09,white ? snow : pine]]);
  }
  if (id===940) return;
  for (let j=0;j<2;j++) {
    const wreath=Array.from({length:17},(_,i)=>{
      const a=i*Math.PI/8+x, d=1.83-j*.36-.18*Math.cos(4*a);
      return [x+Math.sin(a)*d,(1.67+j*1.36+.24*Math.cos(4*a))*height,z+Math.cos(a)*d,.05];
    });
    limb(wreath,centre ? red : gold);
    for (let i=0;i<16;i+=4) {
      const [u,y,v]=wreath[i];
      if (centre) {
        turned(u,v,y,.086,[[y+.47,.086,ivory],[y+.58,.038,gold]],gold);
      } else {
        const mat=(i===j*4 ? gold : red);
        limb([[u,y-.16,v,.098],[u,y,v,.21],[u,y+.16,v,.11]],mat,6);
      }
    }
  }
  const top=5.81*height;
  for (let i=0;i<5;i++) {
    const a=2*Math.PI*i/5;
    limb([[x,top,z,.26],[x+Math.sin(a)*.59,top+Math.cos(a)*.59,z,.046]],colour);
  }
}

function shopFront({beam,post,turned,lamp},limb,{wood,bark,frost,gold,glass,grey,tiles,red,green}) {
  // The door's changing picture and both shop windows stay in front
  // of the wall. Cap the facade with red tile and a snowy ridge.
  for (const x of [16,20,24,28,32,36,40,44,48,52]) {
    beam([x,8.94,.39],[x,6.12,9.97],3.99,.53,tiles);
    post(x,9.96,5.86,6.24,4.01,.45,wood);
    post(x,9.94,6.25,6.49,4,.63,frost);
  }
  beam([14,9.24,.47],[53.98,9.24,.47],.33,.81,frost);
  for (const x of [33.69,36.31]) {
    post(x,7.8,.01,4.31,.45,.44,bark);
    post(x,8.03,.15,4.12,.16,.12,gold);
    beam([x,3.55,8],[x,5.61,10.26],.21,.27,wood);
    post(x,10.26,4.76,5.64,.08,.08,grey);
    lamp(x,3.88,10.26,grey,glass);
  }
  post(35,8.14,4.07,4.38,3.21,.47,wood);
  post(35,8.22,4.37,4.52,3.35,.49,gold);
  for (const x of [19,26,33,40,47]) {
    const swag=(u,r)=>[x+3.46*u,5.68-.71*(1-u*u),10.18,r];
    limb([-1,-.5,0,.5,1].map(u=>swag(u,.14)),green,6);
    for (const u of [-.88,-.39,.12,.58]) {
      const [X,Y,Z]=swag(u,0);
      turned(X,Z,Y-.25,.07,[[Y-.13,.15,u<0 ? red : gold],[Y+.02,.11,u<0 ? red : gold]],gold);
    }
  }
  // Facing lamps stand on the blocked cells on either side of the
  // avenue. The arms point inwards, clear of the wandering encounter.
  for (const [x,s] of [[31,1],[43,-1]]) {
    turned(x,33,0,.61,[[.19,.62,grey],[.43,.33,grey],[.63,.18,gold],
      [4.67,.118,grey],[4.83,.21,gold],[5.16,.11,grey]],gold);
    limb([[x,4.58,33,.12],[x+s*.78,5,33,.127],[x+s*1.76,4.86,33,.13]],grey,6);
    lamp(x+s*1.76,3.95,33,grey,glass);
  }
  // Keep the original vendors and goods. Add sloping roofs, uprights,
  // and a counter edge to their flat cutouts. The empty stall has e11
  // directly on the counter; leave a gap through the middle.
  for (const [x,z] of [[17,38],[57,38],[55,8],[23,48]]) {
    for (const s of [-1,1]) {
      const u=x+2.84*s;
      post(u,z-.28,.06,5.97,.28,.52,bark);
      post(u,z-.31,.07,.45,.28,.61,grey);
      post(u,z-.31,2.1,2.31,.28,.61,gold);
      beam([x,8.13,z-.93],[x+s*3.71,5.87,z-.93],.41,3.08,wood);
      beam([x,8.34,z-.93],[x+s*3.71,6.08,z-.93],.12,3.14,frost);
      beam([x,8.16,z+.64],[x+s*3.71,5.9,z+.64],.41,.2,bark);
      beam([u,4.37,z+.11],[x+1.57*s,6.77,z+.11],.18,.18,wood);
      lamp(x+s*2.52,4.98,z+.52,grey,glass);
      if (x===23) post(x+2*s,z-.19,1.66,1.84,1.87,.36,wood);
    }
    if (x!==23) post(x,z-.19,1.66,1.84,5.91,.36,wood);
    if (x===57 || x===17) {
      // On the east stall VR wraps only the front image. Continue the
      // canopy over the two rows occupied by the vendor's table.
      if (x===57) {
        post(x,33.11,.02,6.1,5.84,.29,wood);
        post(x,33.11,6.1,6.84,4.24,.29,wood);
        post(x,33.11,6.84,7.52,2.1,.29,wood);
        post(x,33.11,7.52,7.99,.85,.29,wood);
        post(x,35.27,.05,1.81,5.78,4.52,bark);
        post(x,35.27,1.79,1.97,5.91,4.58,wood);
      }
      for (const s of [-1,1]) {
        post(x+s*2.92,33.2,.01,6.51,.25,.38,bark);
        post(x+s*2.91,35.42,5.41,6.39,.24,4.38,bark);
        beam([x,8.13,33.93],[x+s*3.71,5.87,33.93],.41,3.18,wood);
        beam([x,8.34,33.93],[x+s*3.71,6.08,33.93],.12,3.18,frost);
        beam([x+s*2.97,2.93,33.15],[x+s*2.97,5.63,35.78],.23,.29,wood);
      }
    }
  }
  // Two bollards frame the last two land cells but leave the boat's
  // button interaction from (18,26) unobstructed.
  for (const x of [35.34,38.66]) {
    turned(x,53.01,1,.43,[[1.21,.46,bark],[2.58,.29,wood],[2.73,.34,grey],[2.86,.39,frost]],frost);
    for (const y of [2.04,2.24]) turned(x,53.01,y,.41,[[y+.13,.41,gold]]);
  }
}
