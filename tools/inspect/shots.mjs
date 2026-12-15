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

function position(value) {
  const xyz = value?.split(',');
  return xyz?.length === 3 ? xyz.map(number).join(',') : '?';
}

export function format({frame: f, target: t}) {
  const cell = /^\d+,\d+$/.test(f.cell) ? f.cell : '?';
  const tag = /^(?:bs2mc_(?:front|side|step_\d+)|\d{4}-\d\d-\d\d_\d\d\.\d\d\.\d\d(?:_\d+)?)$/.test(f.tag) ? f.tag : 'custom';
  let head = '#' + f.id + ' ' + tag + ' map=' + number(f.map) + ' cell=' + cell
    + ' look=' + number(f.yaw) + ',' + number(f.pitch) + ' fps=' + number(f.fps);
  if (f.camera !== undefined) {
    head += ' pos=' + position(f.pos) + ' camera=' + position(f.camera)
      + ' camera_look=' + number(f.camera_yaw) + ',' + number(f.camera_pitch);
  }
  if (!t) return head + (f.host === 'false' ? ' remote' : ' no_sample');
  if (t.status !== 'sampled') return head + (t.status === 'moved' ? ' moved' : ' unknown');
  const flag = v => v === 'true' ? 'yes' : v === 'false' ? 'no' : '?';
  return head + ' sprite=' + number(t.sprite) + ' action=' + number(t.action) + ' page=' + number(t.page)
    + ' busy=' + flag(t.busy) + ' event=' + number(t.running_map) + '/' + number(t.running_event)
    + ' troop=' + number(t.troop) + ' V11=' + number(t.v11) + ' SEN=' + number(t.v38)
    + ' god=' + flag(t.god) + ' delay_ms=' + (t.ms - f.ms);
}

// A camera check, not an image comparison. A missing skyline still needs a look at the PNGs.
export function checkFlyover(rows) {
  const door = rows.findIndex(({frame: f}) => f.map === '52' && f.cell === '18,7');
  if (door < 0) throw Error('Missing departure shot at 52 (18,7)');
  const frames = rows.slice(door + 1).map(row => row.frame).filter(f => /^bs2mc_step_\d+$/.test(f.tag));
  if (frames.length < 6 || frames.some(f => f.map !== '2' || f.cell !== '70,26'
      || [f.yaw, f.pitch, f.camera_yaw, f.camera_pitch].some(v => number(v) === '?')))
    throw Error('Missing camera or unexpected position at 2 (70,26)');
  const wrap = a => a - 360 * Math.round(a / 360);
  if (frames.some(f => Math.abs(wrap(+f.yaw - 180)) > 1 || Math.abs(+f.pitch) > 1))
    throw Error('Player turned during flyover');
  const normal = f => Math.abs(wrap(+f.camera_yaw - f.yaw)) < 1 && Math.abs(+f.camera_pitch) < 1;
  if (!normal(frames[0]) || !normal(frames.at(-1))) throw Error('Missing street view before or after flyover');
  const sky = frames.filter(f => +f.camera_pitch < -35);
  if (sky.length < 3 || wrap(+sky.at(-1).camera_yaw - sky[0].camera_yaw) > -3)
    throw Error('Missing right-to-left camera pan');
  return sky.map(f => f.tag);
}

if (process.argv[1] && import.meta.url === pathToFileURL(process.argv[1]).href) {
  try {
    const [file, id, extra] = process.argv.slice(2);
    const flyover = id === '--flyover';
    if (!file || extra || (id && !flyover && !/^[1-9]\d*$/.test(id))) throw Error('Usage: node tools/inspect/shots.mjs LOG [ID|--flyover]');
    const rows = shots(fs.readFileSync(file, 'utf8')).filter(row => !id || flyover || row.frame.id === id);
    if (!rows.length) throw Error('No matching BS2 shot markers');
    for (const row of rows) console.log(format(row));
    if (flyover) console.log('Camera pan passed. Inspect sky frames:', checkFlyover(rows).join(' '));
  } catch (e) {
    console.error(e.code ? 'Cannot read performance log' : e.message);
    process.exitCode = 1;
  }
}
