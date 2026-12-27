import assert from 'node:assert/strict';
import { test } from 'node:test';
import { existsSync, readFileSync } from 'node:fs';
import { resolve } from 'node:path';

const data = process.env.BS2_DATA_DIR || resolve(process.env.BS2_GAME_DIR ?? resolve(import.meta.dirname, '../../gamedata'), 'Data');
const route = existsSync(resolve(data, 'Map312.rvdata2')) ? test : test.skip;
const cache = new Map();
async function load(name) {
  const { loadMarshal } = await import('../../vendor/bs2vr/BLACKSOULS_VR/app/src/marshal.js');
  if (!cache.has(name)) cache.set(name, loadMarshal(readFileSync(resolve(data, name + '.rvdata2'))));
  return cache.get(name);
}
const events = async id => (await load('Map' + id)).events;
const page = async (id, e, p=0) => (await events(id)).get(e).pages[p];
const args = (p, code) => p.list.filter(c => c.code === code).map(c => c.parameters);
const transfers = p => args(p,201).map(a => a.slice(1,4));
function command(p, index, code, parameters) {
  const c = p.list[index];
  assert.deepEqual([c.code, ...c.parameters], [code, ...parameters]);
}
function gate(p, id, value) {
  const c = p.condition;
  if (value === undefined) assert.deepEqual([c.switch1_valid,c.switch1_id], [true,id]);
  else assert.deepEqual([c.variable_valid,c.variable_id,c.variable_value], [true,id,value]);
}

route('G unlocks the boat separately from the first and repeat doors', async () => {
  command(await page(121,1),169,121,[524,524,0]);
  const boat = await page(107,22);
  gate(boat,524);
  assert.deepEqual(transfers(boat), [[304,15,44]]);
  command(await page(202,10),50,121,[653,653,0]);
  const door = (await events(304)).get(3).pages;
  assert.equal(door[0].list[0].code,250);
  assert.deepEqual(door.map(transfers), [[],[[310,20,6]],[[310,20,6]],[],[]]);
  [653,866,15,14].forEach((s,i) => gate(door[i+1],s));
  command(door[1],26,121,[866,866,0]);
  assert.deepEqual(transfers(await page(310,21)), [[312,9,8]]);
  assert.deepEqual(transfers(await page(312,11)), [[310,7,23]]);
});

route('the chase, shelter and one-HP return have distinct exits', async () => {
  for (const e of [21,22,23]) {
    assert.deepEqual(transfers(await page(312,e)), [[313,8,18]]);
    const repeat = await page(312,e,1);
    gate(repeat,868);
    assert.deepEqual(transfers(repeat), [[316,8,18]]);
  }
  assert.deepEqual(args(await page(313,16),230).flat(), [10,60,120,160,250]);
  command(await page(313,15,2),3,117,[304]);
  const contact = (await load('CommonEvents'))[304];
  assert.deepEqual(args(contact,111).at(-1), [1,12,0,1,0]);
  assert.deepEqual(transfers(contact), [[310,14,10]]);
  for (const e of [2,8,9]) {
    const exit = await page(313,e);
    assert.deepEqual(transfers(exit), [[316,8,18]]);
    assert.deepEqual(args(exit,121), [[868,868,0],[869,869,1],[870,870,1],[7,7,1]]);
  }
  assert.deepEqual(transfers(await page(313,7)), [[314,11,7]]);
  const timer = await page(314,2);
  command(timer,40,121,[871,871,0]);
  command(timer,58,121,[871,871,1]);
  const cells = [...(await events(314)).values()].filter(e => e.pages.some(p =>
    p.trigger === 1 && p.condition.switch1_valid && p.condition.switch1_id === 871 &&
    args(p,121).some(([id,,off]) => id === 872 && !off)));
  const expected = [];
  for (let y=7; y<=10; y++) for (let x=7; x<=14; x++)
    if (y>8 || x<=12 || (y===8 && x===14)) expected.push([x,y]);
  assert.deepEqual(cells.map(e => [e.x,e.y]).sort(), expected.sort());
  for (const [e,s,dest] of [[34,872,[310,20,6]],[33,868,[313,57,5]]]) {
    const p = await page(314,e);
    gate(p,s);
    assert.deepEqual(transfers(p), [dest]);
  }
});

