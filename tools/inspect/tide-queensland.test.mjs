import { test } from 'node:test';
import assert from 'node:assert/strict';
import { queensland } from '../lib/regions/tide/queensland.mjs';

function picture(b,r,u,n,w,h,[l,t,right,bottom],atlas) {
  const corner=(s,v)=>b.map((a,i)=>a+s*w*r[i]+v*h*u[i]);
  return {p:[corner(-.5,1),corner(-.5,0),corner(.5,0),corner(.5,1)],n,atlas,
    uv:[[l,t],[l,bottom],[right,bottom],[right,t]],solid:false,both:true};
}

function prepare(q) {
  const c=[0,1,2].map(i=>q.p.reduce((s,v)=>s+v[i]/4,0));
  return {...q,c};
}

function fixture(w,h,id,anchors,tiles,blocked=[]) {
  const grid={w,h,map:{tileset_id:id},tile:(x,z,k)=>tiles[[x,z,k]]??0,
    anyPassable:(x,z)=>!blocked.some(([a,b])=>x===a && z===b)};
  const quads=anchors.map(([x,y,z],i)=>prepare({...picture([x,y,z+1],[1,0,0],[0,0,-1],
    [0,1,0],2,2,[48*i+8,8,48*i+40,40],0),solid:true}));
  return {grid,quads};
}

function build(id,{grid,quads}) {
  const result=queensland(id,grid,[...quads],picture,prepare);
  const added=result.filter(q=>!quads.includes(q));
  assert.ok(added.length);
  for (const q of added) {
    if (!q.solid) assert.ok(q.detail && q.decal && !q.both);
    assert.ok(q.p.flat().every(Number.isFinite) && q.uv.flat().every(Number.isFinite));
    for (const [x,,z] of q.p) assert.ok(x>=0 && x<=grid.w*2 && z>=0 && z<=grid.h*2);
    const [cx,h,cz]=q.c.map((value,i)=>Math.floor(value+.01*q.n[i]));
    assert.ok(cx>=0 && cx<2*grid.w && cz>=0 && cz<2*grid.h && Number.isFinite(h));
    const [a,b,c]=q.p, [x,y,z]=b.map((v,i)=>v-a[i]), [u,v,w]=c.map((v,i)=>v-a[i]);
    assert.ok((y*w-z*v)*q.n[0]+(z*u-x*w)*q.n[1]+(x*v-y*u)*q.n[2]>0, 'front winding');
  }
  return {result,added};
}

// A long beam can cross a lane while both its endpoints are outside it.
function clear(quads,x0,x1,z0,z1,bottom,top) {
  for (const q of quads) assert.ok(q.p.every(([x])=>x<=x0) || q.p.every(([x])=>x>=x1) ||
    q.p.every(([,y])=>y<=bottom) || q.p.every(([,y])=>y>=top) ||
    q.p.every(([,,z])=>z<=z0) || q.p.every(([,,z])=>z>=z1), 'blocked at '+q.c);
}

test('45 keeps the ticket check, diagonal step and three-tile crossing open',()=>{
  const walls=[], tiles={'16,10,2':368,'16,11,2':376};
  for (let x=4; x<=24; x++) if (x<15 || x>17) {
    walls.push([x,13,4]);
    tiles[[x,13,2]]=169;
  }
  for (let z=26; z<=28; z++) {
    walls.push([10,z,8]);
    tiles[[10,z,2]]=898+(z-26)*8;
  }
  const src=fixture(40,50,91,[[37,7,24],[53,7,24],[57,10,55],[33,0,31],
    [35,3,14],[33,0,27],[33,0,21],[33,0,23],[35,0,25],[31,6,23],[35,10,23],
    ...walls.map(([x,z,y])=>[x*2+1,y,z*2+1])],tiles,walls);
  const {result,added}=build(45,src);
  for (const [x,z] of walls) assert.deepEqual(result.filter(q=>q.solid &&
    q.c[0]===2*x+1 && q.c[2]===2*z+1).map(q=>q.c[1]),[0]);
  assert.ok(src.quads.slice(0,11).every(q=>result.includes(q)));
  clear(added,32,34,20,24,0,3);
  clear(added,30,36,24.35,30,0,3);
  clear(added,32,34.6,23,26,0,3);
  clear(added,24,38,38,50,0,2.7);
  assert.ok(added.some(q=>q.lit && q.c[0]===33));
  const {grid,quads}=src;
  assert.deepEqual(queensland(45,{...grid,anyPassable:()=>true},quads,picture,prepare),quads);
  const partial=quads.slice(1);
  assert.deepEqual(queensland(45,grid,partial,picture,prepare),partial);
});

