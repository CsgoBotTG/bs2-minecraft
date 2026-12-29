import { sample, workshop } from '../../workshop.mjs';

// The same numbers in another VX tileset describe different artwork.
const maps = new Map([
  [38,[80,41,38,grove]], [71,[90,40,38,grove]], [74,[25,30,38,nest]],
  [72,[20,20,38,blueCaps]], [73,[40,31,38,william]],
  ...[87,88,89,90].map(id=>[id,[30,30,49,crossroads]]),
  [75,[35,70,41,foyer]], [77,[20,45,41,corridors]], [80,[30,30,42,kitchen]],
  [82,[40,37,46,descent]], [42,[61,50,44,feast]], [83,[45,65,44,cake]],
  [84,[60,30,44,passage]], [115,[23,21,59,pumpkin]], [116,[30,30,59,pumpkin]],
  [81,[37,20,45,cellar]], [19,[37,20,45,cellar]], [18,[22,20,27,ruin]],
  [76,[23,35,41,westWing]], [200,[20,30,31,westWing]],
  [78,[25,35,41,scullery]], [79,[35,45,41,scullery]],
  [39,[55,45,39,village]], [40,[35,30,39,backyard]], [41,[31,37,40,manor]],
]);

export function duchess(mapId, grid, quads, picture, prepare) {
  const spec = maps.get(mapId);
  if (!spec || grid.w !== spec[0] || grid.h !== spec[1] || grid.map.tileset_id !== spec[2]) return quads;
  if (mapId===75) galleryEdge(grid,quads,prepare);
  if (mapId===19 || mapId===81) landing(grid,quads,prepare);
  if (mapId===82) descentSteps(grid,quads,prepare);
  const shop = workshop(quads, picture, prepare);
  // Scenery precedes the event atlas. Never remove terrain, walk surfaces
  // or animated tiles, even if they coincide with one of the standees.
  const art = quads.filter(q => !q.solid && !q.detail && q.atlas === 0 && q.n[1] === 0);
  const remove = new Set();
  spec[3](grid, shop, art, remove, mapId);
  return remove.size ? quads.filter(q => !remove.has(q)) : quads;
}

// The tall amanitas use a five-column sprite with an off-centre stalk.
// The other four varieties use a four-column sprite. VR folds all of them
// into narrow boxes, mirroring the painted stalk on the north side.
const amanitas = [500,756];
const parasols = [329,369,585,625];
const ruffled = [289,545];
const cloud = [373,629];

// The violet verge is only .7 blocks high in VR, rounded to one in the
// voxel map. Root the trees on the verge, not on the road or an event.
function verge(grid, {paint,beam,turned}, id) {
  const east = id===38;
  const bark = east ? paint(34,1,5,12,2,20,26) : paint(7,0,1,6,0,18,30);
  // The border at (1,4,1) is nearly solid black. Use the flecked
  // violet from the static northern exit. (73,0,9) is animated.
  const leaves = east ? paint(143,0,1,4,3,28,26) : paint(9,0,1,4,3,28,26);
  const shade = east ? paint(129,0,27,4,3,28,26) : leaves;
  if (!bark || !leaves || !shade) return;
  // Approach, fire, fork, then the northern road. Keep the low branch
  // on the bank side and stagger the crowns on opposite sides of a path.
  const trees = east ? [
    [60,37,1,0,6.1],[64,35,-1,0,7.6],[68,32,-1,0,5.3],[60,28,1,0,7.2],
    [74,26,-1,0,6.5],[64,21,1,0,5.3],[63,16,1,0,7.4],[76,15,-1,0,6.4],
    [74,8,-1,0,5.8],[67,3,0,1,6.7],[52,15,-1,0,7.5],[35,23,1,0,6.4],
    [28,27,0,1,5.3],[21,22,-1,0,6.7],
  ] : [
    [15,38,1,0,6.3],[18,37,-1,0,7.4],[21,34,-1,0,5.4],[11,29,1,0,6.5],
    [15,25,1,0,7.1],[9,22,1,0,5.2],[6,16,-1,0,6.6],[2,11,1,0,7.4],
    [6,7,-1,0,5.2],[2,2,1,0,6.4],[28,36,-1,0,6.2],[40,27,-1,0,5.4],
    [49,30,-1,0,7.3],[61,27,-1,0,6.4],[71,17,-1,0,5.7],[67,3,1,0,7.2],
  ];
  for (const [i,j,dx,dz,h] of trees) {
    const tile = grid.tile(i,j,0);
    if (tile<2912 || tile>=2960 || grid.tile(i,j,2) || grid.anyPassable(i,j) ||
        !grid.anyPassable(i+dx,j+dz)) continue;
    const x=2*i+1, z=2*j+1;
    turned(x,z,.94,.78,[[1.54,.48,bark],[3.72,.31,bark],[h,.23,bark]],bark);
    for (const side of [-1,1]) {
      beam([x,1.97,z],[x+side*.86,.96,z],.26,.32,bark);
      beam([x,1.74,z],[x,.96,z+side*.84],.29,.29,bark);
      const a=side===1 ? 1.65 : -1.08, y=side===1 ? h : h-1.17;
      const X=x+a*dx, Z=z+a*dz;
      beam([x,3.54,z],[X,y+.41,Z],.37,.41,bark);
      const r=side===1 ? 2.26 : 1.72;
      turned(X,Z,y,.29,[[y+.61,r,shade],[y+1.42,r*.84,leaves],
        [y+2.01,r*.37,leaves]],leaves);
    }
  }
}

// Replace only matching crossed planes. The red and green clusters
// have different silhouettes and may stand on either side of a step.
function spores(grid,{beam,turned},art,remove) {
  for (const q of art) {
    const [x,y,z]=q.c, i=(x-1)/2, j=(z-1)/2;
    if (q.n[2]!==1 || !Number.isInteger(i) || !Number.isInteger(j) || y>1.71) continue;
    const tile=grid.tile(i,j,2);
    if (![701,838,955,972].includes(tile) || grid.anyPassable(i,j)) continue;
    const side=art.find(a=>a.n[0]===1 && a.c[0]===x && a.c[1]===y && a.c[2]===z &&
      a.uv[0][0]===q.uv[0][0] && a.uv[0][1]===q.uv[0][1]);
    if (!side) continue;
    const base=Math.round(y-1), large=tile===701;
    remove.add(q); remove.add(side);
    if (tile===972) {
      // The scarlet cap at the first turn has two upturned lobes.
      const foot=sample(q,12,24,19,29), rim=sample(q,6,15,21,18);
      const red=sample(q,10,7,21,15), spots=sample(q,12,3,18,8);
      turned(x,z,base,.26,[[base+.4,.31,foot],[base+.79,.18,foot],
        [base+.98,.74,rim],[base+1.33,.63,red],[base+1.92,.1,spots]],spots);
      for (const sign of [-1,1])
        turned(x+sign*.56,z,base+.86,.08,[[base+1.2,.31,red],[base+1.48,.13,spots]],spots);
      continue;
    }
    const skin=large ? sample(q,6,6,14,15) : sample(q,19,6,27,15);
    const shade=large ? sample(q,8,14,14,19) : sample(q,20,13,26,18);
    for (const [dx,dz,h,r] of large ? [[-.34,0,1.28,.49],[.46,0,.96,.29]] :
      [[.31,0,1.24,.47],[-.5,0,.83,.26],[0,.49,.5,.21]]) {
      const X=x+dx, Z=z+dz, Y=base+h;
      beam([x,base,z],[X,Y,Z],.1,.12,shade);
      turned(X,Z,Y-r,.09,[[Y,r,shade],[Y+r*.66,r*.82,skin],[Y+r,.13,skin]],skin);
    }
  }
}

