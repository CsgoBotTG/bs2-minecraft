import { bridgeAnchors, bridgeStay } from '../bridge.mjs';
import { rubble, takeCross, wardDolls } from '../ward-props.mjs';
import { sideMaps, sideRoom } from './ward-side.mjs';
import { workshop, sample } from '../workshop.mjs';

// Reuse the skirting, plaster and enamel from each floor's own atlas.
// In 68 the player walks on a wall. Keep the painted floor on its side.
const wards = {
  66: [65,45,34,-5,45],
  67: [225,25,98,1,21],
  68: [50,50,21,1,18],
  69: [50,50,22,-5,19],
};

function hospital(id, grid, { paint, post, beam, face }) {
  const [w,h,x,y,z] = wards[id];
  if (grid.w !== w || grid.h !== h) return;
  const rail = paint(x,y,z,2,22,30,29), iron = paint(x,y,z,1,20,30,22);
  const plaster = paint(x,y+2,z);
  if (!rail || !plaster) return;

  // Ward entrances. The slots in the overlight stay above the door sprite.
  function surround(cx,floor,cz) {
    for (const s of [-1,1]) {
      post(cx+s*.94,cz,floor,floor+4.2,.14,.32,rail);
      post(cx+s*.94,cz,floor+.78,floor+1.05,.18,.36,iron);
    }
    for (const dy of [3.08,4.18])
      beam([cx-1,floor+dy,cz],[cx+1,floor+dy,cz],.16,.34,iron);
    for (const dx of [-.6,-.3,0,.3,.6])
      post(cx+dx,cz,floor+3.15,floor+4.1,.055,.1,iron);
  }

  // A guard rail with an upper service duct, interrupted at turns.
  function run(axis,offset,from,to,base,side) {
    const pt = (t,y,d) => axis === 'x' ? [t,base+y,offset+d*side] : [offset+d*side,base+y,t];
    for (const [y,d,a,b,mat] of [[1,.15,.12,.13,rail],[5.55,.26,.32,.32,iron],[5.18,.25,.095,.095,rail]])
      beam(pt(from,y,d),pt(to,y,d),a,b,mat);
    const count = Math.ceil((to-from)/6);
    for (let i=0;i<=count;i++) {
      const t=from+.16+(to-from-.32)*i/count;
      beam(pt(t,1,0),pt(t,1,.13),.08,.08,iron);
      beam(pt(t,5.07,0),pt(t,5.07,.47),.1,.1,rail);
      beam(pt(t,5.07,.44),pt(t,6,.44),.08,.08,rail);
    }
  }

  if (id === 66) {
    surround(43,-6,82);
    for (const [wall,side] of [[34,1],[52,-1]]) run('z',wall,44,82,-6,side);
    for (const [wall,side] of [[110,1],[118,-1]]) run('z',wall,14,36,-6,side);
    // The high end wall frames the route that opens after the lever.
    surround(115,-6,12.2);
  } else if (id === 67) {
    surround(107,0,44);
    surround(297,-12,44);
    // The deep stair ends at the southern transfer. From the landing one
    // could see stars through this shaft. Close only the outside edge.
    for (let i=0;i<6;i++)
      face([297,-12+2*i,49.98],[-1,0,0],[0,1,0],[0,0,-1],2,2,plaster);
    for (const sx of [296.14,297.86]) post(sx,49.77,-12,0,.16,.23,rail);
    for (let i=1;i<5;i++) beam([296,-11+i*2,49.8],[298,-11+i*2,49.8],.15,.22,iron);
    // Suspension track for the existing privacy screen, open at its east end.
    beam([98,5.45,29],[110,5.45,29],.15,.23,iron);
    for (const sx of [99,103,107,109]) post(sx,29,4,6,.08,.08,rail);
  } else if (id === 68) {
    for (const north of [18,56]) {
      for (const [a,b] of [[23,49],[53,79]]) run('x',north,a,b,0,1);
      for (const cx of [26,44,59,75]) {
        beam([cx,5.78,north],[cx,5.78,north+8],.22,.32,rail);
        beam([cx,5.64,north+6],[cx,4.28,north+7.94],.17,.17,iron);
      }
    }
  } else {
    // The last straight before the surgeon. Both rails stop at the
    // surgical door. Nothing crosses the bloodstain or the event at 30,26.
    for (const side of [-1,1]) run('z',61+side*5,46,57.94,-6,-side);
    surround(61,-6,46.21);
    run('x',20,30,38,-6,-1);
    run('z',30,21,35,-6,-1);
    run('x',88,24,52,-6,1);
    run('x',88,62,78,-6,1);
  }
}

