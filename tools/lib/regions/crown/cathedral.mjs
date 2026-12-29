import { sample, workshop } from '../../workshop.mjs';
import { pond } from './pond.mjs';

export function cathedral(mapId, grid, quads, picture, prepare) {
  if (mapId === 61 || mapId === 63) quads = stoneCores(mapId,grid,quads,prepare);
  if (mapId === 34 && grid.w === 60 && grid.h === 70 && grid.map.tileset_id === 30)
    quads = parapet(grid,quads,prepare);
  if (mapId === 37 && grid.w === 65 && grid.h === 65 && grid.map.tileset_id === 34)
    quads = dodoDescent(grid,quads,prepare);
  quads = pond(mapId, grid, quads, picture, prepare);
  const shop = workshop(quads, picture, prepare);
  // Only replace upright static pictures. The exporter adds event sprites later.
  const art = quads.filter(q => !q.solid && !q.detail && q.atlas === 0 && q.n[1] === 0);
  const remove = new Set();
  if (mapId === 33 && grid.w === 70 && grid.h === 100 && grid.map.tileset_id === 29)
    cemetery(grid, art, remove, shop);
  if (mapId === 34 && grid.w === 60 && grid.h === 70 && grid.map.tileset_id === 30)
    nave(grid, art, remove, shop);
  if (mapId === 61 && grid.w === 45 && grid.h === 60 && grid.map.tileset_id === 31)
    crypt(grid, art, remove, shop);
  if (mapId === 62 && grid.w === 49 && grid.h === 32 && grid.map.tileset_id === 32)
    altar(grid, art, remove, shop);
  if (mapId === 37 && grid.w === 65 && grid.h === 65 && grid.map.tileset_id === 34) {
    dodo(grid, shop);
    cascadeBanks(grid, art, remove, shop);
  }
  if (mapId === 65 && grid.w === 45 && grid.h === 110 && grid.map.tileset_id === 34) {
    mirrorNiche(grid,art,remove,shop);
    gallery(grid, art, shop);
  }
  return remove.size ? quads.filter(q => !remove.has(q)) : quads;
}

// On the third step of e29 the route snaps the feet to Y4 while the
// player still overlaps the preceding row. At Z71.5 the ramp samples
// 5.505 and rounds to 6, reaching into the player's head. Lower the
// shared seam just enough to round that row to 5. Keep all cell tops.
function dodoDescent(grid,quads,prepare) {
  const e=grid.map.events?.get(29);
  if (e?.x!==46 || e.y!==34 || grid.tile(46,35,0)!==2675 || grid.tile(46,36,0)!==2675) return quads;
  const pair=quads.filter(q=>q.solid && q.ramp && q.c[0]===93 &&
    (q.c[2]===71 || q.c[2]===73) && q.p.every(([x,h,z])=>
      Math.abs(x-93)===1 && Math.abs(z-q.c[2])===1 && Math.abs(h+1.25*(z-72)-4.88)<1e-6));
  if (pair.length!==2 || pair[0].c[2]===pair[1].c[2]) return quads;
  return quads.map(q=>pair.includes(q) ? prepare({...q,
    p:q.p.map(([x,h,z])=>[x,z===72 ? 4.86 : h,z])}) : q);
}

// Two low courses on the west end of the nave wall can be auto-stepped
// from the gallery. The source forbids entering either cap from the north.
// Continue the neighbouring masonry above them, clear of the lower aisle.
function parapet(grid,quads,prepare) {
  if (grid.tile(13,20,0)!==5970 || grid.tile(14,20,0)!==5956 ||
      ![13,14].every(x=>grid.tile(x,19,0)===1605 && !grid.passable(x,20,8))) return quads;
  const at=(x,y,z)=>quads.find(q=>q.solid && q.atlas===0 && !q.detail &&
    q.c[0]===x && q.c[1]===y && q.c[2]===z);
  const front=at(31,21,40), side=at(26,17,41), caps=[at(27,19,41),at(29,19,41)];
  if (front?.n[2]!==-1 || side?.n[0]!==-1 || !caps.every(q=>q?.n[1]===1)) return quads;
  const course=[];
  for (const q of caps) {
    const x=q.c[0];
    course.push(prepare({...q,p:q.p.map(([u,,v])=>[u,21,v])}));
    course.push(prepare({...front,p:front.p.map(([u,h])=>[u-31+x,h-1,40])}));
    course.push(prepare({...front,n:[0,0,1],p:front.p.map(([u,h])=>[31-u+x,h-1,42])}));
  }
  course.push(prepare({...side,p:side.p.map(([u,h,v])=>[u,h+3,v])}));
  return quads.concat(course);
}

// The yuka parallax adds a second floor at zero, even inside masonry.
// Without a middle course the exporter treats a wall four blocks high
// as a bridge with three blocks of headroom under the visible stone.
// Match only the unreachable A4 caps of these two maps. Leave side tiles
// (including 63/e23–24), flat paths, events and galleries alone.
function stoneCores(id,grid,quads,prepare) {
  const crypt=id===61;
  if (crypt ? grid.w!==45 || grid.h!==60 || grid.map.tileset_id!==31 ||
      grid.map.parallax_name!=='yuka232_Sand&Stone' :
      grid.w!==55 || grid.h!==55 || grid.map.tileset_id!==137 ||
      grid.map.parallax_name!=='yuka252_Stone_Road') return quads;
  const events=new Set(Array.from(grid.map.events.values(),e=>e.x+e.y*grid.w));
  const cores=[];
  for (const q of quads) {
    if (!q.solid || q.detail || q.atlas!==0 || q.n[1]!==1) continue;
    const [x,h,z]=q.c;
    if (h!==4 && !(crypt && h===6)) continue;
    const i=(x-1)/2, j=(z-1)/2;
    if (!Number.isInteger(i) || !Number.isInteger(j) || events.has(i+j*grid.w)) continue;
    const family=Math.floor(grid.tile(i,j,0)/48);
    if (crypt ? family!==126 && family!==127 : family!==157) continue;
    if (!grid.anyPassable(i,j) || !q.p.every(([u,y,v])=>y===h && Math.abs(u-x)===1 && Math.abs(v-z)===1)) continue;
    cores.push(prepare({...q,p:q.p.map(([u,,v])=>[u,h/2,v])}));
  }
  return cores.length ? quads.concat(cores) : quads;
}

