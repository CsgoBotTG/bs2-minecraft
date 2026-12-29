import { wood } from './wood.mjs';
import { forest } from './forest.mjs';
import { sample, workshop } from '../../workshop.mjs';
import { dial } from '../../clock-face.mjs';

export function queensland(mapId, grid, quads, picture, prepare) {
  if (mapId === 44 || mapId === 161 || mapId === 162) return forest(mapId, grid, quads, picture, prepare);
  if (mapId === 45) quads = forest(mapId, grid, quads, picture, prepare);
  if (mapId === 45) return hanover(grid, quads, picture, prepare);
  if (mapId === 46) return crossing(grid, quads, picture, prepare);
  if (mapId === 57) return fairground(grid, quads, picture, prepare);
  if (mapId === 60) return prison(grid,quads,picture,prepare);
  if (mapId === 163) return carriage(grid, quads, picture, prepare);
  if (mapId === 164) return cliff(grid, quads, picture, prepare);
  if (mapId === 165) return chessHall(grid,quads,picture,prepare);
  if (mapId === 167) return theatre(grid,quads,picture,prepare);
  if (mapId === 168) return gallery(grid,quads,picture,prepare);
  if (mapId === 169) return drawingRoom(grid,quads,picture,prepare);
  if (mapId === 170) return throneRoom(grid,quads,picture,prepare);
  if (mapId === 173 || mapId === 274) return smallStage(mapId,grid,quads,picture,prepare);
  if (mapId === 174) return circus(grid,quads,picture,prepare);
  if (mapId === 177) return clownAlley(grid,quads,picture,prepare);
  if (mapId === 260 || mapId === 275) return moat(mapId,grid,quads,picture,prepare);
  if (mapId === 276) return hauntedRoom(grid,quads,picture,prepare);
  if (mapId === 277 || mapId === 279) return passage(mapId,grid,quads,picture,prepare);
  return quads;
}

// The station's railings and the green seats on the train were read as
// buildings. Return their blocked footprint to floor level. MapBuilder keeps
// the cells closed from the original passability, even between the uprights.
function lower(quads, grid, cells, floor, wall, picture, prepare) {
  const columns = new Map(), tops = new Map();
  for (const q of quads) if (q.solid && q.atlas === 0 && q.n[1] === 1)
    tops.set(q.c[0]+','+q.c[2], q.c[1]);
  for (const [x,z,height] of cells) {
    const key = (2*x+1)+','+(2*z+1);
    if (grid.anyPassable(x,z) || tops.get(key) !== height) return null;
    columns.set(key,height);
  }
  const out = quads.filter(q => {
    if (!q.solid || q.atlas !== 0) return true;
    const [x,y,z] = q.c;
    return !(y>0 && y<=columns.get((x-q.n[0])+','+(z-q.n[2])));
  });
  for (const [cx,cz,height] of cells) {
    const x=2*cx+1, z=2*cz+1;
    const patch = (...args) => out.push(prepare({...picture(...args,0),solid:true}));
    patch([x,0,z+1],[1,0,0],[0,0,-1],[0,1,0],2,2,floor);
    for (const [dx,dz] of [[1,0],[-1,0],[0,1],[0,-1]]) {
      const key = (x+dx*2)+','+(z+dz*2);
      if (columns.has(key)) continue;
      // The neighbouring wall originally started at the old top.
      const end = Math.min(height, tops.get(key) ?? 0);
      for (let h=0; h<end; h+=2)
        patch([x+dx,h,z+dz],[-dz,0,dx],[0,1,0],[-dx,0,-dz],2,Math.min(end-h,2),wall);
    }
  }
  return out;
}

function hanover(grid, quads, picture, prepare) {
  if (grid.w!==40 || grid.h!==50 || grid.map.tileset_id!==91 ||
      grid.tile(16,10,2)!==368 || grid.tile(16,11,2)!==376 ||
      !grid.anyPassable(16,10) || !grid.anyPassable(16,11) || !grid.anyPassable(17,12)) return quads;
  const {paint} = workshop(quads,picture,prepare);
  const iron=paint(37,7,24,1,18,31,26), steel=paint(37,7,24,2,2,31,16);
  const gold=paint(53,7,24,2,2,28,17), light=paint(57,10,55,7,3,14,9);
  const stone=paint(33,0,31), brick=paint(35,3,14), ivory=paint(33,0,27,6,6,20,10);
  if (![iron,steel,gold,light,stone,brick,ivory].every(Boolean)) return quads;

  const fence=[];
  for (const [start,end] of [[4,14],[18,24]]) for (let x=start; x<=end; x++) {
    if (grid.tile(x,13,2)!==169) return quads;
    fence.push([x,13,4]);
  }
  const lowered = lower(quads,grid,fence,stone,brick,picture,prepare);
  if (!lowered) return quads;
  // The grey side panels along the three-tile crossing are vertical only.
  const out=lowered.filter(q=>!(q.solid && Math.abs(q.n[0])===1 &&
    (q.c[0]===30 || q.c[0]===36) && (q.c[2]===25 || q.c[2]===29) && Math.abs(q.c[1]-.6)<.001))
    .map(q=>{
      // The cut through the painted car side exposed the bogie on both inner
      // walls of the doorway. Use the same coach's metal for the door jambs.
      const [x,y,z]=q.c;
      if (!q.solid || q.atlas!==0 || ![1,3].includes(y) || ![21,23].includes(z) ||
          !((x===32 && q.n[0]===1) || (x===34 && q.n[0]===-1))) return q;
      const [l,t,r,b]=steel;
      return {...q,uv:[[l,t],[l,b],[r,b],[r,t]]};
    });
  const shop=workshop(out,picture,prepare);
  const {beam,post,lamp}=shop;
  for (const [a,b] of [[8,30],[36,50]]) {
    for (const y of [.29,1.15]) beam([a,y,27],[b,y,27],.11,.16,steel);
    for (let x=a+.25; x<b; x+=.5) post(x,27,.03,1.38,.064,.08,iron);
    for (let x=a+1; x<b; x+=4) {
      post(x,27,0,1.52,.17,.22,iron);
      post(x,27,1.42,1.57,.23,.26,gold);
    }
  }
  for (const s of [-1,1]) {
    // Tiles 1592/1594 only allow movement towards the centre of the steps.
    const edge=33+s*3.07;
    for (const z of [24.16,29.84]) post(edge,z,0,1.31,.13,.13,iron);
    for (const y of [.42,1.24]) beam([edge,y,24],[edge,y,30],.11,.1,steel);
    const x=33+s*3.48;
    post(x,27,0,2.7,.32,.32,iron);
    for (const y of [0,.28,1.36,2.46]) post(x,27,y,y+.12,.41,.41,gold);
    lamp(x,2.69,27,iron,light);
  }

  // Nothing projects across the conductor at (16,11), his diagonal to
  // (17,12), or the touch transfer just inside the vestibule at (16,10).
  for (const x of [31.34,34.82]) {
    post(x,24.09,0,4.07,.3,.28,iron);
    post(x,24.28,.22,3.98,.075,.09,gold);
    for (const y of [.16,3.6]) post(x,24.15,y,y+.15,.38,.38,steel);
  }
  beam([31.12,3.96,24.13],[35.04,3.96,24.13],.42,.65,iron);
  beam([31.04,4.23,24.13],[35.12,4.23,24.13],.13,.77,gold);
  lamp(33,4.39,23.98,steel,light);

  // The cab handrail, coupling rods and trim stand proud of the painted
  // locomotive. Its smoke remains event 4, over the original roof.
  for (const [a,b] of [[16.77,23.36],[26.88,29.24]]) {
    beam([a,1.15,24.17],[b,1.15,24.17],.16,.19,steel);
    for (const x of [a,b]) beam([x,1.15,24],[x,1.15,24.4],.34,.34,gold);
  }
  beam([16.42,3.68,24.1],[24.18,3.68,24.1],.13,.16,gold);
  for (const x of [17,20,23]) beam([x,3.29,24],[x,3.68,24.11],.13,.13,steel);
  for (const [a,b] of [[35,48],[50,66]]) {
    for (const y of [2.26,6.43]) beam([a,y,24.08],[b,y,24.08],.2,.23,iron);
    beam([a,6.59,24.09],[b,6.59,24.09],.1,.24,gold);
  }
  return ticketOffice(grid,out,picture,prepare,{iron,steel,gold,light,stone,brick,ivory});
}

function ticketOffice(grid,quads,picture,prepare,{iron,steel,gold,light,stone,brick,ivory}) {
  if (grid.tile(10,26,2)!==898 || grid.tile(10,27,2)!==906 || grid.tile(10,28,2)!==914) return quads;
  // The corner of the counter used to fill the whole west window, right
  // up to the roof. Keep the counter in the closed L on the original plan.
  const out=lower(quads,grid,[[10,26,8],[10,27,8],[10,28,8]],stone,brick,picture,prepare);
  if (!out) return quads;
  const shop=workshop(out,picture,prepare);
  const {beam,post,face,lamp}=shop;
  post(21,54.95,0,1.12,1.91,5.9,steel);
  post(21,54.95,1.12,1.27,1.97,5.9,iron);
  for (const z of [52.28,54.94,57.66]) post(21.86,z,0,1.32,.21,.23,gold);
  for (let i=0; i<3; i++)
    face([22.01,i*2,51],[0,0,-1],[0,1,0],[1,0,0],2,2,brick);
  for (const x of [20.08,21.92]) post(x,52.07,0,6.15,.22,.21,iron);
  beam([16.05,4.45,52],[23.97,4.45,52],.26,1.03,steel);
  beam([16.05,4.61,52.49],[23.97,4.61,52.49],.13,.21,gold);
  // A station clock on the bracket by the arch, facing the bonfire.
  beam([22.36,5.72,50.43],[25.9,5.72,50.43],.2,.27,iron);
  beam([22.43,4.7,50.43],[23.69,5.72,50.43],.17,.23,iron);
  for (const x of [24.36,25.24]) post(x,50.43,4.89,5.72,.1,.11,gold);
  post(24.8,50.43,2.9,5.08,2.19,.3,iron);
  dial(shop,{gold,dark:iron,ivory},24.8,4,50.62,.99);
  post(23.37,52.2,4.1,4.42,.09,.09,iron);
  lamp(23.37,3.24,52.2,iron,light);
  return out;
}

// Green and violet upholstered seats face across the length of the car.
// The central aisle is two tiles wide. South of the violet row, leave the
// narrow passage behind the seats clear, including the bag at (26,14).
function carriage(grid,quads,picture,prepare) {
  if (grid.w!==40 || grid.h!==20 || grid.map.tileset_id!==92 ||
      !grid.anyPassable(20,15) || !grid.anyPassable(20,16)) return quads;
  const {paint}=workshop(quads,picture,prepare);
  const wood=paint(41,1,12), floor=paint(41,0,19), dark=paint(33,3,12,1,2,6,30);
  const brass=paint(27,3,18,3,2,7,30), green=paint(27,3,18,10,1,25,31);
  const glass=paint(25,0,9,1,18,31,31), light=paint(27,5,18,3,5,6,12);
  if (![wood,floor,dark,brass,green,glass,light].every(Boolean)) return quads;

  const pairs=[26,36,46,56], cells=[], removed=new Set();
  for (const x of pairs) {
    for (let i=0; i<2; i++) {
      const col=x/2-1+i;
      if (grid.tile(col,6,2)!==776+i || grid.tile(col,8,2)!==784+i ||
          grid.tile(col,11,2)!==770+i || grid.tile(col,13,2)!==778+i ||
          grid.tile(col,14,2)!==790+i) return quads;
      for (let row=6; row<=8; row++) {
        if (grid.anyPassable(col,row+5)) return quads;
        cells.push([col,row,8+2*i]);
      }
    }
    const violet=quads.filter(({solid,detail,atlas,c:[a,y,z]})=>!solid && !detail && atlas===0 &&
      (y===1 || y===3) && ((a===x && (z===24 || z===26)) ||
        (Math.abs(a-x)===1 && (z===25 || (y===1 && Math.abs(z-27)<.06)))));
    if (violet.length!==12) return quads;
    for (const q of violet) removed.add(q);
  }
  const cloth=[...removed].find(q=>q.c[0]===25 && q.c[1]===1 && q.c[2]===25);
  if (!cloth) return quads;
  const purple=sample(cloth,5,1,19,30);
  const lowered=lower(quads,grid,cells,floor,wood,picture,prepare);
  if (!lowered) return quads;
  const out=lowered.filter(q=>!removed.has(q)).map(q=>{
    const [x,y,z]=q.c;
    // The backs of the purple benches were laid flat in the rear aisle.
    if (!q.solid || q.atlas!==0 || y!==0 || z!==29 || !pairs.some(a=>Math.abs(x-a)===1)) return q;
    const [l,t,r,b]=floor;
    return {...q,uv:[[l,t],[l,b],[r,b],[r,t]]};
  });
  const shop=workshop(out,picture,prepare);
  const {beam,post,face,lamp}=shop;
  for (const x of pairs) {
    bench(shop,x,15,green,dark,brass);
    bench(shop,x,25,purple,dark,brass);
    // Glazing previously stretched over the tops of the green columns.
    for (const s of [-1,1]) {
      face([x+1.79*s,1.58,12.08],[1,0,0],[0,1,0],[0,0,1],3.54,2.52,glass);
      post(x+3.62*s,12.19,1.29,4.4,.21,.31,dark);
    }
    post(x,12.16,1.44,4.19,.14,.27,dark);
    for (const y of [1.46,4.21]) {
      beam([x-3.85,y,12.17],[x+3.85,y,12.17],.23,.34,dark);
      beam([x-3.85,y,12.36],[x+3.85,y,12.36],.064,.065,brass);
    }
    // Seat the ferrule against the central ceiling, above the low side panels.
    post(x,21,5.05,6.35,.105,.105,dark);
    post(x,21,6.28,6.43,.38,.38,brass);
    lamp(x,4.15,21,brass,light);
  }
  // One-sided lining keeps the plan readable from above. Short panels
  // follow the grain of the car and sit on the two longitudinal rails.
  for (let x=19; x<=63; x+=2) {
    face([x,6.02,12],[1,0,0],[0,0,1],[0,-1,0],2,5,wood);
    face([x,6.42,17],[1,0,0],[0,0,1],[0,-1,0],2,8,floor);
    face([x,6.02,25],[1,0,0],[0,0,1],[0,-1,0],2,5,wood);
  }
  for (const z of [17,25]) {
    beam([18,6.12,z],[64,6.12,z],.71,.32,dark);
    beam([18,5.76,z],[64,5.76,z],.08,.41,brass);
  }
  for (const x of [18.2,21,31,41,51,61,63.8]) {
    beam([x,5.85,12],[x,5.85,30],.26,.33,dark);
    for (const s of [-1,1]) {
      const z=21+s*8.84;
      if (s===1 && x===41) continue; // south vestibule
      post(x,z,0,5.96,.28,.31,dark);
      beam([x,4.35,z],[x,5.84,z-2.1*s],.2,.26,dark);
      post(x,z,4.16,4.31,.33,.41,brass);
    }
  }
  // The last two tiles of the vestibule are visible when getting off.
  face([41,6,30],[1,0,0],[0,0,1],[0,-1,0],2,4,wood);
  for (const x of [39.86,42.14]) {
    post(x,29.89,0,5.92,.26,.23,dark);
    post(x,29.74,0,5.91,.068,.07,brass);
  }
  beam([39.71,5.25,29.87],[42.29,5.25,29.87],1.53,.28,dark);
  beam([39.69,4.52,29.84],[42.31,4.52,29.84],.09,.38,brass);
  beam([41,5.54,29.46],[41,5.54,29.87],.14,.16,brass);
  lamp(41,4.65,29.48,brass,light);
  return out;
}

