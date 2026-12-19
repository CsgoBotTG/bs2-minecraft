import assert from 'node:assert/strict';
import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import { test } from 'node:test';
import { gzipSync } from 'node:zlib';
import { START_MAPS } from '../lib/start-maps.mjs';
import { collect, transfer } from './transfer.mjs';

const tile = '1234567890abcdef';
function fixture(t) {
  const dir = fs.mkdtempSync(path.join(os.tmpdir(), 'bs2 transfer '));
  t.after(() => fs.rmSync(dir, { recursive: true, force: true }));
  const file = name => path.join(dir, name);
  const write = (name, data) => fs.writeFileSync(file(name), data);
  fs.mkdirSync(file('tiles'));
  write('bs2mc-0.1.0.jar', 'mod');
  write('private.txt', 'ignore');
  const png = Buffer.alloc(24);
  png.write('89504e470d0a1a0a', 0, 'hex');
  png.writeUInt32BE(32, 16);
  png.writeUInt32BE(96, 20);
  write('tiles/' + tile + '.png', png);
  write('tiles/' + tile + '.png.mcmeta', '{"animation":{}}');
  write('tiles/ffffffffffffffff.png', png);
  function map(id, sprite = 't/' + tile) {
    const base = 'Map' + String(id).padStart(3, '0');
    const header = Buffer.alloc(50 + sprite.length);
    header.write('BS2V');
    header.writeInt32BE(2, 4);
    header.writeInt32BE(id, 8);
    header.writeInt32BE(10, 12);
    header.writeInt32BE(11, 16);
    header.writeInt32BE(1, 36);
    header.writeInt16BE(sprite.length, 40);
    header.write(sprite, 42);
    write(base + '.vox', gzipSync(header));
    write(base + '.json', JSON.stringify({ mapId: id, width: 10, height: 11 }));
    write(base + '_events.json', JSON.stringify({ mapId: id, events: [] }));
    for (const k of [2, 3]) write(base + '_vox' + k + '.png', png);
  }
  const pack = () => transfer('start', dir, file('bs2mc-0.1.0.jar'), file('out'));
  return { dir, file, map, write, pack };
}

test('copy only the selected maps, shared tile, animation and mod to a new directory', t => {
  const { file, map, pack } = fixture(t);
  for (const id of START_MAPS) map(id);
  map(306);
  const target = pack();
  const maps = path.join(target, 'bs2mc-maps');
  assert.deepEqual(fs.readdirSync(target).sort(), ['bs2mc-maps', 'mods']);
  assert.deepEqual(fs.readdirSync(path.join(target, 'mods')), ['bs2mc-0.1.0.jar']);
  assert.equal(fs.readdirSync(maps).length, 5 * START_MAPS.length + 1);
  assert.deepEqual(fs.readdirSync(path.join(maps, 'tiles')).sort(), [tile + '.png', tile + '.png.mcmeta']);
  assert.equal(fs.existsSync(path.join(maps, 'Map306.vox')), false);
  assert.ok(fs.existsSync(file('Map306.vox')));
  assert.notEqual(pack(), target);
});

test('reject inconsistent IDs, dimensions, unsafe names and unreadable geometry', t => {
  const { dir, map, write } = fixture(t);
  const read = () => collect(dir, [1]);
  map(1, '../private.txt');
  assert.throws(read, /Unexpected sprite/);
  map(1);
  write('Map001_events.json', '{"mapId":2,"events":[]}');
  assert.throws(read, /Inconsistent JSON/);
  map(1);
  write('Map001.json', '{"mapId":1,"width":11,"height":10}');
  assert.throws(read, /Inconsistent JSON/);
  write('Map001.vox', 'interrupted');
  assert.throws(read, /Map001/);
});

test('missing animation metadata leaves no partial transfer or changes to the source', t => {
  const { file, map, pack } = fixture(t);
  for (const id of START_MAPS) map(id);
  fs.unlinkSync(file('tiles/' + tile + '.png.mcmeta'));
  assert.throws(pack, /mcmeta/);
  assert.deepEqual(fs.readdirSync(file('out')), []);
  assert.ok(fs.existsSync(file('Map001.vox')));
});
