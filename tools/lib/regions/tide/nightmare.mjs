import { nursery, flowers } from './nursery.mjs';
import { dreamscape, sentinels } from './dreamscape.mjs';
import { wood } from './wood.mjs';
import { workshop, sample } from '../../workshop.mjs';

// Static tile sources, in local block coordinates. The walls have no
// distinct texture above the touch exits. Carry the red floor veins up
// their jambs, leaving the whole width of the trigger row clear.
const gates = new Map([
  // floor, highlight, centre, front edge, half width
  [49,  [[45,0,11], [54,7,31,18,13,26,21], 45,6,3]],
  [178, [[43,0,27], [25,10,43,14,10,22,18], 43,24,3]],
  [273, [[31,0,17], [41,1,26,24,12,31,20], 31,16,1]],
  [194, [[27,0,17], [28,7,1,15,23,25,30], 27,14,3]],
]);

export function nightmare(id, grid, quads, picture, prepare) {
  const kit = workshop(quads, picture, prepare);
  if (id === 193) {
    flowers(grid,kit);
    return tree(grid,quads,kit,wood(quads,prepare));
  }
  if (id === 179) {
    nests(grid, quads, kit);
    return nursery(grid,quads,prepare,kit,wood(quads,prepare));
  }
  if (!gates.has(id)) return quads;
  const [floor, light, x, z, span] = gates.get(id);
  const hide = kit.paint(...floor);
  const vein = kit.paint(...floor,24,17,31,25);
  const glow = kit.paint(...light);
  if (!hide || !glow) return quads;
  const { beam, turned, face } = kit;
  // Two offset rows of ribs make a vault with a narrow slit of light.
  // Keep the cap high above the event artwork on 194.
  function vault(cx, front, width, height, sign) {
    for (const side of [-1,1]) {
      for (const back of [0,1]) {
        const Z = front + sign * (.24 + back * .56);
        const edge = cx + side * (width + .32);
        const y = height - back * .55;
        const path = [[edge,.02,Z],[edge,Math.max(2.8,y*.49),Z],[edge-side*.33,y*.72,Z],
          [cx+side*width*.56,y*.91,Z],[cx,y,Z]];
        for (let i=1;i<path.length;i++) {
          beam(path[i-1],path[i],back ? .32 : .52,.46,back ? vein : hide);
          if (!back) {
            const raised = ([a,b,c]) => [a,b,c+sign*.26];
            beam(raised(path[i-1]),raised(path[i]),.11,.09,vein);
          }
        }
      }
      // Inward spurs stop well above head height.
      const tip = cx + side*(width*.76);
      beam([tip,height*.82,front+sign*.27],[tip-side*.26,height*.62,front+sign*.27],.22,.22,glow);
    }
    const Z = front+sign*.62;
    turned(cx,Z,height-.99,.045,[[height-.5,.3,vein],[height-.08,.12,hide]]);
    face([cx,height-.88,Z+sign*.31],[sign,0,0],[0,1,0],[0,0,sign],.19,.53,glow,true);
  }
  vault(x,z,span,id===194 ? 7.4 : span===1 ? 4.7 : 6.3,1);
  dreamscape(id,grid,kit,wood(quads,prepare),hide,vein,glow);
  // CE189 puts the hero at a dead end. A raised crest identifies the
  // arrival from the south without suggesting a second usable doorway.
  if (id===49) {
    sentinels(grid,quads,kit,wood(quads,prepare));
    for (const side of [-1,1]) {
      beam([52,3,132.16],[52+side*1.51,4.35,132.16],.28,.3,hide);
      beam([52,3.13,132.34],[52+side*1.48,4.45,132.34],.085,.1,vein);
      beam([52,3.56,132.23],[52+side*.82,4.4,132.23],.12,.17,glow);
    }
    turned(52,132.33,3.61,.05,[[4.05,.24,vein],[4.6,.05,hide]]);
    face([52,3.89,132.58],[1,0,0],[0,1,0],[0,0,1],.14,.37,glow,true);
  }
  return nursery(grid,quads,prepare,kit,wood(quads,prepare));
}