test('163 lowers only blocked seats and leaves both aisles and luggage clear',()=>{
  const walls=[], tiles={}, seats=[];
  for (const x of [26,36,46,56]) {
    for (let i=0; i<2; i++) {
      const col=x/2-1+i;
      for (let row=6; row<=8; row++) {
        walls.push([col,row,8+2*i],[col,row+5,0]);
        tiles[[col,row,2]]=(row===8?784:776)+i;
        tiles[[col,row+5,2]]=(row===6?770:778)+i;
      }
      tiles[[col,14,2]]=790+i;
      const a=x-1+2*i;
      for (const c of [[a,1,27.05],[a,1,26.95],[a,1,25],[a,3,25],[x,1,24+i*2],[x,3,24+i*2]])
        seats.push({c,atlas:0,solid:false,uv:[[8,8]]});
    }
  }
  const src=fixture(40,20,92,[[41,1,12],[41,0,19],[33,3,12],[27,3,18],[25,0,9],[27,5,18],
    [29,2,17],[53,0,29],[25,0,29],...walls.map(([x,z,y])=>[x*2+1,y,z*2+1])],tiles,walls);
  src.quads.push(...seats);
  const {result,added}=build(163,src);
  assert.ok(!seats.some(q=>result.includes(q)));
  assert.ok(result.includes(src.quads[6]) && result.includes(src.quads[7]));
  assert.equal(added.filter(q=>q.solid && q.n[1]===1 && q.c[2]<18).length,24);
  clear(added,18,64,18,22,0,3);
  clear(added,18.5,63.5,28,29.66,0,3);
  clear(added,40,42,18,34,0,3);
  clear(added,28,30,16,18,0,3);
  const broken=src.quads.slice(0,-1);
  assert.equal(queensland(163,src.grid,broken,picture,prepare),broken);
});

test('164 restores all nine portal pieces behind the seven steps of the ghosts',()=>{
  const walls=[], tiles={'21,32,2':557};
  const anchors=[[83,3,106],[97,8,93],[41,0,89],[41,3,48],[41,1,48],[43,0,65]];
  for (let x=37; x<=54; x++) if (x!==47) {
    walls.push([x,52]);
    tiles[[x,52,2]]=169;
    anchors.push([x*2+1,x<40?2:4,105]);
  }
  for (let x=20; x<=22; x++) for (let z=24; z<=28; z++) {
    if (z<27) tiles[[x,z,2]]=768+8*(z-24)+x-20;
    anchors.push([x*2+1,z<27?4:8,z*2+1]);
  }
  const src=fixture(55,60,93,anchors,tiles,walls);
  src.grid.map.parallax_name='yukaMountains6';
  const {result,added}=build(164,src);
  const portal=added.filter(q=>q.atlas===0 && !q.lampGain && q.n[2]===1 && q.c[2]===47.8);
  assert.equal(new Set(portal.map(q=>q.uv[0][0])).size,9);
  for (const q of added.filter(q=>q.atlas===3))
    assert.ok(q.uv.flat().every(v=>v>=0 && v<=544));
  const water=added.filter(q=>q.atlas===3 && q.n[1]===1);
  assert.ok(water.length && water.every(q=>q.c[1]>0 && q.c[1]<.04));
  clear(result.filter(q=>!water.includes(q)),40,46,50,66,0,5);
  clear(added,94,96,102,112,0,3);
  assert.ok(result.includes(src.quads[5]));
  delete tiles['22,26,2'];
  assert.equal(queensland(164,src.grid,src.quads,picture,prepare),src.quads);
});

