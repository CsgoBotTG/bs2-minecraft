import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import { test } from 'node:test';
import { fileURLToPath } from 'node:url';
import { clockGears, clockStairs, hiddenWalk, rampHeight } from '../lib/clock-tower.mjs';

function grid(w, h, tileset, tile) {
  return { w, h, map: { tileset_id: tileset }, tile, anyPassable: () => true };
}

function goldStairs() {
  return grid(79,79,85,(x,y) => {
    const start = y < 20 ? 41 : y < 30 ? 23 : y < 38 ? 29 : y < 46 ? 44 : y < 55 ? 50 : 33;
    return 1621 + x - start;
  });
}

test('157 recognises all six three-wide flights together, without changing the other tower floors', () => {
  const stairs = goldStairs();
  assert.deepEqual(clockStairs(157,stairs), {terraces:{stairs:[85,86,87]}});
  assert.equal(clockStairs(158,stairs), undefined);
  stairs.anyPassable = (x,y) => x !== 30 || y !== 36;
  assert.equal(clockStairs(157,stairs), undefined);
});

test('157 anchors wheels over the void to the flight without moving saws or grounded events', () => {
  const stairs = goldStairs();
  const event = (y, name) => ({y, pages:[{graphic:{character_name:name}}]});
  stairs.map.events = new Map([
    [50,event(2,'!$水車9')], [18,event(50,'!歯車1')], [9,event(61,'!歯車1')],
    [5,event(55,'!歯刃')], [47,event(16,'!$水車14')],
  ]);
  const living = [[50,87,5],[18,95,101],[9,83,123],[5,117,111],[47,95,33]]
    .map(([id,x,z]) => ({id,x,z,y:id === 47 ? 12 : 0}));
  const floors = new Map([['42,10',35], ['51,50',7.5], ['34,61',0]]);
  const rims = clockGears(stairs, living, {floorAt:(x,y) => floors.get([x,y].join())});
  assert.deepEqual(living.map(p => p.y), [70,15,0,0,12]);
  assert.deepEqual([...rims.keys()], [50,18,9]);
  assert.deepEqual(rims.get(50), [87,5,77.68]);
});

test('160 has a single stair to e6 and no raised floor under the two signs', () => {
  const flight = grid(60,30,85,(x,y) => x === 36 && y < 14 ? 1612 : 0);
  assert.deepEqual(clockStairs(160,flight).floorHints, [[36,0,36,13,14,0]]);
  flight.tile = () => 0;
  assert.equal(clockStairs(160,flight), undefined);
});

test('159 only supports the transparent walk between the two lethal regions', () => {
  const bridge = grid(70,30,86,(_x,_y,z) => z === 2 ? 120 : 0);
  bridge.region = (_x,y) => y === 14 ? 0 : 7;
  const solids = [];
  const fill = (...args) => solids.push(args);
  hiddenWalk(bridge,fill);
  assert.deepEqual(solids, [[36,28,30,2,-1,0]]);
  hiddenWalk({...bridge, region: () => 7},fill);
  hiddenWalk({...bridge, region: () => 0},fill);
  hiddenWalk({...bridge, anyPassable: x => x !== 26},fill);
  hiddenWalk({...bridge, tile: () => 0},fill);
  assert.equal(solids.length, 1);
});

test('half-block samples snap consistently on either side of zero without moving other grades', () => {
  for (const y of [-12.5,-0.5,0.5,67.5]) {
    assert.equal(rampHeight(y - 0.000004), y);
    assert.equal(rampHeight(y + 0.000004), y);
    assert.equal(rampHeight(y - 0.001), y - 0.001);
  }
});

const data = path.resolve(process.env.BS2_GAME_DIR || fileURLToPath(new URL('../../gamedata/',import.meta.url)), 'Data');
test('the original maps distinguish Griffy’s rail, the gold and dark stairs, and the unmarked bridge from R7', {
  skip: !fs.existsSync(path.join(data,'Map159.rvdata2')),
}, async () => {
  const { loadMarshal } = await import('../../vendor/bs2vr/BLACKSOULS_VR/app/src/marshal.js');
  const read = name => loadMarshal(fs.readFileSync(path.join(data, name + '.rvdata2')));
  const sets = read('Tilesets');
  function original(id) {
    const map = read('Map' + id);
    const { width:w, height:h } = map;
    const flags = sets[map.tileset_id].flags.data;
    const tile = (x,y,z) => map.data.data[x + w * (y + h * z)] & 0xffff;
    const region = (x,y) => tile(x,y,3) >> 8;
    const anyPassable = (x,y) => {
      for (const z of [2,1,0]) {
        const f = flags[tile(x,y,z)];
        if (!(f & 16)) return (f & 15) !== 15;
      }
      return false;
    };
    return {map, w, h, tile, anyPassable, region};
  }
  const rail = original(130);
  const { x, y } = rail.map.events.get(2);
  assert.deepEqual([x,y,rail.tile(x,y,2)], [8,30,739]);
  assert.equal(rail.anyPassable(x,y), false);
  assert.equal(rail.anyPassable(8,32), true);
  assert.ok(clockStairs(157,original(157)));
  assert.ok(clockStairs(160,original(160)));
  const bridge = original(159);
  const support = [];
  hiddenWalk(bridge,(...args) => support.push(args));
  assert.deepEqual(support, [[36,28,30,2,-1,0]]);
  let drops = 0;
  for (let y = 0; y < bridge.h; y++) for (let x = 0; x < bridge.w; x++)
    if (bridge.region(x,y) === 7) drops++;
  assert.equal(drops, 103);
});
