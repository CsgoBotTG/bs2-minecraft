import {workshop,sample} from '../../workshop.mjs';

// Map 394: a crossed chair sprite one step from the camera completely
// conceals e2. Turn it along the east edge of the same blocked tile,
// retaining the original two-sided artwork and its full height.
function turnChair(quads,prepare) {
  const art=quads.filter(q=>!q.solid && q.both && q.atlas===0 &&
    q.c[0]===21 && q.c[1]===1 && q.c[2]===23);
  const side=art.find(q=>q.n[0]===1), front=art.find(q=>q.n[2]===1);
  if (art.length!==2 || !side || !front ||
      !side.uv.every(([u,v],i)=>u===front.uv[i][0] && v===front.uv[i][1])) return quads;
  const p=side.p.map(([,y,z])=>[21.82+.14*(z-23),y,z]);
  return quads.filter(q=>q!==front).map(q=>q===side ?
    prepare({...q,p,n:[1,0,-.14],detail:true,decal:true}) : q);
}

// The panelled side walls are twelve blocks tall, but the two shoulders
// around the north opening stop at six. Continue their panelling over the
// door, narrowing the bays with the room. On 367 the shoulders disappear.
export function finale(mapId, grid, quads, picture, prepare) {
  if (memories.has(mapId)) {
    if (mapId===394 && grid.w===20 && grid.h===23 && grid.map.tileset_id===22 &&
        grid.tile(10,11,2)===685) quads=turnChair(quads,prepare);
    memory(mapId,grid,workshop(quads,picture,prepare));
    return quads;
  }
  if (mapId===371 && grid.w===80 && grid.h===65 && grid.map.tileset_id===3 && grid.tile(6,6,0)===1603)
    quads=cellFittings(grid,quads,picture,prepare);
  const shop = workshop(quads,picture,prepare);
  if (mapId===372 || mapId===373) {
    library(mapId,grid,shop);
    return quads;
  }
  if (mapId===374) {
    theatre(grid,shop,quads);
    return quads;
  }
  if (mapId>=369 && mapId<=371 && grid.map.tileset_id===3) {
    stonePassages(mapId,grid,shop);
    return quads;
  }
  if (mapId<363 || mapId>368 || grid.w!==20 || grid.h!==21 || grid.map.tileset_id!==3)
    return quads;
  if (grid.tile(9,14,0)===1589 && grid.tile(9,20,0)===1589)
    landing(shop,mapId);
  if (mapId>366)
    return quads;
  const west = 5 + (mapId-363), east = 18-west;
  if (grid.tile(9,5,0)!==4096 || grid.tile(west-1,6,0)!==7333 ||
      grid.tile(east+1,6,0)!==7333 || !grid.anyPassable(9,5)) return quads;
  const {paint,face,beam,post} = shop;
  const panel = paint(17,3,12);
  if (!panel || !paint(21,3,12)) return quads;
  const wood = paint(17,3,12,6,4,26,28);
  const rim = paint(17,3,12,0,1,32,4);
  const left = 2*west, right = 2*(east+1);
  for (let x=left+1; x<right; x+=2) {
    face([x,12,12],[1,0,0],[0,0,-1],[0,1,0],2,.1,rim);
    if (x===19) face([x,6,11.9],[1,0,0],[0,0,1],[0,-1,0],2,.1,rim);
    for (let h=6; h<12; h+=2) {
      face([x,h,12],[1,0,0],[0,1,0],[0,0,1],2,2,panel);
      face([x,h,11.9],[-1,0,0],[0,1,0],[0,0,-1],2,2,panel);
    }
  }
  // Recessed ceiling above the ties. The coffers narrow from nine bays
  // to three, but the centre line always falls on the white plinth.
  for (let x=left+1; x<right; x+=2)
    for (let z=12; z<28; z+=2)
      face([x,8.1,z],[1,0,0],[0,0,1],[0,-1,0],2,2,panel);
  for (let x=left+.2; x<right; x+=4) {
    beam([x,8,12],[x,8,28],.28,.35,wood);
    beam([x,7.79,12],[x,7.79,28],.33,.09,rim);
  }
  // Oak ties and short braces break up the long vertical panels. The
  // narrowest opening stays two blocks wide all the way up to the lintel.
  for (const z of [12.24,20,27.72]) {
    for (const x of [left+.18,right-.18])
      post(x,z,6.19,8.12,.33,.43,wood);
    beam([left,5.9,z],[right,5.9,z],.42,.5,wood);
    beam([left,6.16,z],[right,6.16,z],.12,.56,rim);
    for (const side of [1,-1]) {
      const x = side===1 ? left : right;
      post(x+side*.12,z,3.8,6,.24,.48,wood);
      beam([x+side*.16,4.25,z],[x+side*1.65,5.85,z],.24,.36,wood);
      post(x+side*.15,z,3.72,3.94,.3,.56,rim);
    }
  }
  return quads;
}

