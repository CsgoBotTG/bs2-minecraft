import { atmosphereB } from './atmosphere-b.mjs';
import { workshop } from '../../workshop.mjs';

// The door is freestanding. From CE286's only arrival its left leaf hides
// almost all of e8, one tile farther east. Continue the green inlay from
// the chest dais around that leaf, leaving the lever unobstructed.
function treasury(grid, quads, picture, prepare) {
  if (grid.tile(14,22,0)!==3200 || grid.tile(14,17,0)!==3316) return;
  const { paint, post, beam }=workshop(quads,picture,prepare);
  const green=paint(29,0,35,3,3,29,29), bronze=paint(29,0,47,5,17,25,22);
  const gold=paint(29,0,45,1,12,6,21);
  if (!green || !bronze || !gold) return;

  // One hanging bracket. The east side stays open to the lever, including
  // its full swing and the approach from (15,20).
  post(27.32,44.39,0,4.36,.38,.52,green);
  for (const y of [0,3.94]) {
    post(27.32,44.39,y,y+.31,.51,.6,bronze);
    post(27.32,44.39,y+.31,y+.38,.54,.64,gold);
  }
  post(28.17,44.39,4.32,4.63,2.46,.7,green);
  post(28.17,44.39,4.63,4.74,2.58,.8,gold);
  for (const side of [-1,1]) {
    beam([28.17+side*1.21,4.76,44.39],[28.17,5.45,44.39],.16,.56,bronze);
    post(28.17+side*.76,44.39,4.73,4.98,.13,.24,gold);
  }
  post(28.17,44.39,4.74,5.56,.16,.28,gold);
  post(31.5,42.67,.005,.023,1.74,1.56,green);
  for (const x of [30.72,32.28]) post(x,42.67,.023,.034,.046,1.54,gold);
}

// Each blank action event jumps over exactly one water cell. Tiny pairs of
// wings trace the arc in both directions without laying a false bridge.
function marsh(grid, quads, picture, prepare) {
  const {paint}=workshop(quads,picture,prepare);
  const glow=paint(27,0,19,18,10,22,14);
  const rush=paint(21,0,9,4,4,28,28);
  if (!glow) return;
  const sites=[[25,11],[25,13],[16,21],[16,23],[16,25],[17,26],[19,26],
    [16,11],[14,11],[12,11],[10,11],[13,12],[13,10],[13,8]];
  for (const [x,z] of sites) {
    const east=z===26 || z===11 && x!==25;
    if (grid.tile(x,z,0)!==(east ? 2080 : 2081)) continue;
    // Mark the two lips, not the middle of the water. Fan the reeds out
    // towards the corners, leaving the central view of the landing clear.
    if (rush) for (const bank of [-1,1]) for (const side of [-1,1]) {
      const at=(u,v)=>[2*x+1+(east ? u : v),0,2*z+1+(east ? v : u)];
      for (const [lean,height,gain] of [[-.27,.27,.68],[.14,.46,.91],[.41,.2,.52]]) {
        const base=at(bank*(.89+lean*.12),side*(.77+lean*.19));
        const up=east ? [0,1,lean*side] : [lean*side,1,0];
        const right=east ? [0,0,1] : [1,0,0];
        const n=east ? [1,0,0] : [0,0,1];
        quads.push(prepare({...picture(base,right,up,n,.084,height,rush,0),
          detail:true,decal:true,both:true,lampGain:gain}));
      }
    }
    for (const d of [-.74,0,.74]) {
      const base=[2*x+1+(east ? d : 0),d ? .23 : .52,2*z+1+(east ? 0 : d)];
      for (const side of [-1,1]) {
        const wing=east ? [0,.6,side*.8] : [side*.8,.6,0];
        const n=east ? [1,0,0] : [0,0,1];
        const right=east ? [0,.8,-side*.6] : [-side*.6,.8,0];
        quads.push(prepare({...picture(base,right,wing,n,.055,d ? .1 : .15,glow,0),
          lit:true,detail:true,decal:true,both:true,lampGain:1.32}));
      }
    }
  }
}

// The eastern wall masks the end of the door, while the western post is
// occupied by a statue. Grow the lintel up the wall above the two leaves.
function thicket(grid, quads, picture, prepare) {
  if (grid.tile(25,20,0)!==3002 || grid.tile(26,20,0)!==6473) return;
  const { paint, beam, post }=workshop(quads,picture,prepare);
  const stem=paint(51,0,41,4,23,10,30), bud=paint(49,0,43,26,11,30,16);
  if (!stem || !bud) return;
  for (const side of [-1,1]) {
    const edge=51+side*.94;
    beam([edge,4.35,40.25],[51,5.08,40.25],.19,.33,stem);
    beam([edge,4.35,40.25],[edge,5.24,40.25],.09,.16,stem);
    beam([edge,4.76,40.25],[51+side*.58,5.15,40.25],.13,.17,bud);
  }
  post(51,40.25,4.99,5.42,.19,.19,bud);
  post(51,40.25,4.29,4.38,2,.42,stem);
}

// On the west stair to e15 all six block centres fall exactly on half heights.
// The normalized plane equation at z=42.5 gives 3.4999999999999996, leaving
// a two-block rise. Bias this flight towards the upper tread before rounding.
function westStair(grid, quads, picture, prepare) {
  if (![20,21,22].every(z=>grid.tile(9,z,2)===236)) return quads;
  // The continuous sloping skin exposes triangular gaps in the stepped
  // cheek walls on descent. Line both sides just inside the original jambs
  // and face the bare block at the foot without touching collision sampling.
  const {paint,face,beam}=workshop(quads,picture,prepare);
  const brick=paint(7,1,10,1,1,31,31), coping=paint(23,0,13,4,4,28,28);
  if (brick && coping) {
    for (const s of [-1,1]) {
      const x=19+s*.979;
      for (const z of [41,43,45]) for (let y=0;y<6;y+=2) {
        if (y+2<45-z) continue;
        face([x,y,z],[0,0,s],[0,1,0],[-s,0,0],2,2,brick);
      }
      beam([x,6.21,40],[x,.21,46],.12,.24,coping);
    }
    face([19,0,46.018],[1,0,0],[0,1,0],[0,0,1],2,1,brick);
  }
  return quads.map(q=>{
    if (!q.ramp || q.c[0]!==19 || ![41,43,45].includes(q.c[2]) ||
        !q.p.every(([x,y,z])=>(x===18 || x===20) && y+z===46)) return q;
    return prepare({...q,p:q.p.map(([x,y,z])=>[x,y+1e-7,z])});
  });
}

export function roomsB(mapId, grid, quads, picture, prepare) {
  atmosphereB(mapId,grid,quads,picture,prepare);
  if (mapId===254) marsh(grid,quads,picture,prepare);
  if (mapId===257) thicket(grid,quads,picture,prepare);
  if (mapId===278) treasury(grid,quads,picture,prepare);
  if (mapId===282) return westStair(grid,quads,picture,prepare);
  return quads;
}