// Retain the painted red gable and all windows. Give the plaster a timber
// skeleton and a projecting hood above e8. Only the static well is replaced.
function house(grid,quads,{paint,beam,post,turned}) {
  if (grid.w!==35 || grid.h!==43 || grid.tile(17,12,2)!==338) return quads;
  const oak=paint(25,0,51,1,2,7,28), pale=paint(27,0,53,8,2,16,28);
  if (!oak || !pale) return quads;
  // The hedge at the south entry was extruded from four quarter-tree
  // sprites. Their empty corners render as black wedges on the solid faces.
  const canopy=quads.filter(q=>q.solid && q.atlas===0 && q.n[1]===1 &&
    q.c[1]===12 && [45,47].includes(q.c[0]) && [81,83].includes(q.c[2]));
  if (canopy.length===4) {
    for (const q of quads) {
      if (!q.solid || q.atlas!==0 || q.n[1]!==0) continue;
      const i=(q.c[0]-q.n[0])>>1, j=(q.c[2]-q.n[2])>>1;
      if (i<15 || i>22 || j<37 || ![46,47,54,55,62,63].includes(grid.tile(i,j,2))) continue;
      q.uv=canopy[((i+j)&1)+2*((q.c[1]>>1)&1)].uv;
    }
    // Keep the centre of the opening above the path clear of the gable.
    for (const [x,z,s] of [[36.3,81,1],[43.6,79,-1]]) {
      const leaf=sample(canopy[s>0?0:1]);
      post(x,z,4,9.55,.63,.79,oak);
      beam([x,4.45,z],[x+1.81*s,6.43,z],.36,.44,oak);
      for (const [dx,dz,y,r] of [[0,0,7.8,2.06],[1.53,0,6.33,1.22],[.47,-1.21,7.19,1.51]])
        turned(x+s*dx,z+dz,y-.84,.04,[[y,r,leaf],[y+1.15,r*.78,leaf],[y+1.7,r*.28,leaf]],leaf);
    }
    // Break the straight hedge line on both views of the gate. Socket
    // the fork in the solid tree wall, above the path and the well roof.
    for (const [i,j,s,h] of [[8,26,1,13],[8,30,1,10],[11,33,1,14],[12,35,1,9],
      [29,26,-1,11],[27,31,-1,14],[27,34,-1,10],[26,36,-1,13]]) {
      if (![54,55,62,63].includes(grid.tile(i,j,2))) continue;
      const x=2*i+1+s, z=2*j+1, leaf=sample(canopy[(i+j)%4]);
      beam([x-s*.32,h-5,z],[x+s*2.52,h-2.23,z],.41,.54,oak);
      beam([x+s*.91,h-3.83,z],[x+s*.56,h+.3,z],.55,.61,oak);
      for (const [dx,dz,y,r] of [[.25,0,h,3.54],[2.5,.4*s,h-2.13,2.1]])
        turned(x+s*dx,z+dz,y-1.42,.04,[[y,r,leaf],[y+1.31,r*.84,leaf],[y+2.6,r*.35,leaf]],leaf);
    }
  }
  // Rear bay visible on the way back from e7. Carry the overhang
  // past both returns, above the walk around the north end.
  if (quads.some(q=>q.cell?.[0]===17 && q.cell[1]===12 && q.n[2]<0)) {
    beam([29.86,12,27.87],[40.14,12,27.87],.33,.46,oak);
    beam([32,5.86,27.95],[38,5.86,27.95],.27,.28,oak);
    for (const s of [-1,1]) {
      const x=35+s*2.88;
      post(x,27.98,0,12,.27,.25,oak);
      beam([x,9.95,27.92],[35+s*4.8,11.92,27.92],.2,.25,pale);
      beam([x,6.03,27.92],[35,9.33,27.92],.2,.25,pale);
    }
  }
  for (const x of [30.2,39.9,45,53.8]) {
    post(x,50.1,0,12,.32,.38,oak);
    for (const s of [-1,1]) if (x+s*2>30 && x+s*2<54)
      beam([x,9.6,50.11],[x+s*2.1,11.9,50.11],.22,.25,pale);
  }
  for (const y of [6,12]) beam([29.75,y,50.19],[54.25,y,50.19],.34,.55,oak);
  for (const s of [-1,1]) {
    beam([35,16.65,49.2],[35+s*5.33,11.9,50.55],.31,.39,oak);
    const x=35+s*1.58;
    post(x,50.26,0,3.7,.23,.4,oak);
    beam([x,2.54,50.28],[x,3.56,51.81],.18,.18,pale);
  }
  beam([35,3.87,50],[35,3.55,52],4,.24,oak);

  const well=quads.filter(q=>q.atlas===0 && !q.solid && q.both && !q.detail &&
    [1,3,5].includes(q.c[1]) && (q.n[2]===1 && q.c[2]===67 && Math.abs(q.c[0]-48)===1 ||
    q.n[0]===1 && q.c[0]===48 && Math.abs(q.c[2]-67)===1));
  if (well.length!==12 || grid.tile(23,33,2)!==98 || grid.tile(24,33,2)!==99) return quads;
  const source=well.find(q=>q.c[0]===47 && q.c[1]===1);
  if (!source) return quads;
  const stone=sample(source,22,23,31,31), lip=sample(source,28,18,31,20);
  const shade=sample(source,24,9,30,14);
  // An open octagonal mouth above a dark interior. The shaft never extends
  // into the path to the front gate, even at its widest course.
  turned(48,67,0,1.18,[[.86,1.18,stone],[.94,1.25,stone],[1.09,1.25,lip],
    [1.105,.95,lip],[.26,.95,shade]],shade);
  for (const x of [46.47,49.53]) {
    post(x,67,0,3.76,.26,.29,oak);
    for (const s of [-1,1])
      beam([x,3.83,67],[x,3.12,67+s*1.1],.24,.15,pale);
  }
  beam([46,2.38,67],[50,2.38,67],.15,.15,pale);
  post(48,67,.33,2.36,.055,.055,oak);
  beam([48,3.85,67],[48,3.03,68.25],4.04,.14,oak);
  beam([48,3.85,67],[48,3.03,65.75],4.04,.14,oak);
  return quads.filter(q=>!well.includes(q));
}

function ruins(grid,{paint,beam,post}) {
  if (grid.w!==30 || grid.h!==30 || grid.tile(11,24,2)!==349) return;
  const oak=paint(25,0,37,0,2,8,31), red=paint(23,4,45), stone=paint(21,1,38);
  if (!oak || !red || !stone) return;
  // A broken version of the roof truss on 20. Keep the centre sightline
  // to the chest clear down the runner.
  for (const [x,z,top,s] of [[26,53,6,1],[34,53,4,-1],[26,47,4,1],[34,47,4,-1]]) {
    post(x,z,0,top+.4,.32,.38,oak);
    post(x,z,0,.6,.46,.54,stone);
    beam([x,top+.3,z],[x+s*2.25,top+1.93,z],.35,.33,oak);
    beam([x,top-1.6,z],[x+s*1.23,top+1.12,z],.19,.25,oak);
    const span=z>50?1.66:.9;
    beam([x-s*.37,top+.23,z],[x+s*span,top+.58+span*.71,z],.21,1.87,red);
  }
  beam([26,6.4,53],[26,4.4,47],.39,.33,oak);
  beam([34,4.4,53],[34,4.4,47],.39,.33,oak);
  beam([26,6.12,53],[31.2,4.87,53],.3,.38,oak);
}

