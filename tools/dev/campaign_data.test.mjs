// Route assumptions from the original database. These are not gameplay checks.
import assert from 'node:assert/strict';
import { existsSync, readFileSync } from 'node:fs';
import { join } from 'node:path';
import { test } from 'node:test';
import { fileURLToPath } from 'node:url';

const root = fileURLToPath(new URL('../../', import.meta.url));
const data = join(process.env.BS2_GAME_DIR || join(root, 'gamedata'), 'Data');
if (!existsSync(join(data, 'CommonEvents.rvdata2'))) {
  test('campaign database', { skip: 'No BS2 game data' }, () => {});
} else {
  const { loadMarshal } = await import('../../vendor/bs2vr/BLACKSOULS_VR/app/src/marshal.js');
  const load = name => loadMarshal(readFileSync(join(data, name + '.rvdata2')));
  const common = load('CommonEvents');
  const pages = (map, event) => load('Map' + String(map).padStart(3, '0')).events.get(event).pages;

  // Check commands in sequence, leaving unrelated dialogue and animation free to change.
  function sequence(page, ...commands) {
    let cursor = 0;
    for (const [code, ...params] of commands) {
      const index = page.list.findIndex((c, i) => i >= cursor && c.code === code &&
        params.every((p, j) => p === c.parameters[j]));
      assert.ok(index >= 0, 'missing ' + [code, ...params] + ' after #' + (cursor - 1));
      cursor = index + 1;
    }
  }

  test('the thief receives a dagger and souls through normal creation, and the door consumes the key', () => {
    const system = load('System');
    assert.deepEqual([system.start_map_id, system.start_x, system.start_y], [185, 8, 6]);
    sequence(pages(7, 4)[0], [129, 3, 0, 0], [125, 0, 0, 1000]);
    assert.equal(load('Actors')[3].equips[0], 112);
    sequence(pages(1, 9)[0], [126, 68, 0, 0, 1], [122, 38, 38, 1, 0, 1]);
    sequence(pages(1, 6)[4], [126, 68, 1, 0, 1], [201, 0, 1, 15, 43], [121, 515, 515, 0]);
    const cheshire = pages(51, 95);
    sequence(cheshire[3], [126, 49, 0, 0, 1]);
    const afterBoss = cheshire[6].condition;
    assert.ok(afterBoss.variable_valid && afterBoss.variable_id === 11 && afterBoss.variable_value === 1);
  });

  test('street pickups, Holmes before V11=2 and no direct item removal in CE36', () => {
    for (const event of [33, 34]) sequence(pages(2, event)[0], [126, 36, 0, 0, 1], [122, 38, 38, 1, 0, 1]);
    const holmes = pages(2, 59);
    sequence(holmes[1], [126, 3, 0, 0, 3]);
    const gone = holmes[5].condition;
    assert.ok(gone.variable_valid && gone.variable_id === 11 && gone.variable_value === 2);
    sequence(pages(2, 28)[0], [126, 18, 0, 0, 1]);
    sequence(pages(2, 61)[0], [126, 49, 0, 0, 5]);
    assert.ok(!common[36].list.some(c => c.code === 126));
  });

  test('ore before and after T174, and the dagger upgrade at the merchant', () => {
    sequence(pages(51, 54)[0], [126, 26, 0, 0, 1], [122, 38, 38, 1, 0, 1]);
    sequence(pages(2, 27)[0], [126, 26, 0, 0, 1]);
    sequence(pages(101, 5)[1], [402, 1], [117, 7], [355, 'SceneManager.call(Scene_ItemSynthesis)']);
    sequence(common[7], [111, 9, 112, true], [355, 'w_recipe_switch_on(113)']);
    const weapons = load('Weapons');
    assert.deepEqual([112, 113].map(id => [weapons[id].params[2], weapons[id].params[6]]), [[8, 20], [13, 30]]);
  });

  test('merchant gift before the street items funds the level without the boss soul', () => {
    const merchant = pages(101, 5)[1];
    sequence(merchant, [117, 14], [111, 7, 0, 1], [111, 0, 236, 1], [121, 236, 236, 0], [125, 0, 0, 500]);
    const items = load('Items');
    for (const [id, ce, souls] of [[35, 19, 50], [36, 20, 200]]) {
      assert.ok(items[id].consumable && items[id].effects.some(e => e.code === 44 && e.data_id === ce));
      sequence(common[ce], [125, 0, 0, souls]);
    }
    sequence(common[35], [103, 26, 6], [315, 1, 14, 0, 1, 26], [125, 1, 1, 26]);
    const [basis, extra, a, b] = load('Classes')[load('Actors')[3].class_id].exp_params;
    const threshold = lv => Math.round(basis * (lv - 1) ** (0.9 + a / 250) * lv * (lv + 1) /
      (6 + lv * lv / 50 / b) + (lv - 1) * extra);
    assert.deepEqual([threshold(5), threshold(6), threshold(7)], [548, 942, 1485]);
    assert.ok(500 + 2 * 200 < threshold(6) && 500 + 2 * 200 + 50 >= threshold(6));
  });

  test('patrol order, normal boss form and dungeon exit', () => {
    const troops = load('Troops');
    const enemies = load('Enemies');
    let souls = 0;
    for (const [event, troop, enemy] of [[13, 1, 1], [14, 1, 1], [16, 4, 5]]) {
      sequence(pages(51, event)[0], [301, 0, troop]);
      assert.deepEqual(troops[troop].members.map(m => m.enemy_id), [enemy]);
      souls += enemies[enemy].gold;
    }
    assert.equal(souls, 434);
    sequence(pages(51, 33)[0], [201, 0, 52, 18, 39], [121, 29, 29, 0]);
    assert.equal(troops[174].members[0].enemy_id, 185);
    sequence(troops[174].pages[1], [336, 0, 184], [339, 0, 0, 52, -1]);
    for (const p of pages(52, 23).slice(0, 2)) {
      sequence(p, [301, 0, 174, false, true], [601], [121, 56, 56, 0],
        [122, 11, 11, 1, 0, 1], [603], [117, 11]);
    }
    sequence(pages(52, 18)[0], [201, 0, 2, 70, 26]);
  });

  test('first defeat and ashes have different soul recovery and bonfire unlocks', () => {
    sequence(common[11], [122, 39, 39, 1, 0, 1], [125, 1, 1, 19], [121, 69, 69, 0],
      [111, 0, 28, 1], [121, 28, 28, 0], [121, 127, 127, 0], [121, 128, 128, 0],
      [201, 0, 101, 21, 32], [122, 31, 31, 0, 3, 7, 0]);
    sequence(common[32], [125, 0, 1, 19], [121, 69, 69, 1]);
    const shortcut = pages(51, 8)[1];
    assert.equal(shortcut.condition.switch1_id, 29);
    sequence(shortcut, [201, 0, 51, 17, 7]);
    sequence(common[36], [125, 1, 1, 27], [201, 0, 101, 21, 32], [121, 28, 28, 0]);
    for (const flag of [69, 127, 128]) {
      assert.ok(!common[36].list.some(c => c.code === 121 && c.parameters[0] <= flag &&
        c.parameters[1] >= flag && c.parameters[2] === 0));
    }
    sequence(pages(101, 2)[0], [121, 127, 127, 0], [121, 128, 128, 0]);
    sequence(pages(2, 2)[0], [121, 130, 130, 0]);
  });

  test('the mirror at low SEN increments V9 before S178 and hides the chase', () => {
    const [normal, hidden] = pages(2, 58);
    const count = [122, 9, 9, 1, 0, 1];
    sequence(normal, [121, 178, 178, 0]);
    assert.ok(!normal.list.some(c => c.code === 122 && c.parameters[0] === 9));
    assert.ok(hidden.condition.switch1_valid && hidden.condition.switch1_id === 14);
    sequence(hidden, count, [121, 178, 178, 0]);
    const chase = pages(2, 49);
    sequence(chase[1], [301, 0, 176]);
    assert.equal(chase[1].condition.switch1_id, 178);
    const safe = chase[3].condition;
    assert.ok(safe.variable_valid && safe.variable_id === 9 && safe.variable_value === 1);
    assert.ok(!chase[3].list.some(c => c.code === 301));
    const nod = pages(101, 9)[0].condition;
    assert.ok(nod.variable_valid && nod.variable_id === 11 && nod.variable_value === 1);
  });

  test('the ward requires 22 closed-door attempts at normal SEN and unlocks a new bonfire', () => {
    sequence(pages(5, 23)[0], [201, 0, 12, 14, 23]);
    const [closed, open, low] = pages(12, 3);
    sequence(closed, [122, 34, 34, 1, 0, 1]);
    assert.ok(open.condition.variable_valid && open.condition.variable_id === 34 && open.condition.variable_value === 22);
    assert.equal(low.condition.switch1_id, 14);
    for (const page of [open, low]) sequence(page, [201, 0, 66, 21, 43]);
    sequence(pages(66, 30)[0], [121, 131, 131, 0]);
  });

  test('the library chest can exchange I273 for W288 before the park investment', () => {
    const items = load('Items');
    const carried = [1, 2, 3, 18, 35, 36, 49, 67, 273];
    assert.deepEqual(carried.filter(id => items[id].itype_id === 2), [67, 273]);
    assert.equal(items[67].consumable, false);
    const [chest, vendor] = pages(101, 12);
    sequence(chest, [121, 31, 31, 0]);
    assert.equal(vendor.condition.switch1_id, 31);
    sequence(vendor, [104, 15], [111, 1, 15, 0, 273, 0], [126, 273, 1, 0, 1], [127, 288, 0, 0, 1]);
    assert.equal(load('Weapons')[288].params[2], 21);
  });

  test('the east route pays for two locked doors and recovers the key inside the park', () => {
    sequence(common[23], [125, 0, 0, 1000]);
    const items = load('Items');
    assert.ok(items[273].effects.some(effect => effect.code === 44 && effect.data_id === 23));
    assert.equal(items[47].price, 1000);
    sequence(common[14], [111, 1, 11, 0, 1, 0], [302, 0, 3], [605, 0, 30], [605, 0, 51],
      [605, 0, 4], [605, 0, 5], [605, 0, 18], [605, 0, 47]);
    for (const [map, door] of [[5, 21], [6, 3]]) {
      const page = pages(map, door)[1];
      assert.equal(page.condition.item_id, 47);
      sequence(page, [126, 47, 1, 0, 1]);
    }
    sequence(pages(5, 13)[0], [126, 47, 0, 0, 1]);
    sequence(common[206], [201, 0, 4, 6, 1]);
    sequence(pages(4, 6)[0], [201, 0, 6, 37, 73]);
    sequence(pages(6, 40)[0], [126, 47, 0, 0, 1]);
    sequence(pages(6, 12)[0], [201, 0, 8, 36, 71], [111, 0, 182, 0], [411], [121, 182, 182, 0],
      [122, 11, 11, 1, 0, 1]);
  });

  test('west exit, optional book before the pack and one conditional tale on victory', () => {
    sequence(common[205], [201, 0, 58, 78, 27]);
    const book = pages(58, 16)[0];
    assert.equal(book.condition.switch1_id, 4);
    sequence(book, [402, 0], [121, 60, 60, 0]);
    assert.deepEqual(load('Troops')[175].members.map(m => m.enemy_id), [186, 11, 11]);
    for (const id of [17, 21, 22]) sequence(pages(58, id)[0], [301, 0, 175], [601], [121, 59, 59, 0],
      [117, 12], [111, 0, 60, 0], [126, 197, 0, 0, 1], [122, 11, 11, 1, 0, 1], [603], [117, 11]);
    sequence(pages(58, 6)[0], [201, 0, 33, 68, 93]);
    sequence(pages(33, 14)[0], [121, 137, 137, 0]);
  });
  test('second gift opens the red door and allows meeting the knight before S178', () => {
    sequence(pages(51, 95)[3], [402, 1], [126, 47, 0, 0, 1]);
    const door = pages(51, 3)[1];
    assert.equal(door.condition.item_id, 47);
    sequence(door, [123, 'C', 0], [126, 47, 1, 0, 1], [201, 0, 53, 23, 78]);
    sequence(pages(53, 13)[0], [121, 129, 129, 0]);
    const knight = pages(53, 11);
    sequence(knight[0], [123, 'A', 0], [122, 97, 97, 1, 0, 1]);
    assert.equal(knight[3].condition.switch1_id, 178);
    sequence(pages(53, 33)[0], [121, 9, 9, 1], [121, 10, 10, 0], [201, 0, 55, 13, 96]);
    sequence(pages(55, 3)[0], [121, 9, 9, 0], [121, 10, 10, 1]);
  });
  test('ward lever enables ghosts and a return bone reaches the saved fire', () => {
    sequence(pages(66, 40)[0], [126, 18, 0, 0, 1]);
    sequence(pages(66, 24)[0], [201, 0, 67, 53, 23]);
    sequence(pages(67, 16)[0], [126, 42, 0, 0, 1], [122, 38, 38, 1, 0, 1]);
    sequence(pages(67, 17)[0], [126, 27, 0, 0, 1], [122, 38, 38, 1, 0, 1]);
    sequence(pages(67, 21)[0], [402, 0], [121, 84, 84, 0], [121, 42, 42, 0]);
    for (const id of [41, 43, 45]) assert.equal(pages(67, id)[0].condition.switch1_id, 84);
    assert.equal(pages(66, 25)[0].condition.switch1_id, 84);
    sequence(common[3], [201, 1, 31, 29, 30]);
    sequence(common[26], [125, 0, 0, 5000]);
  });
  test('Blackwell has a shop before the bridge and the dog guards three ore shards', () => {
    const doctor = pages(5, 56);
    sequence(doctor[0], [402, 0], [121, 176, 176, 0]);
    assert.equal(doctor[1].condition.switch1_id, 176);
    sequence(doctor[1], [402, 0], [302, 0, 48], [605, 0, 6]);
    assert.equal(load('Items')[6].price, 200);
    assert.equal(doctor[2].condition.switch1_id, 15);
    assert.equal(doctor[3].condition.switch1_id, 59);
    sequence(pages(5, 57)[0], [121, 37, 37, 0]);
    sequence(pages(5, 58)[1], [301, 0, 16], [601], [121, 38, 38, 0]);
    assert.deepEqual(load('Troops')[16].members.map(m => m.enemy_id), [11]);
    sequence(pages(5, 158)[0], [126, 26, 0, 0, 3]);
    sequence(common[7], [355, 'w_recipe_switch_on(113)'], [655, 'w_recipe_switch_on(114)']);
    assert.deepEqual(load('Weapons')[114].params, [0, 0, 18, 0, 0, 0, 40, 0]);
  });
  test('CE14 has four extra messages before the gift at normal first-boss progress', () => {
    sequence(common[14], [111, 1, 11, 0, 1, 1], [111, 0, 172, 0], [411], [101], [101],
      [111, 0, 598, 1], [111, 0, 173, 1], [213, 9, 8], [101], [213, 5, 6], [101], [121, 172, 172, 0]);
  });
}
