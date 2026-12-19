import assert from 'node:assert/strict';
import { test } from 'node:test';
import { bridge, brokenSpan, marketGate, marketStall, streetDetails } from '../lib/bridge.mjs';
import { alley, cityArt, forge, gallery, scaffolds } from '../lib/city.mjs';
import { street } from '../lib/lutwidge.mjs';
import { fogPark } from '../lib/fog-park.mjs';

const prepare = q => {
  q.c = [0, 1, 2].map(i => q.p.reduce((sum, v) => sum + v[i], 0) / 4);
  return q;
};
const picture = (base, right, up, n, width, height, uv, atlas) => {
  const at = (s, t) => base.map((b, i) => b + s * right[i] * width + t * up[i] * height);
  const p = [at(-.5, 1), at(-.5, 0), at(.5, 0), at(.5, 1)];
  return { p, n, uv, atlas, width, height };
};
const tile = (x, y, z, nx, nz, uv = [[0, 0]]) => {
  const r = nx || nz ? [nz, 0, -nx] : [1, 0, 0];
  const u = nx || nz ? [0, 1, 0] : [0, 0, -1];
  const base = [x, y - u[1], z - u[2]];
  return prepare({ ...picture(base, r, u, [nx, nx || nz ? 0 : 1, nz], 2, 2, uv, 0), solid: true });
};
const grid = { w: 102, h: 72, anyPassable: () => false };

test('each scaffold keeps its supports, stairs, loop and beam inside the four blocked cells', () => {
  for (const [x, z] of [[14, 27], [64, 37], [67, 37], [70, 37]]) {
    const X = 2 * x + 2, Z = 2 * z;
    const map = { ...grid, tile: (i, j) => 766 + i - x + (j - z) * 8 };
    const stack = [];
    for (const sign of [-1, 1]) for (const y of [1, 3, 5, 7]) {
      const uv = [[48 * y, 48 + sign * 48]];
      stack.push({ ...tile(X + sign, y, Z + 1, 0, 1, uv), solid: false },
        { ...tile(X, y, Z + 1 - sign, 1, 0, uv), solid: false });
    }
    const build = (input, g = map) => scaffolds(g, [...input], picture, prepare);
    const out = build(stack);
    assert.ok(out.every(q => q.detail && q.decal && !q.both && q.lampGain));
    assert.ok(out.every(q => q.p.every(([u, v, w]) => Math.abs(u-X) <= 2 && Math.abs(w-Z) <= 2 && v >= 0 && v <= 8)));
    assert.equal(out.filter(q => q.n[1] === -1 && q.c[1] === 0).length, 9);
    const ropes = out.filter(q => q.n[2] === 1 && q.c[2] > Z + 1.9 && q.c[1] > .43 && q.width < .08);
    assert.equal(ropes.length, 16);
    assert.ok(ropes.some(q => q.c[0] < X - 1) && ropes.some(q => q.c[0] > X + 1));
    const steps = out.filter(q => q.n[1] === 1 && q.c[2] > Z + .9 && q.c[1] > .3 && q.height > 1.35 && q.c[0] < X - .49);
    assert.equal(steps.length, 3);
    assert.ok(steps.every((q, i) => !i || steps[i-1].c[1] < q.c[1] && steps[i-1].c[2] > q.c[2]));
    assert.ok(out.some(q => q.c[1] > 7 && q.height > 3));
    const loop = out.filter(q => q.c[1] > 3.8 && q.c[1] < 4.8 && q.c[0] > X && Math.abs(q.n[0]) > .1);
    assert.ok(loop.some(q => q.c[0] < X+.4) && loop.some(q => q.c[0] > X+.86));
    assert.deepEqual(build(stack.slice(1)), stack.slice(1));
    assert.deepEqual(build(stack, { ...map, anyPassable: () => true }), stack);
  }
});

