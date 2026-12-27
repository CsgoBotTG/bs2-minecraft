import { workshop } from '../../workshop.mjs';
import { wood } from './wood.mjs';

export function hotel(mapId, grid, quads, picture, prepare) {
  if (mapId !== 112 && mapId !== 114 && mapId !== 199) return quads;
  const kit = workshop(quads, picture, prepare);
  const {limb}=wood(quads,prepare);
  if (mapId === 199) return cabin(grid, quads, kit, prepare);

  // Both ships share the planks, brass cleats and glass. Use a different
  // position for each swatch because the atlas is packed per scene.
  const ship = mapId === 114;
  const wall = ship ? [51,1,6] : [47,1,30];
  const oak = kit.paint(...wall, 2,3,30,10);
  const dark = kit.paint(...wall, 3,26,29,31);
  const brass = kit.paint(...(ship ? [103,4,7] : [47,4,27]), 6,6,26,10);
  const glass = kit.paint(...(ship ? [87,4,7] : [51,4,13]), 12,5,20,9);
  if (!oak || !brass || !glass) return quads;
  const { beam, post, lamp } = kit;

  // The jambs stay outside the two-block opening. The game supplies the
  // entire moving door on 114/e28, including whether there is one at all.
  function frame(x,z,s) {
    for (const d of [-1,1]) {
      const u = x+d*1.17;
      post(u,z,0,3.12,.28,.26,dark);
      post(u,z+s*.14,.23,2.77,.15,.08,oak);
      for (const y of [.15,2.57,2.77]) post(u,z,y,y+.08,.32,.39,brass);
      beam([u,2.58,z],[x+d*.64,3.1,z],.16,.21,oak);
    }
    beam([x-1.47,3.04,z],[x+1.47,3.04,z],.27,.36,oak);
    beam([x-1.52,3.21,z],[x+1.52,3.21,z],.08,.43,brass);
  }

  if (ship) {
    if (grid.tile(25,2,0)!==7096 || grid.tile(25,3,1)!==3028 || grid.tile(35,6,0)!==1536) return quads;
    promenade(grid,{...kit,limb,oak,dark,brass});
    // A repeated rhythm on the blind corridor, without exposing the secret.
    for (const x of [25,33,41,49,53]) {
      for (const s of [-1,1]) {
        const z = 8+s*1.93;
        post(x,z,0,3.92,.29,.17,dark);
        beam([x,2.66,z],[x,3.78,8+s*.87],.21,.22,oak);
        for (const y of [.18,2.52]) post(x,z,y,y+.12,.32,.22,brass);
      }
      beam([x,3.79,6],[x,3.79,10],.32,.29,oak);
    }

    // Broken stays on either side of the breach. Leave the middle clear
    // for e8 coming south from (35,3), and all four contact squares.
    for (const s of [-1,1]) {
      const x=71+s*5.69;
      post(x,14.17,0,5.08,.43,.36,oak);
      beam([x,3.65,14.17],[x-s*1.48,4.22,14.17],.37,.28,oak);
      beam([x,2.72,14.21],[x-s*.91,4.02,14.21],.17,.17,dark);
      beam([x,3.7,14.17],[x,3.7,18],.38,.25,oak);
      beam([x,2.64,14.17],[x,3.7,15.41],.26,.24,oak);
      lamp(x,2.39,14.57,dark,glass);
      for (const y of [.2,1.83,3.45,4.51]) post(x,14.17,y,y+.11,.49,.42,brass);
    }
  } else {
    if (grid.tile(26,12,2)!==370 || grid.tile(23,14,0)!==7101 || grid.tile(29,14,0)!==7097) return quads;
    reception(grid,{...kit,limb,oak,dark,brass});
    // Reception counter, behind the two SEN-dependent triggers. No fixed
    // doors on e9/e10: the passage must read as open at either SEN value.
    beam([48,1.94,26.06],[58,1.94,26.06],.16,.25,oak);
    for (const y of [.23,1.79]) beam([48,y,26.06],[58,y,26.06],.07,.12,brass);
    for (let x=48.1;x<58;x+=1.96) post(x,26.06,.25,1.77,.14,.14,dark);
    for (const x of [47,59]) {
      lamp(x,2.43,30.32,dark,brass);
      beam([x,2.31,30],[x,2.31,30.59],.48,.12,oak);
    }
    frame(53,33.9,-1);
    frame(85,23.9,-1);
  }
  return quads;
}