function bench({beam,post},x,z,cloth,dark,brass) {
  post(x,z,.13,.65,3.8,5.8,dark);
  post(x,z,.62,.71,3.94,5.89,brass);
  post(x,z,.7,2.12,.36,5.87,dark);
  post(x,z,2.12,2.22,.47,5.92,brass);
  for (const side of [-1,1]) {
    for (const d of [-1.92,0,1.92]) {
      post(x+.98*side,z+d,.7,1,1.92,1.89,cloth);
      beam([x+side*.4,.92,z+d],[x+side*.23,2.07,z+d],.33,1.89,cloth);
    }
    const end=z+side*2.88;
    for (const t of [-1,1]) post(x+t*1.7,end,0,1.32,.18,.18,dark);
    beam([x-1.88,1.33,end],[x+1.88,1.33,end],.14,.19,brass);
    post(x,end,.64,2.21,.2,.2,brass);
  }
}

// The sky is the original yukaMountains6 parallax. It is also the floor
// under the whole map (atlas 3). The bare cells in front of the portal are
// air over that painting, not trees between the player and events 7 and 8.
function cliff(grid,quads,picture,prepare) {
  if (grid.w!==55 || grid.h!==60 || grid.map.tileset_id!==93 ||
      grid.map.parallax_name!=='yukaMountains6' || grid.tile(21,32,2)!==557 ||
      !grid.anyPassable(21,32) || !grid.anyPassable(47,52)) return quads;
  const {paint}=workshop(quads,picture,prepare);
  const dark=paint(83,3,106,2,2,29,6), metal=paint(97,8,93,3,9,30,18);
  const sand=paint(41,0,89), bark=paint(41,3,48,8,2,21,30);
  const leaves=paint(41,1,48,1,24,5,31), jewel=paint(43,0,65,24,1,31,7);
  if (![dark,metal,sand,bark,leaves,jewel].every(Boolean)) return quads;

  const portal=[];
  for (let j=0; j<3; j++) for (let i=0; i<3; i++) {
    if (grid.tile(20+i,24+j,2)!==768+j*8+i) return quads;
    const q=quads.find(q=>q.solid && q.atlas===0 && q.n[1]===1 &&
      q.c[0]===41+2*i && q.c[2]===49+2*j);
    if (!q) return quads;
    portal.push(sample(q));
  }
  const ridge=quads.filter(q=>{
    if (!q.solid || q.atlas!==0) return true;
    const x=Math.floor((q.c[0]-q.n[0])/2), z=Math.floor((q.c[2]-q.n[2])/2);
    return x<16 || x>27 || z<23 || z>29 || grid.tile(x,z,0)!==0;
  });
  const fence=[];
  for (let x=37; x<=54; x++) if (x!==47) {
    if (grid.tile(x,52,2)!==169) return quads;
    fence.push([x,52,x<40?2:4]);
  }
  const out=lower(ridge,grid,fence,sand,bark,picture,prepare);
  if (!out) return quads;
  const {cutout,beam,post,turned,lamp}=workshop(out,picture,prepare);
  const {limb,crown}=wood(out,prepare);

  valley(grid,out,picture,prepare);
  gateway(portal,{cutout,beam,post},dark,metal,jewel);
  for (const x of [37,51]) {
    for (const y of [0,.45,6.17,7.88])
      post(x,63,y,y+.16,2.25,2.24,metal);
    turned(x,63,8.8,.51,[[9.19,.67,metal],[9.28,.6,dark]],dark);
    lamp(x,9.34,63,metal,jewel);
  }
  // The train arrives at the gap in the railing, with a full tile clear at x=47.
  for (const [a,b] of [[74,94],[96,109.96]]) {
    for (const y of [.26,1.31]) beam([a,y,105],[b,y,105],.14,.18,metal);
    for (let x=a+.25; x<b; x+=.5) post(x,105,0,1.49,.075,.09,dark);
    for (const x of [a+.38,b-.38]) {
      post(x,105,0,2.18,.27,.3,dark);
      post(x,105,1.98,2.21,.38,.38,metal);
      if (Math.abs(x-95)<2) lamp(x,2.29,105,metal,jewel);
    }
  }
  // Broken crowns over the approach, with an opening towards the altar.
  const fringe=paint(107,8,47,3,4,27,11) || leaves;
  for (const [x,z,d,h] of [[91,114,-1,6.4],[83,114,-1,7.5],[75,114,-1,5.7],
    [64,114,-1,7.3],[54,114,-1,5.9],[46,114,-1,7.4],[63,106,1,6],[55,104,1,6.7]]) {
    limb([[x,.03,z-.32*d,.72],[x+.28,2.85,z-.03*d,.39],[x-.4,h-1,z+.8*d,.34],
      [x-.9,h,z+2.89*d,.12]],bark,6);
    limb([[x+.15,3.54,z+.42*d,.24],[x+1.9,h-.51,z+1.1*d,.1]],bark);
    crown(x-1,h+.25,z+2.21*d,2.7,.98,1.74,leaves,.35);
    crown(x+1.6,h-.36,z+d,1.49,.75,1.04,fringe,-.24);
  }
  return out;
}

// Keep the full moon and mountain chain behind the gate, then wrap the
// outer foothills round to meet the two forest walls. The parallax floor
// would otherwise repeat the moon once more at the feet of the ghosts.
function valley(grid,out,picture,prepare) {
  function panel(...args) {
    out.push(prepare({...picture(...args,3),detail:true,decal:true,both:false}));
  }
  // The return of each wing stays below 45 degrees. A steeper bank
  // changes the cardinal shade of the entire panel in the game.
  const bank=x=>32+Math.max(0,Math.abs(x-43)-27.5)*.97;
  const u=x=>272+Math.sign(x-43)*(27.5-Math.abs(27.5-Math.abs(x-43)))*9.8;
  const step=4.25;
  for (let x=.5; x<85.5; x+=step) {
    const z=bank(x), dz=bank(x+step)-z, w=Math.hypot(step,dz);
    for (let y=0; y<55; y+=5) {
      const uv=y<30 ? [u(x),250-10*y,u(x+step),300-10*y] : [24,41,74,21];
      const q=picture([x+step/2,y,z+dz/2],[step/w,0,dz/w],[0,1,0],[-dz/w,0,step/w],w,5,uv,3);
      if (y===30) {
        // Fade the top of the clipped halo into the unlit edges of the sky.
        const edge=x<43?185:359;
        q.uv=[[edge,1],[u(x),0],[u(x+step),0],[edge+2,1]];
      }
      out.push(prepare({...q,detail:true,decal:true,both:false}));
    }
  }
  for (let x=26; x<62; x+=2) for (let z=32; z<60; z+=2) {
    if (grid.tile(x/2,z/2,0)!==0) continue;
    // parallaxFloor starts at -.03 but voxelization rounds it up to zero.
    // Keep this single-sided reflection just clear of the actual block.
    panel([x+1,.025,z+2],[1,0,0],[0,0,-1],[0,1,0],2,2,
      [(x-16)*10,300+(z-32)*8,(x-14)*10,316+(z-32)*8]);
  }
}

// The sky behind the right-hand tiles is baked into the opaque artwork.
// Trim its stepped outline, preserving the coloured lights at the top.
function gateway(tiles,{cutout,beam,post},dark,metal,jewel) {
  for (let j=0; j<3; j++) for (let i=0; i<3; i++) {
    const [u,v]=tiles[3*j+i];
    const bands=j!==0 || i===0 ? [[0,32,32]] :
      i===1 ? [[0,3,7],[3,6,25],[6,32,32]] :
      [[6,9,4],[9,14,9],[14,20,13],[20,25,17],[25,28,21],[28,32,26]];
    for (const [t,b,w] of bands)
      cutout([40+2*i+w/32,6.52-2*j-b/16,47.8],[1,0,0],[0,1,0],[0,0,1],w/16,(b-t)/16,
        [u,v+t,u+w,v+b]);
  }
  post(43,47.91,0,.57,6.95,2.1,dark);
  post(43,47.91,.57,.79,6.49,1.93,metal);
  for (const s of [-1,1]) {
    const x=43+s*2.85;
    post(x,47.8,.79,3.98,.42,.71,dark);
    for (const y of [.79,1.15,3.78]) post(x,47.8,y,y+.18,.69,.78,metal);
    beam([x,3.97,47.8],[43+s*1.76,5.67,47.8],.31,.53,metal);
    beam([43+s*1.76,5.67,47.8],[43,6.45,47.8],.31,.53,metal);
    post(x,48.19,3.24,3.73,.27,.12,jewel);
  }
}

// A three-tile bridge. Only the original streamers span the walking line.
// All four crossed copies used to run down the length of the player's face.
function crossing(grid,quads,picture,prepare) {
  if (grid.w!==30 || grid.h!==30 || grid.map.tileset_id!==95 ||
      grid.tile(14,3,0)!==1657 || !grid.anyPassable(14,3) || !grid.anyPassable(14,21)) return quads;
  const {paint}=workshop(quads,picture,prepare);
  const stone=paint(29,0,19), iron=paint(29,12,3,2,2,30,30);
  const pale=paint(7,-11,46,3,4,26,22), slate=paint(5,12,3,4,1,25,30);
  const blue=paint(3,12,3,9,4,17,29), light=paint(13,12,3,7,18,11,22);
  if (![stone,iron,pale,slate,blue,light].every(Boolean)) return quads;
  const rows=[23,27,33,37], flags=quads.filter(({solid,detail,atlas,c:[x,y,z]})=>
    !solid && !detail && atlas===0 && y===3 && rows.includes(z) && [27,29,31].includes(x));
  const strands=[];
  for (const z of rows) for (const x of [27,29,31]) {
    const pair=flags.filter(q=>q.c[0]===x && q.c[2]===z);
    const front=pair.find(q=>q.n[2]===1);
    if (grid.tile((x-1)/2,(z-3)/2,2)!==(z===23 || z===33 ? x===31?774:773 : 782) ||
        pair.length!==2 || !front || !pair.some(q=>q.n[0]===1)) return quads;
    strands.push([x,z,sample(front)]);
  }
  const out=quads.filter(q=>!flags.includes(q));
  const {beam,post,turned,lamp,cutout}=workshop(out,picture,prepare);
  for (const [x,z,art] of strands) for (const s of [-1,1])
    cutout([x,2.63,z],[s,0,0],[0,1,0],[0,0,s],2,2,art);
  for (const z of rows) beam([25.73,4.62,z],[32.27,4.62,z],.05,.05,iron);
  for (const s of [-1,1]) {
    const x=29+s*3.23;
    for (const y of [.23,1]) beam([x,y,18],[x,y,46],.13,.14,slate);
    for (const row of [18.5,...rows,43,45.5]) {
      // The animated balloon (event 5) hangs just beyond the eastern rail.
      // Set the second pair of uprights back and cantilever the cord.
      const z=row===27?27.77:row;
      if (row!==z) beam([x,4.62,row],[x,4.62,z],.12,.13,iron);
      const h=rows.includes(row)?4.78:1.28;
      post(x,z,-.48,h,.22,.22,iron);
      post(x,z,h-.09,h+.04,.32,.32,pale);
      beam([x,-.34,z],[29+s*2.85,-.13,z],.21,.23,stone);
      if (z===23 || z===37) lamp(x,h+.12,z,iron,light);
      else turned(x,z,h+.04,.2,[[h+.38,.038,blue]],blue);
    }
    beam([x,1,18],[x,7,8],.15,.15,slate);
    // Keep the passage below the first battlement and the view of the
    // doorway open. These two turrets stand on the 18-block buttresses.
    const tx=29+s*7;
    turned(tx,14,18,1.97,[[18.38,2.21,pale],[18.66,2.21,iron],
      [19.08,1.71,slate],[20.86,1.71,blue],[21.21,2.03,pale],
      [21.37,2.42,iron],[24.68,.22,slate],[25.29,.061,pale]],iron);
    for (const d of [-1,1]) post(tx+d*1.14,15.14,19,21,.19,.19,iron);
    const flank=29+s*8.46;
    post(flank,18.19,0,14,.48,.54,slate);
    for (const y of [.2,5.6,11.56]) post(flank,18.24,y,y+.36,.79,.78,pale);
  }
  return out;
}

