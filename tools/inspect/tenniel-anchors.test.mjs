import { test } from 'node:test';
import assert from 'node:assert/strict';
import { bridgeAnchors } from '../lib/bridge.mjs';

test('Tenniel stays meet both banks without entering the deck or the collapse triggers', () => {
  for (const x of [16.35, 29.65]) {
    const pieces = [];
    const post = (u, z, bottom, top, w, d) => pieces.push([u-w/2, u+w/2, bottom, top, z-d/2, z+d/2]);
    const beam = ([u, y, a], [v, h, b], w, d) => {
      assert.equal(u, v);
      assert.equal(y, h);
      post(u, (a+b)/2, y-d/2, y+d/2, w, b-a);
    };
    bridgeAnchors({beam, post}, x, 'stone', 'trim', 'iron');
    const joint = (y, z) => pieces.some(([l,r,a,b,c,d]) =>
      x >= l && x <= r && y >= a && y <= b && z >= c && z <= d);
    assert.ok(joint(6.6, 10) && joint(1.21, 62) && joint(1, 62));
    for (const z of [10, 13, 16.9, 55.1, 59, 62]) assert.ok(joint(1.75, z));
    for (const [l,r] of pieces) assert.ok(r < 18 || l > 28);
  }
});
