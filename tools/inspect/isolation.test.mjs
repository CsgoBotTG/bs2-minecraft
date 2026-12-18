import { test } from 'node:test';
import assert from 'node:assert/strict';
import { isolation } from '../lib/isolation.mjs';

const tile = (x,h,z,n=[0,1,0]) => ({
  solid:true, c:[x,h,z], n, atlas:0, uv:[[8,8],[8,40],[40,40],[40,8]],
});
const twins = { w:25,h:25,tile:(x,y,d) => d === 1 ? y === 8 ? 4324 : 4304 : 0 };
const approach = { w:25,h:119,tile:(x,y,d) => {
  if (d) return 0;
  if (x === 12 && y === 24) return 1612;
  if (x === 12 && y === 36) return 6846;
  return x < 5 ? 1536 : 1607;
} };

function draw(id,grid,quads) {
  const before = structuredClone(quads);
  isolation(id,grid,quads,q => {
    assert.ok(q.detail && q.decal && !q.solid && !q.both);
    const [a,b,c] = q.p, u=b.map((v,i)=>v-a[i]), v=c.map((v,i)=>v-a[i]);
    const normal = u.map((_,i)=>u[(i+1)%3]*v[(i+2)%3]-u[(i+2)%3]*v[(i+1)%3]);
    assert.ok(normal.reduce((sum,n,i)=>sum+n*q.n[i],0)>0);
    return q;
  });
  assert.deepEqual(quads.slice(0,before.length),before);
  return quads.slice(before.length);
}

test('twins keep six blocks above the beds and a shallow lintel over the exit', () => {
  const quads = [tile(14,3,17,[1,0,0]),tile(14,1,17,[1,0,0]),
    tile(21,0,17),tile(27,0,31),tile(25,6,31)];
  const added = draw(22,twins,quads);
  assert.equal(added.length,5);
  assert.deepEqual(added[0].p,[[20,6,18],[20,6,16],[22,6,16],[22,6,18]]);
  assert.ok(added.slice(1).every(q=>q.p.every(([x,h])=>x>=26 && x<=28 && h>=5.6)));
});

test('approach covers tunnels and low partitions, leaving the arena, void and high walls alone', () => {
  const quads = [tile(27,1,72,[0,0,-1]),tile(9,8,39),
    tile(25,0,47),tile(25,0,49),tile(25,0,73),tile(1,0,73),
    tile(21,4,187),tile(33,6,193),tile(19,8,201),tile(15,12,187)];
  const added = draw(85,approach,quads);
  assert.equal(added.length,13);
  assert.ok(added.every(q=>q.p.every(([,h])=>h>=7.6 && h<=8)));
  const panels = added.filter(q=>q.n[1]===-1 && q.p[0][1]===8);
  assert.deepEqual(panels.map(q=>q.p[1]),[[24,8,48],[24,8,72],[20,8,186],[32,8,192]]);
});

test('other rooms and missing source art keep their original geometry', () => {
  const source = [tile(27,1,72,[0,0,-1]),tile(9,8,39),tile(25,0,49)];
  assert.deepEqual(draw(399,approach,source),[]);
  assert.deepEqual(draw(85,{...approach,tile:()=>0},source),[]);
  assert.deepEqual(draw(85,approach,source.slice(1)),[]);
});
