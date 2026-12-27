import { workshop, sample } from '../workshop.mjs';
import { wood } from '../regions/tide/wood.mjs';

// The beach stacks straddle the cliff edge. Their crossed planes leave an
// airborne crown over the player, while some roots land beyond the map.
// Keep the rock and the walkable sand. Reuse opaque areas of the same tree.
function strand(grid,quads,prepare) {
  if (grid.tile(3,19,2)!==768 || grid.tile(22,21,2)!==793 || grid.tile(23,21,2)!==794) return quads;
  const trees=quads.filter(q=>!q.solid && !q.detail && q.atlas===0 && q.c[2]>39 &&
    (q.c[0]>=7 && q.c[0]<=13 || q.c[0]>=21 && q.c[0]<=27 || q.c[0]>=43 && q.c[0]<=49));
  const tile=(x,y)=>trees.find(q=>q.c[0]===x && q.c[1]===y && q.n[2]===1);
  if (trees.length!==56 || !tile(11,3) || !tile(11,5) || !tile(9,5)) return quads;
  const leaves=sample(tile(11,3),4,6,21,23), light=sample(tile(11,5),7,9,30,32);
  const bark=sample(tile(9,5),4,1,19,16);
  const out=quads.filter(q=>!trees.includes(q));
  const {limb,crown}=wood(out,prepare);
  for (const [x,z,y,s] of [[10,39,4,1],[46,43,0,-1]]) {
    const p=(a,h,d,r)=>[x+s*a,y+h,z+s*d,r];
    limb([p(0,.23,0,1.04),p(-.44,2.34,.05,.73),p(.37,4.75,.5,.53),p(.18,6.64,.25,.22)],bark,6,.72);
    for (const side of [-1,1]) {
      limb([p(-.3,2.71,.13,.49),p(side*2.14,4.23,.28,.35),p(side*2.74,5,.52,.17)],bark,6,.68);
      crown(x+side*2.8,y+5.62+.46*side,z+s*.67,2.54,1.46,2.54,leaves,side*.65);
    }
    crown(x+.46,y+7,z,3.14,1.68,2.58,light,-.77);
  }
  // Low scrub grows from the exposed rocks. Both arrival cells remain open.
  for (const [x,z,r] of [[8,39,1.8],[12,39,1.52],[44,37,2.3],[48,38,1.84],[61,35,2.8]])
    crown(x,4.48,z,r,1.22,r*.75,leaves,.37);
  return out;
}

// A vaulted timber dining room. The pendant over the serving aisle is a
// ship's wheel seen from below. Leave the doorway at x=27 entirely open.
function supper({paint,beam,post,lamp},{limb}) {
  const oak=paint(7,0,15), brass=paint(39,0,15), trim=paint(7,0,25);
  if (!oak || !brass || !trim) return;
  for (const z of [20.44,23.6,27.12,30.54]) {
    beam([6,7.61,z],[44,7.61,z],.35,.53,oak);
    for (const s of [-1,1]) {
      const edge=25+s*18.78;
      post(edge,z,3.47,7.68,.44,.56,trim);
      beam([edge,3.76,z],[25+s*14,7.54,z],.43,.42,oak);
      beam([25+s*13.85,7.36,z],[25+s*9.72,7.36,z],.24,.67,brass);
    }
  }
  for (const x of [16,26,36]) {
    beam([x,7.89,19.96],[x,7.89,32],.2,.51,trim);
    post(x,23.6,5.67,7.78,.21,.21,oak);
    const rim=i=>[x+Math.cos(i*Math.PI/6)*2.24,5.78,23.6+Math.sin(i*Math.PI/6)*2.24];
    for (let i=0;i<12;i++) {
      const a=rim(i);
      limb([[...a,.16],[...rim(i+1),.16]],trim);
      if (i%3) continue;
      limb([[x,5.78,23.6,.10],[...a,.10]],oak);
      lamp(a[0],5.86,a[2],trim,brass);
    }
  }
}

export const harbourMaps = [27,113];

export function harbour(id,grid,quads,picture,prepare) {
  if (id===113 && grid.w===32 && grid.h===22 && grid.map.tileset_id===57)
    return strand(grid,quads,prepare);
  if (id===27 && grid.w===26 && grid.h===20 && grid.map.tileset_id===63)
    supper(workshop(quads,picture,prepare),wood(quads,prepare));
  return quads;
}