function hearth(grid,quads,{paint,beam,post,lamp,face}) {
  if (grid.w!==31 || grid.h!==35 || grid.tile(9,29,0)!==1556) return;
  const oak=paint(18,3,55,2,2,28,6), brass=paint(18,1,57,4,18,23,23);
  if (!oak || !brass) return;
  // The bottle and glass frames end 17 transparent pixels above the
  // sprite foot. Seat them on raised trays without moving either event.
  for (const [id,i,tile] of [[4,9,3552],[5,13,3560]]) {
    const event=grid.map?.events?.get(id), art=event?.pages?.[0]?.graphic;
    if (event?.x!==i || event.y!==20 || art?.character_name!=='!Other3' ||
        art.character_index!==1 || grid.tile(i,20,1)!==tile) continue;
    const x=2*i+1, top=1.02+17/16;
    // standing-props.tableware seats the models directly on the solid
    // counter. Only the original padded sprite needs a pedestal.
    const counter=quads.filter(q=>q.solid && q.n[1]===1 &&
      q.c[0]===x && q.c[2]===41 && q.c[1]>=1 && q.c[1]<=3);
    if (event.pages.length===1 && art.direction===2 && !art.tile_id && !event.pages[0].step_anime &&
        counter.length===1 && counter[0].c[1]===1 && counter[0].p?.every(([u,y,v])=>
          y===1 && Math.abs(u-x)===1 && Math.abs(v-41)===1)) continue;
    post(x,41,1,1.14,1.33,1.33,oak);
    post(x,41,1.14,top-.24,.51,.51,oak);
    post(x,41,top-.24,top-.17,.79,.79,brass);
    post(x,41,top-.17,top,1.56,1.56,oak);
  }
  // Each end of the bench was split into two crossed half-pictures.
  // Leave the middle tile open for e3 and the matching opposite seat.
  for (const [i,side] of [[7,-1],[15,1]]) {
    for (const j of [19,21]) {
      if (grid.tile(i,j,2)!==620+(side>0?1:0)+(j-19)*8 || grid.anyPassable(i,j)) continue;
      const x=2*i+1, z=2*j+1;
      const panes=takeCross(quads,x,0,z,[1]);
      if (!panes) continue;
      const velvet=sample(panes[0],8,j===19?25:1,24,j===19?31:8);
      const back=x+side*.68;
      post(x,z,.43,.69,1.56,1.58,velvet);
      post(back,z,.69,1.74,.22,1.58,velvet);
      post(back,z,1.74,1.84,.26,1.63,brass);
      for (const s of [-1,1]) {
        post(back,z+s*.67,0,.43,.17,.17,oak);
        post(x-side*.65,z+s*.67,0,.43,.17,.17,oak);
      }
    }
  }
  for (const z of [54.1,59.86]) {
    for (const x of [18.08,19.92]) post(x,z,0,4,.16,.26,oak);
    beam([18,3.18,z],[20,3.18,z],.29,.38,oak);
  }
  // Lift just the 14 × 11 dining room, retaining the low entrance and
  // store. Replace only the complete set of ceiling tiles and four ribs.
  const flat=new Set(quads.filter(q=>q.detail && q.c[0]>=8 && q.c[0]<36 &&
    q.c[2]>=30 && q.c[2]<52 && q.c[1]>=3.7 && q.c[1]<=4));
  const planks=paint(18,3,57);
  if (!planks || flat.size!==322) return;
  for (const z of [30,52]) {
    const sign=z===30?1:-1;
    for (let x=9;x<36;x+=2)
      face([x,4,z],[sign,0,0],[0,1,0],[0,0,sign],2,4,planks);
  }
  for (let z=30;z<52;z+=2) {
    for (let x=18;x<28;x+=4)
      face([x,8,z],[1,0,0],[0,0,1],[0,-1,0],4,2,planks);
    for (const s of [-1,1]) {
      for (let i=1;i<8;i+=2)
        face([22+s*(14-i),4+i/2,z],[1,-s*.5,0],[0,0,1],[-s*.5,-1,0],2,2,planks);
    }
  }
  // The low passage to the store starts two tiles short of the existing
  // ceiling. Cap its L-shaped footprint flush with the new eave.
  for (let z=30;z<44;z+=2)
    face([37,4,z],[1,0,0],[0,0,1],[0,-1,0],2,2,planks);
  face([39,4,38],[1,0,0],[0,0,1],[0,-1,0],2,2,planks);
  beam([36,3.87,30],[36,3.87,44],.24,.29,oak);
  for (const z of [30.24,35,41,47,51.76]) {
    beam([16,7.77,z],[28,7.77,z],.41,.38,oak);
    for (const s of [-1,1]) {
      beam([22+s*14,3.83,z],[22+s*6,7.77,z],.42,.38,oak);
      beam([22+s*10,5.76,z],[22+s*5.1,5.76,z],.27,.32,oak);
      post(22+s*6,z,5.55,7.78,.27,.33,oak);
    }
  }
  for (const x of [16,28]) {
    post(x,41,4.88,7.8,.07,.07,oak);
    lamp(x,4,41,oak,brass);
  }
  return quads.filter(q=>!flat.has(q));
}

