import { test } from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import { loadMarshal } from '../../vendor/bs2vr/BLACKSOULS_VR/app/src/marshal.js';
import { blow, data, database, hero, hole, income, routes, street, threshold } from './progression-routes.mjs';

test('CE35 conversion thresholds, including a partial level', () => {
  const params = [30, 0, 10, 10];
  assert.equal(threshold(params, 1), 0);
  assert.ok(threshold(params, 4) <= 500 && threshold(params, 5) > 500);
  assert.equal(threshold(params, 99), 863446);
});

test('the experimental tail preserves upgrades and defense order at both knees', () => {
  assert.equal(blow(495, 990), 1);
  assert.equal(blow(496, 990), 4);
  assert.equal(blow(40, 30, true), 100);
  assert.ok(blow(495, 990, true) > 1);
  assert.ok(blow(500, 10, true) < blow(500, 10));
  for (const atk of [1, 25, 250, 495, 500, 990]) {
    for (let def = 0; def <= 1000; def++) {
      const value = blow(atk, def, true);
      assert.ok(value >= 1 && value <= blow(atk + 1, def, true));
      assert.ok(value >= blow(atk, def + 1, true));
    }
  }
});

const skip = !fs.existsSync(path.join(data, 'Enemies.rvdata2'));
test('database and map samples count each encounter once', { skip }, () => {
  const db = database();
  const map = id => loadMarshal(fs.readFileSync(path.join(data, 'Map' + id + '.rvdata2')));
  function troops(id, events) {
    const m = map(id);
    return events.map(ev => {
      const choices = m.events.get(ev).pages.flatMap(p => p.list.filter(c => c.code === 301).map(c => c.parameters[1]));
      assert.equal(new Set(choices).size, 1);
      return choices[0];
    });
  }
  assert.deepEqual([...troops('051', [11,12,13,14,15,16,52]), ...troops('052', [9])], hole);
  assert.deepEqual(troops('005', [35,36,37,38,58,82,83,85,88,110,111,112,113,116,124,125,127,122,123,8]), street);
  assert.deepEqual([income(db, hole), income(db, street)], [886, 4120]);
  assert.equal(db.Enemies.filter(e => e && e.exp > 0).length, 0);
  assert.equal(db.Enemies.filter(e => e && e.gold > 0).length, 432);
  assert.equal(db.Skills[1].damage.formula, 'a.atk * 4 - b.def * 2');
});

test('Thief gift, oath, CE225, weapon and co-op scaling', { skip }, () => {
  const db = database();
  const gift = hero(db, 3, 500, { nod: true });
  assert.deepEqual([gift.level, gift.stats[0], gift.flask], [4, 799, 1]);
  assert.equal(hero(db, 3, 500).flask, .5);
  assert.equal(db.Items[11].price, 5000);
  assert.equal(hero(db, 3, 0, { red: 1 }).stats[2], 20);
  assert.equal(hero(db, 3, 5000, { weapon: 113 }).stats[2], 39);
  for (let actor = 2; actor <= 10; actor++) {
    const rows = routes(db, actor);
    const [solo, pair] = rows.at(-1).probes;
    assert.deepEqual([solo.hit, pair.hit], [1, 1]);
    assert.equal(pair.pool, solo.pool * 1.6);
    assert.equal(solo.raw, pair.raw);
    assert.ok(routes(db, actor, true).at(-1).probes[0].hit > 1);
  }
});
