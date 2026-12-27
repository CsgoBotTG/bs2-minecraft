// node tools/inspect/progression-atlas.mjs > atlas.md
// Read-only command inventory. Distinct branches, transformations and hidden slots are never summed.
import fs from 'node:fs';
import path from 'node:path';
import { pathToFileURL } from 'node:url';
import { loadMarshal } from '../../vendor/bs2vr/BLACKSOULS_VR/app/src/marshal.js';
import { data, database, hero, threshold, blow } from './progression-routes.mjs';

const read = name => loadMarshal(fs.readFileSync(path.join(data, name + '.rvdata2')));
const unique = a => [...new Set(a)];
const sorted = a => unique(a).sort((x, y) => x - y);
const safe = s => String(s ?? '').replace(/[\r\n|]+/g, ' ').replace(/</g, '&lt;').replace(/>/g, '&gt;');
const table = (headers, rows) => [headers, headers.map(() => '---'), ...rows]
  .map(row => '| ' + row.map(safe).join(' | ') + ' |').join('\n');
const range = values => {
  const groups = [];
  for (const n of sorted(values)) {
    if (groups.at(-1)?.[1] === n - 1) groups.at(-1)[1] = n;
    else groups.push([n, n]);
  }
  return groups.map(([a,b]) => a === b ? a : a + '–' + b).join(', ');
};

function condition([type, id, mode, val, op]) {
  if (type === 0) return (mode ? '¬' : '') + 'S' + id;
  if (type === 1) return 'V' + id + ['=', '≥', '≤', '>', '<', '≠'][op] + (mode ? 'V' : '') + val;
  if (type === 2) return (mode ? '¬' : '') + id;
  if (type === 4) return 'A' + id + ' тест ' + mode + (typeof val === 'number' ? ' (' + val + ')' : '');
  if (type === 5) return '№' + id + (mode ? ' состояние ' + val : ' в бою');
  if (type === 6) return 'направление ' + id + '=' + mode;
  if (type === 7) return 'души' + ['≥','≤','<'][mode] + id;
  if ([8,9,10].includes(type)) return ['I','W','R'][type-8] + id + (mode ? ' вкл. надетое' : '');
  return '111/' + type;
}

// Each indentation level contains the latest open branch at that level. Retain its source index.
export function branches(list) {
  const stack = [];
  return list.map(({ code, indent, parameters: p }, i) => {
    const prior = stack[indent];
    stack.length = indent;
    const here = stack.filter(Boolean).join(' / ');
    if (code === 111) stack.push('#' + i + ' ' + condition(p));
    if (code === 411) stack.push('иначе ' + prior);
    if (code === 402) stack.push('#' + i + ' выбор ' + p[0]);
    if (code === 403) stack.push('#' + i + ' отмена');
    if (code >= 601 && code <= 603) stack.push('#' + i + ' ' + ['победа','уход','поражение'][code - 601]);
    return here;
  });
}

function pageGate(c = {}) {
  return [c.switch1_valid && 'S' + c.switch1_id, c.switch2_valid && 'S' + c.switch2_id,
    c.variable_valid && 'V' + c.variable_id + '≥' + c.variable_value, c.self_switch_valid && c.self_switch_ch,
    c.item_valid && 'I' + c.item_id, c.actor_valid && 'A' + c.actor_id].filter(Boolean).join(' ');
}

function troopGate(c) {
  return [c.turn_valid && 'ход ' + c.turn_a + (c.turn_b ? '+' + c.turn_b + 'n' : ''),
    c.turn_ending && 'конец хода', c.enemy_valid && '№' + c.enemy_index + ' HP≤' + c.enemy_hp + '%',
    c.actor_valid && 'A' + c.actor_id + ' HP≤' + c.actor_hp + '%', c.switch_valid && 'S' + c.switch_id]
    .filter(Boolean).join(' ');
}

export function collect(page, source, defaultBgm) {
  const list = page.list;
  if (!list.some(c => c.code === 301)) return [];
  const contexts = branches(list), out = [];
  const symbol = [1,2].includes(page.trigger) && page.move_route?.list.some(c =>
    c.code === 45 && /enable_symbol_encount\(\d+\)/.test(c.parameters[0]));
  let bgm = '';
  list.forEach(({ code, parameters: p, indent }, i) => {
    if (code === 132) bgm = p[0]?.name || '';
    if (code !== 301) return;
    const results = [];
    for (let j = i + 1; j < list.length; j++) {
      const c = list[j];
      if (c.indent < indent || (c.indent === indent && ![601,602,603].includes(c.code))) break;
      if (c.indent === indent) results.push(c.code + '#' + j);
    }
    out.push({ source: source + '#' + i, mode: p[0], id: p[1],
      patrol: !!symbol || (source === '51/e15p0' && p[1] === 3),
      boss: !!bgm && bgm !== defaultBgm, escape: p[2], lose: p[3], results,
      gate: [pageGate(page.condition), contexts[i]].filter(Boolean).join(' / ') });
  });
  return out;
}

