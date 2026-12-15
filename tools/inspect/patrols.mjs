import fs from 'node:fs';
import { pathToFileURL } from 'node:url';

const marker = /^\S+ jvm_ms=(\d+) (jvm|jvm_exit|story_enemy_spawn|symbol_blocked|story_patrol)(?: (.*))?$/;
const patrols51 = [
  {event: '14', troop: '1', enemy: '1'},
  {event: '16', troop: '4', enemy: '5'},
];

export function readPatrolLog(log) {
  const rows = [], starts = [], exits = [];
  let limited = false;
  for (const [index, line] of log.split(/\r?\n/).entries()) {
    if (/^\S+ log_limit reached$/.test(line)) limited = true;
    const match = marker.exec(line);
    if (!match) continue;
    const [, ms, kind, details = ''] = match;
    const fields = Object.fromEntries([...details.matchAll(/(?:^| )(\w+)=(\S+)/g)]
      .map(([, key, value]) => [key, value]));
    const row = {line: index + 1, ms, kind, fields};
    if (kind === 'jvm') starts.push(row);
    else if (kind === 'jvm_exit') exits.push(row);
    else rows.push(row);
  }
  return {rows, starts, exits, limited};
}

export function formatPatrol({ms, kind, fields: f}) {
  const num = key => /^-?\d+$/.test(f[key]) ? f[key] : '?';
  const cell = key => /^-?\d+,-?\d+$/.test(f[key]) ? f[key] : '?';
  const head = `jvm_ms=${ms} ${kind} map=${num('map')} event=${num('event')}`;
  if (kind === 'symbol_blocked') return `${head} active=${num('active')} active_troop=${num('troop')} cell=${cell('cell')}`
    + ` player_cell=${cell('player_cell')} steps=${num('steps')} range=${num('range')} tick=${num('tick')}`;
  const encounter = `${head} troop=${num('troop')}`;
  if (kind === 'story_enemy_spawn') return `${encounter} enemy=${num('enemy')} member=${num('member')} tick=${num('tick')}`;
  const outcome = {0: 'victory', 1: 'escape', 2: 'defeat'}[num('result')] ?? 'unknown';
  return `${encounter} result=${num('result')} (${outcome})`;
}

export function checkOverlap({rows, starts, exits, limited}, reverse = false) {
  if (limited || starts.length !== 1 || exits.length !== 1 || exits[0].fields.dropped_events !== '0'
      || starts[0].line >= exits[0].line || rows.some(row => row.line < starts[0].line || row.line > exits[0].line)) {
    throw Error('Use one complete performance log with no dropped events');
  }

  const events = new Set(patrols51.map(patrol => patrol.event));
  const enemies = new Set(patrols51.map(patrol => patrol.enemy));
  const spawns = rows.filter(({kind, fields: f}) => kind === 'story_enemy_spawn'
    && ((f.map === '51' && events.has(f.event)) || (enemies.has(f.enemy) && (f.map === '51' || !/^\d+$/.test(f.map)))));
  const expected = reverse ? [...patrols51].reverse() : patrols51;
  for (const [index, patrol] of expected.entries()) {
    const spawn = spawns[index]?.fields;
    if (spawns.length !== expected.length || spawn?.map !== '51' || spawn.event !== patrol.event
        || spawn.troop !== patrol.troop || spawn.enemy !== patrol.enemy || spawn.member !== '0') {
      throw Error(`Expected one spawn per patrol on map 51 in order ${expected.map(p => p.event).join(',')}`);
    }
  }
  if (rows.some(({line, kind, fields: f}) => line < spawns[1].line
      && kind === 'story_patrol' && f.map === '51' && events.has(f.event))) {
    throw Error('A patrol resolved before the second spawn');
  }
}

if (process.argv[1] && import.meta.url === pathToFileURL(process.argv[1]).href) {
  try {
    const [file, mode, extra] = process.argv.slice(2);
    if (!file || extra || (mode && !['--overlap', '--overlap-reverse'].includes(mode))) {
      throw Error('Usage: node tools/inspect/patrols.mjs LOG [--overlap|--overlap-reverse]');
    }
    const log = readPatrolLog(fs.readFileSync(file, 'utf8'));
    if (!log.rows.length) throw Error('No matching BS2 patrol markers');
    for (const row of log.rows) console.log(formatPatrol(row));
    if (mode) {
      checkOverlap(log, mode === '--overlap-reverse');
      console.log('Patrol overlap passed');
    }
  } catch (e) {
    console.error(e.code ? 'Cannot read performance log' : e.message);
    process.exitCode = 1;
  }
}