test('the 71,5 light stands on paving with masonry behind it and a lit head above the old tower', () => {
  const map = { ...grid, tile: (x, z) => x === 71 && z >= 3 && z <= 5 ? 127 - 8 * (5 - z) : 0 };
  const tower = [tile(143, 4, 11, 0, 0)];
  const input = [tile(193, 0, 41, 0, 0)];
  for (const y of [1, 3]) {
    tower.push(tile(143, y, 12, 0, 1), tile(142, y, 11, -1, 0));
    input.push(tile(141, y, 10, 0, 1), tile(144, y, 13, -1, 0));
  }
  for (const y of [1, 3, 5]) input.push({ ...tile(35, y, 25, 0, 1), solid: false });
  const build = list => street(5, map, list, picture, prepare);
  const out = build([...input, ...tower]);
  assert.ok(!out.some(q => tower.includes(q)));
  assert.ok(out.some(q => q.solid && q.c.join() === '143,0,11'));
  assert.equal(out.filter(q => q.solid && (q.c[0] === 144 && q.c[2] === 11 || q.c[0] === 143 && q.c[2] === 10)).length, 4);
  assert.equal(out.filter(q => q.lit && q.c[1] > 4).length, 12);
  const missing = [...input.slice(1), ...tower];
  assert.deepEqual(build([...missing]), missing);
});

test('5/e124 lane has a complete shell over the blocked cells only, including the narrow return', () => {
  const map = { ...grid, tile: (x, z) => 16 + 8 * (z - 50) + 2 * (x - 84) };
  const source = [[31,18], [33,18], [35,18], [171,96], [173,96], [175,100]].flatMap(([x,z]) =>
    [1,3,5,7,9,11].map(y => tile(x,y,z,0,1)));
  const lane = [tile(167,0,101,0,0), tile(173,0,101,0,0), tile(175,0,101,0,0)];
  const input = [...source, ...lane, tile(169,0,101,0,0)];
  const out = alley(map, input, prepare);
  assert.ok(lane.every(q => out.includes(q)));
  const shell = out.filter(q => !input.includes(q));
  assert.equal(shell.filter(q => q.n[1] === 1 && q.c[1] === 12).length, 12);
  for (const sign of [-1, 1]) {
    assert.equal(shell.filter(q => q.n[0] === sign).length, 36);
    assert.equal(shell.filter(q => q.n[2] === sign).length, 12);
  }
  assert.ok(shell.every(q => q.solid && q.p.every(([x,y,z]) => x>=168 && x<=172 && z>=100 && z<=112 && y>=0 && y<=12)));
  assert.equal(alley({ ...map, anyPassable: () => true }, input, prepare), input);
});

const town = { w: 75, h: 65, anyPassable: x => x === 31 || x === 70,
  tile: (x, z) => ({
    '66,25': 736, '65,26': 754, '30,44': 752, '32,44': 755,
    '31,51': 710, '31,52': 718, '31,53': 726, '31,54': 734,
    '25,54': 251, '29,54': 255,
  })[[x,z]] ?? 0 };
const cross = (x, y, z) => [[1,0], [0,1]].map(([nx,nz]) => ({ ...tile(x,y,z,nx,nz), solid: false }));

test('the pale corner at 66,25 is a stone pier, clear of both e9 and the changing door at e60', () => {
  const ashlar = tile(67,3,52,0,-1), stone = tile(129,1,92,0,1);
  const white = tile(101,3,52,0,-1,[[140,140]]);
  const source = [ashlar, stone, tile(123,1,92,0,1), tile(61,5,110,0,1), white, ...cross(133,1,51)];
  const out = bridge(town, source, picture, prepare);
  assert.equal(white.uv, ashlar.uv);
  assert.ok(out.every(q => q.solid || q.detail && q.decal && !q.both));
  const pier = out.filter(q => q.detail && q.c[0] > 132);
  assert.ok(pier.length > 0 && pier.every(q => q.p.every(([x,y,z]) => x>=132 && x<=134 && y>=0 && y<=5 && z>=50 && z<=52)));
  const lintel = out.filter(q => q.detail && q.c[0] < 65);
  assert.ok(lintel.length && lintel.every(q => q.p.every(p => p[1] >= 4)));
  const incomplete = source.slice(0,-1);
  assert.equal(bridge(town, incomplete, picture, prepare), incomplete);
});