// The two action mirrors move the party north through the wall before fading.
// Keep the original floor in the NW column (MapLayout samples it for the
// route). A sill and lintel leave just one block at eye level on both exposed
// sides: no ordinary step can enter, even with the mirror switched off.
export function actionMirror(grid,quads,picture,prepare,id) {
  const [col,row,f,tile]=id===61?[4,78,0,838]:[8,10,-4,169];
  const e=grid.map.events?.get(id);
  if (e?.x!==col || e.y!==row || e.pages[0]?.trigger!==0 ||
      grid.tile(col,row,2)!==tile || grid.anyPassable(col,row) || !grid.anyPassable(col,row+1)) return;
  const x=2*col+1,z=2*row+1;
  const {paint}=workshop(quads,picture,prepare);
  const wood=paint(x,f+1,z+1) || paint(x,id===61?4:1,z);
  if (!wood) return;
  // On 169 the glass and frame are painted on two wall tiles. Draw both
  // together just ahead of the blocks so the recess cannot split the tint.
  // On 57 the glass is an event, so only restore the exposed strips of wood.
  const skin=quads.filter(q=>q.solid && q.p && (
    (q.n[2]===1 && q.c[2]===z+1 && q.c[0]===x) ||
    (id===61 && q.n[0]===1 && q.c[0]===x+1 && q.c[2]===z)) &&
    (q.c[1]===f+1 || (id===10 && q.c[1]===f+3)));
  if (skin.length!==2) return;
  for (const q of skin) {
    const p=q.p.map(([u,h,v])=>id===10 ? [u,h,v+.02] : [u,Math.max(h,f+1),v]);
    const uv=id===10 ? q.uv : q.uv.map(([u,v],i)=>[u,i===1 || i===2 ? (q.uv[0][1]+v)/2 : v]);
    quads.push(prepare({p,uv,atlas:q.atlas,n:q.n,detail:true,decal:true}));
  }
  const patch=(...args)=>quads.push(prepare({...picture(...args,wood,0),solid:true}));
  patch([x,f+2,z-1],[1,0,0],[0,0,1],[0,-1,0],2,2);
  for (const i of [-.5,.5]) for (const j of [-.5,.5])
    patch([x+i,f+(i<0 && j<0?0:1),z+j+.5],[1,0,0],[0,0,-1],[0,1,0],1,1);
  patch([x,f,z-1],[1,0,0],[0,1,0],[0,0,1],2,2);
  patch([x-1,f,z],[0,0,-1],[0,1,0],[1,0,0],2,2);
  if (id===10) patch([x+1,f+1,z],[0,0,1],[0,1,0],[-1,0,0],2,1);
  patch([x,f,z-.5],[0,0,1],[0,1,0],[-1,0,0],1,1);
  patch([x-.5,f,z],[-1,0,0],[0,1,0],[0,0,-1],1,1);
}

// Two terraces beside the carousel. Each original drawing spans three
// closed cells. Its rotated copy placed the tabletop across both aisles.
export function parasols(grid,quads,picture,prepare) {
  const remove=new Set(), tables=[];
  for (const [i,j] of [[8,56],[23,56],[6,60],[25,60],[4,64],[8,64],[22,64],[26,64]]) {
    const x=2*i+1,z=2*j+1;
    const valid=[-1,0,1].every(d=>!grid.anyPassable(i+d,j) &&
      [990,974,966].every((id,k)=>grid.tile(i+d,j-k,2)===id+d));
    if (!valid) continue;
    const pieces=quads.filter(q=>q.standee && !q.detail && q.both && q.atlas===0 &&
      Math.abs(q.c[0]-x)<=2 && Math.abs(q.c[2]-z)<=2 && [1,3,5].includes(q.c[1]));
    if (pieces.length!==18) continue;
    const fronts=pieces.filter(q=>q.n[2]===1 && q.c[2]===z);
    const paired=fronts.every(q=>pieces.some(r=>r.n[0]===1 && r.c[0]===x &&
      r.c[1]===q.c[1] && r.c[2]===z+x-q.c[0] &&
      q.uv.every(([u,v],k)=>r.uv[k][0]===u && r.uv[k][1]===v)));
    if (fronts.length!==9 || !paired || new Set(fronts.map(q=>q.c.join())).size!==9) continue;
    const middle=y=>fronts.find(q=>q.c[0]===x && q.c[1]===y);
    if (!middle(1) || !middle(3) || !middle(5)) continue;
    tables.push({x,z,base:middle(1),cloth:middle(3),tip:middle(5)});
    for (const q of pieces) remove.add(q);
  }
  if (!tables.length) return quads;
  const out=quads.filter(q=>!remove.has(q));
  const {post,turned}=workshop(out,picture,prepare);
  for (const {x,z,base,cloth,tip} of tables) {
    const wood=sample(base,4,5,26,13), trim=sample(base,8,15,23,20);
    const rose=sample(cloth,6,6,22,22), ivory=sample(tip,23,15,28,21);
    const h=z===121?3.72:z===113?4.06:3.38;
    for (const d of [-1.89,1.89]) {
      post(x+d,z,0,.17,.82,1.59,trim);
      post(x+d,z,.15,1.16,.41,1.29,wood);
    }
    post(x,z,1.11,1.24,5.63,1.81,trim);
    post(x,z,1.24,1.4,5.68,1.86,wood);
    post(x,z,1.39,h+1.79,.15,.15,trim);
    striped(out,prepare,x,z,h,2.77,[[h+.22,2.84,rose,ivory],
      [h+1.21,2.16,rose,ivory],[h+1.72,.1,rose,ivory]],ivory);
    turned(x,z,h+1.69,.2,[[h+1.85,.18,trim]],wood);
  }
  return out;
}

function fairground(grid,quads,picture,prepare) {
  if (grid.w!==32 || grid.h!==90 || grid.map.tileset_id!==95) return quads;
  actionMirror(grid,quads,picture,prepare,61);
  for (const z of [161,173]) quads=balloonArch(grid,quads,picture,prepare,z);
  for (const x of [22,38]) quads=willow(grid,quads,picture,prepare,x);
  quads=clockTower(grid,quads,picture,prepare);
  quads=rides(grid,quads,picture,prepare);
  quads=parasols(grid,quads,picture,prepare);
  const shop=workshop(quads,picture,prepare);
  const {paint,post,beam}=shop;
  const iron=paint(23,29,14,3,7,28,25), gold=paint(25,39,14,4,5,11,14);
  const slate=paint(29,31,14), glass=paint(25,35,14,2,1,7,30);
  if (!iron || !gold || !slate || !glass || grid.tile(15,8,0)!==1593 || !grid.anyPassable(15,7)) return quads;
  // The wall on the upper stair used to stop above the ramp, revealing
  // strips of sky right beside the player. Follow the actual 1:2 grade.
  for (const x of [28.09,33.91]) {
    beam([x,27.87,16],[x,15.87,40],.25,.84,slate);
    beam([x,28.24,16],[x,16.24,40],.32,.16,iron);
    beam([x,29.24,16],[x,17.24,40],.16,.13,gold);
    for (let z=16; z<=40; z+=3) {
      const y=36-z/2;
      post(x,z,y,y+1.31,.16,.17,iron);
      post(x,z,y+1.24,y+1.42,.22,.21,gold);
    }
  }
  for (const x of [25.76,36.24]) {
    post(x,14.02,28,41.97,.67,.56,iron);
    for (const y of [28,32,38,41.65]) post(x,14.04,y,y+.31,.88,.66,gold);
    post(x,14.32,33,37,.28,.21,glass);
  }
  return twinLamps(grid,quads,shop,iron);
}

// Two board tiles (events 96/97) were stacked under the entire clock.
// Keep the sign in row 53 and set the masonry on its own plinth in row 52.
function clockTower(grid,quads,picture,prepare) {
  for (const x of [14,15]) {
    if (grid.tile(x,52,2)!==280+x-14 || grid.anyPassable(x,52) || !grid.anyPassable(x,53)) return quads;
  }
  const old=quads.filter(({c:[x,,z],solid,atlas,detail})=>
    !solid && !detail && atlas===0 && x>28 && x<32 && z>106 && z<108);
  const stack=s=>old.filter(q=>q.n[2]===1 && (q.c[0]-30)*s>0).sort((a,b)=>a.c[1]-b.c[1]);
  const left=stack(-1), right=stack(1);
  if (old.length!==30 || left.length!==5 || right.length!==5) return quads;
  const wood=sample(left[0],5,21,11,30), trim=sample(left[0],15,3,31,5);
  const brick=sample(left[1],15,0,31,19), stone=sample(left[1],9,21,30,30);
  const brass=sample(left[2],25,17,31,28), grey=sample(left[4],20,14,30,29);
  const out=quads.filter(q=>!old.includes(q));
  const {post,face}=workshop(out,picture,prepare);
  for (const x of [28.53,31.47]) post(x,106.16,0,1.98,.24,.21,wood);
  post(30,106.16,.71,2.04,3.98,.26,wood);
  for (const y of [.64,2]) post(30,106.16,y,y+.12,3.99,.34,trim);
  for (const [s,col] of [[-1,left],[1,right]]) {
    face([30+s*.94,.78,106.31],[1,0,0],[0,1,0],[0,0,1],1.88,1.21,
      s<0?sample(col[0],2,0,32,18):sample(col[0],0,0,30,18));
  }
  const centre=105.1;
  post(30,centre,0,.49,3.9,1.94,stone);
  post(30,centre,.49,4.87,2.68,1.77,brick);
  for (const x of [28.71,31.29]) post(x,centre,.43,4.81,.32,1.92,stone);
  post(30,centre,4.82,7.72,2.99,1.98,stone);
  for (const y of [.53,4.75,7.59]) post(30,centre,y,y+.19,3.36,2.06,brass);
  post(30,centre,2.66,4.28,1.24,2.05,grey);
  post(30,centre,5.04,7.46,2.41,2.05,grey);
  post(30,centre,7.74,7.83,3.53,3.53,grey);
  // Preserve the clock's original three o'clock face on both sides.
  for (const side of [-1,1]) {
    const axis=[side,0,0], n=[0,0,side], z=centre+side*1.04;
    face([30,2.66,z],axis,[0,1,0],n,1.23,1.62,brass);
    face([30-side*.58,5.08,z],axis,[0,1,0],n,1.16,2.34,sample(left[3],19,1,32,27));
    face([30+side*.58,5.08,z],axis,[0,1,0],n,1.16,2.34,sample(right[3],0,1,13,27));
    for (const x of [29.34,30.66]) post(x,z,2.63,4.31,.12,.1,grey);
  }
  const corner=(i,y,d)=>[30+d*[1,1,-1,-1][i],y,centre+d*[1,-1,-1,1][i]];
  for (let i=0; i<4; i++) {
    const j=(i+1)%4;
    panel(out,prepare,[corner(i,9.34,.12),corner(i,7.83,1.76),corner(j,7.83,1.76),corner(j,9.34,.12)],
      [[1,0,-1,0][i],1.086,[0,-1,0,1][i]],grey);
  }
  post(30,centre,9.27,9.6,.33,.33,brass);
  return out;
}

// The four carpet tiles below the locked gate on 170 continue down
// twelve more on 60. Count back from the join to keep the lamps in phase.
function stairwell({face,post,beam,lamp},cx,start,top,rows,iron,gold,stone) {
  const length=Math.sqrt(5);
  for (let i=0; i<rows; i++) {
    const z=start+2*i, y=top-i-.5;
    face([cx,y+3.96,z],[1,0,0],[0,-1/length,2/length],[0,-2/length,-1/length],6,length,stone);
    for (const x of [cx-2.87,cx+2.87]) {
      post(x,z+1,y-.45,y+1.29,.17,.19,iron);
      post(x,z+1,y+1.09,y+1.34,.22,.21,gold);
      if ((top-i)%3===0) {
        // The base plate starts .08 below the glass. Seat it on the newel.
        post(x,z+1,y+1.32,y+1.65,.14,.14,iron);
        lamp(x<cx?cx-2.95:cx+2.95,y+1.71,z+1,iron,gold);
      }
    }
    if (i%2===0) beam([cx-3,y+3.28,z+1],[cx+3,y+3.28,z+1],.25,.41,iron);
  }
  for (const x of [cx-2.87,cx+2.87]) for (const h of [.46,1.24])
    beam([x,top+h-.1,start+.2],[x,top-rows+h+.1,start+2*rows-.2],.18,.15,h>1?gold:iron);
}

// The fairy prison. The centre door (event 9) disappears on its own page.
// Only replace the crossed copies of the four fixed sections beside it.
function prison(grid,quads,picture,prepare) {
  if (grid.w!==25 || grid.h!==20 || grid.map.tileset_id!==97 ||
      !grid.anyPassable(7,12) || grid.tile(7,12,1)!==3536) return quads;
  for (const x of [5,6,8,9]) if (grid.tile(x,12,2)!==([5,8].includes(x)?253:255) ||
      grid.anyPassable(x,12)) return quads;
  for (let z=0; z<12; z++) for (let x=18; x<=20; x++)
    if (grid.tile(x,z,0)!==1616+x-18 || !grid.anyPassable(x,z)) return quads;
  const rails=quads.filter(({c:[x,y,z],atlas,detail,solid})=>!solid && !detail &&
    atlas===0 && (y===1 || y===3) && (([11,13,17,19].includes(x) && z===25) ||
      ([12,18].includes(x) && (z===24 || z===26))));
  const top=rails.find(q=>q.n[2]===1 && q.c[1]===3);
  const low=rails.find(q=>q.n[2]===1 && q.c[1]===1);
  if (!low || !top || rails.length!==16) return quads;
  const out=quads.filter(q=>!rails.includes(q));
  const shop=workshop(out,picture,prepare);
  const {paint,post,beam,face}=shop;
  const silver=sample(top,5,1,29,5), iron=sample(low,3,24,28,26);
  const gold=paint(41,11.5,1,25,23,29,28), green=paint(36,11,3);
  if (!gold || !green) return quads;
  for (const x of [12,18]) {
    for (const y of [.15,1.98,3.83]) {
      post(x,25,y-.15,y+.15,3.99,.27,iron);
      post(x,25,y+.02,y+.12,3.98,.32,silver);
    }
    for (let i=-3; i<=3; i++) {
      const px=x+i*.612;
      post(px,25,0,3.98,.21,.23,iron);
      post(px-.04,25,.1,3.91,.053,.25,silver);
    }
    for (const s of [-1,1]) for (const y of [.33,3.42])
      post(x+s*1.83,25,y,y+.23,.31,.4,silver);
  }

  stairwell(shop,39,0,12,12,iron,gold,green);
  for (let z=24; z<30; z+=2) {
    face([39,3.46,z],[1,0,0],[0,0,1],[0,-1,0],6,2,green);
    if (z===28) continue;
    beam([36,3.31,z+.1],[42,3.31,z+.1],.29,.27,iron);
  }
  return out;
}

