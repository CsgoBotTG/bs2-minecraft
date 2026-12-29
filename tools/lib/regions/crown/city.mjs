import { workshop, sample } from '../../workshop.mjs';

export function city(id, grid, quads, picture, prepare) {
  if ([345,346,350,359].includes(id)) return backstreets(id,grid,quads,workshop(quads,picture,prepare),prepare);
  if ([347,349,409,410].includes(id)) return streets(id,grid,quads,workshop(quads,picture,prepare),prepare);
  if (id===357) return chapel(grid,quads,workshop(quads,picture,prepare),prepare);
  if (id !== 351 && id !== 352) return quads;
  if (grid.map.tileset_id !== 124 || grid.w !== 25) return quads;
  const shop = workshop(quads,picture,prepare);
  return id === 351 ? duel(grid,quads,shop) : avenue(grid,quads,shop);
}

// The centre of the snow arch was standing on the duel trigger two rows
// in front of its feet. Reassemble the seven tiles on both sides of e13.
function duel(grid,quads,{paint,cutout,beam,post,lamp}) {
  if (grid.h !== 25 || grid.tile(12,1,2) !== 74 || !grid.anyPassable(12,20) ||
      !grid.anyPassable(12,19) || !grid.anyPassable(12,1)) return quads;
  const stone=paint(25,3,2), iron=paint(25,1,2), ice=paint(19,7,8,10,7,22,25);
  if (!stone || !iron || !ice) return quads;
  const remove = new Set(), arch=[];
  for (const dx of [-1,0,1]) for (let r=dx===0 ? 2 : 0;r<3;r++) {
    if (grid.tile(12+dx,20-r,2)!==148+dx-8*r) return quads;
    const x=25+2*dx, z=dx===0 ? 37 : 41, y=dx===0 ? 1 : 2*r+1;
    const pair=quads.filter(q=>!q.solid && !q.detail && q.atlas===0 &&
      q.c[0]===x && q.c[1]===y && q.c[2]===z);
    const front=pair.find(q=>q.n[2]===1);
    if (pair.length!==2 || !front || !pair.some(q=>q.n[0]===1)) return quads;
    pair.forEach(q=>remove.add(q));
    arch.push([dx,r,sample(front)]);
  }
  for (const s of [-1,1]) {
    for (const [dx,r,mat] of arch)
      cutout([25+2*s*dx,2*r,41+s*.54],[s,0,0],[0,1,0],[0,0,s],2,2,mat);
    post(25+s*2.35,41,0,3.87,.95,1,stone);
    beam([25+s*2.35,3.78,41],[25+s*.95,5.18,41],.48,.99,iron);
    // Northern transfer covers all three tiles. Frame the recess from
    // the wall side, with the lights above head height outside the aisle.
    const x=25+s*3.43;
    post(x,8.43,2.2,6,.58,.69,stone);
    post(x,8.43,5.72,6.03,.89,.92,iron);
    lamp(x,3.48,8.99,iron,ice);
    beam([x,5.95,8.43],[25+s*2.25,7.12,8.43],.51,.66,stone);
    beam([25+s*2.32,7.08,8.43],[25,7.79,8.43],.48,.66,stone);
  }
  beam([23.98,5.18,41],[26.02,5.18,41],.46,.99,iron);
  return quads.filter(q=>!remove.has(q));
}

// Only the six ice columns beside the walls. The pennants and the
// sleeping companion at (15,28) remain independent.
function avenue(grid,quads,{turned}) {
  if (grid.h!==40 || !grid.anyPassable(12,4) || !grid.anyPassable(15,28)) return quads;
  const remove=new Set();
  for (const x of [8,16]) for (const y of [21,28,35]) {
    if (grid.anyPassable(x,y) || !grid.anyPassable(x===8 ? 9 : 15,y)) continue;
    const parts=[];
    for (let r=0;r<3;r++) {
      if (grid.tile(x,y-r,2)!==919-8*r) break;
      const pair=quads.filter(q=>!q.solid && !q.detail && q.atlas===0 &&
        q.c[0]===2*x+1 && q.c[1]===1+2*r && q.c[2]===2*y+1);
      if (pair.length!==2 || !pair.some(q=>q.n[2]===1) || !pair.some(q=>q.n[0]===1)) break;
      parts.push(...pair);
    }
    if (parts.length!==6) continue;
    const [foot,shaft,cap]=parts.filter(q=>q.n[2]===1).map(q=>sample(q,10,5,22,26));
    turned(2*x+1,2*y+1,0,.88,[[.38,.88,foot],[.66,.61,cap],[4.98,.52,shaft],
      [5.26,.8,cap],[5.83,.82,foot],[6,.92,cap]],cap);
    parts.forEach(q=>remove.add(q));
  }
  return remove.size ? quads.filter(q=>!remove.has(q)) : quads;
}