function cabin(grid, quads, kit, prepare) {
  const {paint,beam,post}=kit;
  if (grid.tile(21,7,2)!==472 || grid.tile(21,9,2)!==338 || grid.tile(21,10,2)!==346) return quads;
  const oak=paint(39,1,18,3,3,29,10), trim=paint(43,4,15,5,1,25,3);
  if (!oak || !trim) return quads;
  // Projecting this mattress onto the full cube hides the face of e2.
  // Draw its original twelve faces directly, keeping the same rounded
  // support height (1). Exclude the four floor tiles below from reprojection.
  const floor = [], bed = [];
  for (const q of quads) {
    const [x,y,z] = q.c;
    if (x<40 || x>44 || z<18 || z>22 || q.atlas!==0 || q.detail) continue;
    if (q.solid && y===0 && q.n[1]===1) floor.push(q);
    if (!q.solid && (Math.abs(y-.45)<.001 || Math.abs(y-.9)<.001)) bed.push(q);
  }
  if (floor.length!==4 || bed.length!==12 || bed.filter(q=>q.n[1]===1).length!==4) return quads;
  canopy(grid,{...kit,limb:wood(quads,prepare).limb,oak,trim});
  // Keep the portrait and all the V45 poses in view from both sides.
  for (const x of [40.12,43.88]) {
    post(x,21.89,.06,1.04,.2,.19,oak);
    post(x,21.89,.86,.93,.24,.23,trim);
    beam([x,.52,18.03],[x,.52,22.02],.23,.16,oak);
  }
  beam([40,.53,22.04],[44,.53,22.04],.18,.1,oak);
  beam([40,.64,22.04],[44,.64,22.04],.04,.13,trim);
  for (const z of [18.37,22.12,25.61]) {
    beam([38,3.82,z],[46,3.82,z],.32,.38,oak);
    for (const x of [38,46]) beam([x,2.82,z],[x+(x===38?1:-1),3.82,z],.22,.28,oak);
  }
  return quads.map(q=>bed.includes(q)
    ? prepare({...q, decal:true, p:q.p.map(([x,y,z])=>[x,y*.81,z])})
    : floor.includes(q) ? {...q,decal:true} : q);
}

// Round brass instruments: assemble an actual bezel with a recessed
// dial. Vertical rings are set in the wall, clear of door drawings.
function bezel({limb,face},x,y,z,r,s,edge,glass) {
  const at=(i,k)=>[x+k*r*Math.sin(i*Math.PI/12),y+k*r*Math.cos(i*Math.PI/12),z];
  for (let i=0;i<12;i++) {
    const a=i*Math.PI/6;
    const u=Math.sin(a),v=Math.cos(a);
    limb([[...at(2*i,1),r*.115],[...at(2*i+1,1),r*.115],[...at(2*i+2,1),r*.115]],edge,6);
    // Each chord is a strip of glass between opposite sides of the ring.
    const h=(i-5.5)/6;
    const w=Math.sqrt(1-h*h);
    face([x,y+(i/6-1)*r,z-s*.058],[s,0,0],[0,1,0],[0,0,s],w*r*1.93,r/6,glass,true);
    if (!(i%3)) limb([[x+.8*r*u,y+.8*r*v,z,.035],[x+r*u,y+r*v,z,.047]],edge);
  }
}

