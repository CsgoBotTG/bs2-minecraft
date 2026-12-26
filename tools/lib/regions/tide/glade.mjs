import { sample } from '../../workshop.mjs';

// The same 3 by 5 tree occurs on three plateaus. Some VR meshes omit
// a side of the crown. The centre, tile 206, is the only closed cell.
const trees = [
  // tile, floor in blocks, angle of the main fork, relative height
  [118,13,20,.14,1], [51,21,20,1.3,.91], [32,24,20,-.77,1.04],
  [55,59,0,2.52,.98], [100,62,18,.73,1.09], [104,65,18,3.8,.89],
  [122,66,18,-2.14,.96], [98,68,18,-1.13,1.01],
  [113,70,18,1.77,.97], [118,73,18,2.99,1.04],
];

export function glade(grid, quads, prepare, parts) {
  const plots=new Map();
  for (const [x,z,floor,angle,scale] of trees) {
    if (grid.tile(x,z,2)!==206 || grid.anyPassable(x,z)) continue;
    const plot={x:2*x+1,z:2*z+1,floor,angle,scale,box:[],paint:[]};
    for (let i=-1; i<=1; i++) plots.set(z*grid.w+x+i,plot);
  }
  if (!plots.size) return quads;
  for (const q of quads) {
    if (q.detail || q.atlas!==0) continue;
    const [x,y,z]=q.c;
    const plot=plots.get(Math.floor((z-q.n[2]*.1)/2)*grid.w+Math.floor(x/2));
    if (!plot) continue;
    const dx=Math.abs(x-plot.x), dz=Math.abs(z-plot.z);
    const h=y-plot.floor;
    if (q.solid && ((h===1 && dx+dz===0) || (h===.5 && dx+dz===1))) plot.box.push(q);
    if (!q.solid && dx<3 && dz<1 && h>=2 && h<=10) plot.paint.push(q);
  }
  const remove=new Set();
  for (const plot of new Set(plots.values())) {
    const {x,z,floor,paint,box}=plot;
    if (box.length!==5 || (paint.length!==52 && paint.length!==36)) continue;
    const top=box.find(q=>q.n[1]===1);
    const tile=h=>paint.find(q=>q.c[0]===x && q.c[1]===floor+h);
    const trunk=tile(4), leaves=tile(8), fringe=tile(10);
    if (!top || !trunk || !leaves || !fringe) continue;
    for (const q of [...box,...paint]) remove.add(q);
    quads.push(prepare({...top,p:top.p.map(([x,,z])=>[x,floor,z])}));
    grow(parts,plot,sample(trunk,11,0,23,32),sample(leaves,2,1,29,18),sample(fringe,3,14,30,30));
  }
  return remove.size ? quads.filter(q=>!remove.has(q)) : quads;
}

function grow({limb,crown},{x,z,floor,angle,scale},bark,leaf,light) {
  const s=Math.sin(angle), c=Math.cos(angle);
  const at=(u,h,v,r)=>[x+u*c-v*s,floor+scale*h,z+u*s+v*c,r];
  const pad=(u,h,v,a,b,d,colour,tilt)=>crown(...at(u,h,v).slice(0,3),a,b,d,colour,tilt);
  // A spreading foot, two long forks and a shorter bough facing the lane.
  limb([at(0,.01,0,.72),at(.16,1.04,.04,.56),at(-.12,2.87,.13,.47),
    at(.09,4.52,-.14,.38),at(.43,6.51,-.22,.25),at(-.28,8,.13,.09)],bark,8);
  for (const [u,v] of [[.98,.43],[-.87,.65],[-.28,-1.04],[.61,-.87],[-1.01,-.24]]) {
    limb([at(.16,1.1,.04,.28),at(u*.63,.34,v*.69,.21),at(u,.018,v,.052)],bark,6,.87);
  }
  for (const sign of [-1,1]) {
    const split=at(1.34*sign,5.02+.55*sign,-.38*sign,.25);
    limb([at(0,3.83+.56*sign,0,.32),split,at(1.69*sign,6.47+.31*sign,.21,.15),
      at(2.28*sign,6.99+.49*sign,.3,.06)],bark,6);
    limb([split,at(2.11*sign,5.42+.5*sign,-.77*sign,.12),
      at(2.28*sign,5.18+.46*sign,-1.06*sign,.043)],bark);
    pad(1.67*sign,6.65+.6*sign,.08,1.52,1.32,1.53,leaf,.25*sign);
    pad(2.31*sign,5.49+.53*sign,-1.04*sign,.97,.99,.86,leaf,.14*sign);
  }
  limb([at(.1,4.51,0,.29),at(-.36,5.1,1.2,.19),at(.09,6,1.95,.07)],bark,6);
  pad(.04,6.54,1.64,1.51,1.27,1.21,leaf,-.22);
  pad(.19,7.27,-1.28,1.76,1.42,1.39,leaf,.38);
  pad(-.29,8,.21,2.13,1.62,1.78,light,-.42);
  pad(.43,9.24,.12,1.29,.89,1.38,light,.12);
}

// On the low road the north side is a tall bank of trees, the south
// edge a four-block hedge with black gaps between the trunks. Let runners
// grow down from its lip. Keep the low points against the south wall.
export function runners({limb,crown,paint},bark,leaf) {
  const tips=paint(167,-4,307,3,7,28,30);
  if (!tips) return;
  for (const [x,z,width,drop,lean] of [
    [85,312,3.8,1.3,-1],[94,312,1.7,1.76,1],[103,308,2.1,1.32,-1],
    [112,308,2.53,1.6,1],[123,312,2.62,2.03,-1],[130,312,2.94,1.3,1],
    [139,310,1.54,1.72,-1],[152,306,3.49,1.14,1],[161,306,2.83,1.43,-1],
    [174,310,2.7,2.07,-1],[182,308,2.17,1.47,1],[191,308,3.76,1.91,-1],
    [203,308,3.24,2.32,1],
  ]) {
    if (!paint(x,-1,z)) continue;
    const vine=[[x-width*lean,.14,z+.18,.115],[x-width*.56*lean,.37,z-.35,.097],
      [x,.03,z-.43,.085],[x+width*.62*lean,.25,z-.24,.068],[x+width*lean,.09,z+.13,.066]];
    limb(vine,bark,6);
    for (let k=1; k<=3; k++) {
      const [u,h,v]=vine[k];
      const length=drop*(k===1?.64:k===2?1:.36);
      crown(u,h+.11,v,width*.45,.45,.67,leaf,.13*lean);
      limb([vine[k],[u+.21*lean,-.53,z-.34,.06],
        [u-.05*lean,-length,z-.14,.036]],leaf);
      crown(u+.19*lean,-.48,z-.32,.51,.37,.31,k===1?tips:leaf,-.12);
      if (length>1.18) crown(u,-length+.13,z-.13,.31,.28,.18,tips,.1);
    }
  }
}
