import { test } from 'node:test';
import assert from 'node:assert/strict';
import { clockNest } from '../lib/clock-nest.mjs';

const grid = {
  w:30, h:45,
  tile:(x,y,layer)=> x === 15 && layer === 2 ? ({14:460,15:446}[y] ?? 0) : 0,
  anyPassable:(x,y)=> y === 15,
};
const source = [[20,3,37],[31,3,30],[31,0,33]].map(c=>({c, uv:[[0,0]], solid:true, atlas:0}));
function detail(g, input) {
  const quads = [...input];
  const picture = (b, r, u, n, w, h) => {
    const corner = (s,t) => b.map((v,i)=>v+r[i]*s*w+u[i]*t*h);
    return {p:[corner(-.5,1),corner(-.5,0),corner(.5,0),corner(.5,1)]};
  };
  clockNest(g, quads, picture, q=>q);
  assert.deepEqual(quads.slice(0,input.length),input);
  return quads.slice(input.length);
}

test('43 keeps the centre above the parapet and the landing clear', () => {
  const extras=detail(grid,source);
  assert.ok(extras.length > 500);
  for (const q of extras) {
    assert.ok(q.detail && !q.solid);
    for (const [x,y,z] of q.p) assert.ok(Math.abs(x-31)>4 || (y<4 && z<30.3));
  }
  assert.deepEqual(detail({...grid,anyPassable:()=>true},source),[]);
  assert.deepEqual(detail(grid,source.slice(1)),[]);
});
