import {test} from 'node:test';
import assert from 'node:assert/strict';
import {orchardEdge} from '../lib/regions/tide/orchard.mjs';
import {wood} from '../lib/regions/tide/wood.mjs';

test('44 closes the bare diagonal behind e9 while keeping the mirror, fruit and both paths clear',()=>{
  const cells=new Map([['24,12',5],['25,11',5],['26,10',5],['14,13',5],['9,14',7]]);
  const grid={tile:(x,z,k)=>k===2?cells.get([x,z].join()):0,
    anyPassable:(x,z)=>!cells.has([x,z].join())};
  const paint=[8,8,40,40], quads=[];
  orchardEdge(grid,wood(quads,q=>q),paint,paint);
  assert.ok(quads.length>0);
  for (const q of quads) {
    assert.ok(q.detail && q.decal && !q.solid && q.n.every(Number.isFinite));
    for (const [x,y,z] of q.p) {
      assert.ok(x>=0 && x<60 && z>19 && z<50 && y<=12);
      if (y<3.2) {
        assert.ok(x<20 || x>28);
        if (x<40) assert.ok(z>=(x<20?28:26),"trunk extends into the cross path");
        if (x>40) assert.ok(x>=48 && x+z>=72,'cuts the approach to the pear tree');
      }
    }
  }
  for (const x of [49,51,53]) assert.ok(quads.some(q=>q.p.some(([u,y,z])=>
    Math.abs(u-x)<.9 && Math.abs(z-(74-x))<.9 && y<.1)));
  const changed=[];
  orchardEdge({...grid,anyPassable:x=>x===25},wood(changed,q=>q),paint,paint);
  assert.equal(changed.length,0);
});