// The crowns stood at eye level, four blocks in front of their uprights.
// The two arches on the avenue are four rows high. The one by the cinema
// has three rows, with back-to-back pictures across the path.
function balloonArch(grid,quads,picture,prepare,z) {
  const short=z===37, rows=short?3:4, cx=short?28:30, id=short?224:64;
  const fronts=[], removed=new Set();
  for (let i=0; i<4; i++) for (let j=0; j<rows; j++) {
    const col=cx/2-2+i, row=(z+1)/2-rows+j;
    if (grid.tile(col,row,2)!==id+i+8*j) return quads;
    const middle=i===1 || i===2;
    if (middle && j>=rows-2) continue;
    const x=2*col+1, y=2*(rows-j)-1;
    const h=y-(middle?4:0), d=z-(middle?4:0);
    const stack=quads.filter(q=>q.atlas===0 && !q.detail && !q.solid && q.c[1]===h);
    const front=stack.find(q=>q.n[2]===1 && q.c[0]===x && Math.abs(q.c[2]-d)<.06);
    if (!front) return quads;
    const side=stack.find(q=>q.uv[0][0]===front.uv[0][0] && q.uv[0][1]===front.uv[0][1] &&
      (middle && short ? q.n[2]===-1 && q.c[0]===x && Math.abs(q.c[2]-d)<.06 :
        q.n[0]===1 && q.c[0]===(middle?cx:x) && q.c[2]===(middle?d+cx-x:z)));
    if (!side) return quads;
    removed.add(front); removed.add(side);
    fronts.push([x,y,front]);
  }
  const out=quads.filter(q=>!removed.has(q));
  const {cutout,turned}=workshop(out,picture,prepare);
  for (const [x,y,art] of fronts) for (const s of [-1,1])
    cutout([x,y-1,z],[s,0,0],[0,1,0],[0,0,s],2,2,sample(art));
  const red=fronts.find(([x,y])=>x===cx-1 && y===5)[2];
  const blue=fronts.find(([x,y])=>x===cx+1 && y===5)[2];
  const colours=short?
    [sample(red,1,13,4,18),sample(red,16,5,23,11),sample(red,5,7,11,13),sample(blue,10,7,17,14)]:
    [sample(red,1,1,7,9),sample(red,16,5,23,11),sample(blue,19,6,25,11),sample(red,20,17,25,20)];
  for (const sign of [-1,1]) {
    const x=cx+sign*3;
    for (let i=0; i<8; i++) {
      const angle=i*2.15, y=.57+.68*i;
      balloon(turned,x+.39*Math.cos(angle),z+.39*Math.sin(angle),y,.57,colours[(i+(sign+1))%4]);
    }
    for (let i=0; i<3; i++)
      balloon(turned,cx+sign*(.41+.84*i),z+.12*sign,5.63-.17*i,.5,colours[(i+(sign+1))%4]);
  }
  return out;
}

function balloon(turned,x,z,y,r,c) {
  turned(x,z,y-r,.19*r,[[y-.55*r,.81*r,c],[y,1.02*r,c],
    [y+.72*r,.7*r,c],[y+r,.17*r,c]],c);
}

function willow(grid,quads,picture,prepare,x) {
  for (let i=-1; i<=0; i++) for (const z of [60,61])
    if (grid.anyPassable(x/2+i,z) || grid.tile(x/2+i,z,2)!==284+i+8*(z-60)) return quads;
  if (grid.tile(x/2+1,60,2)!==285) return quads;
  // The right-hand fringe was a separate billboard, extending down
  // to the ground and drawing a grey square behind the trunk.
  const tree=quads.filter(q=>!q.solid && q.atlas===0 && !q.detail &&
    ((q.c[2]>122 && q.c[2]<124 && Math.abs(q.c[0]-x+1)<3) ||
     (Math.abs(q.c[2]-121)<1 && Math.abs(q.c[0]-x-3)<1)));
  const tile=(dx,y)=>tree.find(q=>q.n[2]===1 && Math.abs(q.c[0]-x-dx)<.02 && q.c[1]===y);
  const trunk=tile(1,3), rim=tile(-1,1), top=tile(-1,9), low=tile(-3,7);
  if (tree.length!==53 || !trunk || !rim || !top || !low) return quads;
  const bark=sample(trunk,1,3,5,28), marble=sample(rim,6,3,11,12);
  const green=sample(top,9,15,20,25), moss=sample(low,5,7,13,18);
  const out=quads.filter(q=>!tree.includes(q));
  const {turned,cutout}=workshop(out,picture,prepare);
  const {limb,crown}=wood(out,prepare);
  turned(x,122,0,1.94,[[.25,1.94,marble],[.38,1.78,marble],[.4,1.55,marble]],green);
  const s=x<30?1:-1;
  limb([[x,.38,122,.78],[x+.34*s,2.1,121.82,.46],[x-.35*s,4.52,122.04,.4],
    [x+.42*s,6.53,122.6,.24],[x+1.74*s,7.77,123.1,.12]],bark,8);
  for (const [i,[dx,dz,y]] of [[-2,-.8,5.6],[2.43,-1,6.35],[-1.63,1.71,7.35],
    [1.71,1.1,7.73],[.1,-.38,8.48]].entries()) {
    const a=x+s*dx, b=122+dz;
    limb([[x-.25*s,4.48,122,.32],[x+dx*.61*s,y-.39,122+dz*.43,.21],[a,y,b,.11]],bark,6);
    crown(a,y,b,1.77,1.32,1.59,i%2?moss:green,.31*s);
    for (const side of [-1,1]) {
      const leaves=tile(side<0?-3:1,5);
      if (leaves) cutout([a,y-2.27,b+1.05*side],[side,0,0],[0,1,0],[0,0,side],2.44,2.47,sample(leaves));
    }
  }
  return out;
}

function twinLamps(grid,quads,{beam,post,lamp},iron) {
  const lights=quads.filter(q=>!q.detail && !q.solid && q.atlas===0 &&
    (q.c[0]===25 || q.c[0]===35) && q.c[2]===113 && [1,3,5].includes(q.c[1]));
  const glass=lights.find(q=>q.c[1]===5);
  if (!glass || lights.length!==12 || [12,17].some(x=>grid.tile(x,56,2)!==400 || grid.anyPassable(x,56))) return quads;
  const lit=sample(glass,5,13,9,17), blue=sample(glass,2,7,10,10);
  for (const x of [25,35]) {
    for (const [y,h,w] of [[0,.21,1.34],[.21,.46,1.03],[.46,.74,.72],[.74,4.71,.21]])
      post(x,113,y,h,w,w,blue);
    for (const side of [-1,1]) {
      const end=x+.74*side;
      beam([x,3.54,113],[end,4.12,113],.13,.14,blue);
      post(end,113,4.01,4.36,.18,.18,iron);
      lamp(end,4.42,113,blue,lit);
    }
  }
  return quads.filter(q=>!lights.includes(q));
}

// A velvet ceiling on bowed ribs. Panels face down only, so the floor plan
// and the event actors remain visible in an overhead inspection.
const bow=[[0,1],[.45,.89],[.82,.56],[1,0]];
function vault({face,beam},cx,half,base,rise,back,front,ribs,{velvet,dark,gold}) {
  for (const sign of [-1,1]) {
    const profile=bow.map(([r,h])=>[cx+sign*r*half,base+h*rise]);
    for (let i=1; i<profile.length; i++) {
      const [x,y]=profile[i-1], [a,b]=profile[i], w=Math.hypot(a-x,b-y);
      const dx=(a-x)*sign/w, dy=(b-y)*sign/w;
      for (let z=back; z<front; z+=5)
        face([(x+a)/2,(y+b)/2,z],[dx,dy,0],[0,0,1],[dy,-dx,0],w,Math.min(5,front-z),velvet);
      for (const z of ribs) {
        beam([x,y,z],[a,b,z],.51,.74,dark);
        beam([x,y-.33,z],[a,b-.33,z],.16,.52,gold);
      }
    }
  }
}

function chessHall(grid,quads,picture,prepare) {
  if (grid.w!==39 || grid.h!==35 || grid.map.tileset_id!==96 ||
      grid.tile(19,4,0)!==3728 || !grid.anyPassable(19,3)) return quads;
  const {paint}=workshop(quads,picture,prepare);
  const gold=paint(15,20,5,13,16,19,23), fire=paint(15,20,5,14,20,18,23);
  const velvet=paint(2,11,9,0,0,16,30), dark=paint(37,5,4,1,1,22,6);
  const red=paint(39,0,9,3,3,12,13), hearts=paint(13,4,15,16,0,32,16);
  if (![gold,fire,velvet,dark,red,hearts].every(Boolean)) return quads;
  const mats={gold,fire,velvet,dark,red,hearts}, towers=[], removed=new Set();
  // Each tower had three faces of the same painted cylinder floating a
  // tile either side of its blocked centre. The original footing is 1x1.
  for (const x of [29,49]) for (const z of [35,49]) {
    const col=(x-1)/2, row=(z-1)/2;
    if (grid.tile(col,row,2)!==961 || grid.anyPassable(col,row)) return quads;
    const stack=quads.filter(q=>!q.solid && !q.detail && q.atlas===0 &&
      Math.abs(q.c[2]-z)<1 && Math.abs(q.c[0]-x)<3);
    const front=[3,5,7].map(y=>stack.find(q=>q.n[2]===1 && q.c[0]===x && q.c[1]===y));
    if (stack.length!==40 || !front.every(Boolean)) return quads;
    for (const q of stack) removed.add(q);
    towers.push([x,z,front]);
  }
  const out=quads.filter(q=>!removed.has(q));
  const shop=workshop(out,picture,prepare);
  const {beam,post,face,lamp}=shop;
  for (const [x,z,front] of towers) rook(shop,x,z,front,mats);
  for (const z of [35,49]) for (const s of [-1,1]) {
    const a=39+s*9, b=39+s*5.7;
    for (const [dy,w,colour] of [[0,.61,red],[-.37,.14,gold],[.37,.14,gold]]) {
      beam([a,5.6+dy,z],[b,8.52+dy,z],w,.53,colour);
      beam([b,8.52+dy,z],[39,9.52+dy,z],w,.53,colour);
    }
    post(b,z,7.46,8.8,.13,.13,gold);
    lamp(b,6.58,z,gold,fire);
  }
  // QueenslandStage owns the glass canopy above the rooks and lamps.
  // The actual theatre door is event 14 on (19,3).
  for (const x of [36.36,41.64]) {
    post(x,6.13,0,6.43,.57,.32,dark);
    for (const y of [.35,4.5,6.1]) post(x,6.13,y,y+.23,.78,.48,gold);
    lamp(x,3.54,6.58,gold,fire);
    beam([x,6.4,6.29],[39,7.73,6.29],.37,.53,gold);
  }
  face([39,6.12,6.39],[1,0,0],[0,1,0],[0,0,1],1.36,1.36,hearts);
  return tentEntrance(grid,out,prepare);
}

// e15 triggers against the closed row 7. The VR tent instead straddled
// the walkable landing at row 8, enclosing visitors on return from 173.
export function tentEntrance(grid,quads,prepare) {
  for (let x=5;x<=9;x++) {
    if (grid.tile(x,8,2)!==539+x || grid.anyPassable(x,7) ||
        (x>=6 && !grid.anyPassable(x,8))) return quads;
  }
  const panels=quads.filter(q=>!q.solid && !q.detail && q.atlas===0 &&
    q.c[0]>10 && q.c[0]<20 && q.c[2]>16 && q.c[2]<18 && q.c[1]>=5 && q.c[1]<=13);
  if (panels.length!==48) return quads;
  const found=new Set();
  for (const {c:[x,y,z],n:[a,,b]} of panels) {
    const col=Math.floor(x/2);
    if (b===1 || b===-1) {
      if (Math.abs(z-17-b*.98)>.001 || (y>9 && (col===5 || col===9))) return quads;
    } else if (Math.abs(a)!==1 || Math.abs(x-15-a*4.98)>.001 || y>9 || z!==17) return quads;
    if (![5,7,9,11,13].includes(y)) return quads;
    found.add([col,y,a,b].join());
  }
  if (found.size!==48) return quads;
  // Set the roof back on both slopes. Keep the printed sides joined at
  // the shoulders and avoid showing the opposite doorway through the cloth.
  const tent=new Set(panels);
  return quads.map(q=>{
    if (!tent.has(q)) return q;
    // The hem occupies just the first eight pixels of the bottom tiles.
    // Trim the transparent margin and lower the whole skin by that amount.
    const p=q.p.map(([x,y,z])=>[x,Math.max(4,y-1.5),15+(z-17)*(1-Math.max(0,y-8)*.13)]);
    const uv=q.c[1]===5 ? q.uv.map(([u,v],k)=>[u,q.p[k][1]===4?v-24:v]) : q.uv;
    const [a,,b]=q.n;
    const n=[a,b && q.c[1]>8 ? .98*.13 : 0,b];
    return prepare({...q,p,uv,n,both:false,detail:true,decal:true});
  });
}

