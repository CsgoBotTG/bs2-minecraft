import { test } from 'node:test';
import assert from 'node:assert/strict';
import { clinic } from '../lib/clinic.mjs';

const grid = {
  w: 28, h: 25,
  tile(x, z, layer) {
    if (layer !== 2) return 0;
    if (x === 7 && z === 23) return 25;
    if (x === 6 && z >= 5 && z <= 7) return 445 - 8*(7-z);
    return 0;
  },
  anyPassable: (x,z) => x !== 6 || z !== 7,
};
const picture = (b, r, u, n, w, h, px, atlas) => {
  const corner = (s,t) => b.map((v,i) => v+r[i]*s*w+u[i]*t*h);
  return { p: [corner(-.5,1),corner(-.5,0),corner(.5,0),corner(.5,1)], n, px, atlas, solid:false };
};
const run = (input, g=grid) => clinic(g, input, picture, q=>q);
const pair = [1,3,5].flatMap(y => [[1,0,0],[0,0,1]].map(n =>
  ({c:[13,y,15], both:true, atlas:0, n, uv:[[10+y,15]]})));

test('310 replaces only an intact, blocked three-storey monitor and screen', () => {
  const out = run(pair);
  assert.ok(out.length > 50);
  assert.ok(out.every(q=>q.detail && !q.solid && q.p.every(([x,y,z])=>
    x >= 12 && x <= 14 && y >= 0 && y <= 6 && z >= 14 && z <= 16)));
  assert.deepEqual(run(pair.slice(1)),pair.slice(1));
  assert.deepEqual(run(pair,{...grid, anyPassable:()=>true}),pair);
  assert.deepEqual(run(pair,{...grid, h:24}),pair);
});

test('310 keeps the three transfer lanes clear before the end wall', () => {
  const walls = [[12,1,43],[12,3,43],[15,0,47]].map(c =>
    ({c, atlas:0, solid:true, n:c[1]?[1,0,0]:[0,1,0], uv:[[8,8]]}));
  const out = run(walls);
  assert.deepEqual(out.filter(q=>q.solid), walls);
  assert.ok(out.some(q=>q.detail && q.p.every(p=>p[2]>49)));
  for (const q of out.slice(walls.length)) for (const [x,y,z] of q.p)
    assert.ok(y>3 || z<38 || z>49 || x<12.3 || x>17.7);
});