test('46 hangs the flags across the bridge, with no cross planes along it',()=>{
  const tiles={'14,3,0':1657}, flags=[];
  for (const z of [23,27,33,37]) for (const x of [27,29,31]) {
    tiles[[(x-1)/2,(z-3)/2,2]]=z===27 || z===37 ? 782 : x===31 ? 774 : 773;
    for (const n of [[1,0,0],[0,0,1]]) flags.push({c:[x,3,z],n,atlas:0,uv:[[8,8]]});
  }
  const src=fixture(30,30,95,[[29,0,19],[29,12,3],[7,-11,46],[5,12,3],[3,12,3],[13,12,3]],tiles);
  src.quads.push(...flags);
  const {result,added}=build(46,src);
  assert.ok(flags.every(q=>!result.includes(q)));
  assert.equal(added.filter(q=>!q.lampGain && Math.abs(q.n[2])===1).length,24);
  clear(added,26,32,18,46,0,2.6);
  clear(added,31,33,26.5,27.5,1.1,2.45);
  clear(added,26,32,6,18,0,9);
  const partial=src.quads.slice(0,-1);
  assert.equal(queensland(46,src.grid,partial,picture,prepare),partial);
});

test('57 rejoins both arches above the path and leaves the clock stairs open',()=>{
  const tiles={'15,8,0':1593}, blocked=[], old=[];
  const front=[0,0,1], side=[1,0,0];
  const art=(x,y,z,n)=>old.push({c:[x,y,z],n,atlas:0,uv:[[8,8]]});
  for (const z of [161,173]) for (let i=0; i<4; i++) for (let j=0; j<4; j++) {
    tiles[[13+i,(z-7)/2+j,2]]=64+i+8*j;
    const middle=i===1 || i===2;
    if (middle && j>1) continue;
    const x=27+i*2, y=(middle?3:7)-2*j;
    art(x,y,middle?z-4:z,front);
    art(middle?30:x,y,middle?z-4+30-x:z,side);
  }
  for (const x of [25,35]) {
    const col=(x-1)/2;
    tiles[[col,56,2]]=400;
    blocked.push([col,56]);
    for (const y of [1,3,5]) for (const n of [front,side]) art(x,y,113,n);
  }
  const src=fixture(32,90,95,[[23,29,14],[25,39,14],[29,31,14],[25,35,14]],tiles,blocked);
  src.quads.push(...old);
  const {result,added}=build(57,src);
  assert.ok(old.every(q=>!result.includes(q)));
  for (const z of [161,173]) {
    assert.equal(added.filter(q=>q.c[2]===z && !q.lampGain && q.n[2]===1).length,12);
    clear(added,28,32,z-5,z+4,0,3.8);
  }
  clear(added,27,33,105,125,0,4);
  clear(added,28.5,33.5,13,41,15,32);
  assert.equal(added.filter(q=>q.lit).length,16);
});

test('60 leaves all three stair exits, the moving gate and both of Mary Ann’s routes open',()=>{
  const walls=[], tiles={'7,12,1':3536};
  for (let z=0; z<12; z++) for (let x=18; x<=20; x++) tiles[[x,z,0]]=1616+x-18;
  for (const x of [5,6,8,9]) {
    tiles[[x,12,2]]=x===5 || x===8 ? 253:255;
    walls.push([x,12]);
  }
  const src=fixture(25,20,97,[[41,11.5,1],[36,11,3]],tiles,walls);
  for (const x of [12,18]) for (const d of [-1,1]) for (const y of [1,3])
    src.quads.push({c:[x+d,y,25],n:[0,0,1],atlas:0,uv:[[8,8]]},
      {c:[x,y,25-d],n:[1,0,0],atlas:0,uv:[[8,8]]});
  const {result,added}=build(60,src);
  assert.ok(src.quads.slice(2).every(q=>!result.includes(q)));
  for (let z=0; z<24; z+=2) clear(added,36.4,41.6,z+.1,z+1.9,11.5-z/2,14.05-z/2);
  clear(added,14,16,10,32,0,6);
  clear(added,12,18,12,23.5,0,3.8);
  clear(added,14,40,28.35,29.65,0,2.52);
  const partial=src.quads.slice(0,-1);
  assert.equal(queensland(60,src.grid,partial,picture,prepare),partial);
});

