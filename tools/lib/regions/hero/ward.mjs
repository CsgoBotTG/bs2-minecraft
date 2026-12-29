import { workshop } from '../../workshop.mjs';

// Elevator face, stair openings (centre and wall plane) in block units.
// The landings are offset on floor three. On four there is no upward stair.
const landings = new Map([
  [319, {lift:[73,18], stairs:[[23,16],[21,38]]}],
  [321, {lift:[51,20], stairs:[[25,36]]}],
]);

export function ward(id, grid, quads, picture, prepare) {
  const plan = landings.get(id);
  if (!plan || grid.w !== 75 || grid.h !== 25 || grid.map.tileset_id !== 123) return quads;
  const [x,z] = plan.lift;
  const cell = (x-1)/2, row = z/2;
  if (grid.tile(cell,row-1,2) !== 945 || grid.tile(cell-1,row-1,2) !== 944 ||
      !grid.anyPassable(cell,row) || grid.anyPassable(cell,row-1) ||
      !plan.stairs.every(([a,b]) => grid.tile((a-1)/2,b/2-(b===16 ? 1 : 0),2) === (b===16 ? 21 : 5)))
    return quads;

  const {paint,post,beam,face} = workshop(quads,picture,prepare);
  const steel = paint(x,1,z,3,4,13,28);
  const dark = paint(x,3,z,0,18,2,30);
  const light = paint(x,3,z,3,2,13,7);
  const enamel = paint(x,5,z,2,4,5,9);
  if (!steel || !dark || !light || !enamel) return quads;

  // Leave the original buttons and the floor number between the jambs.
  for (const side of [-1,1]) {
    const u = x+side*1.22;
    post(u,z+.1,0,5.83,.23,.24,dark);
    post(u,z+.23,.25,5.54,.11,.06,steel);
    post(u,z+.15,0,.32,.4,.32,steel);
    post(u,z+.15,5.59,5.88,.4,.32,steel);
  }
  beam([x-1.52,5.94,z+.22],[x+1.52,5.94,z+.22],.2,.58,dark);
  beam([x-1.42,5.78,z+.26],[x+1.42,5.78,z+.26],.12,.42,steel);
  beam([x-1,4.05,z+.1],[x+1,4.05,z+.1],.1,.22,dark);

  // A transverse light box is readable from either direction. All of
  // its parts hang above the beds and the three playable stair tiles.
  for (const [a,b] of plan.stairs) {
    beam([a-3.14,5.74,b],[a+3.14,5.74,b],.31,.46,dark);
    for (const side of [-1,1]) {
      const u = a+side*2.95;
      beam([u,4.24,b],[a+side*1.6,5.71,b],.18,.26,steel);
      post(u,b,4.1,5.79,.23,.41,dark);
      post(a+side*.85,b,4.97,5.61,.07,.08,steel);
      face([a,4.59,b+side*.206],[side,0,0],[0,1,0],[0,0,side],2.15,.29,enamel,true);
    }
    post(a,b,4.51,4.99,2.42,.4,dark);
    post(a,b,4.94,5.06,2.61,.5,steel);
    face([a,4.5,b+.16],[1,0,0],[0,0,-1],[0,-1,0],2.13,.32,light,true);
  }
  return quads;
}

// Coordinates in blocks. Each wing samples its own brick, frame and glass
// from the unmodified mesh. The piano hall and toy room use other tilesets.
const rooms = new Map([
  [310,[28,25,123,[13,1,12],[13,0,13],[13,6,7]]],
  [316,[75,25,123,[14,3,13],[13,0,19],[15,3,10]]],
  [317,[21,22,123,[19,0,19],[16,1,21],[17,6,13]]],
  [318,[70,20,123,[13,3,12],[41,6,15],[27,5,12]]],
  [319,[75,25,123,[23,3,8],[23,5,8],[23,1,8]]],
  [320,[70,40,33,[15,10,3],[15,0,13],[78,3,3]]],
  [321,[75,25,123,[21,1,16],[23,0,17],[21,3,8]]],
  [322,[30,40,123,[44,3,7],[33,1,4],[33,3,4]]],
  [323,[20,20,51,[19,0,19],[5,6,7],[5,5,4]]],
  [324,[28,30,123,[27,3,4],[37,0,13],[27,0,15]]],
  [358,[23,25,123,[22,3,31],[12,5,7],[12,1,11]]],
]);

