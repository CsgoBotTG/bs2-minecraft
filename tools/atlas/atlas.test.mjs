// Regression checks against the original data, not tests of Minecraft gameplay.
import test from 'node:test';
import { execFileSync } from 'node:child_process';
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import assert from 'node:assert/strict';
import { loadMarshal } from '../../vendor/bs2vr/BLACKSOULS_VR/app/src/marshal.js';
import { pageConditions } from './extract.mjs';

const root = fileURLToPath(new URL('../../', import.meta.url));
const data = path.resolve(process.env.BS2_GAME_DIR || path.join(root,'gamedata'),'Data');
const read = n => loadMarshal(fs.readFileSync(path.join(data,n+'.rvdata2')));
const ce = read('CommonEvents'), troops = read('Troops'), maps = new Map();
function event(m,e) {
  if (!maps.has(m)) maps.set(m,read('Map'+String(m).padStart(3,'0')));
  return maps.get(m).events.get(e);
}
const list = (m,e,p=0) => event(m,e).pages[p].list;
const conditions = (m,e) => event(m,e).pages.map(pg => pageConditions(pg.condition).join(' & '));
function command(commands, i, code, ...args) {
  const c = commands[i];
  assert.deepEqual([c.code, ...c.parameters.slice(0,args.length)], [code,...args], '#'+i);
}
const on = (commands,i,id) => command(commands,i,121,id,id,0);

test('third knock, corpse, cat and shortened second entry', () => {
  assert.deepEqual(conditions(1,6),['','A','B','S27','I68','I47','C']);
  const fall = list(1,6,2);
  command(fall,5,205,8);
  const route = fall[5].parameters[1];
  assert.ok(route.wait);
  assert.deepEqual(route.list.map(c => c.code),[...Array(10).fill(1),0]);
  command(fall,17,251);
  on(fall,19,27);
  command(list(1,9,1),3,102);
  assert.deepEqual(conditions(51,95).slice(-4),['A','S15 & S109','V11≥1','S14']);
  command(list(52,23),34,301,0,174,false,true);
  command(list(52,23),61,117,11);
  command(list(52,23),62,123,'A',0);
  command(troops[174].pages[0].list,3,111,4,1,4,298);
});

test('V9, V10, V11 and the book of the next cycle', () => {
  const rows = fs.readFileSync(path.join(root,'docs/reference/bs2-atlas/counters.tsv'),'utf8').split(/\n/);
  const sources = n => rows.filter(r => r.endsWith('\tV'+n+'+=1') && /^\d/.test(r)).map(r => r.split('p')[0]);
  assert.equal(sources(9).length,17);
  assert.equal(sources(10).length,6);
  assert.equal(new Set(sources(11)).size,40);
  command(list(2,58,1),66,122,9,9,1,0,1);
  command(list(60,3,2),167,128,131,0,0,1);
  const cycle = ce[201].list;
  command(cycle,256,111,1,10,0,6,1);
  command(cycle,257,111,1,9,0,10,1);
  command(cycle,258,111,10,131,true);
  on(cycle,259,517);
  command(list(110,8),27,121,517,517,1);
});

test('A–E use different battles, nine covenant checks for B', () => {
  assert.deepEqual(conditions(175,6),['V8≥1','V8≥2','V8≥3','S505']);
  for (const [p,first,second,win,lose] of [[0,22,143,227,235],[1,23,132,217,225],[2,23,145,227,236]]) {
    const branch = list(175,6,p);
    command(branch,first,301,0,309,false,true);
    command(branch,second,301,0,310+p,false,true);
    on(branch,win,511);
    command(branch,lose,353);
  }
  on(list(175,6),106,507);
  on(list(175,6),316,509);
  on(list(175,6),264,510);
  command(ce[34].list,389,111,1,11,0,10,1);
  [68,69,70,71,72,74,75,81,100].forEach((v,i) => command(ce[34].list,400+i,111,1,v,0,3,1));
  on(ce[34].list,409,516);
  on(list(192,2),17,508);
});

test('F/G, persistent access and separate checks for H/H*', () => {
  on(list(179,3),142,512);
  on(list(187,6),55,513);
  on(list(121,1),169,524);
  command(list(169,8,2),43,128,152,0,0,1);
  command(list(374,74),44,301,0,620);
  command(list(374,74),425,201,0,387,12,10);
  command(list(374,74),447,201,0,387,11,10);
  command(list(389,34),42,117,189);
  command(list(389,34),173,111,10,152,true);
  command(list(389,34),177,201,0,391,8,6);
  command(list(389,34),186,354);
  command(list(391,2),258,354);
});

test('DLC access, lamp steps, letter, Florence and parallel house input', () => {
  for (const m of [26,201]) assert.ok(list(m,4).some(c=>c.code===201 && c.parameters[1]===28));
  assert.deepEqual(conditions(152,37),['','V11≥1']);
  assert.equal(conditions(107,22)[0],'S524');
  on(list(202,10),50,653);
  assert.deepEqual(conditions(304,3),['','S653','S866','S15','S14']);
  assert.deepEqual(conditions(324,8),['S14']);
  assert.deepEqual(conditions(312,39),['V881≥4','S884']);
  for (let i=3;i<=30;i+=3) command(list(312,39),i,122,885,885,1,0,1);
  on(list(312,39),33,884);
  assert.deepEqual(conditions(34,190).slice(6),['S177 & V11≥10','D','S175','S902']);
  command(list(34,190,6),24,126,191,0,0,1);
  for (const [p,take,flag] of [[0,193,245],[1,67,119]]) {
    command(list(329,112,p),take,126,191,1,0,1);
    on(list(329,112,p),flag,895);
  }
  on(list(370,13),9,1059);
  on(list(370,18),14,1062);
  command(troops[620].pages[0].list,78,111,0,1062,0);
  command(troops[620].pages[0].list,80,129,113,0);
  on(list(378,1),128,947);
  assert.deepEqual([ce[353].trigger,ce[353].switch_id],[2,947]);
});

test('bounded CLI filters, raw indices and malformed input', () => {
  const cli = (...args) => execFileSync(process.execPath,['tools/inspect/scene.mjs',...args],
    {cwd:root,encoding:'utf8',stdio:['ignore','pipe','pipe']});
  assert.match(cli('map',312,39),/Total 2\b/);
  assert.match(cli('flag','S999'),/363\/e3p1@~11/);
  assert.match(cli('flag','V11',52),/52\/e23p0#56/);
  assert.match(cli('flag','S884','CE'),/CE201#77/);
  assert.match(cli('out',52),/2\(70,26\)/);
  assert.match(cli('in',2),/52\/e18p0/);
  assert.match(cli('calls',71),/RCE\t97\t10/);
  assert.match(cli('battle',174),/T174p0/);
  assert.match(cli('region',97),/Total 19\b/);
  assert.match(cli('counter',9,'--limit',1),/--offset 1/);
  assert.match(cli('sen',51),/S14/);
  assert.match(cli('raw','312/e39p0','27:33'),/#33 121 \[884,884,0\]/);
  assert.match(cli('raw','CE201','256:259'),/#259/);
  assert.match(cli('raw','T174p0','3:3'),/#3/);
  assert.throws(()=>cli('raw','../Map001'));
  assert.throws(()=>cli('raw','1/e6p2','600:620'));
});
