import { test } from 'node:test';
import assert from 'node:assert/strict';
import { existsSync, readFileSync } from 'node:fs';
import { join } from 'node:path';
import { fileURLToPath } from 'node:url';
import { palace } from '../lib/regions/crown/palace.mjs';

const data = process.env.BS2_DATA_DIR || join(process.env.BS2_GAME_DIR || fileURLToPath(new URL('../../gamedata', import.meta.url)), 'Data');
const game = { skip: !existsSync(join(data, 'Map361.rvdata2')) };
const { loadMarshal } = game.skip ? {} : await import('../../vendor/bs2vr/BLACKSOULS_VR/app/src/marshal.js');
const read = name => loadMarshal(readFileSync(join(data, name + '.rvdata2')));
const maps = new Map();
function pages(id, event) {
  if (!maps.has(id)) maps.set(id, read('Map' + id));
  return maps.get(id).events.get(event).pages;
}
const args = (page, code) => page.list.filter(c => c.code === code).map(c => c.parameters);
function transfers(rows) {
  for (const [id,e,to,x,y,p=0] of rows)
    assert.deepEqual(args(pages(id,e)[p],201).map(a=>a.slice(0,4)), [[0,to,x,y]], id+'/e'+e);
}

test('353 arrival, district doors, house approach and palace return paths',game,()=>{
  transfers([
    [352,4,353,23,108],[353,59,352,12,5],[353,60,356,1,16],[356,5,353,58,26],
    [353,71,354,9,13],[354,2,353,18,43],[353,72,355,9,13],[355,3,353,6,45],
    [353,56,375,9,13],[375,6,353,18,52],[353,70,376,9,13],[376,2,353,43,33],
    [353,55,377,9,13],[377,2,353,40,57],[356,26,360,1,36],[360,13,356,78,23],
    [360,17,361,20,28],[361,9,360,14,21],
  ]);
});

test('both house thresholds close on S994 and all endings lead to one awakening',game,()=>{
  for (const e of [2,3]) {
    transfers([[356,e,378,8,6]]);
    const [entry,closed] = pages(356,e);
    assert.equal(entry.trigger,1);
    assert.equal(closed.condition.switch1_id,994);
    assert.deepEqual(args(closed,201),[]);
  }
  for (const [p,flag] of [[2,990],[3,993],[4,992]]) {
    const exit = pages(378,1)[p];
    assert.equal(exit.condition.switch1_id,flag);
    transfers([[378,1,356,20,8,p]]);
    assert.deepEqual(exit.list.slice(12,14).map(c=>[c.code,...c.parameters]),
      [[201,0,356,20,8,2,0],[121,994,994,0]]);
  }
  const [wake,done] = pages(356,30);
  assert.deepEqual([wake.trigger,wake.condition.switch1_id],[3,994]);
  assert.deepEqual(args(wake,204),[[2,8,6],[4,11,6]]);
  assert.deepEqual(wake.list.slice(169,171).map(c=>[c.code,...c.parameters]),
    [[201,0,356,4,16,6,2],[122,891,891,0,0,3]]);
  assert.deepEqual([done.condition.variable_id,done.condition.variable_value,done.trigger],[891,3,0]);
});

test('361 two confirmations precede the paired walk, both cancellations stay in the hall',game,()=>{
  const [throne] = pages(361,6), [walk,done] = pages(361,7);
  assert.deepEqual(args(throne,121),[[996,996,0]]);
  assert.equal(walk.condition.switch1_id,996);
  assert.deepEqual(args(walk,402).map(([answer])=>answer),[0,0,1,1]);
  assert.deepEqual(args(walk,205).slice(-2).map(([id,r])=>[id,...r.list.map(m=>m.code)]),
    [[-1,1,1,1,1,0],[0,1,1,1,1,0]]);
  assert.deepEqual(args(walk,201),[[0,362,19,0,2,2]]);
  assert.equal(walk.list.find(c=>c.code===201).indent,2);
  assert.deepEqual(args(walk,121).at(-1),[997,997,0]);
  assert.equal(done.condition.switch1_id,997);
});

test('362 refusal skips the topic loop, each unused topic advances V895 once',game,()=>{
  const [talk,leave] = pages(362,3);
  assert.deepEqual(talk.list.slice(18,20).map(c=>[c.code,...c.parameters]),[[122,895,895,0,0,4],[115]]);
  assert.deepEqual(talk.list[13].parameters[0],1);
  assert.deepEqual(talk.list[36].parameters,[4,4,0,2,1,10]);
  for (let topic=1;topic<=10;topic++) {
    const start = talk.list.findIndex(c=>c.code===111 && c.parameters[1]===4 && c.parameters[3]===topic);
    const flag = 30+topic;
    assert.deepEqual(talk.list[start+1].parameters,[0,flag,1]);
    const end = talk.list.findIndex((c,i)=>i>start && c.code===412 && c.indent===0);
    const branch = {list:talk.list.slice(start,end)};
    assert.deepEqual(args(branch,121),[[flag,flag,0]]);
    assert.deepEqual(args(branch,122),[[895,895,1,0,1]]);
    assert.deepEqual(args(branch,119),[['1'],['1']]);
  }
  assert.deepEqual([leave.condition.variable_id,leave.condition.variable_value,leave.trigger],[895,4,3]);
  assert.deepEqual(args(leave,201),[[0,363,9,1,2,2]]);
});

