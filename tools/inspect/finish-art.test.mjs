import { test } from 'node:test';
import assert from 'node:assert/strict';
import { finishArt, registerArt } from '../lib/art/index.mjs';

test('unassigned maps retain their original regional scenery by identity', () => {
  const scene = [{detail:true}];
  for (const id of [7, 110, 203, 304, 310, 353]) assert.equal(finishArt(id, {}, scene), scene);
});

test('a single artist receives the regional result and both geometry helpers', () => {
  const draw = (...args) => args;
  assert.throws(() => registerArt([[[2,3],draw],[[3],draw]]), /map 3/);
  const finish = registerArt([[[2,3],draw]]);
  const input = [2, {}, [{detail:true}], () => {}, () => {}];
  assert.deepEqual(finish(...input), input);
});
