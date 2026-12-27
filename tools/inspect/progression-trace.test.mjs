import test from 'node:test';
import assert from 'node:assert/strict';
import { summary } from './progression-trace.mjs';

test('separate victims, count overlapping releases and never infer a hit from a warning', () => {
  const contact = (t, id) => 'combat: contact tick=' + t + ' source=4 skill=53 target=' + id + ' result=HIT hp=8.5';
  const release = 'devShot: swing release E184 #4 skill=53 start=10 tick=30 duration=1.0s LINE radius=8 inside=false';
  const result = summary(['combat: choose E184 #4 tick=5 turn=2 skill=53', release, release,
    contact(30, 1), contact(30, 2), contact(30, 1), contact(42, 2)].join('\n'));
  assert.equal(result.victims, 2);
  assert.equal(result.sameTick, 1);
  assert.equal(result.gaps7to14, 1);
  assert.equal(result.firstContactAfterChoice, 25);
  assert.equal(result.releaseWaves, 1);
  assert.equal(result.outsideLines, 2);
  assert.equal(result.results.HIT, 4);
});

test('an incomplete duel has no duration, a click is not a hit', () => {
  assert.equal(summary('').ticks, null);
  const s = summary('devShot: duel ended after 3 clicks in 40 ticks\ncombat: swing tick=1 player=2 E1 #3 skill=1 hits=1 strength=0.4 phase=CHASE');
  assert.equal(s.clicks, 3);
  assert.equal(s.loggedSwings, 1);
  assert.equal(s.weakSwings, 1);
  assert.equal(s.minimumObservedHP, null);
});

test('a restored health bar does not erase the transition to spectator', () => {
  const s = summary(['combat: choose E185 #95 tick=36972 skill=1',
    'probe: tick=50 period=3 keys=14 enemy=185 remaining=464.8 hp=19.5 stamina=0.0',
    'devShot: swing after E184 #95 skill=53 start=37400 tick=37437 duration=1.83s LINE hp=20.00 spectator=true'].join('\n'));
  assert.equal(s.firstEmptySample, 50);
  assert.deepEqual(s.firstSpectator, { enemy: 184, skill: 53, tick: 37437 });
  assert.equal(s.spectatorAfterChoice, 465);
});

test('separate forms, target clocks, missing reserves and stamina after death', () => {
  const contact = (t, target, extra) =>
    `combat: contact tick=${t} source=4 skill=1 target=${target} result=HIT hp=9 ${extra}`;
  const old = summary(contact(1, 1, ''));
  assert.equal(old.lowestStamina, null);
  assert.equal(old.lowStaminaContacts, null);
  assert.equal(old.shortestGap, null);
  const s = summary([
    'combat: swing tick=1 player=2 E185 #4 skill=1 hits=1 strength=1.0',
    'combat: swing tick=2 player=2 E184 #4 skill=1 hits=1 strength=0.9',
    contact(10, 1, 'spectator=false stamina=0.05'),
    contact(11, 2, 'spectator=false stamina=0.5'),
    contact(16, 1, 'spectator=true stamina=0.0')
  ].join('\n'));
  assert.deepEqual(s.swingsByEnemy, { E185: 1, E184: 1 });
  assert.equal(s.lowestStamina, .05);
  assert.equal(s.lowStaminaContacts, 1);
  assert.equal(s.shortestGap, 6);
  assert.equal(s.gaps1to6, 1);
});
