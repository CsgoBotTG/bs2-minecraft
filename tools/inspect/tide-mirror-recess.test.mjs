import {test} from 'node:test';
import assert from 'node:assert/strict';
import {mirrorRecess} from '../lib/regions/tide/forest.mjs';

function picture(base,right,up,n,w,h,[l,t,r,b],atlas) {
  const corner=(s,v)=>base.map((x,i)=>x+s*w*right[i]+v*h*up[i]);
  return {p:[corner(-.5,1),corner(-.5,0),corner(.5,0),corner(.5,1)],
    uv:[[l,t],[l,b],[r,b],[r,t]],n,atlas};
}

test('44/e21 keeps the mirror skin and closes the forced step at the north bank',()=>{
  const e={x:24,y:2,pages:[{trigger:1}]};
  const grid={map:{events:new Map([[21,e]])},
    tile:(x,z,k)=>x===24 && k===2 ? [0,60,68][z] : 0,
    anyPassable:(x,z)=>z===3};
  const src=[[49,0,7],[3,3,6],[49,6,3],[49,6,5],[49,1,6],[49,3,6]]
    .map(c=>({c,atlas:0,solid:true,uv:[[8,8],[8,40],[40,40],[40,8]]}));
  const run=()=>{
    const qs=src.slice();
    mirrorRecess(grid,qs,picture,q=>q);
    assert.deepEqual(qs.slice(0,src.length),src);
    return qs.slice(src.length);
  };
  const result=run();
  assert.equal(result.length,14);
  for (const q of result) {
    assert.ok(q.solid && !q.detail);
    for (const [x,y,z] of q.p)
      assert.ok(x>=48 && x<=50 && z>=2 && z<=6 && y>=0 && y<=4);
    if (q.n[1]) assert.ok(q.p.every(([,y])=>y===(q.n[1]===1?0:4)));
    if (q.n[2]) assert.ok(q.n[2]===1 && q.p.every(([,,z])=>z===2));
  }
  assert.equal(result.filter(q=>q.n[1]===1).length,2);
  assert.equal(result.filter(q=>q.n[1]===-1).length,2);
  e.pages[0].trigger=0;
  assert.equal(run().length,0);
  e.pages[0].trigger=1;
  grid.anyPassable=(x,z)=>z!==2;
  assert.equal(run().length,0);
});