// A recessed line of keys and a ship's clock over the central desk.
// The bell and the paperwork occupy the top of the desk, not e12.
function reception(grid,kit) {
  if (grid.tile(42,11,1)!==3026 || grid.tile(7,12,1)!==3052) return;
  const {paint,post,beam,turned,face,limb,oak,dark}=kit;
  const gold=paint(49,4,13,8,14,12,18), sky=paint(51,4,13,8,20,12,24);
  const cream=paint(51,4,13,2,14,6,18), felt=paint(11,0,17,14,26,18,30);
  if (!gold || !sky || !cream || !felt) return;
  for (const x of [48.23,57.77]) {
    post(x,25.78,1.88,3.92,.24,.31,dark);
    for (const y of [2.1,3.48]) post(x,25.78,y,y+.14,.31,.39,gold);
    limb([[x,2.67,25.82,.13],[x+(53-x)*.2,3.37,25.82,.12],[53,3.81,25.82,.079]],gold,6);
  }
  beam([48,3.71,25.8],[58,3.71,25.8],.27,.4,oak);
  bezel(kit,53,3.01,26.08,.68,1,gold,cream);
  for (const [u,v] of [[.15,.42],[-.36,.06]]) limb([[53,3.01,26.13,.054],[53+u,3.01+v,26.13,.021]],dark);
  for (const x of [50.51,55.49]) {
    post(x,17.84,2.03,3.76,4.83,.24,felt);
    for (const y of [2.09,2.61,3.13,3.65]) beam([x-2.41,y,18.04],[x+2.41,y,18.04],.065,.32,oak);
    for (let i=-3;i<=3;i++) {
      const u=x+i*.79;
      post(u,18.02,2.07,3.66,.06,.29,oak);
      if (i===3) continue;
      for (let j=0;j<3;j++) {
        const y=2.26+.52*j;
        if ((i+j)%3===0) continue;
        post(u+.38,18.1,y,y+.27,.07,.065,gold);
        post(u+.38,18.13,y+.11,y+.23,.18,.084,cream);
      }
    }
  }
  turned(49.46,25.62,2.01,.43,[[2.13,.41,dark],[2.22,.39,gold],
    [2.38,.28,gold],[2.43,.08,cream],[2.54,.08,gold]],gold);
  for (const [i,mat] of [oak,cream,felt,cream].entries()) {
    const h=2.02+i*.048;
    post(56.66+i*.047,25.46,h,h+.045,1.21,.86,mat);
  }

  // Split the long blind walls into panelled bays. Match the real
  // openings; the next dark room and the return passage are still visible.
  for (const x of [15,25,35,65,75,85]) {
    for (const s of [-1,1]) {
      const u=x+s*1.12;
      post(u,30.01,.06,3.68,.31,.22,oak);
      post(u,30.14,.39,2.73,.067,.09,gold);
      for (const y of [.16,2.74,3.19]) post(u,30.03,y,y+.1,.39,.29,gold);
      beam([u,2.58,30.07],[x+s*.35,3.24,30.07],.18,.23,dark);
    }
    beam([x-1.46,3.26,30.06],[x+1.46,3.26,30.06],.21,.26,dark);
    beam([x-1.12,3.64,30.08],[x+1.12,3.64,30.08],.14,.32,gold);
    for (const v of [25,29]) {
      beam([x-1.04,3.39,v],[x+1.04,3.39,v],.24,.27,oak);
      face([x,3.22,v-.39],[1,0,0],[0,0,1],[0,-1,0],.73,.78,cream,true);
    }
    // Lantern over the berth, set away from the two moving lights.
    post(x,20.3,3.31,3.97,.07,.07,gold);
    turned(x,20.3,3.08,.47,[[3.28,.34,felt],[3.42,.08,gold]],gold);
    face([x,3.05,20.01],[1,0,0],[0,0,1],[0,-1,0],.62,.6,cream,true);
  }
  for (const x of [11.6,20,30,40,63,70,80]) {
    for (const y of [.22,2.8]) beam([x-1.53,y,30.04],[x+1.53,y,30.04],.11,.14,gold);
    bezel(kit,x,1.62,30.14,.68,1,oak,sky);
    for (const s of [-1,1]) post(x+s*1.35,30.045,.2,2.82,.12,.14,dark);
  }
  // Two racks of curved overhead beams lead from the fork towards the
  // doors, suspended above the reception triggers at x=47 and x=59.
  for (const x of [12,18,24,30,36,42,47,59,66,72,78,84]) {
    beam([x,3.61,30.02],[x,3.61,33.98],.25,.32,oak);
    for (const s of [-1,1]) {
      const z=32+s*1.95;
      post(x,z,.07,3.64,.19,.14,dark);
      beam([x,2.68,z],[x,3.5,32+s*.96],.17,.19,gold);
    }
    if (x%4===0) {
      post(x,32,3.28,3.62,.09,.09,gold);
      kit.lamp(x,2.5,32,dark,cream);
    }
  }
  for (const s of [-1,1]) {
    const x=53+s*.965;
    beam([x,.23,34.17],[x,.23,39.7],.091,.11,gold);
    beam([x,2.4,34.17],[x,2.4,39.7],.13,.13,oak);
    for (const z of [35.22,37.61]) {
      post(x,z,.23,3.59,.16,.2,dark);
      beam([x,2.51,z],[53+s*.42,3.11,z],.14,.17,gold);
      beam([53+s*.42,3.11,z],[53,3.29,z],.13,.17,oak);
    }
  }
}