// Follow the ribs in cross-section, with the lining wound inwards. From
// above the nave or gallery the cutaway still shows the floor and actors.
export function vault(qs,prepare,profile,north,south,base,[l,t,r,b]) {
  function panel(p,n) {
    qs.push(prepare({p,n,uv:[[l,t],[l,b],[r,b],[r,t]],atlas:0,
      solid:false,both:false,detail:true,decal:true,lampGain:1}));
  }
  for (let i=1;i<profile.length;i++) {
    const [x,y,back=base]=profile[i-1], [u,v]=profile[i];
    for (let z=north;z<south;z+=3) {
      const end=Math.min(z+3,south);
      panel([[x,y,end],[x,y,z],[u,v,z],[u,v,end]],[v-y,x-u,0]);
    }
    panel([[x,y,north],[x,back,north],[u,back,north],[u,v,north]],[0,0,1]);
    panel([[u,v,south],[u,base,south],[x,base,south],[x,y,south]],[0,0,-1]);
  }
}

// The temple is sunk four blocks below its perimeter. Run the nave ribs
// from those side walls, leaving the pool, the altar and e17 unobstructed.
function chapel(g,qs,{paint,post,beam,lamp,turned,face},prepare) {
  if (g.w!==21 || g.h!==32 || g.map.tileset_id!==3 ||
      g.tile(10,9,2)!==992 || !g.anyPassable(10,25)) return qs;
  const wood=paint(21,3,4), walnut=paint(18,3,5), gold=paint(11,-4,37,8,8,24,24);
  const glass=paint(17,-4,25), slate=paint(19,12,9);
  if (!wood || !walnut || !gold || !glass || !slate) return qs;
  // The recessed apse projects above the lower wall. Its glass stays
  // in front of the north gable. The narrow southern porch is lower.
  vault(qs,prepare,[[6,3.97,.96],[7,4.53,.96],[11,9.42,.96],[16,11.4,7.98],
    [21,13.38,7.98],[26,11.4,.96],[31,9.42,.96],[35,4.53,.96],[36,3.97]],18.03,54,3.94,wood);
  face([21,3.94,54],[1,0,0],[0,0,1],[0,-1,0],2,10,walnut);
  for (const s of [-1,1]) {
    face([21+s*2,0,54],[-1,0,0],[0,1,0],[0,0,-1],2,3.94,wood);
    const x=21+s*14;
    for (const z of [22,32,42,52]) {
      turned(x,z,-4,.85,[[-3,.85,walnut],[-2.7,.58,gold],[3.3,.57,wood],
        [3.6,.81,gold],[4.2,.82,walnut]],wood);
      beam([x,4,z],[21+s*10,9,z],.58,.76,wood);
      beam([21+s*10.15,8.85,z],[21,13,z],.62,.76,wood);
      beam([x,2.67,z],[x-s*1.39,2.67,z],.19,.22,gold);
      lamp(x-s*1.18,1.69,z,walnut,glass);
    }
    for (const dx of [0,4]) {
      const a=x-s*dx;
      post(a,37,dx ? 8.89 : 4.02,dx ? 9.46 : 4.58,.59,32,walnut);
    }
    // Pointed frame for the high altar, with three receding ribs.
    for (let i=0;i<3;i++) {
      const px=21+s*(5.16-i*.65);
      post(px,19.86,-3.94,4.6,.34,.4,i===1 ? gold : wood);
      beam([px,4.55,19.86],[21,9.35-.71*i,19.86],.35,.4,i===1 ? gold : wood);
    }
    post(21+s*3.9,14,11.85,13.3,.78,1.1,slate);
    turned(21+s*3.9,14,13.3,.91,[[17.1,.08,walnut]],gold);
  }
  post(21,37,12.87,13.45,.79,32,walnut);
  return qs;
}

