import { test } from 'node:test';
import assert from 'node:assert/strict';
import { nursery } from '../lib/regions/tide/nursery.mjs';

const grid = {
  w:30,h:80,anyPassable:(x,y)=>x!==8 || (y!==69 && y!==70),
  tile:(x,y,d)=>d===2 ? ({'9,69':354,'9,68':346,'8,70':361})[[x,y]] : 0,
};
const art = [1,3].flatMap(y => [[17,141,2],[16,140,0],[19,139,2],[19,139,0]].map(([x,z,axis]) => ({
  c:[x,y,z],n:axis===2 ? [0,0,1] : [1,0,0],both:true,solid:false,atlas:0,
  uv:[[8,8],[8,40],[40,40],[40,8]],
})));
const build = (quads,map=grid) => nursery(map,quads,q=>q,{paint:()=>null},{});

test('49 keeps both layers of the growth off the walkable tile (9,69)', () => {
  const quads = build(structuredClone(art));
  assert.equal(quads.length,art.length);
  for (const i of [0,4]) {
    assert.deepEqual(quads.slice(i,i+2),art.slice(i,i+2));
    const [front,side] = quads.slice(i+2,i+4);
    assert.deepEqual(front.p[3],side.p[0]);
    assert.deepEqual(front.p[2],side.p[1]);
    for (const q of [front,side]) {
      assert.ok(q.both && q.detail && !q.solid);
      assert.ok(q.p.every(([x,y,z])=>x>=16 && x<=18 && y>=0 && y<=4 && z>=139 && z<=141));
    }
  }
});

test('49 leaves a partial or mismatched growth and alternate passage data intact', () => {
  const mismatch=structuredClone(art);
  mismatch.at(-1).uv[0][0]++;
  for (const input of [art.slice(1),art.slice(0,-1),mismatch])
    assert.deepEqual(build(structuredClone(input)),input);
  assert.deepEqual(build(structuredClone(art),{...grid,anyPassable:()=>true}),art);
});