export function interiors(id,grid,quads,picture,prepare) {
  const plan=rooms.get(id);
  if (!plan || grid.w!==plan[0] || grid.h!==plan[1] || grid.map.tileset_id!==plan[2]) return quads;
  const {paint,beam,post,face,lamp,turned}=workshop(quads,picture,prepare);
  const plaster=paint(...plan[3],4,4,28,28);
  const iron=paint(...plan[4],3,5,19,26);
  const glass=paint(...plan[5],5,3,21,17);
  if (!plaster || !iron || !glass) return quads;

  // Undersides are one-sided so an overhead camera can still see actors.
  function ceiling(x,z,y,w,d,mat,lit=false) {
    face([x,y,z-d/2],[1,0,0],[0,0,1],[0,-1,0],w,d,mat,lit);
  }
  function strip(x,z,y,w) {
    for (const s of [-1,1]) post(x+s*w*.36,z,y+.17,y+.86,.06,.06,iron);
    post(x,z,y,y+.19,w,.78,iron);
    ceiling(x,z,y-.015,w-.22,.54,glass,true);
    for (const s of [-1,1])
      face([x,y+.02,z+s*.395],[s,0,0],[0,1,0],[0,0,s],w-.28,.09,glass,true);
  }
  // Clerestory down the long axis. The ceiling panels are split at the
  // frames so no single face spans an entire corridor or disappears early.
  function gallery(x0,x1,z,width,count,high,style) {
    const pitch=(x1-x0)/count, half=width/2;
    for (let i=0;i<count;i++) {
      const x=x0+(i+.5)*pitch;
      for (const s of [-1,1]) {
        ceiling(x,z+s*(half+1.5)/2,high,pitch,half-1.5,plaster);
        const edge=z+s*1.5;
        beam([x-pitch/2,high-.08,edge],[x+pitch/2,high-.08,edge],.26,.29,iron);
        face([x,high,edge],[s,0,0],[0,1,0],[0,0,s],pitch,.61,iron);
      }
      ceiling(x,z,high+.59,pitch,3,style==='glass' ? glass : plaster,style==='glass');
      if (style==='pendant') {
        post(x,z,high-1.05,high+.61,.1,.1,iron);
        lamp(x,high-1.94,z,iron,glass);
      } else if (style==='strip' || (style==='glass' && i%2===0)) strip(x,z,high-.38,4.3);
      else if (style==='paired') for (const s of [-1,1]) strip(x,z+s*3,high-.84,3.1);
    }
    for (let i=0;i<=count;i++) {
      const x=x0+pitch*i;
      beam([x,high-.29,z-half],[x,high-.29,z+half],.34,.43,iron);
      for (const s of [-1,1]) {
        const end=z+s*(half-.31);
        post(x,end,high-1.68,high,.46,.41,iron);
        beam([x,high-1.68,end],[x,high-.26,end-s*2.08],.23,.24,iron);
      }
    }
  }

  // The bed bays line up with the gaps in the original privacy curtains.
  if (id===310) {
    for (const z of [15,33]) gallery(8,48,z,6,5,5.86,'strip');
    for (let x=10;x<=46;x+=4) {
      beam([x,5.78,18],[x,5.78,30],.12,.21,iron);
      for (const z of [19,29]) post(x,z,5.44,5.95,.36,.38,iron);
    }
    for (const x of [16,28,40]) strip(x,24,5.12,5);
  }
  if (id===316) {
    gallery(10,28,25,18,2,5.96,'pendant');
    ceiling(17,13,5.91,6,6,plaster);
    ceiling(17,37,5.91,6,6,plaster);
    ceiling(30,25,5.91,4,10,plaster);
    gallery(32,136,27,18,10,5.96,'pendant');
    // Timber lining of the high arch above the first stair.
    for (const z of [17,31]) for (const s of [-1,1])
      beam([19+s*8,4.5,z],[19+s*4,6.1,z],.32,.45,iron);
  }
  if (id===317) {
    // Lift cabin. Recessed ceiling grille, a pair of handrails on the
    // side walls and fluted corners around the existing centre control.
    ceiling(21,21,5.87,10,6,plaster);
    post(21,21,5.47,5.92,6.2,3.6,iron);
    ceiling(21,21,5.45,5.84,3.29,glass,true);
    for (let x=19;x<=23;x++) beam([x,5.43,19.25],[x,5.43,22.75],.12,.15,iron);
    for (const s of [-1,1]) {
      const x=21+s*4.88;
      for (const z of [18.21,23.79]) {
        post(x,z,0,5.9,.34,.39,iron);
        post(x-s*.14,z,.18,5.65,.09,.1,glass);
      }
      for (const h of [.25,1.36,4.94]) beam([x,h,18],[x,h,24],.21,.16,iron);
    }
  }
  if (id===318) {
    gallery(12,40,28,16,3,5.96,'paired');
    gallery(82,114,28,16,4,5.96,'strip');
  }
  if (id===319) {
    gallery(14,34,26,20,2,5.96,'glass');
    ceiling(23,12,5.89,6,8,plaster);
    ceiling(21,40,5.89,6,8,plaster);
    ceiling(38,26,5.89,8,12,plaster);
    // The trees in the conservatory are taller than the landing. Raise
    // the ridge and close the two clerestory walls above the old masonry.
    gallery(42,134,27,18,10,9.15,'glass');
    for (const s of [-1,1]) {
      const z=27+s*9;
      const low=s===1 ? 2 : 6;
      for (let i=0;i<10;i++) {
        const x=42+(i+.5)*9.2;
        face([x,low,z],[-s,0,0],[0,1,0],[0,0,-s],9.2,9.15-low,plaster);
        const u=x-4.6;
        post(u,z,low,9.1,.25,.34,iron);
        beam([u,6.2,z],[u+9.2,6.2,z],.3,.39,iron);
        for (const dx of [-2.2,2.2])
          face([x+dx,6.68,z-s*.04],[-s,0,0],[0,1,0],[0,0,-s],3.96,1.87,glass,true);
      }
      face([88+s*46,6,27],[0,0,s],[0,1,0],[-s,0,0],18,3.15,plaster);
    }
  }
  if (id===321) {
    gallery(14,36,28,16,2,5.96,'strip');
    ceiling(24,18,5.9,8,4,plaster);
    ceiling(25,39,5.9,6,6,plaster);
    ceiling(41,26,5.9,10,12,plaster);
    gallery(46,140,27,14,12,5.96,'paired');
  }

  // Narrow recesses in the bare south-facing wall strips. Keep the
  // masonry intact and frame only uninterrupted panels beyond the doors.
  function window(x,z,w,h,sill,bars) {
    const front=(y,d,width,height,mat,lit=false)=>
      face([x,y,z+d],[1,0,0],[0,1,0],[0,0,1],width,height,mat,lit);
    front(sill,.045,w,h,iron);
    front(sill+.13,.063,w-.26,h-.26,glass,true);
    for (let i=0;i<=bars;i++) {
      const u=x+(w-.16)*(i/bars-.5);
      post(u,z+.11,sill,sill+h,.15,.14,iron);
    }
    for (const y of [sill,sill+h*.71,sill+h])
      beam([x-w/2,y,z+.14],[x+w/2,y,z+.14],.13,.18,iron);
    post(x,z+.17,sill-.17,sill,w+.42,.35,plaster);
    post(x,z+.13,sill+h,sill+h+.28,w+.3,.27,iron);
  }
  if (id===310) for (const x of [19,35,43]) window(x,12,3.6,2.34,3.05,3);
  if (id===316) for (const x of [25,86,100,114,126]) window(x,18,4.6,3.29,1.87,4);
  if (id===318) for (const x of [23,98,106]) window(x,20,3.45,2.55,2.8,4);
  if (id===319) for (const x of [48,61,68,80,92,105,116]) window(x,18,4.28,2.5,2.88,3);
  // Match the barred transom on both sides of the isolation entrance.
  // Leave the two-block moving leaf and the return lane entirely clear.
  function transom(x,z,sign) {
    for (const side of [-1,1]) {
      const u=x+side*1.23;
      post(u,z+sign*.16,1.65,5.48,.35,.34,iron);
      post(u,z+sign*.36,1.65,5.48,.13,.09,plaster);
    }
    for (const y of [4.15,5.51])
      beam([x-1.48,y,z+sign*.21],[x+1.48,y,z+sign*.21],.22,.47,iron);
    face([x,4.24,z+sign*.04],[sign,0,0],[0,1,0],[0,0,sign],2.14,1.18,glass);
    for (const dx of [-.54,0,.54])
      post(x+dx,z+sign*.24,4.23,5.41,.1,.15,iron);
  }
  if (id===321) {
    for (const x of [17,65,98]) window(x,20,3.65,1.68,3.5,5);
    if ([50,51,52].every(x=>grid.tile(x,9,0)===6616) && grid.tile(51,10,0)===1625)
      transom(103,20,1);
  }

  if (id===320) {
    // A timber music gallery. Dark and light slats repeat the spacing of
    // grouped piano keys in the cornice, well above the scripted audience.
    gallery(12,40,18,10,3,8.2,'pendant');
    gallery(70,110,64,16,4,8.35,'pendant');
    // The playable audience aisle is lower than the piano platform. The
    // vault bears on the two brick faces, with no posts in the orchestra.
    for (let i=0;i<7;i++) {
      const z=i*8;
      for (const s of [-1,1]) {
        const x=87+s*8.81;
        post(x,z+.55,2.15,8.12,.33,.66,iron);
        post(x,z+.55,4.61,5.04,.48,.88,plaster);
        beam([x,4.97,z+.55],[87+s*6.43,8.1,z+.55],.37,.45,iron);
        beam([87+s*6.43,8.1,z+.55],[87,10.41,z+.55],.48,.53,iron);
        beam([x,7.68,z],[x,7.68,z+8],.45,.4,iron);
        const side=Math.hypot(9,2.65);
        face([87+s*4.5,9.42,z],[9/side,-s*2.65/side,0],[0,0,1],
          [-s*2.65/side,-9/side,0],side,8,plaster);
        if (i%2===0) {
          beam([x,4.11,z+.55],[x-s*.84,4.11,z+.55],.12,.18,iron);
          lamp(x-s*.71,4.17,z+.55,iron,glass);
        }
      }
      beam([87,10.36,z],[87,10.36,z+8],.48,.48,iron);
      if (i%2===1) {
        post(87,z+.55,7.01,10.38,.12,.12,iron);
        turned(87,z+.55,6.78,1.64,[[7.04,1.81,iron],[7.58,.17,plaster]],iron);
        for (const s of [-1,1]) lamp(87+s*1.27,6.02,z+.55,iron,glass);
      }
    }
    for (const z of [57,71]) {
      beam([70,6.36,z],[110,6.36,z],.47,.66,iron);
      for (let i=0;i<35;i++) {
        const x=70+(i+.5)*40/35;
        post(x,z,6.59,7.62,1.02,.34,glass);
        if (![2,6].includes(i%7)) post(x+.52,z,7.09,7.73,.39,.55,iron);
      }
    }
    for (const x of [18,35]) window(x,x===18 ? 10 : 12,5.6,4.5,2.05,4);
  }
  if (id===322) {
    // Ten inspection bays on the left side of a long, high isolation ward.
    window(35,6,8,2.05,1.87,7);
    face([35,4,6],[1,0,0],[0,1,0],[0,0,1],14,2.84,plaster);
    // The south wall stops at four blocks. Return the high wall above
    // it and step the ceiling down inside the one-tile passage to e13.
    if (grid.tile(15,37,0)===6261 && grid.tile(17,37,0)===6259 &&
        [37,38,39].every(z=>grid.tile(16,z,0)===1561)) {
      face([35,4,74],[-1,0,0],[0,1,0],[0,0,-1],14,2.84,plaster);
      ceiling(33,77,4,2,6,plaster);
      transom(33,74,-1);
    } else ceiling(33,78,6.84,6,4,plaster);
    for (let i=0;i<10;i++) {
      const z=9.5+i*7;
      ceiling(35,z,6.84,14,7,plaster);
      face([28,4,z],[0,0,-1],[0,1,0],[1,0,0],7,2.84,plaster);
      beam([27,5.9,z],[42,5.9,z],.31,.46,iron);
      beam([27,4.02,z],[30.2,5.95,z],.32,.38,iron);
      post(27.4,z,3.96,6.89,.53,.6,plaster);
      strip(32,z,5.12,3.4);
      beam([39,6.24,z-3.5],[39,6.24,z+3.5],.4,.48,iron);
    }
  }
  if (id===323) {
    // Toy-room canopy: brass hoops carrying three different tiers of
    // lights. Nothing is attached to the present and trap event cells.
    for (const x of [10,20,30]) ceiling(x,18,6.1,10,22,plaster);
    for (const [x,z,r] of [[12,14,1.8],[20,23,3.2],[28,14,1.8]]) {
      post(x,z,5.13,6.2,.22,.22,iron);
      turned(x,z,4.7,r,[[4.94,r,iron],[5.55,.24,plaster]],iron);
      for (let i=0;i<6;i++) {
        const a=i*Math.PI/3;
        const u=x+Math.sin(a)*r*.81,v=z+Math.cos(a)*r*.81;
        const h=3.45+.31*(i%2);
        post(u,v,h+.48,4.98,.06,.06,iron);
        turned(u,v,h,.06,[[h+.22,.32,glass],[h+.46,.26,plaster],[h+.57,.06,iron]],iron);
      }
    }
  }
  if (id===324) {
    // Two offset rooms joined by a marble spine. Suspend the lamps
    // between, rather than over, the rows of high cupboards.
    for (const [x,z,w,d] of [[31,15,18,6],[26,29,32,22],[26,48,32,16]]) {
      for (const side of [-1,1]) {
        ceiling(x+side*w/4,z,5.99,w/2,d,plaster);
        beam([x+side*2,6.07,z-d/2],[x+side*2,6.07,z+d/2],.24,.33,iron);
      }
      const bays=Math.ceil(d/8);
      for (let i=0;i<bays;i++) {
        const v=z+d*((i+.5)/bays-.5);
        beam([x-w/2,5.92,v],[x+w/2,5.92,v],.22,.37,iron);
        post(x,v,5.15,6.22,.14,.14,iron);
        lamp(x,4.28,v,iron,glass);
      }
    }
    ceiling(20,58,5.98,6,4,plaster);
    for (const x of [26,38]) window(x,12,2.8,2.3,3,2);
  }
  if (id===358) {
    // Glazed upper passage over the wheelchair. The side ribs start
    // at the tops of the existing columns instead of closing the path.
    for (let i=0;i<3;i++) {
      const z=16+4*i;
      for (const s of [-1,1]) {
        const x=23+5*s;
        beam([x,7.86,z],[23,10.78,z],.42,.34,iron);
        beam([x,7.86,z],[x,7.86,z+4],.38,.36,iron);
        const slope=Math.hypot(5,2.92);
        face([23+s*2.5,9.45,z],[5/slope,-s*2.92/slope,0],[0,0,1],
          [-s*2.92/slope,-5/slope,0],slope,4,glass,i%3===1);
      }
      beam([23,10.78,z],[23,10.78,z+4],.32,.32,iron);
      if (i%2===0) {
        post(23,z,8.04,10.8,.13,.13,iron);
        lamp(23,7.16,z,iron,glass);
      }
    }
    // The centre aisle is only one tile wide. Recess the luminous
    // panels into its side faces and tie them above head height.
    for (const s of [-1,1]) {
      const x=23+s*.96;
      for (const h of [1.71,3.46]) beam([x,h,28],[x,h,42],.11,.14,iron);
      for (const z of [29,33,37,41]) {
        post(x,z,1.65,4.21,.13,.23,iron);
        face([x-s*.075,2.09,z],[0,0,s],[0,1,0],[-s,0,0],.15,1.04,glass,true);
        beam([x,3.32,z],[23,4.16,z],.15,.24,plaster);
      }
    }
    beam([23,4.13,28],[23,4.13,42],.27,.19,iron);
  }
  return quads;
}