// VX TileC stones have the same curved top above different inscriptions and
// flowers. VR sometimes put several stones inside one box, with the whole row
// mirrored on the other side. The south face always belongs to the right cell.
function headstones(grid, art, remove, {face, cutout, post}, stone) {
  for (const row of [13,18,23,27]) {
    const z = 2*row+1;
    const strip = art.filter(q => Math.abs(q.c[2]-z) <= 1);
    const replaced = new Set();
    for (const q of strip) {
      if (q.n[2] !== 1 || q.c[1] !== 1) continue;
      const col = Math.floor(q.c[0]/2), id = grid.tile(col,row,2);
      if (grid.anyPassable(col,row)) continue;
      const x = col*2+1;
      const cross = id>=259 && id<=261 || [78,79,267].includes(id);
      const tall = id>=521 && id<=526 || id>=536 && id<=540 || id>=552 && id<=556 ||
        id>=568 && id<=575 || [648,649,696,697].includes(id);
      if (!cross && !tall && ![256,257,258,264,265,266,272,273,274,681].includes(id)) continue;
      const top=tall && strip.find(o=>o.n[2]===1 && o.c[1]===3 && Math.abs(o.c[0]-x)<.1);
      if (tall && (!top || grid.tile(col,row-1,2)!==id-8)) continue;
      replaced.add(col);
      const d = cross ? .12 : tall ? .32 : .21;
      for (const s of [-1,1]) {
        const offset=s<0 && !cross && !tall ? -.125 : 0;
        cutout([x+offset,0,z+s*d],[s,0,0],[0,1,0],[0,0,s],2,2,sample(q));
        if (top) cutout([x,2,z+s*d],[s,0,0],[0,1,0],[0,0,s],2,2,sample(top));
      }
      if (cross) {
        const wood = sample(q,14,2,18,5);
        post(x-.03,z,.05,1.99,.29,.225,wood);
        post(x,z,1.32,1.62,1.36,.22,wood);
        continue;
      }
      if (tall || id===681) {
        const edge=sample(q,9,5,16,27);
        const width=id===681 ? 1.48 : id%2===0 ? 1.37 : 1.82;
        post(x,z,0,.24,1.96,.97,stone);
        post(x,z,.24,1.9,width,2*d-.025,edge);
        if (top && ![525,536,552,568].includes(id)) {
          const broken=[523,524,539,540,555,556,571,572,648,649,696,697].includes(id);
          post(x-.04,z,1.87,broken ? 3.39 : 3.87,.21,.56,edge);
          post(x-.04,z,3.04,3.25,broken ? .48 : 1.41,.56,edge);
        }
        continue;
      }
      // The top eight pixels of the slab taper in from both shoulders.
      const side = sample(q,4,9,10,16);
      const outline = [[-12,3],[-12,24],[-9,28],[-4,32],[4,32],[9,28],[12,24],[12,3]];
      for (let i=1;i<outline.length;i++) {
        const [a,b]=outline[i-1], [c,e]=outline[i], len=Math.hypot(c-a,e-b);
        face([x+(a-1)/16,b/16,z],[0,0,1],[(c-a)/len,(e-b)/len,0],
          [(b-e)/len,(c-a)/len,0],d*2,len/16,side);
      }
      post(x-.06,z,0,.19,1.83,.81,stone);
    }
    for (const q of strip) {
      if (![1,3].includes(q.c[1])) continue;
      // A crossed pair can put the side exactly on a cell boundary.
      if (replaced.has(Math.floor(q.c[0]/2)) ||
          q.n[0] && replaced.has(Math.floor((q.c[0]-.01)/2))) remove.add(q);
    }
  }
}

