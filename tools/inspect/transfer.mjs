// Private, local profile files only. No game installation, saves, config or caches.
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { gunzipSync } from 'node:zlib';
import { START_MAPS, WORLD_MAPS } from '../lib/start-maps.mjs';

const root = fileURLToPath(new URL('../../', import.meta.url));
const presets = new Map([['start', START_MAPS], ['world', WORLD_MAPS],
  ['all', Array.from({ length: 410 }, (_, i) => i + 1)]]);

function regular(file) {
  const stat = fs.lstatSync(file);
  if (!stat.isFile() || !stat.size) throw new Error('Empty or non-regular file: ' + file);
  return file;
}

// VoxMap v2 header. Never turn arbitrary sprite names into paths.
function sprites(buffer, id, tiles) {
  if (buffer.toString('ascii', 0, 4) !== 'BS2V' || buffer.readInt32BE(4) !== 2 ||
      buffer.readInt32BE(8) !== id) throw new Error('Wrong VOX version or map ID');
  const count = buffer.readUInt32BE(36);
  if (count > 65535) throw new Error('Invalid sprite count');
  let offset = 40;
  for (let i = 0; i < count; i++) {
    const size = buffer.readUInt16BE(offset);
    const name = buffer.toString('utf8', offset + 2, offset + 2 + size);
    offset += size + 10;
    if (offset > buffer.length) throw new Error('Truncated sprite table');
    if (/^t\/[0-9a-f]{16}$/.test(name)) tiles.add(name.slice(2));
    else if (!['2', '3'].some(k => name === 'map' + String(id).padStart(3, '0') + '_' + k))
      throw new Error('Unexpected sprite: ' + name);
  }
  return [buffer.readInt32BE(12), buffer.readInt32BE(16)];
}

export function collect(maps, ids) {
  const files = [];
  const tiles = new Set();
  for (const id of ids) {
    const base = 'Map' + String(id).padStart(3, '0');
    try {
      const read = suffix => fs.readFileSync(regular(path.join(maps, base + suffix)));
      const [width, height] = sprites(gunzipSync(read('.vox')), id, tiles);
      const map = JSON.parse(read('.json'));
      const events = JSON.parse(read('_events.json'));
      if (map.mapId !== id || events.mapId !== id || !Array.isArray(events.events) ||
          map.width !== width || map.height !== height) throw new Error('Inconsistent JSON');
      for (const suffix of ['.vox', '.json', '_events.json', '_vox2.png', '_vox3.png'])
        files.push(base + suffix);
    } catch (e) {
      throw new Error(base + ': ' + e.message);
    }
  }
  // An animated tile has multiple square frames in a vertical strip.
  const header = Buffer.alloc(24);
  for (const hash of tiles) {
    const name = 'tiles/' + hash + '.png';
    const png = regular(path.join(maps, name));
    const fd = fs.openSync(png, 'r');
    try {
      if (fs.readSync(fd, header) !== 24 || header.toString('hex', 0, 8) !== '89504e470d0a1a0a')
        throw new Error('Invalid tile header: ' + name);
    } finally { fs.closeSync(fd); }
    files.push(name);
    if (header.readUInt32BE(20) > header.readUInt32BE(16)) files.push(name + '.mcmeta');
  }
  return files;
}

export function transfer(preset, maps, jar, out) {
  const ids = presets.get(preset);
  if (!ids) throw new Error('Usage: node tools/inspect/transfer.mjs start|world|all [maps] [bs2mc-*.jar]');
  if (!/^bs2mc-[\w.-]+\.jar$/.test(path.basename(jar))) throw new Error('Expected bs2mc-*.jar');
  regular(jar);
  const files = collect(maps, ids);
  fs.mkdirSync(out, { recursive: true });
  const dir = fs.mkdtempSync(path.join(out, 'transfer-' + preset + '-'));
  try {
    const target = path.join(dir, 'bs2mc-maps');
    fs.mkdirSync(path.join(target, 'tiles'), { recursive: true });
    for (const name of files)
      fs.copyFileSync(regular(path.join(maps, name)), path.join(target, name));
    fs.mkdirSync(path.join(dir, 'mods'));
    fs.copyFileSync(jar, path.join(dir, 'mods', path.basename(jar)));
    return dir;
  } catch (e) {
    fs.rmSync(dir, { recursive: true, force: true });
    throw e;
  }
}

if (process.argv[1] && path.resolve(process.argv[1]) === fileURLToPath(import.meta.url)) {
  try {
    const [preset, maps = path.join(root, 'out/maps'), jar, ...extra] = process.argv.slice(2);
    const libs = path.join(root, 'mod/build/libs');
    const jars = jar ? [jar] : fs.readdirSync(libs).filter(n => /^bs2mc-.*\.jar$/.test(n)).map(n => path.join(libs, n));
    if (extra.length || jars.length !== 1) throw new Error('Specify exactly one bs2mc-*.jar after the maps path');
    const dir = transfer(preset, maps, jars[0], path.join(root, 'out'));
    console.log('Private local copy, ' + presets.get(preset).length + ' maps: ' + dir);
  } catch (e) {
    console.error(e.message);
    process.exitCode = 1;
  }
}
