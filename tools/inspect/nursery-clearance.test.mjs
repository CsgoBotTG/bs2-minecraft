import { test } from 'node:test';
import assert from 'node:assert/strict';
import { plush } from '../lib/plush.mjs';

test('172 clears the east pendant and still rests on both paws inside the blocked rows',()=>{
  const grid={w:25,h:20,tile:(x,z)=>739+8*(z-8)+x-16,anyPassable:(x,z)=>z<10};
  const source=[];
  for (const y of [.875,2.875,4.875,6.875]) for (const d of [-2,0,2]) {
    for (const c of [[35+d,y,23],[35,y,23+d]]) source.push({c,atlas:0,both:true,solid:false});
  }
  const toy=plush(grid,source,q=>q);
  const positions=toy.flatMap(q=>q.p);
  const feet=positions.filter(([,y])=>y===0);
  assert.ok(feet.some(([x])=>x<34) && feet.some(([x])=>x>35.5));
  assert.ok(positions.every(([x,y,z])=>x>=32 && x<38 && z>=20 && z<24 && y>=0 && y<5.06));
  assert.ok(positions.some(([,y])=>y>4.7));
});