// Three separate crosses at ground level, then a single wide cross on
// each higher row. The outside feet are transparent in both tile sheets.
function bellCap(grid,{turned},art,remove,i,j,tile) {
  const pearl=tile===414 || tile===670, rows=pearl ? 4 : 3;
  const x=2*i+1, z=2*j+1;
  if (i<1 || i+1>=grid.w || j+1<rows || j+1>=grid.h) return;
  const group=[], centre=[];
  for (let col=-1; col<=1; col++) {
    if (grid.anyPassable(i+col,j)) return;
    for (let row=0; row<rows; row++) {
      if (grid.tile(i+col,j-row,2)!==tile+col-8*row) return;
      const X=x+2*col, y=1.7+row*2;
      const at=(u,v,k)=>art.find(q=>q.n[k]===1 && q.c[0]===u &&
        Math.abs(q.c[1]-y)<.01 && q.c[2]===v);
      const front=at(X,z,2), side=row ? at(x,z-2*col,0) : at(X,z,0);
      if (!front || !side || front.uv.some(([u,v],index)=>
          side.uv[index]?.[0]!==u || side.uv[index]?.[1]!==v)) return;
      group.push(front,side);
      if (!col) centre.push(front);
    }
  }
  for (const q of group) remove.add(q);
  const stem=sample(centre[0],11,4,21,21);
  if (pearl) {
    const skirt=sample(centre[1],8,20,23,26), ivory=sample(centre[2],4,6,26,28);
    const top=sample(centre[3],7,21,24,30);
    turned(x,z,.94,.71,[[1.65,.85,stem],[2.96,.4,stem],[3.38,.54,skirt],
      [3.71,2.38,skirt],[4.36,2.79,ivory],[6.35,2.13,ivory],[7.54,.87,top]],top);
  } else {
    const lip=sample(centre[1],4,17,28,26), spiral=sample(centre[2],3,6,29,25);
    turned(x,z,.94,.54,[[1.48,.63,stem],[2.66,.28,stem],[3.12,2.23,lip],
      [3.45,2.51,spiral],[3.88,2.22,lip],[4.58,1.71,spiral],
      [4.81,1.49,lip],[5.98,.61,spiral]],spiral);
  }
}

// The small orange cups are split between a thin stalk on the last row
// and a crossed bowl a full tile behind it. At the second site the bowl
// is a single wide cross. The red spiral at the camp has no separate foot.
function smallCap(grid,{turned},art,remove,i,j,tile) {
  const cup=tile===451, x=2*i+2, z=2*j+1, centre=cup ? z-2 : z;
  const group=[], at=(u,h,v,k,s=1)=>art.find(q=>q.n[k]===s &&
    Math.abs(q.c[0]-u)<.001 && Math.abs(q.c[1]-h)<.001 && Math.abs(q.c[2]-v)<.001);
  for (const d of [-1,1]) {
    const col=i+(d+1)/2;
    if (grid.anyPassable(col,j) || (cup && grid.anyPassable(col,j-1))) return;
    for (let r=0;r<(cup?3:2);r++)
      if (grid.tile(col,j-r,2)!==tile+(d+1)/2-8*r) return;
    for (const h of cup ? [1.7,3.7] : [1,3]) {
      const front=at(x+d,h,centre,2);
      const side=at(x,h,centre-d,0) ?? at(x+d,h,centre,0);
      if (!front || !side || !front.uv.every(([u,v],k)=>side.uv[k]?.[0]===u && side.uv[k]?.[1]===v)) return;
      group.push(front,side);
    }
    if (cup) for (const s of [1,-1]) {
      const foot=at(x+d,1.575,z+s*.05,2,s);
      if (!foot) return;
      group.push(foot);
    }
  }
  for (const q of group) remove.add(q);
  if (cup) {
    const stem=sample(group[10],0,4,3,23), orange=sample(group[0],10,3,17,12);
    const heart=sample(group[6],1,2,13,13);
    turned(x,z-1,.93,.35,[[1.58,.22,stem],[2.47,.16,stem],[2.88,1.09,orange],
      [3.59,1.66,orange],[3.78,1.56,orange],[3.83,1.23,orange]],heart);
  } else {
    const stem=sample(group[0],28,10,32,28), red=sample(group[6],2,10,19,29);
    const stripe=sample(group[2],16,8,31,24);
    // Keep the brim above eye level on both sides of the road.
    turned(x,z,0,.32,[[.42,.37,stem],[2.46,.18,stem],[2.76,1.17,red],
      [3.14,1.69,red],[3.48,1.73,stripe],[3.86,1.32,red],[4.05,1.26,stripe],
      [4.42,.64,red]],stripe);
  }
}

function grove(grid, shop, art, remove, id) {
  const {turned, beam} = shop;
  const arrival = id === 38 ? [62,39] : [17,38];
  if (!grid.anyPassable(...arrival)) return;
  verge(grid,shop,id);
  spores(grid,shop,art,remove);
  if (id===38) {
    smallCap(grid,shop,art,remove,63,31,829);
    camp(grid, shop, art, remove);
  } else {
    smallCap(grid,shop,art,remove,16,31,451);
    smallCap(grid,shop,art,remove,47,33,451);
  }
  if (id===71) chanterelle(grid, shop, art, remove, 18,30,449,.7);
  for (const q of art) {
    if (q.n[2] !== 1 || Math.abs(q.c[1]-1.7) > .01) continue;
    const i = Math.floor(q.c[0]/2), j = Math.floor(q.c[2]/2);
    const tile = grid.tile(i,j,2), tall = amanitas.includes(tile);
    if ([414,438,670,694].includes(tile)) {
      bellCap(grid,shop,art,remove,i,j,tile);
      continue;
    }
    if (!tall && !parasols.includes(tile) && !ruffled.includes(tile) &&
        !cloud.includes(tile) && tile !== 293 && tile !== 549) continue;
    const rows = tall ? 6 : 5, w = tall ? 5 : 4;
    const centre = 2*i+(tall ? 1 : 2), z = 2*j+1;
    if (i+1>=grid.w || j+1<rows || grid.anyPassable(i,j) || grid.anyPassable(i+1,j) ||
        grid.tile(i+1,j,2)!==tile+1 || grid.tile(i,j-rows+1,2)!==tile-8*(rows-1)) continue;
    // Keep cropped sprites along the map edges and merged groups of plants.
    if (centre-w<0 || centre+w>grid.w*2 || z-w<0) continue;
    const group = art.filter(({c:[x,y,v],n}) => Math.abs(x-centre)<w && Math.abs(v-z)<1 &&
      (n[2] && Math.abs(v-z-n[2]*.98)<.01 || n[0] && Math.abs(x-centre-n[0]*(w-.02))<.01));
    const front = group.filter(a => a.n[2] === 1);
    const at = (col,row) => front.find(a => Math.abs(a.c[0]-(2*(i+col)+1))<.03 &&
      Math.abs(a.c[1]-1.7-2*row)<.01);
    if (group.length !== (tall ? 56 : 38) || front.length !== (tall ? 24 : 16) ||
        at(0,0)!==q || !at(0,1) || !at(0,3) || !at(1,3) || !at(0,4)) continue;
    const x = 2*i+2;
    const skin = sample(q,23,5,30,19), stem = sample(at(0,1),27,4,31,25);
    const gill = sample(at(0,1),26,2,31,8);
    const shade = sample(at(1,3),2,3,28,30);
    const flush = sample(at(0,3),3,1,30,30), tip = sample(at(0,4),11,14,30,31);
    for (const a of group) remove.add(a);
    // Each foot stays inside the original two blocked cells. The cap rises
    // above the neighbouring path. Retain the collar of the spotted species.
    const flat = parasols.includes(tile), frill = ruffled.includes(tile);
    const r = tall ? 4.82 : flat ? 3.9 : 3.47;
    const h = tall ? 5.9 : flat ? 6.72 : 5.8;
    const capX = tall ? centre : x, capZ = Math.min(z,grid.h*2-r);
    // The box is only 1.96 blocks deep, even on the last row. Bend
    // the neck inland above head height to support the inset cap.
    const stalk=[[1.27,.91,skin],[2.15,tall ? .86 : .62,skin],[3.8,tall ? .67 : .42,stem]];
    if (capZ===z) stalk.push([h+.62,.56,stem]);
    else beam([x,3.54,z],[x,h+.62,capZ],tall ? 1.19 : .82,.91,stem);
    turned(x,z,.7,.62,stalk);
    if (flat || frill)
      turned(x,z,3.54,.46,[[3.71,.86,gill],[4.57,.42,stem]]);
    turned(capX,capZ,h-.24,tall ? 1.67 : .48,[
      [h+.47,r*.92,gill],[h+.77,r,shade],[h+(flat ? 1.55 : 2.55),r*.96,flush],
      [h+(flat ? 2.36 : 3.72),r*.72,shade],[h+(tall ? 5.53 : flat ? 3.07 : 4.39),r*.38,tip],
    ],tip);
    for (const sign of [-1,1]) {
      // Ribbing under the cap, where the flat artwork was invisible edge-on.
      beam([x,h-.5,capZ],[capX+sign*r*.89,h+.44,capZ],.18,.24,stem);
      beam([capX,h-.29,capZ],[capX,h+.44,capZ+sign*r*.88],.18,.24,stem);
    }
  }
}

