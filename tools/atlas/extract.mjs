import { condition, destination, label, route, troopCondition } from './labels.mjs';

const triggers = ['кнопка', 'касание ГГ', 'касание события', 'авто', 'паралл.'];
const counters = new Set([9, 10, 11, 34, 38, 59, 97, 117, 119, 881, 885]);
const pageCodes = new Set([102,111,117,121,122,123,126,127,128,201,203,204,205,212,213,224,225,230,231,301,355]);
const commonCodes = new Set([111,115,121,122,201,301]);
const battleCodes = new Set([111,117,121,122,129,223,224,230,333,334,335,336,337,339,340]);
const effects = new Set([203,204,205,211,212,213,221,222,223,224,225,230,231,235,236]);
const isSen = key => ['S14','S15','S16','V38'].includes(key);

export function pageConditions(c) {
  return [c.switch1_valid && 'S' + c.switch1_id, c.switch2_valid && 'S' + c.switch2_id,
    c.variable_valid && `V${c.variable_id}≥${c.variable_value}`, c.self_switch_valid && c.self_switch_ch,
    c.item_valid && 'I' + c.item_id, c.actor_valid && 'актор' + c.actor_id].filter(Boolean);
}

// A lexical path is a reading aid. Never infer reachability across jumps, loops or early returns.
function branch(stack, {code, parameters: p, indent}, text) {
  stack.length = indent + 1;
  if (code === 111) stack[indent] = condition(p);
  else if (code === 411) stack[indent] = 'НЕ(' + stack[indent] + ')';
  else if ([402,403,601,602,603].includes(code)) stack[indent] = text;
  else stack[indent] = undefined;
  return stack.filter(Boolean).join(' ∧ ');
}

function regions(id, m, rows) {
  const result = {};
  for (const [,r,ce,mode] of m.note.matchAll(/RCE:(\d+),(\d+),(\d+)/gi)) {
    result[r] = [+ce, +mode, []];
  }
  if (!Object.keys(result).length) return result;
  const {width, height} = m;
  for (let y = 0; y < height; y++) for (let x = 0; x < width; x++) {
    const region = (m.data.data[3 * width * height + y * width + x] >> 8) & 255;
    result[region]?.[2].push([x, y]);
  }
  for (const [r, [ce,mode,cells]] of Object.entries(result))
    for (const [x,y] of cells) rows.push([id,r,ce,mode,x,y]);
  return result;
}

