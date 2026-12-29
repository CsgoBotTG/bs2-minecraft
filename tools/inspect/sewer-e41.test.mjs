import assert from 'node:assert/strict';
import { test } from 'node:test';
import { sewer } from '../lib/sewer.mjs';

const grid = {
  w:45, h:110, map:{events:[]},
  tile:(x,y,z)=>({'29,6,2':100, '38,25,2':134, '35,22,1':3488})[[x,y,z]] ?? 0,
};
const donors = [
  [71,23,37], [71,3,38], [59,25,12], [59,25,13], [59,27,13],
  [77,1,51], [23,22,15], [35,22,15], [49,-5,146,1], [27.5,9,45.5],
].map(([x,y,z,atlas=0])=>({c:[x,y,z], atlas, solid:true, n:[0,0,1], uv:[[0,0]]}));
const added = sewer(grid,donors,q=>q).filter(q=>q.detail);

test('e41 shaft walls meet both the sloping ladder and the soffit without covering the lane', () => {
  for (let z=104; z<126; z+=2) for (const sign of [-1,1]) {
    const sides=added.filter(q=>q.n[0]*sign>0 && q.p.every(([x])=>
      (79-x)*sign>.96 && (79-x)*sign<1) && q.p.some(p=>p[2]===z) && q.p.some(p=>p[2]===z+2));
    assert.equal(sides.length,2);
    const tread=126-z, wallTop=tread+4;
    for (const edge of [z,z+2]) {
      const ys=sides.flatMap(q=>q.p.filter(p=>p[2]===edge).map(p=>p[1])).sort((a,b)=>a-b);
      assert.equal(ys[0],126-edge);
      assert.ok(ys[1]>=ys[0]+1 && ys[1]<ys[0]+1.2);
      assert.ok(ys[2]<=wallTop && ys[2]>ys[1]);
      assert.equal(ys[3],131.4-edge);
    }
    // At the midpoint at least one side must be in air to survive export.
    for (const q of sides) assert.ok(q.p.reduce((sum,p)=>sum+p[1],0)/4>tread-1);
  }
});