test('2/e43 has a vaulted through passage and fixtures under the two changeable event lights', () => {
  const source = [tile(129,1,92,0,1), tile(61,1,110,0,1), ...[3,5,7,9].flatMap(y => cross(63,y,111))];
  const out = marketGate(town, source, picture, prepare);
  const vault = out.filter(q => q.detail && q.c[0] > 62 && q.c[0] < 64);
  assert.ok(vault.length > 0 && vault.every(q => q.p.every(([,y,z]) => y >= 2.8 && z >= 106 && z <= 110)));
  for (const x of [61,65]) {
    assert.ok(out.some(q => q.detail && q.n[1] === 1 && q.c[0] === x && q.c[1] === 2.38));
    assert.ok(out.filter(q => q.detail && Math.abs(q.c[0]-x) < 1).every(q => q.p.every(p => p[1] <= 2.38)));
  }
  assert.equal(marketGate({ ...town, tile: () => 0 }, source, picture, prepare), source);
});

test('the stall keeps the upper Cheshire picture clear and the street open', () => {
  const input = [tile(45,1,110,0,1), tile(51,1,110,0,1), tile(49,3,110,0,1)];
  const roof = [51,53,55,57].map(x => tile(x,5,110,0,1,[[x,12]]));
  input.push(...roof);
  marketStall(town, input, picture, prepare);
  assert.equal(roof[2].uv, roof[0].uv);
  assert.equal(roof[3].uv, roof[1].uv);
  assert.equal(input.filter(q => q.lit).length, 16);
  assert.ok(input.slice(7).every(q => q.detail && q.decal && q.p.every(([,y,z]) => y <= 4 && z < 110.5)));
});

test('5 street breaks leave a three-block barrier and an unchanged path west of the square', () => {
  const path = [], towers = [], blocked = new Set();
  const gaps = [
    [46,42,['##########','...######.','.....#####','##########','..#####...']],
    [26,40,['####.','.###.','...##','.....','.#...','###..','####.','.##..','.#...']],
    [62,65,['#','#']], [74,11,['#.','##','.#']], [79,57,['#','#','#']], [86,10,['##','.#','.#','##']],
  ];
  for (const [left,top,rows] of gaps) for (const [i,row] of rows.entries()) {
    for (const [j,mark] of [...row].entries()) {
      const x = j+left, z = i+top;
      if (mark === '#') {
        blocked.add([x,z].join());
        towers.push(tile(2*x+1,12,2*z+1,0,0), tile(2*x,3,2*z+1,-1,0));
      } else path.push(tile(2*x+1,0,2*z+1,0,0));
    }
  }
  const map = { ...grid, tile: (x,z,layer) => layer === 1 && blocked.has([x,z].join()) ? 3008 : 736,
    anyPassable: (x,z) => z !== 47 && !blocked.has([x,z].join()) };
  const input = [...path, ...towers, tile(109,1,94,0,-1), tile(109,3,94,0,-1)];
  const out = brokenSpan(map, input, picture, prepare);
  const floors = out.filter(q => q.solid && q.n[1] === 1 && !path.includes(q));
  assert.equal(floors.length, 71);
  assert.ok(floors.every(q => q.c[1] + 5 === 3));
  assert.ok(path.every(q => out.includes(q) && q.c[1] === 0));
  assert.ok(!out.some(q => towers.includes(q)));
  assert.ok(out.filter(q => q.detail).every(q =>
    !map.anyPassable(Math.floor((q.c[0]-.001*q.n[0])/2), Math.floor((q.c[2]-.001*q.n[2])/2))));
  assert.equal(brokenSpan({ ...map, anyPassable: () => true }, input, picture, prepare), input);
});