// Reuse the same south portal for all six substitutions, including the
// last room where the way back has closed. Keep the blood sprite exposed.
function landing({paint,post,beam,face},id) {
  const wood = paint(17,1,36), stone = paint(17,2,37), floor = paint(19,0,29);
  if (!wood || !stone || !floor) return;
  for (const x of [17.63,20.37]) {
    post(x,35.92,1.98,4.5,.46,.48,wood);
    post(x,35.92,2,2.28,.69,.7,stone);
    post(x,35.92,4.18,4.52,.69,.7,stone);
  }
  beam([17.25,4.64,35.92],[20.75,4.64,35.92],.33,.62,wood);
  for (let z=36; z<42; z+=2)
    face([19,4.86,z],[1,0,0],[0,0,1],[0,-1,0],2,2,wood);
  if (id===368) {
    // Only the sealed version has no rooms beyond the low south returns.
    // Complete both shoulder walls without covering the opening at x=19.
    for (const x of [15,17,21,23]) {
      for (const h of [2,4]) face([x,h,36],[-1,0,0],[0,1,0],[0,0,-1],2,2,wood);
      beam([x-1,4.67,35.89],[x+1,4.67,35.89],.24,.24,stone);
    }
    face([19,4.79,36],[-1,0,0],[0,1,0],[0,0,-1],2,1.21,wood);
    for (const x of [15,17,19,21,23]) for (const z of [28,30,32,34])
      face([x,5.97,z],[1,0,0],[0,0,1],[0,-1,0],2,2,wood);
  }
  if (id!==367) return;
  for (let z=12; z<28; z+=2) {
    face([19,5.25,z],[1,0,0],[0,0,1],[0,-1,0],2,2,wood);
    if (z%4===0) beam([18,5,z+.22],[20,5,z+.22],.43,.42,stone);
  }
}

// Line the underside of a vault along its broken slope. A longitudinal
// run is split into short panels so each face stays near its owning block.
function vault(face,profile,start,end,material,turn=false) {
  for (let i=1; i<profile.length; i++) {
    const [u,y]=profile[i-1], [v,h]=profile[i];
    const length=Math.hypot(v-u,h-y), c=(v-u)/length, s=(h-y)/length;
    for (let a=start; a<end; a+=4) {
      const span=Math.min(4,end-a);
      if (turn)
        face([a+span/2,y,u],[1,0,0],[0,s,c],[0,-c,s],span,length,material);
      else
        face([(u+v)/2,(y+h)/2,a],[c,s,0],[0,0,1],[s,-c,0],length,span,material);
    }
  }
}

// A rib springs from the wall caps, above every reachable head position.
// Rotating the same profile through the bend keeps the tunnel continuous.
function rib({beam,post},x,z,r,y,rise,stone,key,turn=false) {
  const at = (u,h)=>turn ? [x,h,z+u] : [x+u,h,z];
  for (const sign of [-1,1]) {
    const a = at(sign*r,y), b = at(sign*r*.67,y+rise*.72);
    beam(a,b,.32,.32,stone);
    beam(b,at(0,y+rise),.32,.32,stone);
    post(a[0],a[2],y-.26,y+.2,.55,.56,key);
  }
  post(x,z,y+rise-.28,y+rise+.2,.48,.5,key);
}