function cemetery(grid, art, remove, shop) {
  const {paint,post,beam,face,turned,lamp}=shop;
  if (grid.tile(36,7,2)!==892 || !grid.anyPassable(36,8) || !grid.anyPassable(36,9)) return;
  const stone=paint(57,5,20,2,2,31,30), trim=paint(57,1,20,0,19,30,30);
  const slate=paint(73,10,9,12,8,19,24), roof=paint(67,10,9,1,1,22,30);
  if (!stone || !trim || !slate || !roof) return;
  headstones(grid,art,remove,shop,stone);

  // The upper six courses of the west front were folded onto the roof.
  // Keep the moving door (36,8), lower windows and both gargoyles intact.
  for (let i=0;i<9;i++) for (let j=0;j<6;j++) {
    const x=65+2*i, tile=paint(x,10,1+2*j);
    if (tile) face([x,14-2*j,15.92],[1,0,0],[0,1,0],[0,0,1],2,2,tile);
  }
  for (const s of [-1,1]) {
    const x=73+15*s;
    // Slate spires sit on the two blocked returns at the ends of the court.
    post(x,17.7,11.97,12.41,4.52,4.64,trim);
    turned(x,17.7,12.41,2.1,[[12.85,1.87,stone],[14.5,1.87,stone],
      [14.86,2.2,trim],[15.03,2.32,slate],[20.7,.1,roof]],slate);
    post(x,17.7,20.68,21.8,.12,.12,slate);
    post(x,17.7,21.35,21.47,.73,.11,slate);
    for (const dx of [-1.6,1.6]) {
      post(x+dx,19.77,12.38,14.4,.62,.56,stone);
      turned(x+dx,19.77,14.4,.49,[[15.92,.025,slate]]);
    }
    const edge=73+9*s;
    for (let y=4;y<16;y+=2) {
      for (let z=y>=10 ? 1 : 13;z<=15;z+=2)
        face([edge,y,z],[0,0,-s],[0,1,0],[s,0,0],2,2,stone);
      for (const dx of [3.16,8.85]) post(73+dx*s,16,y,y+2,.63,.88,stone);
    }
    for (const dx of [3.16,8.85]) {
      const col=73+dx*s;
      for (const y of [4,9.81,15.7]) post(col,16,y,y+.39,.95,1.16,trim);
      turned(col,16,16.09,.61,[[18.28,.04,slate]]);
    }
    for (const z of [3,5,7,9,11,13,15])
      beam([73+s*9.23,16,z],[73,18.55,z],.41,2,roof);
    beam([73+s*9.28,16,16],[73,18.55,16],.42,.51,trim);
    for (let i=0;i<9;i++) {
      const h=2.53-i*.28;
      post(73+s*(i+.5),15.8,15.98,15.98+h,1,.19,stone);
    }
    beam([73+s*2.87,4.16,16.31],[73,8.35,16.31],.29,.49,trim);
  }
  post(73,16.29,8.01,8.66,.47,.56,stone);

  // The original lantern stands just behind the Pumpkin Knight, not on his
  // square. Brace the woodshed over the chopped logs west of his approach.
  const timber=paint(64,3,175), bark=paint(64,5,175,2,7,30,24);
  if (!timber || !bark) return;
  const light=art.filter(q=>q.c[0]===67 && q.c[2]===175);
  const shaft=light.find(q=>q.c[1]===3), glass=paint(63,1,180,15,0,19,2);
  if (glass && shaft && light.length===6 && grid.tile(33,87,2)===100 && !grid.anyPassable(33,87)) {
    const iron=sample(shaft,15,2,18,30);
    for (const q of light) remove.add(q);
    post(67,175,0,.31,1.37,1.37,stone);
    turned(67,175,.31,.66,[[1.19,.43,iron],[1.44,.2,trim],[4.12,.14,iron]],iron);
    lamp(67,4.18,175,iron,glass);
    post(67,175,5.08,5.44,.07,.07,iron);
  }
  for (const x of [56.19,60.09,63.77]) post(x,180.07,0,4.27,.28,.41,bark);
  for (const y of [.14,2,3.98]) post(60,180.11,y,y+.18,8,.35,bark);
  for (let x=56.5;x<64;x++)
    beam([x,5.92,177.94],[x,4.18,181.16],1,.18,timber);
  for (const y of [1,3]) {
    post(64.07,179,y-1,y+1,.17,2.14,timber);
    for (const z of [178,179.91]) post(64.18,z,y-1,y+1,.21,.28,bark);
    post(64.12,179,y+.84,y+1,.28,2.2,bark);
    post(62,180.05,y-.93,y+.93,3.57,.14,timber);
    for (let i=0;i<5;i++)
      beam([60.4,y-.64+.31*i,180.24],[63.63,y-.64+.31*i,180.24],.28,.28,i%2?bark:timber);
  }

  // Break the two sheer walls of pine tiles on the way in from the bridge.
  const pine=paint(119,3,184,1,3,29,25), shade=paint(119,5,184,2,3,19,25);
  const trunk=paint(119,1,184,1,14,7,30);
  if (!pine || !shade || !trunk) return;
  for (const [x,z,s] of [[134,184,1],[126,184,1],[118,184,1],[105,184,1],[98,184,1],
      [131,192,-1],[116,192,-1],[108,192,-1],[97,192,-1]]) {
    post(x,z,0,5.63,.78,.85,trunk);
    for (const sign of [-1,1]) {
      beam([x,.62+.21*sign,z+.21*s],[x+sign*(1+x%4*.16),.03,z+.21*s],.26,.32,trunk);
      if (sign===s) beam([x,2.04,z+.12*s],[x+sign*1.01,3.38,z+.12*s],.25,.25,trunk);
    }
    for (let j=0;j<3;j++) {
      const y=2.45+j*2.64+(x%3)*.51;
      turned(x,z,y,.25,[[y+.25,2.05-j*.27,shade],[y+3.46,.18,pine]]);
    }
  }
  // On the northbound path the half-spruces are solid square teeth, including
  // the empty corners of their pictures. Wrap those corners before spreading
  // the overhanging boughs, and keep the turn towards the well open.
  for (const [col,row,h] of [[34,65,6.42],[34,63,7.89],[34,61,6.13],[34,59,8.14],
      [38,67,7.53],[38,65,6.21],[38,63,8.83],[38,61,7.21],[37,60,7.51],[37,58,6.75]]) {
    const side=col===34 ? 1 : -1;
    if (grid.anyPassable(col,row) || grid.tile(col,row,2)!==(side>0 ? 81 : 80)) continue;
    const x=2*col+1,z=2*row+1,lean=(h-7.5)*.24;
    post(x+side*.96,z,0,2.11,.57,.72,trunk);
    for (const d of [-1,1])
      beam([x+side*1.14,.81+d*lean,z],[x+side*1.14,.04,z+d*(1.04+lean)],.24,.29,trunk);
    const y=2.36+(h-6)*.16;
    turned(x,z,1.14,.88,[[1.81,1.45,shade],[y,1.43,pine],
      [y+.23,1.94+(h-6)*.24,shade],[4.12,1.46,pine],[4.44,2.14,shade],[h,.05,pine]]);
  }
}

// Rib seen end-on. The same profile spans the raised nave, the side chapel
// and, on a much smaller scale, the two ends of the stair down to the crypt.
function arch({beam,post},x,z,r,base,rise,w,d,stone,key) {
  for (const s of [-1,1]) {
    const knee = [x+s*r*.69,base+rise*.62,z];
    beam([x+s*r,base,z],knee,w,d,stone);
    beam(knee,[x,base+rise,z],w,d,stone);
    post(x+s*r,z,base-w*.72,base+w*.4,w*1.72,d*1.23,key);
  }
  post(x,z,base+rise-w*.79,base+rise+w*.54,w*1.68,d*1.3,key);
}

// A one-sided soffit leaves the floor visible from above.
function vault({face},x,z,r,length,y,rise,material) {
  const pitch=Math.hypot(r,rise);
  for (const s of [-1,1])
    face([x+s*r*.5,y+rise*.5,z],[r/pitch,-s*rise/pitch,0],[0,0,1],
      [-s*rise/pitch,-r/pitch,0],pitch,length,material);
}

function gable({face},x,z,r,base,rise,material,sign) {
  for (let i=-r;i<r;i++)
    face([x+i+.5,base,z],[sign,0,0],[0,1,0],[0,0,sign],1,rise*(1-Math.abs(i+.5)/r)+.32,material);
}

function pews(grid,art,remove,{post,beam},rows,cols) {
  for (const row of rows) for (const col of cols) {
    if (![0,1,2].every(i => grid.tile(col+i,row,2) === 795+i &&
        grid.tile(col+i,row-1,2) === 787+i && !grid.anyPassable(col+i,row))) continue;
    const x=col*2+3, z=row*2+1;
    const slats=art.filter(q => q.n[2] && Math.abs(q.c[2]-z)<.1 && Math.abs(q.c[0]-x)<=2);
    const back=slats.find(q => q.c[0]===x && q.c[1]>1);
    const seat=slats.find(q => q.c[0]===x && q.c[1]<1);
    if (!back || !seat || slats.length!==12) continue;
    for (const q of slats) remove.add(q);
    const oak=sample(back,1,14,31,29), edge=sample(seat,1,1,31,14);
    post(x,z-.04,.57,.79,5.67,1.35,oak);
    post(x,z+.55,.79,1.55,5.67,.22,oak);
    beam([x-2.87,1.55,z+.55],[x+2.87,1.55,z+.55],.15,.29,edge);
    // The transparent bottom of the seat set the lower bound of map 61.
    // Sink the feet to that same depth to retain its underground solid runs.
    const bottom=seat.c[1]-1;
    for (const dx of [-2.64,2.64]) {
      post(x+dx,z,bottom,1.11,.26,1.48,edge);
      post(x+dx,z+.53,1.11,1.66,.26,.38,edge);
    }
  }
}