// Map 22 has a six-tile white round table drawn upright, in two back-to-back
// sheets. Only replace that exact arrangement. No collision or event changes.
function twins(grid,quads,{paint,post,turned,beam}) {
  if (grid.w!==25 || grid.h!==25 || ![280,281,282,288,289,290].every((tile,i)=>
    grid.tile(12+i%3,11+Math.floor(i/3),2)===tile)) return quads;
  const table=quads.filter(q=>!q.solid && !q.detail && q.both && q.atlas===0 &&
    [25,27,29].includes(q.c[0]) && [.75,2.75].includes(q.c[1]) &&
    q.c[2]===25+.05*q.n[2] && Math.abs(q.n[2])===1);
  const metal=paint(25,6,31), enamel=paint(25,3,30), milk=paint(25,0,23);
  if (!metal || !enamel || !milk || table.length!==12) return quads;
  for (const x of [25.96,28.04]) {
    // Socket the feet to the original sprite base, preserving the VOX foundation.
    for (const z of [23,25]) post(x,z,-.25,1.23,.11,.11,metal);
    beam([x,.4,23],[x,.4,25],.07,.07,metal);
  }
  const firstBand=quads.length;
  turned(27,24,1.16,1.84,[[1.22,1.94,metal],[1.36,1.94,enamel],[1.41,1.87,milk]],milk);
  // The swatch is nearly pure white (254–255). Leave a narrow highlight
  // on the bevel so the enamel top reads against the white operating floor.
  for (const q of quads.slice(firstBand)) {
    if (q.p.every(([,y])=>y>=1.36)) q.lampGain=q.n[1]===1 ? .84 : .94;
  }
  // Matching tracks above the two beds reach the far wall.
  for (const x of [20,34]) {
    beam([x,5.37,16],[x,5.37,24],.14,.13,metal);
    for (const z of [17,21,23.8]) post(x,z,5.37,6,.09,.09,metal);
  }
  return quads.filter(q=>!table.includes(q));
}

export const wardMaps = [9,12,17,20,21,22,23,43,50,66,67,68,69,70,85,130,149,150,154,155,157,176,...sideMaps];
export function ward(id,grid,quads,picture,prepare) {
  if (!wardMaps.includes(id)) return quads;
  const shop=workshop(quads,picture,prepare);
  if (sideMaps.includes(id)) sideRoom(id,grid,shop,quads,prepare);
  if (id===9) lake(grid,shop);
  if (id===12) reception(grid,shop);
  if (id===17) moon(grid,quads,prepare);
  if (id===50 || id===176) dolls(id,grid,shop);
  if (wards[id]) hospital(id,grid,shop);
  if (id===20) return house(grid,quads,shop);
  if (id===21) return hearth(grid,quads,shop) ?? quads;
  if (id===22) return twins(grid,quads,shop);
  if (id===23) landing(grid,shop);
  if (id===70) {
    ruins(grid,shop);
    rubble(grid,quads,prepare);
  }
  if (id===85) {
    theatre(grid,shop);
    wardDolls(grid,quads,prepare);
  }
  if (id===130) tenniel(grid,shop);
  if (id===149) dean(grid,shop);
  if (id===150) dome(grid,quads,prepare);
  if (id===154) stacks(grid,shop);
  if (id===155) college(grid,shop);
  if (id===157) winding(grid,shop);
  if (id===43) nest(grid,shop);
  return quads;
}

// Edith's arena. Two receding iron trusses span the open stage. The
// central gap stays dark, including the entire unfolding of the wings.
function theatre(grid,{paint,beam,post,face}) {
  if (grid.w!==25 || grid.h!==119 || grid.tile(12,24,0)!==1612) return;
  const iron=paint(24,3,49), plate=paint(27,1,72), danger=paint(24,3,57,7,3,15,9);
  if (!iron || !plate || !danger) return;
  for (const [a,b,z,h] of [[8,40,37,13],[4,44,13,16]]) {
    for (const s of [-1,1]) {
      const x=s===1?a:b;
      post(x,z,z===37?8:0,h,1.16,1.16,iron);
      for (const y of [h-4,h-1]) post(x,z,y,y+.8,1.45,1.45,plate);
      beam([x,h-3.82,z],[x+s*4,h-.18,z],.57,.63,iron);
      for (const dx of [0,1.26,2.52])
        face([x+s*dx,h-.07,z+.41],[1,0,0],[0,1,0],[0,0,1],.86,.14,danger,true);
    }
    for (const y of [h,h+1.63]) beam([a-.74,y,z],[b+.74,y,z],.42,.8,iron);
    for (let x=a;x<b;x+=4) {
      beam([x,h,z],[x+2,h+1.63,z],.22,.32,plate);
      beam([x+2,h+1.63,z],[x+4,h,z],.22,.32,plate);
    }
  }
  for (const x of [24.12,25.88]) {
    post(x,48.12,0,7.7,.23,.32,iron);
    for (const y of [1,3.7,6]) post(x,48.12,y,y+.39,.28,.39,plate);
  }
  beam([24,4.68,48.15],[26,4.68,48.15],.28,.35,plate);
}

// Tenniel Bridge. Place all towers, hangers and lanterns over the curb or
// water. The entire five-cell deck remains open for the collapsing route.
function tenniel(grid,{paint,post,beam,turned,lamp}) {
  if (grid.w!==23 || grid.h!==40 || grid.tile(8,24,2)!==739 || grid.tile(14,24,2)!==736) return;
  const stone=paint(11,3,10), ash=paint(19,3,10), trim=paint(23,0,11);
  const glass=paint(23,0,11,14,1,18,6), iron=paint(19,5,10,1,27,30,31);
  if (!stone || !ash || !trim || !iron) return;
  for (const s of [-1,1]) {
    const x=23+s*6.65;
    for (const z of [18,54]) {
      post(x,z,.95,1.73,2.77,3.25,ash);
      for (const h of [1.73,4.73,7.73]) post(x,z,h,h+3,1.97,2.3,stone);
      for (const h of [1.65,7.58,10.6]) post(x,z,h,h+.34,2.4,2.64,trim);
      post(x,z,10.94,11.4,2.67,2.85,ash);
      turned(x,z,11.4,1.12,[[11.8,1.16,trim],[14.42,.14,ash],[14.82,.07,trim]],iron);
      for (const dx of [-.82,.82])
        post(x+dx,z+1.16,2,10.5,.23,.24,ash);
      beam([x,5.36,z+1],[x,5.36,z+2.16],.12,.13,iron);
      lamp(x,4.42,z+2.1,iron,glass);
    }
    // Segment the suspension chain at the drops, shared by both towers.
    const chain = i=>[x,3.66+.4*(i-4)**2,18+i*4.5];
    for (let i=0;i<8;i++) {
      beam(chain(i),chain(i+1),.23,.24,iron);
      if (i) {
        const [,h,z]=chain(i);
        post(x,z,.71,h,.083,.083,iron);
        post(x,z,.69,1.93,.45,.49,stone);
        post(x,z,1.81,2,.57,.65,trim);
      }
    }
    beam([x,1.75,19],[x,1.75,53],.19,.23,ash);
    bridgeStay(beam,x,iron);
    beam([x,10,18],[x,6.6,10],.26,.26,iron);
    bridgeAnchors({beam, post}, x, stone, trim, iron);
    // A pointed arch above the far bank, with the original door below.
    beam([x,7.1,18],[x-s*1.94,10.25,18],.67,1.1,ash);
    beam([x-s*1.94,10.25,18],[23,12.7,18],.67,1.1,ash);
    beam([x,10.78,18],[23,13.13,18],.19,1.12,trim);
    for (const z of [24.75,47.25]) {
      post(x,z,.69,3.33,.24,.24,iron);
      lamp(x,3.33,z,iron,glass);
    }
  }
}

