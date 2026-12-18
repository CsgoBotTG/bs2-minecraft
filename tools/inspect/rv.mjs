// Looking into the game's data (read only) - for anyone developing the mod, human or AI.
//
//   node tools/inspect/rv.mjs ce 1 11            common events 1 and 11, command by command (indented)
//   node tools/inspect/rv.mjs map 45 [302 129]   the commands of map 45's events (only these codes, if given; without codes
//                                                each page's trigger, conditions and sprite first)
//   node tools/inspect/rv.mjs scripts <regex>    which of the game's Ruby scripts have lines matching it
//   node tools/inspect/rv.mjs script <name>      one Ruby script in full (name as `scripts` lists it)
//   node tools/inspect/rv.mjs db Items 1 [2 3]   entries of a database file (Actors, Classes, Items, Weapons, Armors,
//                                                Enemies, Skills, States, Troops, Animations, System...) as JSON
//   node tools/inspect/rv.mjs parallax [ids|all] the maps' background pictures (parallax: the sky in 3D)
//   node tools/inspect/rv.mjs maps [id]          the map tree (MapInfos): id, name in the editor | name on screen
//   node tools/inspect/rv.mjs switch 28 [var]    where switch 28 (or with "var": variable 28) is set (121/122) or checked
//                                                (page conditions, 111) over every map and common event
//   node tools/inspect/rv.mjs coverage [ids|start|world|all] static command inventory, not proof of support.
//                                                Default: the same maps as voxelize-map.mjs start, plus common events.
//
// The game folder: BS2_GAME_DIR, else gamedata/ at the repository root. Reads the VR mod's marshal.js (vendor/bs2vr).
import fs from 'fs';
import path from 'path';
import zlib from 'zlib';
import { fileURLToPath, pathToFileURL } from 'url';

import { START_MAPS, WORLD_MAPS } from '../lib/start-maps.mjs';
import { counts, handlers, outsideTransfers } from './coverage.mjs';

const here = path.dirname(fileURLToPath(import.meta.url));
const root = path.resolve(here, '../..');
// pathToFileURL: on Windows a bare absolute path is not a valid ESM specifier ('c:' scheme error).
const { loadMarshal, bytesToString } = await import(pathToFileURL(path.join(root, 'vendor/bs2vr/BLACKSOULS_VR/app/src/marshal.js')).href);
const GAME = path.resolve(process.env.BS2_GAME_DIR || path.join(root, 'gamedata'));

const at = (o, k) => (o == null ? undefined : o[k] ?? o['@' + k]);
const str = v => (typeof v === 'string' ? v : v instanceof Uint8Array ? bytesToString(v) : v);
const json = v => JSON.stringify(v, (k, x) => (x instanceof Uint8Array ? bytesToString(x) : x instanceof Map ? Object.fromEntries(x) : typeof x === 'bigint' ? Number(x) : x));
const load = name => loadMarshal(fs.readFileSync(path.join(GAME, 'Data', name + '.rvdata2')));
const mapFile = id => 'Map' + String(id).padStart(3, '0');
const params = c => (at(c, 'parameters') || []).map(p => (typeof p === 'object' && !(p instanceof Uint8Array) ? json(p) : str(p))).join(' | ');
const line = c => ' '.repeat((at(c, 'indent') || 0) * 2) + at(c, 'code') + ' ' + params(c).slice(0, 200);
const events = m => { const e = at(m, 'events'); return e instanceof Map ? [...e.values()] : Object.values(e || {}); };

function scripts() {
  return load('Scripts').map(([, name, data]) => {
    let src = '';
    try { src = zlib.inflateSync(Buffer.from(data instanceof Uint8Array ? data : data.bytes ?? data)).toString('utf8'); } catch { /* empty */ }
    return [str(name), src];
  });
}