function blueCaps(grid, shop, art, remove) {
  if (!grid.anyPassable(10,1)) return;
  chanterelle(grid, shop, art, remove, 10,14,705,0);
  for (const [i,j] of [[5,13],[13,15]]) {
    if (grid.tile(i,j,2)!==938) continue;
    const x=2*i+2, z=2*j+1;
    const pair = art.filter(q=>Math.abs(q.c[0]-x)<=1 && Math.abs(q.c[2]-z)<=1);
    const top = pair.find(q=>q.n[2]===1 && q.c[1]===3);
    if (!top || pair.length!==8 || grid.anyPassable(i,j) || grid.anyPassable(i+1,j)) continue;
    const water=sample(top,17,9,29,25), lip=sample(top,10,13,14,19);
    for (const q of pair) remove.add(q);
    shop.turned(x,z,0,.24,[[1.54,.12,lip],[2.5,.57,water],[3,1.31,water],
      [3.25,1.45,lip]],water);
  }
}

// The same four exits stay equally open on each visit. The different
// mushroom at the entrance and its colour distinguish the four clearings.
function crossroads(grid, shop, art, remove, id) {
  const [i,j,tile,centre] = [
    [14,5,796,3201],[26,16,986,3248],[14,3,907,3296],[7,16,428,2048],
  ][id-87];
  if (!grid.anyPassable(15,15) || grid.tile(15,15,0)!==centre ||
      grid.tile(i,j,2)!==tile || grid.anyPassable(i,j)) return;
  const bark = shop.paint(28,1,3,12,2,19,29);
  const x = 2*i+(id===90 ? 1 : 2), z = 2*j+1;
  const group = art.filter(q=>Math.abs(q.c[0]-x)<=1 && Math.abs(q.c[2]-z)<=1);
  const front = group.filter(q=>q.n[2]===1);
  const cap = front.find(q=>q.c[1]===3), foot = front.find(q=>q.c[1]===1);
  if (!bark || !cap || !foot || group.length!==(id===90 ? 4 : 8)) return;
  const skin = id===90 ? sample(cap,12,11,20,26) : id===88 ? sample(cap,8,19,29,30) : sample(cap,10,9,29,25);
  const stem = id===90 ? sample(foot,14,15,18,24) : sample(foot,29,17,31,24);
  for (const q of group) remove.add(q);
  const radius = id===90 ? .75 : 1.73;
  shop.turned(x,z,0,.37,[[.49,.33,stem],[1.84,.21,stem],[2.47,.49,stem],
    [2.77,radius,skin],[3.42,radius*.92,skin],[3.94,.39,skin]],skin);
  for (const s of [-1,1]) for (const t of [6,17,44,55]) {
    const wall = 31+s*3;
    shop.beam([wall,2.7,t],[wall-s*1.6,4.12,t],.43,.58,bark);
    shop.beam([t,2.7,wall],[t,4.12,wall-s*1.6],.58,.43,bark);
    for (const [u,v] of [[wall+s*.12,t],[t,wall+s*.12]])
      shop.turned(u,v,3.03,.22,[[3.35,1.06,bark],[3.58,1.12,skin],[3.98,.52,skin]],skin);
  }
}

// Shisha sits one cell behind the pale milkcap. The tall crossed faces
// hid her on approach. Lower the central cup and keep the two smaller ones.
function nest(grid, {paint,turned,beam}, art, remove) {
  if (grid.tile(12,11,2)!==984 || grid.tile(13,11,2)!==985 ||
      !grid.anyPassable(12,12) || !grid.anyPassable(12,28)) return;
  const bark = paint(23,1,12,13,5,19,25), amber = paint(25,6,7,10,13,22,22);
  const group = art.filter(q=>q.c[0]>=22 && q.c[0]<=30 && q.c[2]>=21 && q.c[2]<=25);
  const bowl = group.find(q=>q.c[0]===25 && q.c[1]===3 && q.n[2]===1);
  const foot = group.find(q=>q.c[0]===25 && q.c[1]===1 && q.n[2]===1);
  if (!bark || !amber || group.length!==12 || !bowl || !foot) return;
  const cream = sample(bowl,14,9,29,24), edge = sample(bowl,6,20,11,25);
  const stem = sample(foot,26,10,30,24);
  for (const q of group) remove.add(q);
  for (const [x,z,r,h] of [[23,23,.84,.78],[26,23,1.24,.52],[29,25,.89,.88]]) {
    turned(x,z,0,.32,[[.27,.39,stem],[h,.19,stem],[h+.27,r*.74,cream],
      [h+.42,r,edge],[h+.54,r*.91,cream]],cream);
  }
  // Bracket fungi grow out of the trunks around the hollow and its neck.
  for (const [x,z,r] of [[11,16,1.65],[15,14,1.4],[19,14,1.9],[25,12,1.4],[31,12,1.74],
    [35,14,1.2],[39,16,1.92],[24,49,1.14],[28,49,1.24],[24,54,.96],[28,54,.89]]) {
    turned(x,z,3.17,.23,[[3.55,r,bark],[3.78,r,amber],[4.04,r*.64,amber]],amber);
    turned(x,z,4.37,.19,[[4.68,r*.66,bark],[4.94,r*.61,amber]],amber);
  }
  for (const side of [-1,1]) {
    for (const z of [49,54])
      beam([26+side*2.15,3.1,z],[26+side*.04,5.86,z],.37,.53,bark);
    beam([26+side*1.89,5.73,54],[26+side*1.89,5.73,46],.34,.4,bark);
  }
}

// A luminous spore one cell behind the camp fire. Keep its narrow stalk
// away from e74 and preserve the original blue-white highlight.
function camp(grid, {turned}, art, remove) {
  if (grid.tile(68,16,2)!==481 || grid.anyPassable(68,16) || !grid.anyPassable(68,17)) return;
  const group = art.filter(({c:[x,,z]})=>x===137 && z===33);
  const front = group.filter(q=>q.n[2]===1).sort((a,b)=>a.c[1]-b.c[1]);
  if (group.length!==8 || front.length!==4) return;
  const stem = sample(front[1],19,6,23,20), ice = sample(front[3],12,14,20,26);
  const blue = sample(front[2],11,4,21,17);
  for (const q of group) remove.add(q);
  turned(137,33,0,.29,[[.8,.14,stem],[4.83,.13,stem],[5.49,.46,blue],
    [6.11,.98,blue],[7.09,.76,ice],[7.85,.21,ice]],ice);
}

// Joined three-wide cup. Its side pieces share their row with smaller fungi.
function chanterelle(grid, {turned}, art, remove, i,j,tile,base) {
  if (grid.tile(i,j,2)!==tile || grid.anyPassable(i,j)) return;
  const x = 2*i+1, z = 2*j+1;
  const group = art.filter(({c:[u,y,v],n})=> Math.abs(y-base-4)<3.05 &&
    (n[2]===1 && v===z && (u===x || y>base+4 && Math.abs(u-x)===2) ||
     n[0]===1 && u===x && (v===z || y>base+4 && Math.abs(v-z)===2)));
  const centre = group.filter(q=>q.n[2]===1 && q.c[0]===x).sort((a,b)=>a.c[1]-b.c[1]);
  if (group.length!==16 || centre.length!==4) return;
  const stem = sample(centre[1],13,6,17,25), cup = sample(centre[2],5,7,26,23);
  const rim = sample(centre[3],9,5,24,10);
  for (const q of group) remove.add(q);
  turned(x,z,base,.45,[[base+1.82,.18,stem],[base+3.33,.26,stem],
    [base+4.41,1.19,cup],[base+5.73,2.52,cup],[base+6.02,2.66,rim]],cup);
}

// On this side of the forest the floor is dotted with green spores.
// Bent roots frame the approach. Nothing stands across William's jump,
// the Pumpkin Knight's diagonal or the seven steps west from (27,17).
function william(grid, {paint,post,beam,turned}) {
  if (grid.tile(33,17,2)!==954 || !grid.anyPassable(27,17) || !grid.anyPassable(6,9)) return;
  const bark = paint(45,6,21,13,3,18,30), green = paint(67,0,35,13,18,17,22);
  const gold = paint(39,4,15,7,5,20,13), rock = paint(3,1,14);
  if (!bark || !green || !gold || !rock) return;
  for (const [x,z,s] of [[74,34,1],[74.6,38,-1],[69,32,1],[69,40,-1],[63,32,1],[63,40,-1]]) {
    post(x,z,0,4.27,.64,.48,bark);
    beam([x,2.72,z],[x,4.87,z+s*1.94],.42,.39,bark);
    beam([x,4.82,z+s*1.84],[x,5.25,z+s*2.7],.23,.23,bark);
    turned(x,z+s*1.77,3.98,.12,[[4.16,.33,green],[4.58,.22,green]],green);
  }
  for (const x of [9,17]) {
    post(x,24.8,0,3.47,1.3,1.56,rock);
    post(x,24.8,3.42,3.7,1.54,1.84,gold);
    turned(x,24.8,3.7,.53,[[4.42,.72,rock],[5.01,.26,gold]],gold);
  }
}

