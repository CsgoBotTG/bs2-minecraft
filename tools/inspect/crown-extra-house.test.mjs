import {test} from 'node:test';
import assert from 'node:assert/strict';
import {existsSync, readFileSync} from 'node:fs';
import {join} from 'node:path';
import {fileURLToPath} from 'node:url';

const dir = process.env.BS2_DATA_DIR || join(process.env.BS2_GAME_DIR ||
  fileURLToPath(new URL('../../gamedata/', import.meta.url)), 'Data');
const load = name => loadMarshal(readFileSync(join(dir, name+'.rvdata2')));
const skip = !existsSync(join(dir,'CommonEvents.rvdata2')) && 'needs original game data';
const {loadMarshal} = skip ? {} : await import('../../vendor/bs2vr/BLACKSOULS_VR/app/src/marshal.js');
const common = !skip && load('CommonEvents');
const pages = !skip && load('Map378').events.get(1).pages;

// Trace the house flags in the original command lists. Each step is a press of
// Enter followed by zero-based menu choices. Ignore presentation and external
// scenes. Fix CE358 rolls per scenario for reproducible encounters.
function house(roll=3) {
  const s = new Set(), v = new Int32Array(1000);
  let keys = 0, position = [378,8,6];
  function run({list}, choices) {
    const branch = [];
    for (let i=0; i<list.length; i++) {
      const {code, parameters:[a,b,c,d,e,f], indent} = list[i];
      const bypass = () => { while (list[i+1].indent > indent) i++; };
      switch (code) {
        case 111:
          if (a===0) branch[indent] = s.has(b) === !c;
          else if (a===1 && c===0) branch[indent] = [v[b]===d,v[b]>=d,v[b]<=d][e];
          else if (a===8 && b===303) branch[indent] = keys>0;
          else if (a===11 && b===13) branch[indent] = true;
          else assert.fail('unexpected house condition at '+i);
          assert.equal(typeof branch[indent], 'boolean');
          if (!branch[indent]) bypass();
          break;
        case 411: if (branch[indent]) bypass(); break;
        case 102:
          // The second-floor corridor joins two consecutive menus.
          if (b===0 && choices[0]>=a.length) {
            choices[0] -= a.length;
            branch[indent] = -1;
          } else {
            branch[indent] = choices.shift();
            assert.ok(a[branch[indent]], 'missing choice at '+i);
          }
          break;
        case 402: if (branch[indent]!==a) bypass(); break;
        case 403: bypass(); break;
        case 121:
          for (let id=a; id<=b; id++) c ? s.delete(id) : s.add(id);
          break;
        case 122:
          assert.equal(a,b);
          if (d===2) assert.deepEqual([a,c,e,f],[4,0,1,3]);
          else assert.equal(d,0);
          v[a] = d===2 ? roll : [e,v[a]+e,v[a]-e][c];
          break;
        case 126:
          assert.deepEqual([a,c],[303,0]);
          keys = Math.max(0,keys+(b ? -d : d));
          break;
        case 201: position = [b,c,d]; break;
        case 117: if (a>=353 && a<=358) run(common[a],choices); break;
        case 115: return;
      }
    }
  }
  run(pages[0],[]);
  assert.ok(s.has(948) && s.has(947) && s.has(956));
  assert.deepEqual([v[38],v[892]],[100,1]);
  function step(...menus) {
    for (const menu of menus) {
      const choices = [menu].flat();
      run(common[353],choices);
      assert.notEqual(s.has(958),s.has(960));
      run(common[s.has(960) ? 357 : 354],choices);
      assert.deepEqual(choices,[]);
    }
  }
  function finish(index,flag) {
    assert.deepEqual(position,[378,8,7]);
    assert.deepEqual([990,992,993].filter(id=>s.has(id)),[flag]);
    assert.equal(s.has(947),false);
    assert.equal(pages[index].condition.switch1_id,flag);
    run(pages[index],[]);
    assert.deepEqual(position,[356,20,8]);
    assert.ok(s.has(994) && !keys);
    assert.equal(pages[5].condition.switch1_id,994);
    assert.ok(pages[5].list.every(c=>!c.code));
  }
  return {s,v,step,finish,keys:()=>keys,room:()=>position[0]};
}