// TileD's three-by-four shrines have an extra copy at right angles through
// the middle of the approach. Match the entire base before replacing either.
function shrine(grid,art,remove,col,row,id,y) {
  const x=2*col+1,z=2*row+1;
  if (![-1,0,1].every(i=>!grid.anyPassable(col+i,row) && !grid.anyPassable(col+i,row-1) &&
      [0,1,2,3].every(j=>grid.tile(col+i,row-j,2)===id+i-8*j))) return;
  const front=art.filter(q=>q.n[2]===1 && q.c[2]===z && Math.abs(q.c[0]-x)<=2);
  const sides=art.filter(q=>q.n[0]===1 && q.c[0]===x && Math.abs(q.c[2]-z)<=2);
  if (front.length!==12 || sides.length!==12) return;
  for (const dx of [-2,0,2]) for (const dy of [0,2,4,6]) {
    const a=front.find(q=>q.c[0]===x+dx && q.c[1]===y+dy);
    const b=sides.find(q=>q.c[2]===z-dx && q.c[1]===y+dy);
    if (!a || !b || a.uv[0][0]!==b.uv[0][0] || a.uv[0][1]!==b.uv[0][1]) return;
  }
  for (const q of sides) remove.add(q);
  return front;
}

function brazier(grid,art,remove,{turned,post,face},x,z,h) {
  const col=(x-1)/2, row=(z-1)/2;
  if (grid.tile(col,row,2)!==780 || grid.tile(col,row-1,2)!==772 || grid.anyPassable(col,row)) return;
  const old=art.filter(q=>q.c[0]===x && q.c[2]===z);
  const top=old.find(q=>q.c[1]===3);
  if (!top || old.length!==4) return;
  for (const q of old) remove.add(q);
  const gold=sample(top,9,10,24,16),glow=sample(top,14,4,19,8);
  const rim=sample(top,13,23,19,29), y=h-.63;
  turned(x,z,.01,.81,[[.28,.6,rim],[.52,.23,gold],[.76,.13,rim],
    [y-1.11,.1,gold],[y-.89,.26,rim],[y-.63,.17,gold],[y-.38,.65,rim],
    [y-.22,.68,gold],[y+.21,.47,glow],[y+.3,.23,gold]],rim);
  post(x,z,y+.29,h,.13,.13,gold);
  for (const s of [-1,1])
    face([x,y-.33,z+s*.618],[s,0,0],[0,1,0],[0,0,s],.43,.33,glow,true);
}

function nave(grid,art,remove,shop) {
  const {paint,post,beam,face,turned,cutout}=shop;
  const stone=paint(55,3,42),trim=paint(55,23,42,0,0,32,14);
  const shade=paint(15,18,21,2,26,29,32);
  if (!stone || !trim || !shade) return;
  pews(grid,art,remove,shop,[37,41,45],[19,23,29,33]);
  if (grid.tile(7,9,2)===81 && grid.tile(7,10,2)===89)
    descent(shop,15,18,18,4,stone,trim,shade);

  const icon=shrine(grid,art,remove,27,61,793,1);
  if (icon) {
    const gold=sample(icon.find(q=>q.c[0]===53 && q.c[1]===3),12,2,19,29);
    // Stand back from the kneeling figure at (27,62).
    post(55,122.04,0,6.1,5.36,1.84,stone);
    post(55,122.2,0,.26,5.98,2.47,trim);
    post(55,122.2,5.69,5.99,5.95,2.43,gold);
    for (const s of [-1,1]) {
      const x=55+s*2.39;
      turned(x,123.12,.26,.36,[[1.31,.36,trim],[1.44,.21,gold],[5.16,.21,gold],
        [5.45,.32,trim],[5.7,.32,gold]],gold);
      beam([x,6.08,122.58],[55,8.42,122.58],.29,.56,gold);
    }
    arch(shop,55,122,2.78,5.93,2.78,.34,1,trim,gold);
    vault(shop,55,116,11,16,6,6,stone);
    vault(shop,55,132,3,8,6,1.63,stone);
    for (const s of [-1,1]) {
      post(55+s*2.99,132,.01,4.78,.41,.42,stone);
      post(55+s*10.92,125,0,4.64,.52,.52,stone);
      beam([55+s*10.92,4.64,125],[55+s*4,4.78,125],.44,.42,trim);
      brazier(grid,art,remove,shop,55+s*4,125,4.78);
    }
    arch(shop,55,132,3.05,4.78,2.43,.42,.49,trim,gold);
    arch(shop,55,125,4,4.78,4.27,.42,.49,trim,gold);
    post(55,125,9.12,12,.14,.14,gold);
    gable(shop,55,116,11,6,6,stone,1);
    gable(shop,55,132,11,6,6,stone,-1);
  }

  const serpent=shrine(grid,art,remove,48,8,413,18.5);
  if (serpent) {
    // Separate the coiled figure from the stepped base. Keep both faces
    // readable while walking round it from Blackwell to the bonfire.
    post(97,15.78,18,18.3,4.84,3.14,trim);
    post(97,15.78,18.3,20.36,3.45,2.36,stone);
    post(97,15.76,20.36,20.62,4.27,2.45,trim);
    for (const q of serpent) {
      const [x,y]=q.c;
      cutout([194-x,y-1,y<21 ? 14.51 : 16.37],[-1,0,0],[0,1,0],[0,0,-1],2,2,sample(q));
    }
    for (const s of [-1,1])
      turned(97+1.79*s,16.58,18.24,.39,[[18.65,.32,trim],[20.15,.32,stone],[20.48,.44,trim]],stone);
    // The stone following the snake's outline is sampled on its own flank.
    const scales=sample(serpent.find(q=>q.c[0]===95 && q.c[1]===20.5),22,4,26,8);
    const coil=[[97.27,20.63],[96.04,20.96],[95.7,21.53],[96.02,22.07],
      [96.97,22.97],[97.08,23.49],[96.72,24.31],[96.67,25.1]];
    for (let i=1;i<coil.length;i++)
      beam([...coil[i-1],16.69],[...coil[i],16.69],i<5 ? .52 : .42,.58,scales);
    beam([97.27,20.63,16.69],[98.29,21.25,16.69],.66,.58,scales);
    beam([98.29,21.25,16.69],[97.92,21.83,16.69],.49,.58,scales);
    vault(shop,97,10,7,14,24,4,stone);
    for (const s of [-1,1]) gable(shop,97,17-7*s,7,24,4,stone,s);
    for (const z of [11,18,23]) arch(shop,97,z,6.9,22.27,4.94,.57,.73,trim,stone);
  }

  // At the end of the red runner the old wall stopped after three courses.
  // Leave the whole opening and the moving gate on the far side unobstructed.
  if (!grid.anyPassable(27,33) || grid.anyPassable(25,33) || grid.anyPassable(29,33)) return;
  // RiponVault spans the nave at +26. Keep the gate pillars and end walls
  // without a second, lower roof across its stained glass and light shafts.
  for (const s of [-1,1]) {
    const x=55+s*3.62;
    post(x,67.86,0,.66,1.08,.96,trim);
    turned(x,67.87,.66,.48,[[4.41,.4,stone],[4.77,.57,trim]],trim);
  }
  for (const z of [68.21,95.82]) {
    arch(shop,55,z,3.62,4.84,3.96,.6,.81,trim,stone);
    const sign=z<70 ? 1 : -1;
    for (const s of [-1,1]) {
      for (let i=0;i<6;i++) {
        const y=8.98-(i+.55)*.46;
        face([55+s*(i+.5)*.51,y,z-sign*.25],[sign,0,0],[0,1,0],[0,0,sign],.51,9-y,stone);
      }
    }
    for (let j=-9;j<=9;j++) {
      const x=55+2*j, top=sign>0 ? 16-Math.abs(j)*.81 : 9;
      for (let y=Math.abs(j)<2?9:6;y<top;y+=2)
        face([x,y,z-sign*.25],[sign,0,0],[0,1,0],[0,0,sign],2,Math.min(top-y,2.01),stone);
    }
    // Reuse the original north wall’s stained glass on both ends.
    for (const x of [44,66]) for (let i=0;i<2;i++) for (let j=0;j<3;j++) {
      const tile=paint(47+i*2,23+j*2,56);
      if (tile) face([x+sign*(i*2-1),5.97+j*1.58,z],[sign,0,0],[0,1,0],[0,0,sign],2,1.58,tile,true);
    }
  }
}