// Bare trees on the three approaches to the well. The original crossed
// planes extend a block into the road. Keep low roots and limbs inside
// the two planted tiles and turn the taller forks away from the houses.
function pollards(grid,{beam},art,remove) {
  for (const [i,j,lean,h,reach] of [[38,35,-1,3.83,.87],[43,39,1,4.54,1.52],[47,31,1,3.31,1.14]]) {
    const x=2*i+2, z=2*j+1, group=[];
    for (const d of [-1,1]) for (const row of [0,1]) {
      const col=i+(d+1)/2;
      if (grid.tile(col,j-row,2)!==832+(d+1)/2-8*row || grid.anyPassable(col,j)) continue;
      const at=(u,v,k)=>art.find(q=>q.n[k]===1 && q.c[0]===u &&
        q.c[1]===.9375+2*row && q.c[2]===v);
      const front=at(x+d,z,2), side=at(x,z-d,0);
      if (front && side && front.uv.every(([u,v],k)=>side.uv[k]?.[0]===u && side.uv[k]?.[1]===v))
        group.push(front,side);
    }
    if (group.length!==8) continue;
    for (const q of group) remove.add(q);
    const bark=sample(group[0],28,10,32,28), wood=sample(group[4],0,10,4,25);
    const elbow=x+lean*.34;
    beam([x,-.06,z],[elbow,1.8,z],.47,.5,bark);
    beam([elbow,1.66,z],[x,2.77,z],.33,.36,wood);
    for (const s of [-1,1]) {
      beam([x,.69,z],[x+s*.91,.06,z],.24,.32,bark);
      const tip=elbow+s*1.14, fork=s===lean?2.19:2.52;
      beam([elbow,1.66,z],[tip,fork,z],.19,.24,bark);
      beam([tip,fork-.08,z],[tip+s*.28,fork+.63,z],.12,.15,wood);
      beam([x,2.67,z],[x,h-(s===lean?0:.46),z+s*reach],.16,.19,bark);
    }
    beam([x,h-.08,z+lean*reach],[x-lean*.53,h+.35,z+lean*reach],.11,.12,wood);
  }
}

// A two-cell well marks the turn by the stockade. Build its own pitched
// canopy, spindle, bucket and stone ring, clear of the movable gate at x=39.
function village(grid, shop, art, remove) {
  const {paint,post,beam,turned} = shop;
  pollards(grid,shop,art,remove);
  if (grid.tile(44,34,2)!==866 || grid.tile(45,34,2)!==867 ||
      grid.anyPassable(44,34) || grid.anyPassable(45,34) || !grid.anyPassable(40,43)) return;
  const stone = paint(37,1,68), wood = paint(66,3,37,5,3,19,21);
  const straw = paint(10,11,9,5,3,19,27), dark = paint(31,1,20,6,19,28,30);
  const group = art.filter(({c:[x,,z]})=>x>=89 && x<=91 && z>=68 && z<=70);
  if (!stone || !wood || !straw || !dark || group.length!==12 ||
      group.filter(q=>q.n[2]===1 && q.c[2]===69).length!==6) return;
  for (const q of group) remove.add(q);
  for (const s of [-1,1]) {
    const x = 90+s*1.46;
    post(x,69,0,4.37,.35,.38,wood);
    post(x,69,.02,.43,.61,.62,stone);
    beam([x,2.9,69],[90+s*.54,4.19,69],.21,.21,wood);
    beam([90+s*2.56,3.82,69],[90,5.7,69],.31,3.83,straw);
    for (const z of [67.11,70.89]) beam([90+s*2.63,3.73,z],[90,5.71,z],.22,.19,wood);
  }
  post(90,69,5.59,5.84,.32,4.13,wood);
  post(90,69,4.11,4.41,4.17,.42,wood);
  post(90,69,2.87,3.06,3.88,.21,wood);
  post(91.92,69,2.31,3.07,.15,.18,dark);
  post(90,69,1.09,2.96,.07,.07,straw);
  for (const y of [.04,.48,.92]) {
    post(90,68.25,y,y+.4,2.58,.36,stone);
    post(90,69.75,y,y+.4,2.58,.36,stone);
    for (const s of [-1,1]) post(90+s*1.09,69,y,y+.4,.38,1.18,stone);
  }
  post(90,69,.07,.26,2,1.39,dark);
  turned(90,69,1.27,.34,[[1.81,.46,wood],[1.91,.47,dark]],dark);
  logs(grid,shop,art,remove);
}

function backyard(grid, shop, art, remove) {
  if (grid.tile(14,24,2)!==854 || !grid.anyPassable(17,13) || !grid.anyPassable(17,11)) return;
  logs(grid,shop,art,remove);
  // e2 and e3 together are the jumping house. Only fixed timber here.
  const timber = shop.paint(22,1,9,24,6,26,21), cut = shop.paint(22,1,9,12,6,15,9);
  if (!timber || !cut) return;
  for (const x of [29.94,42.06]) {
    shop.post(x,53,0,4.82,.81,.82,timber);
    shop.post(x,53,4.78,4.91,.83,.84,cut);
    shop.beam([x,2.53,53],[x+Math.sign(36-x)*2.1,4.44,53],.37,.39,timber);
  }
  shop.post(36,53,4.29,4.69,13.83,.68,timber);
}

function logs(grid, {post,beam}, art, remove) {
  for (const q of art) {
    const [x,y,z] = q.c, i=(x-1)/2, j=(z-1)/2;
    if (q.n[2]!==1 || y!==1 || !Number.isInteger(i) || !Number.isInteger(j) ||
        grid.tile(i,j,2)!==854 || grid.anyPassable(i,j)) continue;
    const side = art.find(a=>a.n[0]===1 && a.c[0]===x && a.c[1]===1 && a.c[2]===z &&
      a.uv[0][0]===q.uv[0][0] && a.uv[0][1]===q.uv[0][1]);
    if (!side) continue;
    remove.add(q); remove.add(side);
    const oak = sample(q,24,6,26,20), split = sample(q,12,7,15,10);
    for (const s of [-1,1]) {
      post(x+s*.36,z,0,.39,.48,1.78,oak);
      beam([x-.82,.58,z+s*.39],[x+.82,.58,z+s*.39],.36,.41,split);
    }
    beam([x-.37,1.14,z],[x+.86,.16,z],.31,.44,oak);
  }
}

