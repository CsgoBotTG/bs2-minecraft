import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import { test } from 'node:test';
import { fileURLToPath } from 'node:url';

const root = fileURLToPath(new URL('../../', import.meta.url));
const data = path.resolve(process.env.BS2_GAME_DIR || path.join(root, 'gamedata'), 'Data');

test('Rabbit Hole symbols have independent direct 301 branches and distinct rewards', {
  skip: !fs.existsSync(path.join(data, 'Map051.rvdata2'))
}, async () => {
  const { loadMarshal, bytesToString } = await import('../../vendor/bs2vr/BLACKSOULS_VR/app/src/marshal.js');
  const read = name => loadMarshal(fs.readFileSync(path.join(data, name + '.rvdata2')));
  const value = x => x instanceof Uint8Array ? bytesToString(x) : x;
  const commands = page => page.list.map(c => [c.indent, c.code, ...c.parameters.map(value)]);
  const events = read('Map051').events;
  const troops = read('Troops');
  const enemies = read('Enemies');
  for (const [id, x, y, symbol, troop, enemy] of [
    [13, 18, 46, 2, 1, 1], [14, 17, 32, 2, 1, 1], [16, 18, 27, 1, 4, 5]
  ]) {
    const event = events.get(id);
    const [page, fled, won] = event.pages;
    assert.deepEqual([event.x, event.y, page.trigger], [x, y, 2]);
    assert.ok(!Object.entries(page.condition).some(([k, v]) => k.endsWith('_valid') && v));
    assert.equal(value(page.move_route.list.find(c => c.code === 45).parameters[0]),
      `enable_symbol_encount(${symbol})`);
    assert.deepEqual(commands(page), [
      [0, 117, 49], [0, 301, 0, troop, true, true],
      [0, 601], [1, 123, 'D', 0], [1, 0],
      [0, 602], [1, 123, 'B', 0], [1, 0],
      [0, 603], [1, 117, 11], [1, 0], [0, 604], [0, 0]
    ], `51/e${id}`);
    for (const [branch, key, frames] of [[fled, 'B', 240], [won, 'D', 600]]) {
      assert.deepEqual([branch.trigger, branch.condition.self_switch_valid,
        value(branch.condition.self_switch_ch)], [4, true, key]);
      assert.deepEqual(branch.list[0].parameters[1].list.find(c => c.code === 15).parameters, [frames]);
      assert.deepEqual(commands(branch).at(-2), [0, 123, key, 1]);
    }
    assert.deepEqual(troops[troop].members.map(m => [m.enemy_id, m.hidden]), [[enemy, false]]);
  }
  assert.equal(troops[4].pages[0].condition.turn_ending, true);
  assert.deepEqual(commands(troops[4].pages[0]).filter(c => c[1] === 336),
    [[1, 336, 0, 7], [1, 336, 0, 5]]);
  for (const [id, gold, drops] of [
    [1, 48, [[1, 21, 5]]], [5, 338, [[1, 13, 5], [1, 3, 1]]], [7, 338, [[1, 13, 5], [1, 3, 1]]]
  ]) {
    assert.equal(enemies[id].gold, gold);
    assert.deepEqual(enemies[id].drop_items.filter(d => d.kind).map(d => [d.kind, d.data_id, d.denominator]), drops);
  }
});