// The cell bars have a single upright on the left and a two-tile panel on
// the right. The latter turns about the middle of the pair, not each bar.
// Only replace complete matching views, before adding the masonry frame.
function cellFittings(grid,quads,picture,prepare) {
  const views=new Map(), remove=new Set(), added=[];
  const {turned,post,face}=workshop(added,picture,prepare);
  for (const q of quads) {
    if (q.solid || q.detail || q.atlas!==0 || !q.both || !(q.n[0]===1 || q.n[2]===1)) continue;
    const key=[q.n[0],...q.c].join();
    views.set(key,views.has(key) ? null : q);
  }
  function pair(x,h,z,offset=0) {
    const a=views.get([0,x,h,z].join()), b=views.get([1,x+offset,h,z+offset].join());
    if (a && b && a.uv.every(([u,v],i)=>u===b.uv[i][0] && v===b.uv[i][1])) return [a,b];
  }
  for (const y of [13,25,37]) for (let x=10; x<=48; x++) {
    if (!grid.anyPassable(x+1,y) || ![255,0,253,254].every((tile,i)=>
        grid.tile(x+i,y,2)===tile && grid.tile(x+i,y-1,2)===(tile ? tile-8 : 0))) continue;
    const a=2*x, z=2*y+1;
    const panels=[2,4].flatMap(h=>[pair(a+1,h,z),pair(a+5,h,z,1),pair(a+7,h,z,-1)]);
    if (!panels.every(Boolean)) continue;
    for (const [front,side] of panels) {
      remove.add(side);
      remove.add(front);
      // Fit both courses between the stone sill and the existing lintel.
      const p=front.p.map(([u,h,v])=>[u,1+(h-1)*.7,v]);
      added.push(prepare({...front,p,detail:true,decal:true,standee:false}));
    }
    post(a+6,z,1,3.8,.14,.23,sample(panels[0][0],5,28,26,31));
    for (const dx of [0,3]) {
      const col=x+dx,row=y-5;
      // The pillow is already painted on the walkable floor. Keep the
      // quilt and its low timber frame entirely on the blocked foot tile.
      if (grid.tile(col,row,2)===83 && grid.tile(col,row+1,2)===91 &&
          grid.anyPassable(col,row) && !grid.anyPassable(col,row+1)) {
        const u=2*col+1,v=2*row+3, foot=pair(u,1,v);
        if (!foot) continue;
        for (const q of foot) remove.add(q);
        post(u,v,0,.32,1.88,1.9,sample(foot[0],5,23,27,26));
        face([u,.33,v+.96],[1,0,0],[0,0,-1],[0,1,0],1.9,1.92,sample(foot[0],0,0,32,16));
        const hem=sample(foot[0],1,16,31,23);
        for (const sign of [-1,1]) {
          face([u,.12,v+sign*.96],[sign,0,0],[0,1,0],[0,0,sign],1.9,.21,hem);
          face([u+sign*.95,.12,v],[0,0,-sign],[0,1,0],[sign,0,0],1.92,.21,hem);
        }
        continue;
      }
      if (grid.tile(col,row,2)!==216 || grid.anyPassable(col,row)) continue;
      const bucket=pair(2*col+1,1,2*row+1);
      if (!bucket) continue;
      for (const q of bucket) remove.add(q);
      const wood=sample(bucket[0],8,19,23,27), rim=sample(bucket[0],11,17,21,19);
      const water=sample(bucket[0],10,12,21,15);
      turned(2*col+1,2*row+1,0,.49,[[.85,.68,wood],[.96,.69,rim],[1,.57,rim]],water);
    }
  }
  return remove.size ? quads.filter(q=>!remove.has(q)).concat(added) : quads;
}