// The dean's study uses the six-block client ceiling. Set a coffered
// soffit just underneath it, with two pools of light flanking e9.
function dean(grid,{paint,post,beam,lamp}) {
  if (grid.w!==30 || grid.h!==33 || grid.tile(14,25,0)!==3612) return;
  const oak=paint(16,3,49), dark=paint(15,6,49), brass=paint(33,3,26,10,13,16,18);
  const ivory=paint(23,0,45,15,15,19,19);
  if (!oak || !dark || !brass || !ivory) return;
  for (const z of [27,33,39,45,51]) {
    beam([16,5.76,z],[42,5.76,z],.39,.48,dark);
    beam([16,5.54,z],[42,5.54,z],.07,.35,oak);
    for (const s of [-1,1]) {
      const x=29+s*5.2;
      post(x,z,5.27,5.97,.74,.68,oak);
      post(x,z,5.21,5.31,.8,.74,brass);
      if (z===33 || z===45) {
        post(x,z,4.68,5.25,.07,.07,dark);
        lamp(x,3.76,z,dark,ivory);
      }
    }
  }
  for (const x of [23.8,34.2]) beam([x,5.7,26],[x,5.7,52],.46,.38,oak);
  for (const x of [27.94,30.06]) {
    post(x,52.14,0,5.8,.23,.27,oak);
    post(x,52.14,3.3,3.53,.36,.36,brass);
  }
  beam([27.82,3.7,52.14],[30.18,3.7,52.14],.33,.29,dark);
}

// A pair of submerged arcades flank the Moon Lake pier. The last bay is
// missing on the east bank. Frame the telescope without crossing its view.
function lake(grid,{paint,post,beam,turned}) {
  if (grid.w!==55 || grid.h!==90 || grid.tile(20,42,0)!==2984) return;
  const stone=paint(39,0,85), ash=paint(41,0,83), black=paint(36,-.45,101,3,4,20,12);
  if (!stone || !ash || !black) return;
  for (const s of [-1,1]) {
    const edge=40+s*2.22;
    for (const z of [83,89,95,101]) {
      post(edge,z,-.98,1.27,.49,.49,ash);
      post(edge,z,1.21,1.38,.6,.6,black);
      turned(edge,z,1.38,.27,[[1.59,.24,stone],[1.81,.04,ash]],ash);
      if (z<101) beam([edge,1,z],[edge,1,z+6],.12,.13,black);
    }
    for (let i=0;i<4;i++) {
      const x=40+s*(14+7*i), z=71;
      const broken=s>0 && i===3;
      const h=broken?2.36:7;
      turned(x,z,-.97,1.4,[[.46,1.32,ash],[.8,.83,stone],[h,.67,ash],
        [h+.35,1.1,black],[h+.67,1.08,stone]],stone);
      if (broken || !i) continue;
      for (const sign of [-1,1]) {
        const a=x-s*3.5+sign*3.5;
        beam([a,7.48,z],[a-sign*1.57,10.63,z],.72,1.22,ash);
        beam([a-sign*1.57,10.63,z],[x-s*3.5,12.97,z],.72,1.22,ash);
        beam([a,7.82,z],[a-sign*1.73,11.2,z],.16,1.27,black);
        beam([a-sign*1.73,11.2,z],[x-s*3.5,13.47,z],.16,1.27,black);
      }
    }
  }
}

// A fractured talus apron on the northern, impassable rim. Keep the
// original terrain and patrol floor. Atlas 3 is the 700x550 lunar picture,
// so sample its rock band directly, not the static tileset.
function moon(grid,quads,prepare) {
  if (grid.w!==20 || grid.h!==20 || grid.tile(10,5,2)!==264) return;
  const rim=quads.filter(q=>q.solid && q.atlas===3 && q.n[1]===1 && q.c[2]===11)
    .sort((a,b)=>a.c[0]-b.c[0]);
  if (rim.length!==20) return;
  const ridge=(i,k)=>{
    const h=Math.max(rim[Math.min(i,19)].c[1],rim[Math.max(i-1,0)].c[1]);
    const side=Math.abs(i-10)/10;
    const rough=Math.sin(i*7.31+k*3.76)**2;
    // Keep a low saddle in the lip above e6, between the two patrols.
    const heights=i===10 || i===11 ? [0,h+.9,6.2,6.6] :
      [0,h+.85+rough,Math.max(8,h+2+side*4+rough*3),Math.max(8,h+1.5+side*6+rough*5)];
    return [2*i,heights[k],
      [12.24,12.04,5.1+rough,0][k]];
  };
  // Continue the floor image at z=12.24 (12 pixels per block), then
  // share each row of UVs across the entire scree instead of re-cutting it.
  const v=[550-.24*12,456,358,269];
  for (let i=0;i<20;i++) for (let k=0;k<3;k++) {
    const p=[ridge(i,k+1),ridge(i,k),ridge(i+1,k),ridge(i+1,k+1)];
    const u=30+i*32;
    const n=[(p[0][1]-p[3][1])/2,1,(p[0][1]-p[1][1])/(p[1][2]-p[0][2])];
    quads.push(prepare({p,n,atlas:3,uv:[[u,v[k+1]],[u,v[k]],[u+32,v[k]],[u+32,v[k+1]]],
      detail:true,decal:true,both:false,solid:false}));
  }
}

