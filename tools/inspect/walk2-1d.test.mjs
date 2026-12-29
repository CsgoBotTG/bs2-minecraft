import { test } from 'node:test';
import assert from 'node:assert/strict';
import { lunarSurface } from '../lib/lunar.mjs';
import { oxward } from '../lib/oxward.mjs';
import { ward } from '../lib/art/ward.mjs';

test('17 rock courses share UVs around corners and across levels without moving the patrol floor',()=>{
  const grid={w:20,h:20,tile:()=>264,anyPassable:(_,z)=>z>=6};
  const faces=lunarSurface(grid,{width:700,height:550});
  const seams=new Map();
  let tops=0;
  for (const q of faces.filter(f=>f.solid)) {
    if (q.n[1]===1) tops++;
    const [[a,b],[c,d],,[e,f]]=q.uv;
    assert.ok(Math.abs((c-a)*(f-b)-(d-b)*(e-a))>1);
    q.p.forEach(([x,y,z],i)=>{
      const [u,v]=q.uv[i], key=[x,y,z].join();
      assert.ok(u>=0 && v>=0 && u<=700 && v<=550);
      if (seams.has(key)) assert.deepEqual([u,v],seams.get(key));
      seams.set(key,[u,v]);
      if (z>12) {
        assert.equal(y,0);
        assert.deepEqual([u,v],[30+x*16,550-12*(z-12)]);
      }
    });
  }
  assert.equal(tops,400);
  assert.deepEqual(seams.get('20,0,12'),[350,550]);
});

function court(id,{missing=false,open=false,floor=true,shift=false}={}) {
  const pillar=id===931, x=pillar?18:7, z=pillar?51:71;
  const grid={w:55,h:90,map:{tileset_id:82},anyPassable:()=>open,
    tile:(i,j,k)=>i===x && k===2 ? j===z?id:j===z-1?923:0 : 0};
  const X=2*x+1,Z=2*z+1;
  const quads=floor?[{solid:true,atlas:0,n:[0,1,0],c:[X,0,Z],
    p:[[X-1,0,Z-1],[X-1,0,Z+1],[X+1,0,Z+1],[X+1,0,Z-1]]}]:[];
  for (const y of pillar?[1,3]:[1]) for (const n of [[0,0,1],[1,0,0]]) {
    const u=shift?n[0]:0;
    quads.push({standee:true,both:true,atlas:0,n,ss:4,tt:4,c:[X,y,Z],
      uv:[[u,0],[u,32],[32,32],[32,0]]});
  }
  if (missing) quads.pop();
  oxward(9,grid,quads,null,q=>q);
  return quads;
}

for (const id of [894,895,931]) test('9 court tile '+id+' requires complete art and support',()=>{
  for (const change of [{missing:true},{open:true},{floor:false},{shift:true}])
    assert.ok(court(id,change).every(q=>!q.used && !q.detail));
  const quads=court(id);
  assert.ok(quads.filter(q=>q.standee).every(q=>q.used && q.decal));
  const drawn=quads.filter(q=>q.detail);
  assert.ok(drawn.length && drawn.length<50);
  const [X,,Z]=quads[0].c;
  for (const q of drawn) {
    assert.ok(!q.solid && q.decal && !q.both);
    assert.ok(q.p.every(([x,y,z])=>Math.abs(X-x)<1 && Math.abs(Z-z)<1 && y>=0 && y<=(id===931?4:2)));
  }
  assert.equal(Math.min(...drawn.flatMap(q=>q.p.map(p=>p[1]))),0);
});

test('17 raised edges taper into the floor without entering patrol lanes or the landing',()=>{
  const grid={w:20,h:20,tile:()=>264,anyPassable:(_,z)=>z>=6};
  const faces=lunarSurface(grid,{width:700,height:550}).filter(q=>q.detail);
  const joins=new Map();
  assert.ok(faces.length && faces.length<=40);
  for (const q of faces) {
    assert.ok(!q.solid && q.decal && !q.both);
    assert.ok(Math.hypot(...q.n)>0);
    q.p.forEach(([x,y,z],i)=>{
      assert.ok(x>=0 && x<=40 && z>=12.24 && z<=40 && y>=0 && y<1.6);
      assert.ok(x<=.6 || x>=39.4 || z>=39.4);
      const key=[x,y,z].join();
      if (joins.has(key)) assert.deepEqual(q.uv[i],joins.get(key));
      joins.set(key,q.uv[i]);
      const [u,v]=q.uv[i];
      assert.ok(u>=0 && v>=0 && u<=700 && v<=550);
      if (!y) assert.deepEqual([u,v],[30+16*x,550-12*(z-12)]);
    });
  }
});

test('17 the scree shares its toe with the floor and dips above e6',()=>{
  const grid={w:20,h:20,tile:()=>264,anyPassable:(_,z)=>z>=6};
  const faces=lunarSurface(grid,{width:700,height:550});
  for (const q of faces) q.c=[0,1,2].map(i=>q.p.reduce((s,p)=>s+p[i],0)/4);
  const first=faces.length;
  const scree=ward(17,grid,faces,null,q=>q).slice(first);
  const vertices=new Map(), crest=new Map(), toe=new Set();
  for (const q of scree) q.p.forEach(([x,y,z],i)=>{
    const key=[x,y,z].join();
    if (vertices.has(key)) assert.deepEqual(q.uv[i],vertices.get(key));
    vertices.set(key,q.uv[i]);
    if (z===0) crest.set(x,y);
    if (y===0) {
      assert.deepEqual(q.uv[i],[30+16*x,550-12*(z-12)]);
      toe.add(x);
    }
  });
  assert.equal(toe.size,21);
  assert.ok(Math.max(crest.get(20),crest.get(22))<Math.min(crest.get(18),crest.get(24)));
});
