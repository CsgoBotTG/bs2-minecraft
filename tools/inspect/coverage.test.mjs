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

test('each world addition has a directed path from start and all direct exits stay inside', () => {
  const selected = new Set(WORLD_MAPS);
  assert.equal(selected.size, WORLD_MAPS.length);
  assert.deepEqual(WORLD_MAPS.slice(0, START_MAPS.length), START_MAPS);
  for (const id of [153, 9, 155, 43, 47, 86, 31, 26, 201, 28, 33, 36, 41, 39, 87, 88, 89, 90, 74, 165, 202, 137, 144, 75, 116, 117, 11, 197, 274, 304, 310, 336, 340, 353, 378, 386, 408, 49])
    assert.ok(selected.has(id), `missing map ${id}`);

  // The atlas records potential transfers across all pages, independent of story conditions.
  const rows = file => fs.readFileSync(new URL(`../../docs/reference/bs2-atlas/${file}.tsv`, import.meta.url), 'utf8')
    .trimEnd().split(/\r?\n/).slice(1).map(line => line.split('\t'));
  const edges = new Map();
  function link(from, to) {
    if (!edges.has(from)) edges.set(from, new Set());
    edges.get(from).add(to);
  }
  for (const [source, , , , , , , destination] of rows('transfers')) {
    const id = Number(destination.split('(')[0]);
    const map = Number(source.split('/')[0]);
    if (selected.has(map) && id > 0) assert.ok(selected.has(id), `uncovered transfer ${map}->${id}`);
    if (selected.has(id)) link(source.split('/')[0], String(id));
  }
  // Lutwidge 5 uses region-triggered common events for its street exits.
  for (const [map, , ce] of rows('regions')) link(map, `CE${ce}`);
  // 378 enables the house navigation events via S947, S958 and S960.
  link('378','CE354');
  link('378','CE357');
  const reached = new Set(START_MAPS.map(String));
  for (const location of reached) for (const next of edges.get(location) ?? []) reached.add(next);
  assert.deepEqual(WORLD_MAPS.slice(START_MAPS.length).filter(id => !reached.has(String(id))), []);
});