export function extract(load, ids) {
  const db = {}, flags = new Map(), names = load('MapInfos');
  const tables = {pages: [], flags: [], counters: [], sen: [], transfers: [], common: [], chaos: [], regions: [], battles: []};

  function index(key, column, path, keys) {
    if (!flags.has(key)) flags.set(key, [new Set(), new Set(), new Set(), new Set()]);
    flags.get(key)[column].add(path);
    keys?.add(key);
  }

  function moves(r, path, keys) {
    r.list.forEach(({code, parameters: p}, i) => {
      if (code === 27 || code === 28) index('S' + p[0], code === 27 ? 2 : 3, path + '~' + i, keys);
    });
  }

  function commands(list, source, keys, tags, senTests, pi) {
    const [path] = source, lines = [], marks = [], calls = [], stack = [];
    const common = path.startsWith('CE');
    list.forEach((cmd, i) => {
      const {code, parameters: p, indent} = cmd;
      const [a,b,c,d,e] = p;
      const text = label(cmd);
      const test = branch(stack, cmd, text);
      const loc = path + '#' + i;
      const read = key => index(key, 1, loc, keys);
      if (code === 111 && (a === 0 || a === 1)) {
        const key = (a ? 'V' : 'S') + b;
        read(key);
        if (a === 1 && c === 1) read('V' + d);
        if (isSen(key)) senTests.push(`p${pi}#${i} ${text}`);
      }
      if (code === 121 || code === 122) {
        for (let n = a; n <= b; n++) index((code === 121 ? 'S' : 'V') + n, c ? 3 : 2, loc, keys);
        if (code === 122 && d === 1) read('V' + e);
        if (code === 122 && a === b && counters.has(a)) tables.counters.push([...source, i, test, text]);
      }
      if (code === 103 || code === 104) index('V' + a, 2, loc, keys);
      if (code === 117) calls.push(i + '→CE' + a);
      if (code === 201) {
        tags.add('door');
        if (a === 1) for (const id of [b,c,d]) read('V' + id);
        tables.transfers.push([...source, i, test, destination(p)]);
        if (path === 'CE286') {
          const prev = list[i - 1];
          if (prev.code !== 111 || !/^V4=\d+$/.test(test) || a !== 0) throw Error('Check CE286 #' + i);
          tables.chaos.push([prev.parameters[3], i, ...p.slice(1)]);
        }
      }
      if (code === 203 && b === 1) { read('V' + c); read('V' + d); }
      if (code === 205) moves(b, loc, keys);
      if (code === 301) tags.add('fight');
      if (effects.has(code)) tags.add('move');
      if (text) lines.push([i, indent, text]);
      if ((common ? commonCodes : pageCodes).has(code))
        marks.push(code === 205 ? i + ' ход ' + text.split(' ')[0] : i + ':' + text);
    });
    return {lines, marks: marks.join(' / '), calls: calls.join(' ')};
  }

  for (const id of ids) {
    const m = load('Map' + String(id).padStart(3,'0'));
    const events = {};
    db[id] = [m.display_name || 'ред. ' + names.get(id).name, m.width, m.height, events, regions(id, m, tables.regions)];
    for (const [eid, ev] of [...m.events].sort(([a],[b]) => a - b)) {
      const {x, y} = ev, keys = new Set(), tags = new Set(), tests = [], views = [], looks = new Map();
      const pages = ev.pages.map((page, pi) => {
        const path = `${id}/e${eid}p${pi}`, parts = pageConditions(page.condition);
        const cond = parts.join(' & ') || '*', tr = triggers[page.trigger];
        for (const part of parts) if (/^[SV]/.test(part)) index(part.split('≥')[0], 0, path, keys);
        const custom = page.move_type === 3;
        const rt = custom ? route(page.move_route) : '';
        const {lines, marks} = commands(page.list, [path,x,y,cond,tr], keys, tags, tests, pi);
        if (custom) {
          moves(page.move_route, path + '@', keys);
          tags.add('move');
        }
        const g = page.graphic;
        const look = JSON.stringify([g.tile_id,g.character_name,g.character_index,g.direction,g.pattern]);
        const empty = !g.tile_id && !g.character_name;
        if (!empty && !looks.has(look)) looks.set(look, looks.size + 1);
        views.push(`p${pi} ${cond} ${empty ? 'без спрайта' : 'вид' + looks.get(look)} ${tr}`);
        tables.pages.push([id,eid,pi,x,y,cond,tr,page.priority_type,+page.through,g.direction,page.move_speed,
          page.move_frequency, custom ? ('маршрут ' + rt).trim() : ['стоит','случайно','к игроку'][page.move_type],marks]);
        return [cond,tr,rt,lines];
      });
      if (tests.length || pages.some(([cond]) => /(?:^| )(?:S1[456]\b|V38≥)/.test(cond))) {
        tags.add('sen');
        tables.sen.push([id,eid,x,y,views.join(' / '),tests.join(' ')]);
      }
      if (['V9','V10','V11','V881','V885'].some(key => keys.has(key))) tags.add('story');
      events[eid] = [x, y, [...tags].sort(), pages, [...keys]];
    }
  }
  load('CommonEvents').forEach((ev, id) => {
    if (!ev) return;
    const path = 'CE' + id;
    if (ev.trigger) index('S' + ev.switch_id, 0, path);
    const {marks, calls} = commands(ev.list, [path,'','','',''], null, new Set(), []);
    tables.common.push([path, ev.trigger ? (ev.trigger === 1 ? 'авто S' : 'паралл. S') + ev.switch_id : 'вызов',
      ev.list.length, calls, marks]);
  });
  for (const key of [...flags.keys()].sort((a,b) => a[0].localeCompare(b[0]) || +a.slice(1) - +b.slice(1)))
    tables.flags.push([key, ...flags.get(key).map(group => [...group].join(' '))]);

  load('Troops').forEach((t, id) => {
    if (!t?.members.length) return;
    const slots = t.members.map((m,i) => `${i}:E${m.enemy_id}(${m.x},${m.y})${m.hidden ? ' скрыт' : ''}`);
    t.pages.forEach((pg, pi) => {
      const marks = [];
      pg.list.forEach((cmd, i) => {
        if (battleCodes.has(cmd.code)) marks.push('#' + i + ' ' + label(cmd, true));
      });
      tables.battles.push(['T' + id, `T${id}p${pi}`, slots.join(' / '), troopCondition(pg.condition),
        ['бой','ход','момент'][pg.span],marks.join(' / ')]);
    });
  });
  return {db, tables};
}
