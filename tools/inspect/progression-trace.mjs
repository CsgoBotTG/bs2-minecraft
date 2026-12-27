// node tools/inspect/progression-trace.mjs LOG [LOG ...]
// One server log per run with -Dbs2mc.combatTrace=true. No save paths or player names in the output.
import fs from 'node:fs';
import { pathToFileURL } from 'node:url';

export function summary(text) {
  const choices = {}, releases = {}, results = {}, victims = new Map(), contacts = [];
  const attacks = new Set(), swingsByEnemy = {};
  let lowestStamina = null, lowStaminaContacts = 0;
  let clicks = null, ticks = null, heals = 0, attempts = 0, swings = 0, weak = 0, blocked = 0;
  let firstSpectator = null, firstEmpty = null;
  let started = null, missedLines = 0, lines = 0, godOff = false, godOn = false;
  const count = (obj, key) => obj[key] = (obj[key] ?? 0) + 1;
  for (const line of text.split(/\r?\n/)) {
    let m;
    if (line.includes('[CHAT] God mode off.')) godOff = true;
    if (line.includes('[CHAT] God mode on.')) godOn = true;
    if ((m = /devShot: duel ended after (\d+) clicks in (\d+) ticks/.exec(line))) {
      clicks = +m[1]; ticks = +m[2];
    }
    if ((m = /devShot: swing after E(\d+) .*?skill=(\d+).*?tick=(\d+).*?spectator=true/.exec(line))) {
      firstSpectator ??= { enemy: +m[1], skill: +m[2], tick: +m[3] };
    }
    if ((m = /probe: tick=(\d+) .*?stamina=([\d.]+)/.exec(line)) && +m[2] === 0) firstEmpty ??= +m[1];
    if (line.includes('devShot: flask at tick')) heals++;
    if ((m = /combat: choose E(\d+) #\d+ tick=(\d+).*? skill=(\d+)/.exec(line))) {
      count(choices, 'E' + m[1] + '/S' + m[3]);
      started ??= +m[2];
    }
    if ((m = /combat: swing .*? strength=([\d.]+)/.exec(line))) {
      swings++;
      const enemy = / player=\d+ (E\d+) #/.exec(line);
      if (enemy) count(swingsByEnemy, enemy[1]);
      if (+m[1] < .9) weak++;
    }
    if (line.includes('combat: exit ') && line.includes(' next=STAGGER ')) blocked++;
    if ((m = /devShot: swing release E(\d+) #(\d+) skill=(\d+) start=(\d+) tick=(\d+) .*? (LINE|CIRCLE|SECTOR) .*?inside=(true|false)/.exec(line))) {
      count(releases, 'E' + m[1] + '/S' + m[3]);
      attacks.add(m[2] + '/' + m[4] + '/' + m[5]);
      if (m[6] === 'LINE') { lines++; if (m[7] === 'false') missedLines++; }
    }
    if ((m = /combat: contact tick=(\d+) source=(\d+) skill=\d+ target=(\d+) result=(\w+) hp=([\d.]+)/.exec(line))) {
      attempts++;
      count(results, m[4]);
      const row = { tick: +m[1], source: +m[2], target: +m[3], result: m[4], hp: +m[5] };
      // Stamina is sampled after resolving the blow. A perfect guard may already have refilled it.
      const reserve = / stamina=([\d.eE+-]+)/.exec(line);
      if (reserve && Number.isFinite(+reserve[1]) && !line.includes('spectator=true')) {
        lowestStamina = Math.min(lowestStamina ?? Infinity, +reserve[1]);
        if (+reserve[1] <= .05) lowStaminaContacts++; // PlayerCombat.EMPTY_STAMINA
      }
      contacts.push(row);
      if (!victims.has(row.target)) victims.set(row.target, []);
      victims.get(row.target).push(row);
    }
  }
  const gaps = [];
  for (const rows of victims.values()) {
    rows.sort((a, b) => a.tick - b.tick);
    for (let i = 1; i < rows.length; i++) gaps.push(rows[i].tick - rows[i - 1].tick);
  }
  // A short interval alone does not prove stun or lack of every possible response.
  return { godOff, godOn, clicks, ticks, flaskKeys: heals, loggedSwings: swings, weakSwings: weak,
    swingsByEnemy, lowestStamina, lowStaminaContacts: lowestStamina == null ? null : lowStaminaContacts,
    shortestGap: gaps.reduce((min, t) => Math.min(min ?? Infinity, t), null),
    gaps1to6: gaps.filter(t => t > 0 && t < 7).length,
    choices, releases, releaseWaves: attacks.size, lines, outsideLines: missedLines, staggerExits: blocked,
    attempts, results, victims: victims.size, sameTick: gaps.filter(t => !t).length,
    gaps7to14: gaps.filter(t => t >= 7 && t < 15).length,
    firstContactAfterChoice: started != null && contacts[0]?.tick >= started ? contacts[0].tick - started : null,
    firstEmptySample: firstEmpty, firstSpectator,
    spectatorAfterChoice: firstSpectator && started != null && firstSpectator.tick >= started ? firstSpectator.tick - started : null,
    minimumObservedHP: contacts.reduce((v, c) => v == null ? c.hp : Math.min(v, c.hp), null) };
}

if (process.argv[1] && import.meta.url === pathToFileURL(process.argv[1]).href) {
  if (!process.argv[2]) throw Error('Expected one server log per run');
  for (const file of process.argv.slice(2)) console.log(JSON.stringify(summary(fs.readFileSync(file, 'utf8'))));
}