// The entrances are short gangways into two halves of one wreck.
// Close only the tops of the cabins. The breached side remains open to
// Dagon; no frames are added to the secret door or the four attack cells.
function promenade(grid,kit) {
  if (grid.tile(49,22,1)!==3052 || grid.tile(38,7,1)!==3041) return;
  const {paint,beam,post,face,limb,oak,dark}=kit;
  const rope=paint(103,4,7,20,14,24,18), lamp=paint(105,4,7,2,14,6,18);
  const iron=paint(83,4,7,8,20,12,24), glass=paint(87,4,7,14,14,18,18);
  const gold=paint(25,4,3,8,14,12,18);
  if (!rope || !lamp || !iron || !glass || !gold) return;
  for (const x of [28,100]) {
    for (let z=40;z<48;z+=2)
      face([x,4.06,z],[1,0,0],[0,0,1],[0,-1,0],4.1,2,oak);
    for (const s of [-1,1]) {
      const u=x+s*1.95;
      beam([u,1.13,40.1],[u,1.13,47.94],.21,.12,oak);
    }
    for (const z of [39.93,43.74,47.74]) {
      for (const s of [-1,1]) {
        const u=x+s*1.95;
        post(u,z,.02,4,.27,.32,dark);
        beam([u,2.46,z],[x+s*.67,3.76,z],.24,.26,oak);
        for (const h of [.31,2.27,3.43]) post(u,z,h,h+.14,.34,.41,iron);
      }
      beam([x-2,3.82,z],[x+2,3.82,z],.31,.3,oak);
      beam([x-2,3.65,z],[x+2,3.65,z],.07,.32,gold);
    }
    limb([[x-1.85,3.37,40,.061],[x,3.02,40,.052],[x+1.85,3.37,40,.061]],rope);
    kit.lamp(x,2.27,40,iron,lamp);
  }
  // Hanging rigging crosses the holds high above the patrolling crew.
  // The wooden lever at one end of each spar is held by a diagonal stay.
  for (const [x1,x2,z] of [[21,53,37],[67,107,37],[21,61,22],[83,105,15]]) {
    const half=z===22?2:z===15?5:3;
    for (let x=x1;x<x2;x+=6) {
      beam([x,3.87,z-half],[x,3.87,z+half],.42,.36,dark);
      for (const s of [-1,1]) {
        const w=z+s*(half-.08);
        beam([x,2.73,w],[x,3.79,w-s*1.23],.24,.21,oak);
        post(x,w,2.52,4.13,.31,.23,oak);
        post(x,w,2.62,2.73,.38,.26,gold);
      }
      if (x+6<=x2) {
        limb([[x,3.77,z,.056],[x+2.66,3.25,z+.28,.05],[x+6,3.77,z,.056]],rope);
        if ((x-x1)%12===0) kit.lamp(x+2.66,2.46,z+.28,iron,lamp);
      }
    }
  }
  for (const x of [36,42,48,72,79,88,103]) bezel(kit,x,1.84,34.16,.69,1,iron,glass);
  for (const x of [31,39,47,55]) bezel(kit,x,1.64,9.84,.68,-1,iron,glass);
  for (const x of [25,33,41,49,53]) {
    // Project the lamps below the brace instead of burying them in the wall.
    beam([x,3.61,6.12],[x,3.61,7.11],.13,.16,iron);
    kit.lamp(x,2.69,7,iron,lamp);
  }
  // The ripped deck ends against the black face of the breach. Separate
  // the two sides with splintered rails, leaving the central span open.
  for (const s of [-1,1]) {
    const root=71+s*6.94;
    for (const dx of [0,1.92,3.32]) {
      const x=root-s*dx;
      post(x,14.06,.04,1.36-.13*dx,.2,.2,dark);
      post(x,14.06,.7,.78,.24,.24,gold);
    }
    for (const h of [.42,1.08]) {
      limb([[root,h,14.13,.1],[root-s*1.97,h-.05,14.13,.083],
        [root-s*3.46,h-.26,14.13,.08],[root-s*4.36,h-.19,14.13,.018]],oak);
    }
    const x=71+s*4.72;
    limb([[x,4.44,14.12,.23],[x,4.36,17.6,.22],
      [x+s*.58,4.16,20.01,.18],[x+s*1.84,4.03,23.38,.26]],oak);
    limb([[x,4.35,17.56,.056],[x,3.17,17.56,.055]],iron);
    kit.lamp(x,2.48,17.56,iron,lamp);
    for (const z of [16.9,18.72]) {
      limb([[x,4.37,z,.06],[71+s*2.42,3.78,z+.2,.044],
        [71,3.72,z+.28,.033]],rope);
    }
  }
  // Broken masts and shrouds on the two sides of the gap. The knots
  // hang on the outer stanchions, clear of the creature's approach.
  for (const s of [-1,1]) {
    const x=71+s*7.26;
    const p=(a,y,b,r)=>[x+s*a,y,14+b,r];
    const h=s>0?10.22:8.24;
    limb([p(.1,2.43,.26,.52),p(.67,5.92,.66,.37),p(1.83,h,.47,.2)],oak,8);
    limb([p(-2.46,6.88,.67,.17),p(.97,6.63,.71,.24),p(4.05,6.12,.85,.14)],dark,8);
    for (const a of [-2.43,4]) limb([p(1.75,h-.36,.51,.05),
      p(a,6.86-(a+2.43)*.115,.77,.05),p(a*.6,4.91,.27,.035)],rope);
    for (const a of [-.92,0,.91]) {
      limb([p(a,4.56,.34,.055),p(a-.22,5.74,.43,.048),p(.94,6.65,.75,.051)],rope);
    }
    for (const a of [1.3,2.4,3.5]) {
      const y=6.55-.12*(a-1.3);
      limb([p(a,y,.75,.081),p(a-.08,y-.65,.9,.042),p(a+.1,y-1.37,.77,.012)],rope);
    }
    beam([x,2.44,14.51],[x,2.44,18.8],.12,.13,iron);
    kit.lamp(x,2.48,17.86,iron,lamp);
  }
}