test('57 separates the clock from both directions on the sign at 14/15,53',()=>{
  const src=fixture(32,90,95,[],{'14,52,2':280,'15,52,2':281},[[14,52],[15,52]]);
  for (const s of [-1,1]) for (let y=.9375; y<10; y+=2) {
    for (const x of [29.01,30.99]) src.quads.push({c:[x,y,107+s*.98],n:[0,0,s],atlas:0,uv:[[8,8]]});
    src.quads.push({c:[30+s*1.98,y,107],n:[s,0,0],atlas:0,uv:[[8,8]]});
  }
  const {result,added}=build(57,src);
  assert.ok(src.quads.every(q=>!result.includes(q)));
  clear(added,25,35,106.4,110,0,4);
  clear(added,25,35,102,104,0,4);
  for (const x of [26,32]) clear(added,x,x+2,104,107,0,3);
  assert.equal(added.filter(q=>q.n[2]===1 && q.c[2]===106.31).length,2);
  const partial=src.quads.slice(1);
  assert.deepEqual(queensland(57,src.grid,partial,picture,prepare),partial);
});

test('57 fits the willows inside their planters and keeps Prickett’s route clear',()=>{
  const walls=[], tiles={}, old=[];
  const art=(x,y,z,n)=>old.push({c:[x,y,z],n,atlas:0,uv:[[8,8]]});
  for (const x of [22,38]) {
    for (const z of [60,61]) for (const i of [-1,0]) {
      tiles[[x/2+i,z,2]]=284+i+8*(z-60);
      walls.push([x/2+i,z]);
    }
    tiles[[x/2+1,60,2]]=285;
    for (const s of [-1,1]) for (const y of [1,3,5,7,9]) {
      for (const i of [-1,0,1]) if (y>1 || i!==-s)
        art(x-1+i*1.99,y,123+s*.98,[0,0,s]);
      if (y>1 || s===1) art(x-1+s*2.98,y,123,[s,0,0]);
      if (y===9) continue;
      art(x+3,y,121+s*.98,[0,0,s]);
      art(x+3+s*.98,y,121,[s,0,0]);
    }
  }
  const src=fixture(32,90,95,[],tiles,walls);
  src.quads.push(...old);
  const {result,added}=build(57,src);
  assert.ok(old.every(q=>!result.includes(q)));
  clear(added,24,36,118,126,0,3);
  clear(added,32,56,108,110,0,4);
  const missed=queensland(57,{...src.grid,anyPassable:()=>true},[...old],picture,prepare);
  assert.deepEqual(missed,old);
});

test('165 replaces the four floating tower sides within the original footings',()=>{
  const walls=[], tiles={'19,4,0':3728}, old=[];
  for (const x of [29,49]) for (const z of [35,49]) {
    const col=(x-1)/2, row=(z-1)/2;
    walls.push([col,row]);
    tiles[[col,row,2]]=961;
    for (const y of [1,3,5,7,9]) for (const s of [-1,1]) {
      for (const offset of [-1.99,0,1.99])
        old.push({c:[x+offset,y,z+.98*s],n:[0,0,s],atlas:0,uv:[[8,8]]});
      old.push({c:[x+2.98*s,y,z],n:[s,0,0],atlas:0,uv:[[8,8]]});
    }
  }
  const src=fixture(39,35,96,[[15,20,5],[2,11,9],[37,5,4],[39,0,9],[13,4,15]],tiles,walls);
  src.quads.push(...old);
  const {result,added}=build(165,src);
  assert.ok(old.every(q=>!result.includes(q)));
  clear(added,30,48,8,66,0,2.7);
  clear(added,38,40,6,9,0,4);
  clear(added,12,18,12,18,4,8);
  clear(added,60,66,12,18,4,8);
  const partial=src.quads.slice(0,-1);
  assert.equal(queensland(165,src.grid,partial,picture,prepare),partial);
});

test('167 leaves room for the jump of event 73 and both backstage exits',()=>{
  const src=fixture(35,40,96,[[9,11,12],[9,7,12],[6,1,29],[7,0,25]],
    {'17,11,2':767,'17,8,1':3440});
  const {added}=build(167,src);
  clear(added,32,38,12,25,1.2,6);
  clear(added,10,14,10,18,0,5);
  clear(added,6,64,24.3,74,0,3);
  clear(added,62,64,12,14,1.2,4.2);
});

