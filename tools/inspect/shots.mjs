// Read only BS2 shot markers. A server sample can arrive after the next image or never arrive at all.
import fs from 'node:fs';
import { pathToFileURL } from 'node:url';

export function shots(log) {
  const frames = new Map(), targets = new Map();
  for (const line of log.split(/\r?\n/)) {
    const match = /^\S+ jvm_ms=([0-9]+) (shot|shot_target) (.+)$/.exec(line);
    if (!match) continue;
    const fields = Object.fromEntries(match[3].split(' ').map(item => item.split('=')));
    if (!/^[1-9]\d*$/.test(fields.id)) continue;
    const table = match[2] === 'shot' ? frames : targets;
    if (table.has(fields.id)) throw Error('Duplicate marker ' + fields.id + '. Use a single session log.');
    table.set(fields.id, {...fields, ms: +match[1]});
  }
  return [...frames.values()].map(frame => ({frame, target: targets.get(frame.id)}));
}

function number(value) {
  return /^-?\d+(?:\.\d+)?$/.test(value) ? value : '?';
}

export function format({frame: f, target: t}) {
  const cell = /^\d+,\d+$/.test(f.cell) ? f.cell : '?';
  const tag = /^(?:bs2mc_(?:front|side|step_\d+)|\d{4}-\d\d-\d\d_\d\d\.\d\d\.\d\d(?:_\d+)?)$/.test(f.tag) ? f.tag : 'custom';
  const head = '#' + f.id + ' ' + tag + ' map=' + number(f.map) + ' cell=' + cell
    + ' look=' + number(f.yaw) + ',' + number(f.pitch) + ' fps=' + number(f.fps);
  if (!t) return head + (f.host === 'false' ? ' remote' : ' no_sample');
  if (t.status !== 'sampled') return head + (t.status === 'moved' ? ' moved' : ' unknown');
  const flag = v => v === 'true' ? 'yes' : v === 'false' ? 'no' : '?';
  return head + ' sprite=' + number(t.sprite) + ' action=' + number(t.action) + ' page=' + number(t.page)
    + ' busy=' + flag(t.busy) + ' event=' + number(t.running_map) + '/' + number(t.running_event)
    + ' troop=' + number(t.troop) + ' V11=' + number(t.v11) + ' SEN=' + number(t.v38)
    + ' god=' + flag(t.god) + ' delay_ms=' + (t.ms - f.ms);
}

if (process.argv[1] && import.meta.url === pathToFileURL(process.argv[1]).href) {
  try {
    const [file, id, extra] = process.argv.slice(2);
    if (!file || extra || (id && !/^[1-9]\d*$/.test(id))) throw Error('Usage: node tools/inspect/shots.mjs LOG [ID]');
    const rows = shots(fs.readFileSync(file, 'utf8')).filter(row => !id || row.frame.id === id);
    if (!rows.length) throw Error('No matching BS2 shot markers');
    for (const row of rows) console.log(format(row));
  } catch (e) {
    console.error(e.code ? 'Cannot read performance log' : e.message);
    process.exitCode = 1;
  }
}