route('ward stairs and side rooms preserve both ends of each transfer', async () => {
  for (const [from,e,to,x,y,back,bx,by] of [
    [316,7,319,10,20,2,8,6], [319,6,321,12,19,13,11,5],
    [316,14,318,50,18,7,47,9], [316,15,318,10,18,6,33,9],
    [319,14,320,11,38,23,49,9], [319,15,320,43,38,22,62,9],
    [321,3,322,16,38,13,51,10], [321,31,324,10,28,3,66,10], [321,24,358,11,23,4,30,10]
  ]) {
    assert.deepEqual(transfers(await page(from,e)), [[to,x,y]]);
    assert.deepEqual(transfers(await page(to,back)), [[from,bx,by]]);
  }
  command(await page(312,12,1),1,126,[47,1,0,1]);
  assert.deepEqual(transfers(await page(312,12,2)), [[323,9,18]]);
  assert.deepEqual(transfers(await page(323,13)), [[312,4,35]]);
  const diary = await page(324,8);
  gate(diary,14);
  assert.deepEqual(diary.list.flatMap((c,i) => c.code===250 && c.parameters[0].name==='Book1' ? [i] : []),
    [0,20,35,48,66]);
});

route('piano and four separate item sources feed the four lamp choices', async () => {
  const piano = await page(320,119);
  gate(piano,883,2);
  command(piano,110,121,[896,896,0]);
  const later = await page(320,119,1);
  gate(later,883,3);
  assert.ok(!args(later,121).some(([s]) => s===896));
  gate(await page(320,126),896);
  for (const [map,e] of [[318,39],[320,126],[324,17],[327,2]])
    assert.deepEqual(args(await page(map,e),126), [[190,0,0,1]]);
  for (const [e,s] of [[4,873],[2,874],[6,875],[5,876]]) {
    const lamp = await page(312,e);
    command(lamp,0,104,[884]);
    command(lamp,1,111,[1,884,0,190,0]);
    command(lamp,2,126,[190,1,0,1]);
    command(lamp,3,122,[881,881,1,0,1]);
    command(lamp,5,121,[s,s,0]);
    assert.ok([2,3,5].every(i => lamp.list[i].indent === 1));
    const lit = await page(312,e,1);
    gate(lit,s);
    assert.deepEqual(args(lit,126), []);
  }
});

route('the fifth stop needs three lit lamps, the two stair lanes need four', async () => {
  command(await page(321,2),5,121,[867,867,0]);
  for (const [i,[map,e]] of [[312,20],[316,13],[319,10],[321,19]].entries()) {
    const p = await page(map,e,map===312 ? 1 : 0);
    gate(p,867);
    command(p,0,122,[882,882,0,0,i+1]);
    assert.deepEqual(transfers(p), [[317,10,9]]);
  }
  const lift = (await events(317)).get(3).pages;
  gate(lift[1],881,3);
  gate(lift[2],886);
  gate(lift[3],885);
  command(lift[1],257,121,[886,886,0]);
  command(lift[1],258,122,[882,882,0,0,5]);
  assert.deepEqual(lift.map(p => transfers(p).some(([id]) => id===325)), [false,true,true,false]);
  assert.deepEqual(transfers(lift[3]), [[312,38,10],[316,27,9],[319,36,9],[321,25,10]]);
  const last = await page(327,2);
  assert.deepEqual(transfers(last), [[310,20,6]]);
  command(last,36,121,[885,885,0]);
  const stairs = await page(312,39);
  gate(stairs,881,4);
  assert.deepEqual(args(stairs,122), Array(10).fill([885,885,1,0,1]));
  command(stairs,33,121,[884,884,0]);
  gate(await page(312,39,1),884);
  const hall = [...(await events(312)).values()];
  for (let n=1; n<=10; n++) for (const x of [23,24]) {
    const p = hall.find(e => e.x===x && e.y===10-n).pages[0];
    gate(p,885,n);
    assert.deepEqual(transfers(p), n===10 ? [[328,x-12,88]] : []);
  }
});

