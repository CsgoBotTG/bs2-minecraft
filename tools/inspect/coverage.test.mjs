import assert from 'node:assert/strict';
import fs from 'node:fs';
import { START_MAPS } from '../lib/start-maps.mjs';
import { test } from 'node:test';
import { counts, handlers } from './coverage.mjs';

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
