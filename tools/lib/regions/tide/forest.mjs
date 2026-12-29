import { workshop, sample } from '../../workshop.mjs';
import { wood } from './wood.mjs';
import { cage } from './cage.mjs';
import { veranda } from './veranda.mjs';
import { remains } from './remains.mjs';
import { orchard, orchardEdge } from './orchard.mjs';
import { glade, runners, sunflowers } from './glade.mjs';
import { arches } from './arches.mjs';
import { descent, vines } from './descent.mjs';

// Each anchor sits on a particular wall of the VR mesh. The fourth coordinate
// is the inward direction towards the trail. Keep the low roots at the edge.
function verge({limb, crown}, bark, leaves, x, y, z, dx, dz, height, reach, bend) {
  const at = (u,h,d,r) => [x+dz*u+dx*d, y+h, z-dx*u+dz*d, r];
  const lean = bend*.28;
  limb([at(0,.01,-.08,.46),at(-lean,.87,.03,.35),at(lean,3,.04,.32),
    at(0,height+.35,.1,.24)], bark, 6);
  for (const sign of [-1,1]) {
    limb([at(-lean,.85,.08,.28),at(sign*.58,.24,.19,.15),
      at(sign*1.12,.04,.30,.065)], bark, 4, .82);
  }
  const fork = at(bend*.55,height-.48,reach*.63,.17);
  const tip = at(bend,height+.12,reach,.07);
  limb([at(lean,3,.04,.3),fork,tip], bark, 6);
  const back = at(-bend*.86,height+.12,.49,.09);
  limb([at(0,height-.92,.04,.23),back], bark);
  // Overlapping leaf pads break the straight, evenly spaced wall edge.
  const skirt = at(bend*.1,height+.04,reach*.69,.09);
  limb([fork,skirt,at(-bend*.47,height-.35,reach*.91,.032)],bark);
  crown(...tip.slice(0,3),.67+reach*.22,.47+reach*.12,1.07,leaves,lean);
  crown(...back.slice(0,3),1.43,1.02,1.49,leaves,-lean);
  crown(...skirt.slice(0,3),1.14,.56,1.23,leaves,-lean*.48);
  if (height>5.6)
    crown(...at(-bend*.36,height+.84,.73,0).slice(0,3),1.26,.86,1.3,leaves,.12);
}

// The blue strands at (10..13,19) were split into three crossed billboards.
// Follow the original sag across the path, with pendant seeds on thin stems.
function garland(quads, {limb,crown}, {paint,post,face}, grid) {
  const strand = quads.filter(q => !q.solid && !q.detail && q.atlas===0 &&
    ((q.c[0]===25 && q.c[2]===39 && Math.abs(q.c[1]-.94)<.02) ||
     ((q.c[0]===23 || q.c[0]===27) && q.c[2]===41 && q.c[1]===3)));
  if (strand.length!==6) return quads;
  const source = strand.find(q => q.c[0]===23);
  const vine = sample(source,12,19,17,22);
  const bead = sample(strand.find(q => q.c[0]===27),24,25,29,29);
  const leaves = paint(19,12,39,12,4,30,28);
  if (!leaves) return quads;
  const knots = [[19.94,5.1,39.6,.1],[22,4.49,39.08,.085],[24,4.27,39,.065],
    [26,4.71,39.18,.08],[28.06,5.5,39.52,.12]];
  limb(knots,vine);
  for (const [i,length] of [[0,1.33],[1,.48],[2,.84],[3,.36],[4,1.08],[5,.51],[6,.89]]) {
    const [x0,h0,z0] = knots[Math.floor(i/2)];
    const [x1,h1,z1] = knots[Math.floor(i/2)+1];
    const t=i%2 ? .77 : .38;
    const x=x0+(x1-x0)*t, h=h0+(h1-h0)*t, z=z0+(z1-z0)*t;
    post(x,z,h-length,h,.043,.043,vine);
    crown(x,h,z,.29,.12,.19,leaves,.09);
    for (const s of [-1,1]) {
      face([x,h-length-.11,z+s*.1],[s,0,0],[0,1,0],[0,0,s],.2,.23,bead,true);
      face([x+s*.1,h-length-.11,z],[0,0,-s],[0,1,0],[s,0,0],.2,.23,bead,true);
    }
    post(x,z,h-length-.13,h-length-.11,.2,.2,bead);
  }
  const tail = quads.filter(q=>!q.solid && !q.detail && q.atlas===0 &&
    q.c[0]===21 && q.c[2]===43 && [3,5].includes(q.c[1]));
  if (grid.tile(10,20,2)===400 && tail.length===4) {
    strand.push(...tail);
    limb([knots[0],[20.82,4.27,41.08,.075],[20.52,4.19,42.85,.052]],vine);
    for (const z of [41.09,42.33]) {
      const x=z<42?20.81:20.61;
      post(x,z,3.74,4.29,.06,.06,vine);
      crown(x,3.72,z,.135,.13,.13,bead);
    }
  }
  return quads.filter(q => !strand.includes(q));
}

