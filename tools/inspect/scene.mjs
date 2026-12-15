// Bounded lookups of the reference tables, or one unabridged VX Ace command list.
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const root = fileURLToPath(new URL('../../', import.meta.url));
const atlas = path.join(root, 'docs/reference/bs2-atlas');
const usage = `node tools/inspect/scene.mjs
  map 312 [39] | focus 2 46,47 | flag S884 [312] | flag V11 [CE]
  in 2 | out 52 | calls 11 | battle 174 | sen 51 | region 97 | counter 9
  raw 312/e39p0 [0:33] | raw CE201 [256:259] | raw T174p0
  [--limit 20] [--offset 0]`;

const args = process.argv.slice(2);
function number(value) {
  if (!/^\d+$/.test(value) || !Number.isSafeInteger(+value)) throw Error(usage);
  return +value;
}
function option(key, fallback) {
  const i = args.indexOf(key);
  return i === -1 ? fallback : number(args.splice(i,2)[1]);
}
function rows(table) {
  const data = fs.readFileSync(path.join(atlas, table + '.tsv'), 'utf8').replace(/\r?\n$/, '').split(/\r?\n/);
  return data.slice(1).map(s => s.split('\t'));
}
function source(ref, span) {
  const map = /^(\d+)\/e(\d+)p(\d+)$/i.exec(ref);
  const ce = /^CE(\d+)$/i.exec(ref), troop = /^T(\d+)p(\d+)$/i.exec(ref);
  if (!(map || ce || troop) || (span && !/^\d+:\d+$/.test(span))) throw Error(usage);
  return {map, ce, troop};
}
async function gameSource() {
  const {loadMarshal, bytesToString} = await import('../../vendor/bs2vr/BLACKSOULS_VR/app/src/marshal.js');
  const dir = path.resolve(process.env.BS2_GAME_DIR || path.join(root,'gamedata'), 'Data');
  const read = n => loadMarshal(fs.readFileSync(path.join(dir, n + '.rvdata2')));
  return {read, bytesToString};
}
// Keep the atlas and local source side by side when an interaction uses another event's drawing.
async function focus(id, sub) {
  const mapId = number(id);
  if (!sub) throw Error(usage);
  const ids = new Set(sub.split(',').map(number));
  const {read, bytesToString} = await gameSource();
  const map = read('Map' + String(mapId).padStart(3, '0'));
  const atlasPages = new Map(rows('pages').filter(r => +r[0] === mapId).map(r => [r[1] + '/' + r[2], r]));
  const result = [];
  for (const id of ids) {
    const event = map.events.get(id);
    if (!event) throw Error('Unknown event ' + mapId + '/e' + id);
    for (const [page, {graphic, list}] of event.pages.entries()) {
      const row = atlasPages.get(id + '/' + page);
      const ref = mapId + '/e' + id + 'p' + page;
      const name = bytesToString(graphic.character_name);
      const drawing = name ? name + '[' + graphic.character_index + ']' : graphic.tile_id ? 'tile ' + graphic.tile_id : '-';
      const firstText = list.findIndex(c => c.code === 101);
      result.push([ref, '(' + event.x + ',' + event.y + ')', drawing, 'dir=' + graphic.direction,
        firstText < 0 ? '-' : '101@' + firstText, 'raw ' + ref + ' 0:' + (list.length - 1),
        'atlas', ...(row ? [row[5], row[6], row.at(-1) || '-'] : ['MISSING'])]);
    }
  }
  return result;
}
async function raw(ref, span, offset, limit) {
  const {map, ce, troop} = source(ref, span);
  const {read, bytesToString} = await gameSource();
  const event = map ? read('Map' + map[1].padStart(3,'0')).events.get(+map[2]) : null;
  const page = map ? event?.pages[+map[3]] : ce ? read('CommonEvents')[+ce[1]] : read('Troops')[+troop[1]]?.pages[+troop[2]];
  if (!page) throw Error('Unknown event/page ' + ref);
  const json = x => JSON.stringify(x, (_,v) => v instanceof Uint8Array ? bytesToString(v)
    : typeof v === 'bigint' ? String(v) : v instanceof Map ? Object.fromEntries(v) : v);
  const {list, ...meta} = page;
  console.log(ref, event ? `(${event.x},${event.y}) pages 0..${event.pages.length-1}` : '', json(meta));
  const [start,end] = span ? span.split(':').map(number) : [0,list.length - 1];
  if (end < start || end >= list.length) throw Error('Expected 0..' + (list.length-1));
  const from = start + offset, to = Math.min(end + 1, from + limit);
  for (let i = from; i < to; i++) {
    const c = list[i];
    console.log('#' + i, '  '.repeat(c.indent) + c.code, json(c.parameters));
  }
  if (to <= end) console.log('Next #' + to + ', --offset ' + (to-start));
}
async function main() {
  const limit = option('--limit',20), offset = option('--offset',0);
  const [op, id, sub] = args;
  if (!op || op === '--help') return console.log(usage);
  if (args.length > 3 || limit === 0 || (sub && !['raw','map','focus','flag'].includes(op))) throw Error(usage);
  if (op === 'raw') return raw(id, sub, offset, limit);
  let result = [];
  if (op === 'focus') {
    result = await focus(id, sub);
  } else if (op === 'flag') {
    if (!/^[SV]\d+$/i.test(id) || (sub && !/^(\d+|CE)$/i.test(sub))) throw Error(usage);
    const row = rows('flags').find(r => r[0] === id.toUpperCase());
    if (row) row.slice(1).forEach((refs, i) => {
      for (const loc of refs.split(' ')) if (loc && (!sub || loc.startsWith(sub.toUpperCase() === 'CE' ? 'CE' : sub + '/')))
        result.push([row[0], ['page','read','on/set','off/math'][i], loc]);
    });
  } else {
    number(id);
    if (sub) number(sub);
    const tab = {map:'pages',in:'transfers',out:'transfers',sen:'sen',region:'regions',counter:'counters',battle:'battles'};
    if (op === 'calls') {
      for (const [name, , ,calls] of rows('common'))
        for (const call of calls.split(' ')) if (call.endsWith('→CE'+id)) result.push([name,call]);
      for (const [m,e,p,...rest] of rows('pages'))
        for (const tag of rest.at(-1).split(' / ')) if (tag.endsWith(':CE'+id)) result.push([`${m}/e${e}p${p}`,tag]);
      for (const [,scene,,,,marks] of rows('battles'))
        for (const tag of marks.split(' / ')) if (tag.endsWith(' CE'+id)) result.push([scene,tag]);
      for (const r of rows('regions')) if (r[2] === id) result.push(['RCE', ...r]);
    } else {
      if (!Object.hasOwn(tab, op)) throw Error(usage);
      for (const r of rows(tab[op])) {
        const ok = op === 'in' ? r[7].startsWith(id + '(')
          : op === 'out' ? r[0].startsWith(id + '/')
          : op === 'battle' ? r[0] === 'T' + id
          : op === 'counter' ? r[7].match(/^V(\d+)/)?.[1] === id
          : r[0] === id && (!sub || r[1] === sub);
        if (ok) result.push(r);
      }
    }
  }
  for (const row of result.slice(offset,offset+limit)) console.log(row.join('\t'));
  console.log('Total ' + result.length + (result.length > offset+limit ? ', --offset ' + (offset+limit) : ''));
}
main().catch(e => { console.error(e.message); process.exitCode = 1; });