// Both transfers are on level squares. Taper the reveal and lower the handrail
// towards the dark end, keeping the treads below the soles of the player.
function descent(shop,x,y,z,length,stone,trim,dark) {
  const {face,post,beam}=shop;
  vault(shop,x,z,1,length,y+2.55,.7,dark);
  const end=z+length;
  for (const s of [-1,1]) {
    const u=x+s*.89;
    beam([u,y+1.24,z],[u,y+.53,end],.118,.13,trim);
    for (const v of [z+.13,end-.2])
      post(u,v,y,y+1.36-.71*(v-z)/length,.16,.18,stone);
  }
  for (let i=0;i<length/2;i++) {
    const v=z+1.84+2*i;
    arch(shop,x,v,.94,y+2.36,.71,.22,.28,stone,trim);
    for (const s of [-1,1]) post(x+s*.982,v,y,y+2.35,.16,.24,stone);
    for (let j=0;j<4;j++) {
      const t=2*i+j*.5, w=1.97-.31*t/length;
      face([x,y+.018,z+t+.48],[1,0,0],[0,0,-1],[0,1,0],w,.135,dark);
    }
  }
  if (length===4) {
    face([x,y,end-.023],[-1,0,0],[0,1,0],[0,0,-1],1.99,3.38,dark);
    for (const s of [-1,1])
      beam([x+s*.86,y+.55,end-.065],[x+s*.36,y+.98,end-.065],.06,.046,stone);
    for (const [dy,w] of [[.19,1.57],[.36,1.29],[.49,1.07],[.59,.88],[.67,.68]])
      face([x,y+dy,end-.045],[-1,0,0],[0,1,0],[0,0,-1],w,.031,stone);
  }
}

function cryptGate(grid,art,shop,stone,trim) {
  const {post,turned,beam}=shop;
  if (grid.tile(20,20,2)!==195 || grid.tile(23,20,2)!==196 ||
      grid.anyPassable(20,20) || grid.anyPassable(23,20)) return;
  const jamb=art.filter(q=>q.n[2]===1 && Math.abs(q.c[0]-47)<.02 && Math.abs(q.c[2]-41.98)<.01)
    .sort((a,b)=>a.c[1]-b.c[1]);
  if (jamb.length!==4) return;
  const moss=sample(jamb[0],6,9,24,29),green=sample(jamb[1],5,2,27,26),
    band=sample(jamb[2],1,3,28,18);
  // The original arch begins above the client's ceiling. Spring a lower
  // arch from each face of the piers, clear of the trap squares at row 21.
  for (const z of [40.08,41.92]) {
    arch(shop,44,z,2.71,2.41,.94,.33,.79,green,band);
    for (const s of [-1,1]) {
      const x=44+s*2.71;
      post(x,z,0,.35,1.31,1.06,moss);
      turned(x,z,.35,.54,[[.53,.39,green],[2.02,.39,green],[2.24,.54,band]],moss);
      post(x,z,2.24,2.46,1.29,1.08,band);
      post(x,z,2.46,3.54,.95,.8,green);
    }
  }
  for (const s of [-1,1]) {
    const x=44+s*5.96;
    post(x,48,2.82,3.28,.49,12,trim);
    for (const z of [42,46,50,53.79])
      beam([x,2.64,z],[x+s*1.95,3.23,z],.41,.49,stone);
    beam([44+2.92*s,2.66,42],[x,3.23,42],.42,.51,trim);
  }
}

