import { test } from 'node:test';
import assert from 'node:assert/strict';
import { ceramic, reception, wardCeiling } from '../lib/ward.mjs';

const tile = (...c) => ({ c, n:[0,1,0], solid:true, atlas:0, uv:[[0,0],[0,32],[32,32],[32,0]] });
const check = q => {
  const [a,b,c] = q.p;
  const u = b.map((x,i) => x-a[i]), v = c.map((x,i) => x-a[i]);
  const normal = u.map((_,i) => u[(i+1)%3]*v[(i+2)%3] - u[(i+2)%3]*v[(i+1)%3]);
  assert.ok(normal.reduce((sum,n,i) => sum + n*q.n[i], 0) > 0, 'front face matches lighting normal');
  assert.ok(!q.solid && q.detail && q.decal);
  assert.ok(q.p.every(([,y]) => y >= -0.33));
  return q;
};

test('reception ceiling faces down over both doors and the entrance', () => {
  const quads = [tile(43,-1,16), tile(43,-3,16), tile(29,-4,45)];
  reception({w:30, h:25, tile:()=>6835}, quads, check);
  const panels = quads.filter(q => q.n[1] < 0 && q.p[0][1] === 1);
  assert.equal(panels.length, 19*13+4);
  for (const [x,z] of [[43,17],[15,17],[29,47]]) {
    assert.ok(panels.some(q => q.p[0][0] === x-1 && q.p[0][2] === z+1));
  }
});

test('ward spans the lower corridor and leaves raised surfaces alone', () => {
  const quads = [tile(69,-3,36), {...tile(69,-5,36), n:[0,0,1]}, tile(61,-6,39), tile(41,-6,49), tile(61,1,35), tile(41,-5,35)];
  wardCeiling({w:65,h:45}, quads, check);
  assert.equal(quads.length, 6+3+6);
});

test('ceramic has a cool glaze and joints, never repaints coloured or transparent art', () => {
  const data = new Uint8ClampedArray(32*32*4).fill(255);
  for (const channel of [0,3]) {
    const marked = data.slice();
    marked[channel] = 0;
    const before = marked.slice();
    ceramic(marked, 32);
    assert.deepEqual(marked.slice(0,4), before.slice(0,4));
    assert.notEqual(marked[4], before[4]);
  }
  ceramic(data, 32);
  assert.ok(data[0] < data[132] && data[132] < data[134]);
  assert.ok(data.every((v,i) => i%4 !== 3 || v === 255));
});
