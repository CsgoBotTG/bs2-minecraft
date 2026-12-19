import assert from 'node:assert/strict';
import fs from 'node:fs';
import { START_MAPS, WORLD_MAPS } from '../lib/start-maps.mjs';
import { test } from 'node:test';
import { counts, handlers, outsideTransfers } from './coverage.mjs';

test('only top-level event commands are inventoried', () => {
  const kinds = handlers(`private void step() {
        switch (c.code()) {
            case 101 -> {
                switch (n) {
                    case 4 -> something();
                }
            }
            case 301 -> start();
            case 355 -> script();
            case 206, 352 -> {}
            case 108 -> {}
        }
    }`.replaceAll('\n', '\r\n'));
  assert.deepEqual(counts([101, 101, 4, 352, 108, 355], kinds),
    { missing: { 4: 1 }, branch: { 101: 2 }, structural: { 108: 1 }, partial: { 355: 1 }, empty: { 352: 1 } });
  assert.throws(() => handlers('switch (x) {}'));
});

test('the actual command switch includes partial and empty branches', () => {
  const file = new URL('../../mod/src/main/java/dev/bs2mc/story/Interpreter.java', import.meta.url);
  const kinds = handlers(fs.readFileSync(file, 'utf8'));
  assert.equal(kinds.get(251), 'branch');
  assert.equal(kinds.get(352), 'empty');
  assert.equal(kinds.get(204), 'partial');
  assert.equal(kinds.get(121), 'branch');
  assert.equal(kinds.has(4), false);
});

test('the start selection uses distinct valid IDs and includes the opening and hub', () => {
  assert.equal(new Set(START_MAPS).size, START_MAPS.length);
  assert.ok(START_MAPS.every(id => Number.isInteger(id) && id > 0 && id <= 999));
  for (const id of [185, 7, 110, 1, 51, 52, 101, 2, 5, 12, 66, 67, 68, 69, 22, 85, 20, 21, 70, 50, 176, 151, 48, 171, 172, 175]) assert.ok(START_MAPS.includes(id));
});

test('outside transfers count each directed exit once across pages and tiles', () => {
  assert.deepEqual(outsideTransfers([8, 153], [[8, 153], [153, 9], [153, 9], [9, 155], [9, 153]]), ['153->9']);
});

test('world includes the start set and the expected regional maps', () => {
  const selected = new Set(WORLD_MAPS);
  assert.equal(START_MAPS.length, 67);
  assert.equal(selected.size, 306);
  assert.equal(selected.size, WORLD_MAPS.length);
  assert.deepEqual(WORLD_MAPS.slice(0, START_MAPS.length), START_MAPS);
  for (const id of [153, 9, 155, 43, 47, 86, 31, 26, 201, 28, 33, 36, 41, 39, 87, 88, 89, 90, 74, 165, 202, 137, 144, 75, 116, 117, 11, 197, 274, 304, 310, 336, 340, 353, 378, 386, 408, 49])
    assert.ok(selected.has(id), `missing map ${id}`);
});