function rook({turned,face,post},x,z,[wall,window,roof],{gold,fire,hearts}) {
  const ashlar=sample(wall,6,0,25,32), eaves=sample(wall,5,22,24,29);
  const slate=sample(roof,2,1,25,24), sill=sample(window,5,4,23,24);
  turned(x,z,0,.98,[[.27,.98,eaves],[.53,.81,ashlar],[2.7,.81,ashlar],
    [3.51,1.33,ashlar],[4.89,1.33,ashlar],[5.01,1.46,eaves],[6.68,1.46,sill],
    [6.82,1.68,eaves],[6.99,1.72,gold],[7.74,1.28,slate],[10.12,.09,slate]],gold);
  post(x,z,10.07,10.84,.11,.11,gold);
  post(x,z,10.71,10.93,.26,.26,fire);
  for (const s of [-1,1]) {
    face([x,3.63,z+s*1.34],[s,0,0],[0,1,0],[0,0,s],.98,.98,hearts);
    face([x,5.85,z+s*1.47],[s,0,0],[0,1,0],[0,0,s],.43,.47,fire,true);
    face([x+s*1.47,5.85,z],[0,0,-s],[0,1,0],[s,0,0],.43,.47,fire,true);
  }
}

// Single-sided cloth or wood panel. Vertices run around the visible face
// beginning at the top left in the original tile.
function panel(quads,prepare,p,n,[l,t,r,v]) {
  quads.push(prepare({p,n,uv:[[l,t],[l,v],[r,v],[r,t]],
    atlas:0,solid:false,both:false,decal:true,detail:true,lampGain:1}));
}

// A gathered valance, with the braid following both the sag and the
// projection of the cloth. Each fold uses one strip of the local velvet.
function valance(quads,prepare,x,z,y,w,h,velvet,gold) {
  const rod=typeof y==='function'?y:()=>y;
  function strip(a,b,base,colour) {
    const [ax,ay,az]=a, [bx,by,bz]=b;
    const top=base===null ? rod(ax) : ay+base, end=base===null ? rod(bx) : by+base;
    panel(quads,prepare,[[ax,top,az],a,b,[bx,end,bz]],[az-bz,0,bx-ax],colour);
  }
  const knot=i=>{
    const f=i/8, curve=Math.sin(Math.PI*f);
    return [x+w*f,rod(x+w*f)-h*(.42+.58*curve),z+h*(curve*.14+(i%2)*.036)];
  };
  for (let i=0; i<8; i++) {
    const a=knot(i), b=knot(i+1);
    strip(a,b,null,velvet);
    strip([a[0],a[1]-.14,a[2]],[b[0],b[1]-.14,b[2]],.14,gold);
  }
}

function theatre(grid,quads,picture,prepare) {
  if (grid.w!==35 || grid.h!==40 || grid.map.tileset_id!==96 ||
      grid.tile(17,11,2)!==767 || grid.tile(17,8,1)!==3440 ||
      !grid.anyPassable(5,5) || !grid.anyPassable(6,5)) return quads;
  const shop=workshop(quads,picture,prepare);
  const {paint,post,beam,turned,face}=shop;
  const gold=paint(9,11,12,10,14,20,19), velvet=paint(9,7,12,0,0,30,27);
  const dark=paint(6,1,29,1,28,30,31), fire=paint(7,0,25,24,1,30,9);
  if (![gold,velvet,dark,fire].every(Boolean)) return quads;
  // Keep the stage clear up to the client's pelmet and chandelier chains.
  for (const x of [7,63]) {
    post(x,22.9,1.2,9.35,1.36,1.3,velvet);
    for (const y of [1.32,1.62,3.8,8.73,9.04]) post(x,22.9,y,y+.2,1.55,1.58,gold);
  }
  // The spotlight cue and jump at (17,8) face the player at (17,12).
  // Keep the entire view of Prickett clear, including the front lip.
  for (const y of [.23,.79]) beam([6,y,24.02],[64,y,24.02],.063,.09,gold);
  for (let x=8; x<64; x+=2) {
    if (Math.abs(x-35)<4) continue;
    turned(x,23.68,1.21,.26,[[1.31,.24,dark],[1.39,.19,gold]],gold);
    face([x,1.38,23.73],[1,0,0],[0,1,0],[0,0,1],.21,.22,fire,true);
  }
  // Hang every fold from the same bowed rib, including the steep ends.
  const rail=x=>{
    const f=Math.abs(x-35)/29;
    const i=bow.findIndex(([r])=>r>f);
    const [a,u]=bow[i-1], [b,v]=bow[i];
    return 8.86+6.43*(u+(v-u)*(f-a)/(b-a));
  };
  // The vault was replaced by the taller ceiling in QueenslandStage.
  // Keep the rib on the two stage posts, following the original braid.
  for (const sign of [-1,1]) {
    const points=bow.map(([r,h])=>[35+sign*r*29,8.86+6.43*h,22.17]);
    for (let k=1;k<points.length;k++) beam(points[k-1],points[k],.38,.42,dark);
    post(35+28*sign,22.54,8.83,10.19,.74,1.14,gold);
  }
  for (let i=0; i<7; i++) valance(quads,prepare,7+i*8,22.17,rail,8,2.26,velvet,gold);
  for (const z of [36,51,66]) for (const x of [21.95,48.05]) {
    post(x,z,9.01,20.96,.1,.1,dark);
    post(x,z,20.73,21.01,.54,.54,gold);
    turned(x,z,8.08,.16,[[8.62,1.66,gold],[8.95,1.71,dark],[9.05,1.77,gold]],gold);
    for (let i=0; i<8; i++) {
      const t=i*Math.PI/4, a=x+1.49*Math.sin(t), b=z+1.49*Math.cos(t);
      post(a,b,9.05,9.43,.15,.15,fire);
      face([a,9.43,b],[1,0,0],[0,1,0],[0,0,1],.15,.22,fire,true);
      face([a,9.43,b],[-1,0,0],[0,1,0],[0,0,-1],.15,.22,fire,true);
    }
  }
  // Frame the two backstage transfer tiles (167/e2 and e3) from outside.
  for (const x of [9.78,14.22]) post(x,12.18,1.2,6.42,.4,.36,gold);
  beam([9.51,6.48,12.25],[14.49,6.48,12.25],.36,.71,gold);
  return quads;
}

// In the little circus the stair cutouts are painted into the yuka floor.
// Set the footlights on the lip only, preserving both ramps to the chest.
function circus(grid,quads,picture,prepare) {
  if (grid.w!==25 || grid.h!==22 || grid.map.tileset_id!==1 ||
      grid.map.parallax_name!=='yukaparallaxes_14' || grid.tile(12,7,2)!==336 ||
      ![7,8,16,17].every(x=>grid.anyPassable(x,7))) return quads;
  const {paint,beam,post,face,turned}=workshop(quads,picture,prepare);
  const gold=paint(23,11,32,1,1,30,3), fire=paint(24,11,33,1,22,4,26);
  const velvet=paint(24,1,33), purple=paint(24,11,33,16,6,30,14);
  if (![gold,fire,velvet,purple].every(Boolean)) return quads;
  // Suspend the centre lamp from the single radial tent in QueenslandStage.
  post(25,22,10.05,21.6,.18,.18,gold);
  turned(25,22,9.24,.21,[[10.1,1.53,purple],[10.23,1.66,gold]],gold);
  // From the stage at (11,6), leave the foot of the flame at (12,11)
  // visible over the rail. Both stairheads meet it at the same height.
  const rail=2.28;
  for (const x of [13.81,18.19,31.81,36.19]) {
    beam([x,rail,14.18],[x,1.69,15.83],.16,.13,gold);
    for (const [z,y] of [[14.18,rail],[15.83,1.69]])
      post(x,z,1.37,y+.13,.21,.21,gold);
  }
  for (const [a,b] of [[10,14],[18,32],[36,42]]) {
    beam([a,.33,16],[b,.33,16],.15,.13,gold);
    beam([a,1.29,16],[b,1.29,16],.14,.18,gold);
    // Tile 336 closes the lip between the ramps from both directions.
    // Give the footlights sockets and link the stair rails on stage.
    let closed=true;
    for (let x=a+1; x<b; x+=2) {
      const col=(x-1)/2;
      if (grid.tile(col,7,2)!==336 || grid.anyPassable(col,7)) closed=false;
      post(x,16.06,.38,1.24,.44,.17,purple);
      post(x,16.12,.57,.89,.33,.15,gold);
      face([x,.62,16.2],[1,0,0],[0,1,0],[0,0,1],.22,.22,fire,true);
    }
    if (!closed) continue;
    beam([a+.15,rail,14.18],[b-.15,rail,14.18],.11,.14,gold);
    for (let x=a+.19;x<b;x+=2) {
      post(x,14.18,1,rail+.02,.12,.12,purple);
      post(x,14.18,1.43,1.54,.19,.19,gold);
    }
    post(b-.19,14.18,1,rail+.02,.12,.12,purple);
  }
  for (let x=10; x<42; x+=4)
    valance(quads,prepare,x,10.36,11.31,4,1.96,purple,gold);
  // A pair of tied curtains in the narrow entry. Keep the centre line
  // open to the flame at (12,11) and to the return transfer at (12,19).
  for (const x of [23.68,26.32]) {
    post(x,31.93,0,7.53,.61,.53,velvet);
    for (const y of [.27,2.19,2.4,6.53]) post(x,31.93,y,y+.12,.64,.59,gold);
  }
  valance(quads,prepare,24,32.13,7.46,2,1.63,purple,gold);
  return quads;
}

// Four 2x2 coffins were flat pictures folded into hollow tables. Sample
// the lid, rim and cross from their opaque parts before retiring the sides.
function hauntedRoom(grid,quads,picture,prepare) {
  if (grid.w!==30 || grid.h!==20 || grid.map.tileset_id!==41 ||
      !grid.anyPassable(16,5) || grid.tile(16,5,1)!==4324) return quads;
  const coffins=[[22,12],[18,16],[22,24],[18,26]];
  for (const [x,z] of coffins) for (let i=0; i<2; i++) for (let j=0; j<2; j++) {
    const a=x/2-1+i, b=z/2-1+j;
    if (grid.tile(a,b,2)!==970+i+8*j || grid.anyPassable(a,b)) return quads;
  }
  const old=quads.filter(({c:[x,y,z],atlas,detail,solid})=>!solid && !detail &&
    atlas===0 && x>=16 && x<=24 && y>.44 && y<.91 && z>=10 && z<28);
  const piece=z=>old.find(q=>q.n[1]===1 && q.c[0]===17 && Math.abs(q.c[2]-z)<.01);
  const head=piece(15.125), foot=piece(16.844);
  if (old.length!==42 || !head || !foot) return quads;
  const iron=sample(foot,23,11,30,18), lead=sample(head,18,8,22,17);
  const silver=sample(head,29,10,32,18);
  const out=quads.filter(q=>!old.includes(q));
  const {paint,post,beam,lamp}=workshop(out,picture,prepare);
  const wood=paint(29,1,10,3,26,27,32), stone=paint(31,3,10,6,6,24,24);
  const ember=paint(33,5,10,12,16,15,19);
  if (!wood || !stone || !ember) return quads;
  for (const [x,z] of coffins) {
    const ring=(y,k)=>[[-.67,-1.69],[-.96,-.66],[-.57,1.58],[.57,1.58],[.96,-.66],[.67,-1.69]]
      .map(([dx,dz])=>[x+dx*k,y,z+dz*k]);
    const lid=ring(.93,1);
    for (const [lo,hi,k,m] of [[0,.75,1,iron],[.75,.93,1,lead]]) {
      const low=ring(lo,k), high=ring(hi,k);
      for (let i=0; i<6; i++) {
        const j=(i+1)%6;
        panel(out,prepare,[high[i],low[i],low[j],high[j]],
          [high[i][2]-high[j][2],0,high[j][0]-high[i][0]],m);
      }
    }
    for (const i of [0,1]) panel(out,prepare,[lid[i],lid[i+1],lid[4-i],lid[5-i]],[0,1,0],lead);
    post(x,z-.23,.93,1.04,.17,1.93,silver);
    post(x,z-.66,.93,1.05,1.06,.17,silver);
  }
  // The key door (event 15) and Prickett (20) share a two-block lane.
  // Frame the demon mask and the barred window without covering the events.
  for (const x of [31.55,34.45]) {
    post(x,10.15,0,4.35,.49,.32,stone);
    for (const y of [.12,3.8]) post(x,10.15,y,y+.24,.69,.43,wood);
    beam([x,4.22,10.15],[33,5.86,10.15],.39,.38,stone);
    lamp(x,2.67,10.5,iron,ember);
  }
  for (let x=26.28; x<28; x+=.36) post(x,10.08,1.59,3.29,.085,.12,iron);
  for (const y of [1.52,3.31]) post(27,10.08,y,y+.17,2.23,.42,stone);
  for (let z=13; z<=31; z+=6) {
    beam([16.08,5.42,z],[43.9,5.42,z],.41,.4,wood);
    for (const [x,s] of [[16.1,1],[43.9,-1]])
      beam([x,3.68,z],[x+s*2.39,5.47,z],.33,.36,wood);
  }
  return parlour(grid,out,picture,prepare,wood);
}