test('359 key and palace encounter are different branches of the V886 quest',game,()=>{
  const [offer,key,sent,gone,late] = pages(359,2);
  assert.deepEqual([offer.condition.variable_id,offer.condition.variable_value],[886,3]);
  assert.deepEqual([key.condition.variable_id,key.condition.variable_value],[886,4]);
  assert.deepEqual(args(key,111),[[8,47]]);
  assert.deepEqual(args(key,126),[[47,1,0,1]]);
  assert.deepEqual([sent.condition.switch1_id,gone.condition.switch1_id],[907,906]);
  assert.deepEqual([late.condition.variable_id,late.condition.variable_value],[891,1]);
  const [npc,choice,closed] = pages(361,3);
  assert.deepEqual([npc.condition.variable_id,npc.condition.variable_value,npc.condition.switch1_id],[886,4,907]);
  assert.deepEqual(args(npc,123),[['A',0]]);
  assert.equal(choice.condition.self_switch_ch,'A');
  assert.deepEqual(args(choice,126),[[232,0,0,1]]);
  assert.equal(closed.condition.switch1_id,906);
});

function picture(base,right,up,n,w,h,uv,atlas) {
  const corner=(s,t)=>base.map((v,i)=>v+s*w*right[i]+t*h*up[i]);
  return {p:[corner(-.5,1),corner(-.5,0),corner(.5,0),corner(.5,1)],n,uv,atlas,solid:false};
}

test('361 lifts the missing stained glass courses without obstructing the throne or the sentries',()=>{
  const tiles=new Map([['20,14',177]]);
  const coords=[[41,5,30],[37,1,30],[41,1,30]];
  for (const [x,y,tile] of [[17,3,896],[19,8,973],[20,8,974],[21,8,975],[23,3,896]])
    for (let i=0;i<3;i++) {
      tiles.set([x,y+i].join(),tile+8*i);
      coords.push([2*x+1,12,2*(y+i)+1]);
    }
  const grid={map:{tileset_id:97},w:41,h:30,anyPassable:()=>true,tile:(x,y,l)=>l===2 ? tiles.get([x,y].join()) : 0};
  const source=coords.map((c,i)=>({c,solid:true,atlas:0,uv:[[8+48*i,8]]}));
  const draw=(g,qs)=>palace(361,g,qs.slice(),picture,q=>q);
  for (const bad of [{...grid,tile:()=>0},{...grid,anyPassable:()=>false},{...grid,h:31}])
    assert.deepEqual(draw(bad,source),source);
  assert.deepEqual(draw(grid,source.slice(0,-1)),source.slice(0,-1));
  const out=draw(grid,source);
  assert.deepEqual(out.filter(q=>q.solid),source);
  assert.equal(out.filter(q=>q.lit).length,6);
  assert.equal(out.filter(q=>q.p?.every(v=>v[2]===30.04)).length,15);
  for (const q of out.filter(q=>q.detail)) {
    assert.ok(q.decal && !q.solid && q.atlas===0);
    assert.ok(q.p.every(([x,y,z])=>x>=32 && x<=50 && z>=30 && z<31 && y>2));
  }
});

test('352 conversation or fourth approach unlocks the 353 guide, who jumps to the 375 door',game,()=>{
  const [guide,absent] = pages(352,15), barrier = pages(352,16);
  const advance = [[891,891,1,0,1]];
  assert.deepEqual(args(guide,122),advance);
  for (const [i,ch] of ['A','B','C'].entries()) {
    assert.equal(barrier[i].trigger,1);
    assert.deepEqual(args(barrier[i],123),[[ch,0]]);
    assert.equal(barrier[i+1].condition.self_switch_ch,ch);
    assert.equal(barrier[i+1].condition.self_switch_valid,true);
  }
  assert.deepEqual(args(barrier[3],122),advance);
  const [arrival,done] = pages(353,69);
  for (const page of [absent,barrier[4],arrival])
    assert.deepEqual([page.condition.variable_id,page.condition.variable_value],[891,1]);
  assert.equal(arrival.trigger,3);
  assert.deepEqual(args(arrival,122),advance);
  assert.deepEqual([done.condition.variable_id,done.condition.variable_value],[891,2]);
  const actor = maps.get(353).events.get(64), door = maps.get(353).events.get(56);
  assert.equal(actor.pages[0].through,true);
  let {x,y}=actor;
  const delta = [[0,0],[0,1],[-1,0],[1,0],[0,-1],[-1,1],[1,1],[-1,-1],[1,-1]];
  for (const [id,route] of args(arrival,205)) {
    if (id!==64) continue;
    for (const move of route.list) {
      const [dx,dy]=move.code===14 ? move.parameters : delta[move.code] || [0,0];
      x+=dx;
      y+=dy;
    }
  }
  assert.deepEqual([x,y],[door.x,door.y]);
});