// The 8 x 11 tile tree was split into separate vertical strips at
// z=17,19,23,25. From the shore these look like leaves floating behind
// the trunk. Only replace the complete original picture, never e6.
function tree(grid, quads, {cutout}, {limb,crown}) {
  if (!grid.tile) return quads;
  for (let y=0;y<11;y++) for (let x=0;x<8;x++)
    if (grid.tile(x+12,y+2,2)!==256+x+8*y) return quads;
  const slices = new Set(quads.filter(q=>!q.solid && !q.detail && q.atlas===0 &&
    q.c[0]>=24 && q.c[0]<=40 && q.c[2]>=16 && q.c[2]<=26 && q.c[1]>=1 && q.c[1]<=21));
  if (slices.size!==198) return quads;
  const panel = (x,y,z=25.98) => [...slices].find(q=>q.n[2]===1 &&
    q.c[0]===x && q.c[1]===y && Math.abs(q.c[2]-z)<.02);
  const trunk=panel(31,3), top=panel(31,15), shade=panel(29,19), edge=panel(25,5,17.98);
  if (!trunk || !top || !shade || !edge) return quads;
  const bark=sample(trunk,4,2,28,30), leaf=sample(top), moss=sample(shade);
  limb([[31,0,24,1.83],[31.3,1.5,24,1.29],[30.7,5,23.8,1.14],
    [31,7.6,24,.94],[32.4,10.5,23,.69],[32,16,24,.3]],bark,10);
  for (const s of [-1,1]) {
    for (const t of [-1,1]) {
      limb([[31+s*.5,2.7,24,.66],[31+s*1.22,.95,24+t*.66,.53],
        [31+s*2.15,.33,24+t*1.14,.36],[31+s*2.83,.07,24+t*1.44,.12]],bark,6);
      limb([[31,5.6+s,24,.65],[31+s*2.5,7.9+s,24+t*1.3,.46],
        [31+s*4.9,9.4+s,24+t*1.9,.31],[31+s*5.44,11.2+s,24+t*2.35,.17]],bark,6);
    }
    limb([[31,7,24,.66],[30.5,9,24+s*2.98,.43],[30,12,24+s*4.4,.21]],bark,6);
  }
  for (const [x,y,z,rx,ry,rz,lean] of [
    [31,16,23,5.1,3.9,4.3,-.8],[27,12,24,3.7,3,3.8,.5],[36,13,24,3.1,3.5,3.8,-.6],
    [30,12,20,3.6,3.2,3.4,-.45],[31,13,27,3.8,3.6,3.2,.28],[33,18.4,22,3,2.6,3.5,-.36],
    [29,19,25,2.85,2.5,2.9,.74],[25.7,9,26,2.26,1.94,2.6,.35],[36,11,21,2.7,2.2,2.4,-.6],
  ]) {
    crown(x,y,z,rx,ry,rz,y<13?moss:leaf,lean);
    // Hang the source's transparent edge along the lower boughs.
    for (const side of [-1,1])
      cutout([x-lean,y-ry-1,z+side*rz*.57],[side,0,0],[0,1,0],[0,0,side],rx*1.13,2.5,sample(edge));
  }
  return quads.filter(q=>!slices.has(q));
}

// Only the paired, blocked foot tiles of the pods. Leave the entire
// central lane for the walk from e17 and both versions of e3.
function nests(grid, quads, {paint,turned,beam}) {
  const shell=paint(27,0,27), vein=paint(27,0,27,24,17,31,25);
  if (!shell) return quads;
  for (const [x,z] of [[10,13],[40,13],[14,17],[38,19],[18,21],[14,23],[38,27],[42,29]]) {
    if ([x/2-1,x/2].some(i=>grid.anyPassable(i,(z-1)/2))) continue;
    turned(x,z,.02,.97,[[.21,.89,vein],[.48,.76,shell],[.66,.84,vein]]);
    for (const s of [-1,1]) {
      beam([x+s*1.84,.04,z],[x+s*.96,.53,z],.25,.44,shell);
      beam([x+s*.96,.53,z],[x+s*1.34,1.48,z],.19,.29,vein);
    }
  }
  return quads;
}