// Two flywheels outside the switchback. Their shafts are perpendicular:
// approaching from the east-west bridge reveals one face, ascending the
// first stair reveals the second. Keep the original moving rims untouched.
function winding(grid,{paint,post,beam,turned}) {
  if (grid.w!==79 || grid.h!==79 || grid.tile(34,59,0)!==1622) return;
  const steel=paint(75,70,15,2,1,8,31), gilt=paint(85,69,23,1,1,31,7);
  const brass=paint(83,69,23,0,9,21,17), iron=paint(77,70,15);
  if (!steel || !gilt || !brass || !iron) return;
  function drum(cx,cy,cz,r,west) {
    function point(i,d,offset=0) {
      const a=i*Math.PI/12, run=r*d*Math.sin(a), h=cy+r*d*Math.cos(a);
      return west?[cx-offset,h,cz+run]:[cx+run,h,cz+offset];
    }
    for (let i=0;i<24;i++) {
      beam(point(i,1),point(i+1,1),1.17,1.44,brass);
      beam(point(i,.94,.83),point(i+1,.94,.83),.21,.27,gilt);
      if (i%2===0) beam(point(i,1),point(i,1.155),1.38,1.51,steel);
      if (i%4===0) beam(point(i,.05),point(i,.95),.84,1.14,iron);
    }
    beam(point(0,0,-4),point(0,0,1.6),3.03,3.03,steel);
    beam(point(0,0,1.6),point(0,0,2),1.76,1.76,gilt);
    const [x,,z]=point(0,0,-3);
    post(x,z,-15,cy+3,2.4,2.4,iron);
    for (let y=-12;y<cy+1;y+=8) post(x,z,y,y+.57,2.79,2.79,brass);
    for (const s of [-1,1]) beam(point(0,0,-3),point(6*s,.86,-3),.66,.68,steel);
    // Counterweights hang behind the rear bearing, well beyond the tracks.
    const [wx,,wz]=point(6,.8,-3);
    post(wx,wz,cy-22,cy,.21,.21,steel);
    turned(wx,wz,cy-28,1.62,[[cy-27.4,1.83,gilt],[cy-23,1.83,brass],
      [cy-22.6,1.86,gilt],[cy-22,.3,steel]],steel);
  }
  drum(128,19,124,13,true);
  drum(49,23,94,12,false);
}

// The long approach to the nest becomes a diminishing sequence of brass
// ribs. Stop before either summon and leave the upper arena open to the sky.
function nest(grid,{paint,post,beam}) {
  if (grid.w!==30 || grid.h!==45 || grid.tile(15,14,2)!==460) return;
  const gold=paint(31,0,33,9,10,21,24), iron=paint(20,3,37,4,0,16,32);
  const rim=paint(31,3,30,3,8,29,25);
  if (!gold || !iron || !rim) return;
  for (const z of [57,64,71,78,85]) {
    for (const s of [-1,1]) {
      const x=31+s*.936;
      post(x,z,0,6.1,.13,.47,iron);
      for (const y of [1.2,3.9,5.71]) post(x,z,y,y+.24,.19,.55,gold);
      beam([x,4.08,z],[31,5.48,z],.17,.35,rim);
      beam([x,4.35,z],[31,5.75,z],.064,.38,gold);
    }
    beam([30,6,z],[32,6,z],.26,.5,iron);
  }
}

// Library: a narrow service gallery below the leaded windows. Thin
// supports fall on the existing pillars. Keep e5 and the doll in full view.
function stacks(grid,{paint,post,beam,lamp}) {
  if (grid.w!==44 || grid.h!==50 || grid.tile(21,23,1)!==3516) return;
  const wood=paint(23,14,17,1,1,31,30), oak=paint(21,4,15,2,2,10,30);
  const gold=paint(65,1,73,4,2,26,26), glass=paint(25,1,60,15,8,19,15);
  if (!wood || !oak || !gold || !glass) return;
  for (const s of [-1,1]) {
    const x=44+s*19;
    for (const z of [24,34,44,54,64]) {
      beam([x+s*1.5,7.49,z],[x+s*1.5,7.49,z+10],3,.37,wood);
      beam([x,7.38,z],[x,7.38,z+10],.29,.62,oak);
      beam([x,8.96,z],[x,8.96,z+10],.17,.15,gold);
      for (let i=0;i<5;i++) post(x,z+i*2,7.66,8.93,.14,.14,oak);
      beam([x+s*3,4.91,z],[x,7.19,z],.34,.25,oak);
      post(x,z,6.97,9.14,.38,.38,oak);
      post(x,z,9.14,9.27,.41,.41,gold);
    }
    post(x,74,7.35,9.11,.23,.23,oak);
    for (const z of [76.19,80.19]) {
      const edge=31+s*.93;
      post(edge,z,0,4,.14,.25,oak);
      for (const y of [.23,2.81]) post(edge,z,y,y+.17,.19,.29,gold);
      beam([edge,2.97,z],[31,3.72,z],.2,.2,oak);
    }
  }
  lamp(31,2.95,78.16,oak,glass);
}

function college(grid,{paint,post,beam,lamp}) {
  if (grid.w!==110 || grid.h!==38 || grid.tile(40,36,0)!==3344) return;
  const oak=paint(111,13,41), bronze=paint(61,11,4);
  const ivory=paint(18,17,31,6,6,21,24), glass=paint(31,9,58,8,24,17,29);
  if (!bronze || !oak || !ivory || !glass) return;
  // Five newels on each flight, with the handrail following the solved
  // slope. Leave the cupboard on the top landing and e66 uncovered.
  for (const s of [-1,1]) {
    const x=63+s*2.72;
    for (const [a,b,top,bottom] of [[11,24,27,14],[28,44,14,0]]) {
      for (const y of [.56,1.36]) beam([x,top+y,a],[x,bottom+y,b],.15,.15,bronze);
      beam([x,top+1.49,a],[x,bottom+1.49,b],.18,.085,ivory);
      for (let i=0;i<=4;i++) {
        const z=a+(b-a)*i/4, y=top+(bottom-top)*i/4;
        post(x,z,y-.28,y+1.65,.24,.24,oak);
        post(x,z,y+1.58,y+1.71,.32,.32,bronze);
        if (!i || i===4) lamp(x,y+1.8,z,oak,glass);
      }
    }
    // Short braces under the main span give the hall a second depth plane.
    for (const z of [44.65,56,69.44]) {
      const x=80+s*25.79;
      beam([x,6.21,z],[x-s*3.04,9.79,z],.5,.46,oak);
      beam([x-s*3.04,9.79,z],[x-s*8.5,12.16,z],.47,.46,bronze);
      post(x-s*3.04,z,9.55,12.27,.35,.38,oak);
      post(x-s*3.04,z,9.46,9.7,.49,.53,ivory);
    }
  }
}

