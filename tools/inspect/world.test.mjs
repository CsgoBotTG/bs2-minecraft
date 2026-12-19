import assert from 'node:assert/strict';
import fs from 'node:fs';
import { START_MAPS, WORLD_MAPS } from '../lib/start-maps.mjs';
import { test } from 'node:test';

test('each world addition has a directed path from start and all direct exits stay inside', () => {
  const selected = new Set(WORLD_MAPS);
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
