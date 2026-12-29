import { test } from 'node:test';
import assert from 'node:assert/strict';
import { cathedral } from '../lib/regions/crown/cathedral.mjs';

for (const [id,w,h,tileset,parallax,tile] of [
  [61,45,60,31,'yuka232_Sand&Stone',6096],
  [63,55,55,137,'yuka252_Stone_Road',7552],
]) test(id+' closes the gap below the wall cap only on the matching parallax',()=>{
  const map={tileset_id:tileset,parallax_name:parallax,events:new Map([[9,{x:2,y:3}]])};
  const grid={w,h,map,anyPassable:x=>x!==4,tile:(x,y,k)=>k===0 && y===3 ? (x===3?6448:tile) : 0};
  function cap(x,height) {
    return {c:[x*2+1,height,7],solid:true,atlas:0,n:[0,1,0],
      p:[[x*2,height,6],[x*2,height,8],[x*2+2,height,8],[x*2+2,height,6]]};
  }
  const input=[cap(1,4),cap(2,4),cap(3,4),cap(4,4),cap(5,0),cap(6,12),cap(7,4)];
  input.at(-1).p[0][1]=3;
  const before=structuredClone(input);
  const run=()=>cathedral(id,grid,[...input],null,q=>q);
  const result=run();
  assert.deepEqual(input,before);
  assert.deepEqual(result.slice(0,input.length),before);
  assert.equal(result.length,input.length+1);
  assert.deepEqual(result.at(-1).p,cap(1,2).p);
  map.parallax_name='';
  assert.deepEqual(run(),input);
});