// Main and western quarters have two versions with different alleyways.
// Keep the same roof pitches and stonework, moving the fronts to the actual
// eaves of each version. All coordinates below are in blocks.
function streets(id,g,qs,shop,prepare) {
  const main=id===347 || id===409, winter=id===347 || id===349;
  if (g.w!==35 || g.h!==(main ? 90 : 110) || g.map.tileset_id!==(winter ? 134 : 132) ||
      g.tile(0,0,0)!==(main ? 1537 : 7090)) return qs;
  const {paint,beam,post,turned,lamp,face}=shop;
  const wall=main ? paint(64,3,29) : winter ? paint(23,1,42) : paint(41,1,32);
  const roof=main ? paint(9,8,3) : winter ? paint(23,6,3) : paint(23,12,3);
  const dark=main ? paint(53,12,113) : paint(7,0,43);
  const snow=main ? (winter ? paint(55,0,69) : paint(43,12,95))
    : (winter ? paint(41,0,45) : paint(27,12,89));
  if (!wall || !roof || !dark || !snow) return qs;

  function house(left,right,z,h,d,rise) {
    // Stay inside each surveyed footprint even where neighbouring
    // buildings share a party wall. The two slopes meet under the ridge.
    const x=(left+right)/2, r=(right-left)/2-.45;
    const run=r+.34, slope=Math.hypot(run,rise), y=h+3;
    const spring=y+rise*.34/run, peak=y+rise-.06*rise/run;
    post(x,z-d/2,h-.12,spring,2*r,d,wall);
    post(x,z-d/2,y-.17,y+.14,2*r+.45,d+.47,dark);
    // A flat masonry gable at each end follows the roof line exactly.
    // Narrow the UVs at the ridge to keep the stone courses horizontal.
    const [l,t,u,b]=wall, mid=(l+u)/2, half=(u-l)*.03/r;
    for (const s of [-1,1]) {
      const end=s>0 ? z : z-d;
      qs.push(prepare({p:[[x-s*.06,peak,end],[x-s*r,spring,end],
        [x+s*r,spring,end],[x+s*.06,peak,end]],n:[0,0,s],
        uv:[[mid-half,t],[l,b],[u,b],[mid+half,t]],atlas:0,
        solid:false,both:false,detail:true,decal:true,lampGain:1}));
      const up=[-s*run/slope,rise/slope,0];
      face([x+s*run,y,z-d/2],[0,0,-s],up,[s*rise/slope,run/slope,0],d+.9,slope,snow);
      face([x+s*run,y-.1,z-d/2],[0,0,s],up,[-s*rise/slope,-run/slope,0],d+.9,slope,dark);
      face([x+s*run,y-.1,z-d/2],[0,0,-s],[0,1,0],[s,0,0],d+.9,.1,dark);
      for (const v of [z+.46,z-d-.46])
        beam([x+s*run,y,v],[x,y+rise,v],.29,.19,dark);
      post(x+s*(r-.23),z+.08,h-.6,y,.44,.4,dark);
      const wx=x+s*r*.48;
      face([wx,h+.51,z+.04],[1,0,0],[0,1,0],[0,0,1],1.29,2.04,dark);
      for (const j of [-1,1]) {
        face([wx+.272*j,h+.75,z+.06],[1,0,0],[0,1,0],[0,0,1],.43,1.52,snow,true);
        post(wx+.57*j,z+.16,h+.52,h+2.54,.14,.34,dark);
      }
      post(wx,z+.16,h+1.55,h+1.68,1.04,.27,dark);
      post(wx,z+.24,h+.48,h+.66,1.5,.51,wall);
    }
    beam([x,y+rise,z+.61],[x,y+rise,z-d-.61],.32,.35,snow);
    post(x,z+.13,y+.53,y+rise*.67,.57,.27,dark);
    const chimney=x+r*.58;
    post(chimney,z-d*.62,y+.4,y+rise+.35,.84,1.1,wall);
    post(chimney,z-d*.62,y+rise+.26,y+rise+.57,1.04,1.31,snow);
  }
  function tower(x,z,h,r,top) {
    turned(x,z,h-.15,r,[[top-1,r,wall],[top-.73,r+.25,dark],[top,r+.28,roof],
      [top+.2,r+.47,snow],[top+r*1.87,.12,roof]],snow);
    post(x,z,top+r*1.87,top+r*1.87+1.2,.13,.13,dark);
    post(x,z+r,h+.7,top-1.81,.75,.18,dark);
    lamp(x,top-2.95,z+r+.31,dark,snow);
  }
  if (id===347) {
    // East and west piers flank the whole three-tile threshold to 351.
    for (const s of [-1,1]) {
      tower(33+s*7,20,10,3.38,17);
      tower(29+s*6,138,8,2.53,13);
      beam([33+s*5,8.6,23.7],[33,12.2,23.7],.65,1.1,wall);
      beam([33+s*5,9.01,24.15],[33,12.61,24.15],.22,.38,snow);
      post(33+s*4.49,24.06,4.07,4.18,.61,.9,dark);
      lamp(33+s*4.49,4.22,24.26,dark,snow);
    }
    for (const x of [6,14,44,52]) house(x,x+7.7,24,10,10,4.2);
    for (const x of [7,16]) house(x,x+8.4,142,8,8,4.9);
    house(38,48,142,10,8,4.9);
    house(48,56,142,8,8,4.9);
    house(21,31,82,8,10,5);
    house(31,42,82,8,10,6);
    house(27,37,114,8,8,4.5);
    house(50,59,118,12,11,6);
  } else if (id===409) {
    tower(27,98,12,3.1,18);
    tower(47,94,12,3.1,17);
    for (const x of [6,15,25]) house(x,x+8,104,12,x===25 ? 11 : 8,4.6);
    house(34,42,104,12,9,6);
    house(40,48,142,10,9,5);
    house(48,58,142,8,6,4);
    tower(52,160,12,2.7,17);
    tower(11,129,10,2.7,17);
  } else if (id===349) {
    for (const x of [39,49,59]) house(x,x+9.7,42,10,9,4.78);
    tower(36,37,6,2.5,14);
    tower(34,81,8,3,13);
    house(14,20,86,10,9,3.8);
    house(36,43,108,10,9,5);
    house(52,60,136,8,9,4);
    house(60,69,136,8,9,5.5);
    tower(37,137,6,2.4,14);
  } else {
    for (const x of [21,33,45,57]) house(x,x+11,26,12,11,6);
    tower(17,34,12,2.4,18);
    tower(38,63,12,2.85,17);
    house(24,31,66,12,8,4.5);
    house(30,39,88,8,8,5);
    house(41,49,156,12,10,4.7);
    house(33,42,188,12,11,6);
    tower(57,185,10,2.3,15.7);
    tower(62,185,12,2.3,17.7);
  }
  return qs;
}

