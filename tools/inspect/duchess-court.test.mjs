import { test } from 'node:test';
import assert from 'node:assert/strict';
import { duchess } from '../lib/regions/crown/duchess.mjs';

function picture(b,r,u,n,w,h,uv,atlas) {
  const corner=(s,t)=>b.map((v,i)=>v+r[i]*s*w+u[i]*t*h);
  return {p:[corner(-.5,1),corner(-.5,0),corner(.5,0),corner(.5,1)],n,uv,atlas};
}
function scene(id,grid,sources,art=[]) {
  const terrain=sources.map(c=>({c,atlas:0,solid:true,uv:[[0,0]]}));
  const result=duchess(id,grid,[...terrain,...art],picture,q=>q);
  assert.deepEqual(result.filter(q=>q.solid),terrain);
  return result.filter(q=>q.detail);
}

test('the three cottage pendants hang from the facade and gate walls',()=>{
  const grid={w:23,h:21,map:{tileset_id:59},anyPassable:()=>true,tile:()=>316};
  const faces=scene(115,grid,[[18,11,13],[23,0,23],[21,1,22],[25,10,15]]);
  const points=faces.flatMap(q=>q.p);
  for (const [x,z] of [[20,27],[26,27],[23,35]]) {
    assert.ok(points.some(([a,h,b])=>Math.abs(a-x)<.12 && Math.abs(b-z)<.12 && h>3.76 && h<3.84));
  }
  for (const x of [20,26]) {
    assert.ok(points.some(([a,h,b])=>Math.abs(a-x)<.2 && h<4 && b>36));
    assert.ok(points.some(([a,h,b])=>Math.abs(a-x)<.2 && h>3.7 && h<3.94 && b<22));
  }
  assert.ok(points.every(([,h,z])=>z<25 || (h>2.6 && h<3.94)));
});

test('east fence has a lid and stays clear of the three-tile manor gate',()=>{
  const grid={w:31,h:37,map:{tileset_id:40},anyPassable:i=>i>=14 && i<=16,
    tile:(i,j)=>j===21 ? 478 : i===17 ? 476 : i===25 ? 458 : 457};
  const art=Array.from({length:34},()=>({atlas:0,c:[31,7,43],n:[0,0,1],uv:[[0,0]]}));
  const tips=[[[35.01,5,48.02],[0,0,-1]],[[50.99,5,49.98],[0,0,1]],[[51.98,5,49],[1,0,0]]]
    .map(([c,n])=>({atlas:0,c,n,uv:[[0,0]]}));
  art.push(...tips);
  const draw=()=>scene(41,grid,[[29,6,19],[25,3,14],[39,6,35],[27,3,50]],art);
  const lid=q=>q.n[1]===1 && q.p.every(([x,h,z])=>h===4.08 && z>48 && z<50 && x>34 && x<52);
  const faces=draw();
  assert.ok(faces.some(lid));
  assert.ok(faces.flatMap(q=>q.p).every(([x,,z])=>z<48 || x<28 || x>34));
  const atEnd=q=>q.p.every(([x,h])=>x>50 && h>5.3);
  assert.ok(faces.some(atEnd));
  art.pop();
  assert.ok(!draw().some(atEnd));
  grid.anyPassable=i=>i===15 || i===20;
  assert.ok(!draw().some(lid));
});

test('shaft lining reaches the downhill edge on both sides without covering the hearts',()=>{
  const grid={w:40,h:37,map:{tileset_id:46},tile:()=>540,anyPassable:()=>true};
  const faces=scene(82,grid,[[21,60,1],[19,60,3],[13,4,1],[19,60,1],[25,20,29],[24,37,11]]);
  for (const sign of [-1,1]) for (let z=0;z<28;z+=2) {
    const panel=faces.find(q=>q.n[0]===-sign && q.p.every(([x,,v])=>
      x===25+sign*.994 && v>=z && v<=z+2));
    assert.ok(panel);
    assert.equal(Math.min(...panel.p.map(p=>p[1])),48-z-2);
    assert.ok(Math.max(...panel.p.map(p=>p[1]))>=48-z);
  }
  const ceiling=faces.filter(q=>q.n[1]<-.6 && q.p.every(([,y,z])=>y+z>52));
  assert.ok(ceiling.length>=7);
});