function cryptRubble(grid,art,remove,{paint,post,beam,turned}) {
  const stump=art.filter(q=>q.c[0]===47 && q.c[2]===51);
  const base=stump.find(q=>q.c[1]===1),head=stump.find(q=>q.c[1]===3);
  if (!base || !head || stump.length!==4 || grid.tile(23,25,2)!==212 ||
      grid.tile(23,24,2)!==204 || grid.anyPassable(23,25)) return;
  const rib=sample(base,6,1,16,12),shadow=sample(base,15,2,23,21),chip=sample(head,18,11,23,20);
  for (const q of stump) remove.add(q);
  turned(47,51,0,.98,[[.25,.98,shadow],[.44,.8,rib],[.59,.66,shadow],[2.43,.66,rib]],chip);
  beam([46.47,2.4,51],[47.56,2.99,51],.42,.97,chip);
  post(47.48,51,2.41,2.92,.47,.86,shadow);

  // The repeated rubble picture has four black corners. Break up both
  // exposed ends of the collapsed wall without moving the Hydra at (21,28).
  const rock=paint(39,1,56,4,10,14,15),slate=paint(35,3,58,8,1,22,10);
  const gravel=paint(35,3,58),dust=paint(35,3,58,18,4,26,17);
  if (!rock || !slate || !gravel || !dust || ![[19,27],[17,28],[18,28]].every(([x,y])=>
      grid.tile(x,y,2)===175 && !grid.anyPassable(x,y))) return;
  post(35,57,.01,2.38,2.19,2.14,gravel);
  post(37,57,.01,2.02,2.04,2.19,gravel);
  post(39,55,.01,3.61,2.13,2.09,gravel);
  beam([33.87,3.18,57.94],[36.03,2.68,57.94],.79,.65,slate);
  beam([35.22,2.59,58.01],[37.98,1.67,58.01],.53,.81,dust);
  beam([34.01,1.31,58.05],[35.42,2.14,58.05],.61,.68,slate);
  beam([35.62,.22,58.12],[36.23,1.77,58.12],.55,.59,rock);
  beam([36.65,1.02,58.13],[37.79,.53,58.13],.69,.55,slate);
  beam([37.97,2.56,56.04],[39.97,3.28,56.04],.59,.78,slate);
  beam([38.43,.34,56.09],[38.11,1.93,56.09],.55,.65,slate);
  beam([39.14,2.06,56.1],[39.83,.47,56.1],.71,.56,dust);
  beam([40.05,.81,54.1],[40.05,1.43,55.94],.63,.69,slate);
  beam([40.03,3.1,54.06],[40.03,2.53,55.96],.78,.65,dust);
}

function crypt(grid,art,remove,shop) {
  const {paint,post,beam}=shop;
  const stone=paint(12,3,89),trim=paint(12,1,89,1,17,31,31);
  const iron=paint(13,0,89,1,1,13,8), dark=paint(13,0,89,1,6,14,8);
  const gold=paint(43,0,29,1,1,10,30);
  if (!stone || !trim || !iron || !dark || !gold) return;
  if ([43,44,45,46,47,48].every(y=>grid.tile(6,y,0)===1611))
    descent(shop,13,0,88,10,stone,iron,dark);
  pews(grid,art,remove,shop,[9,13],[18,23]);
  cryptGate(grid,art,shop,stone,trim);
  cryptRubble(grid,art,remove,shop);
  if (grid.tile(18,6,2)!==780 || grid.tile(25,6,2)!==780) return;
  // The client's slate ceiling dips to 3.58 under the long beams.
  vault(shop,44,28,2,10,2.73,.79,stone);
  for (const z of [28,32,36,37.78]) {
    arch(shop,44,z,2,2.47,.86,.27,.39,trim,gold);
    for (const s of [-1,1]) post(44+s*1.95,z,0,2.47,.32,.43,stone);
  }
  for (const s of [-1,1]) {
    brazier(grid,art,remove,shop,44+7*s,13,3.45);
    post(44+1.93*s,33,.52,.67,.23,10,trim);
    post(44+1.91*s,33,1.14,1.19,.25,10,gold);
    // Recess at (22,5), leaving e6 in front of the north wall.
    post(45+1.09*s,12.16,0,2.42,.24,.3,iron);
    post(45+1.09*s,12.18,.15,.38,.38,.34,gold);
    beam([44+7.97*s,2.87,16],[44+2.12*s,3.26,16],.36,.42,trim);
    beam([44+2.12*s,3.26,12.12],[44+2.12*s,3.26,28],.31,.38,trim);
    post(44+2.12*s,12.19,0,3.27,.39,.39,stone);
  }
  for (const z of [16,21,27.88]) arch(shop,44,z,2.12,3,.43,.27,.39,trim,stone);
  arch(shop,45,12.23,1.09,2.42,.68,.26,.45,iron,gold);
}

