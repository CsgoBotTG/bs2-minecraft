import { wood } from './wood.mjs';
import { sample } from '../../workshop.mjs';

export function soundings(id,grid,quads,kit,prepare) {
  if (!grid?.tile || !quads.length) return;
  const tools={...kit,...wood(quads,prepare)};
  if (id===117) narrows(grid,tools);
  if (id===118) crossing(grid,tools);
  if (id===119) sanctuary(grid,tools,quads);
}

// Shaded lips, luminous centre. All colours are picked from the local
// map since a specimen of the same shell can move in the packed atlas.
function light(kit,x,y,z,r,metal,glass) {
  const {face,turned}=kit;
  const band=(base,w,h,v)=>turned(x,z,base,w*r,[[base+h*r,v*r,metal]],metal);
  band(y-.36*r,.55,.36,1.12);
  band(y+1.28*r,1.12,.38,.55);
  for (let i=0;i<8;i++) {
    const a=i*Math.PI/4,s=Math.sin(a),c=Math.cos(a);
    face([x+s*r,y,z+c*r],[c,0,-s],[0,1,0],[s,0,c],.83*r,1.28*r,glass,true);
  }
}

function narrows(grid,kit) {
  if (grid.tile(9,57,0)!==7962 || grid.tile(39,55,2)!==699 || grid.tile(48,52,0)!==2912) return;
  const {paint,crown,limb,turned}=kit;
  const bone=paint(65,4,115,4,2,8,5), ivory=paint(77,0,113,14,14,20,17);
  const dark=paint(95,4,95,18,14,24,18), slate=paint(45,4,119,14,14,18,18);
  const gold=paint(57,4,119,8,26,12,30), fire=paint(25,4,113,20,14,24,18);
  const blue=paint(99,0,99,26,8,30,12);
  if (!bone || !ivory || !dark || !slate || !gold || !fire || !blue) return;

  // The carcass extends down the long sand channel between z=116
  // and z=118. Its broken ribs point towards the exit. Keep the lower
  // ends almost flush to the two walls, especially along the inside bend.
  let last;
  for (let i=0;i<13;i++) {
    const x=2.4+i*3.56;
    const level=3.62+Math.sin(i*.28)*.82;
    const node=[x,level,117+.11*Math.sin(i*1.28),.24];
    if (last) limb([last,node],bone,6);
    last=node;
    limb([[x-.52,level,117,.25],[x,level+.03,117,.46],[x+.53,level,117,.26]],ivory,6);
    for (const s of [-1,1]) {
      const h=(i+s)%4===0?2.53:.3+(i%3)*.36;
      const side=117+s;
      limb([[x,level,117,.32],[x+.16,level-.22,117+s*.69,.3],
        [x+.43,level-.76,side,.21],[x+.97,h,side-s*.06,.048]],bone,6);
      if ((i+s)%3===0) {
        const u=x+.37;
        limb([[u,level-.4,side,.05],[u,2.68,117+s*.68,.04]],dark);
        light(kit,u,2.42,117+s*.68,.159,gold,i<6?blue:fire);
      }
    }
  }

  // A larger fan of exposed bones spans the basin on entry. The bottom
  // of each end is rooted on a high shelf, clear of e7 and the wreck.
  for (const [x,a,b,h] of [[91,100,112,7.4],[86,97,113,9],[77,97,116,10.4],
      [67,105,119,8],[55,107,119,7]]) {
    const mid=(a+b)/2, d=(b-a)/2;
    for (const s of [-1,1]) {
      const p=(u,y,offset,r)=>[x+offset,y,mid+s*d*u,r];
      limb([p(1,3.8,0,.8),p(.87,h*.7,-.33,.57),p(.57,h*.94,-1.29,.46),
        p(.22,h,-1.57,.28),p(.09,h-.39,-1.6,.08)],bone,8);
      limb([p(.87,h*.7,-.33,.22),p(.79,h*.84,.8,.16),p(.81,h,1.52,.056)],ivory,6);
      const [u,y,v]=p(.57,h*.94,-1.29,.1);
      limb([[u,y,v,.08],[u,y-1.62,v,.05]],dark);
      light(kit,u,y-2,v,.28,gold,blue);
    }
  }

  // The northern two thirds of the map have no floor. Extend the broken
  // shelf out above the drop; the ruin is a silhouette, never a route.
  const shoal=[[71,95,4.5],[63,92,5.2],[55,88,6.2],[48,81,5.5],
    [43,74,6],[37,66,4.1],[32,58,3.3]];
  for (const [i,[x,z,r]] of shoal.entries()) {
    crown(x,r,z,r*1.55,r,r*1.45,dark,-1.3);
    crown(x+1,r*1.67,z+1,r*1.08,r*.39,r*.97,slate,1.1);
    if (i===2 || i===4) continue;
    const y=i===3?22:11+i*.63;
    turned(x,z,r,2.76,[[y-2.6,1.68,dark],[y-2.3,2.13,gold],[y-1.9,2.08,slate],
      [y-1.8,1.62,gold],[y,1.57,dark]],slate);
    if (i===3) {
      light(kit,x,y+.34,z,1.18,gold,blue);
      for (let j=0;j<8;j++) {
        const u=x+1.42*Math.sin(j*Math.PI/4), v=z+1.42*Math.cos(j*Math.PI/4);
        limb([[u,y,v,.12],[u,y+2.51,v,.12]],gold);
      }
      turned(x,z,y+2.35,1.99,[[y+2.64,2.03,gold],[y+6.44,.18,slate]],gold);
    }
  }
  for (const j of [1,3,5]) {
    const [x,z]=shoal[j], [u,v]=shoal[j+1];
    limb([[x,10,z,1],[x-1.5,12,z-1,.75],[(x+u)/2,13.62,(z+v)/2,.72],
      [u+1.21,12.3,v+1,.81],[u,9,v,1]],slate,8);
  }
}

