import { sample, workshop } from './workshop.mjs';
import { dial } from './clock-face.mjs';

// The garden has three groups of fixed art. Keep the original woods, fruit
// trees and terrain. Fit the tower either side of CE197's fall along x=31.
// Rebuild the crossed table pictures and the split blue crown only as full sets.
export function teaParty(grid, quads, picture, prepare) {
  if (grid.map.tileset_id !== 84 || grid.w !== 65 || grid.h !== 65 ||
      grid.tile(31,12,0)!==6520 || grid.tile(31,51,0)!==2848 ||
      !grid.anyPassable(31,13) || !grid.anyPassable(31,39)) return quads;
  const shop = workshop(quads, picture, prepare);
  const {paint} = shop;
  const palette = {
    brick:paint(61,3,26), dark:paint(59,12,1,13,22,18,31),
    stone:paint(55,12,19,15,16,19,21), gold:paint(47,8,27,7,0,14,32),
    ivory:paint(55,12,19,26,3,29,4), oak:paint(47,8,27,12,0,23,32),
    bark:paint(47,8,27,16,0,23,32), moss:paint(37,0,49,1,1,15,31),
    canopy:paint(37,0,49,11,1,30,29), shade:paint(37,0,49,1,4,13,23),
    fern:paint(45,8,1,15,1,23,31), leaf:paint(43,0,47,0,1,31,31),
    apple:paint(87,0,49,6,14,12,18), glass:paint(55,12,19,16,11,17,12),
  };
  if (Object.values(palette).some(p=>!p)) return quads;

  const remove = new Set();
  const free = quads.filter(q=>!q.solid && !q.detail && q.atlas===0);
  tree(grid,free,remove,shop,palette);
  table(grid,free,remove,shop,palette);
  tower(shop,palette);
  orchard(shop,palette);
  return quads.filter(q=>!remove.has(q));
}

function tree(grid,free,remove,{beam, post, lamp, turned, cutout},{bark, gold, dark, glass}) {
  if (grid.tile(31,20,2)!==730 || grid.anyPassable(31,20)) return;
  const group = free.filter(({c:[x,,z]})=>x>=58 && x<=68 && z>=40 && z<=44);
  const src = (x,y)=>group.find(q=>q.n[2]===1 && Math.abs(q.c[0]-x)<.02 && q.c[1]===y);
  const tiles = [src(61,5),src(63,5),src(63,7),src(63,9),src(65,7),src(63,1),src(61,1)];
  if (group.length!==82 || !tiles.every(Boolean)) return;
  for (const q of group) remove.add(q);
  const [sea,blue,ice,tip,shade,stem,fringe] = tiles;
  const trunk = sample(stem,8,4,14,21);
  turned(63,41,0,.92,[[.83,.57,trunk],[2.65,.45,trunk],[4.63,.69,trunk]]);
  // Exposed roots stay on the one blocked tile, not on the flower path.
  for (const s of [-1,1]) {
    beam([63,1.68,41],[63+s*.8,.15,41],.34,.83,trunk);
    beam([63,1.28,41],[63,.13,41+s*.83],.57,.32,bark);
    beam([63,2.4,41],[63+s*1.83,4.98,41],.59,.66,trunk);
    beam([63+s*1.55,4.61,41],[63+s*3.39,5.28,41],.36,.41,trunk);
    beam([63,2.85,41],[63,5.12,41+s*2.88],.47,.52,trunk);
    post(63+s*3,41,3.98,5.24,.045,.045,gold);
    lamp(63+s*3,3.07,41,dark,glass);
  }
  const leaves = [sample(shade,3,1,23,25),sample(blue),sample(sea),sample(ice),sample(tip,6,11,27,30)];
  // The VR mesh put separate, upright fragments of this crown in two rows.
  // Cluster its actual highlights around a shaded underside and leave gaps
  // below the side branches for the path to the tower.
  for (const [x,z,y,w,d,h,k] of [
    [63,41,4.18,3.65,4.13,3.12,0], [60.2,41,4.98,2.92,3.1,2.71,1],
    [65.6,41.45,4.83,3.31,3.51,2.53,1], [63.45,43.32,4.64,3.16,2.34,2.38,1],
    [62.6,38.48,4.91,3.57,2.21,2.08,0], [60.68,43.18,5.65,2.3,1.94,1.9,2],
    [66,39.12,5.43,2.16,2.15,2.32,2], [59.24,40.5,6.14,1.95,2.69,1.91,2],
    [66.9,41.53,6.08,1.82,2.25,2.13,2], [65.28,43.34,6.11,2.42,1.87,2.04,3],
    [63,41,6.1,4.71,5.44,2.94,2], [62.19,43.56,6.81,3.35,1.95,1.54,3],
    [60.78,39.15,6.67,2.65,2.12,1.71,2], [64.19,38.62,6.4,3.12,2.01,2.22,2],
    [60.72,41.43,7.44,2.89,3.21,1.59,3], [65.81,41,7.82,2.28,3.15,1.43,3],
    [62.45,40.41,8.52,3.5,3.54,1.37,3], [63.83,42.15,8.68,3.14,2.86,1.42,4],
    [63,40.95,9.71,2.86,2.54,.87,4],
  ]) post(x,z,y,y+h,w,d,leaves[k]);
  // Keep the transparent silhouette of the blossom at the edges.
  for (const [dx,dz] of [[0,1],[0,-1],[1,0],[-1,0]]) {
    const sprig = (across,out,y,w,h,uv) => cutout([63+dx*out+dz*across,y,41+dz*out-dx*across],
      [dz,0,-dx],[0,1,0],[dx,0,dz],w,h,uv);
    sprig(0,1.44,9.43,2.4,1.6,sample(tip));
    sprig(-1.04,2.14,3.8,1.71,.76,sample(fringe,0,0,30,12));
    sprig(1.05,2.17,3.97,1.94,.76,sample(fringe,0,0,30,12));
  }
}