function altar(grid,art,remove,shop) {
  const {paint,post,beam,turned,face,cutout}=shop;
  const panel=paint(49,1,10),stone=paint(34,1,15),trim=paint(34,3,15,0,0,32,14);
  if (!panel || !stone || !trim) return;
  const stack=(x,z)=>art.filter(q=>q.c[0]===x && q.c[2]===z);
  // Bill appears in front of the upper rungs at z=11.12. The feet of the
  // ladder remain on its one blocked tile, clear of the action square.
  const ladder=stack(57,11);
  const rail=ladder.find(q=>q.c[1]===3);
  if (rail && ladder.length===4 && grid.tile(28,4,2)===523 && grid.tile(28,5,2)===531 &&
      !grid.anyPassable(28,5) && grid.anyPassable(28,6)) {
    for (const q of ladder) remove.add(q);
    const steel=sample(rail,1,1,6,30),iron=sample(rail,8,7,23,12),shadow=sample(rail,8,13,22,15);
    post(57,10.05,0,3.8,1.94,.09,shadow);
    for (const s of [-1,1]) {
      const x=57+.73*s;
      beam([x,0,11.53],[x,3.84,10.17],.16,.19,steel);
      post(x,11.49,0,.17,.27,.39,iron);
    }
    for (let i=0;i<8;i++) {
      const y=.23+.47*i;
      post(57,11.53-y*.354,y,y+.14,1.43,.2,iron);
    }
  }

  const pillars=[[18,9],[30,9],[18,16],[30,16]];
  if (pillars.every(([x,y])=>!grid.anyPassable(x,y) && [0,1,2].every(i=>
      grid.tile(x,y-i,2)===791-i*8 && stack(2*x+1,2*y+1).length===6))) {
    for (const [col,row] of pillars) {
      const x=2*col+1,z=2*row+1, parts=stack(x,z);
      const shaft=parts.find(q=>q.c[1]>2 && q.c[1]<3);
      const head=parts.find(q=>q.c[1]>4);
      if (!shaft || !head) continue;
      const marble=sample(shaft,9,3,22,28),line=sample(shaft,20,3,23,28);
      const rim=sample(head,4,7,26,18);
      for (const q of parts) remove.add(q);
      post(x,z,-.125,.28,1.91,1.91,line);
      turned(x,z,.28,.96,[[.68,.78,marble],[.78,.78,rim],[.98,.59,line],
        [2.67,.59,marble],[2.91,.86,line],[3.09,.86,rim]],rim);
      post(x,z,3.09,3.39,1.96,1.96,marble);
      for (const s of [-1,1]) {
        post(x+.56*s,z,.89,2.77,.12,.19,line);
        post(x,z+.56*s,.89,2.77,.19,.12,line);
      }
    }
    // Shallow transverse ribs pick up the four abaci below the slate ceiling.
    for (const z of [19,33]) arch(shop,49,z,12,2.97,.41,.38,.72,panel,trim);
    for (const s of [-1,1]) {
      const x=49+s*12;
      for (const z of [10,24,38]) beam([x,3.29,z],[x,3.29,z+14],.61,.39,panel);
      for (const z of [19,26,33,40,47])
        beam([x,3.32,z],[x+2.94*s,2.49,z],.41,.57,trim);
      post(x,51.94,0,3.41,.83,.68,stone);
      post(x,51.94,2.72,3.17,1.21,.89,trim);
    }
  }

  const table=art.filter(q=>q.n[2] && Math.abs(q.c[2]-17)<.1 && Math.abs(q.c[0]-49)<=2);
  const cloth=table.find(q=>q.c[0]===49);
  const lights=[...stack(45,17),...stack(53,17)];
  const candlestick=lights.find(q=>q.c[1]===3),base=lights.find(q=>q.c[1]===1);
  if (!candlestick || !base || lights.length!==8 || !cloth || table.length!==6 ||
      ![779,40,41,42,779].every((id,i)=>grid.tile(22+i,8,2)===id && !grid.anyPassable(22+i,8))) return;
  for (const q of [...table,...lights]) remove.add(q);
  const red=sample(cloth,2,14,30,31),gold=sample(candlestick,12,8,18,11);
  const flame=sample(candlestick,6,3,8,7), marble=sample(base,4,7,26,25);
  // The snake event is centred at z=17. Let it rise in front of the cloth.
  post(49,16.53,0,.99,5.91,.89,panel);
  post(49,16.52,.99,1.14,6,1,red);
  for (const q of table.filter(q=>q.n[2]===1))
    cutout([q.c[0],0,16.99],[1,0,0],[0,1,0],[0,0,1],2,2,sample(q));
  post(49,16.99,.02,.1,6,.067,gold);
  for (const x of [45,53]) {
    post(x,17,0,.27,1.95,1.95,trim);
    post(x,17,.27,1.52,1.65,1.64,marble);
    post(x,17,1.52,1.75,1.93,1.93,marble);
    turned(x,17,1.75,.65,[[1.92,.47,gold],[2.06,.13,gold],[2.61,.13,gold]],gold);
    for (const s of [-1,1])
      beam([x,2.41,17],[x+.61*s,2.7,17],.13,.14,gold);
    for (const dx of [-.61,0,.61]) {
      const y=dx ? 2.71 : 2.55;
      turned(x+dx,17,y-.14,.061,[[y+.09,.21,gold]],gold);
      post(x+dx,17,y+.09,y+.4,.13,.13,flame);
      for (const s of [-1,1])
        face([x+dx,y+.4,17],[s,0,0],[0,1,0],[0,0,s],.09,.18,flame,true);
    }
  }

  // Banded screen at the gravel path's entrance. Leave all five return tiles.
  for (const [z,r] of [[52,7.51],[58,5.51]]) {
    arch(shop,49,z,r,2.57,.79,.38,.64,trim,gold);
    for (const s of [-1,1]) {
      const x=49+s*r;
      post(x,z,.07,2.59,.66,.68,stone);
      for (const h of [0,.45,2.24]) post(x,z,h,h+.17,.86,.89,gold);
    }
  }
  for (const s of [-1,1])
    for (const z of [18,34,50]) post(49+s*4.77,z,3.18,3.53,.39,16,trim);
}

// Both pages of e2 stand at z=199. The south skin of the gallery runs
// across the glass at 199.98. Recess just the lower two courses, keeping
// the north face, event position and the original blocked tile intact.
function mirrorNiche(grid,art,remove,{post,cutout}) {
  if (grid.tile(3,99,2)!==457 || grid.anyPassable(3,99) || !grid.anyPassable(3,100)) return;
  const wall=art.filter(q=>q.n[2]===1 && q.c[0]===7 && Math.abs(q.c[2]-199.98)<.01)
    .sort((a,b)=>a.c[1]-b.c[1]);
  if (wall.length!==4 || !wall.every((q,i)=>q.c[1]===2*i+1)) return;
  const stone=sample(wall[1],6,2,24,30), rim=sample(wall[2],0,0,31,16);
  for (const q of wall.slice(0,2)) {
    remove.add(q);
    cutout([7,q.c[1]-1,198.12],[1,0,0],[0,1,0],[0,0,1],2,2,sample(q));
  }
  for (const side of [-1,1]) {
    const x=7+side*1.12;
    post(x,199.07,0,4,.24,1.94,stone);
    post(x,199.97,0,4,.22,.21,rim);
    for (const h of [0,3.72]) post(x,199.96,h,h+.28,.24,.31,stone);
  }
  post(7,199.08,4,4.14,2,1.94,stone);
}

