import { test } from 'node:test';
import assert from 'node:assert/strict';
import { canopy } from '../lib/canopy.mjs';

const tile = (i,j,h) => ({
  solid:true, c:[2*i+1,h,2*j+1], n:[0,1,0], atlas:0,
  uv:[[8,8],[8,40],[40,40],[40,8]],
});

function draw(id,grid,quads) {
  const before = structuredClone(quads);
  canopy(id,grid,quads,q => {
    assert.ok(q.detail && q.decal && !q.solid && !q.both);
    assert.ok(q.uv.flat().every(v=>v>=8 && v<=40));
    const [a,b,c] = q.p, u=b.map((v,i)=>v-a[i]), v=c.map((v,i)=>v-a[i]);
    const normal = u.map((_,i)=>u[(i+1)%3]*v[(i+2)%3]-u[(i+2)%3]*v[(i+1)%3]);
    assert.ok(normal.reduce((sum,n,i)=>sum+n*q.n[i],0)>0);
    return q;
  });
  assert.deepEqual(quads.slice(0,before.length),before);
  return quads.slice(before.length);
}

const entrance = {
  w:30,h:25,anyPassable:()=>true,
  tile:(x,y,d) => (x===0 ? [1585,0,38] : [3680,0,15])[d],
};

test('a bough attaches in every orientation and stays inside the receiving cell', () => {
  for (const [dx,dz] of [[1,0],[-1,0],[0,1],[0,-1]]) {
    const added = draw(44,entrance,[tile(0,2,6),tile(10-dx,16-dz,12),tile(10,16,0)]);
    assert.ok(added.length===10 || added.length===15);
    assert.ok(added.flatMap(q=>q.p).every(([x,y,z])=>
      x>=20 && x<=22 && z>=32 && z<=34 && y>=4 && y<12));
    assert.ok(added.flatMap(q=>q.p).some(([x,,z])=>(x-21)*dx+(z-33)*dz===-1));
  }
});

test('missing bark, an unrelated map, a ramp and a narrow vertical gap stay clear', () => {
  const bark=tile(0,2,6), wall=tile(9,16,12), path=tile(10,16,0);
  assert.deepEqual(draw(44,entrance,[wall,path]),[]);
  assert.deepEqual(draw(45,entrance,[bark,wall,path]),[]);
  assert.deepEqual(draw(44,entrance,[bark,wall,{...path,ramp:true}]),[]);
  assert.deepEqual(draw(44,entrance,[bark,wall,tile(10,16,8)]),[]);
  assert.deepEqual(draw(44,{...entrance,anyPassable:()=>false},[bark,wall,path]),[]);
});

test('forest edges are sparse, deterministic and leave four blocks above raised paths', () => {
  for (const [id,w,h] of [[161,140,170],[162,30,30],[220,36,44]]) {
    const grid = {w,h,anyPassable:()=>true,tile:(x,y,d)=>d ? 0 : x===0 ? 6376 : 6004};
    const edge = [tile(0,0,10)];
    for (let j=0;j<h;j++) edge.push(tile(5,j,8),tile(6,j,2));
    const added = draw(id,grid,[...edge]);
    assert.deepEqual(added,draw(id,grid,[...edge]));
    const cells = new Set(added.map(q=>Math.floor(q.p[0][2]/2)));
    assert.ok(cells.size>0 && cells.size<h*0.7);
    assert.ok(added.flatMap(q=>q.p).every(([,y])=>y>=6 && y<8));
  }
});
