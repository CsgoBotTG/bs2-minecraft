import assert from 'node:assert/strict';
import { test } from 'node:test';
import { checkOverlap, formatPatrol, readPatrolLog } from './patrols.mjs';

const start = '2026-12-15T09:05:43.104460835Z jvm_ms=12400 jvm source=gradle';
const end = '2026-12-15T09:06:31.303863564Z jvm_ms=60607 jvm_exit dropped_events=0';
const hollowLegacy = '2026-12-15T09:06:21.142631631Z jvm_ms=50445 story_enemy_spawn enemy=1 member=0 boss=false tick=3312';
const hollow = hollowLegacy + ' map=51 event=14 troop=1';
const wolf = '2026-12-15T09:06:24.658503644Z jvm_ms=53961 story_enemy_spawn enemy=5 member=0 boss=false tick=3381 map=51 event=16 troop=4';
const blocked = '2026-12-15T09:06:24.658503644Z jvm_ms=53961 symbol_blocked map=51 event=16 cell=18,27 player_cell=18,29 steps=2 range=3 active=14 troop=1 tick=352';
const outcome = '2026-12-15T09:06:30.658503644Z jvm_ms=59961 story_patrol map=51 event=14 troop=1 result=1';
const session = (...markers) => readPatrolLog([start, ...markers, end].join('\r\n'));

test('reports legacy spawn and visibility markers in log order', () => {
  const rows = session(hollowLegacy, 'time gradle_ms=22 arbitrary private', blocked, outcome).rows;
  assert.deepEqual(rows.map(formatPatrol), [
    'jvm_ms=50445 story_enemy_spawn map=? event=? troop=? enemy=1 member=0 tick=3312',
    'jvm_ms=53961 symbol_blocked map=51 event=16 active=14 active_troop=1 cell=18,27 player_cell=18,29 steps=2 range=3 tick=352',
    'jvm_ms=59961 story_patrol map=51 event=14 troop=1 result=1 (escape)',
  ]);
});

test('formats outcome codes and restricts output to known fields', () => {
  for (const [result, description] of [[0, 'victory'], [1, 'escape'], [2, 'defeat'], [3, 'unknown']]) {
    const [row] = session(outcome.replace('result=1', `result=${result} other=/private`)).rows;
    assert.ok(formatPatrol(row).endsWith(`result=${result} (${description})`));
  }
  const [row] = session(blocked.replace('cell=18,27', 'cell=/private')).rows;
  assert.match(formatPatrol(row), / cell=\?/);
  assert.doesNotMatch(formatPatrol(row), /private/);
});

test('verifies exactly one spawn of each patrol in either requested order', () => {
  checkOverlap(session(hollow, wolf, outcome));
  checkOverlap(session(wolf, hollow, outcome), true);
  checkOverlap(session(hollow.replace('map=51', 'map=52'), hollow, wolf));
  assert.throws(() => checkOverlap(session(wolf, hollow)), /order 14,16/);
  assert.throws(() => checkOverlap(session(hollow, wolf), true), /order 16,14/);
});

test('rejects duplicate, missing, or incorrectly identified spawns', () => {
  for (const markers of [[hollow], [hollow, hollow, wolf], [wolf, hollow, wolf],
    [hollow, wolf, outcome, hollow], [hollowLegacy, wolf], [hollow, wolf, hollowLegacy],
    [hollow.replace('troop=1', 'troop=4'), wolf], [hollow, wolf.replace('event=16', 'event=17')],
    [hollow.replace('member=0', 'member=1'), wolf]]) {
    assert.throws(() => checkOverlap(session(...markers), markers[0] === wolf), /Expected one spawn per patrol/);
  }
});

test('rejects sequential encounters and incomplete or concatenated sessions', () => {
  assert.throws(() => checkOverlap(session(hollow, outcome, wolf)), /resolved before the second spawn/);
  for (const markers of [[start, hollow, wolf], [hollow, start, wolf, end], [start, hollow, end, wolf],
    [start, hollow, wolf, end.replace('dropped_events=0', 'dropped_events=1')],
    [start, hollow, wolf, 'time log_limit reached', end], [start, hollow, wolf, end, start, end]]) {
    assert.throws(() => checkOverlap(readPatrolLog(markers.join('\n'))), /one complete performance log/);
  }
});