function gallery(grid,art,shop) {
  const {post,turned,beam}=shop;
  if (grid.tile(20,99,2)!==452 || grid.tile(22,99,2)!==451 || !grid.anyPassable(21,99)) return;
  const jamb=art.filter(q=>q.n[2]===1 && q.c[0]===41 && Math.abs(q.c[2]-199.98)<.01)
    .sort((a,b)=>a.c[1]-b.c[1]);
  if (jamb.length!==4) return;
  const foot=sample(jamb[0],3,16,25,30), green=sample(jamb[1],6,2,24,30);
  const relief=sample(jamb[2],0,0,31,16), pale=sample(jamb[3],2,2,30,17);
  // Keep the entire cell at (21,99) for the barred door and its open page.
  for (const s of [-1,1]) {
    const x=43+s*1.72;
    post(x,198.07,0,.61,1.31,1.57,foot);
    turned(x,198.07,.61,.63,[[.93,.48,green],[3.17,.48,green],[3.46,.65,relief]],relief);
    post(x,198.07,3.46,3.74,1.37,1.5,pale);
    post(x,198.07,3.74,7.88,1.07,1.23,green);
    post(x,198.07,7.88,8.25,1.39,1.55,relief);
    turned(x,198.07,8.25,.68,[[8.66,.47,pale],[10.23,.035,relief]]);
    for (const dx of [5,9]) {
      const col=43+s*dx;
      post(col,198.04,0,4,.55,.69,green);
      post(col,198.04,.02,.56,.91,1,foot);
      post(col,198.04,3.93,4.35,.86,.92,relief);
      turned(col,198.04,4.35,.46,[[5.21,.04,pale]]);
    }
  }
  arch(shop,43,197.67,1.72,3.69,2.1,.38,.76,pale,relief);
  post(43,198.02,6.17,6.59,4.68,1.18,relief);
  post(43,198.02,7.86,8.19,3.18,1.15,pale);
  post(43,199,3.93,4.13,2.02,2.02,relief);

  // The door to the mirror turns west. The surviving return is full height,
  // but the opposite one ended in a single floating strip above the floor.
  if (!grid.anyPassable(13,103) || !grid.anyPassable(14,103) ||
      ![13,14].every(x=>grid.tile(x,104,2)===465 && !grid.anyPassable(x,104))) return;
  for (const x of [26.83,29.17]) {
    post(x,209,1.96,2.19,1.65,1.96,relief);
    turned(x,209,2.19,.79,[[2.54,.56,pale],[4.19,.56,green],[4.49,.77,relief]],pale);
    post(x,205,.07,4.49,.81,1.97,green);
    for (const z of [205,209]) {
      post(x,z,4.49,4.84,1.63,1.99,relief);
      beam([x,4.65,z],[x,5.83,207],1.28,.44,pale);
    }
    post(x,207,5.68,6.03,1.47,.65,relief);
  }
  post(28,209,4.84,5.13,4,1.98,pale);
}

function dodo(grid,shop) {
  const {paint,post,turned,beam}=shop;
  if (![0,1,2].every(i=>grid.tile(43+i,46,2)===240+i)) return;
  const moss=paint(89,1,93,4,13,28,30),stone=paint(87,1,93,2,8,7,26);
  const lip=paint(89,.5,95,2,10,26,15),earth=paint(86,.5,93);
  if (!moss || !stone || !lip || !earth) return;
  // Dress the sides of the three-tile island. The centre at (44,46)
  // belongs to the jumping bird, the water around it to the other animals.
  for (const s of [-1,1]) {
    const x=89+2.92*s;
    beam([x,.92,93.89],[x,.015,95.93],.32,.19,lip);
    for (const dz of [0,.48,.96,1.44]) {
      const h=dz===0 ? 1.07 : .96;
      turned(x,92.24+dz,0,.26,[[h-.21,.28,earth],[h,.23,stone]],moss);
    }
  }
  // Four worn nosings, one per eight-pixel tread on the existing ramp.
  for (let i=0;i<4;i++) {
    const z=94+i*.5, h=1-i*.25;
    post(89,z+.056,h-.041,h+.014,5.89,.083,lip);
  }
  post(89,92.05,.48,.98,5.72,.23,stone);
  if (![34,35,36,37].every(y=>grid.tile(46,y,0)===2675)) return;
  const rock=paint(91,3,76),shadow=paint(95,1,76),fir=paint(119,3,110),bark=paint(119,1,110,1,16,15,31);
  if (!rock || !shadow || !fir || !bark) return;
  // Frame the cascade without touching the slope or e29. The projecting
  // ledges are high, behind the line of trees against the cliff.
  for (const [x,r,h] of [[69,4.4,12.7],[77,4.8,15.2],[84,3.4,11.8],[89.4,2.2,12.8],
      [96.4,2.3,14.4],[101,3.2,13.3],[108,4,11.4]]) {
    // A long north facet centred below the Y11 crest is discarded as
    // buried, even when its top supports a tree in full view from e29.
    // Split the band at the actual crest, preserving its original taper.
    const bands=[[3.48,Math.min(1.94,r*.67),shadow],[h*.58,r,rock]];
    for (const [top,radius,mat] of [[h-.89,r*.91,rock],[h,r*.65,shadow]]) {
      const [bottom,base]=bands.at(-1);
      if (bottom<11 && top>11)
        bands.push([11,base+(radius-base)*(11-bottom)/(top-bottom),mat]);
      bands.push([top,radius,mat]);
    }
    turned(x,74.55,.02,Math.min(1.81,r*.61),bands,rock);
  }
  for (const [x,z,y,r] of [[74,75,14.98,2.15],[82,73,11.6,1.82],[98,74,13.27,2.16],
      [101,74,13.17,1.57],[119.3,109.9,0,1.9],[124.9,109.98,0,2.21],[122,118,0,1.92]]) {
    post(x,z,Math.max(0,y-1.42),y+r*2.83,.56,.71,bark);
    for (const i of [0,1,2]) {
      const lo=y+r*(1.33+1.04*i);
      turned(x,z,lo,.14,[[lo+.27,r*(1-i*.17),bark],[lo+r*1.61,.032,fir]]);
    }
  }
}

// The last two 252 tiles fold into paper corners at the head of the
// cascade. Keep the two-block slot and the scripted ramp entirely clear.
function cascadeBanks(grid, art, remove, {paint, turned}) {
  const fall=grid.map.events?.get(29);
  if (fall?.x!==46 || fall.y!==34 || grid.tile(46,34,0)!==2675 ||
      grid.tile(46,33,2)!==0 || ![45,47].every(x=>grid.tile(x,33,2)===252)) return;
  const rock=paint(91,3,76), shade=paint(95,1,76);
  if (!rock || !shade) return;
  const ends=[];
  for (const s of [-1,1]) {
    const near=(a,b)=>Math.abs(a-b)<.06;
    const front=art.filter(q=>q.c[1]===11 && near(q.c[0],93+2*s) && near(q.c[2],66) && q.n[2]);
    const cheek=art.filter(q=>q.c[1]===11 && near(q.c[0],93+s) && near(q.c[2],67) && q.n[0]);
    if (front.length!==1 || cheek.length!==1) return;
    ends.push(front[0],cheek[0]);
  }
  for (const q of ends) remove.add(q);
  for (const s of [-1,1]) {
    const x=93+2.01*s, high=s<0 ? 12.32 : 11.84;
    turned(x,67.04,10,.99,[[10.72,.97,shade],[high-.34,.85,rock],[high,.51,shade]],rock);
    turned(x+s*.68,66.43,10,.42,[[10.63,.40,rock],[11.03,.22,shade]],rock);
  }
}