test('terraces keep doorways open and the five interiors reserve full pickup and actor height',()=>{
  for (const [id,w,h,anchor,materials,doors] of [
    [353,60,110,[23,108,2,801],[[90,41,27],[95,34,33],[77,38,85],[99,8,13],[95,4,15]],
      [[37,103,20],[37,85,25],[13,89,25],[87,65,27],[81,113,19]]],
    [356,80,25,[20,7,0,6472],[[37,15,6],[67,12,3],[139,6,19],[51,4,15],[57,7,23]],
      [[41,15,14.5],[43,15,14.5]]],
    [360,30,38,[14,20,2,505],[[1,8,3],[3,1,10],[41,7,70],[31,0,45],[22,9,1]],[[29,41,0]]],
    [354,20,15,[9,3,2,155],[[38,7,9],[7,0,9],[1,6,3]]],
    [355,20,15,[9,3,2,77],[[17,3,18],[33,0,9],[1,6,3]]],
    [375,20,15,[9,3,2,821],[[33,6,5],[19,0,27],[1,6,3]]],
    [376,20,15,[9,3,2,0],[[29,6,7],[29,0,11],[1,6,3]]],
    [377,20,15,[9,3,2,0],[[5,0,9],[15,6,3],[1,6,27]]],
  ]) {
    const grid={map:{tileset_id:id===375 ? 136 : 133},w,h,anyPassable:()=>true,
      tile:(x,y,l)=>x===anchor[0] && y===anchor[1] && l===anchor[2] ? anchor[3] :
        x===9 && y===14 && l===0 ? id===375 ? 2912 : 3328 : 0};
    const src=materials.map(c=>({c,solid:true,atlas:0,uv:[[8,8]]}));
    const draw=(g,qs)=>palace(id,g,qs.slice(),picture,q=>q);
    const out=draw(grid,src);
    assert.deepEqual(draw({...grid,tile:()=>0},src),src);
    assert.deepEqual(draw(grid,src.slice(1)),src.slice(1));
    assert.deepEqual(out.filter(q=>q.solid),src);
    assert.ok(out.length>src.length,'missing scenery on '+id);
    if (!doors) {
      // Face down over every room tile and the threshold. Gaps between
      // adjacent panels would show the night sky from the entrance.
      const lining=out.filter(q=>q.detail && q.both===false && q.n[1]<0 &&
        q.p.every(([,y])=>y>5.9) && q.p[2][0]-q.p[1][0]>=2 && q.p[0][2]-q.p[1][2]>=3);
      for (let x=3;x<38;x+=2) for (let z=9;z<30;z+=2) {
        if (z>26 && (x<17 || x>21)) continue;
        assert.equal(lining.filter(({p})=>p[1][0]<=x && p[2][0]>x &&
          p[1][2]<=z && p[0][2]>z).length,1,'ceiling '+[id,x,z]);
      }
    }
    for (const q of out.filter(q=>q.detail)) {
      assert.ok(q.p.every(([x,y,z])=>x>=0 && x<=2*w && z>=0 && z<=2*h && y>2));
      for (const [x,z,floor] of doors || [])
        assert.ok(q.p.every(([a])=>a<=x-1) || q.p.every(([a])=>a>=x+1) ||
          q.p.every(([,b])=>b>=floor+2.2) || q.p.every(([,,c])=>c<=z-1) ||
          q.p.every(([,,c])=>c>=z+3),'doorway '+[id,x,z]);
    }
  }
});

test('362 repeats the stair trim without entering the path of either actor or closing the sky',()=>{
  const grid={map:{tileset_id:97},w:35,h:90,anyPassable:(x)=>x===19,
    tile:(x,y,l)=>x===19 && !l ? 1609 : 0};
  const src=[{c:[39,0,3],solid:true,atlas:0,uv:[[8,8]]}];
  const draw=g=>palace(362,g,src.slice(),picture,q=>q);
  assert.deepEqual(draw({...grid,tile:()=>0}),src);
  const out=draw(grid);
  assert.deepEqual(out.filter(q=>!q.detail),src);
  assert.equal(out.filter(q=>q.lit).length,36);
  for (const q of out.filter(q=>q.detail)) {
    assert.ok(q.p.every(([x,y,z])=>x>=37.97 && x<=40.03 && y>=0 && y<=4 && z>=0 && z<=180));
    assert.ok(q.p.every(([x])=>x<=38.15) || q.p.every(([x])=>x>=39.85));
  }
});