function stonePassages(id,grid,shop) {
  const {paint,post,beam,face} = shop;
  if (id===369 && grid.w===23 && grid.h===25 && grid.tile(6,1,0)===1607) {
    const stone=paint(12,1,3), cap=paint(11,4,1), trim=paint(12,3,1);
    if (!stone || !cap || !trim) return;
    for (let z=1; z<31; z+=4) rib(shop,13,z,1.1,4,1.25,stone,cap);
    for (const x of [11.88,14.12])
      beam([x,4.04,0],[x,4.04,30],.34,.24,trim);
    for (let x=15; x<46; x+=4) rib(shop,x,31,1.1,4,1.25,stone,cap,true);
    for (const z of [29.88,32.12])
      beam([14,4.04,z],[46,4.04,z],.24,.34,trim);
    // The high point on the elbow is visible both from the stairs and
    // from 370. The monster, its return transfer and the flames stay clear.
    rib(shop,13,31,1.12,4,2.25,stone,cap);
    rib(shop,13,31,1.12,4,2.25,stone,cap,true);
    post(13,31,4.62,6.2,.1,.1,trim);
    shop.lamp(13,3.78,31,stone,cap);
  }
  if (id===370 && grid.w===20 && grid.h===20 && grid.tile(11,10,0)===1536) {
    const stone=paint(3,1,28), cap=paint(3,4,31), trim=paint(3,3,28);
    if (!stone || !cap || !trim) return;
    for (const x of [2,6,10,14,17.6]) rib(shop,x,29,1.1,4,1.25,stone,cap,true);
    for (const z of [27.88,30.12]) beam([0,4.04,z],[18,4.04,z],.24,.34,trim);
    // Frame the three black transfer cells beyond the bonfire as one opening.
    for (const x of [19.64,26.36]) {
      post(x,22.14,0,5.2,.57,.56,stone);
      for (const h of [0,.38,4.75]) post(x,22.14,h,h+.28,.72,.72,cap);
      shop.lamp(x,3.25,22.63,stone,cap);
    }
    rib(shop,23,22.14,3.36,5,2.85,stone,cap);
    rib(shop,23,21.65,3.36,5,2.85,trim,cap);
    for (const x of [19.64,26.36])
      beam([x,5,21.4],[x,5,22.65],.74,.34,cap);
  }
  if (id!==371 || grid.w!==80 || grid.h!==65 || grid.tile(6,6,0)!==1603) return;
  const stone=paint(60,1,65), rim=paint(59,4,63), dark=paint(12,3,23);
  if (!stone || !rim || !dark) return;
  // The rows of cells have three barred tiles and one open tile each.
  // Set the uprights into the closed tiles, leaving the gap on the left.
  for (const y of [13,25,37]) for (let x=10; x<=48; x++) {
    if (grid.tile(x,y,2)!==255 || grid.tile(x+2,y,2)!==253 ||
        grid.tile(x+3,y,2)!==254 || !grid.anyPassable(x+1,y)) continue;
    const a=2*x, z=2*y+1;
    // Flat ceiling in each locked bay, below the taller common gallery.
    for (let k=0; k<8; k+=4) {
      for (const dz of [-11,-7,-3])
        face([a+k+2,4,z+dz],[1,0,0],[0,0,1],[0,-1,0],4,4,dark);
      beam([a+k,3.88,z-5],[a+k+4,3.88,z-5],.22,.3,rim);
    }
    for (const dx of [.28,1.82,4.18,7.72]) post(a+dx,z,1,4,.24,.34,dark);
    beam([a,3.9,z],[a+8,3.9,z],.4,.5,stone);
    beam([a,4.18,z],[a+8,4.18,z],.19,.62,rim);
    for (const dx of [2.25,3.75])
      beam([a+dx,3.58,z],[a+3,3.87,z],.19,.32,rim);
  }
  // A high transverse arcade ties the rows together. Light only the
  // intersections, so the exit stair remains distinct from the side cells.
  for (const [y,bays] of [[15,[11,17,23,29,35,41,47,53]],[27,[11,17,23,29,35,41,47,53]],
    [39,[16,22,28,34,40,46]]]) {
    const row=2*y+1;
    // Spring from the four-block masonry and follow the existing ribs.
    vault(face,[[row-3.4,4],[row-2.36,6.01],[row,6.79],
      [row+2.36,6.01],[row+3.4,4]],y===39 ? 22 : 14,y===39 ? 104 : 114,stone,true);
    // The last gallery ends at masonry on both sides, unlike the two
    // through passages. Close the sky above the four-block end walls.
    if (y===39) for (const [x,sign] of [[22,1],[104,-1]])
      for (const dz of [-1.7,1.7])
        face([x,4,row+dz],[0,0,-sign],[0,1,0],[sign,0,0],3.4,2.79,stone);
    for (let i=1; i<bays.length; i++)
      beam([2*bays[i-1]+1,6.56,row],[2*bays[i]+1,6.56,row],.24,.35,dark);
    for (const x of bays) {
      const z=row;
      if (grid.anyPassable(x,y-2) || grid.anyPassable(x,y+2)) continue;
      rib(shop,2*x+1,z,3.3,4,2.5,stone,rim,true);
    }
  }
  for (const [x,z] of [[35,79],[89,79],[35,55],[89,55],[63,55],[63,31]]) {
    post(x,z,5.1,6.56,.08,.08,dark);
    shop.lamp(x,4.2,z,dark,rim);
  }
  for (const z of [13,17,21,25,27.7]) rib(shop,13,z,1.15,4,1.4,dark,rim);
  for (const x of [11.7,14.3]) {
    post(x,27.94,0,4.15,.46,.5,stone);
    for (const h of [.16,3.75]) post(x,27.94,h,h+.33,.56,.72,rim);
    shop.lamp(x,2.55,28.44,dark,rim);
  }
  vault(face,[[11.75,4],[12.12,5.24],[13,5.67],[13.88,5.24],[14.25,4]],
    12,28,stone);
  face([13,4,12],[1,0,0],[0,1,0],[0,0,1],2.5,1.7,dark);
}