// Two versions of the same passage. The player changes map at row 26
// without a fade. Keep every bay in the common stretch exactly aligned.
function dolls(id,grid,{paint,beam,post,face}) {
  if (grid.w!==25 || grid.h!==55 || grid.tile(12,26,0)!==1578) return;
  const panel=paint(22,3,53), trim=paint(22,1,53,2,23,30,29);
  const black=paint(22,1,53,2,20,30,22), light=paint(22,3,53,6,6,24,22);
  if (!trim || !panel) return;
  const end=id===50?110:96;
  for (let z=16;z<end;z+=4) {
    const length=Math.min(4,end-z);
    for (const s of [-1,1]) {
      face([25+s*1.88,6.88,z],[1,-s*.48,0],[0,0,1],[-s*.48,-1,0],2.24,length,panel);
      face([25+s*.76,7.42,z],[1,0,0],[0,0,1],[0,-1,0],1.52,length,trim);
    }
  }
  for (const s of [-1,1]) {
    beam([25+s*.77,7.33,16],[25+s*.77,7.33,end],.12,.18,black);
    beam([25+s*2.93,6.28,16],[25+s*2.93,6.28,end],.18,.24,trim);
  }
  // Unlike 176, the return corridor ends at the map boundary. Recess
  // the double doors behind all three touch events on row 54. Keep the
  // last arch and the sight line to the figure identical on the way in.
  if (id===50 && [11,12,13].every(x=>grid.tile(x,54,0)===1578)) {
    const inset=(x,y,d,w,h,mat)=>face([x,y,end-d],[-1,0,0],[0,1,0],[0,0,-1],w,h,mat);
    for (const x of [23,25,27]) for (const y of [0,2,4,6])
      inset(x,y,.025,2,2,panel);
    inset(25,0,.06,3.8,4.6,black);
    for (const s of [-1,1]) {
      const x=25+s*.92;
      inset(x,.1,.09,1.76,4.39,trim);
      inset(x,2.1,.12,1.21,1.9,black);
      inset(x,1.26,.12,1.71,.22,panel);
      post(25+s*1.94,end-.19,0,4.7,.18,.28,black);
    }
    beam([22,4.71,end-.19],[28,4.71,end-.19],.24,.32,trim);
  }
  // Uneven spacing compresses toward the far end. The light strip stops
  // before the last three arches, keeping the figure against a dark wall.
  for (const z of [17,21,26,33,42,53,66,79,92,105]) {
    if (z>=end) continue;
    beam([22,6.22,z],[28,6.22,z],.25,.32,trim);
    for (const s of [-1,1]) {
      const x=25+s*2.93;
      post(x,z,0,6.3,.17,.27,trim);
      post(x,z,4.52,4.71,.28,.39,black);
      beam([x,4.7,z],[25+s*1.8,6.19,z],.16,.23,black);
    }
    if (z===33 || z===53 || z===79 || z===105) {
      beam([23.9,6.03,z],[26.1,6.03,z],.19,.52,black);
      face([25,5.92,z-.19],[1,0,0],[0,0,1],[0,-1,0],1.96,.38,light,true);
    }
  }
}

// The auditorium is a single parallax painting. The swept-back stage and
// curtains in its northern half are *behind* the playable wall. Sample the
// same picture as the existing floor, keeping the radial inlay and events.
function dome(grid,quads,prepare) {
  if (grid.w!==20 || grid.h!==20 || grid.tile(4,19,2)!==786 ||
      grid.map?.parallax_name!=='yuka学園-ドーム体育館内-遠景') return;
  const brick=[264,86,345,151], oak=[181,271,272,284], gold=[273,43,334,46];
  const silk=[218,72,255,156], wood=[143,478,223,553];
  function quad(p,n,[l,t,r,b]) {
    quads.push(prepare({p,n,uv:[[l,t],[l,b],[r,b],[r,t]],atlas:3,
      detail:true,decal:true,solid:false,both:false}));
  }
  // Clockwise along the actual stepped interior. Each cornice runs to
  // the next corner. South transfer doors have only an overhead lintel.
  const half=[[19,18],[24,18],[29,18],[34,18],[34,20],[36,20],[36,24],
    [36,28],[34,28],[34,32],[32,32],[32,34],[30,34],[30,36],[26,36],
    [26,38],[22,38],[22,40]];
  const outline=[...half,...half.map(([x,z])=>[38-x,z]).reverse()];
  for (let i=1;i<outline.length;i++) {
    const [x,z]=outline[i-1], [a,b]=outline[i];
    const len=Math.hypot(a-x,b-z), nx=(z-b)/len, nz=(a-x)/len;
    const n=[nx,0,nz];
    const point=(t,h,d=.024)=>[x+(a-x)*t+d*nx,h,z+(b-z)*t+d*nz];
    function strip(lo,hi,depth,mat) {
      quad([point(0,hi,depth),point(0,lo,depth),point(1,lo,depth),point(1,hi,depth)],n,mat);
    }
    for (let h=z===40 && b===40?4:0;h<12;h+=4) strip(h,h+4,.024,brick);
    if (z!==40 || b!==40) strip(0,.36,.047,oak);
    for (const y of [4,8.5,11.6]) {
      strip(y-.26,y,.05,oak);
      strip(y,y+.09,.05,gold);
    }
    // Scalloped valance with a separately draped gold lower edge.
    for (let k=0;k<4;k++) {
      const p=(j,dy)=>point(j/4,10.3+dy-.79*Math.sin(j*Math.PI/4),.28);
      quad([point(k/4,11.61,.24),p(k,0),p(k+1,0),point((k+1)/4,11.61,.24)],
        n,[275+14*k,20,275+14*(k+1),44]);
      quad([p(k,0),p(k,-.12),p(k+1,-.12),p(k+1,0)],n,gold);
    }
    // The ceiling follows the same stepped perimeter up to a central panel.
    const roof=(j,h,r)=>[19+((j?a:x)-19)*r,h,27+((j?b:z)-27)*r];
    const drop=Math.abs((19-x)*nx+(27-z)*nz);
    for (const [y,r,h,s,mat] of [[12,1,14,.75,wood],[14,.75,14.19,.73,oak],
      [14.19,.73,15.6,.25,wood],[15.6,.25,15.74,.22,gold]])
      quad([roof(0,h,s),roof(0,y,r),roof(1,y,r),roof(1,h,s)],
        [nx*(h-y),-drop*(r-s),nz*(h-y)],mat);
  }
  quad([[15,15.76,30],[15,15.76,25],[23,15.76,25],[23,15.76,30]],[0,-1,0],wood);
  for (const side of [-1,1]) for (const x of [19+side*5,19+side*13.6]) {
    const fold=(i,h)=>[x-1.28+i*.32,h,18.31+(i%2)*.27];
    for (let i=0;i<8;i++) {
      const n=[i%2?1:-1,0,1];
      quad([fold(i,11.88),fold(i,.55),fold(i+1,.55),fold(i+1,11.88)],n,silk);
      quad([fold(i,.55),fold(i,.39),fold(i+1,.39),fold(i+1,.55)],n,gold);
    }
  }
}

