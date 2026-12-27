// node tools/inspect/progression-routes.mjs [actor 2..10] [--experiment]
// Static, neutral-element estimates. No save, input, AI, flags or actual rewards are inferred.
// Each row tests one enemy in isolation. Late encounters are separate probes, not consecutive kills.
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath, pathToFileURL } from 'node:url';
import { loadMarshal } from '../../vendor/bs2vr/BLACKSOULS_VR/app/src/marshal.js';

export const data = path.join(process.env.BS2_GAME_DIR || fileURLToPath(new URL('../../gamedata', import.meta.url)), 'Data');
export function database() {
  const read = name => loadMarshal(fs.readFileSync(path.join(data, name + '.rvdata2')));
  return Object.fromEntries(['Enemies', 'Actors', 'Classes', 'Weapons', 'Armors', 'Skills', 'Items', 'Troops']
    .map(name => [name, read(name)]));
}

// Hero.expFor and Hero.params, fresh class with optional Nod oath (spirit 1).
export function threshold([basis, extra, a, b], lv) {
  return Math.round(basis * (lv - 1) ** (.9 + a / 250) * lv * (lv + 1) / (6 + lv * lv / 50 / b) + (lv - 1) * extra);
}

export function hero(db, id, exp, { nod = false, weapon, red = 0 } = {}) {
  const actor = db.Actors[id], cls = db.Classes[actor.class_id];
  let level = 1;
  while (level < actor.max_level && exp >= threshold(cls.exp_params, level + 1)) level++;
  const equips = [...actor.equips];
  if (weapon !== undefined) equips[0] = weapon;
  const gear = equips.map((item, i) => (i ? db.Armors : db.Weapons)[item]).filter(Boolean);
  const sources = nod ? [...gear, db.Actors[17]] : gear;
  const rates = Array(8).fill(1);
  for (const s of sources) for (const f of s.features) if (f.code === 21) rates[f.data_id] *= f.value;
  const stats = rates.map((rate, i) => {
    const flat = gear.reduce((v, g) => v + g.params[i], cls.params.data[level * 8 + i]);
    return Math.max(i === 1 ? 0 : 1, Math.trunc((flat + (i === 2 ? red * 2 : 0)) * rate));
  });
  const features = [actor, cls, ...sources].flatMap(s => s.features);
  const ids = new Set(cls.learnings.filter(x => x.level <= level).map(x => x.skill_id));
  for (const f of features) if (f.code === 43) ids.add(f.data_id);
  const skills = [...ids].filter(i => {
    const s = db.Skills[i];
    return i !== 12 && s?.name.trim() && s.stype_id > 0 &&
      !features.some(f => (f.code === 44 && f.data_id === i) || (f.code === 42 && f.data_id === s.stype_id));
  });
  const pha = (nod ? db.Actors[17].features : []).filter(f => f.code === 23 && f.data_id === 3)
    .reduce((v, f) => v * f.value, 1);
  return { id, exp, level, equips, stats, skills, flask: Math.min(1, .5 * pha) };
}

// S1 before spread, phase, charge and the boss cap. Optional experiment only for plain attacks.
export function blow(atk, def, experiment = false) {
  let raw = 4 * atk - 2 * def;
  if (!experiment) return Math.max(1, raw);
  // Match the value and slope at DEF = ATK. Positive tail, diminishing returns above 1000 raw damage.
  if (def > atk) raw = 2 * atk * atk / def;
  if (raw > 1000) return 1000 + 1000 * Math.log1p((raw - 1000) / 1000);
  return Math.max(1, raw);
}

