import { test } from 'node:test';
import assert from 'node:assert/strict';
import { castle } from '../lib/regions/crown/castle.mjs';

function picture(base,right,up,n,w,h,[l,t,r,b],atlas) {
  const corner=(s,v)=>base.map((x,i)=>x+s*w*right[i]+v*h*up[i]);
  return {p:[corner(-.5,1),corner(-.5,0),corner(.5,0),corner(.5,1)], n, atlas, solid:false,
    uv:[[l,t],[l,b],[r,b],[r,t]]};
}
function prepare(q) {
  q.c=[0,1,2].map(i=>q.p.reduce((s,p)=>s+p[i]/4,0));
  return q;
}

function scene(id,tileset,w,h,floor,tiles,anyPassable,materials,free=[]) {
  const grid={w,h,map:{tileset_id:tileset},anyPassable,tile:(x,z,l)=>tiles[[x,z,l]]??0};
  const source=materials.map((c,i)=>({c, solid:true, uv:[[i*48+8,8]], atlas:0}));
  const draw=(g=grid,qs=free)=>castle(id,g,[...structuredClone(source),...qs],picture,prepare);
  if (source.length) assert.deepEqual(castle(id,grid,[...free],picture,prepare),free);
  for (const g of [{...grid,w:w-1},{...grid,anyPassable:()=>false},{...grid,tile:()=>0}])
    assert.deepEqual(draw(g),[...source,...free]);
  const out=draw(), detail=out.filter(q=>q.detail);
  assert.deepEqual(out.filter(q=>q.solid),source);
  assert.ok(detail.length);
  for (const q of detail) {
    assert.ok(q.decal && !q.solid && !q.both && q.atlas===0);
    for (const [x,y,z] of q.p) assert.ok(x>=0 && x<=grid.w*2 && z>=0 && z<=grid.h*2 && y>=floor);
    for (const [u,v] of q.uv) assert.ok(u%48>=8 && u%48<=40 && v>=8 && v<=40);
    const [a,b,c]=q.p, [x,y,z]=b.map((v,i)=>v-a[i]), [u,v,w]=c.map((v,i)=>v-a[i]);
    assert.ok((y*w-z*v)*q.n[0]+(z*u-x*w)*q.n[1]+(x*v-y*u)*q.n[2]>0,'front winding');
  }
  return {out,detail,draw,grid};
}

const panel=(c,n)=>({c,n,atlas:0,uv:[[8,8]]});
const cross=(x,y,z)=>[[0,0,1],[1,0,0]].map(n=>panel([x,y,z],n));
const pair=(x,z,d=0)=>[-1,1].map(s=>panel([x,1,z+s*d],[0,0,s]));

// Also reject a face spanning a route whose vertices all lie outside it.
function clear(detail,lo,hi) {
  for (const q of detail) assert.ok(lo.some((min,i)=>
    q.p.every(p=>p[i]<=min) || q.p.every(p=>p[i]>=hi[i])), 'blocked route at '+q.c);
}

test('35 lifts the roses clear of both guard paths and the two entry triggers',()=>{
  const sprays=[...pair(23,119,.05),...pair(25,119,.05)];
  const legs=[1,3,5].flatMap(y=>[...cross(21,y,123),...cross(27,y-.0625,123)]);
  const other=panel([23,1,117],[0,0,1]);
  const {detail,out,draw}=scene(35,68,60,70,0,{'11,68,0':3216,'11,59,2':393,'12,59,2':394},
    x=>x===11 || x===12,[[22,3,129],[23,5,68]],[...sprays,...legs,other]);
  assert.ok(out.includes(other) && !out.some(q=>sprays.includes(q) || legs.includes(q)));
  assert.ok(detail.some(q=>q.c[1]>5 && q.c[2]===123));
  clear(detail,[20,0,120],[28,3,122]);
  clear(detail,[22.3,0,122],[25.7,3,128]);
  const incomplete=[...sprays,...legs.slice(1)];
  const skipped=draw(undefined,incomplete);
  assert.ok(incomplete.every(q=>skipped.includes(q)));
});

test('36 carries both chains outside the drawbridge and retains the central door',()=>{
  const stacks=[];
  for (const [x,z,height] of [[27,33,3],[19,39,9],[19,43,3],[27,43,9]])
    for (let y=1;y<=height;y+=2) for (const s of [-1,1])
      stacks.push(panel([x,y,z+s*.98],[0,0,s]),panel([x+s*.98,y,z],[s,0,0]));
  const {detail,out}=scene(36,70,25,35,-1,{'11,14,2':894,'11,19,2':41},()=>true,
    [[5,12,1],[1,12,1],[23,10,5],[15,0,17],[23,0,13],[1,4,67]],stacks);
  assert.ok(!out.some(q=>stacks.includes(q)) && detail.some(q=>q.c[1]>24));
  clear(detail,[20,0,28],[26,4,44]);
});

test('134 rebuilds exactly six passable wickets and leaves the hidden exit unmarked',()=>{
  const cells=[[23,17],[15,14],[12,10],[22,8],[16,6],[12,3]];
  const tiles={'32,39,0':3328};
  const wickets=cells.flatMap(([x,z])=>{
    tiles[[x,z,2]]=912;
    return pair(x*2+1,z*2+1);
  });
  const animated={...wickets[0],atlas:1};
  const {out,detail,draw,grid}=scene(134,76,40,40,0,tiles,()=>true,[],[...wickets,animated]);
  assert.ok(out.includes(animated) && !out.some(q=>wickets.includes(q)));
  for (const [i,j] of cells) {
    const x=i*2+1, z=j*2+1;
    assert.ok(detail.some(q=>q.c[0]===x && q.c[2]===z && q.c[1]>2.5));
    clear(detail,[x-.7,0,z-1],[x+.7,2.25,z+1]);
  }
  clear(detail,[13,0,3],[17,8,7]);
  const missing=draw(undefined,wickets.slice(1));
  assert.ok(missing.includes(wickets[1]));
  const blocked=draw({...grid,anyPassable:x=>x!==23});
  assert.ok(blocked.includes(wickets[0]) && blocked.includes(wickets[1]));
});

