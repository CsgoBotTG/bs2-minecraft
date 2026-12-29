import assert from 'node:assert/strict';
import { test } from 'node:test';
import { fogPark } from '../lib/fog-park.mjs';

function fir(x, z) {
  const grid = {
    w: 75, h: 75,
    tile: (i, j) => i === x && j === z ? 61 : i === x && j === z-1 ? 53 : 0,
    anyPassable: (i, j) => i !== x || j !== z,
  };
  const sprites = [1, 3].flatMap(y => [[1,0,0], [0,0,1]].map(n => ({
    c: [2*x+1, y, 2*z+1], n, uv: [[0, 0]], atlas: 0, both: true,
  })));
  const picture = (base, right, up, n, w, h) => {
    const at = (u, v) => base.map((b, i) => b + right[i]*u*w + up[i]*v*h);
    return {p: [at(-.5, 1), at(-.5, 0), at(.5, 0), at(.5, 1)], n};
  };
  return fogPark(grid, sprites, picture, q => q).flatMap(q => q.p);
}

test('the northern bend clears the bottom pane of the next lantern but retains its tree', () => {
  const points = fir(28, 22);
  assert.ok(points.some(([, y]) => y === 0) && points.some(([, y]) => y > 2.5));
  // Eye at row 32, glass starts at 4.31 + .16 * 1.32 above row 12.
  for (const [x, y, z] of points) {
    assert.ok(x > 56 && x < 58 && z > 44 && z < 46);
    assert.ok(y < 1.62 + (4.52 - 1.62) * (65 - z) / 40);
  }
  assert.ok(fir(40, 15).some(([, y]) => y > 3.5));
});

test('only the complete fixed oak below the exit wall receives a closed crown', () => {
  const grid = {
    w: 75, h: 75, anyPassable: () => false,
    tile: (x, z) => ({'31,3':46, '32,3':47, '31,2':38, '32,2':39})[[x,z]] ?? 0,
  };
  const sprites = [-1, 1].flatMap(s => [1, 3].flatMap(y => {
    const panel = (x, z, nx, nz) => ({
      c: [x, y, z], n: [nx, 0, nz], atlas: 0, both: true, uv: [[64 + s*32, y*32]],
    });
    return [panel(64 + s*.99, 7.98, 0, 1), panel(64 - s*.99, 6.02, 0, -1), panel(64 + s*1.98, 7, s, 0)];
  }));
  const build = rows => fogPark(grid, rows, (pos, r, u, n) => ({p: [pos], n}), q => q);
  assert.deepEqual(build(sprites.slice(1)), sprites.slice(1));
  const wrong = structuredClone(sprites);
  wrong[2].uv = wrong[8].uv;
  assert.deepEqual(build(wrong), wrong);
  const oak = build(sprites);
  assert.ok(oak.every(q => q.detail && !q.solid && !q.both));
  assert.ok(oak.some(q => q.n[1] > 0 && q.p.every(([,y]) => y > 3.8)));
  assert.ok(oak.flatMap(q => q.p).every(([x,,z]) => x > 62 && x < 66 && z > 6 && z < 8));
});