// Track constant assignments, not intermediate random roll values, in the Chaos selector events.
export function selectors(events) {
  const pools = new Map();
  for (const ce of events.filter(Boolean)) {
    let depth = '';
    for (const { code, indent, parameters: p } of ce.list) {
      if (code === 111 && indent === 0) depth = condition(p);
      if (code === 412 && indent === 0) depth = '';
      if (code !== 122 || p[0] !== p[1] || p[0] < 855 || p[0] > 861 || p[2] || p[3]) continue;
      const id = p[0];
      if (!pools.has(id)) pools.set(id, []);
      const groups = pools.get(id);
      let group = groups.find(g => g.depth === depth && g.ce === ce.id);
      if (!group) groups.push(group = { ce: ce.id, depth, ids: [] });
      group.ids.push(p[4]);
    }
  }
  return pools;
}

export function changes(troop, common) {
  const rows = [];
  function visit(list, origin, gate, seen) {
    const contexts = branches(list);
    list.forEach(({ code, parameters: p }, i) => {
      const where = origin + '#' + i;
      const branch = [gate, contexts[i]].filter(Boolean).join(' / ');
      if (code === 117 && common[p[0]] && !seen.includes(p[0]))
        visit(common[p[0]].list, where + '→CE' + p[0], branch, [...seen, p[0]]);
      if ([334,335,336].includes(code)) rows.push({ where, branch, code, slot: p[0], form: p[1] });
    });
  }
  troop.pages.forEach((pg,i) => visit(pg.list, 'T' + troop.id + 'p' + i, troopGate(pg.condition), []));
  return rows;
}

export function swings(hp, def, atk, boss) {
  const pool = Math.max(1, hp * (boss ? 6 : hp >= 10000 ? 2.5 : 1));
  const hit = Math.max(1, Math.min(blow(atk, def), boss ? pool * .08 : pool));
  return Math.ceil(pool / hit);
}

export function atlas() {
  const db = database(), common = read('CommonEvents'), maps = read('MapInfos');
  const defaultBgm = read('System').battle_bgm.name, pools = selectors(common);
  const entries = [], names = new Map(), callers = [];
  function add(page, source) {
    entries.push(...collect(page, source, defaultBgm));
    page.list.forEach((c,i) => {
      if (c.code === 117) callers.push({ ce: c.parameters[0], at: source + '#' + i });
    });
  }
  const files = fs.readdirSync(data).filter(f => /^Map\d+\.rvdata2$/.test(f)).sort();
  for (const file of files) {
    const map = read(file.split('.')[0]), id = Number(file.slice(3, -8));
    names.set(id, map.display_name || maps.get(id)?.name || '—');
    for (const ev of [...map.events.values()].sort((a,b) => a.id - b.id))
      ev.pages.forEach((p,i) => add(p, id + '/e' + ev.id + 'p' + i));
  }
  for (const ce of common.filter(Boolean)) add(ce, 'CE' + ce.id);
  const groups = new Map(), targets = new Map();
  for (const entry of entries) {
    const ids = entry.mode === 0 ? [entry.id] : entry.mode === 1
      ? sorted((pools.get(entry.id) || []).flatMap(g => g.ids)) : [];
    const roles = new Set();
    for (const id of ids) {
      const troop = db.Troops[id];
      if (!troop) { roles.add('нет T'); continue; }
      if (!groups.has(id)) groups.set(id, { troop, roles: new Set(), changes: changes(troop, common),
        ownMusic: troop.pages.some(pg => pg.list.some(c => c.code === 132 || c.code === 241)) });
      const g = groups.get(id), boss = entry.boss || g.ownMusic;
      const role = boss ? 'Б' : entry.patrol ? 'П' : 'С';
      roles.add(role);
      if (g.roles.has(role)) continue;
      g.roles.add(role);
      for (const enemy of [...troop.members.map(m => m.enemy_id), ...g.changes.filter(c => c.code === 336).map(c => c.form)]) {
        const key = enemy + '/' + (boss ? 'Б' : 'О');
        if (!targets.has(key)) targets.set(key, { id: enemy, boss, e: db.Enemies[enemy] });
      }
    }
    entry.role = [...roles].sort().join('/') || '?';
  }
  const loadouts = [[1,112], [10,112], [10,113], [25,117], [50,122], [99,122], [99,426]].map(([level,weapon]) =>
    hero(db, 3, threshold(db.Classes[db.Actors[3].class_id].exp_params, level), { weapon }));
  return { db, common, names, files, entries, groups, targets, pools, callers, loadouts };
}