// The pear tree occupies the same six closed cells as the hedge. In the
// VR mesh the tree painting is repeated on both sides of a ten-block cube.
// Keep a two-block plinth at the front and match the hedge behind it.
function pearTree(grid, quads, prepare, {limb,crown}, {paint,turned}) {
  if (grid.tile(20,12,2)!==485 || grid.tile(22,12,2)!==487) return quads;
  for (const x of [20,21,22]) for (const z of [12,13])
    if (grid.anyPassable(x,z)) return quads;
  const hedge = quads.find(q => q.solid && q.atlas===0 && q.c[0]===43 && q.c[1]===1 && q.c[2]===24);
  const wood = paint(43,3,24,12,8,19,26);
  const leaf = paint(43,1,24,2,2,30,18);
  const red = paint(45,5,24,23,9,28,13);
  const green = paint(45,5,24,10,6,13,9);
  if (!hedge || !wood || !leaf || !red || !green) return quads;
  const tree = quads.filter(q => {
    const [x,y,z] = q.c;
    return q.solid && q.atlas===0 && x>=40 && x<=46 && z>=24 && z<=28 && y>0;
  });
  const tops = tree.filter(q => q.n[1]===1);
  if (tops.length!==6 || !tops.every(q => q.c[1]===10)) return quads;
  const cut = new Set(tree);
  for (const q of tree) {
    const [,y,z] = q.c;
    if (q.n[1]===1) {
      const height=z===25?2:4;
      quads.push(prepare({...q, uv:hedge.uv, p:q.p.map(([x,,z])=>[x,height,z])}));
    } else if (y<=(z>=27?4:2)) {
      if (y===1) cut.delete(q);
      else quads.push(prepare({...q, uv:hedge.uv}));
    }
    if (z===24 && y===1)
      quads.push(prepare({...q, p:q.p.map(([x,y,z])=>[x,y+2,z+2])}));
  }
  limb([[43.2,1.92,25,.86],[42.64,3.21,24.76,.66],[42.12,4.12,24.93,.55],
    [43.88,5.91,25.24,.39],[44.31,7.16,25,.25],[43.5,8.52,25.6,.085]],wood,8);
  for (const [x,z,r] of [[40.11,24.16,.09],[41.14,25.39,.14],[43.6,23.91,.12],[45.83,25.59,.06]])
    limb([[42.96,2.96,24.9,.46],[(43+x)/2,2.29,(25+z)/2,.29],[x,2.04,z,r]],wood,6,.86);
  limb([[44,6.42,25.05,.34],[42.78,7.52,25.07,.25],[41.16,7.68,24.6,.19],
    [39.76,7.08,24.22,.11],[39.22,6.4,24.19,.03]],wood,6);
  limb([[44.1,6.59,25.05,.25],[45.42,6.04,24.72,.17],[46.65,6.66,24.17,.06]],wood,6);
  limb([[43.59,8.41,25.57,.14],[42.42,8.6,25.32,.08],[41.86,8.28,25.25,.04]],wood);
  for (const [x,y,z,h,colour] of [[39.8,7.09,24.22,1.24,red],[40.6,7.45,24.43,1,green],
      [42.55,7.53,25.05,.65,green],[45.38,6.09,24.72,.73,red],[46.16,6.38,24.33,.75,green]]) {
    limb([[x,y,z,.04],[x,y-h,z,.028]],leaf);
    crown(x-.14,y-.12,z,.21,.08,.115,leaf,.08);
    turned(x,z,y-h-.46,.1,[[y-h-.31,.23,colour],[y-h-.15,.19,colour],
      [y-h,.065,colour]],colour);
  }
  return quads.filter(q => !cut.has(q));
}

