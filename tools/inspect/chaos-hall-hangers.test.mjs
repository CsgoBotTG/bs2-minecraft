import { test } from 'node:test';
import assert from 'node:assert/strict';
import { hallsOfChaos } from '../lib/regions/battle/halls.mjs';

function pictures(id, samples) {
  const quads = samples.map(c => ({c, solid:true, atlas:0, uv:[[0,0],[0,32],[32,32],[32,0]]}));
  function picture(base,right,up,n,w,h) {
    const point = (u,v) => base.map((b,i) => b + right[i]*u*w + up[i]*v*h);
    return {p:[point(-.5,1),point(-.5,0),point(.5,0),point(.5,1)],n};
  }
  hallsOfChaos(id,{map:{}},quads,picture,q=>q);
  return quads.slice(samples.length);
}

for (const [id,samples,rows] of [
  [263,[[37,8,9],[36,3,21],[39,0,37]],[64.6]],
  [271,[[39,5,26],[32,9,1],[29,0,27]],[47,54,61,66]],
  [408,[[26,1,35],[38,3,61],[35,5,62]],Array.from({length:6},(_,i)=>404.6-68*i)],
]) {
  test(`Both pendant stems meet the arch over every entrance on ${id}`, () => {
    const quads = pictures(id,samples);
    assert.ok(quads.length && quads.every(q=>q.detail && q.decal && !q.solid));
    const [cx,r,h] = id===271 ? [29,2.89,5.6] : [37,2.84,4.74];
    for (const z of rows) for (const side of [-1,1]) {
      const x = cx + side*r*.78;
      const stems = quads.filter(q=>q.p.every(([u,,v])=>Math.abs(u-x)<.03 && Math.abs(v-z)<.03)
        && q.p.some(([,y])=>Math.abs(y-(h-.45))<1e-6));
      const top = Math.max(...stems.flatMap(q=>q.p.map(p=>p[1])));
      // At .78 span the rib is between the (.91,.32) and (.68,.63) bends.
      const centre = h+1.94*(.32+.31*(.91-.78)/(.91-.68));
      assert.ok(Math.abs(top-centre)<.1,`stem at ${x},${z} ends at ${top}, rib at ${centre}`);
    }
  });
}

test('271 keeps the six side lamps above the open aisle, away from the buttresses', () => {
  const quads = pictures(271,[[39,5,26],[32,9,1],[29,0,27]]);
  for (const side of [-1,1]) for (const z of [20.5,24.5,30.5]) {
    const lamp = quads.filter(q=>q.lit && q.p.every(([x,y,v])=>Math.abs(v-z)<.15
      && (x-29)*side>7 && (x-29)*side<9 && y<5.7));
    assert.ok(lamp.length,`missing lamp on side ${side} at ${z}`);
    const brace = quads.some(q=>q.p.every(([,y,v])=>y>7.3 && Math.abs(v-z)<.2)
      && q.p.some(([x])=>(x-29)*side>=11) && q.p.some(([x])=>(x-29)*side<8));
    assert.ok(brace,`unsupported lamp on side ${side} at ${z}`);
  }
});
