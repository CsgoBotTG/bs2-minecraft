import assert from 'node:assert/strict';
import { test } from 'node:test';
import { nursery, nurseryCores } from '../lib/nursery.mjs';

const barrier = (x,z) => z===11 && x>=5 && x<=10 || x===10 && z>=12 && z<=16;
const bed = (x,z) => x===7 && z>=13 && z<=15;
const grid = {
  w:25,h:20,map:{tileset_id:99},
  tile(x,z,layer) {
    if (layer===2) return bed(x,z) ? 768+8*(z-13) : x===6 && z===10 ? 275 : 0;
    if (z===11) return [3003,2993,2993,2993,2993,2997][x-5];
    if (barrier(x,z)) return z===16 ? 3004 : 2992;
    return 3200;
  },
  anyPassable:(x,z)=>!barrier(x,z) && !(x===7 && z===14),
};
const prepare = q=>{
  q.c=[0,1,2].map(i=>q.p.reduce((sum,v)=>sum+v[i],0)/4);
  return q;
};
const picture=(base,right,up,n,w,h,[l,t,r,b],atlas)=>{
  const at=(s,v)=>base.map((a,i)=>a+s*w*right[i]+v*h*up[i]);
  return { p:[at(-.5,1),at(-.5,0),at(.5,0),at(.5,1)],
    n,uv:[[l,t],[l,b],[r,b],[r,t]],atlas,solid:false };
};
const tile=(x,y,z,n=[0,1,0],u=0)=>{
  const right=n[1] ? [1,0,0] : [n[2],0,-n[0]];
  const up=n[1] ? [0,0,-1] : [0,1,0];
  const base=[x,y-up[1],z-up[2]];
  return prepare({...picture(base,right,up,n,2,2,[u,0,u+32,32],0),solid:true});
};

const walls=[1,3,5].flatMap(y=>[tile(10,y,25,[1,0,0]),tile(19,y,34,[0,0,-1])]);
const room=[...walls,tile(13,1,20,[0,0,-1]),tile(13,3,20,[0,0,-1]),
  tile(17,0,27),tile(17,0,29),tile(25,0,29),tile(25,0,13)];
const source=[...room,tile(17,2,23),tile(21,12,25),tile(22,9,25,[1,0,0]),
  tile(15,0,27,undefined,48),tile(15,0,29),tile(15,0,31),
  {...tile(15,.9,29,undefined,96),solid:false},{...tile(15,.9,30.28125,undefined,144),solid:false}];
const before=structuredClone(source);
const scene=nursery(grid,source,picture,prepare);
const added=scene.filter(q=>!source.includes(q));
const centre=(q)=>[Math.floor(q.c[0]/2),Math.floor(q.c[2]/2)];

test('172 keeps other wall layouts, incomplete art and altered routes unchanged',()=>{
  for (const change of [{h:21},{map:{tileset_id:8}},{anyPassable:()=>true},{tile:()=>0}]) {
    const other={...grid,...change};
    assert.equal(nursery(other,source,picture,prepare),source);
    nurseryCores(other,()=>assert.fail('wrong layout'));
  }
  const short=source.slice(0,-1);
  assert.equal(nursery(grid,short,picture,prepare),short);
  nurseryCores(grid,()=>assert.fail('original tower'),[],()=>true);
  assert.deepEqual(source,before);
});

test('bed and railings affect only their original cells and keep S14 tile events clear',()=>{
  assert.deepEqual(scene.filter(q=>source.includes(q)),room);
  assert.equal(added.filter(q=>q.solid).length,14);
  for (const q of added) {
    assert.ok(q.solid ? q.c[1]===0 : q.detail && q.decal);
    assert.ok(q.p.flat().every(Number.isFinite) && Math.hypot(...q.n)>1e-8);
    assert.ok(q.uv.every(([u,v])=>u%48<=32 && v>=0 && v<=32));
    for (const [x,y,z] of q.p) {
      const col=Math.floor((x+(q.c[0]-x)*1e-5)/2);
      const row=Math.floor((z+(q.c[2]-z)*1e-5)/2);
      assert.ok(bed(col,row) || barrier(col,row),`overhang at ${x},${y},${z}`);
      assert.ok(y>=-1e-7 && y<=6);
    }
  }
});

test('from 12,14 the player can see through the east bars to the pillow, blanket and footboard',()=>{
  const front=added.filter(q=>q.n[0]>0 && q.c[0]>20 && q.c[2]>24 && q.c[2]<33);
  const hits=(q,z,y)=>[z,y].every((v,i)=>Math.min(...q.p.map(p=>p[2-i]))<=v &&
    Math.max(...q.p.map(p=>p[2-i]))>=v);
  assert.ok(front.some(q=>hits(q,29,2.61)));
  for (const h of [1,1.3,1.6,1.9]) assert.ok(front.every(q=>!hits(q,29,h)));
  const north=added.filter(q=>q.n[2]<0 && q.c[2]>=22 && q.c[2]<24 &&
    Math.min(...q.p.map(p=>p[1]))<=1.6 && Math.max(...q.p.map(p=>p[1]))>=1.6);
  assert.ok(north.length>=12);
  assert.ok(north.every(q=>q.p.every(p=>p[0]<14.8) || q.p.every(p=>p[0]>15.2)));
  const model=added.filter(q=>!q.solid && bed(...centre(q)));
  for (const u of [48,96,144]) assert.ok(model.some(q=>q.uv[0][0]>=u && q.uv[0][0]<u+32));
  assert.ok(model.some(q=>q.c[1]>2.3 && q.c[2]<27.3));
  assert.ok(model.some(q=>q.c[1]>1.65 && q.c[0]<14.8 && q.c[2]>27.5));
  assert.ok(model.some(q=>q.n[1]>0 && q.c[1]>1 && q.c[2]>28.5 && q.c[2]<30));
  assert.ok(model.some(q=>q.n[2]>0 && q.c[2]>30.3));
});

test('the carpet under the bed fills the exact six hidden floor faces without a seam',()=>{
  const floor=added.filter(q=>!q.solid && q.n[1]===1 && bed(...centre(q)) && q.c[1]<.05);
  assert.equal(floor.length,2);
  assert.deepEqual(floor.map(q=>q.p.map(p=>p[2])),[[28,30,30,28],[30,31,31,30]]);
  assert.ok(floor.every(q=>q.p.every(([x,y])=>y===0 && (x===14 || x===16))));
  assert.deepEqual(floor[1].uv,[[0,0],[0,16],[32,16],[32,0]]);
});

test('all eleven blocked squares have three blocks of collision and the old mattress remains one high',()=>{
  const runs=new Map();
  const fill=(x,z,w,d,b,t)=>{
    assert.equal(b,0);
    for (let i=x;i<x+w;i++) for (let j=z;j<z+d;j++) runs.set([i,j].join(),t);
  };
  const solid=(x,y,z)=>y<runs.get([x,z].join());
  const free=[{o:[20,1,23],p:[[0,.5,0]]},{o:[15,0,29],p:[[0,.5,0]]}];
  nurseryCores(grid,fill,free,solid);
  assert.equal(runs.size,44+6);
  for (let z=0;z<40;z++) for (let x=0;x<50;x++) {
    const height=barrier(x>>1,z>>1) ? 3 : x>=14 && x<16 && z>=28 && z<31 ? 1 : 0;
    assert.equal(runs.get([x,z].join()) ?? 0,height);
  }
  assert.deepEqual(free[0],{o:[20,2,23],p:[[0,-.5,0]]});
  assert.deepEqual(free[1],{o:[15,0,29],p:[[0,.5,0]]});
});
