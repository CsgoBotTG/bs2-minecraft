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

test('34 continues the stone wall at the two north-blocked caps beside the nave',()=>{
  const grid={w:60,h:70,map:{tileset_id:30},
    tile:(x,y)=>y===19?1605:x===13?5970:5956,passable:()=>false};
  const face=(c,n,p)=>({c,n,p,solid:true,atlas:0,uv:[[0,0],[0,32],[32,32],[32,0]]});
  const input=[
    face([31,21,40],[0,0,-1],[[32,22,40],[32,20,40],[30,20,40],[30,22,40]]),
    face([26,17,41],[-1,0,0],[[26,18,40],[26,16,40],[26,16,42],[26,18,42]]),
    ...[27,29].map(x=>face([x,19,41],[0,1,0],[[x-1,19,40],[x-1,19,42],[x+1,19,42],[x+1,19,40]])),
  ];
  const run=()=>cathedral(34,grid,input,null,q=>q);
  const added=run().slice(input.length);
  assert.equal(added.length,7);
  assert.equal(added.filter(q=>q.n[1]===1 && q.p.every(p=>p[1]===21)).length,2);
  assert.ok(added.every(q=>q.solid && q.p.every(([x,h,z])=>x>=26 && x<=30 && z>=40 && z<=42 && h>=19 && h<=21)));
  grid.passable=(x,y,d)=>x===14 && y===20 && d===8;
  assert.deepEqual(run(),input);
});

test('37/e29 lowers only the rear edge above the third scripted footstep',()=>{
  const grid={w:65,h:65,map:{tileset_id:34,events:new Map([[29,{x:46,y:34}]])},tile:()=>2675};
  const input=[70,72].map(z=>{
    const high=4.88+1.25*(72-z),low=high-2.5;
    return {solid:true,ramp:true,c:[93,high-1.25,z+1],n:[0,1,0],
      p:[[92,high,z],[92,low,z+2],[94,low,z+2],[94,high,z]]};
  });
  const run=qs=>cathedral(37,grid,qs,null,q=>q);
  const rows=qs=>qs.flatMap(q=>[.25,.75].map(t=>Math.round((1-t)*q.p[0][1]+t*q.p[1][1])));
  const output=run(input);
  assert.deepEqual(rows(input),[7,6,4,3]);
  assert.deepEqual(rows(output),[7,5,4,3]);
  assert.deepEqual(output[0].p[1],output[1].p[0]);
  assert.deepEqual(output[0].p[2],output[1].p[3]);
  assert.deepEqual(run([input[0]]),[input[0]]);
  grid.map.events.clear();
  assert.deepEqual(run(input),input);
});