// Reception. Thin slatted seats over the existing painted benches, low
// enough for seated sprites e9–11. Keep the aisle on either side of e7.
function reception(grid,{paint,face,beam,post}) {
  if (grid.w!==30 || grid.h!==25 || grid.tile(8,14,2)!==121) return;
  const rail=paint(43,-3,16,2,23,30,28), plaster=paint(43,-1,16);
  const seat=paint(17,-4,29,0,12,31,18), oak=paint(23,-3,21,3,12,27,24);
  const light=paint(29,-4,43,9,8,21,23);
  if (!rail || !plaster || !seat || !oak || !light) return;
  for (const s of [-1,1]) {
    face([29-s,0,43],[0,0,-s],[0,1,0],[s,0,0],2,1,plaster);
    post(29+s*.92,42.23,-4,.72,.16,.34,rail);
  }
  beam([28,.46,42.23],[30,.46,42.23],.36,.39,rail);
  face([29,.35,42.437],[1,0,0],[0,1,0],[0,0,1],1.67,.17,light,true);
  for (const z of [29,37]) for (const x of [17,23,35,41]) {
    for (const d of [-.54,0,.54])
      beam([x-2.86,-3.34,z+d],[x+2.86,-3.34,z+d],.16,.49,seat);
    for (const dx of [-2.48,2.48]) {
      post(x+dx,z,-4,-3.4,.22,1.28,rail);
      post(x+dx,z,-3.53,-3.41,.31,1.62,oak);
    }
  }
  for (const x of [15,43]) {
    for (const s of [-1,1]) post(x+s*1.04,16.13,-4,.28,.17,.32,oak);
    beam([x-1.15,.21,16.13],[x+1.15,.21,16.13],.23,.41,rail);
    face([x,.15,16.35],[1,0,0],[0,1,0],[0,0,1],1.83,.12,light,true);
  }
  for (const x of [20,38]) for (const z of [22,33]) {
    beam([x-3,.28,z],[x+3,.28,z],.16,.69,rail);
    face([x,.19,z-.23],[1,0,0],[0,0,1],[0,-1,0],5.83,.46,light,true);
    for (const s of [-1,1]) post(x+s*2.7,z,.33,1,.07,.07,rail);
  }
}

// The upper landing of the lift is 136 blocks above its machinery. Roof
// only the stone gallery. Beyond its portal the catwalk spans an open shaft.
function landing(grid,{paint,post,beam,face,lamp}) {
  if (grid.w!==55 || grid.h!==100 || grid.tile(28,9,0)!==7472) return;
  const rock=paint(43,137,16), timber=paint(31,136,17,1,4,30,13);
  const metal=paint(31,140,13,11,3,22,26), glass=paint(51,136,17,7,3,14,9);
  if (!rock || !timber || !metal || !glass) return;
  for (let x=29;x<48;x+=2) {
    face([x,140.75,17.5],[1,0,0],[0,0,1],[0,-1,0],2,3,rock);
    for (const s of [-1,1])
      face([x,140.375+.375*s,19+s*2.25-.75],[1,0,0],[0,-.5*s,1],[0,-1,-.5*s],2,1.5,rock);
  }
  for (const x of [28.2,35.76,41.8,47.8]) {
    beam([x,140.4,17.3],[x,140.4,20.7],.39,.29,timber);
    for (const s of [-1,1]) {
      const z=19+s*2.88;
      post(x,z,136,139.82,.41,.35,timber);
      for (const h of [136.3,139.35]) post(x,z,h,h+.22,.46,.4,metal);
      beam([x,139.65,z],[x,140.46,19+s*1.38],.39,.29,timber);
      beam([x,138.61,z],[x,140.23,19+s*.88],.22,.19,timber);
    }
    if (x===35.76 || x===47.8) lamp(x,139.34,19,metal,glass);
  }
  for (const z of [15.87,20.13]) {
    for (const x of [48.25,52.7,57.15,61.6]) {
      post(x,z,135.91,137.65,.31,.31,timber);
      post(x,z,137.55,137.75,.41,.41,metal);
    }
    for (const h of [136.63,137.38]) beam([48,h,z],[61.6,h,z],.13,.13,metal);
  }
}
