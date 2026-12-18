import { test } from 'node:test';
import assert from 'node:assert/strict';
import { cottage, cottageInside, roofEdge } from '../lib/cottage.mjs';

const tiles = {
  '17,12':338, '20,15':343, '15,17':376, '26,17':359,
  '0,0':54, '1,0':55, '0,1':62, '1,1':63,
};
const grid = { w:35, h:43, tile:(x,z,d) => d === 2 ? tiles[[x,z]] : 2816 };
const caps = [0,1,2,3].map(i => ({
  solid:true, atlas:0, n:[0,1,0], c:[1+2*(i%2),12,1+2*(i>>1)], uv:[i],
}));
const wall = x => ({ solid:true, atlas:0, n:[1,0,0], c:[x,3,1], uv:[42] });

test('Only forest walls use foliage. The cottage roof has no collision or ramp.', () => {
  const tree = wall(4), house = wall(30);
  const scene = [...caps, tree, house];
  assert.ok(cottage(grid,scene,q=>q));
  assert.deepEqual(tree.uv,[2]);
  assert.deepEqual(house.uv,[42]);
  const roof = scene.slice(6);
  assert.equal(roof.length,49);
  assert.deepEqual(roof[0].cell,[15,13]);
  assert.deepEqual(roof.at(-1).cell,[26,17]);
  assert.ok(roof.every(q => q.decal && q.detail && !q.solid && q.p.every(v => v[1]>=12)));
});

test('A missing tree tile or an unrelated map keeps the original scene', () => {
  const scene = [...caps.slice(1),wall(4)], before = structuredClone(scene);
  assert.equal(cottage(grid,scene,q=>q),false);
  assert.deepEqual(scene,before);
  assert.equal(cottage({...grid,w:30},caps,q=>q),false);
});

test('The gable keeps both slopes and excludes the grass above them', () => {
  const tile = () => new Uint8Array(32*32*4).fill(255);
  const a = tile(), b = tile();
  roofEdge(a,15,14,32);
  roofEdge(b,19,14,32);
  assert.equal(a[3],0);
  assert.equal(b[3],255);
  assert.equal(a[31*4+3],255);
  assert.equal(b[31*4+3],0);
  roofEdge(a,17,15,32);
  assert.equal(a.at(-1),255);
});

test('The interior lintel covers the entry, both rooms and the way back without blocking the door', () => {
  const room = { w:31, h:35, tile:(x,z,d) => d === 1 ? 3552 : 1556 };
  const scene = [];
  assert.equal(cottageInside(room,scene,q=>q),false);
  scene.push({ ...wall(18), c:[18,3,59], uv:[[8,8],[8,40],[40,40],[40,8]] });
  assert.ok(cottageInside(room,scene,q=>q));
  const ceiling = scene.slice(1);
  assert.ok(ceiling.every(q => q.decal && q.detail && !q.solid && q.p.every(v => v[1]>=3.7)));
  for (const [x,z] of [[18,58],[18,60],[18,40],[42,36]]) {
    assert.ok(ceiling.some(q => q.n[1] === -1 && q.p[1][0] === x && q.p[1][2] === z));
  }
});