function table(grid,free,remove,{post,beam,face,turned,cutout},p) {
  // The chairs are already blocked. The twenty changing place settings
  // (events 3..23) have not been added yet and must stay on the white cloth.
  const places = free.filter(({c:[x,,z]})=>x>=47 && x<=79 && z>=47 && z<=55);
  const art = new Map(places.filter(q=>q.n[2]===1 && q.c[1]<3).map(q=>[[q.c[0],q.c[2]].join(),q]));
  const at = (x,z)=>art.get([x,z].join());
  const seats = [53,57,61,65,69,73].flatMap(x=>[[x,47,0,-1],[x,55,0,1]]);
  seats.push([47,51,-1,0],[79,51,1,0]);
  const settings = [[49,49],[51,49],[57,49],[65,49],[69,49],[71,49],[73,49],[75,49],[77,49],
    [55,51],[59,51],[63,51],[67,51],[73,51],[75,51],[77,51],[53,53],[61,53],[73,53],[77,53]];
  if (places.length!==70 || grid.tile(24,24,2)!==936 || grid.tile(35,24,2)!==452 ||
      grid.tile(28,23,2)!==483 || grid.tile(38,26,2)!==918 ||
      seats.some(([x,z])=>!at(x,z) || grid.anyPassable((x-1)/2,(z-1)/2)) ||
      settings.some(([x,z])=>!at(x,z))) return;
  for (const q of places) remove.add(q);
  const {oak, dark, gold, apple, glass} = p;
  const linen = sample(at(49,49),10,13,16,19), silver = sample(at(49,49),6,14,9,21);
  const chocolate = sample(at(63,51),12,16,16,20), cream = sample(at(67,51),13,6,16,9);

  for (const [x,z,dx,dz] of seats) {
    // Broad upholstered back, narrow arms and four inset legs. Scoop the two
    // occupied backs below the faces of the Hare and Hatter when seen from e25.
    const short = z===47 && (x===53 || x===57);
    const cushion = sample(at(x,z),10,7,22,16);
    const brass = dx ? gold : sample(at(x,z),11,1,20,3);
    const scale=short ? .57 : 1;
    const leg = (u,v,lo,hi,w,d,c)=>post(x+u*dz+v*dx,z+v*dz-u*dx,lo*scale,hi*scale,dx?d:w,dx?w:d,c);
    for (const side of [-1,1]) {
      for (const end of [-1,1]) leg(side*.57,end*.52,0,.79,.11,.11,oak);
      leg(side*.62,.018,.77,.89,.16,1.34,brass);
      leg(side*.62,.018,.89,.94,.13,1.31,cushion);
    }
    leg(0,0,.38,.48,1.32,1.29,oak);
    leg(0,0,.48,.67,1.21,1.22,cushion);
    const top=short ? 1.06 : 1.64;
    leg(0,.61,.41,top-.12,1.28,.19,brass);
    leg(0,.61,.64,top-.16,1.15,.22,cushion);
    leg(0,.61,top-.16,top,.97,.2,brass);
    // Keep the original painted upholstery and the highlights on the rails.
    for (const s of [-1,1]) {
      const centre=[x+s*dx*.127+dx*.61,.66*scale,z+s*dz*.127+dz*.61];
      cutout(centre,[dz*s,0,-dx*s],[0,1,0],[dx*s,0,dz*s],
        1.32,(top-.66)*scale,sample(at(x,z),1,0,31,23));
    }
  }

  // Set the painted dishes down on real china. No plate stands on its edge.
  function plate(x,z,y,r) {
    turned(x,z,y,.76*r,[[y+.06,r,silver],[y+.1,r,linen]],linen);
  }
  for (const [x,z] of [[65,49],[69,49],[73,49],[75,49],[55,51],[59,51],[63,51],[67,51]]) {
    const cake = z===51 && (x===63 || x===67);
    const r = x===55 ? .49 : .74;
    plate(x,z,1,r);
    if (cake) turned(x,z,1.1,.52,[[1.25,.52,chocolate],[1.32,.52,cream],
      [1.46,.52,chocolate],[1.54,.5,x===67?cream:chocolate]],cream);
    const h=cake?1.55:1.115, w=cake?1.12:r*2;
    const rect=x===55?sample(at(x,z),9,12,29,28):sample(at(x,z),1,5,31,28);
    cutout([x,h,z+w/2],[1,0,0],[0,0,-1],[0,1,0],w,w,rect);
  }
  for (let n=0; n<4; n++) plate(49,49,1+n*.104,.67);
  for (const x of [53,61,73]) {
    plate(x,53,1,.49);
    for (const side of [-1,1]) post(x+side*.6,53,1.01,1.047,.074,.82,silver);
  }
  // Two tilted globes, wine and the balance.
  for (const x of [57,75]) {
    const z=x===57?49:51, metal=x===57?dark:gold;
    turned(x,z,1,.36,[[1.09,.29,metal],[1.18,.076,gold],[1.41,.076,gold],
      [1.62,.45,metal],[1.92,.45,metal],[2.16,.19,metal]],gold);
    beam([x-.52,1.29,z],[x+.48,2.25,z],.081,.081,gold);
  }
  for (const [x,z] of [[77,49],[73,51],[77,51],[77,53]]) {
    for (const s of [-1,1]) {
      const h=s>0?1.75:1.52;
      turned(x+s*.29,z+s*.14,1,.169,[[h-.26,.169,s>0?apple:dark],
        [h-.19,.063,dark],[h,.063,dark],[h+.054,.073,gold]],gold);
    }
  }
  post(51,49,1,2.04,.086,.086,oak);
  post(51,49,1,1.094,.56,.45,gold);
  beam([50.4,1.9,49],[51.6,1.9,49],.059,.063,gold);
  for (const x of [50.45,51.55]) {
    post(x,49,1.59,1.9,.024,.024,oak);
    turned(x,49,1.49,.072,[[1.59,.23,gold]],dark);
  }
  // Five flames sit over the two source tiles of the candelabrum.
  turned(71,49,1,.48,[[1.09,.48,gold],[1.22,.13,oak],[1.81,.1,gold],
    [1.96,.29,gold],[2.12,.069,oak]],gold);
  for (let i=-2; i<=2; i++) {
    const x=71+i*.385, y=i?2.36-Math.abs(i)*.12:2.81;
    if (i) beam([71,1.88,49],[x,y-.16,49],.068,.082,gold);
    post(x,49,i?y-.16:2.08,y,.083,.086,gold);
    post(x,49,y,y+.081,.26,.26,oak);
    post(x,49,y+.081,y+.45,.127,.127,cream);
    for (const s of [-1,1]) face([x,y+.45,49+s*.04],[s,0,0],[0,1,0],[0,0,s],.092,.18,glass,true);
  }
  for (const z of [47.98,54.02]) for (let x=48; x<78; x+=6)
    beam([x,.32,z],[x+6,.32,z],.037,.04,gold);
}