test('174 protects both ramps, the flame and the chest when dressing the stage',()=>{
  const src=fixture(25,22,1,[[23,11,32],[24,11,33],[24,1,33],[23,1,32]],{'12,7,2':336});
  src.grid.map.parallax_name='yukaparallaxes_14';
  const {added}=build(174,src);
  for (const x of [14,32]) clear(added,x,x+4,10,21,0,4);
  clear(added,24,26,17,40,0,4);
  clear(added,22,28,10,14,1.2,5);
});

test('57 grounds the rides without closing the approach to the hidden passage',()=>{
  const walls=[], tiles={}, old=[];
  const front=[0,0,1], side=[1,0,0];
  const art=(x,y,z,n)=>old.push({c:[x,y,z],n,atlas:0,uv:[[8,8]]});
  for (const [x,z,id,h] of [[21,79,619,8],[35,73,556,3],[45,71,535,3],[39,81,532,3],[49,79,529,3]]) {
    const col=(x-1)/2, row=(z-1)/2;
    tiles[[col,row,2]]=id;
    walls.push([col,row]);
    for (let j=0; j<h; j++) {
      const width=h===8?7:3, y=2*j+1;
      for (let i=1-width; i<width; i+=2) {
        if (z>=79 && x!==21) {
          art(x+i,y,z,front);
          art(x,y,z-i,side);
        } else {
          art(x+i,y,z+.98,front);
          art(x+i,y,z-.98,[0,0,-1]);
        }
      }
      if (z<79 || x===21) for (const s of [-1,1]) art(x+s*(width-.02),y,z,[s,0,0]);
    }
  }
  const src=fixture(32,90,95,[],tiles,walls);
  src.quads.push(...old);
  const {result,added}=build(57,src);
  assert.ok(old.every(q=>!result.includes(q)));
  clear(added,28,32,68,85,0,4);
  clear(added,32,42,74,78,0,3);
  clear(added,34,44,82.4,86,0,3);
  const partial=src.quads.slice(1);
  assert.deepEqual(queensland(57,src.grid,partial,picture,prepare),partial);
});

test('276 leaves the ghost, return and door events free beside the coffins',()=>{
  const walls=[], tiles={'16,5,1':4324}, old=[];
  for (const [cx,cz] of [[10,5],[8,7],[10,11],[8,12]]) {
    for (let i=0; i<2; i++) for (let j=0; j<2; j++) {
      walls.push([cx+i,cz+j]);
      tiles[[cx+i,cz+j,2]]=970+i+8*j;
      const x=2*(cx+i)+1, z=2*cz+(j?2.844:1.125);
      old.push({c:[x,.9,z],n:[0,1,0],atlas:0,uv:[[8,8]]},
        {c:[x,.45,z],n:[0,0,j?1:-1],atlas:0,uv:[[8,8]]});
      if ((cx===10 || i===1) && !(cz===12 && j===0) && !(cz===11 && i===0 && j===1)) old.push({c:[x,.45,z],n:[i?1:-1,0,0],atlas:0,uv:[[8,8]]});
    }
  }
  for (const [z,id] of [[5,621],[6,629],[7,637],[10,662],[11,670],[12,678],[13,662],[14,670],[15,678]]) {
    tiles[[21,z,2]]=id;
    if (![6,10,13].includes(z)) walls.push([21,z]);
  }
  const src=fixture(30,20,41,[[29,1,10],[31,3,10],[33,5,10],[43,0,13]],tiles,walls);
  for (const z of [11,15,25,31]) crossed(src,43,z,z<20?[1]:[1,3,5]);
  old.push(...src.quads.splice(4));
  src.quads.push(...old);
  const {result,added}=build(276,src);
  assert.ok(old.every(q=>!result.includes(q)));
  clear(added,32,34,10,19,0,3.8);
  clear(added,28,32,14,40,0,3);
  clear(added,34,41.9,18,26,0,3);
  clear(added,42,43.6,12,14,.21,3);
  for (const z of [20,26]) clear(added,42,44,z,z+2,0,3);
});