test('5 second arch and projecting windows keep the lanes clear, sign fits its blocked tile', () => {
  const map = { ...grid, tile: (x,z) => ({
    '20,19': 710, '20,20': 718, '20,21': 726, '20,22': 734,
    '42,15': 435, '42,12': 411, '32,29': 763,
  })[[x,z]] ?? 0, anyPassable: (x,z) => x !== 32 || z !== 29 };
  const input = [tile(109,1,94,0,-1), tile(39,1,46,0,1), ...cross(65,1,59),
    ...[3,5,7,9].flatMap(y => [...cross(41,y,47), ...cross(85,y,33)])];
  const out = streetDetails(map, marketGate(map, input, picture, prepare), picture, prepare);
  assert.ok(out.every(q => q.detail || q.solid));
  for (const x of [41,85]) {
    const pieces = out.filter(q => q.detail && Math.abs(q.c[0]-x) < 1.2);
    assert.ok(pieces.length && pieces.every(q => q.p.every(([,y]) => y > 2.3)));
  }
  const sign = out.filter(q => q.detail && Math.abs(q.c[0]-65) < 1.1);
  assert.ok(sign.length && sign.every(q => q.p.every(([x,y,z]) => y >= 0 && x >= 64 && x <= 66 && z >= 58 && z <= 60)));
});

test('5/e158 stays in front of the forge with a visible hearth, anvil and five steps', () => {
  const map = { ...grid, tile: (x,z) => x-26+128+(z-19)*8 };
  const atlas = { W: 16384, H: 32, uv: id => [id/512,1,(id+1)/512,0] };
  const art = cityArt({ grid: map, requestComposite: ([i]) => ({ atlas, i }) });
  assert.deepEqual(art(185), [[5920,0],[5920,32],[5952,32],[5952,0]]);
  const source = [tile(63,1,56,0,1), tile(65,1,56,0,1), ...cross(55,3,55)];
  const out = forge(map, source, picture, prepare, art);
  assert.ok(out.every(q => q.solid || q.detail && q.decal && !q.both));
  assert.ok(out.some(q => q.detail && q.uv[0] === 185*32 && q.n[2] === 1));
  assert.ok(out.filter(q => q.detail && q.c[1]<2 && q.c[0]>=54 && q.c[0]<58).every(q => q.c[2] < 55));
  assert.ok(out.some(q => q.detail && q.c[0] === 59 && q.c[1] > 2 && q.c[2] > 53));
  const steps = out.filter(q => q.n[1] === 1 && q.c[0] >= 60 && q.c[0] < 62 && q.c[2] === 55);
  assert.equal(steps.length,5);
  assert.ok(steps.every((q,i) => !i || q.c[1] > steps[i-1].c[1]));
  assert.equal(forge({ ...map, anyPassable: () => true },source,picture,prepare,art),source);
});

test('5 elevated galleries meet both houses, supported by the original posts', () => {
  const map = { ...grid, tile: x => x === 42 ? 122 : 125 };
  const group = Array.from({length:42}, (_,i) => ({ ...tile(87,1+2*(i%3),22,0,1), solid: false }));
  for (const row of [10,24]) {
    const quads = [];
    assert.ok(gallery(map,group,row,quads,picture,prepare));
    for (const x of [84,100]) assert.ok(quads.some(q => q.c[0] === x && q.c[1] === 8));
    const bases = quads.filter(q => q.c[1] === 0);
    assert.deepEqual(bases.map(q => Math.round(q.c[0]*10)),[862,978]);
    assert.ok(quads.every(q => q.detail && q.decal && !q.both));
    assert.ok(!gallery(map,group.slice(1),row,[],picture,prepare));
  }
});

