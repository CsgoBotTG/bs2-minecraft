import { test } from 'node:test';
import assert from 'node:assert/strict';
import { movesOnPage } from '../lib/event-route.mjs';

test('172/e46 must fade via CE40 instead of leaving a permanent picture in the doorway', () => {
  const page = {move_type:0, graphic:{character_name:'!Flame', character_index:7},
    list:[{code:102, parameters:[['Шагнуть внутрь', 'Уйти'], 2]}, {code:117, parameters:[40]}]};
  assert.ok(movesOnPage(page, 46));
  assert.ok(!movesOnPage({...page, list:[]}, 46));
  assert.ok(!movesOnPage({...page, graphic:{...page.graphic, character_index:6}}, 46));
  const route = id => ({...page, list:[{code:205, parameters:[id]}]});
  assert.ok(movesOnPage(route(0), 46));
  assert.ok(movesOnPage(route(46), 46));
  assert.ok(!movesOnPage(route(45), 46));
});