// The middle cushion is also a walkable floor tile. Recess the seat there,
// keeping only the tufted back against the wall at standing height.
function parlour(grid,quads,picture,prepare,wood) {
  const tiles=[[5,621],[6,629],[7,637],[10,662],[11,670],[12,678],[13,662],[14,670],[15,678]];
  if (tiles.some(([z,id])=>grid.tile(21,z,2)!==id || grid.anyPassable(21,z)!==[6,10,13].includes(z)))
    return quads;
  const old=quads.filter(({c:[x,,z],solid,atlas,detail})=>
    !solid && !detail && atlas===0 && x===43 && [11,15,25,31].includes(z));
  const front=(z,y)=>old.find(q=>q.n[2]===1 && q.c[2]===z && q.c[1]===y);
  const arm=front(11,1), side=front(25,1), door=front(25,3);
  if (old.length!==16 || !arm || !side || !door) return quads;
  const out=quads.filter(q=>!old.includes(q));
  const {paint,post}=workshop(out,picture,prepare);
  const cloth=paint(43,0,13,1,1,18,31), brass=sample(arm,2,14,18,18);
  const cherry=sample(side,5,0,27,25), oak=sample(door,3,1,29,18);
  if (!cloth) return quads;
  post(43.83,13,0,2.1,.29,5.75,wood);
  post(43,13,0,.2,1.8,5.65,cloth);
  for (const z of [11.1,13,14.9]) {
    post(43.79,z,.17,2.05,.32,1.85,cloth);
    post(43.87,z,2.04,2.15,.24,1.89,brass);
    if (z===13) continue;
    post(43,z,.17,.59,1.81,1.78,cherry);
    post(42.97,z,.59,.79,1.84,1.77,cloth);
    const end=z<13?10.32:15.68;
    for (const x of [42.25,43.58]) post(x,end,.17,1.23,.2,.24,wood);
    post(42.95,end,1.19,1.36,1.77,.3,brass);
  }
  for (const z of [24,30]) {
    post(43.13,z,.16,4.14,1.46,3.54,cherry);
    for (const y of [0,2.04,4.12]) post(43.12,z,y,y+.2,1.63,3.76,wood);
    for (const s of [-1,1]) {
      for (const y of [.27,2.31]) post(42.36,z+s*.85,y,y+1.67,.17,1.61,oak);
      post(42.18,z+s*.23,1.7,1.91,.26,.18,brass);
    }
  }
  return out;
}

// The park beyond the stairs. The carousel was just two tall boards
// at its front edge, with the horses, flags and canopy painted on them.
function rides(grid,quads,picture,prepare) {
  const removed=new Set(), art=[];
  for (const [x,z,id,count] of [[21,79,619,128],[35,73,556,24],[45,71,535,24],
    [39,81,532,18],[49,79,529,18]]) {
    if (grid.tile((x-1)/2,(z-1)/2,2)!==id || grid.anyPassable((x-1)/2,(z-1)/2)) return quads;
    const stack=quads.filter(({c:[a,,b],solid,detail,atlas})=>!solid && !detail && atlas===0 &&
      (count===18 ? (a===x && Math.abs(b-z)<=2) || (b===z && Math.abs(a-x)<=2) :
        Math.abs(b-z)<1 && Math.abs(a-x)<(count===128?7:3)));
    const centre=stack.filter(q=>q.n[2]===1 && q.c[0]===x).sort((a,b)=>a.c[1]-b.c[1]);
    if (stack.length!==count || centre.length!==(count===128?8:3)) return quads;
    for (const q of stack) removed.add(q);
    art.push(centre);
  }
  const out=quads.filter(q=>!removed.has(q));
  const shop=workshop(out,picture,prepare);
  carousel(out,picture,prepare,shop,art[0]);
  tea(out,prepare,shop,art);
  return out;
}

// The rim and striped roof must share all their vertices. A sixteen-sided
// skirt on an eight-sided drum leaves slits of sky visible from below.
function striped(out,prepare,x,z,y,r,bands,underside) {
  const edge=(i,h,d)=>[x+d*Math.sin(i*Math.PI/8),h,z+d*Math.cos(i*Math.PI/8)];
  if (underside) for (let i=0; i<16; i+=2) panel(out,prepare,
    [edge(i+2,y,r),edge(i+1,y,r),edge(i,y,r),[x,y,z]],[0,-1,0],underside);
  for (const [h,d,colour,alternate=colour] of bands) {
    for (let i=0; i<16; i++) {
      const t=(i+.5)*Math.PI/8;
      panel(out,prepare,[edge(i,h,d),edge(i,y,r),edge(i+1,y,r),edge(i+1,h,d)],
        [Math.sin(t),(r-d)*Math.cos(Math.PI/16)/(h-y),Math.cos(t)],i%2?alternate:colour);
    }
    y=h;
    r=d;
  }
}

function carousel(out,picture,prepare,{post,turned},art) {
  const ivory=sample(art[5],1,2,7,23), red=sample(art[5],23,3,29,25);
  const gold=sample(art[0],3,14,30,26), deck=sample(art[1],5,1,16,10);
  const blue=sample(art[3],17,1,21,6), black=sample(art[1],6,9,13,16);
  const x=21, z=73.1;
  turned(x,z,.02,5.21,[[.25,5.25,gold],[.51,5.04,deck],[.63,5.1,gold]],deck);
  turned(x,z,.62,1.51,[[1.31,1.48,gold],[1.55,1.04,red],[4.74,1.04,ivory],[5.3,1.6,gold]],gold);
  striped(out,prepare,x,z,5.13,5.53,[
    [5.32,5.69,gold],[5.97,5.75,red],[6.26,5.88,gold],[9.83,.22,ivory,red]],deck);
  const point=(t,y,r)=>[x+r*Math.sin(t),y,z+r*Math.cos(t)];
  for (let i=0; i<16; i++) {
    const t=i*Math.PI/8, [a,,b]=point(t,0,5.72);
    post(a,b,5.39,5.93,.36,.36,i%2?ivory:blue);
    const [c,,d]=point(t,0,4.76);
    post(c,d,.59,1.59,.13,.13,ivory);
  }
  turned(x,z,9.68,.46,[[9.97,.55,gold],[10.43,.2,gold],[10.96,.04,gold]],gold);
  for (let i=0; i<6; i++) {
    const t=(i+.28)*Math.PI/3, [a,,b]=point(t,0,3.54);
    post(a,b,.62,5.34,.11,.11,gold);
    pony(out,picture,prepare,a,1.98+.43*(i%2),b,t,ivory,i%2?red:blue,black,gold);
  }
}

function tangent(out,picture,prepare,x,y,z,t) {
  const rotate=([a,b,c])=>[a*Math.cos(t)+c*Math.sin(t),b,c*Math.cos(t)-a*Math.sin(t)];
  return workshop(out,picture,q=>prepare({...q,n:rotate(q.n),
    p:q.p.map(v=>rotate(v).map((u,i)=>u+[x,y,z][i]))}));
}

// Each jumping horse faces along the tangent, with one foreleg raised.
function pony(out,picture,prepare,x,y,z,t,coat,saddle,hoof,gold) {
  const {beam,post}=tangent(out,picture,prepare,x,y,z,t);
  post(0,0,-.3,.24,1.45,.57,coat);
  post(-.11,0,-.14,.33,.79,.64,saddle);
  beam([.49,.02,0],[.8,.85,0],.46,.46,coat);
  beam([.71,.82,0],[1.29,.57,0],.36,.41,coat);
  beam([.37,.33,0],[.64,1,0],.19,.47,saddle);
  beam([-.61,.11,0],[-1.28,-.38,0],.25,.25,saddle);
  for (const s of [-1,1]) {
    const d=s*.2;
    post(.77,d,.93,1.14,.13,.11,coat);
    post(.97,d,.8,.91,.08,.08,hoof);
    beam([.27,.1,d],[.38,-.24,d],.07,.27,gold);
    for (const leg of [-1,1]) {
      const knee=.68*leg+s*.16, foot=.88*leg-s*.26, down=leg*s>0?-.79:-1.09;
      beam([.51*leg,-.21,d],[knee,-.63,d],.18,.19,coat);
      beam([knee,-.63,d],[foot,down,d],.15,.16,coat);
      post(foot,d,down-.15,down+.05,.22,.21,hoof);
    }
  }
}

function tea(out,prepare,{beam,post,turned},art) {
  const white=sample(art[2][0],1,1,12,10), blue=sample(art[2][1],9,14,15,20);
  const inside=sample(art[1][1],1,4,9,13), steel=sample(art[1][1],15,3,18,19);
  for (const [x,z,s,id] of [[35,72,-1,1],[39,80,1,3],[49,78,1,4]]) {
    const colour=sample(art[id][1],3,26,13,31), dish=sample(art[id][0],6,16,26,24);
    turned(x,z,.03,1.79,[[.23,1.9,dish],[.37,1.99,dish]],dish);
    turned(x,z,.37,.73,[[.65,1.01,colour],[1.45,1.51,colour],
      [2.28,1.67,colour],[2.39,1.54,dish]]);
    turned(x,z,1.01,1.22,[[1.13,1.25,inside]],inside);
    for (let i=0; i<8; i++) {
      const a=i*Math.PI/4,b=a+Math.PI/4, v=(t,h,r)=>[x+r*Math.sin(t),h,z+r*Math.cos(t)];
      panel(out,prepare,[v(b,2.39,1.54),v(b,1.13,1.25),v(a,1.13,1.25),v(a,2.39,1.54)],
        [-Math.sin((a+b)/2),.21,-Math.cos((a+b)/2)],inside);
    }
    beam([x+s*1.52,2.15,z],[x+s*2.08,2.22,z],.2,.26,colour);
    beam([x+s*2.08,2.22,z],[x+s*2.18,1.58,z],.2,.26,colour);
    beam([x+s*2.18,1.58,z],[x+s*1.38,1.34,z],.2,.26,colour);
    post(x,z,1.13,2.66,.15,.15,steel);
    turned(x,z,2.59,.65,[[2.68,.67,white]],steel);
  }
  // Blue porcelain pot at the back, with its handle facing the crates.
  turned(45,70,0,.81,[[.27,1.16,white],[1.56,1.43,white],[3.38,1.29,white],
    [3.53,1.28,blue],[3.85,.94,white],[4,.97,blue],[4.46,.23,white],[4.78,.18,blue]],blue);
  beam([44,1.35,70],[43.07,2.68,70],.67,.66,white);
  beam([43.12,2.48,70],[42.62,3.86,70],.45,.51,white);
  beam([42.62,3.74,70],[42.48,3.99,70],.49,.53,blue);
  beam([46.13,3.21,70],[47.26,3.42,70],.27,.31,blue);
  beam([47.26,3.42,70],[47.34,2,70],.27,.31,white);
  beam([47.34,2,70],[46.13,1.19,70],.27,.31,white);
}

// Both corridors use the same earth, animated floor and two-block width.
// Event 8 can switch the player to the longer copy without a fade. Keep
// the same framing either side of the transfer; no fixtures at Alice or
// Prickett, nor at the turns where the player needs to see sideways.
function passage(mapId,grid,quads,picture,prepare) {
  if (grid.w!==120 || grid.h!==35 || grid.map.tileset_id!==50 ||
      grid.tile(57,26,0)!==2768 || !grid.anyPassable(57,26)) return quads;
  const {paint,post,beam,face}=workshop(quads,picture,prepare);
  const wood=paint(115,1,52,5,4,10,24), iron=paint(115,1,52,3,28,28,32);
  const soil=paint(115,3,52,1,2,31,31), amber=paint(115,1,52,23,19,26,22);
  if (!wood || !iron || !soil || !amber) return quads;
  // Endpoints are inclusive cell numbers. Short overhead panels keep the
  // pitch of the original tiles, even over the eight corners of map 277.
  const runs=mapId===279 ? [[26,0,119,false]] : [
    [109,23,33,true],[23,101,108,false],[101,14,22,true],[14,102,109,false],
    [109,7,13,true],[7,81,108,false],[81,8,26,true],[26,6,80,false],[6,27,34,true]];
  const frames=[];
  for (const [row,start,end,ns] of runs) {
    for (let k=start; k<=end; k++) {
      const [x,z]=ns?[row,k]:[k,row];
      const tile=grid.tile(x,z,0);
      if (tile<2768 || tile>2771 || !grid.anyPassable(x,z)) return quads;
    }
  }
  for (const [row,start,end,ns] of runs) {
    const xyz=(k,d,y)=>ns ? [2*row+1+d,y,2*k+1] : [2*k+1,y,2*row+1+d];
    for (let k=start; k<=end; k++) {
      const [x,,z]=xyz(k,0,0);
      face([x,3.98,z-1],[1,0,0],[0,0,1],[0,-1,0],2,2,soil);
    }
    const marks=[];
    for (let k=mapId===279?119:end-2; k>=start+1; k-=4) {
      // Keep frames 54/58 and 111/115 in phase across the silent transfer.
      // Only the mirror needs the full span, including the sides.
      if (mapId===279 && Math.abs(k-29)<=2) continue;
      marks.push(k);
      frames.push({xyz,k,ns});
    }
    for (let i=1; i<marks.length; i++) {
      const a=marks[i-1], b=marks[i], mid=(a+b)/2;
      if (a-b>5) continue;
      for (const sign of [-1,1]) {
        const d=sign*.86, y=sign>0 ? 2.92 : 3.64;
        beam(xyz(a,d,3.63),xyz(mid,d,y),.1,.12,iron);
        beam(xyz(mid,d,y),xyz(b,d,3.63),.1,.12,iron);
      }
    }
  }
  for (const [index,{xyz,k,ns}] of frames.entries()) {
    for (const s of [-1,1]) {
      const [x,,z]=xyz(k,s*.91,0);
      post(x,z,0,3.6,.29,.29,wood);
      post(x,z,.13,.48,.34,.34,iron);
      beam(xyz(k,s*.92,2.77),xyz(k,s*.35,3.58),.21,.2,wood);
    }
    beam(xyz(k,-1.03,3.67),xyz(k,1.03,3.67),.36,.34,wood);
    if (index%3!==0) continue;
    const [x,,z]=xyz(k,-.4,0);
    post(x,z,3.34,3.55,.09,.09,iron);
    post(x,z,3.22,3.35,.35,.35,iron);
    post(x,z,2.77,2.85,.29,.29,iron);
    for (const s of [-1,1]) {
      const r=ns?[s,0,0]:[0,0,-s], n=ns?[0,0,s]:[s,0,0];
      face([x+.12*n[0],2.85,z+.12*n[2]],r,[0,1,0],n,.23,.37,amber,true);
    }
  }
  return quads;
}