function parkFixture(x, z, columns, drop = 0) {
  const X = 2 * x + columns.length, Z = 2 * z + 1;
  const source = columns.flatMap((column, i) => column.flatMap((id, j) => {
    const dx = i * 2 + 1 - columns.length, y = 1 + j * 2 - drop;
    const uv = [[id * 48, 0]];
    return [tile(X + dx, y, Z, 0, 1, uv), tile(X, y, Z - dx, 1, 0, uv)]
      .map(q => ({ ...q, solid: false, both: true }));
  }));
  const floor = tile(X, 0, Z, 0, 0);
  const map = { w: 75, h: 75, tile: (i, j, layer) => layer === 2 ? columns[i - x]?.[z - j] ?? 0 : 0,
    anyPassable: (i, j) => j !== z || i < x || i >= x + columns.length };
  const build = (rows = source, overrides = {}) =>
    fogPark({ ...map, ...overrides }, [floor, ...rows], picture, prepare);
  return { build, floor, source };
}

test('fog park scenery stands on the blocked footprint, including the dropped and double-width trees', () => {
  for (const [x, z, columns, drop] of [
    [37,63,[[49]]], [40,39,[[98,90,82],[99,91,83]]], [55,53,[[636,628]]],
    [32,19,[[227,218],[228,220]]], [56,53,[[227,219],[228,220]]], [26,36,[[233,226]]],
    [56,55,[[617]]], [53,53,[[612]],.125], [60,52,[[615]]],
    [50,5,[[46,38],[47,39]]], [40,15,[[61,53]]], [35,67,[[58,50]],.25],
    [50,9,[[64,56],[65,57]],.0625], [46,12,[[688,680]]],
  ]) {
    const { build, floor, source } = parkFixture(x, z, columns, drop);
    const [ground, ...out] = build();
    assert.equal(ground, floor);
    assert.ok(out.some(q => q.p.some(p => p[1] === 0)));
    for (const q of out) {
      assert.ok(q.detail && q.decal && !q.solid && !q.both && q.lampGain && q.atlas === 0);
      assert.ok(q.p.every(([u, h, v]) => u > 2*x && u < 2*(x+columns.length) &&
        h >= -1e-8 && h < 6 && v > 2*z && v < 2*z+2));
      assert.ok(Math.hypot(...q.n) > 1e-5);
      for (const p of q.p)
        assert.ok(Math.abs(q.n.reduce((sum, n, i) => sum + n * (p[i] - q.c[i]), 0)) < 1e-7);
    }
    assert.deepEqual(build(source.slice(1)), [floor, ...source.slice(1)]);
    assert.deepEqual(build(source, { anyPassable: () => true }), [floor, ...source]);
    const wrong = [...source.slice(0, -1), { ...source.at(-1), uv: [[1, 2]] }];
    assert.deepEqual(build(wrong), [floor, ...wrong]);
  }
});

test('park sign keeps the front art and the well leaves the e42 pickup visible from both paths', () => {
  const [, ...sign] = parkFixture(37, 63, [[49]]).build();
  const board = sign.find(q => q.n[2] === 1 && q.width === 1.94);
  assert.deepEqual(board.uv, [49 * 48, 4, 49 * 48 + 32, 27]);
  assert.ok(sign.some(q => q.c[1] === 0 && q.c[2] > 127));
  const [, ...well] = parkFixture(40, 39, [[98,90,82],[99,91,83]]).build();
  const low = well.filter(q => q.p.some(p => p[1] < 2));
  assert.ok(low.every(q => q.p.every(p => p[0] < 82.45) || q.p.every(p => p[0] > 83.55)));
  assert.ok(low.some(q => q.c[0] > 83.55));
  assert.ok(well.some(q => q.c[1] > 5 && q.c[2] < 78.4));
  assert.ok(well.some(q => q.c[1] > 5 && q.c[2] > 79.6));
});
