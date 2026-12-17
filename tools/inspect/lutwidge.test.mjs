import assert from 'node:assert/strict';
import { test } from 'node:test';
import { street, wagon } from '../lib/lutwidge.mjs';

const picture = (base, right, up, normal, width, height, uv) => ({ base, right, up, normal, width, height, uv });

test('both sides of each cart put the same wheel pixels on the same axle', () => {
  const frames = [2, 4, 25, 29, 30, 31, 32].map(id => ({
    ev: { id }, g: { direction: id === 25 ? 6 : 4 }, ax: 112 * id, ay: 0,
  }));
  for (const frame of frames) {
    const faces = [];
    assert.ok(wagon(frame, frames, picture, faces));
    const sides = faces.filter(q => q.uv[3] === 144);
    assert.equal(sides.length, 2);
    const axis = [4, 30].includes(frame.ev.id) ? 2 : 0;
    for (const q of sides) assert.equal(q.base[1], frame.ev.id === 4 ? 4 : 0);
    const direction = q => q.right[axis] * Math.sign(q.uv[2] - q.uv[0]);
    assert.notEqual(direction(sides[0]), 0);
    assert.equal(direction(sides[0]), direction(sides[1]));
  }
});

test('triple street light has two supported side lamps and a closed crossbar', () => {
  const grid = { w: 1, h: 3, tile: (x, z) => 111 + z * 8 };
  const stack = [1, 3, 5].flatMap(y => [[0, 0, 1], [1, 0, 0]].map(n =>
    ({ c: [1, y, 5], n, uv: [[0, 0]] })));
  const faces = street(2, grid, stack, picture, q => q);
  assert.ok(faces.every(q => q.detail && q.decal));
  const arm = faces.find(q => q.normal[2] === 1 && q.width === 1.82);
  const ends = faces.filter(q => q.normal[0] && q.base[1] === arm.base[1]);
  assert.equal(ends.length, 2);
  const bottoms = faces.filter(q => q.normal[1] && q.width === 0.54);
  assert.equal(bottoms.length, 3);
  for (const q of bottoms.filter(q => q.base[0] !== 1)) {
    assert.ok(Math.abs(q.base[0] - 1) < arm.width / 2);
    assert.ok(Math.abs(arm.base[1] + arm.height - q.base[1]) < 1e-6);
  }
});

test('corner lamp uses the complete drawing once on a four-block facade', () => {
  const grid = { w: 102, h: 72, tile: (x, z) => {
    const row = x === 71 ? 5 : x === 57 ? 47 : -1;
    return row >= z && row - z < 3 ? 127 - (row - z) * 8 : 0;
  }};
  const face = (c, n, uv) => ({ c, n, uv, solid: true });
  const south = [0, 0, 1], west = [-1, 0, 0], up = [0, 1, 0];
  const foot = face([143, 1, 12], south, 127);
  foot.p = [[142, 2, 12], [142, 0, 12], [144, 0, 12], [144, 2, 12]];
  const faces = [foot, face([143, 3, 12], south, 127),
    face([142, 1, 11], west, 127), face([142, 3, 11], west, 127), face([143, 4, 11], up, 127),
    face([115, 3, 96], south, 119), face([115, 5, 96], south, 111), face([193, 0, 41], up, 1581)];
  const result = street(5, grid, faces, picture, q => q);
  assert.equal(result.filter(q => q.uv === 127).length, 1);
  assert.ok(result.slice(0, 5).every(q => q.uv === 1581));
  assert.deepEqual(result.slice(-3).map(q => q.uv), [127, 119, 111]);
  assert.deepEqual(result.slice(-3).map(q => [q.p[1][1], q.p[0][1]]), [[0, 1], [1, 2], [2, 4]]);
  assert.deepEqual(result.slice(-3).map(q => q.lampMask), [false, true, true]);
  assert.ok(result.slice(-3).every(q => q.decal && q.p.every(v => v[2] > 12)));
});