export function forest(mapId, grid, quads, picture, prepare) {
  const shop = workshop(quads,picture,prepare);
  const {paint} = shop;
  const parts = wood(quads,prepare);
  if (mapId===45 && grid.w===40 && grid.h===50 && grid.tile(35,44,0)===8056) {
    const bark = paint(69,3,90,8,1,21,31);
    const leaves = paint(69,8,95,1,2,31,13);
    if (!bark || !leaves) return quads;
    // The railway cut narrows to two cells at the east transfer.
    for (const [x,z,d,h,r,b] of [[75,90,1,5.8,1.52,-1],[71,94,-1,5.1,1.67,1],
        [67,88,1,6.2,2.4,1],[63,94,-1,5.7,2.32,-1],[59,86,1,6.34,2.75,1],
        [55,94,-1,4.9,1.9,-1],[51,86,1,5.4,2.12,-1],[47,92,-1,6.3,1.92,1]])
      verge(parts,bark,leaves,x,0,z,0,d,h,r,b);
    return arches(grid,quads,prepare,shop);
  }
  if (mapId===44 && grid.w===30 && grid.h===25 && grid.tile(10,19,2)===392) {
    const bark = paint(3,3,6,12,1,21,31);
    const leaves = paint(19,12,39,12,4,30,28);
    if (!bark || !leaves) return quads;
    for (const [z,d,h,r,b] of [[45,-1,6.2,2.8,1],[43,1,5.6,2.38,-1],
        [39,-1,5.5,1.63,-1],[39,1,5.1,1.77,1],[35,-1,6.15,3.8,1],[33,1,5.8,2.83,-1]])
      verge(parts,bark,leaves,d===1?20:28,0,z,d,0,h,r,b);
    orchardEdge(grid,parts,bark,leaves);
    mirrorRecess(grid,quads,picture,prepare);
    const grove = orchard(grid,quads,picture,prepare,{...parts,...shop});
    const pear = pearTree(grid,grove,prepare,wood(grove,prepare),workshop(grove,picture,prepare));
    return garland(pear,wood(pear,prepare),workshop(pear,picture,prepare),grid);
  }
  if (mapId===161 && grid.w===140 && grid.h===170 && grid.tile(69,3,0)===6004) {
    const bark = paint(3,-1,292,11,2,22,30);
    const leaves = paint(139,24,7,1,1,31,11);
    if (!bark || !leaves) return quads;
    // Two entrances from 44, high on the northern ridge.
    for (const [x,z,dx,dz,h,r,b] of [[238,3,1,0,5.8,2.91,1],[246,5,-1,0,5.1,2.49,-1],
        [238,9,1,0,5.17,2.4,-1],[246,11,-1,0,6.25,3,1],[246,17,-1,0,5.5,2.15,1],
        [141,4,0,1,5.08,1.29,-1],[137,6,0,-1,5.4,1.1,1],[134,5,1,0,5.9,1.16,-1]])
      verge(parts,bark,leaves,x,20,z,dx,dz,h,r,b);
    // The low path turns into the same yellow grass as the Hanover cutting.
    for (const [x,z,d,h,r,b] of [[3,292,1,5.41,1.87,-1],[5,300,-1,6.4,2.7,1],
        [9,292,1,6,2.48,1],[13,296,1,5.27,2.41,-1],[15,304,-1,5.06,2.58,1],
        [19,296,1,6.8,3.6,1],[25,296,1,5.77,2.83,-1]])
      verge(parts,bark,leaves,x,-4,z,0,d,h,r,b);
    // The yellow path passes under the high trees to the north. Between
    // the two openings it narrows to just one tile at (53,153).
    for (const [x,z,d,h,r,b] of [[73,290,1,6.8,3.8,1],[83,300,1,5.6,2.77,-1],
        [93,312,-1,5.1,2.61,1],[99,306,1,6,2.08,-1],[107,308,-1,5.4,1.63,-1],
        [117,304,1,6.4,3.37,1],[127,312,-1,5.9,2.12,-1],[137,298,1,5.3,3.84,1],
        [145,308,-1,6.2,3.61,-1],[157,300,1,7,3.78,1],[167,308,-1,5.63,2.55,-1],
        [173,302,1,6.35,3.33,-1],[185,308,-1,5.28,1.71,1],[197,302,1,6.4,3.11,-1],
        [211,304,-1,5.2,3.85,-1],[215,300,-1,5.93,2.51,1]]) {
      if (paint(x,-3,z) && paint(x,-1,z))
        verge(parts,bark,leaves,x,-4,z,0,d,h,r,b);
    }
    // The hedge is four blocks above the sunflower bed. Root the forks
    // on its flat lip, keeping the western turn and the gap to e27 open.
    for (const [x,z,id,dx,dz,h,r,b] of [
      [54,128,6004,0,-1,5.3,2.4,-1],[57,132,6008,1,0,6.6,3.8,1],
      [68,133,6004,0,-1,5.1,2.9,-1],[71,128,6000,-1,0,7.2,3.7,1],
      [72,126,6000,-1,0,5.4,1.9,-1],
    ]) {
      if (grid.tile(x,z,0)===id && paint(2*x+1,2,2*z+1))
        verge(parts,bark,leaves,2*x+1,2,2*z+1,dx,dz,h,r,b);
    }
    runners({...shop,...parts},bark,leaves);
    vines(grid,quads,prepare,parts,bark,leaves);
    const trees=glade(grid,quads,prepare,parts);
    const grove=sunflowers(grid,trees,wood(trees,prepare),prepare);
    return descent(grid,grove,picture,prepare,shop);
  }
  if (mapId===162 && grid.w===30 && grid.h===30 && grid.tile(25,23,0)===6004) {
    const bark = paint(3,3,46,12,1,20,30);
    const leaves = paint(51,8,47,1,1,31,11);
    if (!bark || !leaves) return quads;
    for (const [x,z,d,h,r,b] of [[3,46,1,5.8,2,1],[7,52,-1,5.3,2.4,-1],
        [8.75,46,1,6.2,2.8,-1],[13,52,-1,5,1.9,1]])
      verge(parts,bark,leaves,x,0,z,0,d,h,r,b);
    const yard = veranda(grid,quads,picture,prepare,{...shop,...parts});
    const clearing = cage(grid,yard,picture,prepare,{...workshop(yard,picture,prepare),...wood(yard,prepare)});
    return remains(grid,clearing,prepare,wood(clearing,prepare),workshop(clearing,picture,prepare));
  }
  return quads;
}