test('277 and 279 keep the scripted turns, transfers and mirror clear',()=>{
  for (const id of [277,279]) {
    const src=fixture(120,35,50,[[115,1,52],[115,3,52]],{});
    src.grid.tile=()=>2768;
    const {added}=build(id,src);
    const hallway=(x0,x1,z0,z1)=>clear(added,2*x0+.35,2*x1+1.65,2*z0+.35,2*z1+1.65,0,2.52);
    if (id===277) {
      hallway(109,109,23,33);
      hallway(101,109,23,23);
      hallway(101,101,14,23);
      hallway(101,109,14,14);
      hallway(109,109,7,14);
      hallway(81,109,7,7);
      hallway(81,81,7,26);
      hallway(6,81,26,26);
      hallway(6,6,26,34);
    } else {
      hallway(0,119,26,26);
      clear(added,58,60,50,54,0,3.75);
    }
    const partial=src.quads.slice(1);
    assert.equal(queensland(id,src.grid,partial,picture,prepare),partial);
  }
});

function crossed(src,x,z,heights) {
  for (const y of heights) for (const n of [[0,0,1],[1,0,0]])
    src.quads.push({c:[x,y,z],n,atlas:0,uv:[[8,8]]});
}

test('168 keeps the two pairs of transfer cells and the route past the statues open',()=>{
  const src=fixture(50,50,96,[[75,3,16],[45,1,16],[45,0,19]],
    {'28,7,2':141,'38,7,2':141},[[27,8],[30,8]]);
  for (const x of [55,61]) crossed(src,x,17,[1,3]);
  const {added}=build(168,src);
  for (const x of [56,76]) clear(added,x,x+4,10,19,0,3.4);
  clear(added,14.4,17.6,20,100,0,3.5);
  clear(added,12,92,18.3,21.5,0,3.5);
});

test('169 lifts the tea table within its six closed cells and keeps both approaches to Prickett',()=>{
  const tiles={'10,14,2':293}, walls=[];
  for (const x of [9,10,11]) for (const z of [14,15]) walls.push([x,z]);
  const src=fixture(21,20,97,[[21,-4,29],[21,-4,31],[21,-4,27],[17,-4,27]],tiles,walls);
  crossed(src,21,29,[-3]);
  crossed(src,25,25,[-3,-1]);
  const {added}=build(169,src);
  clear(added,15,24,26,28,-4,-1);
  clear(added,16,18,26,34,-4,-1);
  clear(added,24,26,26,34,-4,-1);
  clear(added,26,30,22,26,-4,-1.3);
});

test('170 keeps the flame, five-step approach and actors below the throne clear',()=>{
  const src=fixture(41,30,97,[[39,1,30],[39,0,31],[41,3,30]],
    {'19,14,2':182,'19,15,2':190},[[18,15],[20,15],[19,25],[21,25]]);
  for (const x of [37,41]) crossed(src,x,31,[1,3]);
  for (const x of [39,43]) crossed(src,x,51,[2,4]);
  const {added}=build(170,src);
  clear(added,40,42,32,60,0,4);
  clear(added,32,50,32,48,0,3);
  clear(added,38,40,30.4,34,0,3);
});

test('173 frames the bear and 274 leaves the six scripted moves to the audience free',()=>{
  for (const id of [173,274]) {
    const src=fixture(26,22,1,[[24,1,31],[23,11,26],[24,11,31],[25,9,14]],
      {'11,13,2':336,'13,13,2':336});
    src.grid.map.parallax_name='yukaparallaxes_'+(id===173?11:15);
    const {added}=build(id,src);
    clear(added,24.3,25.7,14,34,0,3);
    clear(added,24,32,20,22,0,3);
    if (id===173) clear(added,21,30,14,16,0,9.3);
  }
});

test('177 leaves an uninterrupted line for the chase of event 2',()=>{
  const src=fixture(25,80,95,[[24,1,145],[25,1,4],[21,4,3],[24,3,145]],{'12,63,0':1537});
  const {added}=build(177,src);
  clear(added,24.3,25.7,4,160,0,3.5);
});

