import { sample, workshop } from '../../workshop.mjs';

// The block walls end in steps, leaving triangles open below their
// lower edges. Fit a continuous kick plate to the actual visual slope.
function stairSkirt(face,material,wall,side,z,y,count,drop) {
  const run=Math.hypot(2,drop);
  for (let i=0;i<count;i++) {
    face([wall-.025*side,y-(i+.5)*drop-.03,z+1+2*i],[0,-side*drop/run,2*side/run],
      [0,1,0],[-side,0,0],run,drop/2+.16,material);
  }
}

// Mark the four action cells without putting posts between the camera and
// the moving lamp graphics. Only the event page knows which lamps are lit.
export function garden(id, grid, quads, picture, prepare) {
  if (id !== 312 || grid.w !== 60 || grid.h !== 50 || grid.map.tileset_id !== 123) return quads;
  const sockets = [[22,23],[25,23],[22,25],[25,25]];
  if (!sockets.every(([x,z]) => grid.tile(x,z,0) === 1552 && grid.anyPassable(x,z)) ||
      ![22,25].every(x => grid.tile(x,15,2) === 577 && !grid.anyPassable(x,15)) ||
      ![23,24].every(x => grid.anyPassable(x,15) && grid.anyPassable(x,10))) return quads;

  const shop = workshop(quads,picture,prepare);
  const {paint,turned,post,beam} = shop;
  const iron = paint(77,0,21,4,4,28,28);
  const silver = paint(77,3,20,3,3,12,8);
  const ashlar = paint(45,5,20,1,1,31,31);
  const rim = paint(75,1,20,4,5,18,16);
  if (!iron || !silver || !ashlar || !rim) return quads;
  for (const [x,z] of sockets) {
    turned(2*x+1,2*z+1,0,.94,[
      [.036,.91,iron],[.048,.76,silver],[.055,.56,iron],[.061,.47,rim],
    ],iron);
  }

  // The two masonry ends at y=15 frame the view from the lamps. Keep
  // both lanes (x=23,24), the camera pan and the ten event rows clear.
  for (const side of [-1,1]) {
    const x = 48+side*3;
    post(x,31,4,4.24,1.95,1.95,iron);
    post(x,31,4.24,4.48,1.74,1.74,rim);
    post(x,31,4.48,6.2,1.22,1.22,ashlar);
    post(x,31,6.2,6.37,1.62,1.62,silver);
    post(x,31,6.37,6.68,1.82,1.82,iron);
    beam([x,6.78,31],[48,8.38,31],.48,1.22,ashlar);
    beam([x+side*.22,7.12,31],[48,8.84,31],.19,1.48,iron);
    // Shallow returns on the blank north face, outside the stair cells.
    post(x,20.14,0,10.1,.64,.32,ashlar);
    for (const y of [.28,4.1,9.7]) post(x,20.2,y,y+.23,.86,.46,iron);
  }
  // Three adjoining lanes climb six blocks to the 316 transfer.
  if ([49,50,51].every(x=>[32,33,34].every(z=>grid.tile(x,z,2)===x-29)) &&
      grid.tile(50,31,0)===1536 && grid.tile(50,35,0)===1552) {
    for (const side of [-1,1]) stairSkirt(shop.face,iron,101+3*side,side,64,6,3,2);
  }
  pool(grid,shop,ashlar,iron,silver);
  cloister(grid,shop,ashlar,iron,rim,silver);
  post(48,31,8.06,8.97,.63,1.53,rim);
  beam([44.52,10.07,20.2],[51.48,10.07,20.2],.34,.5,iron);
  return quads;
}