function tower(shop,p) {
  const {post,beam,turned,lamp,face} = shop;
  const {brick,dark,stone,gold,glass,ivory} = p;
  // In CE197 the player moves down the existing roof (12 blocks above
  // the garden). Bridge over it and leave the centre three blocks open.
  for (const sign of [-1,1]) {
    const x=63+sign*5;
    post(x,21,12,16,6.91,8,brick);
    beam([x-sign*2,12.4,24.5],[x-sign*3.1,15.7,24.5],.64,.52,stone);
  }
  for (const bottom of [15.6,23.5]) {
    for (const x of [57.4,63,68.6]) post(x,21,bottom,bottom+7.9,5.6,8,brick);
  }
  post(63,24.98,17.92,29.52,11.6,.24,dark);
  for (const y of [15.7,30.42,31.42]) {
    post(63,21,y,y+.22,16.9,8.55,stone);
    post(63,21,y+.22,y+.35,16.63,8.43,gold);
  }
  // An eight-sided slate roof with a bronze collar and a slender finial.
  function spire(x,z,y,r,h) {
    turned(x,z,y,r,[[y+.31,r+.25,stone],[y+.54,r+.25,gold],
      [y+h*.35,r*.61,dark],[y+h*.42,r*.52,brick],[y+h,.19,dark]],gold);
    post(x,z,y+h-.08,y+h+1.6,.142,.142,gold);
    post(x,z,y+h+.42,y+h+.81,.42,.42,ivory);
  }
  spire(63,21,31.56,6.54,8.45);
  dial(shop,p,63,23.72,25.49,5.32);
  for (const s of [-1,1]) {
    // Tall jambs frame the actual gate sprite, including its opening frames.
    const j=63+s*2.67;
    post(j,26.24,0,6.32,.32,.52,stone);
    for (const y of [.23,4.14,5.2]) post(j,26.25,y,y+.25,.52,.56,gold);
    beam([j,5.39,26.21],[63+s*1.93,6.98,26.21],.36,.41,stone);
    beam([63+s*2,6.89,26.21],[63,8.73,26.21],.36,.41,stone);
    beam([63+s*2.53,4.38,26.11],[63+s*2.53,6.03,26.11],.119,.6,gold);
    beam([63+s*2.53,5.97,26.11],[63,8.43,26.11],.119,.6,gold);
    beam([63+s*4,2.38,28.28],[63+s*3.41,2.38,28.28],.17,.76,dark);
    lamp(63+s*3.55,2.48,28.35,dark,glass);
    const x=63+s*8.15, z=22.3, h=s===1?29.76:26.15;
    for (const y of [10.01,18.42]) post(x,z,y,y===10.01?18.42:h,4.2,5.41,brick);
    for (const y of [12,16.1,h-4,h-.62]) {
      post(x,z,y,y+.31,4.65,5.77,stone);
      post(x,z,y+.31,y+.4,4.78,5.85,dark);
    }
    for (const dx of [-1.76,1.76]) post(x+dx,25.05,12,h,.32,.48,stone);
    for (const dx of [-.68,.68]) for (const y of [12.93,17.18,h-3.34]) {
      post(x+dx,25.11,y,y+1.72,.74,.15,dark);
      for (const side of [-1,1])
        beam([x+dx+side*.4,y+1.66,25.19],[x+dx,y+2.32,25.19],.105,.19,stone);
      post(x+dx,25.23,y-.05,y+.08,.99,.3,stone);
      if ((s<0)===(dx<0) && y!==17.18)
        face([x+dx,y+.19,25.2],[1,0,0],[0,1,0],[0,0,1],.35,1.41,glass,true);
    }
    spire(x,z,h-.28,3.8,s<0?9.49:8.83);
  }
  post(63,26.43,8.27,8.91,.54,.32,gold);
}