route('CE201 keeps the boat but clears the meeting, first ride and lamp switches', async () => {
  const resets = args((await load('CommonEvents'))[201],121);
  const writes = id => resets.filter(([lo,hi]) => id>=lo && id<=hi).map(a=>a[2]);
  assert.deepEqual(writes(524),[]);
  for (const id of [653,866,867,868,873,874,875,876,884,885,886])
    assert.deepEqual(writes(id),[1], 'S'+id);
});

route('the pursuer is placed on the hero before one of three skippable moves', async () => {
  command(await page(313,11),63,121,[869,869,0]);
  const delay = await page(313,16);
  gate(delay,869);
  command(delay,0,122,[4,4,0,2,1,5]);
  command(delay,21,121,[870,870,0]);
  const chase = await page(313,16,1);
  command(chase,0,122,[63,63,0,3,5,-1,0]);
  command(chase,1,122,[64,64,0,3,5,-1,1]);
  command(chase,2,203,[15,1,63,64,0]);
  command(chase,3,122,[4,4,0,2,1,3]);
  assert.deepEqual(args(chase,205).map(([target,r]) => [target,r.skippable,r.list[0].code]),
    [[15,true,1],[15,true,3],[15,true,4]]);
  command(chase,28,121,[870,870,1]);
});

route('shelter detection ends before the door opens and both outcomes stop the timer', async () => {
  const timer = await page(314,2);
  assert.equal(timer.trigger,4);
  assert.deepEqual(args({list:timer.list.slice(41,58)},230).flat(),[80,80,600,80,80,80,80]);
  command(timer,60,230,[360]);
  command(timer,69,121,[868,868,0]);
  for (const [i,flag] of [[1,872],[2,868]]) {
    const off = await page(314,2,i);
    gate(off,flag);
    assert.equal(off.trigger,0);
    assert.ok(off.list.every(c=>!c.code));
  }
});

route('calling from the south opens the piano on either second reply, ignoring does not', async () => {
  const encounter = await page(321,22);
  command(encounter,0,111,[6,-1,8]);
  const branches = encounter.list.flatMap((c,i)=>c.code===402 ? [[i,c.indent,c.parameters[0]]] : []);
  assert.deepEqual(branches,[[5,1,0],[23,2,0],[75,2,1],[109,1,1]]);
  const writes = encounter.list.flatMap((c,i)=>c.code===122 && c.parameters[0]===883 ? [i] : []);
  assert.deepEqual(writes,[7,73,105]);
  for (const i of writes) command(encounter,i,122,[883,883,1,0,1]);
  gate(await page(321,22,1),883,2);
  const stages = (await events(320)).get(119).pages;
  [2,3,4,5].forEach((n,i)=>gate(stages[i],883,n));
  gate(stages[4],888);
  assert.deepEqual(stages.map(p=>args(p,121).filter(([s])=>s===896).length),[1,0,0,0,0]);
  command(stages[0],21,122,[883,883,1,0,1]);
  command((await load('CommonEvents'))[201],170,122,[883,883,0,0,0]);
});

route('each spark latches its own empty page before awarding the item', async () => {
  for (const [map,e] of [[318,39],[320,126],[324,17],[327,2]]) {
    const [fresh,spent] = (await events(map)).get(e).pages;
    const award = fresh.list.findIndex(c=>c.code===126);
    command(fresh,award-1,123,['A',0]);
    const c = spent.condition;
    assert.deepEqual([c.self_switch_valid,c.self_switch_ch],[true,'A']);
    assert.deepEqual(args(spent,126),[]);
    assert.deepEqual(transfers(spent),[]);
  }
});