// Reflect the broken rhythm of the side galleries in the shallow pool.
// Use only the water tiles for the highlights. The inlaid stone rim stays
// inside the island perimeter, below the action sprites on the sockets.
function pool(grid,{face},stone,iron,silver) {
  if (![22,25].every(x=>grid.tile(x,22,0)===2748 && grid.tile(x,26,0)===2740)) return;
  const line=(x,z,y,w,d,mat)=>face([x,y,z+d/2],[1,0,0],[0,0,-1],[0,1,0],w,d,mat);
  for (const s of [-1,1]) {
    for (let i=0;i<8;i++) {
      const t=i-3.5, mat=i%2===0 ? stone : silver;
      line(48+t,49+s*2.88,.024,.97,.22,mat);
      if (Math.abs(t)<3) line(48+s*3.88,49+t,.024,.22,.97,mat);
    }
    line(48,49+s*2.73,.02,7.54,.06,iron);
    line(48+s*3.73,49,.02,.06,5.4,iron);
  }
  // Deterministic, offset strokes. Leave the centre of each approach open.
  for (let x=14;x<=34;x++) for (let z=16;z<=33;z++) {
    if (grid.tile(x,z,0)!==2720 || !grid.anyPassable(x,z)) continue;
    const bank=Math.min(x-14,34-x), edge=Math.max(Math.abs(x-23.5)-1.5,Math.abs(z-24)-1);
    const seed=(x*67+z*31+x*z*13)%101;
    if (seed>=(bank<3 ? 63 : edge<4 ? 38 : 10)) continue;
    const u=2*x+.64+(seed%9)*.09, v=2*z+.52+((seed*7)%15)*.06;
    line(u,v,.016,.38+(seed%6)*.13,.075,stone);
    if (seed%3!==0) line(u+.21,v+.18,.016,.22+(seed%4)*.09,.043,silver);
    if (bank<3) line(u-.17,v-.21,.016,.33,.104,iron);
  }
}

// The snowfield's door is a moving event on open ground. Build the shrine
// into the tree line behind it. Even the two empty SEN pages stay walkable.
export function snowGate(grid, quads, picture, prepare) {
  if (grid.w!==35 || grid.h!==50 || grid.map.tileset_id!==54 ||
      ![13,17,21].every(x=>grid.tile(x,5,2)===649 && !grid.anyPassable(x,5)) ||
      !grid.anyPassable(17,8)) return quads;
  const {paint,post,beam,turned,lamp,face} = workshop(quads,picture,prepare);
  const bark = paint(13,3,44,2,5,14,27);
  const shadow = paint(13,3,44,16,5,24,26);
  const frost = paint(27,0,13,3,5,27,24);
  const slate = paint(3,12,1,15,18,25,25);
  if (!bark || !shadow || !frost || !slate) return quads;

  // Recessed fanlight, snow-capped buttresses and the high collar beam.
  for (const s of [-1,1]) {
    const x=35+s*4.7;
    post(x,11.84,0,10.45,1.42,.93,bark);
    post(x,12.16,.9,9.85,.85,.42,shadow);
    for (const h of [.1,.8,7.5,9.45]) {
      post(x,12,h,h+.43,1.86,1.18,slate);
      post(x,12,h+.43,h+.57,1.96,1.28,frost);
    }
    beam([x,6.9,12.6],[35+s*1.85,10,12.6],.52,.67,bark);
    beam([35+s*7.6,8.9,13],[35,14.3,13],.91,4.2,shadow);
    beam([35+s*7.8,9.48,13],[35,14.98,13],.47,4.42,frost);
    beam([35+s*5.4,9.6,13.15],[35,13.55,13.15],.24,.3,slate);
    beam([x,8.1,12],[x,8.1,14.1],.3,.3,bark);
    post(x,14,6.35,8.1,.11,.11,shadow);
    lamp(x,5.46,14,shadow,frost);
    for (const u of [7,9]) {
      const a=35+s*u;
      post(a,11.82,0,6.1,.8,.76,bark);
      turned(a,11.8,6.1,.84,[[6.42,.92,slate],[7.54,.13,frost]],frost);
    }
    for (const h of [3.5,5.6]) {
      beam([x,h,12.09],[35+s*9,h,12.09],.38,.42,bark);
      beam([x,h+.25,12.09],[35+s*9,h+.25,12.09],.15,.53,frost);
    }
  }
  beam([29,9.98,12.54],[41,9.98,12.54],.58,.82,bark);
  for (let i=-4;i<=4;i++) {
    const h=3.18-Math.abs(i)*.62;
    post(35+i*.88,12.28,10.24,10.24+h,.87,.59,shadow);
    face([35+i*.88,10.28,12.59],[1,0,0],[0,1,0],[0,0,1],.34,h*.84,slate,true);
  }
  turned(35,13,14.52,.77,[[14.89,.81,bark],[15.18,.55,frost],[16.68,.07,slate]],frost);
  // Twin rows of distant, frosted spires break up the flat canopy.
  for (const [x,z,h] of [[12,17,8],[18,11,6],[24,7,8],[46,7,7],[54,11,8],[60,19,6]]) {
    post(x,z,11.8,12+h,.51,.51,bark);
    for (let i=0;i<3;i++) {
      const y=11.94+i*h*.31, r=h*(.39-.08*i);
      turned(x,z,y,r,[[y+.32,r,slate],[y+.5,r+.07,frost],[y+h*.51,.04,frost]],frost);
    }
  }
  return quads;
}