// The books and the nightmare occupy matching bays. Follow the exact same
// aisle in each version, but let the dark ribs break apart over the player.
// The two stairways and the flashing close-ups at (21,13) stay unobstructed.
function library(id,grid,shop) {
  const dream=id===372;
  if (grid.w!==44 || grid.h!==50 || grid.map.tileset_id!==(dream ? 19 : 100) ||
      grid.tile(21,12,0)!==(dream ? 3748 : 1585)) return;
  const {paint,beam,post,lamp}=shop;
  const wood=dream ? paint(30,1,79,2,21,29,29) : paint(34,3,69);
  const edge=dream ? paint(30,3,77) : paint(34,7,69);
  const glow=dream ? paint(30,3,79,1,10,30,15) : paint(43,0,69);
  if (!wood || !edge || !glow) return;
  if (dream) {
    // The transfer at (15,40) faces the low end of a bookcase. Carry the
    // cornice into the taller room, leaving both routes around the shelves.
    const boards=paint(30,1,77,2,20,30,30) || wood;
    for (let z=76; z<84; z+=2)
      shop.face([31,4,z],[1,0,0],[0,0,1],[0,-1,0],2,2,boards);
    for (const z of [76.3,79.9,83.7])
      beam([30,3.85,z],[32,3.85,z],.27,.34,edge);
    for (const z of [41,53,65]) for (const start of [22,54]) {
      for (let x=start; x<start+12; x+=4) {
        shop.face([x+2,4,z+4.99],[1,0,0],[0,1,0],[0,0,1],4,2,edge);
        beam([x,6.04,z+5],[x+4,6.04,z+5],.26,.56,wood);
      }
      for (const dx of [.24,4,8,11.76])
        post(start+dx,z+5.03,3.95,6.18,.25,.34,wood);
    }
    vault(shop.face,[[22,6],[26,6.41],[30,6.83],[33.43,7.31],[36.92,10.68],
      [40.5,11.38],[44,12.08],[47.5,11.38],[51.08,10.68],[54.57,7.31],
      [58,6.83],[62,6.41],[66,6]],30,76,boards);
    for (const x of [33.43,44,54.57]) for (let z=30; z<76; z+=6) {
      const h=x===44 ? 11.88 : 7.11;
      beam([x,h,z],[x,h,Math.min(z+6,76)],.39,.43,wood);
    }
  } else {
    // A ridged membrane replaces the timber vault. The centre droops over
    // the fractured bones; the outer edges disappear into the tall walls.
    const tissue=paint(45,0,65) || glow;
    vault(shop.face,[[19,9],[23,10.4],[27,9.9],[31,10.8],[35,11.25],[38,12.4],
      [41,11.1],[44,11.84],[47,11.1],[50,12.4],[53,11.25],[57,10.8],
      [61,9.9],[65,10.4],[69,9]],32,76,tissue);
  }
  for (const z of [41,53,65]) {
    if (dream) {
      for (const x of [33.43,54.57]) {
        post(x,z,3.95,7.1,.83,.9,wood);
        for (const h of [4,6.55,7]) post(x,z,h,h+.24,1.09,1.14,edge);
        beam([x,4.21,z],[x,4.21,z+4.72],.47,.42,wood);
        post(x,z+4.45,4.37,4.88,.63,.64,edge);
      }
      rib(shop,44,z,10.57,7,4.7,wood,edge);
      for (const side of [-1,1]) {
        const x=44+10.57*side;
        beam([x,5.8,z],[44+6.7*side,9.6,z],.4,.64,wood);
        beam([x,7.1,z],[44+6.7*side,7.1,z],.46,.64,edge);
        post(44+6.7*side,z,6.07,10.37,.18,.18,wood);
        lamp(44+6.7*side,5.21,z,wood,glow);
      }
    } else {
      for (const side of [-1,1]) {
        const skew=(z===53 ? -1 : 1)*side;
        const start=44+side*10.65, tip=44+side*(2.9+skew);
        for (let j=0; j<3; j++) {
          const dz=z+1.56*j;
          const high=10.25+.64*skew-.48*j;
          const bend=start-3.15*side;
          beam([start,7.75,dz],[bend,high,dz],1.02,.86,edge);
          beam([bend,high,dz],[tip,high-1,dz],.66,.67,wood);
          beam([tip,high-1,dz],[tip-side*.64,high-2.7-.45*j,dz],.34,.4,edge);
        }
      }
    }
  }
  for (const side of [-1,1]) {
    const x=44+side*10.8;
    beam([x,4.18,30.36],[x,4.18,34],.76,.34,wood);
    post(x,30.85,4,6.4,.69,.69,wood);
    post(x,30.85,6.16,6.46,.86,.86,edge);
    if (dream) lamp(x,6.46,30.85,wood,glow);
    else {
      beam([x,6.26,30.85],[x+side,8.13,30.85],.52,.6,edge);
      beam([x+side,8.13,30.85],[x+side*.52,9.63,30.85],.28,.41,wood);
    }
  }
}

