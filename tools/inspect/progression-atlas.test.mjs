import { test } from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import { data } from './progression-routes.mjs';
import { atlas, changes, collect, markdown, selectors, swings } from './progression-atlas.mjs';

const cmd = (code, indent, ...parameters) => ({code, indent, parameters});

test('adjacent 301 branches retain conditions, previous music, exits and separate outcomes', () => {
  const page = { trigger: 2, move_route: { list: [cmd(45, 0, 'enable_symbol_encount(3)')] },
    condition: { switch1_valid: true, switch1_id: 8 },
    list: [cmd(111,0,1,4,0,2,0),cmd(132,1,{name:'custom'}),cmd(301,1,0,174,false,true),
      cmd(601,1),cmd(0,2),cmd(603,1),cmd(604,1),cmd(411,0),cmd(132,1,{name:'battle'}),
      cmd(301,1,1,855,true,false),cmd(602,1),cmd(604,1),cmd(412,0)] };
  const [a,b] = collect(page,'5/e3p1','battle');
  assert.equal(a.source,'5/e3p1#2');
  assert.equal(a.gate,'S8 / #0 V4=2');
  assert.deepEqual(a.results,['601#3','603#5']);
  assert.ok(a.boss && !a.escape && a.lose);
  assert.equal(b.gate,'S8 / иначе #0 V4=2');
  assert.deepEqual(b.results,['602#10']);
  assert.ok(!b.boss && b.patrol && b.mode === 1 && b.id === 855);
});

test('rolls are not troop assignments, nested CE is cycle-safe and keeps slot zero', () => {
  const events = [null, {id:1, list:[cmd(334,0,0),cmd(117,0,1)]},
    {id:2,list:[cmd(111,0,1,117,0,3,1), cmd(122,1,855,855,0,2,1,9),cmd(122,1,855,855,0,0,377)]}];
  assert.deepEqual(selectors(events).get(855), [{ce:2, depth:'V117≥3', ids:[377]}]);
  const rows = changes({id:3,pages:[{condition:{},list:[cmd(335,0,1),cmd(336,0,0,88),cmd(117,0,1)]}]}, events);
  assert.deepEqual(rows.map(r => [r.slot,r.code]), [[1,335],[0,336],[0,334]]);
  assert.equal(rows[1].form,88);
  assert.equal(rows[2].where,'T3p0#2→CE1#0');
});

test('ordinary, elite, boss, floor and single hit cap', () => {
  assert.equal(swings(180,10,18,false),4);
  assert.equal(swings(10000,20,35,false),250);
  assert.equal(swings(3000,14,18,true),410);
  assert.equal(swings(950000,990,495,true),5700000);
  assert.equal(swings(100,14,680,true),13);
});

test('all direct and variable battles, forms and generated rows in the reference database', {
  skip: !fs.existsSync(path.join(data, 'Troops.rvdata2'))
}, () => {
  const ref = atlas(), { entries, groups, pools, targets } = ref;
  assert.deepEqual([ref.files.length,entries.length,groups.size,targets.size],[410,4707,571,533]);
  assert.equal(new Set(entries.map(r => r.source)).size, entries.length);
  assert.equal(entries.filter(r => r.mode === 1).length,522);
  assert.equal(entries.filter(r => r.source.startsWith('CE')).length,29);
  assert.deepEqual(['П','Б','С'].map(role => entries.filter(r => r.role === role).length),[2716,837,1154]);
  assert.deepEqual(pools.get(855).map(g => g.ids.length),[9,30,50,56,51,63,81]);
  assert.equal(pools.get(861)[0].ids.at(-1),512);
  assert.equal(entries.find(r => r.source === '51/e15p0#1').role,'П');
  assert.deepEqual(groups.get(174).changes.filter(r => r.code === 336).map(r => r.form),[184,326,328]);
  assert.ok(groups.get(620).changes.some(r => r.code === 335 && r.slot === 2));
  const report = markdown(ref);
  assert.match(report,/175\/e6p0#143 .*#112 S14 .*T310/);
  assert.match(report,/E556 .*5700000.*7703/);
  assert.doesNotMatch(report,/undefined|NaN|\[object Object\]/);
});
