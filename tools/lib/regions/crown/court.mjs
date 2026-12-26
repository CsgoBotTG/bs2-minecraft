import { sample } from '../../workshop.mjs';

// The courtroom, its west entrance and the east wing opposite it. Keep
// the court aisles and both levels of the passage to the croquet field.
export function court(mapId, grid, quads, shop) {
  const { w, h, map } = grid;
  if (mapId === 144 && w === 30 && h === 30 && map.tileset_id === 74)
    courtroom(grid, shop);
  if (mapId === 145 && w === 65 && h === 26 && map.tileset_id === 71)
    return armoury(grid, quads, shop);
  if (mapId === 148 && w === 70 && h === 50 && map.tileset_id === 72)
    return eastWing(grid, quads, shop);
  return quads;
}

function courtroom(grid, {paint,post,beam,turned,lamp}) {
  if (grid.tile(14,14,2) !== 502 || grid.tile(13,16,2) !== 500 ||
      grid.tile(16,16,2) !== 500 || !grid.anyPassable(14,16) || !grid.anyPassable(15,16)) return;
  const silver = paint(29,2,29,2,1,29,6), black = paint(29,2,29,10,9,13,23);
  const gold = paint(17,6,31,3,3,5,8), dark = paint(17,6,31,12,23,21,28);
  const satin = paint(17,6,31,9,8,24,17), stone = paint(17,6,29,3,7,30,26);
  const shade = paint(17,6,29,5,2,27,5);
  if (!silver || !black || !gold || !dark || !satin || !stone || !shade) return;

  // The white square under e23 and the steps in front of it are playable.
  // Frame only the two masonry cheeks and the back of the witness box.
  for (const x of [27,33]) {
    post(x,33,0,.43,2.24,2.24,stone);
    post(x,33,.43,.58,2.12,2.12,silver);
    post(x,33,5.62,5.77,2.1,2.1,black);
    post(x,33,5.77,6.12,2.35,2.35,silver);
    for (const s of [-1,1]) {
      const px=x+s*.68;
      post(px,34.03,.58,5.62,.26,.24,stone);
      post(px,34.16,.71,5.5,.1,.05,silver);
    }
    post(x,29,2,2.43,1.05,1.05,black);
    turned(x,29,2.43,.48,[[2.6,.47,silver],[2.93,.19,gold]],gold);
  }
  beam([27,2.07,29],[33,2.07,29],.16,.57,silver);

  // The original chairs are painted on the tops of the gallery walls.
  // The last two tiers on the right are already flush with the ceiling.
  for (const s of [1,-1]) {
    const wall = s === 1 ? 18 : 46;
    const cols = s === 1 ? [6,7,8] : [23];
    const rows = Array.from({length:8},(_,j) => j+15);
    if (!cols.every(x => rows.every(z => grid.tile(x,z,2) === (s===1 ? 1005 : 1006) &&
        !grid.anyPassable(x,z)))) continue;
    for (const col of cols) for (const row of rows) {
      const x=2*col+1, z=2*row+1;
      post(x,z,6,6.52,1.09,1.14,dark);
      post(x,z,6.52,6.72,1.37,1.47,satin);
      post(x-s*.56,z,6.72,7.63,.24,1.47,dark);
      post(x-s*.56,z,7.63,7.72,.31,1.53,gold);
      for (const dz of [-.65,.65]) post(x,z+dz,6.72,7.07,1.24,.15,satin);
    }
    for (const h of [.31,5.66,6.9]) post(wall,38,h,h+.2,.55,16.56,silver);
    for (let z=30;z<=46;z+=4) {
      post(wall,z,0,6.95,.58,.73,stone);
      post(wall,z,.03,.62,.86,1.01,black);
      post(wall,z,5.35,5.66,.86,1.01,black);
      post(wall,z,7.1,7.22,.62,.79,gold);
      if (z===34 || z===42) {
        post(wall+s*.36,z,3.38,3.53,.76,.53,black);
        lamp(wall+s*.57,3.61,z,black,shade);
      }
    }
    for (let z=31;z<46;z++) if ((z-30)%4) post(wall,z,6,6.9,.13,.13,black);
  }
}