test('260 and 275 keep both moat crossings and the paths under the rides free',()=>{
  for (const id of [260,275]) {
    const east=id===260, tiles={}, walls=[];
    const src=fixture(east?25:40,east?35:25,94,
      east?[[1,0,17],[12,1,11]]:[[70,1,13]],tiles,walls);
    for (const x of east?[7]:[73,75,77]) for (const z of east?[15]:[15,21]) {
      tiles[[(x-1)/2,(z-1)/2,2]]=east?46:16;
      walls.push([(x-1)/2,(z-1)/2]);
      crossed(src,x,z,[.938,2.938]);
    }
    const cx=east?24:11, z=east?19:43, width=east?8:7, old=[];
    const art=(x,y,d,n)=>old.push({c:[x,y,d],n,atlas:0,uv:[[8,8]]});
    for (let j=0; j<(east?10:11); j++) for (let i=0; i<width; i++) {
      if (east ? i<3 && j<2 : i===6 && j===4) continue;
      const y=2*j+1, dx=2*i+1-width;
      for (const s of [-1,1]) art(cx+s*dx,y,z+s*.98,[0,0,s]);
      if (i===0 || i===width-1) {
        const s=i===0?-1:1;
        art(cx+s*(width-.02),y,z,[s,0,0]);
      }
    }
    function row(y,x0,x1,id) {
      for (let x=x0; x<=x1; x++) {
        tiles[[x,y,2]]=id+x-x0;
        walls.push([x,y]);
      }
    }
    if (east) {
      row(7,8,15,872);
      row(8,11,12,883);
      row(9,11,12,891);
    } else for (let i=0; i<3; i++) row(18+i,4,6,987+8*i);
    src.quads.push(...old);
    const {result,added}=build(id,src);
    assert.ok(old.every(q=>!result.includes(q)));
    clear(added,east?0:68,east?12:80,16,20,0,3);
    if (east) {
      clear(added,16,22,16,22,0,3);
      clear(added,26,32,16,22,0,3);
      clear(added,20,28,20,24,0,3);
    } else {
      clear(added,4,8,30,46,0,2.7);
      clear(added,14,18,30,46,0,2.7);
      clear(added,4,18,42,46,0,2.7);
    }
  }
});

test('260 rejoins the low centre tiles over both approaches to the cinema',()=>{
  const tiles={'3,7,2':46};
  const src=fixture(25,35,94,[[1,0,17],[12,1,11]],tiles,[[3,7],[12,18],[15,18]]);
  crossed(src,7,15,[.938,2.938]);
  for (let i=0; i<4; i++) {
    for (let j=0; j<3; j++) tiles[[12+i,16+j,2]]=224+i+8*j;
    const x=25+2*i;
    if (i===0 || i===3) crossed(src,x,37,[1,3,5]);
    else for (const s of [-1,1]) src.quads.push({c:[x,1,33+s*.05],n:[0,0,s],atlas:0,uv:[[8,8]]});
  }
  const {result,added}=build(260,src);
  assert.ok(src.quads.slice(2).every(q=>!result.includes(q)));
  clear(added,26,30,28,46,0,3.8);
  assert.equal(added.filter(q=>q.n[2]===1 && q.c[2]===37 && !q.lampGain).length,8);
});

test('260 puts the cinema door on the south side, leaving event 13 and the note clear',()=>{
  const walls=[[3,7]], tiles={'3,7,2':46};
  const src=fixture(25,35,94,[[1,0,17],[12,1,11]],tiles,walls);
  crossed(src,7,15,[.938,2.938]);
  for (let x=16; x<=20; x++) for (let z=21; z<=24; z++) {
    tiles[[x,z,2]]=656+x-16+8*(z-21);
    if (x!==18 || z!==24) walls.push([x,z]);
  }
  for (let y=1; y<12; y+=2) for (const s of [-1,1]) {
    for (const dx of [-3.99,-2,0,2,3.99])
      src.quads.push({c:[37+dx,y,49+s*.98],n:[0,0,s],atlas:0,uv:[[8,8]]});
    src.quads.push({c:[37+s*4.98,y,49],n:[s,0,0],atlas:0,uv:[[8,8]]});
  }
  const {result,added}=build(260,src);
  assert.ok(src.quads.slice(6).every(q=>!result.includes(q)));
  clear(added,36.25,37.75,48,51,0,3.75);
  clear(added,38,40,50,52,0,3);
  clear(added,30,44,38,42,0,3);
  clear(added,30,32,42,52,0,3);
  clear(added,42,44,42,52,0,3);
});