// The lever room, switchback stair and pantry have no exterior skyline.
// Mark the changes of direction with ironwork, not floor objects.
function backstreets(id,g,qs,{paint,post,beam,lamp,turned,face},prepare) {
  const [w,h,set,x,y,tile,body,rim,bulb]={
    345:[21,50,124,6,48,1537,[24,3,19],[23,4,11],[1,0,39]],
    346:[23,50,124,7,48,1651,[8,21,17],[9,24,9],[1,11,45]],
    350:[26,45,127,10,26,1537,[23,1,16],[23,3,16],[1,4,7]],
    359:[25,25,5,11,23,1586,[15,4,9],[13,4,9],[17,0,23]],
  }[id];
  if (g.w!==w || g.h!==h || g.map.tileset_id!==set ||
      g.tile(x,y,0)!==tile || !g.anyPassable(x,y)) return qs;
  const stone=paint(...body), iron=paint(...rim), glass=paint(...bulb);
  if (!stone || !iron || !glass) return qs;
  function brace(cx,z,base,r,lit) {
    for (const s of [-1,1]) {
      const a=cx+s*r;
      post(a,z,base-.15,base+.39,.63,.62,stone);
      beam([a,base+.3,z],[cx,base+1.57,z],.35,.49,iron);
      beam([a,base-.66,z],[a-s*r*.49,base+.92,z],.17,.24,stone);
    }
    if (lit) {
      post(cx,z,base+.76,base+1.58,.11,.11,iron);
      lamp(cx,base-.11,z,iron,glass);
    }
  }
  if (id===345) {
    for (const z of [51,57,63,69,75]) brace(22,z,4,2.45,z%12===3);
    post(22,63,5.55,5.86,.47,24.6,stone);
    for (const z of [23,29,35]) brace(29,z,4,1.46,z!==29);
    // The wall at x=4 is a state-dependent bridge. The truss stays
    // entirely on the north side of the room, away from both tiles.
    for (const cx of [15,22]) {
      post(cx,35.63,3.95,7.66,5.9,1.23,stone);
      for (const s of [-1,1]) {
        post(cx+2.57*s,36.17,2.86,7.8,.52,.66,iron);
        beam([cx+2.93*s,7.62,35.73],[cx,9.91,35.73],.48,1.35,iron);
        beam([cx+1.97*s,4.45,36.33],[cx-1.97*s,7.29,36.33],.22,.15,iron);
      }
      lamp(cx,3.13,36.58,iron,glass);
    }
  } else if (id===346) {
    for (const z of [23,31,39]) brace(10,z,24,2.35,true);
    for (const z of [56,60,63]) brace(38,z,15,2.4,z!==60);
    // The stair rises nine blocks on the west and five on the east.
    // Follow the slope in short runs along the inner face of the wall.
    for (const [cx,path] of [[10,[[21,20],[29,16],[35,15],[43,11]]],
      [38,[[55,11],[65,6]]],[10,[[71,6],[83,0]]]]) {
      for (const s of [-1,1]) {
        const a=cx+s*1.94;
        for (let i=1;i<path.length;i++) {
          const [z0,y0]=path[i-1], [z1,y1]=path[i];
          beam([a,y0+1.6,z0],[a,y1+1.6,z1],.18,.22,iron);
          for (const [z,b] of [path[i-1],[(z0+z1)/2,(y0+y1)/2]])
            post(a,z,b-.3,b+1.65,.13,.16,stone);
        }
        const [z,b]=path.at(-1);
        post(a,z,b-.3,b+1.67,.18,.16,stone);
      }
    }
    for (const a of [16,22]) {
      post(a,14.23,22.39,24.26,.54,.6,iron);
      beam([a,24.08,14.2],[19,26.27,14.2],.37,.52,stone);
      lamp(a,22.78,14.75,iron,glass);
    }
  } else if (id===350) {
    // Frozen ravine. Keep the whole east bank clear along the camera
    // pan at y=31, and leave the retreat and the return door visible.
    for (const [cx,z,r,peak] of [[13,23,.95,9],[15,21,.89,12],[17,19,.93,10],
      [19,17,.97,12],[21,15,.92,9],[17,53,.97,10],[15,53,.96,11],
      [13,55,.93,13],[11,57,.93,9],[7,59,.98,10],[23,53,.98,11],
      [25,55,.99,13],[27,57,.96,10],[29,59,.89,9],[3,69,.96,12]]) {
      turned(cx,z,3.87,r,[[5.6,r*.96,iron],[peak-2,r*.62,stone],
        [peak-1.72,r*.66,glass],[peak,.09,glass]],glass);
    }
  } else {
    // The main room and the narrow passage have separate gables.
    // Leave the high decorated wall visible through the rear opening.
    vault(qs,prepare,[[14,3.98],[17,4.77],[20,5.35],[23,5.89],
      [26,5.35],[29,4.77],[32,3.98]],32,38,3.93,stone);
    vault(qs,prepare,[[22,3.98],[23,5.93],[24,3.98]],38,50,3.9,stone);
    face([23,3.93,28],[1,0,0],[0,0,1],[0,-1,0],2,4,stone);
    // Twin shelving bays on either side of the pantry keeper.
    for (const s of [-1,1]) {
      const a=23+s*5;
      for (const h of [2.63,3.96,5.27])
        post(a,31.73,h,h+.17,6,.92,stone);
      for (const dx of [-2.91,0,2.91])
        post(a+dx,32.01,2.37,5.58,.21,.31,iron);
      for (const dx of [-2.15,-1.14,.78,1.56,2.26]) {
        const b=dx<0 ? 2.8 : 4.13;
        turned(a+dx,31.97,b,.23,[[b+.53,.26,glass],[b+.66,.15,glass],[b+.77,.15,iron]],iron);
      }
    }
    for (const z of [35,39,44]) brace(23,z,4,z===35 ? 9.32 : 1.44,z===39);
  }
  return qs;
}
