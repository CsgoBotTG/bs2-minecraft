import { test } from 'node:test';
import assert from 'node:assert/strict';
import { duchess } from '../lib/regions/crown/duchess.mjs';

function prepare(q) {
  q.c=[0,1,2].map(i=>q.p.reduce((s,p)=>s+p[i],0)/4);
  return q;
}
for (const id of [19,81]) {
  test('basement '+id+' restores the last plank without changing the event wall',()=>{
    const grid={w:37,h:20,map:{tileset_id:45},anyPassable:(x,y)=>x===23 && y>=9,
      tile:(x,y,k)=>x===23 && y>=9 && k===2 ? 358 : 0};
    const plank=prepare({p:[[46,2,20],[46,0,20],[48,0,20],[48,2,20]],n:[0,0,1],atlas:0,solid:false});
    const floor={solid:true,c:[47,0,21],atlas:0,n:[0,1,0]};
    const wall={solid:true,c:[47,1,18],atlas:0,n:[0,0,1]};
    const quads=[plank,floor,wall];
    const apply=()=>duchess(id,grid,quads,null,prepare);
    const original=structuredClone(quads);
    apply();
    assert.deepEqual(plank.p,[[46,0,18],[46,0,20],[48,0,20],[48,0,18]]);
    assert.ok(plank.solid);
    assert.deepEqual(plank.c,[47,0,19]);
    assert.deepEqual(plank.n,[0,1,0]);
    assert.deepEqual(quads.slice(1),original.slice(1));
    quads.push(original[0]);
    apply();
    assert.equal(quads.at(-1).solid,false);
  });
}

test('the return to 81 keeps the original landing on the entire touch tile',()=>{
  const grid={w:40,h:37,map:{tileset_id:46},tile:()=>540,anyPassable:()=>true};
  const exit=prepare({solid:true,atlas:0,ramp:true,n:[0,1,0],
    p:[[24,48,0],[24,46,2],[26,46,2],[26,48,0]]});
  const original=structuredClone(exit);
  duchess(82,grid,[exit],null,prepare);
  assert.deepEqual(exit,original);
  const n=4/Math.hypot(0,-4,-4);
  const tread=[.5,1.5].map(dz=>Math.round((exit.p[0][1]*n-dz*n)/n));
  assert.deepEqual(tread,[47,47]);
});

test('below the landing the shaft and five southern slopes drop one block per tread',()=>{
  const grid={w:40,h:37,map:{tileset_id:46},tile:()=>540,anyPassable:()=>true};
  for (const x of [25,11,19,31,45,59]) {
    const start=x===25?2:32, end=x===25?28:52, top=x===25?48:52;
    const quads=[];
    for (let z=start;z<end;z+=2) {
      const h=top-z;
      quads.push(prepare({solid:true,atlas:0,ramp:true,n:[0,1,0],
        p:[[x-1,h,z],[x-1,h-2,z+2],[x+1,h-2,z+2],[x+1,h,z]]}));
    }
    duchess(82,grid,quads,null,prepare);
    for (const q of quads) for (const dz of [.5,1.5]) {
      const [,h,z]=q.p[0], n=4/Math.hypot(0,-4,-4);
      const tread=Math.round((h*n-dz*n)/n);
      assert.equal(tread,top-z-Math.floor(dz));
    }
  }
});