function manor(grid, {paint,beam,post,cutout,lamp}, art, remove) {
  if (grid.tile(12,21,2)!==478 || grid.tile(18,21,2)!==478 ||
      grid.anyPassable(12,21) || grid.anyPassable(18,21) || !grid.anyPassable(15,24)) return;
  const roof = paint(29,6,19), oak = paint(25,3,14,4,4,23,26);
  const stone = paint(39,6,35,2,15,14,28), brass = paint(27,3,50,5,4,18,8);
  const group = art.filter(({c:[x,,z]})=>x>=24 && x<=38 && z>=42 && z<=44);
  const fringe = group.find(q=>q.c[0]===31 && q.c[1]===7 && q.n[2]===1);
  if (!roof || !oak || !stone || !brass || !fringe || group.length!==34) return;
  // The lower back and side panels also texture the courtyard walls.
  // Leave them for the face pass, which consumes them before free art.
  for (const q of group) if (q.n[2]===1 || q.c[1]>6) remove.add(q);
  const silk = sample(fringe,1,1,31,6);
  // The awning ends in two posts either side of the scripted door.
  for (const s of [-1,1]) {
    const x = 31+s*6;
    post(x,43,0,.66,1.31,1.32,stone);
    post(x,43,.66,5.53,.61,.66,oak);
    post(x,43,5.44,5.82,.96,.96,brass);
    beam([x,4.09,43],[x-s*1.82,5.89,43],.34,.4,oak);
    beam([x+s*1.28,5.77,43],[31,9.15,43],.42,4.65,roof);
    beam([x+s*1.36,5.62,45.36],[31,9.09,45.36],.37,.31,oak);
    post(x,43,5.64,6.03,.41,4.82,oak);
    lamp(x-s*.92,4.12,43,oak,silk);
    post(x-s*.92,43,5,5.87,.08,.08,brass);
    const gate = 31+s*4;
    post(gate,49,3.86,5.42,.87,.89,oak);
    post(gate,49,5.38,5.57,1.03,1.06,stone);
    lamp(gate,5.64,49,oak,silk);
  }
  // Unlike the stone west fence, the east run is a hollow sprite box.
  // Close the open top between its faces and carry the lantern to ground.
  if (grid.tile(17,24,2)===476 && grid.tile(25,24,2)===458 &&
      Array.from({length:9},(_,i)=>17+i).every(i=>!grid.anyPassable(i,24))) {
    // Three isolated top panels poke up beyond the rail when seen from
    // the rear. Only replace the matching set on this fixed run.
    const tips=art.filter(q=>q.c[1]===5 && Math.abs(q.c[2]-49)<1 &&
      (q.n[2]===-1 && Math.abs(q.c[0]-35)<.02 ||
       q.n[2]===1 && Math.abs(q.c[0]-51)<.02 ||
       q.n[0]===1 && Math.abs(q.c[0]-52)<.03));
    if (tips.length===3) {
      for (const q of tips) remove.add(q);
      post(51,49,4,5.37,.64,.65,oak);
      post(51,49,5.32,5.52,.83,.84,stone);
    }
    post(43,49,3.87,4.08,17.92,1.98,oak);
    for (const x of [35,51]) {
      post(x,49,0,3.94,.83,.88,oak);
      post(x,49,0,.49,1.12,1.14,stone);
    }
  }
  post(31,43,9.05,9.33,.58,5,roof);
  post(31,43,5.78,6.14,14.4,.51,oak);
  for (let x=25;x<=37;x+=2)
    cutout([x,4.99,43.28],[1,0,0],[0,1,0],[0,0,1],2,1.2,sample(fringe));
  // Echo the blue shingles on both wings. Keep the central gable and
  // window visible between them.
  for (const x of [20,42]) {
    beam([x,6.06,27],[x,9.62,21],11.46,.44,roof);
    beam([x,9.62,21],[x,6.06,15],11.46,.44,roof);
    post(x,21,9.53,9.91,11.74,.65,roof);
    post(x,27,5.5,5.92,11.71,.69,oak);
  }
}

// North is closed on the upper edge of tile 7732. A one-block lip lets
// auto-step climb onto the partition and drop into the lower gallery.
// Copy the adjacent timber course, keeping the paintings on the far face.
function galleryEdge(grid,quads,prepare) {
  const cells=[13,14,15,16];
  if (!cells.every(i=>grid.tile(i,25,0)===7732 && grid.tile(i,26,0)===7740 &&
      grid.anyPassable(i,24) && !grid.passable(i,25,8))) return;
  const at=(x,y,z)=>quads.find(q=>q.solid && q.atlas===0 && !q.detail &&
    q.c[0]===x && q.c[1]===y && q.c[2]===z);
  const wood=at(26,7,49), caps=cells.map(i=>at(i*2+1,5,51));
  if (wood?.n[0]!==1 || !caps.every(q=>q?.n[1]===1)) return;
  for (const q of caps) {
    const x=q.c[0];
    q.p=q.p.map(([u,,v])=>[u,7,v]);
    prepare(q);
    for (const s of [-1,1]) {
      quads.push(prepare({...wood,n:[0,0,s],p:wood.p.map(([,h,z])=>[x+s*(49-z),h-1,51+s])}));
    }
  }
}

// Fluted stone at the foot of the carpet. Keep the broken left column
// short. A pair of braces connects the surviving arch to the landing.
function foyer(grid, {paint,post,beam,turned,lamp}, art, remove) {
  if (grid.tile(16,60,0)!==1541 || !grid.anyPassable(16,68) ||
      grid.tile(14,62,2)!==778 || grid.tile(18,62,2)!==821 ||
      grid.anyPassable(14,62) || grid.anyPassable(18,62)) return;
  const wood = paint(26,7,9,10,3,17,29), brass = paint(31,0,119,4,0,7,8);
  const ruby = paint(33,0,119,6,2,22,10), glass = paint(21,0,127,11,20,19,23);
  const group = art.filter(({c:[x,,z]})=>z===125 && (x===29 || x===37));
  const shaft = group.find(q=>q.n[2]===1 && q.c[0]===37 && q.c[1]===3);
  const broken = group.find(q=>q.n[2]===1 && q.c[0]===29 && q.c[1]===3);
  if (!wood || !brass || !ruby || !glass || !shaft || !broken || group.length!==12) return;
  const stone = sample(shaft,10,6,20,28), rubble = sample(broken,13,16,19,26);
  for (const q of group) remove.add(q);
  for (const x of [29,37]) {
    const top = x===29 ? 2.92 : 6.36;
    post(x,125,0,.29,1.76,1.76,stone);
    turned(x,125,.29,.88,[[.54,.88,stone],[.87,.57,brass],[top,.52,stone]],rubble);
    for (const s of [-1,1]) {
      post(x+s*.18,125.46,.89,top-.12,.13,.13,rubble);
      post(x+s*.46,125.18,.89,top-.12,.13,.13,rubble);
    }
    if (x===29) beam([x-.43,top+.19,125],[x+.48,top-.07,125],.33,.79,rubble);
    else turned(x,125,top,.52,[[6.7,.91,brass],[7,.94,stone]],stone);
  }
  for (const s of [-1,1]) {
    const x = 33+s*3.13;
    post(x,122,0,6.94,.53,4,wood);
    post(x,123.8,1,1.14,.66,.5,brass);
    beam([x,4.48,123.8],[33+s*.53,6.77,123.8],.42,.51,wood);
    beam([x,4.04,124.1],[33+s*.39,6.58,124.1],.11,.12,brass);
    post(x-s*.91,124.41,4.53,5.57,.065,.09,brass);
    lamp(x-s*.91,3.64,124.41,wood,glass);
    beam([33+s*2.88,1.68,123.6],[33+s*2.88,1.68,118.13],.13,.14,brass);
    for (const z of [118.22,119.96,121.7,123.44])
      post(33+s*2.9,z,0,1.69,.13,.16,wood);
  }
  post(33,123.92,6.68,7.23,9.82,.81,wood);
  post(33,124.36,6.71,7.13,9.49,.14,ruby);
  post(33,124.37,7.12,7.24,9.92,.17,brass);
  post(33,123.92,7.23,7.96,10.36,.97,wood);
  // The vault is well above these ties. Seat the lower bay on the
  // four-block walls and let the upper ties run into the tall partitions.
  for (const [z,left,right] of [[101,29.7,36.3],[88,25.72,40.28],[70,25.72,40.28],
      [51,26,34],[38,26,40]]) {
    post((left+right)/2,z,7.49,7.98,right-left+.12,.47,wood);
    if (z===51) continue; // solid parapet directly under the tie
    for (const s of [-1,1]) {
      const x=s===-1 ? left : right;
      if (z>=70) post(x,z,3.94,7.63,.43,.48,wood);
      beam([x,6,z],[x-s*1.62,7.75,z],.32,.37,wood);
    }
  }
}

// Three isolated floors in 77. Narrow pilasters follow the wall instead
// of projecting into the one-tile exits. Use the darker wood by the pit.
function corridors(grid, {paint,post,beam,lamp}) {
  if (!grid.anyPassable(7,5) || !grid.anyPassable(18,20) ||
      grid.tile(18,37,0)!==4049) return;
  const timber = paint(17,1,10,6,20,23,26), dark = paint(16,1,7,6,24,16,29);
  const glow = paint(29,1,70,12,4,18,8), trim = paint(17,11,34,2,3,6,26);
  if (!timber || !dark || !glow || !trim) return;
  for (const [z,start,stop] of [[11,16,40],[41,34,40],[75,34,40]]) {
    const wood = z===41 ? dark : timber;
    for (const side of [-1,1]) {
      post((start+stop)/2,z+side*.978,.15,.4,stop-start,.19,wood);
      post((start+stop)/2,z+side*.968,2.52,2.61,stop-start,.14,trim);
    }
    for (let x=start+.23;x<stop;x+=4) {
      post(x,z,3.54,3.94,.36,2.11,wood);
      for (const s of [-1,1]) {
        post(x,z+s*.94,0,3.62,.31,.23,wood);
        beam([x,2.79,z+s*.94],[x,3.64,z+s*.23],.3,.19,trim);
      }
    }
    if (z!==11) for (const side of [-1,1]) {
      const wall = z+side*1.06;
      post(33.83,wall,0,3.98,.33,.68,wood);
      post(33.78,wall,1.46,1.61,.64,.38,trim);
      lamp(33.72,1.69,wall,dark,glow);
    }
  }
  for (const s of [-1,1]) {
    const x = 14+s*1.95;
    post(x,10.6,2.92,3.94,.32,10.8,timber);
    for (const z of [6.22,14.31]) post(x,z,0,3.9,.27,.39,dark);
  }
}