function crossing(grid,kit) {
  if (grid.tile(33,9,0)!==2849 || grid.tile(15,27,1)!==3124 || grid.tile(17,4,2)!==322) return;
  const {paint,limb,turned,post}=kit;
  const gold=paint(17,4,43,20,8,24,12), rock=paint(25,4,21,26,8,30,12);
  const kelp=paint(33,12,1,26,14,30,18), chalk=paint(31,0,55,2,8,6,12);
  const rose=paint(37,4,53,8,26,12,30), blue=paint(39,4,57,14,20,18,24);
  const wine=paint(7,4,63,8,20,12,24), green=paint(11,4,31,8,20,12,24);
  if (!gold || !rock || !kelp || !chalk || !rose || !blue || !wine || !green) return;

  // Continue the colours of the branch mouths to the middle of each
  // passage, where neither end is visible in first person.
  for (const [z,tone] of [[19,rose],[29,blue],[39,wine],[59,wine]]) {
    for (const x of [3.5,9.5,15.5]) {
      for (const side of [-1,1]) {
        const v=z+side;
        const c=side===1?kelp:rock;
        limb([[x+.54,.18,v,.072],[x,1.38,v,.146],[x+.26,2.5,v,.2],
          [x,3.56,v,.26],[x+.54,4.41,v-side*.76,.16]],c,6);
        limb([[x+.25,2.47,v,.13],[x+1.7,2.98,v,.093],
          [x+2.46,2.69,v-side*.27,.024]],tone,6);
        light(kit,x+2.43,2.46,v-side*.27,.14,c,tone);
      }
      limb([[x+.52,4.42,z-1,.11],[x+.48,3.71,z,.136],[x+.52,4.42,z+1,.11]],gold);
    }
    light(kit,10,3.25,z,.28,tone,chalk);
  }

  // The return from 124 runs on a ledge four blocks above the sand.
  // Raised scallop ribs follow the ledge round its bend to the oyster.
  for (const [x,z,across] of [[1.72,9,true],[5.25,9,true],[8.73,9,true],[11,5.66,false],[11,2.38,false]]) {
    for (const s of [-1,1]) {
      const p=(a,b,h,r)=>across?[x+b,h,z+s*a,r]:[x+s*a,h,z-b,r];
      limb([p(1,.04,4.14,.14),p(1.08,.11,6.42,.22),p(.87,.22,7.06,.16),
        p(.34,.4,7.45,.11),p(0,.44,7.53,.09)],kelp,6);
      for (const k of [-1,0,1]) {
        limb([p(.92,.13,6.41,.084),p(.73,.3+k*.33,6.89,.059),
          p(.38,.4+k*.76,7.27,.034)],gold);
      }
      light(kit,...p(.86,.1,6.28,.16),gold,chalk);
    }
  }
  // Pearl beds grow along the walls of the lower, dead-end channels.
  // Never occupy either cell next to the original treasure at (15,27).
  for (const [x,z,s] of [[28,42,1],[28,48,1],[34,45,-1],[36,49,-1],[34,54,-1],
      [28,55,1],[34,58,-1]]) {
    for (const d of [-1,1]) {
      const point=(a,t,v,w)=>[x+s*a,t,z+d*v,w];
      limb([point(-.22,3.68,0,.44),point(.62,4.98,.67,.26),
        point(1.22,5.69,1.15,.17),point(1.77,6.18,1.88,.061)],kelp,6);
      limb([point(.61,4.93,.67,.22),point(.86,5.71,.34,.14),
        point(1.2,6.46,.38,.072)],wine,6);
      light(kit,...point(1.21,6.51,.38,.21),gold,rose);
    }
    limb([[x-s*.12,3.83,z,.17],[x+s*.16,3.46,z,.13],[x+s*.15,2.82,z,.074]],gold,6);
    light(kit,x+s*.15,2.65,z,.24,rock,wine);
  }

  // A line of weathered beacon towers along the west of the basin.
  // They straddle the junctions, not the narrow routes to the treasure.
  const posts=[[26,16,9],[26,23,7],[26,34,8],[26,44,6],[26,54,5],[42,31,8],[55,26,6]];
  for (const [x,z,h] of posts) {
    const y=h+4;
    turned(x,z,3.87,1.91,[[4.7,1.96,rock],[5.11,1.49,kelp],[y-2.15,.92,rock],
      [y-1.94,1.27,gold],[y-1.72,1.34,rock],[y-1.51,1.12,kelp]],kelp);
    light(kit,x,y-1.39,z,.86,gold,green);
    for (const s of [-1,1]) post(x+s,z,y-1.68,y+.22,.19,.19,rock);
    turned(x,z,y+.09,1.41,[[y+.29,1.41,gold],[y+1.73,.14,rock]],gold);
    for (const s of [-1,1]) limb([[x+s*1.25,y-2,z,.19],[x+s*1.64,y-1.19,z,.12],
      [x+s*1.67,y+.44,z,.03]],gold,6);
  }
  // A collapsed arch over the eastern arrival. The break points back
  // to the open water rather than suggesting a door.
  for (const s of [-1,1]) {
    limb([[64,3.8,19+s*3,.86],[63,6.52,19+s*2.38,.64],
      [61,7.85,19+s*.87,.55],[60.3,7.62,19+s*.58,.44]],kelp,8);
    limb([[64,4.04,19+s*3,.56],[66,4.73,19+s*2.57,.41],
      [67.26,5.36,19+s*1.81,.07]],rock,6);
    light(kit,63,5.32,19+s*1.78,.39,gold,green);
  }
  // The highest arch marks the temple, between the original reliefs.
  for (const s of [-1,1]) {
    const u=35+4.7*s;
    limb([[u,4.02,10,.81],[u,8.4,10,.62],[35+3.9*s,10.1,10,.57],
      [35+1.91*s,11.39,10,.44],[35,12.75,10,.37]],kelp,8);
    limb([[u,7.2,10,.32],[35+3.67*s,8.43,10,.3],[35+1.51*s,9.66,10,.21],
      [35,9.86,10,.22]],gold,6);
  }
  post(35,10,8.35,12.69,.17,.17,rock);
  light(kit,35,7.08,10,.86,gold,chalk);
}

