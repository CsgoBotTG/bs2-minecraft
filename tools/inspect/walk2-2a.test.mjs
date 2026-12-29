import { test } from 'node:test';
import assert from 'node:assert/strict';
import { cathedral } from '../lib/regions/crown/cathedral.mjs';

test('37 replaces only paired rock returns outside the two-block e29 chute',()=>{
  const events=new Map([[29,{x:46,y:34}]]);
  const grid={w:65,h:65,map:{tileset_id:34,events},
    tile:(x,z,k)=>z===33 && k===2 && [45,47].includes(x) ? 252 :
      z===34 && k===0 && x===46 ? 2675 : 0};
  const source=[91,95].map((x,i)=>({solid:true,c:[x,3-2*i,76],atlas:0,uv:[[0,0],[32,32]]}));
  const ends=[-1,1].flatMap(s=>[
    {atlas:0,c:[93+1.99*s,11,66.02],n:[0,0,-1]},
    {atlas:0,c:[93+1.02*s,11,67],n:[-s,0,0]},
  ]);
  const run=faces=>cathedral(37,grid,[...source,...faces],null,q=>q);
  const out=run(ends);
  assert.deepEqual(out.slice(0,2),source);
  const rocks=out.slice(2);
  assert.ok(rocks.length>0 && rocks.length<=100);
  for (const q of rocks) {
    assert.ok(q.detail && !q.solid && !q.both);
    assert.ok(q.p.every(([x,h,z])=>Math.abs(x-93)>=1 && z>=66 && z<=68.04 && h>=10));
  }
  assert.deepEqual(run(ends.slice(1)),[...source,...ends.slice(1)]);
  events.clear();
  assert.deepEqual(run(ends),[...source,...ends]);
});

test('37 preserves both sides of the cliff at the Y11 occlusion boundary',()=>{
  const grid={w:65,h:65,map:{tileset_id:34},
    tile:(x,y,k)=>y===46 && k===2 ? 240+x-43 :
      x===46 && y>=34 && y<=37 && k===0 ? 2675 : 0};
  const source=[[89,1,93],[87,1,93],[89,.5,95],[86,.5,93],
    [91,3,76],[95,1,76],[119,3,110],[119,1,110]]
    .map(c=>({solid:true,c,atlas:0,uv:[[0,0],[32,32]]}));
  const output=cathedral(37,grid,source,()=>({}),q=>q);
  const ledges=output.filter(q=>q.p && q.p.some(([,y])=>y===11));
  // Each of seven outcrops has eight upper and eight lower facets.
  assert.equal(ledges.length,7*16);
  for (const q of ledges) {
    const heights=q.p.map(p=>p[1]);
    assert.ok(Math.max(...heights)===11 || Math.min(...heights)===11);
    assert.ok(!q.solid && q.detail);
  }
  for (const q of ledges.filter(q=>q.p[0][1]===11))
    assert.ok(ledges.some(upper=>upper.p[1].every((v,i)=>v===q.p[0][i]) &&
      upper.p[2].every((v,i)=>v===q.p[3][i])));
});