function kitchen(grid, shop, art, remove) {
  if (grid.tile(15,20,2)!==584 || !grid.anyPassable(15,23) || !grid.anyPassable(21,19)) return;
  const {paint,post,beam,turned,lamp} = shop;
  const oak = paint(17,6,31), brass = paint(27,1,38,7,12,26,17);
  const tin = paint(33,6,35,7,18,21,28), ivory = paint(33,6,33,14,16,24,21);
  const iron = paint(25,6,35,11,18,21,23), wine = paint(21,6,33,8,7,11,17);
  if (!oak || !brass || !tin || !ivory || !iron || !wine) return;
  // Central aisle belongs to e14, e16 and e18. The cook exits north
  // through x=21. Keep both lanes and all changes of event pages clear.
  for (const x of [38,42]) cauldron(grid,shop,art,remove,x,45,.4375,iron,brass);
  for (const z of [38.32,46.94,53.42]) {
    post(31,z,5.57,5.96,30,.47,oak);
    post(31,z,5.51,5.62,29.94,.31,brass);
    for (const s of [-1,1])
      beam([31+s*14.87,3.68,z],[31+s*12.89,5.74,z],.36,.36,oak);
  }
  for (const x of [28,34]) {
    post(x,54,0,5.95,.29,.6,oak);
    post(x,54,.36,.48,.43,.69,brass);
    post(x,54,3.97,4.2,.46,.74,brass);
    beam([x,4.11,54],[31+(x-31)*.4,5.63,54],.31,.27,oak);
  }
  // Open pot rack to the left of the chandelier. Stack plates beside
  // the sinks, leaving the interactive flames in front of the worktop.
  for (const x of [19,26]) post(x,37.48,4.48,5.61,.1,.1,iron);
  post(22.5,37.48,4.36,4.51,8,.15,brass);
  for (const [x,y,r] of [[19.36,3.14,.47],[21.21,3.35,.39],[23.13,2.99,.53],[25.31,3.26,.43]]) {
    post(x,37.48,y+.28,4.43,.16,.13,iron);
    post(x,37.48,y-r*.74,y+r*.74,1.52*r,.24,brass);
    for (const s of [-1,1])
      beam([x+s*r*.47,y-r*.61,37.48],[x+s*r*.78,y+r*.42,37.48],r*.61,.24,brass);
    post(x,37.62,y-r*.48,y+r*.48,1.14*r,.09,tin);
  }
  for (const x of [23,36.4]) for (let i=0;i<4;i++) {
    const y = 2+.115*i;
    turned(x,37,y,.42,[[y+.09,.66,tin],[y+.114,.66,ivory]],ivory);
  }
  for (const x of [17,44.9]) lamp(x,2.52,38.08,iron,ivory);
  for (const [x,y] of [[21.18,2.63],[22,2.89],[34.6,2.56]]) {
    turned(x,36.64,2,.25,[[y-.21,.25,wine],[y-.09,.12,wine],[y+.14,.12,wine]],brass);
  }
}

// Keep the blue and green fillings from the original upper-left quadrants.
// The two rows form one pot even when VR has boxed it against a wall.
function cauldron(grid,{turned,post,face},art,remove,x,z,h,iron,brass,base=0) {
  const i=x/2-1,j=(z-1)/2;
  if (grid.anyPassable(i,j) || grid.anyPassable(i+1,j) ||
      ![843,845].includes(grid.tile(i,j,2)) || grid.tile(i+1,j,2)!==grid.tile(i,j,2)+1) return;
  const group = art.filter(q=>Math.abs(q.c[0]-x)<=1.01 && Math.abs(q.c[2]-z)<=1 &&
    (q.c[1]===h || q.c[1]===h+2));
  const lip = group.find(q=>q.c[1]===h+2 && q.n[2]===1 && Math.abs(q.c[0]-x+1)<.02);
  if (!lip || group.length!==8) return;
  const liquid = sample(lip,21,18,31,25);
  for (const q of group) remove.add(q);
  for (const s of [-1,1]) {
    post(x+s*.79,z,base,.38,.42,.86,brass);
    post(x+s*1.32,z,1.36,1.63,.37,.75,iron);
  }
  turned(x,z,.24,.89,[[.47,1.26,brass],[1.13,1.25,iron],[1.77,1.12,iron],
    [1.92,1.31,brass],[2.06,1.28,iron]],liquid);
  face([x,2.071,z+.7],[1,0,0],[0,0,-1],[0,1,0],1.43,1.4,liquid,true);
  for (const dx of [-.39,.14,.57])
    post(x+dx,z+1.17,1.4+dx*.44,2.075,.18,.11,liquid);
}

// Both basement states use tile 358 for the last two planks. The last
// plank was stood upright across the return from 82, leaving no support
// at (23,9). Lay it down between the existing jambs, short of e8.
function landing(grid,quads,prepare) {
  if (![9,10].every(j=>grid.tile(23,j,2)===358 && grid.anyPassable(23,j))) return;
  const at=(x,y,z)=>quads.find(q=>q.solid && q.atlas===0 &&
    q.c[0]===x && q.c[1]===y && q.c[2]===z && q.n[1]===1);
  if (at(47,0,19) || !at(47,0,21)) return;
  const plank=quads.find(q=>!q.solid && !q.detail && q.atlas===0 && q.n[2]===1 &&
    q.c[0]===47 && q.c[1]===1 && q.c[2]===20 &&
    q.p.every(([x,y,z])=>(x===46 || x===48) && (y===0 || y===2) && z===20));
  if (!plank) return;
  plank.p=plank.p.map(([x,y,z])=>[x,0,z-y]);
  plank.n=[0,1,0];
  plank.solid=true;
  plank.both=false;
  prepare(plank);
}

// On the six 1:1 slopes every block centre hits an exact half-height.
// Normalising the plane before sampling can put a tie just below .5,
// creating alternating flat and two-block treads. Bias only these
// ramps towards Math.round's upper tie, below vertex storage precision.
function descentSteps(grid,quads,prepare) {
  if (grid.tile(12,1,2)!==540 || !grid.anyPassable(12,13)) return;
  for (const q of quads) {
    if (!q.solid || !q.ramp || q.atlas!==0) continue;
    const [x,,z]=q.c;
    // Keep e3 at (12,0) level. Its original two rows both end at 47.
    // Raising the north row makes CellPath.nearFloor reject the south row.
    const shaft=x===25 && z>=3 && z<=27;
    if (!shaft && !([11,19,31,45,59].includes(x) && z>=33 && z<=51)) continue;
    if (!q.p.every(([,h,v])=>h+v===(shaft ? 48 : 52))) continue;
    q.p=q.p.map(([u,h,v])=>[u,h+1e-9,v]);
    prepare(q);
  }
}

function cellar(grid, {paint,post,beam,lamp}) {
  if (grid.tile(3,4,0)!==1550 || !grid.anyPassable(3,8) || grid.tile(23,9,2)!==358) return;
  const wood = paint(8,1,25), iron = paint(29,1,28,8,7,12,24);
  const gold = paint(7,0,29,1,1,7,9), glass = paint(57,6,29,7,2,20,16);
  if (!wood || !iron || !gold || !glass) return;
  // All three gates have independent event pages. Leave their sprites
  // in front of the jambs and do not duplicate any of the moving bars.
  for (const z of [8.52,16.52,26.52]) {
    post(6,z,3.55,3.98,4.14,.63,wood);
    for (const s of [-1,1]) {
      const x = 6+s*1.95;
      post(x,z,0,3.69,.33,.61,wood);
      for (const y of [.55,2.66,3.37]) post(x,z,y,y+.16,.39,.66,iron);
      beam([x,2.77,z],[6+s*.92,3.74,z],.21,.38,iron);
    }
  }
  for (const z of [4,12,21]) {
    post(6,z,3.78,4,4.08,.25,iron);
    lamp(6,2.88,z,iron,glass);
  }
  for (const x of [45.77,48.23]) {
    post(x,27.82,0,4,.34,.38,wood);
    post(x,27.76,1.49,1.71,.42,.58,gold);
    lamp(x,1.83,28.09,iron,glass);
  }
  post(47,27.82,3.35,3.81,3.08,.49,wood);
}

