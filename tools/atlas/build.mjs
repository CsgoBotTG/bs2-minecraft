// Rebuild only machine-readable derivatives, never prose, video notes or map cards.
import fs from 'node:fs';
import path from 'node:path';
import { gzipSync, gunzipSync } from 'node:zlib';
import { fileURLToPath } from 'node:url';
import assert from 'node:assert/strict';
import { loadMarshal } from '../../vendor/bs2vr/BLACKSOULS_VR/app/src/marshal.js';
import { extract } from './extract.mjs';
import columns from './columns.json' with { type: 'json' };

const here = path.dirname(fileURLToPath(import.meta.url));
const root = path.resolve(here, '../..');
const dir = path.resolve(process.env.BS2_GAME_DIR || path.join(root,'gamedata'), 'Data');
const out = path.join(root,'docs/reference/bs2-atlas');
const read = file => fs.readFileSync(file,'utf8').replaceAll('\r\n','\n');
const write = process.argv[2] === '--write';
if (process.argv.length > 3 || (!write && process.argv[2] && process.argv[2] !== '--check'))
  throw Error('Use --check (default) or --write');

const load = name => loadMarshal(fs.readFileSync(path.join(dir, name + '.rvdata2')));
const ids = fs.readdirSync(dir).filter(n => /^Map\d{3}\.rvdata2$/.test(n)).sort().map(n => +n.slice(3,6));
assert.deepEqual(ids, Array.from({length:410},(_,i) => i + 1), 'Expected all maps 001–410');
const { db, tables } = extract(load, ids);
const files = new Map();
const expected = {pages:23578, transfers:1643, regions:792, battles:1261, sen:1877, chaos:157,
  counters:1806, common:370, flags:2062};
assert.equal(Object.values(db).reduce((n,m) => n + Object.keys(m[3]).length,0), 12379);
assert.equal(new Set(tables.battles.map(r => r[0])).size, 575);
assert.deepEqual(tables.chaos.map(r => r[0]), Array.from({length:157},(_,i) => i+1));
for (const [name, rows] of Object.entries(tables)) {
  assert.equal(rows.length,expected[name], name + ': source changed, review before updating counts');
  const header = columns[name], width = header.split('\t').length;
  const result = rows.map((row,i) => {
    if (row.length !== width || row.some(x => x == null || /[\t\r\n]/.test(String(x))))
      throw Error(`${name}.tsv: malformed row ${i+2}`);
    return row.join('\t');
  });
  files.set(path.join(out,name+'.tsv'), [header,...result,''].join('\n'));
  console.log(name, rows.length);
}

// Check semantic content even if an updated zlib chooses different gzip blocks.
const html = path.join(here,'index.html');
const template = read(path.join(here,'reader.template.html'));
const token = 'ATLAS_GZIP';
assert.equal(template.split(token).length, 2);
const raw = JSON.stringify(db);
if (write) {
  files.set(html,template.replace(token,gzipSync(raw,{level:9}).toString('base64')));
  fs.mkdirSync(out,{recursive:true});
  for (const [file,content] of files) fs.writeFileSync(file,content);
} else {
  const reader = read(html), data = reader.match(/atob\('([A-Za-z0-9+/=]+)'/);
  assert.ok(data && reader.replace(data[1], token) === template, 'Reader UI differs from template');
  assert.ok(gunzipSync(Buffer.from(data[1],'base64')).toString('utf8') === raw, 'Embedded atlas is stale');
  for (const [file,content] of files) {
    const saved = read(file);
    if (saved === content) continue;
    const rows = saved.split('\n'), first = content.split('\n').findIndex((line,i) => line !== rows[i]);
    throw Error(`${path.basename(file)} differs at line ${first < 0 ? content.split('\n').length : first+1}`);
  }
}
console.log(write ? 'Generated 9 tables and index.html' : 'All 9 tables and offline reader match game data');