// A single static throne is set into the north wall. The other six
// chair tiles are event graphics (2–7); leave those to the runtime.
function throneRoom(grid,quads,picture,prepare) {
  if (grid.w!==41 || grid.h!==30 || grid.map.tileset_id!==97 ||
      grid.tile(19,14,2)!==182 || grid.tile(19,15,2)!==190 ||
      !grid.anyPassable(19,15) || !grid.anyPassable(20,25)) return quads;
  for (const x of [18,20]) if (grid.anyPassable(x,15) || grid.anyPassable(x+1,25)) return quads;
  const old=quads.filter(({c:[x,y,z],atlas,detail,solid})=>!solid && !detail && atlas===0 &&
    ((z===31 && (x===37 || x===41) && (y===1 || y===3)) ||
     (z===51 && (x===39 || x===43) && (y===2 || y===4))));
  const crest=quads.find(q=>q.solid && q.atlas===0 && q.c[0]===39 && q.c[1]===1 && q.c[2]===30);
  const bars=old.find(q=>q.c[0]===39 && q.c[1]===4);
  if (!crest || !bars || old.length!==16) return quads;
  const {paint}=workshop(quads,picture,prepare);
  const purple=paint(39,0,31,2,2,30,19), velvet=paint(41,3,30);
  const dark=sample(bars,6,8,10,25), silver=sample(bars,2,1,29,4);
  if (!purple || !velvet) return quads;
  const out=quads.filter(q=>!old.includes(q));
  const shop=workshop(out,picture,prepare);
  const {beam,post,face,cutout,turned}=shop;
  // Keep the key check at (35,13) and all three exits at row 17 clear.
  // Only cover the flight if all twelve red carpet panels are still ramps.
  const steps=out.filter(q=>q.solid && q.atlas===0 && q.n[1]===1 &&
    q.c[0]>=69 && q.c[0]<=73 && q.c[2]>=29 && q.c[2]<=35);
  const gold=paint(73,-.5,29,25,23,29,28);
  if (gold && steps.length===12 && steps.every(q=>{
    const x=(q.c[0]-1)/2, z=(q.c[2]-1)/2;
    return grid.tile(x,z,0)===1616+x-34 && grid.anyPassable(x,z) &&
      q.p.every(([,h,v])=>Math.abs(h+v/2-14)<.001);
  })) stairwell(shop,71,28,0,4,dark,gold,velvet);
  // Raise the crest to the top of the backrest. The cushion remains a
  // walkable part of the floor between the two blocked arms.
  for (let i=0; i<3; i++)
    post(38.26+i*.74,30.17,.02,3.16,.74,.32,purple);
  face([39,2.38,30.36],[1,0,0],[0,1,0],[0,0,1],2.22,2.22,sample(crest));
  for (const s of [-1,1]) {
    const x=39+s*1.52;
    const painted=old.filter(q=>q.n[2]===1 && q.c[0]===39+s*2 && q.c[2]===31);
    for (const q of painted)
      cutout([39+s*2,q.c[1]-1,31.89],[1,0,0],[0,1,0],[0,0,1],2,2,sample(q));
    post(x,30.52,.04,3.84,.59,.78,dark);
    post(x,30.94,1.58,3.31,.32,.14,silver);
    for (const y of [.23,1.06,3.41,3.82]) post(x,30.59,y,y+.16,.85,.98,silver);
    post(x,31.17,.98,1.18,.68,1.26,silver);
    post(x,31.47,.05,1.13,.37,.45,dark);
    turned(x,30.57,3.98,.34,[[4.21,.2,dark],[4.62,.03,silver]],silver);
  }
  // Lancet windows on either side of the rose.
  for (const x of [34,48]) {
    for (const s of [-1,1]) {
      const edge=x+s*1.89;
      post(edge,30.12,0,5.63,.18,.19,dark);
      beam([edge,5.54,30.12],[x+s*1.33,7.23,30.12],.19,.18,dark);
      beam([x+s*1.33,7.23,30.12],[x,7.84,30.12],.19,.18,dark);
    }
    beam([x-2,.35,30.13],[x+2,.35,30.13],.2,.37,silver);
  }
  // Keep the flame at (20,25) and all five steps of event 15 visible.
  for (const x of [39,43]) {
    for (const y of [1.12,2.99,4.87]) post(x,51,y-.11,y+.11,1.92,.59,silver);
    for (let i=-2; i<=2; i++) post(x+i*.42,51,1.13,4.92,.13,.26,dark);
    for (const s of [-1,1]) post(x+.86*s,51,1,5.72,.24,.46,dark);
  }
  beam([38,5.67,51],[44,5.67,51],.31,.7,silver);
  vault(shop,41,13,6,11.23,29,48,[31,39,47],{velvet,dark,gold:silver});
  for (const z of [48,52,56]) face([41,5.97,z],[1,0,0],[0,0,1],[0,-1,0],6,4,velvet);
  return out;
}

// These halls share the narrow curtain entrance, but not the scene on
// the back wall. On 173 the bear is part of that painting, all the way
// up to the ninth block. On 274 event 4 walks through the audience.
function smallStage(mapId,grid,quads,picture,prepare) {
  const toys=mapId===173;
  if (grid.w!==26 || grid.h!==22 || grid.map.tileset_id!==1 ||
      grid.map.parallax_name!==(toys?'yukaparallaxes_11':'yukaparallaxes_15') ||
      grid.tile(11,13,2)!==336 || grid.tile(13,13,2)!==336 || !grid.anyPassable(12,13)) return quads;
  const shop=workshop(quads,picture,prepare);
  const {paint,post,beam,face}=shop;
  const velvet=paint(24,1,31,2,2,29,25), dark=paint(23,11,26,1,9,30,30);
  const gold=paint(23,11,26,0,0,31,1), purple=paint(24,11,31,5,4,26,15);
  const star=paint(25,9,14,1,toys?3:13,4,toys?5:15);
  if (![velvet,dark,gold,purple,star].every(Boolean)) return quads;
  // The static projector is centred on a 32x64 frame. Its feet end
  // twenty pixels above the floor on both planes. The audience route
  // turns east one tile before the projector, at (12,10).
  const projector=grid.map.events?.get(2);
  const page=projector?.pages[0];
  if (!toys && projector?.x===12 && projector.y===9 && projector.pages.length===1 &&
      page.priority_type===1 && !page.through && page.graphic.character_name==='!Other_illust_5' &&
      page.graphic.character_index===4 && page.graphic.direction===2) {
    shop.turned(25,19,0,.79,[[.13,.77,dark],[.21,.64,gold],[.38,.35,purple],
      [.95,.31,dark],[1.11,.61,purple]],dark);
    post(25,19,1.1,1.26,1.63,1.63,dark);
    post(25,19,1.14,1.19,1.66,1.66,gold);
  }
  vault(shop,26,16,10.03,1.79,14,26,[15,25.5],{velvet:dark,dark:purple,gold});
  face([25,5.87,26],[1,0,0],[0,0,1],[0,-1,0],2,8,dark);
  valance(quads,prepare,24,26.35,5.87,2,1.28,purple,gold);
  for (const s of [-1,1]) {
    const x=25+s*1.1;
    post(x,26.15,0,5.94,.55,.49,velvet);
    for (const y of [.23,1.92,2.1,4.87]) post(x,26.15,y,y+.12,.69,.61,gold);
    beam([x,3.8,26.28],[x,4.93,28.46],.13,.14,purple);
    for (const z of [27.2,29.8,32.4]) {
      post(x,z,0,5.86,.42,.49,velvet);
      post(x,z,2.26,2.36,.51,.51,gold);
      face([25+s*.87,2.52,z],[0,0,s],[0,1,0],[-s,0,0],.21,.38,star,true);
    }
    const a=26+s*15.84;
    for (const z of [15.3,24.5]) {
      post(a,z,0,10.12,.33,.51,velvet);
      for (const y of [.12,2.83,9.37]) post(a,z,y,y+.19,.44,.61,gold);
    }
  }
  for (let x=10; x<42; x+=4) if (!toys || Math.abs(x+2-26)>6)
    valance(quads,prepare,x,14.18,10.66,4,toys?1.48:2.26,purple,gold);
  return quads;
}

// East: the top half of the timber sign was combined with the animated
// water two cells behind it. West: the six pointed stakes were paper thin.
function moat(mapId,grid,quads,picture,prepare) {
  const east=mapId===260;
  if (grid.map.tileset_id!==94 || grid.w!==(east?25:40) || grid.h!==(east?35:25)) return quads;
  const old=[], posts=[];
  for (const x of east?[7]:[73,75,77]) for (const z of east?[15]:[15,21]) {
    const col=(x-1)/2,row=(z-1)/2;
    if (grid.tile(col,row,2)!==(east?46:16) || grid.anyPassable(col,row)) return quads;
    const pair=quads.filter(q=>!q.solid && !q.detail && q.atlas===0 && q.c[2]===z && q.c[0]===x);
    if (pair.length!==4 || !pair.some(q=>q.n[2]===1 && q.c[1]<1)) return quads;
    old.push(...pair);
    posts.push([x,z]);
  }
  const out=quads.filter(q=>!old.includes(q));
  const {paint,post,beam,turned,lamp}=workshop(out,picture,prepare);
  const wood=sample(old.find(q=>q.n[2]===1 && q.c[1]<1),14,1,18,29);
  const iron=east?paint(1,0,17,14,9,20,22):paint(70,1,13,2,22,29,30);
  const brass=east?paint(12,1,11,7,3,23,6):paint(70,1,13,3,3,27,9);
  if (!iron || !brass) return quads;
  for (const [x,z] of posts) {
    const top=east?5.36:3.03;
    post(x,z,-.49,top,.49,.5,wood);
    for (const y of [.15,1.22,top-.36]) post(x,z,y,y+.16,.57,.58,iron);
    if (east) {
      beam([6.74,5.12,z],[9.83,5.12,z],.28,.39,wood);
      beam([7,3.98,z],[8.18,5.17,z],.16,.2,wood);
      for (const a of [8.14,9.37]) post(a,z,4.14,5.04,.09,.09,iron);
      post(8.76,z,3.28,4.43,1.86,.19,wood);
      for (const y of [3.28,4.32]) post(8.76,z,y,y+.12,2.01,.26,brass);
      lamp(x,3.68,z+.47,iron,brass);
    } else {
      turned(x,z,top,.34,[[top+.21,.33,brass],[top+.86,.036,wood]],brass);
      if (x!==77) for (const y of [.26,1.31]) {
        beam([x,y,z],[x+1,y-.21,z],.09,.12,iron);
        beam([x+1,y-.21,z],[x+2,y,z],.09,.12,iron);
      }
    }
  }
  // The channels meet transfer cells in both rows, at either end.
  for (const [z,a,b] of east?[[15.82,.05,12],[20.18,.05,10]]:[[15.82,70,79.95],[20.18,68,79.95]]) {
    beam([a,.08,z],[b,.08,z],.32,.32,iron);
    for (let x=a+.6; x<b; x+=2) post(x,z,.24,.31,.33,.31,brass);
  }
  const park=roundabout(grid,out,picture,prepare,east);
  if (!east) return park;
  const arch=balloonArch(grid,park,picture,prepare,37);
  return cinema(grid,arch,picture,prepare);
}

// At the eastern end the striped canopy stands on three separate feet.
// In the western park the same sort of canopy carries a set of swings.
function roundabout(grid,quads,picture,prepare,east) {
  const x=east?24:11, z=east?16.5:39, row=east?19:43;
  const feet=east?[[8,7,872],[9,7,873],[14,7,878],[15,7,879],[11,8,883],[12,8,884],[11,9,891],[12,9,892]]:
    [[4,18,987],[5,18,988],[6,18,989],[4,19,995],[5,19,996],[6,19,997],[4,20,1003],[5,20,1004],[6,20,1005]];
  if (feet.some(([i,j,id])=>grid.tile(i,j,2)!==id || grid.anyPassable(i,j))) return quads;
  const old=quads.filter(({c:[a,,b],solid,atlas,detail})=>!solid && !detail && atlas===0 &&
    Math.abs(b-row)<1 && Math.abs(a-x)<(east?8:7));
  const col=a=>old.filter(q=>q.n[2]===1 && q.c[0]===a).sort((a,b)=>a.c[1]-b.c[1]);
  const art=col(east?23:11), twin=east?col(25):art;
  if (old.length!==(east?166:173) || art.length!==(east?10:11) || twin.length!==art.length) return quads;
  const bronze=sample(art[0],3,6,26,14);
  const gold=east?sample(art[0],9,20,30,26):sample(art[3],2,7,5,23);
  const trim=east?sample(art[5],8,20,27,28):sample(art[5],8,6,23,21);
  const stripe=east?sample(art[2],25,4,28,25):sample(art[3],8,7,12,23);
  const accent=east?sample(art[2],21,4,23,26):gold;
  const white=east?sample(art[5],1,1,16,6):sample(art[8],20,4,23,25);
  const colour=east?sample(twin[7],1,1,15,28):sample(art[7],3,3,14,24);
  const out=quads.filter(q=>!old.includes(q));
  const {turned}=workshop(out,picture,prepare);
  const r=east?7.34:6.42;
  function support(a,b,size) {
    turned(a,b,0,size,[[.28,size,gold],[.95,size*.93,bronze],[1.16,size*.86,gold]],gold);
    striped(out,prepare,a,b,1.14,size*.78,[
      [1.73,size*.53,stripe,accent],[3.86,size*.64,stripe,accent],
      [6.82,size*.54,stripe,accent],[7.54,size*.82,bronze]]);
  }
  support(x,east?18:z,east?1.86:2.55);
  if (east) for (const a of [18,30]) support(a,15,.98);
  striped(out,prepare,x,z,7.44,r-.34,[
    [7.61,r-.15,gold],[8.29,r,trim],[8.47,r+.08,gold],[12.35,.27,colour,white]],trim);
  turned(x,z,12.23,.54,[[12.49,.55,gold],[12.98,.09,bronze]],gold);
  for (let i=0; i<16; i++) {
    const t=(i+.5)*Math.PI/8, at=d=>[x+Math.sin(t)*d,z+Math.cos(t)*d];
    const [a,b]=at(r-.19), {post}=tangent(out,picture,prepare,a,0,b,t);
    post(0,0,7.62,8.25,.78,.34,gold);
    post(0,.18,7.71,8.17,.48,.12,i%2?colour:white);
    if (!east && i%2===0) {
      const [cx,cz]=at(r-.88);
      swing(tangent(out,picture,prepare,cx,0,cz,t),trim,i%4?stripe:white);
    }
  }
  return out;
}