// The chase runs four blocks below the service level. Keep the crane
// rails at the wall heads, above the actor jumps and the glass sequence.
export function foundry(grid, quads, picture, prepare) {
  if (grid.w!==90 || grid.h!==40 || grid.map.tileset_id!==123 ||
      ![[8,18],[57,7],[23,15],[81,32]].every(([x,z])=>grid.tile(x,z,0)===1567)) return quads;
  const {paint,beam,post,face,cutout} = workshop(quads,picture,prepare);
  const iron = paint(6,3,1,2,3,12,28);
  const red = paint(6,1,3,6,3,26,28);
  const tin = paint(34,3,3,2,3,19,27);
  const glass = paint(132,3,7,5,4,20,19);
  if (!iron || !red || !tin || !glass) return quads;
  // Separate bays for the loading dock, ward aisle, shelter and exit.
  function rail(east,x,z,len,span,bays) {
    const at = (along,across,y)=>east ? [x+along,y,z+across] : [x+across,y,z+along];
    const bar = (a,b,w,d,mat)=>beam(a,b,east ? d : w,east ? w : d,mat);
    for (const sign of [-1,1]) {
      const u = sign*(span-.45);
      bar(at(0,u,1.54),at(len,u,1.54),.42,.48,iron);
      bar(at(0,u,1.25),at(len,u,1.25),.54,.13,red);
      bar(at(0,sign*.92,1.36),at(len,sign*.92,1.36),.18,.17,tin);
    }
    for (let i=0;i<=bays;i++) {
      const v = i*len/bays;
      bar(at(v,-span,1.02),at(v,span,1.02),.26,.33,iron);
      for (const s of [-1,1]) {
        const [a,,b] = at(v,s*(span-.35),0);
        post(a,b,.08,1.83,.41,.41,red);
        beam(at(v,s*(span-.35),.05),at(v,s*(span-1.4),1.05),.19,.23,tin);
      }
      if (i===bays) break;
      const [a,,b]=at(v+len/bays/2,0,2);
      const w=east ? len/bays : span*2, d=east ? span*2 : len/bays;
      face([a,1.94,b-d/2],[1,0,0],[0,0,1],[0,-1,0],w,d,red);
      if (i%2===0) {
        post(a,b,1.28,1.94,.13,.13,tin);
        post(a,b,1.1,1.29,2.4,.85,iron);
        face([a,1.09,b-.32],[1,0,0],[0,0,1],[0,-1,0],2.16,.64,glass,true);
      }
    }
  }
  rail(false,17,32,8,3,2);
  rail(true,10,28,62,2,7);
  rail(false,49,30,26,4,3);
  rail(false,115,10,18,2,3);
  rail(false,145,34,30,2,4);
  rail(true,142,66,32,2,4);
  // The stacked beds at (52–53,27) hide the one-tile turn until the last
  // stride. Run the crane into the end wall and around its north return.
  // The diagonal braces point along the slot, never across its mouth.
  const returnBay=grid.tile(52,27,2)===146 && grid.tile(53,27,2)===147 &&
      [26,27,28].every(z=>grid.tile(54,z,0)===1567 && grid.anyPassable(54,z)) &&
      [27,28,29,30].every(z=>grid.tile(55,z,0)===6832);
  rail(true,46,60,returnBay ? 64 : 58,2,returnBay ? 8 : 7);
  if (returnBay) {
    beam([109.8,1.54,52],[109.8,1.54,58.4],.41,.4,iron);
    beam([109.92,-2.97,52],[109.92,-2.97,62],.17,.23,red);
    for (const z of [57.7,59.15,60.6]) {
      for (const s of [-1,1]) {
        // Stagger the meeting ends so their outer faces never coincide.
        const x=109.9+s*.015;
        beam([x,-1.89,z-.57],[x,-1.89+s*.78,z+.51],.23,.22,tin);
      }
    }
    beam([108,.6,55],[110,.6,55],.35,.46,iron);
    beam([108.04,.59,55],[108.04,1.54,58.45],.22,.24,red);
  }
  // The door at the end of the narrow spur has a moving leaf (e7).
  // Set a recessed metal frame on its wall, behind the leaf at z=10.05.
  if (grid.tile(57,4,0)===6616 && grid.tile(57,5,0)===1567 &&
      [56,58].every(x=>grid.tile(x,5,2)===718 && !grid.anyPassable(x,5))) {
    for (const x of [113.78,116.22]) {
      post(x,10.12,-4,.42,.3,.28,iron);
      post(x,10.29,-3.86,.24,.13,.09,tin);
    }
    beam([113.46,.33,10.15],[116.54,.33,10.15],.38,.46,iron);
    face([115,.19,10.39],[1,0,0],[0,1,0],[0,0,1],1.85,.26,glass);
  }

  // At the last blind turn the crane rails carry on past the stairs.
  // Turn the wall stripe around the jambs and follow the actual 1:2
  // slope. The three touch cells (e2, e8, e9) stay entirely clear.
  if (grid.tile(80,31,2)===598 && grid.tile(84,31,2)===599 &&
      [81,82,83].every(x=>grid.tile(x,31,2)===x-61 && grid.tile(x,28,2)===x-77 &&
        grid.anyPassable(x,31) && grid.anyPassable(x,28))) {
    for (const side of [-1,1]) {
      const wall=165+3*side;
      const jamb=wall+side*.86;
      post(jamb,64.04,-3.98,.86,.54,.16,iron);
      for (let i=0;i<4;i++) {
        const y=-3.6+i*.98;
        beam([jamb-.54*side,y,64.16],[jamb+.54*side,y+.54,64.16],.24,.1,tin);
      }
      stairSkirt(face,iron,wall,side,56,0,4,1);
      beam([wall,-2.76,64.08],[jamb+side*.4,-2.76,64.08],.2,.22,red);
      beam([wall-.06*side,-2.76,64],[wall-.06*side,.24,58],.18,.21,red);
    }
  }
  // The opposed chairs are static tiles. Retain the painted arms and
  // legs on the two sides, with the back against the wall of the aisle.
  const removed=new Set();
  for (const q of quads) {
    if (!q.standee || q.atlas!==0 || q.n[2]!==1 || q.c[1]!==-3) continue;
    const [x,,z]=q.c, tx=(x-1)/2, tz=(z-1)/2;
    if (tx!==52 && tx!==54 || tz<16 || tz>30) continue;
    const side=tx===54 ? 1 : -1;
    if (grid.tile(tx,tz,2)!==(side===1 ? 87 : 86) || grid.anyPassable(tx,tz)) continue;
    const cross=quads.find(v=>v.standee && v.atlas===0 && v.n[0]===1 &&
      v.c.every((a,k)=>a===q.c[k]) && v.uv.every((uv,k)=>uv.every((a,j)=>a===q.uv[k][j])));
    if (!cross) continue;
    removed.add(q);
    removed.add(cross);
    const [l,t,r,b]=sample(q);
    for (const s of [-1,1])
      cutout([x,-4,z+s*.48],[s,0,0],[0,1,0],[0,0,s],2,2,s===1 ? [l,t,r,b] : [r,t,l,b]);
    post(x-side*.05,z,-3.6,-3.06,.92,.95,sample(q,11,15,19,24));
    beam([x+side*.31,-3.22,z],[x+side*.61,-2.16,z],.23,.95,
      side===1 ? sample(q,22,6,25,11) : sample(q,7,6,10,11));
  }
  return removed.size ? quads.filter(q=>!removed.has(q)) : quads;
}