// e21 sends the player through the glass and one cell north before
// fading to 65. A solid trunk at eye level damaged the player during
// that forced step. Leave the top and the painted front intact. The
// exit ends at the closed cell (24,1), backed by the solid north bank.
export function mirrorRecess(grid,quads,picture,prepare) {
  const e=grid.map?.events?.get(21);
  if (e?.x!==24 || e.y!==2 || e.pages[0]?.trigger!==1 ||
      grid.tile(24,2,2)!==68 || grid.tile(24,1,2)!==60 ||
      grid.anyPassable(24,2) || grid.anyPassable(24,1) || !grid.anyPassable(24,3)) return;
  const {paint}=workshop(quads,picture,prepare);
  const ground=paint(49,0,7), bark=paint(3,3,6);
  if (!ground || !bark || !paint(49,6,3) || !paint(49,6,5)) return;
  const patch=(...args)=>quads.push(prepare({...picture(...args,0),solid:true}));
  for (const z of [2,4]) {
    patch([49,0,z+2],[1,0,0],[0,0,-1],[0,1,0],2,2,ground);
    patch([49,4,z],[1,0,0],[0,0,1],[0,-1,0],2,2,bark);
    for (const y of [0,2]) for (const s of [-1,1])
      patch([49-s,y,z+1],[0,0,-s],[0,1,0],[s,0,0],2,2,bark);
  }
  for (const y of [0,2]) patch([49,y,2],[1,0,0],[0,1,0],[0,0,1],2,2,bark);
}