// Replace a three-tile billboard only when both crossed planes at every
// height match. Never take a passing event, wall, or neighbouring cutout.
function stand(grid, art, remove, col, row, y, tile) {
  if (grid.anyPassable(col,row)) return;
  const stack = art.filter(q => q.c[0] === 2*col+1 && q.c[2] === 2*row+1);
  if (stack.length !== 6) return;
  const front = [];
  for (let j=0;j<3;j++) {
    if (grid.tile(col,row-j,2) !== tile-8*j) return;
    const pair = stack.filter(q => q.c[1] === y+1+2*j);
    const face = pair.find(q => q.n[2] === 1), side = pair.find(q => q.n[0] === 1);
    if (!face || !side || face.uv[0].some((v,i) => v !== side.uv[0][i])) return;
    front.push(face);
  }
  for (const q of stack) remove.add(q);
  return front;
}

function fixed(q) {
  return !q.solid && !q.detail && q.atlas === 0 && !q.n[1];
}

function armoury(grid, quads, {post,face,cutout,turned}) {
  const art=quads.filter(fixed), remove=new Set();
  for (const col of [43,49,51,53,55,57,59,61]) {
    const suit = stand(grid,art,remove,col,7,0,877);
    if (!suit) continue;
    const [base,body,head] = suit, x=2*col+1;
    const iron = sample(base,7,7,12,12), rim = sample(base,5,15,20,18);
    const steel = sample(body,11,4,21,11), black = sample(body,14,21,19,24);
    // The full-size standee starts above the floor and loses the helmet
    // through the four-block ceiling. Keep the painted visor at eye level.
    post(x,15,0,.18,1.81,1.7,rim);
    post(x,15,.18,.69,1.59,1.44,iron);
    post(x,15,.69,.8,1.73,1.61,rim);
    face([x,.18,15.73],[1,0,0],[0,1,0],[0,0,1],1.53,.5,sample(base,5,1,27,13));
    for (const s of [-1,1]) {
      post(x+s*.19,15,.8,1.69,.29,.47,black);
      post(x+s*.19,15.13,.8,1.06,.32,.61,iron);
      post(x+s*.535,15,1.55,2.52,.25,.49,iron);
      turned(x+s*.56,15,2.31,.24,[[2.6,.31,iron],[2.8,.2,steel]],steel);
    }
    post(x,15,1.4,2.77,.77,.68,iron);
    post(x,15,1.84,1.99,.91,.74,black);
    turned(x,15,2.67,.29,[[2.9,.26,black],[3.16,.41,iron],
      [3.39,.38,steel],[3.55,.18,rim]],steel);
    cutout([x,.94,15.452],[1,0,0],[0,1,0],[0,0,1],1.79,1.85,sample(body));
    cutout([x,2.79,15.452],[1,0,0],[0,1,0],[0,0,1],1.79,.93,sample(head,0,16,32,32));
  }
  return remove.size ? quads.filter(q => !remove.has(q)) : quads;
}

function eastWing(grid, quads, shop) {
  const {post,turned} = shop;
  const art=quads.filter(fixed), remove=new Set();
  for (const col of [28,32,36]) {
    const column = stand(grid,art,remove,col,19,-4,176);
    if (!column) continue;
    const [foot,shaft,head]=column, x=2*col+1;
    const stone=sample(shaft,4,0,21,32), rim=sample(head,9,4,23,10);
    const base=sample(foot,9,21,22,28), shade=sample(foot,10,14,24,18);
    post(x,39,-4,-3.69,1.88,1.88,base);
    turned(x,39,-3.69,.89,[
      [-3.45,.84,rim],[-3.29,.68,shade],[-3.08,.75,base],
      [.86,.63,stone],[1,.71,shade],[1.13,.7,rim],
      [1.32,.89,base],[1.46,.92,shade],
    ],rim);
    post(x,39,1.46,1.82,1.94,1.94,rim);
    post(x,39,1.82,1.98,1.78,1.78,base);
  }
  arcade(grid,shop);
  niches(grid,shop);
  return remove.size ? quads.filter(q => !remove.has(q)) : quads;
}

