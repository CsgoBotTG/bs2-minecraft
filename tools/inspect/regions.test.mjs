import { test } from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { regionFor } from '../lib/regions/index.mjs';
import { cathedral } from '../lib/regions/crown/cathedral.mjs';
import { castle } from '../lib/regions/crown/castle.mjs';
import { duchess } from '../lib/regions/crown/duchess.mjs';
import { market } from '../lib/regions/tide/market.mjs';
import { coast } from '../lib/regions/tide/coast.mjs';
import { queensland } from '../lib/regions/tide/queensland.mjs';

function chapter(number) {
  const url = new URL(`../../docs/reference/bs2-atlas/${number}.md`, import.meta.url);
  const ids = [...readFileSync(url, 'utf8').matchAll(/^## (\d+) ·/gm)].map(m => Number(m[1]));
  assert.ok(ids.length, `missing chapter ${number}`);
  return ids;
}

test('each regional pass only owns its assigned maps', () => {
  for (const [number, pass] of [[10, cathedral], [11, castle], [12, duchess], [14, queensland], [16, coast]])
    for (const id of chapter(number)) assert.equal(regionFor(id), pass, `map ${id}`);
  for (const id of chapter(13)) assert.ok([market, coast].includes(regionFor(id)), `map ${id}`);
  assert.equal(regionFor(86), market);
  assert.equal(regionFor(26), coast);
});

test('maps outside the assigned chapters skip regional edits', () => {
  const assigned = new Set([10,11,12,13,14,16].flatMap(chapter));
  for (let id = 1; id <= 410; id++)
    if (!assigned.has(id)) assert.equal(regionFor(id), undefined, `map ${id}`);
});