function swing({beam,post},metal,cloth) {
  // Leave the entire sweep below the hanging chairs free.
  post(0,0,2.77,2.99,1.43,1.24,cloth);
  post(-.62,0,2.95,3.98,.19,1.22,cloth);
  for (const s of [-1,1]) {
    post(0,s*.57,3.35,3.49,1.23,.1,metal);
    post(.49,s*.57,2.96,3.41,.11,.11,metal);
    beam([0,2.94,s*.58],[0,7.49,s*.58-.49],.083,.084,metal);
  }
}

// The cinema's painted entrance used to be visible from behind, too.
// Leave the sole real opening in the south skirt for the film choice (13).
function cinema(grid,quads,picture,prepare) {
  for (let x=16; x<=20; x++) for (let z=21; z<=24; z++) {
    if (grid.tile(x,z,2)!==656+(x-16)+8*(z-21) || grid.anyPassable(x,z)!==(x===18 && z===24))
      return quads;
  }
  const old=quads.filter(({c:[x,,z],solid,atlas,detail})=>
    !solid && !detail && atlas===0 && x>32 && x<42 && z>48 && z<50);
  const art=old.filter(q=>q.n[2]===1 && q.c[0]===37).sort((a,b)=>a.c[1]-b.c[1]);
  if (old.length!==72 || art.length!==6) return quads;
  const dark=sample(art[0],3,3,28,28), wood=sample(art[1],1,2,31,7);
  const gold=sample(art[2],19,3,28,7), orange=sample(art[3],2,5,12,30);
  const white=sample(art[3],18,3,27,30), flag=sample(art[5],14,2,32,12);
  const out=quads.filter(q=>!old.includes(q));
  const {post,face,cutout,turned}=workshop(out,picture,prepare);
  // Fourteen gores leave one opening slightly wider than a map tile.
  const skirt=(k,y,r)=>{
    const a=(k-.5)*Math.PI/7;
    return [37+5*r*Math.sin(a),y,46+4*r*Math.cos(a)];
  };
  for (let i=1; i<14; i++) {
    const t=i*Math.PI/7;
    for (const [y,r,h,d] of [[0,.94,1.52,1],[1.52,1,5.63,.8]])
      panel(out,prepare,[skirt(i,h,d),skirt(i,y,r),skirt(i+1,y,r),skirt(i+1,h,d)],
        [.8*Math.sin(t),4*(r-d)*Math.cos(Math.PI/14)/(h-y),Math.cos(t)],i%2?orange:white);
  }
  striped(out,prepare,37,46,5.53,4.21,[[5.77,4.29,gold],[8.93,.31,orange,white]],white);
  for (let i=0; i<16; i++) {
    const t=(i+.5)*Math.PI/8;
    const edge=(a,y)=>[37+4.32*Math.sin(a),y,46+4.32*Math.cos(a)];
    panel(out,prepare,[edge(t-.185,5.72),edge(t-.009,4.94),edge(t+.009,4.94),edge(t+.185,5.72)],
      [Math.sin(t),.09,Math.cos(t)],i%2?gold:white);
  }
  turned(37,46,8.77,.56,[[9.16,.19,wood]],gold);
  post(37,46,9.12,10.81,.1,.11,wood);
  for (const s of [-1,1]) {
    const x=37+1.14*s;
    post(x,48.85,.02,3.98,.2,2.1,dark);
    post(x,49.82,0,4.92,.22,.21,wood);
    for (const y of [2.94,3.18,4.62]) post(x,49.82,y,y+.12,.28,.29,gold);
    cutout([37.72,10,46],[s,0,0],[0,1,0],[0,0,s],1.44,.8,
      s===1?flag:[flag[2],flag[1],flag[0],flag[3]]);
  }
  face([37,0,47.91],[1,0,0],[0,1,0],[0,0,1],2.42,4.61,dark);
  post(37,48.88,3.81,5.54,2.4,1.92,orange);
  post(37,49.78,4.63,4.95,2.68,.37,wood);
  valance(out,prepare,35.8,49.98,4.78,2.4,.74,wood,gold);
  return out;
}

function drawingRoom(grid,quads,picture,prepare) {
  if (grid.w!==21 || grid.h!==20 || grid.map.tileset_id!==97 ||
      grid.tile(10,14,2)!==293 || !grid.anyPassable(10,13)) return quads;
  for (const x of [9,10,11]) for (const z of [14,15]) if (grid.anyPassable(x,z)) return quads;
  const {paint}=workshop(quads,picture,prepare);
  actionMirror(grid,quads,picture,prepare,10);
  const wood=paint(21,-4,29,1,7,30,30), edge=paint(21,-4,31,3,17,29,26);
  const gold=paint(21,-4,27,6,16,13,20), floor=paint(17,-4,27);
  const cake=quads.filter(q=>!q.solid && !q.detail && q.atlas===0 &&
    q.c[0]===21 && q.c[1]===-3 && q.c[2]===29);
  const curtain=quads.find(q=>q.atlas===0 && !q.solid && q.c[0]===25 && q.c[1]===-1 && q.c[2]===25);
  if (!wood || !edge || !gold || !floor || cake.length!==2 || !curtain) return quads;
  const cream=sample(cake[0],13,3,19,7), berry=sample(cake[0],10,10,16,13);
  const red=sample(curtain,3,9,24,29);
  const out=quads.filter(q=>!cake.includes(q)).map(q=>{
    const [x,y,z]=q.c;
    if (!q.solid || q.atlas!==0 || y!==-4 || x<19 || x>23 || z<29 || z>31) return q;
    const [l,t,r,b]=floor;
    return {...q,uv:[[l,t],[l,b],[r,b],[r,t]]};
  });
  const {post,turned,beam}=workshop(out,picture,prepare);
  // A low tea table, so Prickett remains visible and reachable from the
  // sides. The tiered cake keeps its position opposite her stool.
  for (const x of [18.47,23.53]) for (const z of [28.45,31.55]) {
    post(x,z,-4,-3.38,.29,.29,edge);
    post(x,z,-3.87,-3.73,.34,.34,gold);
  }
  post(21,30,-3.49,-3.29,5.74,3.8,edge);
  post(21,30,-3.29,-3.23,5.87,3.89,gold);
  post(21,30,-3.23,-3.16,5.78,3.81,wood);
  turned(21,29,-3.16,.75,[[-3.08,.82,cream]],cream);
  turned(21,29,-3.08,.61,[[-2.97,.61,berry],[-2.79,.61,cream],[-2.73,.62,berry]],cream);
  turned(21,29,-2.73,.42,[[-2.52,.42,cream],[-2.45,.42,berry]],cream);
  turned(21,29,-2.45,.27,[[-2.32,.27,cream]],cream);
  // Both canopy curtains already exist. Suspend them above the bed
  // without affecting the four event tiles in its middle.
  for (const x of [25,31]) {
    post(x,25,-4,-.14,.24,.25,edge);
    for (const y of [-3.88,-2.71,-.47]) post(x,25,y,y+.12,.33,.32,gold);
    beam([x,-.19,22],[x,-.19,25.39],.21,.19,edge);
  }
  beam([24.11,-.19,25.29],[31.91,-.19,25.29],.21,.26,edge);
  for (const x of [25,28]) valance(out,prepare,x,25.29,-.21,3,.72,red,gold);
  return out;
}

// A narrow outdoor path. Brick buttresses, finials and lanterns follow
// the two walls. No bars cross the clown's pursuit along column 12.
function clownAlley(grid,quads,picture,prepare) {
  if (grid.w!==25 || grid.h!==80 || grid.map.tileset_id!==95 ||
      grid.tile(12,63,0)!==1537 || !grid.anyPassable(12,79)) return quads;
  const {paint,post,beam,turned,lamp}=workshop(quads,picture,prepare);
  const brick=paint(24,1,145), slate=paint(25,1,4,0,9,31,17);
  const pale=paint(21,4,3,28,2,31,14), iron=paint(24,3,145,3,2,17,6);
  if (!brick || !slate || !pale || !iron) return quads;
  for (const s of [-1,1]) {
    const x=25+s*1.05;
    for (let z=10; z<160; z+=10) {
      beam([x,.19,z],[x,.19,z+9.97],.33,.36,slate);
      beam([x,4,z],[x,4,z+9.97],.55,.29,brick);
      beam([x,4.23,z],[x,4.23,z+9.97],.46,.19,slate);
      const b=z+4;
      post(x,b,0,4.55,.39,.61,brick);
      for (const y of [.42,3.57,4.38]) post(x,b,y,y+.21,.58,.82,iron);
      if ((z/10+s)%3===0) lamp(x,4.68,b,iron,pale);
      else turned(x,b,4.59,.41,[[4.8,.39,slate],[5.49,.045,brick]],iron);
    }
    const a=25+s*2.35;
    post(a,4.08,0,4.41,.63,.54,brick);
    lamp(a,4.49,4.08,iron,pale);
  }
  return quads;
}

function gallery(grid,quads,picture,prepare) {
  if (grid.w!==50 || grid.h!==50 || grid.map.tileset_id!==96 ||
      grid.tile(28,7,2)!==141 || grid.tile(38,7,2)!==141 ||
      !grid.anyPassable(38,7) || !grid.anyPassable(39,7)) return quads;
  const candlesticks=quads.filter(({c:[x,y,z],solid,atlas,detail})=>
    !solid && atlas===0 && !detail && (x===55 || x===61) && (y===1 || y===3) && z===17);
  const base=candlesticks.find(q=>q.c[1]===1), flame=candlesticks.find(q=>q.c[1]===3);
  if (!base || !flame || candlesticks.length!==8 ||
      grid.anyPassable(27,8) || grid.anyPassable(30,8)) return quads;
  // The grey half-panels represented a direction flag behind the transfer
  // cells, not the door. Events 2–7 still gate the eastern arch on S451.
  const out=quads.filter(q=>!candlesticks.includes(q) && !(q.solid && q.atlas===0 &&
    (q.c[0]===57 || q.c[0]===77) && Math.abs(q.c[1]-.6)<.001 && q.c[2]===14 && Math.abs(q.n[2])===1));
  const {paint,post,beam,face,turned}=workshop(out,picture,prepare);
  const stone=paint(75,3,16,24,1,30,30), grey=paint(45,1,16,1,24,30,27);
  const dark=paint(45,0,19,1,2,12,12);
  if (!stone || !grey || !dark) return quads;
  const gold=sample(base,14,9,18,24), wax=sample(flame,12,10,14,13);
  for (const x of [55,61]) {
    turned(x,17,0,.68,[[.13,.77,gold],[.38,.49,gold],[.62,.24,dark],
      [1.01,.36,gold],[1.22,.19,gold],[2.67,.11,gold]],gold);
    for (let i=-2; i<=2; i++) {
      const a=x+.38*i, y=2.71-.24*Math.abs(i);
      if (i) beam([x,1.52,17],[a,y,17],.09,.11,gold);
      post(a,17,y-.07,y+.06,.26,.25,gold);
      post(a,17,y+.06,y+.52,.16,.16,wax);
      for (const s of [-1,1]) {
        face([a,y+.52,17],[s,0,0],[0,1,0],[0,0,s],.13,.24,wax,true);
        face([a,y+.52,17],[0,0,s],[0,1,0],[-s,0,0],.13,.24,wax,true);
      }
    }
  }
  for (const mid of [58,78]) for (const s of [-1,1]) {
    const x=mid+2.35*s;
    post(x,16.12,0,5.86,.51,.28,stone);
    for (const y of [.23,.52,3.54,5.47]) post(x,16.15,y,y+.16,.65,.32,gold);
    beam([x,3.54,16.11],[mid+s*1.35,5.06,16.11],.19,.25,gold);
    beam([mid+s*1.35,5.06,16.11],[mid,5.48,16.11],.19,.25,gold);
  }
  for (const z of [29,37,47,59,69,79,87,93,98]) {
    const w=z<88?6:2;
    beam([16-w,5.61,z],[16+w,5.61,z],.41,.63,grey);
    for (const s of [-1,1]) {
      const x=16+s*(w-.12);
      post(x,z,0,5.67,.29,.45,stone);
      for (const y of [.37,3.57,5.27]) post(x,z,y,y+.13,.45,.63,gold);
      beam([x,3.65,z],[16+s*(w-1.55),5.58,z],.25,.25,grey);
    }
  }
  for (const x of [27,35,43,51,65,73,83]) {
    beam([x,5.69,16],[x,5.69,22],.44,.36,stone);
    for (const s of [-1,1]) {
      const z=19+s*2.9;
      post(x,z,0,5.76,.51,.28,grey);
      for (const y of [.31,3.75,5.12]) post(x,z,y,y+.15,.66,.42,gold);
      beam([x,3.88,z],[x,5.59,z-s*1.32],.21,.23,stone);
    }
  }
  return out;
}