function ruin(grid,{paint,post,beam}) {
  if (grid.tile(8,18,0)!==1619 || !grid.anyPassable(8,15)) return;
  const wood = paint(9,1,22,4,0,26,17), vine = paint(19,0,27,1,3,14,30);
  const brick = paint(15,4,17);
  if (!wood || !vine || !brick) return;
  for (const [z,len,side] of [[35,2.77,-1],[32,3.8,1],[28,1.9,-1]]) {
    const x = 17+side*3, end = x-side*len;
    beam([x,3.93,z],[end,3.21,z],.41,.4,wood);
    post(x,z,2.5,4,.48,.56,wood);
    beam([x,2.57,z],[x-side*1.22,3.51,z],.29,.29,wood);
    post(x,z,4,4.52,1.09,.98,brick);
    for (const dx of [.31,.68,1.19]) {
      const px = x-side*dx;
      const bottom = dx===.68 ? 2.45 : 2.92;
      post(px,z+.19,bottom,3.91,.094,.1,vine);
      beam([px,bottom+.17,z+.19],[px+.28,bottom,z+.19],.17,.23,vine);
    }
  }
}

// Recessed trim for the narrow passages. All brackets stop at the edge
// of the passage and above head height, even at the one-cell side exits.
function lintels({post,beam},wood,metal,floorH,z,a,b) {
  for (const s of [-1,1]) {
    const wall = z+s*.963;
    post((a+b)/2,wall,2.33,2.51,b-a,.17,metal);
    post((a+b)/2,wall,.14,.42,b-a,.15,wood);
  }
  for (let x=a+.36;x<b;x+=3.8) {
    post(x,z,floorH-.43,floorH-.02,.37,2.08,wood);
    for (const s of [-1,1]) {
      post(x,z+s*.95,0,floorH-.32,.38,.26,wood);
      post(x,z+s*.94,2.44,2.68,.46,.32,metal);
      beam([x,2.6,z+s*.94],[x,floorH-.33,z+s*.23],.22,.19,metal);
    }
  }
}

function westWing(grid, shop, art, remove, id) {
  const {paint,post,beam} = shop;
  if (id===200) {
    if (grid.tile(1,12,0)!==1591 || !grid.anyPassable(12,12)) return;
    const grate = paint(13,0,23,4,2,9,23), rail = paint(13,1,20,7,23,16,30);
    if (!grate || !rail) return;
    lintels(shop,rail,grate,6,25,0,12);
    // The grating continues overhead but leaves the green floor readable.
    for (const x of [13,20,27,33]) post(x,25,5.17,5.92,.38,10.07,rail);
    for (const z of [21.5,24,26,28.5]) post(23,z,5.59,5.86,22,.29,grate);
    return;
  }
  if (grid.tile(15,22,2)!==731 || !grid.anyPassable(1,28)) return;
  const wood = paint(17,6,5,4,7,24,28), brass = paint(27,1,10,5,19,23,25);
  if (!wood || !brass) return;
  for (const z of [15,57]) lintels(shop,wood,brass,6,z,0,8);
  lintels(shop,wood,brass,6,33,36,46);
  // Open trusses over the coffins, with room for e82 at (15,22)
  // and a clear line of sight to the portrait at (5,3).
  for (const z of [12,25,39,55,61]) {
    post(22,z,5.44,5.94,28,.44,wood);
    for (const side of [-1,1])
      beam([22+13.9*side,3.26,z],[22+10.41*side,5.73,z],.41,.39,brass);
  }
}

function scullery(grid, shop, art, remove, id) {
  const {paint,post,beam} = shop;
  if (id===79) {
    if (grid.tile(16,7,2)!==849 || !grid.anyPassable(11,33)) return;
    const oak = paint(30,1,7,3,16,28,21), brass = paint(36,1,7,10,2,17,14);
    if (!oak || !brass) return;
    for (const z of [37,67]) lintels(shop,oak,brass,4,z,20,26);
    for (const z of [17,26,36,45,59,68]) {
      post(33,z,3.65,3.98,14,.37,oak);
      for (const x of [26,40])
        beam([x,2.72,z],[x+Math.sign(33-x)*1.76,3.75,z],.19,.25,brass);
    }
    return;
  }
  if (grid.tile(5,33,2)!==190 || !grid.anyPassable(5,33)) return;
  const oak = paint(16,1,13,9,2,17,28), brass = paint(19,1,8,3,20,19,26);
  const iron = paint(37,1,8,13,12,19,18);
  if (!oak || !brass || !iron) return;
  lintels(shop,oak,brass,4,57,34,50);
  lintels(shop,oak,brass,4,17,38,50);
  for (const z of [45,54,64]) {
    post(21,z,3.56,3.96,26,.42,oak);
    for (const x of [8.14,33.86])
      beam([x,2.72,z],[x+Math.sign(21-x)*2.59,3.77,z],.21,.26,brass);
  }
  // The cauldrons set 78's lowest surface. The feet extend below
  // floor level to the bottom of the panels centred at y=.4375.
  const centre = .4375;
  for (const x of [22,28]) for (const z of [13,17,21])
    cauldron(grid,shop,art,remove,x,z,centre,iron,brass,centre-1);
}

// A one-tile ladder falls 26 blocks before the fork. VR put the heart
// tiles on the upper surface, invisible to anyone on the ladder itself.
// Repeat their actual sequence down the shaft, on the two facing walls.
function descent(grid,{paint,post,beam,face}) {
  if (grid.tile(12,1,2)!==540 || !grid.anyPassable(12,13) || !grid.anyPassable(9,15)) return;
  const black = paint(21,60,1), white = paint(19,60,3);
  const sugar = paint(13,4,1,4,17,26,26), crust = paint(19,60,1,8,7,23,11);
  const dark = paint(25,20,29,3,7,27,11);
  if (!black || !white || !sugar || !crust || !dark) return;
  for (const [i,j] of [[10,0],[9,1],[10,4],[8,6],[9,11],[15,1],[14,4],[16,5],[15,8],[13,9],[16,12]]) {
    const tile = grid.tile(i,j,2);
    if (tile!==50 && tile!==58) continue;
    const s = i<12 ? 1 : -1;
    const z = j*2+1, h = 48-z;
    face([25-s*.966,h+.47,z],[0,0,-s],[0,1,0],[s,0,0],1.52,1.52,tile===58 ? black : white,tile===50);
  }
  for (const z of [4,10,16,22,27]) {
    const h = 48-z;
    for (const s of [-1,1]) {
      const x = 25+s*.946;
      post(x,z,h-.7,h+4.41,.2,.26,crust);
      for (let k=0;k<4;k++) post(x,z,h+k+.16,h+k+.49,.23,.3,sugar);
      beam([x,h+3.46,z],[25+s*.15,h+4.57,z],.26,.34,sugar);
    }
    post(25,z,h+4.49,h+4.83,2,.44,dark);
  }
  // The straight skirting alone left a triangular black gap on every
  // second step. Line both sides behind the hearts, down to the low
  // corner of each tread, and span the open strip above the braces.
  const lining=paint(24,37,11,2,2,30,30);
  for (let z=0;z<28;z+=4) {
    const h=48-z;
    const inset=z===0 ? .15 : 0; // Keep the inclined end faces inside the north boundary.
    beam([25,h+4.94-inset,z+inset],[25,h+.94,z+4],2.08,.32,crust);
    for (const s of [-1,1]) {
      if (lining) for (const t of [z+1,z+3])
        face([25+s*.994,47-t,t],[0,0,s],[0,1,0],[-s,0,0],2,2.1,lining);
      beam([25+s*.939,h+.15-inset,z+inset],[25+s*.939,h-3.85,z+4],.14,.36,crust);
    }
  }
}