// The black-and-red proscenium uses the existing drapes and gilding.
// All structure is outside the five forced steps and the actors at centre.
function theatre(grid,{paint,post,beam,face},quads) {
  if (grid.w!==35 || grid.h!==22 || grid.map.tileset_id!==96 ||
      grid.tile(17,11,2)!==767) return;
  // The platform is raised by 1.2 blocks, stored as float32 in the mesh.
  const cloth=(height,...crop)=>{
    const q=quads.find(q=>q.solid && !q.atlas && q.c[0]===35 &&
      q.c[2]===12 && Math.abs(q.c[1]-height)<.01);
    return q && sample(q,...crop);
  };
  const curtain=cloth(4.2);
  const trim=cloth(2.2,2,4,30,8);
  const gilt=cloth(12.2,4,1,28,4);
  const light=paint(35,0,25,16,1,31,15);
  if (!curtain || !trim || !gilt || !light) return;
  for (const side of [-1,1]) {
    // Deep folds and twin pilasters on the wings. Leave the wall lettering
    // and every moving doll visible through the central opening.
    for (const u of [13.6,22.8,27.7]) {
      const x=35+side*u;
      post(x,12.25,1.2,12.24,1.28,.5,trim);
      for (const h of [1.2,1.85,10.9,11.56]) post(x,12.29,h,h+.39,1.7,.58,gilt);
      for (const dx of [-.42,.42]) post(x+dx,12.53,2.2,11,.1,.12,gilt);
    }
    for (let i=0; i<9; i++) {
      const x=35+side*(14.72+.88*i);
      post(x,12.19+(i%2)*.17,1.21,11.23,.91,.31,curtain);
      post(x,12.37+(i%2)*.17,5.1,5.4,.93,.1,gilt);
    }
    for (const u of [7,10,13,16,19,22,25,28]) {
      const x=35+side*u;
      post(x,23.74,1.2,1.42,.72,.52,trim);
      face([x,1.42,23.92],[1,0,0],[0,.8,-.6],[0,.6,.8],.56,.38,light,true);
    }
    for (let j=0; j<3; j++) {
      const x=35+side*(27-9*j);
      beam([x,12.54,12.74],[x-side*9,12.54,12.74],1.04,1.5,trim);
      beam([x,11.95,12.74],[x-side*9,11.95,12.74],.18,1.68,gilt);
    }
    for (let j=0; j<6; j++) {
      const point=t=>[35+side*t*2.24,11.95-2.06*Math.sin(t*Math.PI/6),13.25];
      beam(point(j),point(j+1),.31,.32,gilt);
    }
  }
}

// The victory montage cuts to a different room every few frames. Each shot
// has the doll two tiles north of the transfer. Work in the wings and behind
// it, with big silhouettes that read in the short time available.
// [width,height,tileset,doll x,doll row,ground tile]
const memories = new Map([
  [392,[30,25,85,15,16,3248]], [393,[30,31,38,17,13,3200]],
  [394,[20,23,22,10,10,4112]], [395,[30,25,66,14,11,3248]],
  [396,[40,34,51,29,16,1547]], [398,[21,25,73,10,12,2940]],
  [399,[25,30,43,12,15,2460]], [400,[30,30,18,15,13,3588]],
  [401,[44,25,87,21,12,3748]], [402,[22,22,34,9,6,5903]],
]);