function sanctuary(grid,kit,quads) {
  if (grid.tile(25,25,1)!==2212 || grid.tile(25,44,1)!==2192) return;
  const {paint,limb,turned,post}=kit;
  const relief=quads.find(q=>!q.solid && q.atlas===0 && q.c[0]===49 && q.c[1]===3 &&
    Math.abs(q.c[2]-61.98)<.01);
  const rock=paint(48,1,51,5,3,25,26), shadow=paint(41,6,55,8,20,12,24);
  const wall=paint(40,3,65,6,6,25,26);
  if (!relief || !rock || !shadow || !wall) return;
  const pale=sample(relief,7,14,17,23), jade=sample(relief,5,3,25,8);

  // RoomCeiling's six-block slate roof has beams down to y=5.58.
  // Keep the whole rib and the seal's tracery below them, including
  // the upper edge of the moulding where the nave crosses each beam.
  const bays=[[45.7,56.3,89],[43.7,58.3,85],[41.7,62.3,79],
    [41.7,64.3,73],[39.7,62.3,67],[39.7,62.3,61]];
  let last;
  for (const [i,[left,right,z]] of bays.entries()) {
    const apex=5.01+Math.sin(i*.61)*.18;
    const node=[51,apex,z,.28];
    if (last) limb([last,node],rock,8);
    for (const x of [left,right]) {
      const p=(ratio,y,r)=>[51+(x-51)*ratio,y,z,r];
      turned(x,z,.04,.53,[[.71,.53,rock],[.94,.47,pale],[3.69,.47,wall],
        [3.8,.49,jade],[4.02,.51,pale],[4.15,.65,rock]],rock);
      limb([p(1,3.91,.41),p(.91,4.36,.36),p(.62,apex-.47,.32),
        p(.28,apex-.16,.28),node],jade,8);
      limb([p(1,3.53,.11),p(.9,3.98,.11),p(.62,apex-.81,.09),
        p(.28,apex-.47,.09),p(0,apex-.3,.096)],pale,6);
      if (last) {
        const [u,v]=p(.62,apex-.47,.18);
        limb([[u,v,z,.18],[(51+u)/2,apex-.24,(z+last[2])/2,.19],last],rock,6);
      }
      const lx=x+(x<51?1:-1);
      limb([[x,4.1,z,.14],[lx,4.36,z,.11],[lx,3.5,z,.08]],shadow);
      light(kit,lx,3.05,z,.32,jade,pale);
    }
    last=node;
  }
  // A low oval rose above both disappearing tiles of the seal.
  for (let i=0;i<16;i++) {
    const p=(t,r,w)=>[51+r*Math.sin(t*Math.PI/8),4.08+.57*r*Math.cos(t*Math.PI/8),50.33,w];
    limb([p(i,2.26,.16),p(i+1,2.26,.16)],jade,6);
    limb([p(i,2.12,.074),p(i+.52,1.02,.083),p(i+1,2.12,.074)],pale);
  }
  post(51,50.32,4.08,5.41,.12,.12,shadow);
  light(kit,51,3.81,50.41,.42,jade,pale);
}
