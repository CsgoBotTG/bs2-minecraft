import { test } from 'node:test';
import assert from 'node:assert/strict';
import { lunarSurface } from '../lib/lunar.mjs';

const grid = {
  w:20, h:20,
  tile:(x,z,l)=>z===5 && l===2 ? 264 : 0,
  anyPassable:(x,z)=>z!==5,
};
const image = {width:700,height:550};

test('17 keeps row 6, both encounters and the landing flat below the rim', () => {
  const quads = lunarSurface(grid,image,(p,r,u,n,w,h,uv)=>({n,uv}));
  const tops = quads.filter(q=>q.n[1]===1);
  assert.equal(tops.length,400);
  for (const q of tops) {
    const [,y,z]=q.p[0];
    assert.ok(z>=12 ? y===0 : y>=3);
    for (const [u,v] of q.uv) assert.ok(u>=0 && u<=image.width && v>=0 && v<=image.height);
  }
  assert.equal(lunarSurface(grid,null),null);
  assert.equal(lunarSurface({...grid,anyPassable:()=>true},image),null);
});