function orchard({beam,post,lamp,turned,face},{oak,bark,moss,fern,leaf,canopy,shade,apple,dark,glass,stone}) {
  function fruit(x,z,y,length) {
    post(x,z,y-length,y,.043,.043,bark);
    turned(x,z,y-length-.29,.045,[[y-length-.16,.19,apple],[y-length,.1,apple]],bark);
  }
  // Rounded clumps, heavy on the underside. Keep the highest leaves
  // lighter than the ones over the table so the profiles read at night.
  function crown(x,z,y,r,h,colour=moss) {
    turned(x,z,y,.018,[[y+h*.29,r,shade],[y+h*.76,.91*r,colour],
      [y+h,.63*r,canopy]],canopy);
  }
  // Dipping boughs over the approach, with room beneath the low branch for
  // a jump. The last arch opens out onto the bonfire's ring of flowers.
  for (const [z,y,s] of [[125,5.1,-1],[119,4.7,1],[111,5.32,1],
    [105,4.48,-1],[98,4.79,1],[89,5.52,-1],[82,4.77,1]]) {
    for (const k of [-1,1]) {
      const x=63+k;
      beam([x,2.4,z],[x-k*.36,y-.48,z],.26,.49,bark);
      beam([x-k*.36,y-.48,z],[63-k*.11,y,z],.28,.41,oak);
      beam([x-k*.24,y-.86,z],[x-k*.24,y+.28,z+k*1.65],.21,.17,oak);
      post(x-k*.13,z,y-.42,y+.44,.89,2.78,moss);
      post(x-k*.24,z+k*1.63,y-.29,y+.41,.8,1.14,fern);
      post(x-k*.09,z-k*2.7,y-.83,y+.37,.38,1.98,moss);
      beam([x-k*.052,.13,z-.96],[x-k*.08,1.4,z],.22,.31,bark);
      beam([x-k*.052,.11,z+1.12],[x-k*.08,.84,z],.26,.24,oak);
      post(x-k*.079,z-k*1.91,.013,.32,.27,1.08,moss);
    }
    post(63,z,y,y+.64,1.54,1.68,moss);
    if (z===119 || z===98 || z===82) {
      post(63+s*.38,z+.34,y-.72,y-.09,.06,.06,bark);
      lamp(63+s*.38,y-1.6,z+.34,dark,glass);
    } else fruit(63+s*.38,z+.34,y,.6);
  }
  // Dark foliage fills the void tiles on the last stretch of the path.
  for (const s of [-1,1]) {
    const x=63+5*s;
    for (const z of [29,31,33]) for (let y=.21; y<6; y+=2)
      face([x-s*.018,y,z],[0,0,s],[0,1,0],[-s,0,0],2,2,fern);
    for (const y of [.24,.46]) beam([x,y,28],[x,y,34],.37,.19,stone);
    for (const z of [28.26,30.97,33.72]) {
      post(x-s*.14,z,.49,5.63,.37,.31,bark);
      for (const d of [-1,1])
        beam([x-s*.16,3.41,z],[x-s*.16,5.88,z+d*1.41],.41,.2,oak);
      post(x-s*.19,z,.55,.92,.6,.54,stone);
      post(x-s*.19,z,3.25,3.49,.56,.47,stone);
    }
  }
  // Coordinates follow individual breaks in the wall. Keep the two narrow
  // lanes beside the tea table and the Cheshire cat's perch clear.
  for (const [x,z,s,h,reach] of [
    [58,31,1,7,2.25],[68,29,-1,7.8,1.98],[56,35,1,8.7,2.6],[70,35,-1,6.6,3.8],
    [52,37,1,5.6,3.1],[72,37,-1,9.3,3.86],[50,39,1,8.9,3.8],[74,39,-1,5.3,3],
    [46,41,1,5.8,3],[78,41,-1,7.8,4.2],[42,45,1,7.9,4.4],[84,43,-1,6.4,3.3],
    [38,47,1,5.1,2.9],[88,47,-1,8.35,3.77],[36,51,1,7.68,3.5],[90,53,-1,5.4,3.1],
    [38,57,1,5.61,3.8],[88,59,-1,7.9,3.62],[40,63,1,7.6,4.51],[86,63,-1,5.87,2.7],
    [42,67,1,6.1,3.16],[84,67,-1,7.7,2.45],[46,71,1,7.35,2.88],[80,71,-1,5.2,2.17],
    [52,75,1,7.7,3.7],[74,75,-1,7.88,3.53],[58,77,1,6.58,4.7],[68,77,-1,7.29,4.8],
  ]) {
    const end=x+s*reach;
    post(x,z,.1,h+.49,.36,.83,bark);
    beam([x,h-2.61,z],[x+s*1.41,h-.46,z],.49,.54,bark);
    beam([x+s*1.31,h-.61,z],[end,h,z],.28,.38,oak);
    beam([x,h-.58,z],[x,h+1.68,z+s*1.72],.37,.35,oak);
    crown(x+s*.43,z,h-.32,1.99,2.4);
    crown(x+s*.52,z+s*1.29,h+1.34,1.73,1.68,canopy);
    crown(end-s*.54,z-.12,h-.18,1.65,2.06,canopy);
    // Break the line of hard wall corners behind the branches.
    const veil=Math.max(6.96,h-.53);
    crown(x+s*.1,z-s*.98,veil,1.47,2.09);
    beam([x+s*.2,veil+.26,z-s*.94],[x+s*.2,veil-1.76,z-s*1.27],.51,.49,moss);
    if (h>7) {
      fruit(end-s*.13,z+.3,h,1.29);
      post(end+s*.54,z-.75,h+.41,h+1.19,1.21,.95,leaf);
      post(x+s*.22,z-s*1.56,h-2.37,h+.17,.52,.62,fern);
    } else post(x+s*.37,z+1.63,h-1.14,h+.88,.37,1.1,moss);
  }
  // Crooked upper silhouettes behind the low wall, on the far side of the
  // planted fruit trees. Keep the centre open around the blue blossoms.
  for (const [x,z,s,h] of [[43,37,1,17],[35,48,-1,12],[36,62,1,14.4],[44,73,1,15],
    [75,34,1,14.4],[83,39,-1,18],[91,52,-1,14.7],[84,69,1,13],[71,79,-1,16]]) {
    beam([x,7.89,z],[x+s*1.4,h-4.3,z],1.29,1.14,bark);
    beam([x+s*1.4,h-4.31,z],[x-s*.89,h-1.6,z],.89,.8,dark);
    beam([x-s*.89,h-1.77,z],[x+s*.2,h+.65,z],.53,.61,bark);
    beam([x+s*.51,h-3.54,z],[x+s*4.86,h-1.41,z],.37,.47,bark);
    beam([x+s*3.47,h-2.18,z],[x+s*3.12,h+.25,z],.23,.29,dark);
    crown(x+s*4,z,h-2,2.22,2.02);
    crown(x+s*3.05,z+.33,h-.76,1.58,1.74,canopy);
    crown(x-s*1.41,z,h-.7,2.53,2.39);
    crown(x-s*.32,z-1.26,h+.81,1.91,1.86,canopy);
    crown(x-s*2.54,z+.35,h+.4,1.89,1.81,canopy);
    fruit(x+s*5.25,z+.51,h-1.76,1.32);
  }
}