function memory(id,grid,shop) {
  const [w,h,set,x,y,tile]=memories.get(id);
  if (grid.w!==w || grid.h!==h || grid.map.tileset_id!==set || grid.tile(x,y,0)!==tile)
    return;
  const {paint,beam,post,turned,face,lamp} = shop;
  if (id===392) {
    // Clock tower. Bring the gearing forward of the open stone balustrade.
    const iron=paint(31,1,30,4,11,29,20), brass=paint(29,0,33,3,8,24,25);
    if (!iron || !brass) return;
    for (const [cx,r,phase] of [[26.7,2.2,.2],[35.1,1.83,0]]) {
      const point=(i,radius)=>[cx+radius*Math.cos(i*Math.PI/6+phase),
        2.89+radius*Math.sin(i*Math.PI/6+phase),30.29];
      for (let i=0; i<12; i++) {
        beam(point(i,r),point(i+1,r),.26,.44,brass);
        beam(point(i,r-.09),point(i,r+.37),.38,.44,iron);
        if (!(i%3)) beam(point(i,0),point(i,r),.22,.31,iron);
      }
      beam([cx,2.89,30],[cx,2.89,30.59],.62,.62,brass);
    }
  }
  if (id===393) {
    // Violet spore beds, with the high caps on the far bank.
    const stalk=paint(39,1,24,4,10,29,27), cap=paint(35,0,29);
    const gills=paint(37,0,25,8,7,22,21);
    if (!stalk || !cap || !gills) return;
    for (const [x,z,h] of [[30,22,4.6],[32.7,24,2.5],[31.1,25.7,1.4],
      [38.3,25.7,2.7],[40.6,27,1.2],[26,24,2.2]]) {
      const r=h*.42;
      turned(x,z,0,r*.42,[[h*.39,r*.21,stalk],[h*.86,r*.16,stalk],
        [h*.78,r,gills],[h*.94,r*.85,cap],[h*1.12,r*.28,cap]],cap);
    }
  }
  if (id===394) {
    // Return the rabbit hall's patterned wall around its upholstered panels.
    const paper=paint(21,3,14), trim=paint(19,1,14,2,26,29,31);
    const velvet=paint(19,0,35,6,3,27,28);
    if (!paper || !trim || !velvet) return;
    for (const x of [13,17,25,29]) {
      post(x,14.29,0,6,.62,.55,paper);
      for (const h of [.05,.42,5.44]) post(x,14.37,h,h+.31,.94,.74,trim);
      post(x,14.6,.7,5.43,.27,.1,velvet);
    }
    for (const x of [15,27]) {
      for (let j=-1; j<=1; j++) post(x+j,14.15,0,1.65,.96,.36,velvet);
      beam([x-1.63,1.74,14.32],[x+1.63,1.74,14.32],.25,.5,trim);
    }
  }
  if (id===395) {
    // The burning forest's tiled trunks continue into splayed roots.
    const bark=paint(29,1,20), ash=paint(29,3,20), leaf=paint(29,0,25);
    if (!bark || !ash || !leaf) return;
    for (const side of [-1,1]) {
      const x=29+side*4.23;
      turned(x,19.73,0,1.31,[[1.04,.82,bark],[4.1,.63,bark],[6,.93,ash]],ash);
      for (const sign of [-1,1]) {
        beam([x,1.15,20.29],[x+sign*1.92,.13,20.29],.57,.64,bark);
        beam([x+sign*.52,.61,20.5],[x+sign*.52,.08,23.6],.43,.42,bark);
        beam([x,3.58,20.54],[x+sign*2.05,5.2,20.54],.44,.56,ash);
        turned(x+sign*1.92,20.6,4.99,.34,[[5.46,1.45,leaf],[6.34,.74,leaf]],leaf);
      }
    }
  }
  if (id===396) {
    // Boiler pipes and a slotted hot grate above the original furnace.
    const iron=paint(56,1,33,2,2,29,12), soot=paint(56,3,33,2,18,29,24);
    const heat=paint(59,1,32,9,21,24,26);
    if (!iron || !soot || !heat) return;
    for (const x of [56.52,61.48]) {
      post(x,32.29,0,4.56,.52,.5,iron);
      for (const h of [.45,2.16,4.14]) post(x,32.29,h,h+.22,.68,.68,soot);
      beam([x,4.56,32.29],[x,4.56,29.85],.52,.52,iron);
    }
    beam([56.52,4.56,32.29],[61.48,4.56,32.29],.54,.52,iron);
    for (const x of [57.62,60.38]) {
      post(x,32.09,.27,1.78,.8,.22,soot);
      for (let i=0; i<5; i++)
        face([x,.45+i*.25,32.21],[1,0,0],[0,1,0],[0,0,1],.58,.1,heat,true);
    }
  }
  if (id===398) {
    // The doll is a decal on the throne. Keep its face completely clear.
    const stone=paint(18,1,29), gold=paint(19,1,26,25,9,30,20);
    const red=paint(21,3,26,3,6,25,20);
    if (!stone || !gold || !red) return;
    for (const x of [18.56,23.44]) {
      turned(x,26.15,0,.48,[[.37,.48,stone],[.62,.28,gold],
        [4.17,.28,stone],[4.51,.52,gold],[4.76,.52,stone]],gold);
      post(x,26.15,4.76,5.76,.27,.27,gold);
      beam([x,4.72,26.15],[21,6.14,26.15],.32,.43,gold);
      beam([x,4.36,26.15],[21,5.78,26.15],.39,.38,red);
    }
  }
  if (id===399) {
    // Isolation ward. The floor changes from brown tiles to black grating.
    // Carry that metal finish around the back of the padded wing.
    const mesh=paint(38,1,37), light=paint(24,1,55,2,5,14,10);
    const rail=paint(39,4,37,2,2,30,6);
    if (!mesh || !light || !rail) return;
    for (const side of [-1,1]) {
      const x=25+side*4.5;
      for (const z of [26,29,32]) {
        post(x,z,0,5.1,.25,.25,rail);
        face([x,3.58,z+.15],[1,0,0],[0,1,0],[0,0,1],.22,.72,light,true);
      }
      for (const h of [.5,2.86,4.98])
        beam([x,h,26],[x,h,32],.25,.22,mesh);
      for (let i=1; i<=4; i++)
        post(25+side*(1.6+i*.6),26,.08,5,.13,.14,mesh);
    }
    beam([20.5,5,26],[29.5,5,26],.33,.42,rail);
    beam([20.5,.16,26],[29.5,.16,26],.26,.38,rail);
  }
  if (id===400) {
    // Raise the two banks of blue flowers above the grassy clearing.
    const grass=paint(31,0,29), bloom=paint(31,0,27);
    if (!grass || !bloom) return;
    for (const side of [-1,1]) for (let i=0; i<6; i++) {
      const x=31+side*(2.74+i*.81), z=22+i*.86;
      const h=.51+.32*Math.cos(i*2.3+side);
      turned(x,z,-.03,.87,[[h,.62,grass],[h+.21,.37,bloom]],bloom);
      for (const dx of [-.23,.29]) {
        const y=h+.34+(i%3)*.12;
        post(x+dx,z,h,y,.047,.047,grass);
        turned(x+dx,z,y,.08,[[y+.13,.185,bloom]],bloom);
      }
    }
  }
  if (id===401) {
    const wood=paint(43,1,30), books=paint(43,3,30);
    const blue=paint(41,3,24,9,4,23,21);
    if (!wood || !books || !blue) return;
    for (const x of [38.35,47.65]) {
      post(x,24.21,0,6.14,1.84,.47,wood);
      for (let j=0; j<3; j++) {
        face([x,.07+j*2,24.46],[1,0,0],[0,1,0],[0,0,1],1.75,1.86,books);
        post(x,24.29,1.9+2*j,2.06+2*j,2,.58,wood);
      }
      for (const dx of [-.94,.94]) post(x+dx,24.5,0,6.27,.16,.18,wood);
    }
    beam([37.3,6.34,24.49],[48.7,6.34,24.49],.43,1.32,wood);
    for (const side of [-1,1])
      beam([43+side*3.56,5.41,24.79],[43,6.22,24.79],.51,.36,blue);
  }
  if (id===402) {
    const rock=paint(19,1,14), moss=paint(17,4,13,7,9,27,28);
    if (!rock || !moss) return;
    for (const side of [-1,1]) {
      for (const [u,z,r,h] of [[2.82,13,.94,2.45],[4.44,13.91,.84,1.18],
        [2.69,14.59,.79,.91],[5.95,12.23,.72,1.64]]) {
        turned(19+u*side,z,-.1,r,[[h*.66,r*.88,rock],[h,r*.52,rock]],moss);
      }
    }
  }
}