const [cmd, ...args] = process.argv.slice(2);
switch (cmd) {
  case 'switch': {
    const id = Number(args[0]), isVar = args[1] === 'var';
    const setCode = isVar ? 122 : 121;
    const look = (where, list) => list.forEach((c, i) => {
      const code = at(c, 'code'), p = at(c, 'parameters') || [];
      const hit = (code === setCode && p[0] <= id && id <= p[1]) || (code === 111 && p[0] === (isVar ? 1 : 0) && p[1] === id);
      if (hit) console.log(where, '#' + i + ':', line(c).trim());
    });
    const ce = load('CommonEvents');
    ce.forEach((e, k) => { if (e) look(`CE ${k} ${str(at(e, 'name'))}`, at(e, 'list') || []); });
    for (const f of fs.readdirSync(path.join(GAME, 'Data')).filter(f => /^Map\d{3}\.rvdata2$/.test(f)).sort()) {
      const mid = Number(f.slice(3, 6));
      for (const ev of events(load(f.replace('.rvdata2', '')))) (at(ev, 'pages') || []).forEach((pg, pi) => {
        const cnd = at(pg, 'condition');
        const w = `map${mid} ev${at(ev, 'id')} (${at(ev, 'x')},${at(ev, 'y')}) p${pi}`;
        if (!isVar && ((at(cnd, 'switch1_valid') && at(cnd, 'switch1_id') === id) || (at(cnd, 'switch2_valid') && at(cnd, 'switch2_id') === id))) console.log(w, 'page condition');
        if (isVar && at(cnd, 'variable_valid') && at(cnd, 'variable_id') === id) console.log(w, 'page condition >=', at(cnd, 'variable_value'));
        look(w, at(pg, 'list') || []);
      });
    }
    break;
  }
  case 'ce': {
    const ce = load('CommonEvents');
    for (const id of args.map(Number)) {
      const e = ce[id];
      console.log(`=== CE ${id} ${str(at(e, 'name'))} (trigger ${at(e, 'trigger')}, switch ${at(e, 'switch_id')})`);
      for (const c of at(e, 'list')) console.log(line(c));
    }
    break;
  }
  case 'map': {
    const [id, ...codes] = args.map(Number);
    for (const ev of events(load(mapFile(id))))
      at(ev, 'pages').forEach((p, pi) => {
        if (!codes.length) {                       // the page's conditions and trigger, before its commands
          const k = at(p, 'condition'), on = n => at(k, n);
          const cond = [on('switch1_valid') && `sw${on('switch1_id')}`, on('switch2_valid') && `sw${on('switch2_id')}`,
            on('variable_valid') && `v${on('variable_id')}>=${on('variable_value')}`, on('self_switch_valid') && `self ${str(on('self_switch_ch'))}`,
            on('item_valid') && `item${on('item_id')}`, on('actor_valid') && `actor${on('actor_id')}`].filter(Boolean).join(' ');
          const g = at(p, 'graphic');
          console.log(`ev${at(ev, 'id')} ${str(at(ev, 'name'))} (${at(ev, 'x')},${at(ev, 'y')}) p${pi} == trigger ${at(p, 'trigger')}` +
            ` [${cond}] sprite ${str(at(g, 'character_name'))}:${at(g, 'character_index')} dir ${at(g, 'direction')} pat ${at(g, 'pattern')}` +
            ` tile ${at(g, 'tile_id')} prio ${at(p, 'priority_type')}${at(p, 'direction_fix') ? ' fix' : ''}${at(p, 'through') ? ' through' : ''}` +
            `${at(p, 'walk_anime') ? '' : ' nowalk'}${at(p, 'step_anime') ? ' step' : ''} move ${at(p, 'move_type')}`);
          if (at(p, 'move_type') === 3)                // a custom route: its moves, code(params)
            console.log(`   route${at(at(p, 'move_route'), 'repeat') ? ' (repeat)' : ''} speed ${at(p, 'move_speed')} freq ${at(p, 'move_frequency')}: ` +
              (at(at(p, 'move_route'), 'list') || []).map(m => at(m, 'code') + ((at(m, 'parameters') || []).length ? '(' + params(m) + ')' : '')).join(' '));
        }
        at(p, 'list').forEach((c, i) => {
        if (!codes.length || codes.includes(at(c, 'code')))
          console.log(`ev${at(ev, 'id')} ${str(at(ev, 'name'))} (${at(ev, 'x')},${at(ev, 'y')}) p${pi} #${i}: ${line(c).trim()}`);
        });
      });
    break;
  }
  case 'scripts': {
    const re = new RegExp(args[0] || '.');
    for (const [name, src] of scripts()) {
      const hits = src.split('\n').filter(l => re.test(l));
      if (hits.length) console.log(`## ${name} (${hits.length}) | ` + hits.slice(0, 3).map(l => l.trim().slice(0, 100)).join(' || '));
    }
    break;
  }
  case 'script': {
    const s = scripts().find(([name]) => name === args[0]);
    console.log(s ? s[1] : `no script named ${args[0]}`);
    break;
  }
  case 'db': {
    const [file, ...ids] = args;
    const d = load(file);
    for (const id of ids.length ? ids.map(Number) : [1]) console.log(id, json(Array.isArray(d) ? d[id] : d));
    break;
  }
  case 'parallax': {    // the maps' background pictures (parallax): name, shown, loops, scroll
    const ids = args.length && args[0] !== 'all' ? args.map(Number)
      : fs.readdirSync(path.join(GAME, 'Data')).filter(f => /^Map\d{3}\.rvdata2$/.test(f)).map(f => +f.slice(3, 6));
    for (const id of ids) {
      const m = load(mapFile(id)), n = str(at(m, 'parallax_name')) || '';
      if (n || args.length) console.log(id, n || '-', at(m, 'parallax_show') ? 'show' : 'hidden',
        `loop ${+!!at(m, 'parallax_loop_x')}${+!!at(m, 'parallax_loop_y')}`, `sx ${at(m, 'parallax_sx')} sy ${at(m, 'parallax_sy')}`);
    }
    break;
  }
  case 'maps': {
    const info = load('MapInfos');
    const all = (info instanceof Map ? [...info.entries()] : Object.entries(info)).map(([id, i]) => [+id, i]);
    const kids = id => all.filter(([, i]) => at(i, 'parent_id') === id).sort((a, b) => at(a[1], 'order') - at(b[1], 'order'));
    const shown = id => { try { return str(at(load(mapFile(id)), 'display_name')) || ''; } catch { return ''; } };
    const walk = (id, depth) => kids(id).forEach(([k, i]) => { console.log(`${'  '.repeat(depth)}${k} ${str(at(i, 'name'))} | ${shown(k)}`); walk(k, depth + 1); });
    if (args[0]) { console.log(`${args[0]} | ${shown(+args[0])}`); walk(+args[0], 1); } else walk(0, 0);
    break;
  }
  case 'coverage': {
    const kinds = handlers(fs.readFileSync(path.join(root, 'mod/src/main/java/dev/bs2mc/story/Interpreter.java'), 'utf8'));
    let ids;
    if (!args.length || (args.length === 1 && args[0] === 'start')) ids = START_MAPS;
    else if (args.length === 1 && args[0] === 'world') ids = WORLD_MAPS;
    else if (args.length === 1 && args[0] === 'all') {
      ids = fs.readdirSync(path.join(GAME, 'Data')).filter(f => /^Map[0-9]{3}\.rvdata2$/.test(f)).map(f => +f.slice(3, 6));
    } else if (args.every(a => /^[0-9]{1,3}$/.test(a) && +a >= 1 && +a <= 999)) ids = [...new Set(args.map(Number))];
    if (!ids?.length) {
      console.error('coverage: expected start, world, all, or map IDs (1..999)');
      process.exitCode = 1;
      break;
    }
    const report = (title, codes) => {
      console.log(title, codes.length, 'commands. Code -> uses');
      for (const [kind, freq] of Object.entries(counts(codes, kinds))) console.log(kind, json(freq));
    };
    const codes = [], transfers = [];
    let loaded = 0;
    for (const id of ids) {
      try {
        const local = [];
        for (const ev of events(load(mapFile(id)))) for (const p of at(ev, 'pages'))
          for (const c of at(p, 'list')) {
            const code = at(c, 'code');
            local.push(code);
            if (code === 201) {
              const [mode, to] = at(c, 'parameters');
              if (mode === 0) transfers.push([id, to]);
            }
          }
        for (const code of local) codes.push(code);
        loaded++;
      } catch (error) {
        console.error(mapFile(id), error.message);
        process.exitCode = 1;
      }
    }
    console.log('Static inventory. A branch is not proof of behavior. Partial lists known limitations only.');
    report(`maps (${loaded}/${ids.length})`, codes);
    console.log('Direct map transfers (#201) outside selection:', json(outsideTransfers(ids, transfers)));
    report('common events', load('CommonEvents').filter(Boolean).flatMap(e => at(e, 'list').map(c => at(c, 'code'))));
    break;
  }
  default:
    console.log(fs.readFileSync(fileURLToPath(import.meta.url), 'utf8').split('\n').slice(0, 15).join('\n'));
}