test('134 reunites the six-sided bower without closing its aisle or the narrow bridge',()=>{
  const walls=[];
  function wall(x,z,lo,hi,n) {
    for (let y=lo;y<=hi;y+=2) walls.push(panel([x,y,z],n));
  }
  for (const [x,z,lo,hi] of [[57,33,1,7],[73,35,1,3],[59,39,1,13],[63,39,1,13],[61,49,.75,22.75]])
    for (const s of [-1,1]) {
      wall(x,z+s*.98,lo,hi,[0,0,s]);
      wall(x+s*.98,z,lo,hi,[s,0,0]);
    }
  for (const [x,lo] of [[65.01,11],[67,11],[69,1],[70.99,9]]) {
    wall(x,49.98,lo,23,[0,0,1]);
    wall(136-x,48.02,lo,23,[0,0,-1]);
  }
  wall(71.98,49,9,23,[1,0,0]);
  wall(64.02,49,11,23,[-1,0,0]);
  for (const x of [63,67]) {
    wall(x,61.98,1,1,[0,0,1]);
    wall(x,56.02,1,3,[0,0,-1]);
    for (const s of [-1,1]) {
      wall(x,65+s*.98,0,2,[0,0,s]);
      for (const [z,lo,hi] of [[57.01,1,3],[59,1,3],[60.99,1,1],[65,0,2]])
        wall(x+s*.98,z,lo,hi,[s,0,0]);
    }
  }
  const water={...panel([63,0,59],[0,1,0]),atlas:1,solid:true};
  const {detail,out,draw}=scene(134,76,40,40,-1,{'32,39,0':3328,'31,28,2':84,
    '33,32,2':102,'28,13,2':256,'34,24,2':350,'36,20,2':353,'36,21,2':361},x=>x===19 || x===32,
    [[57,1,44],[57,3,44]],walls);
  assert.ok(!out.some(q=>walls.includes(q)));
  const east=[1,3].map(y=>panel([73,y,43],[0,0,1]));
  const withWater=draw(undefined,[...walls,...east,water]);
  assert.ok(withWater.includes(water) && !withWater.some(q=>walls.includes(q) || east.includes(q)));
  clear(detail,[62,0,34],[68,5,50]);
  clear(detail,[64,0,56],[66,3,66]);
  assert.ok(detail.some(q=>q.c[1]>10) && detail.some(q=>q.c[2]===61));
  assert.ok(draw(undefined,walls.slice(1)).includes(walls[1]));
});

test('135 leaves the full stair run, occupied seats and S53 shortcut clear',()=>{
  const pillars=[27,33].flatMap(x=>[-11,-9,-7].flatMap(y=>cross(x,y,51)));
  const {detail,out}=scene(135,71,30,35,-12,{'14,19,2':960,'14,24,2':976,'13,25,2':251,
    '16,25,2':251},(x,z)=>z!==25 || (x!==13 && x!==16),
    [[25,8,11],[1,1,36],[3,12,11],[1,-4,59],[11,12,5],[3,12,13]],pillars);
  assert.ok(!out.some(q=>pillars.includes(q)));
  clear(detail,[28.4,-12,38],[31.6,2.5,50]);
  clear(detail,[28.4,-12,50],[31.6,-9,70]);
  clear(detail,[16,0,22],[46,4,28]);
  clear(detail,[28,0,10],[34,12,20]);
});

test('137 keeps the audience aisle, Lorina and the family portrait unobstructed',()=>{
  const {detail}=scene(137,73,21,33,0,{'10,12,2':217,'10,17,2':984},()=>true,
    [[18,3,31],[17,4,29],[11,1,28],[21,12,21],[11,0,37]]);
  clear(detail,[18,0,26],[24,4,66]);
  clear(detail,[18,8,22],[24,12,26]);
  assert.ok(detail.some(q=>q.lit) && detail.some(q=>q.c[0]===21 && q.c[1]>10));
});

test('142 leaves the entire axe sweep clear between the abutments',()=>{
  const {detail}=scene(142,77,25,55,-12,{'11,8,2':491,'13,50,2':509},x=>x===12,
    [[6,-9,17],[7,-3,16],[25,0,17],[13,0,11],[25,0,1],[25,0,101]]);
  clear(detail,[10,0,16],[40,8,102]);
  for (const z of [20,38,56,74,92])
    assert.ok(detail.some(q=>q.c[0]===25 && q.c[2]===z && q.c[1]>16));
});

test('143 preserves the runner and both faces of the flame curtain',()=>{
  const {detail}=scene(143,73,40,25,0,{'32,20,2':986,'12,6,0':1622},()=>true,
    [[1,8,1],[2,1,17],[21,8,29],[21,12,5],[23,0,27],[21,12,3]]);
  clear(detail,[20,0,12],[30,3,16]);
  clear(detail,[61,0,26],[69,2.4,42]);
  clear(detail,[64,0,42],[66,3,50]);
});