export function markdown(a) {
  const { entries, groups, targets, db, common, names, files, pools, callers, loadouts } = a;
  const enemy = id => 'E' + id + ' ' + (db.Enemies[id]?.name || '—');
  const s = [], counts = f => entries.filter(f).length;
  const ordered = sorted(groups.keys()).map(id => groups.get(id));
  const events = ordered.flatMap(g => g.changes);
  const units = [...targets.values()].sort((x,y) => x.id - y.id || Number(x.boss) - Number(y.boss));
  const mobs = sorted(units.map(u => u.id)).map(id => db.Enemies[id]);
  const values = (u,h) => swings(u.e.params[0], u.e.params[3], h.stats[2], u.boss);
  const labels = loadouts.map(h => h.level + '/W' + h.equips[0]);
  const field = entries.filter(r => !r.source.startsWith('CE'));
  const mapCount = unique(field.map(r => r.source.split('/')[0])).length;
  s.push('# Атлас боёв по команде 301', 'Статический срез базы для 27c834b3797e627ac9ef7f7dc979f4733455c83f. ' +
    'Для повторения запустите `node tools/inspect/progression-atlas.mjs > atlas.md` с той же папкой BS2_GAME_DIR.',
    '## Охват',
    'Прочитано карт ' + files.length + ', из них с прямыми командами боя ' + mapCount +
    '. Найдено **' + entries.length + '** мест вызова, включая ' + field.length + ' на картах и ' +
    (entries.length - field.length) + ' в общих событиях. Явный номер отряда указан в ' + counts(r => r.mode === 0) +
    ' командах, через переменную выбирается в ' + counts(r => r.mode === 1) + '. Разных отрядов с учётом вариантов — ' +
    groups.size + ', разных врагов — ' + mobs.length + '. Это число команд в данных. Частота встреч и достижимость веток в мире не измерялись.',
    table(['Тип по Java','Все 301','Разрешён отход','Разрешено поражение'], ['Б','П','С'].map(role => [
      ({ Б:'Босс', П:'Патруль', С:'Другой сценарный бой' })[role], counts(r => r.role === role),
      counts(r => r.role === role && r.escape), counts(r => r.role === role && r.lose)])),
    'Команды в выбранных отрядах с учётом вложенных CE сгруппированы по назначению. Смена формы — ' +
    events.filter(c => c.code === 336).length + ', появление — ' + events.filter(c => c.code === 335).length +
    ', восстановление — ' + events.filter(c => c.code === 334).length + '. Эти числа обозначают точки сценария, даже если ветви исключают друг друга.',
    '## Что проверить в балансе',
    'Сравнение для Вора A3 со штатной бронёй. В первой колонке указан уровень и оружие. Указан суммарный EXP с начала игры. ' +
    'Далее для каждого комплекта указано число уникальных E на минимальном уроне и число вариантов E с соответствующим режимом HP, где нужно не менее 1000 ударов.',
    table(['Уровень / оружие','Название','EXP','ATK','Урон 1 из ' + mobs.length,
      '≥1000 ударов из ' + units.length], loadouts.map((h,i) => [
      labels[i],db.Weapons[h.equips[0]].name,h.exp,h.stats[2],
      mobs.filter(e => blow(h.stats[2],e.params[3]) === 1).length,units.filter(u => values(u,h) >= 1000).length])),
    '1. Отдельно проверить раннее усиление. W112 выдаётся Вору при старте. У медведя в 101/e5 через CE7 для W113 нужен W112 и один I26. ' +
    'Повторите 51/e13, 51/e15 и 52/e23 до и после улучшения при одинаковом уровне. Для E1, E3 и E184 исходные DEF разные.',
    '2. У S1 при DEF ≥ 2 × ATK остаётся единица. Для E556 с DEF 990 требуется ATK не ниже 496. Сравните два комплекта 99 уровня. ' +
    'W117 и W122 являются звеньями цепочки улучшений кинжала, W426 требует отдельного W421 и пяти I25. Это проверка диапазона оружия. ' +
    'Наличие ресурсов в конкретном сохранении и победа без фарма не установлены.',
    '3. Положительный EXP у ' + mobs.filter(e => e.exp > 0).length + ' врагов, положительные души у ' +
    mobs.filter(e => e.gold > 0).length + '. Проверьте начисление при сменах формы и поднятии союзника. У Нод CE35 меняет души на EXP. ' +
    'Не складывайте награды всех форм или взаимоисключающих команд 301.',
    '### Как читать таблицы',
    'Сначала найдите адрес карта/e…p…#… или CE…#… в указателе вызовов. Для V посмотрите варианты ниже. По T найдите состав и переходы, ' +
    'по E — параметры и удары. Нумерация страниц, команд и слотов начинается с нуля. Условия показывают страницу и открытые ветви. ' +
    '«Иначе» отрицает условие. Для сложных проверок приведён тип 111 и индекс команды. Приоритет страниц, переходы по меткам и изменения состояния не исполняются.',
    'Б — флаг босса по Interpreter.bossMusic и StoryData (последняя 132 до вызова с непустой нестандартной музыкой или любая 132/241 внутри отряда). ' +
    'П — небоссовая страница с маркером Symbols.symbolId или рыцарь 51/e15. С — прочие вызовы. Предполагается, что при старте видна та же страница. ' +
    'Доступ к первому удару и групповым патрулям имеет дополнительные условия.',
    '## Отряды по переменной',
    'Показаны константы из 122, а не промежуточные значения броска. В CE275 для V860 нужен V4 от 1 до 9 из 90, V861 выбирается при S661. ' +
    'Кандидаты не доказывают, что страница встречи включена.',
    table(['Переменная','Источник','Глубина','Номера T'], [...pools].flatMap(([id,gs]) =>
      gs.map(g => ['V'+id,'CE'+g.ce,g.depth,range(g.ids)]))),
    '## Указатель вызовов',
    'Ветви 601, 602 и 603 означают победу, отход и поражение. В столбце «Отход / поражение» указаны разрешения самой команды.',
    table(['Источник','Карта или CE','Условия','T или V','Тип','Отход / поражение','Ветви'],entries.map(r => [
      r.source, r.source.startsWith('CE') ? common[Number(r.source.slice(2).split('#')[0])].name : names.get(Number(r.source.split('/')[0])),
      r.gate || '—', ['T','V','?'][r.mode] + r.id, r.role, (r.escape ? 'да' : 'нет') + ' / ' + (r.lose ? 'да' : 'нет'),
      r.results.join(', ') || '—'])) ,
    '### Где вызываются общие события с боями',
    table(['Событие','Вызовы 117 на картах и в CE'], unique(entries.filter(r => r.source.startsWith('CE')).map(r => Number(r.source.slice(2).split('#')[0])))
      .map(id => ['CE'+id,callers.filter(c => c.ce === id).map(c => c.at).join(', ')])),
    '## Составы отрядов',
    'Знак «+» перед слотом отмечает скрытого участника. Отряд с несколькими типами может иметь разные множители HP в разных вызовах.',
    table(['T','Имя в базе','Тип','Слоты и враги'], ordered.map(g => ['T'+g.troop.id,g.troop.name,[...g.roles].join('/'),
      g.troop.members.map((m,i) => (m.hidden ? '+' : '') + '№' + i + ' ' + enemy(m.enemy_id)).join(', ')])),
    '## Формы, подкрепления и восстановление',
    '334 восстанавливает живого участника или возвращает павшего. 335 показывает скрытого участника. 336 меняет форму существующего участника. ' +
    'Одна и та же форма может появляться несколько раз.',
    table(['Адрес','Условия','Слот','Действие'],events.map(c => [c.where,c.branch || '—',c.slot < 0 ? 'все' : c.slot,
      c.code === 336 ? '336 → ' + enemy(c.form) : c.code === 335 ? '335 появление' : '334 восстановление'])),
    '## Параметры и удары до исчерпания HP',
    'О — обычное масштабирование для П и С (×2,5 с 10000 HP), Б — ×6. Показаны базовые HP и соло при штатном Tune. ' +
    'Последние столбцы — удары по одной форме с полным здоровьем. S1 = 4 ATK − 2 DEF, минимум 1, лимит обычного удара по боссу 8% HP. ' +
    'Нет разброса, стихийных модификаторов, состояний, навыков, сюжета, неуязвимости, переходов по порогам и прерываний. ' +
    'Числа нужны для сравнения защиты и экипировки. Они не предсказывают длительность или возможность победы.',
    table(['Враг','Тип','HP базы','HP соло','DEF','Души',...labels],units.map(u => {
      const [hp,,,def] = u.e.params;
      return [enemy(u.id),u.boss ? 'Б' : 'О',hp,hp * (u.boss ? 6 : hp >= 10000 ? 2.5 : 1),def,u.e.gold,
        ...loadouts.map(h => values(u,h))];
    })));
  return s.join('\n\n') + '\n';
}

if (process.argv[1] && import.meta.url === pathToFileURL(process.argv[1]).href) process.stdout.write(markdown(atlas()));