function canopy(grid,{paint,beam,post,face,limb,oak,trim}) {
  if (grid.tile(21,7,0)!==7090 || grid.tile(21,12,0)!==1556) return;
  const shade=paint(43,4,15,20,20,24,24), light=paint(47,4,13,26,2,30,6);
  if (!shade || !light) return;
  // Broken, barrel-vaulted ceiling. The gaps grow wider behind the bed.
  // The portrait, furniture, actor and both changes of camera stay clear.
  for (let i=0;i<11;i++) {
    const z=18.04+i*.72;
    for (const s of [-1,1]) {
      const gap=i%5===1?1.43:i%4===2?.85:.14;
      beam([42+4.13*s,3.83,z],[42+s*gap,4.81+gap*.12,z],.16,.67,i%3===1?shade:oak);
    }
  }
  for (const x of [39.97,45.78]) {
    const k=x<42?1:-1;
    post(x,18.11,.06,3.61,.18,.24,shade);
    beam([x,2.87,18.12],[x+k*.83,3.62,18.12],.14,.21,trim);
    post(x,18.11,2.53,2.63,.28,.33,trim);
    limb([[x,3.19,18.19,.06],[x,3.19,19.34,.046],[x,2.91,19.34,.046]],shade);
    face([x,2.38,19.48],[1,0,0],[0,1,0],[0,0,1],.32,.53,light,true);
    face([x+k*.16,2.38,19.33],[0,0,-k],[0,1,0],[k,0,0],.31,.53,light,true);
    for (const y of [2.29,2.9]) post(x,19.34,y,y+.09,.45,.42,trim);
  }
  // Bed canopy and its cords frame the figure even from the side.
  for (const x of [40.09,43.91]) {
    post(x,21.93,1,3.78,.12,.12,shade);
    for (const y of [1.05,2.83,3.26]) post(x,21.93,y,y+.08,.17,.17,trim);
    beam([x,3.21,18.11],[x,3.21,21.96],.12,.17,oak);
  }
  limb([[40.09,3.27,21.93,.064],[41.15,2.99,21.93,.077],
    [42,2.94,21.93,.067],[43.08,3.04,21.93,.051],[43.91,3.27,21.93,.043]],trim,6);
}