// An enclosed washroom with a slatted extractor on the far wall. All
// silhouettes are above the detection grid, including the gap at (13,8).
export function refuge(grid, quads, picture, prepare) {
  if (grid.w!==23 || grid.h!==20 || grid.map.tileset_id!==123 || grid.tile(11,9,0)!==1550) return quads;
  const {paint,post,beam,face} = workshop(quads,picture,prepare);
  const iron=paint(15,6,7,4,4,22,16), wall=paint(15,1,14), ivory=paint(17,0,17,2,4,18,14);
  if (!iron || !wall || !ivory) return quads;
  for (let x=16;x<=28;x+=4) {
    face([x,5.94,14],[1,0,0],[0,0,1],[0,-1,0],4,10,wall);
    beam([x-2,5.78,14],[x-2,5.78,24],.14,.23,iron);
  }
  for (const x of [15,29]) {
    beam([x,4.86,14],[x,4.86,24],.19,.19,iron);
    for (const z of [15,19,23]) post(x,z,4.72,5.92,.25,.24,iron);
  }
  for (const z of [16,20]) {
    post(22,z,5.4,5.93,4.12,.82,iron);
    face([22,5.38,z-.28],[1,0,0],[0,0,1],[0,-1,0],3.82,.56,ivory,true);
  }
  for (const x of [18,26]) {
    post(x,21.92,2.1,3.7,3.16,.15,iron);
    for (let i=0;i<6;i++) beam([x-1.42,2.29+i*.23,21.79],[x+1.42,2.29+i*.23,21.79],.11,.19,wall);
  }
  return quads;
}

