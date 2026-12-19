import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import { test } from 'node:test';
import { fileURLToPath } from 'node:url';
import { street, wagon, passage } from '../lib/lutwidge.mjs';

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
  const bottoms = faces.filter(q => q.normal[1] === -1 && q.width === 0.54);
  assert.equal(bottoms.length, 3);
  for (const q of bottoms.filter(q => q.base[0] !== 1)) {
    assert.ok(Math.abs(q.base[0] - 1) < arm.width / 2);
    assert.ok(Math.abs(q.base[0] - 1) + q.width / 2 < 1);
    assert.ok(Math.abs(arm.base[1] + arm.height - q.base[1]) < 1e-6);
  }
});

test('city and park lamps have a continuous four-sided shaft on the VR floor, with lit glass only', () => {
  for (const [map, id, floor] of [[2, 126, -.0625], [5, 127, -.0625], [6, 100, 2]]) {
    const grid = { w: 1, h: 3, tile: (x, z) => id - (2 - z) * 8 };
    const stack = [1, 3, 5].flatMap(y => [[0, 0, 1], [1, 0, 0]].map(n =>
      ({ c: [1, y + floor, 5], n, uv: [[0, 0]] })));
    const faces = street(map, grid, stack, picture, q => q);
    assert.ok(faces.every(q => q.lampGain && !q.both && q.decal));
    assert.equal(faces.filter(q => q.lit).length, id === 127 ? 12 : 4);
    for (const axis of [0, 2]) for (const sign of [-1, 1]) {
      const centre = faces.filter(q => q.normal[axis] === sign && q.base[2 - axis] === (axis ? 1 : 5)
        && Math.abs(q.base[0] - 1) < .7 && q.width !== 1.82);
      let y = floor;
      for (const q of centre) {
        assert.ok(Math.abs(q.base[1] - y) < 1e-6);
        if (q.lit) break;
        y += q.height;
      }
      assert.ok(y > floor + 4.4);
      assert.ok(centre.some(q => q.lit));
    }
  }
});

test('park leaves incomplete stacks and unrelated city tile numbers alone', () => {
  for (const id of [100, 127]) {
    const grid = { w: 1, h: 3, tile: (x, z) => id - (2 - z) * 8 };
    const stack = [1, 3, 5].flatMap(y => [[0, 0, 1], [1, 0, 0]].map(n =>
      ({ c: [1, y, 5], n, uv: [[0, 0]] })));
    if (id === 100) stack.pop();
    assert.deepEqual(street(6, grid, [...stack], picture, q => q), stack);
  }
});

const parkMap = path.resolve(process.env.BS2_GAME_DIR || fileURLToPath(new URL('../../gamedata/', import.meta.url)),
  'Data', 'Map006.rvdata2');

test('each original park lamp has one east pane for the glow, including both sides of the loop', {
  skip: !fs.existsSync(parkMap),
}, async () => {
  const { loadMarshal } = await import('../../vendor/bs2vr/BLACKSOULS_VR/app/src/marshal.js');
  const { width: w, height: h, data, scroll_type } = loadMarshal(fs.readFileSync(parkMap));
  assert.equal(scroll_type, 2);
  const tile = (x, z, layer) => data.data[x + w * (z + layer * h)];
  const lamps = [], stack = [];
  for (let z = 2; z < h; z++) for (let x = 0; x < w; x++) {
    if (tile(x, z, 2) !== 100) continue;
    lamps.push([x, z]);
    for (const y of [1, 3, 5]) for (const n of [[0, 0, 1], [1, 0, 0]])
      stack.push({ c: [x * 2 + 1, y, z * 2 + 1], n, uv: [[0, 0]] });
  }
  assert.equal(lamps.length, 20);
  assert.deepEqual(lamps.filter(([x]) => x < 5 || x > 70), [[0, 25], [4, 49], [72, 52]]);
  const faces = street(6, { w, h, tile, anyPassable: () => true }, stack, picture, q => q);
  const panes = faces.filter(q => q.lit && q.normal[0] === 1);
  assert.deepEqual(panes.map(({ base: [x, , z] }) => [(Math.round(x) - 1) / 2, (z - 1) / 2]), lamps);
});

test('4/e18 vault preserves two blocks of headroom and the original triggers', () => {
  const grid = {w:80,h:30,tile:(_x,z)=>718+8*(z-9)};
  const uv = [[0,0],[0,32],[32,32],[32,0]];
  const stack = [0.75,2.75,4.75].flatMap(y => [[1,0,0],[0,0,1]].map(n =>
    ({c:[131,y,23], atlas:0, solid:false, n, uv})));
  const walls = [[129,3,24],[131,0,25]].map(c => ({c, solid:true, uv}));
  const source = walls.concat(stack);
  assert.equal(passage({...grid, w:81},source,x=>x), source);
  const out = passage(grid,source,x=>x);
  assert.deepEqual(out.filter(q=>q.solid),walls);
  assert.equal(out.filter(q=>q.lit).length,1);
  assert.equal(out.filter(q=>q.n?.[1]<0).length,40);
  for (const q of out.slice(2)) {
    assert.ok(q.detail && q.decal && !q.solid);
    assert.ok(q.p.every(([x,y,z]) => z < 20 || y >= 2.4 || (y < 0.02 && Math.abs(131-x) >= 0.8 - 1e-8)));
  }
});
