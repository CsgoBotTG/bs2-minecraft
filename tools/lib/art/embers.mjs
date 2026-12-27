import { wood } from '../regions/tide/wood.mjs';
import { workshop } from '../workshop.mjs';

// Heat-broken trees on the inaccessible lava beds. A few stand close
// enough to frame the causeway. The view down its centre stays open.
const groves = new Map([
  [47, [23,50,65,22,1, [[17,42,8,-1],[12,39,5,1],[20,35,10,-1],[7,42,5,1],[8,46,7,-1]]]],
  [126,[110,26,66,44,1, [[3,7,5,-1],[9,6,8,1],[12,4,6,1],[6,16,9,-1],[15,22,6,1],[20,24,8,-1]]]],
  [127,[42,29,66,8,1, [[5,18,7,-1],[5,21,4,1],[19,22,5,-1],[33,23,7,1]]]],
  [128,[28,20,66,1,8, []]],
  [133,[30,25,66,14,1, []]],
  [182,[30,25,66,38,1, [[16,14,8,-1],[23,18,6,1],[27,16,9,-1]]]],
  [311,[30,25,66,14,1, []]],
]);

export const emberMaps = [...groves.keys()];

function snag(limb,x,z,h,sign,bark) {
  const at=(dx,r,dz,size)=>[x+dx*sign,h*r,z+dz,size];
  limb([at(0,-.04,0,1.19),at(-.3,.21,.1,.68),at(.56,.58,-.13,.46),
    at(.22,.86,.32,.26),at(1.03,1,.24,.09)],bark,6,.47);
  limb([at(.48,.57,-.12,.32),at(1.96,.64,.26,.22),at(2.64,.87,.52,.05)],bark,4,.5);
  limb([at(.31,.78,.22,.24),at(-1.18,.81,-.42,.15),at(-1.87,.98,-.5,.04)],bark,4,.39);
  limb([at(-.26,.21,.1,.51),at(.28,.05,.87,.33),at(1.49,-.01,1.26,.17)],bark,4,.52);
  if (h>=7) {
    limb([at(.06,.39,0,.33),at(-.72,.45,-1.28,.18),at(-.39,.67,-1.74,.05)],bark,4,.4);
    limb([at(1.92,.64,.26,.15),at(2.95,.68,-.29,.03)],bark,4,.47);
  }
}

// The entrance to each den is a straight cut through two massive trunks.
// Unfold roots out of the painted wall, above the narrow playable slot.
function canopy(limb,crown,x,z,radius,lean,bark,leaves) {
  for (const side of [-1,1]) {
    const edge=x+side*radius;
    const top=5.45+side*.48;
    limb([[edge+.24*side,2.8,z,.46],[edge-.2*side,4.25,z-.4,.59],
      [x+side*radius*.43,top,z+.21,.36],[x-side*.49,top+.5,z+lean,.17]],bark,6,.74);
    limb([[edge-.12*side,4.01,z-.31,.26],[edge-.44*side,4.76,z-1.8,.22],
      [x+side*.47,5.85,z-2.32,.08]],bark,4,.61);
    crown(edge,top+1.2,z-.1,radius*.95,1.23,2.24,leaves,-.47*side);
    const u=x+side*radius*.56;
    limb([[u,top+.21,z,.12],[u+.18,top-.46,z+.1,.08],[u,top-.92,z+.14,.028]],bark,4,.52);
  }
}

export function embers(id,grid,quads,picture,prepare) {
  const scene=groves.get(id);
  if (!scene) return quads;
  const [w,h,set,u,v,trees]=scene;
  if (grid.w!==w || grid.h!==h || grid.map.tileset_id!==set) return quads;
  const {paint}=workshop(quads,picture,prepare);
  const bark=paint(u,3,v,4,2,24,30);
  if (!bark) return quads;
  const {limb,crown}=wood(quads,prepare);
  for (const [x,z,height,sign] of trees) {
    if (grid.tile(x,z,0)!==2624 || grid.tile(x,z,2)!==0 || grid.anyPassable(x,z)) continue;
    snag(limb,2*x+1,2*z+1,height,sign,bark);
  }
  const leaves=paint(u,1,v,3,3,28,25);
  if (!leaves) return quads;
  if (id===133) canopy(limb,crown,29,40,1.12,.8,bark,leaves);
  if (id===311) canopy(limb,crown,29,40,3.15,-.7,bark,leaves);
  if (id===128) {
    // Rooted only on the forest side, clear of the lift wall opposite.
    for (const x of [6,11]) {
      limb([[x,2.6,7.48,.75],[x-.4,4.95,8.1,.62],[x,6.31,10.4,.46],
        [x+.82,7.08,12.69,.15]],bark,6,.82);
      crown(x,6.86,9.46,2.84,1.53,2.7,leaves,.6);
    }
  }
  return quads;
}
