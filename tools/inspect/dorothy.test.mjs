import assert from 'node:assert/strict';
import { test } from 'node:test';
import { dorothyFence, dorothyCores } from '../lib/dorothy.mjs';

const rows = new Map([
  [20,[432,441,0,441,...Array(12).fill(0),434]],
  [27,[448,449,464,449,449,466,0,484,449,449,465,449,449,464,449,449,450]],
  [28,[456,...Array(4).fill(457),474,475,476,...Array(8).fill(457),458]],
]);
const grid = {
  w:35, h:43, map:{tileset_id:8},
  tile(x,z,layer) {
    if (layer!==2) return 0;
    if (x===14 && z===18) return 9;
    if (rows.has(z)) return rows.get(z)[x-11] ?? 0;
    if (z>20 && z<27) return x===11 ? 440 : x===27 ? 442 : 0;
    return 0;
  },
  anyPassable(x,z) {
    if (z===20) return ![11,12,14,27].includes(x);
    if (z===28) return x===17 || x<11 || x>27;
    return z<21 || z>27 || (x!==11 && x!==27);
  },
};

const prepare = q => {
  q.c = [0,1,2].map(i=>q.p.reduce((sum,v)=>sum+v[i],0)/4);
  return q;
};
const picture = (base,right,up,n,w,h,[l,t,r,b],atlas) => {
  const at=(s,v)=>base.map((a,i)=>a+s*w*right[i]+v*h*up[i]);
  return { p:[at(-.5,1),at(-.5,0),at(.5,0),at(.5,1)],
    n,uv:[[l,t],[l,b],[r,b],[r,t]],atlas,solid:false };
};
const tile=(x,y,z,n=[0,0,1],u=0)=>{
  const right=n[1] ? [1,0,0] : [n[2],0,-n[0]];
  const up=n[1] ? [0,0,-1] : [0,1,0];
  const base=[x,y-up[1],z-up[2]];
  return prepare({...picture(base,right,up,n,2,2,[u,0,u+32,32],0),solid:true});
};
const floor=[0,1,0], east=[1,0,0], south=[0,0,1];
const deck=tile(39,0,53,floor), plaster=tile(54,3,39,east), stairs=tile(35,0,57,floor);
const input=[
  deck,stairs,plaster,tile(23,0,39,floor),tile(53,1,52),
  tile(21,1,40,[0,0,-1]),tile(21,1,46),...[42,46,50,54,58].map(z=>tile(57,1,z)),
  tile(25,1,58),tile(25,3,58),tile(37,3,58,south,48),
  tile(27,3,58,south,96),tile(43,3,58,south,144),
  tile(23,12,43,floor),tile(55,12,51,floor),tile(25,4,57,floor),
  ...[south,east].map(n=>({...tile(29,5,41,n,192),solid:false,both:true})),
];
const scene=dorothyFence(grid,input,picture,prepare);
const added=scene.filter(q=>!input.includes(q));

test('20 retains the existing scene on another tileset, altered passage or missing donor',()=>{
  for (const change of [{w:34},{map:{tileset_id:9}},{anyPassable:()=>true},{tile:()=>0}]) {
    const other={...grid,...change};
    assert.equal(dorothyFence(other,input,picture,prepare),input);
    dorothyCores(other,()=>assert.fail('unexpected collision'));
  }
  const partial=input.filter(q=>q!==plaster);
  assert.equal(dorothyFence(grid,partial,picture,prepare),partial);
  dorothyCores(grid,()=>assert.fail('original tower still present'),[],()=>true);
});

test('both gates retain the full original width and only the 34 blocked cells are remodelled',()=>{
  for (const q of [deck,stairs,plaster]) assert.ok(scene.includes(q));
  assert.equal(added.filter(q=>q.solid).length,34);
  assert.ok(added.filter(q=>q.solid).every(q=>q.c[1]===0));
  for (const q of added) {
    assert.ok(q.solid || q.detail && q.decal && !q.both);
    assert.ok(q.p.flat().every(Number.isFinite) && Math.hypot(...q.n)>.99);
    assert.ok(q.uv.every(([u,v])=>u%48<=32 && v>=0 && v<=32));
    for (const [x,y,z] of q.p) {
      // Nudge shared corners into their own bay before looking up the cell.
      const col=Math.floor((x+(q.c[0]-x)*1e-5)/2);
      const row=Math.floor((z+(q.c[2]-z)*1e-5)/2);
      assert.ok(!grid.anyPassable(col,row),`overhang at ${x},${y},${z}`);
      assert.ok(y>=-1e-7 && y<=12);
    }
  }
});

test('front rail is open between balusters, with its postbox, three planters and the rear emblem',()=>{
  for (const [x,u] of [[37,48],[27,96],[43,144],[49,96]]) {
    assert.ok(added.some(q=>q.c[0]===x && q.c[2]>57.89 && q.n[2]===1 &&
      q.uv[0][0]>=u && q.uv[0][0]<u+32));
  }
  for (const dir of [-1,1]) assert.ok(added.some(q=>q.n[2]===dir && q.c[0]===29 &&
    q.c[1]>4 && q.uv[0][0]===192));
  const open=added.filter(q=>q.n[2]>0 && q.c[2]>56 &&
    Math.min(...q.p.map(p=>p[1]))<1.6 && Math.max(...q.p.map(p=>p[1]))>1.6);
  assert.ok(open.length>25);
  assert.ok(open.every(q=>Math.max(...q.p.map(p=>p[0]))-Math.min(...q.p.map(p=>p[0]))<.6));
});

test('three-block collision remains on the original footprint and buried faces retain world positions',()=>{
  const occupied=new Set();
  const fill=(x,z,w,d,b,t)=>{
    assert.deepEqual([w,d,b,t],[2,2,0,3]);
    for (let i=x;i<x+w;i++) for (let j=z;j<z+d;j++) {
      assert.equal(grid.anyPassable(i>>1,j>>1),false);
      for (let y=b;y<t;y++) occupied.add([i,y,j].join());
    }
  };
  const solid=(...xyz)=>occupied.has(xyz.join());
  const free=[{o:[23,0,56],p:[[0,.1,0]]},{o:[35,0,57],p:[[0,1,0]]}];
  dorothyCores(grid,fill,free,solid);
  assert.equal(occupied.size,34*4*3);
  assert.deepEqual(free[0],{o:[23,2,56],p:[[0,-1.9,0]]});
  assert.deepEqual(free[1],{o:[35,0,57],p:[[0,1,0]]});
});
