import assert from 'node:assert/strict';
import { test } from 'node:test';
import { ward } from '../lib/art/ward.mjs';

test('22 keeps the table bevel lighter than the enamel top without dimming the room',()=>{
  const grid={w:25,h:25,tile:(x,z)=>280+x-12+(z-11)*8};
  const source=[[25,6,31],[25,3,30],[25,0,23]].map((c,i)=>({
    c,atlas:0,solid:true,n:[0,1,0],uv:[[8+48*i,8]],
  }));
  for (const x of [25,27,29]) for (const y of [.75,2.75]) for (const s of [-1,1])
    source.push({c:[x,y,25+s*.05],n:[0,0,s],atlas:0,both:true});
  const original=structuredClone(source);
  const scene=ward(22,grid,source,origin=>({p:[origin]}),q=>q);
  const cap=scene.filter(q=>q.detail && q.p.every(([,y])=>y===1.41));
  const bevel=scene.filter(q=>q.detail && q.p.some(([,y])=>y===1.41) && !cap.includes(q));
  assert.equal(cap.length,4);
  assert.equal(bevel.length,8);
  assert.ok(cap.every(q=>q.lampGain===.84 && !q.lit && !q.solid));
  assert.ok(bevel.every(q=>q.lampGain===.94 && !q.lit && !q.solid));
  assert.ok(scene.every(q=>cap.includes(q) || bevel.includes(q) || (q.lampGain??1)===1));
  assert.deepEqual(scene.filter(q=>q.solid),original.filter(q=>q.solid));
});