// The north and south walls are low. The two long wings rise twelve
// blocks above the animated water. Keep both side doors and their actors
// between the pilasters, and never bridge the event-built stairs.
function cloister(grid,shop,stone,iron,cap,glass) {
  if (![13,35].every(x=>[16,21,27,33].every(z=>
      grid.tile(x,z,2)===584 && !grid.anyPassable(x,z)) &&
      [24,25,26].every(z=>grid.anyPassable(x,z)))) return;
  const {beam,post,turned,lamp} = shop;
  for (const s of [-1,1]) {
    const x=49+22*s;
    for (const [start,end] of [[30,48],[54,72]]) {
      for (const [y,w,d,mat] of [[4.1,2.27,.27,iron],[11.82,2.56,.43,cap],[12.28,2.31,.51,stone]])
        beam([x,y,start],[x,y,end],w,d,mat);
      // Three pointed bays, visible both from the landing and the water.
      for (const sign of [-1,1]) {
        const a=x+sign*1.12;
        for (let i=0;i<=3;i++) {
          const z=start+i*6+(i===0 ? .35 : i===3 ? -.35 : 0);
          post(a,z,3.98,10.83,.36,.46,stone);
          post(a,z,4.29,8.86,.43,.21,iron);
          post(a,z,8.78,9.22,.52,.72,cap);
          if (i>0) beam([a,9,z],[a,11.62,start+i*6-3],.39,.4,stone);
          if (i<3) beam([a,9,z],[a,11.62,start+i*6+3],.39,.4,stone);
        }
      }
      // The top line steps up at the two ends of each gallery.
      for (const z of [start+1,end-1]) {
        post(x,z,12.52,13.52,1.9,1.9,stone);
        post(x,z,13.52,13.81,2.32,2.32,cap);
        turned(x,z,13.81,1.15,[[14.12,1.19,iron],[17.54,.12,iron],[17.93,.08,cap]],cap);
      }
    }
    beam([x,10.77,48],[x,10.77,54],1.64,.83,iron);
    for (const direction of [-1,1]) {
      beam([x,7.67,51+direction*3.2],[x,10.63,51],1.67,.58,stone);
      const u=x+direction*.72;
      post(u,51,8.12,10.5,.09,.09,iron);
      lamp(u,7.28,51,iron,glass);
    }
  }
}