// In the upper passage VR repeats the top half of an arch at the floor.
// Recess the scarlet panel behind a single arch and keep the red crosses
// on the piers separating the openings. The passage starts at z=14.
function arcade(grid,{paint,post,beam,face}) {
  if (grid.tile(24,7,2) !== 139 || !grid.anyPassable(1,8)) return;
  const stone=paint(5,5,14,4,1,16,6), edge=paint(5,5,14,2,11,23,14);
  const red=paint(5,5,14,1,24,10,31), black=paint(5,5,14,3,14,20,16);
  if (!stone || !edge || !red || !black) return;
  for (let col=0;col<24;col++) {
    if (grid.tile(col,7,2)!==137+col%2 || grid.tile(col,9,2)!==153+col%2) return;
  }
  post(24,14.12,4,4.27,48,.36,edge);
  post(24,14.12,7.88,8.16,48,.38,edge);
  for (let col=0;col<24;col+=2) {
    const x=2*col+2;
    face([x,4,14.025],[1,0,0],[0,1,0],[0,0,1],4,4,stone);
    post(x,14.17,4.27,7.11,.47,.29,stone);
    post(x,14.18,4.28,4.58,.72,.44,black);
    post(x,14.19,6.45,6.6,.72,.41,edge);
    post(x,14.15,6.6,7.88,.8,.27,black);
    post(x,14.34,6.85,7.67,.12,.08,red);
    post(x,14.34,7.28,7.4,.59,.09,red);
    for (const s of [-1,1]) {
      const point = (r,y) => [x+s*r,y,14.19];
      beam(point(.2,6.52),point(.74,7.33),.23,.27,edge);
      beam(point(.74,7.33),point(1.48,7.72),.23,.27,edge);
      beam(point(1.48,7.72),point(1.99,7.75),.23,.27,edge);
      face([x+s*1.1,4.27,14.055],[1,0,0],[0,1,0],[0,0,1],1.8,2.32,red);
      // The cut edge of the inset follows the voussoirs.
      for (const [a,b,y] of [[.45,.7,6.86],[.7,1.02,7.26],[1.02,1.41,7.48],[1.41,2,7.69]]) {
        face([x+s*(a+b)/2,6.59,14.055],[1,0,0],[0,1,0],[0,0,1],b-a,y-6.59,red);
      }
    }
  }
}

// The lower corridor has a continuous frieze of stone figures. Leave both
// the hidden door at x=13 and its picture (e12 and e2) completely untouched.
function niches(grid,{paint,post,beam}) {
  const grey=paint(5,-1,52,10,18,14,24), dark=paint(5,-1,52,15,7,18,9);
  if (!grey || !dark) return;
  for (const [first,end] of [[0,13],[14,23]]) {
    const cells = Array.from({length:end-first},(_,i) => first+i);
    if (!cells.every(x => grid.tile(x,24,2)===119 && grid.tile(x,25,2)===127)) continue;
    post(first+end,52.13,-4,-3.76,2*cells.length,.48,grey);
    post(first+end,52.12,.21,.4,2*cells.length,.41,dark);
    for (let col=first;col<=end;col++) {
      const edge = 2*col + (col===first ? .15 : col===end ? -.15 : 0);
      post(edge,52.14,-3.76,-1.02,.19,.28,dark);
      post(edge,52.16,-1.19,-1.03,.27,.33,grey);
      for (const s of [-1,1]) {
        const x=col*2+s;
        if (x<2*first || x>=2*end) continue;
        beam([edge,-1.03,52.15],[x-s*.65,-.48,52.15],.12,.23,grey);
        beam([x-s*.65,-.48,52.15],[x,.01,52.15],.12,.23,grey);
      }
    }
  }
}