export function probe(db, h, enemy, skill, boss, party, experiment = false) {
  const e = db.Enemies[enemy], s = db.Skills[skill];
  if (!e.actions.some(a => a.skill_id === skill)) throw Error('Action missing E' + enemy + '/S' + skill);
  const [hp, , atk, def] = h.stats, [base, , power, armor] = e.params;
  const elite = base >= 10000;
  const pool = base * (boss ? 6 : elite ? 2.5 : 1) * (1 + (party - 1) * (boss ? .6 : elite ? .45 : .3));
  const hit = blow(atk, armor, experiment);
  // Narrow subset only. No execution, element, target splitting, or hit scheduling here.
  const m = /^a\.(atk|mhp) \* ([\d.]+)(?: - b.def \* ([\d.]+))?$/.exec(s.damage.formula.trim());
  if (!m || s.damage.type !== 1) throw Error('Unsupported probe S' + skill);
  const raw = Math.max(0, (m[1] === 'atk' ? power : base) * Number(m[2]) - def * Number(m[3] || 0));
  const count = damage => damage > 0 ? Math.ceil(hp / damage) : null;
  const swings = rate => Math.ceil(pool / Math.max(1, Math.min(hit * rate, boss ? pool * .08 : pool)));
  const variance = db.Skills[1].damage.variance / 100;
  return { enemy, skill, party, pool, hit, swings: swings(1), badSwings: swings(1 - variance),
    raw, hitsToDie: count(raw), badHitsToDie: count(raw * (1 + s.damage.variance / 100)),
    repeats: s.repeats, allRepeatsLethal: raw * s.repeats >= hp };
}

// Map 51 events 11–16,52 and map 52/e9. One 301 branch per event.
// Map 5 sample avoids conditional invaders and events with several different troop choices.
export const hole = [6, 6, 1, 1, 3, 4, 6, 6];
export const street = [19, 19, 18, 19, 16, 19, 19, 17, 16, 17, 17, 21, 21, 19, 17, 17, 18, 16, 16, 19];
export function income(db, troops) {
  return troops.reduce((sum, t) => {
    const members = db.Troops[t].members;
    if (members.length !== 1 || members[0].hidden) throw Error('Check encounter T' + t);
    return sum + db.Enemies[members[0].enemy_id].gold;
  }, 0);
}

export function routes(db, id, experiment = false) {
  const rows = [];
  function stage(route, exp, enemies, nod = true) {
    const h = hero(db, id, exp, { nod });
    rows.push({ route, ...h, probes: enemies.flatMap(([e, s, boss = true]) =>
      [1, 2].map(n => probe(db, h, e, s, boss, n, experiment))) });
  }
  stage('start', 0, [[1, 58, false], [184, 59]], false);
  stage('loss-before-Nod', 0, [[11, 65, false], [195, 269]]);
  stage('gift-only', 500, [[11, 65, false]]);
  for (const [route, visits] of [['quick', 0], ['explore', 1], ['repeat', 2]]) {
    // CE35 full exchange on returning to Nod. E184 only, never E185 + E184.
    const opening = db.Enemies[184].gold + (visits ? income(db, hole) : 0);
    stage(route + '/city', opening, [[11, 65, false], [195, 269]]);
    const middle = opening + visits * income(db, street) + db.Enemies[195].gold;
    stage(route + '/middle', middle, [[162, 70], [252, 265]]);
    const late = middle + db.Enemies[252].gold + (visits ? db.Enemies[162].gold : 0);
    stage(route + '/late', late, [[268, 518], [489, 772], [556, 976], [558, 989], [560, 431]]);
  }
  stage('level-cap', threshold(db.Classes[db.Actors[id].class_id].exp_params, 99), [[556, 976]]);
  return rows;
}

if (process.argv[1] && import.meta.url === pathToFileURL(process.argv[1]).href) {
  const db = database(), experiment = process.argv.includes('--experiment');
  const enemies = db.Enemies.filter(Boolean);
  const actors = process.argv.slice(2).filter(x => x !== '--experiment').map(Number);
  if (actors.some(id => !Number.isInteger(id) || id < 2 || id > 10)) throw Error('Expected actor 2..10');
  console.log(JSON.stringify({ mode: experiment ? 'experiment' : 'baseline', enemies: enemies.length,
    exp: enemies.filter(e => e.exp > 0).map(e => e.id), gold: enemies.filter(e => e.gold > 0).length,
    hole: income(db, hole), street: income(db, street), redPrice: db.Items[11].price,
    rows: (actors.length ? actors : [2,3,4,5,6,7,8,9,10]).flatMap(id => routes(db, id, experiment)) }, null, 2));
}