const back = 5; // last of six joined choices
const night = [[0,0],0,0,0]; // take I303, then inspect until dawn
const day = [0,0,0,0];
const quiet = Array(12).fill(0);

for (const answer of [0,1]) test('CE354 medicine, final answer '+answer+' and city return',{skip},()=>{
  const {s,v,step,keys,finish} = house();
  step(1,0,3,2,...quiet.slice(4));
  assert.ok(s.has(964) && s.has(957));
  assert.equal(keys(),0);
  step(...night);
  assert.equal(keys(),1);
  assert.equal(v[892],2);
  step(...day,2,3,back,1,0,0,0);
  assert.ok(s.has(970) && !s.has(972));
  assert.equal(v[894],3);
  step([0,0],1,2);
  assert.ok(s.has(972) && !s.has(973));
  assert.equal(v[893],10);
  step([3,0]);
  assert.ok(s.has(973) && s.has(956));
  assert.equal(v[892],3);
  step(back,1,1,3,...quiet.slice(5));
  assert.ok(s.has(975) && s.has(957));
  step(2,[1,0,answer]);
  assert.ok(s.has(980));
  assert.equal(v[892],4);
  finish(3,993);
});

test('CE356 quiet third day opens the vestibule',{skip},()=>{
  const {step,s,finish} = house();
  step(...quiet,...night,...day,...night);
  assert.ok(s.has(991));
  step(2,back,3,[0,0,1]);
  finish(4,992);
});

for (const roll of [1,3]) test('CE357/358 recover the key and retry the exit, roll '+roll,{skip},()=>{
  const {step,s,v,keys,room,finish} = house(roll);
  step(...quiet,...night,...day,...night,...day,...night,back,1);
  assert.ok(s.has(981) && s.has(982) && s.has(983) && s.has(984));
  assert.equal(keys(),0);
  step([0,0],1,2);
  assert.equal(s.has(987),roll===1);
  if (roll===1) {
    step(2);
    assert.ok(!s.has(987) && room()===382);
  }
  step(2,[1,0],2);
  if (roll===1) step(back);
  step(back,3);
  assert.equal(keys(),1);
  for (const count of roll===1 ? [10,7,4,1,-2] : [8,5,2,-1]) {
    assert.equal(room(),381);
    assert.equal(v[893],count);
    step([0,0]);
  }
  finish(2,990);
});

test('an unfulfilled request does not unlock Lorina even after taking the medicine',{skip},()=>{
  const {step,s} = house();
  step(1,0,3,2,...quiet.slice(4),...night,...day,2,3,back,1,0,0,0,[0,0],1,0,0,0);
  assert.ok(s.has(972) && !s.has(973));
  step(2,back,1,1);
  assert.ok(s.has(964) && !s.has(975));
});

test('turning back closes the hide-and-seek exit without finishing the house',{skip},()=>{
  const {step,s,room} = house();
  step(...quiet,...night,...day,...night,2,back,3,[0,0,0]);
  assert.equal(room(),380);
  assert.ok(s.has(947) && !s.has(991) && !s.has(992));
});

test('378 introduction latches self-switch A and CE355 clears the twelve picture slots',{skip},()=>{
  const latch = pages[0].list.find(c=>c.code===123);
  assert.deepEqual(latch.parameters,['A',0]);
  assert.ok(pages[1].condition.self_switch_valid);
  assert.equal(pages[1].condition.self_switch_ch,'A');
  const end = common[355].list;
  const done = end.findIndex(c=>c.code===121 && c.parameters[0]===993);
  assert.deepEqual(end.slice(done-12,done).map(c=>[c.code,c.parameters[0]]),
    Array.from({length:12},(_,i)=>[235,i+1]));
});
