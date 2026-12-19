import { test } from 'node:test';
import assert from 'node:assert/strict';
import { plush } from '../lib/plush.mjs';

const grid = {
  w:25,h:20,
  tile:(x,z)=>739+8*(z-8)+x-16, anyPassable:(x,z)=>z<10,
};
const cross = [0,1,2,3].flatMap(h=>[-2,0,2].flatMap(d=>
  [[35+d,h*2+.875,23],[35,h*2+.875,23+d]].map(c=>({both:true,atlas:0,solid:false,c}))));
const extra = {both:true,atlas:0,solid:false,c:[15,.875,17]};
test('172 removes both halves of the plush cross only for the complete toy', () => {
  const mesh=plush(grid,[extra,...cross],q=>q);
  assert.equal(mesh[0],extra);
  assert.ok(mesh.length>100);
  for (const q of mesh.slice(1)) {
    assert.ok(!q.both && !q.solid && q.detail && q.atlas===3);
    for (const [u,v] of q.uv) assert.ok(u>0 && u<96 && v>0 && v<128);
    for (const [x,y,z] of q.p) assert.ok(x>=32 && x<=38 && z>=20 && z<=24.75 && y>=0 && y<=8);
  }
  const broken=cross.slice(1);
  assert.equal(plush(grid,broken,q=>q),broken);
  assert.equal(plush({...grid,anyPassable:()=>true},cross,q=>q),cross);
});