function feast(grid, {paint,post,turned,cutout,beam}, art, remove) {
  if (grid.tile(15,38,2)!==248 || grid.tile(25,39,2)!==287 ||
      !grid.anyPassable(1,29) || !grid.anyPassable(15,34)) return;
  const chocolate = paint(1,4,17,3,3,13,13), cream = paint(101,4,1,4,8,26,28);
  const sugar = paint(99,0,35,3,3,27,27), jam = paint(85,4,61,6,9,10,14);
  if (!chocolate || !cream || !sugar || !jam) return;
  // Ice-cream sandwich arch at the east end of the arrival channel.
  for (const x of [6,14]) {
    for (const s of [-1,1]) {
      const z = 60+s*1.95;
      post(x,z,0,4,.63,.21,chocolate);
      for (let k=0;k<4;k++) post(x,z,.12+k,.61+k,.69,.27,cream);
      beam([x,2.77,z],[x,4.14,60+s*.84],.54,.51,sugar);
    }
    post(x,60,3.98,4.28,.72,4.38,chocolate);
    post(x,60,4.28,4.52,.62,4.29,cream);
    for (const z of [58.56,59.52,60.48,61.44])
      turned(x,z,4.52,.31,[[4.82,.38,jam],[5.01,.22,jam]],jam);
  }
  const settings = art.filter(({c:[x,,z]})=>x>=31 && x<=51 && (z===77 || z===79));
  const dish = (x,z) => settings.find(q=>q.n[2]===1 && q.c[0]===x && q.c[2]===z);
  // Plates, desserts and bread are views from above. The bottle, candle
  // and gingerbread sprites beside them are intentionally upright.
  const plates = [[43,77],[45,77],[47,77],[37,79],[41,79],[43,79],[45,79],[47,79],[49,79]];
  if (settings.length!==46 || plates.some(([x,z])=>!dish(x,z))) return;
  for (const [x,z] of plates) {
    for (const q of settings) if (q.c[0]===x && q.c[2]===z) remove.add(q);
    turned(x,z,1,.65,[[1.11,.94,sugar],[1.18,.92,cream]],cream);
    cutout([x,1.196,z+.82],[1,0,0],[0,0,-1],[0,1,0],1.64,1.64,sample(dish(x,z),2,3,30,30));
  }
  const cake = settings.filter(q=>q.c[0]===31 && q.c[2]===77);
  if (cake.length!==4) return;
  for (const q of cake) remove.add(q);
  for (const [y,r] of [[1,.97],[1.96,.79],[2.92,.56]]) {
    turned(31,77,y,r,[[y+.31,r,cream],[y+.44,r,jam],[y+.8,r,cream],
      [y+.91,r+.04,sugar],[y+.96,r,cream]],cream);
    for (const s of [-1,1]) for (const z of [76.65,77.35])
      post(31+s*r*.69,z,y+.73,y+1.09,.15,.19,jam);
  }
  turned(31,77,3.88,.28,[[4.21,.36,jam],[4.42,.19,jam]],jam);
}

function cake(grid, {paint,post,beam,turned,face}) {
  if (grid.tile(21,46,2)!==775 || !grid.anyPassable(22,46) || !grid.anyPassable(22,50)) return;
  const heart = paint(35,4,91), icing = paint(33,4,25,9,6,22,20);
  const red = paint(13,4,73,4,24,29,29), sponge = paint(6,1,5,4,8,19,25);
  if (!heart || !icing || !red || !sponge) return;
  // Echo the red and white canopy of the upper room around the cake.
  // Leave the central approach, e32's two steps and e31 itself empty.
  for (const s of [-1,1]) {
    const x = 45+s*3;
    for (const z of [95.3,96.9]) {
      post(x,z,0,4.46,.39,.45,icing);
      for (let n=0;n<5;n++) post(x,z,.4+n*.8,.67+n*.8,.45,.51,red);
      beam([x,2.62,z],[45+s*1.47,4.26,z],.36,.41,icing);
    }
    post(x,96.1,4.18,4.6,.78,3.03,sponge);
    turned(x,96.1,4.6,.54,[[5.17,.69,icing],[5.7,.34,red]],red);
    for (const z of [74,82,90])
      face([45+s*.959,1,z],[0,0,s],[0,1,0],[-s,0,0],1.54,1.54,heart);
  }
  post(45,95.3,4.29,4.71,6.42,.53,red);
  for (let x=42;x<=48;x++) {
    turned(x,95.3,3.89,.23,[[4.16,.5,icing],[4.4,.51,icing]],icing);
    turned(x,95.3,4.68,.37,[[4.93,.44,icing],[5.19,.13,red]],red);
  }
  face([45,4.06,94.74],[-1,0,0],[0,1,0],[0,0,-1],1.28,1.28,heart,true);
}

function passage(grid, {paint,post,beam,turned,lamp}, art, remove) {
  if (grid.tile(6,28,0)!==3704 || !grid.anyPassable(54,28)) return;
  const cream = paint(33,4,11), sugar = paint(39,4,41,20,12,24,19);
  const berry = paint(9,4,21,9,20,13,26);
  if (!cream || !sugar || !berry) return;
  // The original hanging lights follow the bends of the passage.
  for (const [i,j] of [[8,14],[14,20],[19,13],[27,23],[36,11],[42,23],[51,15],[54,26]]) {
    const x = i*2+1, z = j*2+1;
    const group = art.filter(q=>q.c[0]===x && q.c[2]===z && (q.c[1]===3 || q.c[1]===5));
    const bulb = group.find(q=>q.n[2]===1 && q.c[1]===3);
    if (!bulb || grid.tile(i,j,2)!==221 || group.length!==(i===14 ? 2 : 4)) continue;
    for (const q of group) remove.add(q);
    post(x,z,3.32,5.79,.075,.075,berry);
    lamp(x,2.56,z,berry,sample(bulb,11,11,19,19));
    turned(x,z,3.27,.77,[[3.48,.46,sugar],[3.58,.22,cream]],cream);
  }
  for (const z of [49,54]) {
    post(12,z,3.73,4.19,4.18,.53,cream);
    for (const s of [-1,1]) {
      const x=12+s*1.94;
      post(x,z,0,4.19,.18,.52,berry);
      beam([x,2.62,z],[12+s*.83,3.91,z],.25,.4,sugar);
    }
  }
}

function pumpkin(grid, {paint,post,beam,turned,lamp}, art, remove, id) {
  const outside = id===115;
  if (outside ? (grid.tile(11,11,2)!==316 || !grid.anyPassable(11,19)) :
      (grid.tile(12,22,2)!==89 || !grid.anyPassable(17,28))) return;
  const rind = outside ? paint(18,11,13,17,9,25,19) : paint(37,0,31,9,14,18,18);
  const wood = outside ? paint(23,0,23,1,21,28,27) : paint(27,4,13,1,26,24,30);
  const leaf = outside ? paint(21,1,22,3,21,14,26) : paint(45,4,9,11,12,16,19);
  const glow = outside ? paint(25,10,15,2,4,22,24) : paint(55,0,17,4,1,22,13);
  if (!rind || !wood || !leaf || !glow) return;
  if (outside) {
    // Orange ribs extend over the two wings of the painted cottage.
    for (const s of [-1,1]) {
      beam([23+7*s,4,16],[23+4*s,11.23,16],1.83,8,rind);
      beam([23+4*s,11.23,16],[23,12.3,16],1.91,8,rind);
      post(23+s*1.42,22.09,0,2.67,.31,.38,wood);
      beam([23+s*1.42,2.54,22.09],[23+s*.56,3.49,22.09],.35,.41,wood);
      lamp(23+s*2.35,1.72,22.12,leaf,glow);
    }
    // RoomCeiling renders timber at 4 and its seams at 3.94. Fix the
    // brackets to the inner faces of the gate walls below those seams.
    for (const x of [20,26]) {
      post(x,35.92,3.02,3.92,.34,.24,wood);
      beam([x,3.81,36.04],[x,3.81,34.83],.2,.24,wood);
      beam([x,3.13,35.9],[x,3.81,35.11],.15,.18,wood);
      beam([x,3.84,35],[23,3.76,35],.14,.14,leaf);
      beam([x,3.84,35],[x,3.76,27],.14,.14,leaf);
      beam([x,3.76,27],[x,3.84,21.94],.14,.14,leaf);
    }
    post(23,22.09,3.31,3.62,1.26,.41,wood);
    beam([23,12.1,16],[24.13,13.43,16],.9,1.24,leaf);
  }
  // Pumpkin pendant lights at the front of the inn, well above the
  // approach to e13, the knight seated at (12,22) in the warm room.
  for (const [x,z] of outside ? [[20,27],[26,27],[23,35]] : [[21,48],[27,48],[35,52],[43,49]]) {
    post(x,z,3.52,outside ? 3.8 : 3.99,.16,.17,leaf);
    turned(x,z,2.73,.42,[[3,.64,rind],[3.44,.61,rind],[3.65,.32,glow]],leaf);
    for (const s of [-1,1])
      turned(x+s*.36,z,2.81,.17,[[3.07,.38,glow],[3.39,.38,glow],[3.59,.18,rind]],leaf);
  }
}
