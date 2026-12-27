import { test } from 'node:test';
import assert from 'node:assert/strict';
import { existsSync, readFileSync } from 'node:fs';
import { join } from 'node:path';
import { fileURLToPath } from 'node:url';
import { extra } from '../lib/regions/crown/extra.mjs';
import { extraRole, regionFor } from '../lib/regions/index.mjs';

const data = process.env.BS2_DATA_DIR || join(process.env.BS2_GAME_DIR || fileURLToPath(new URL('../../gamedata', import.meta.url)), 'Data');
const game = { skip: !existsSync(join(data, 'Map351.rvdata2')) };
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

test('White City crossings, two levels of the western streets and return doors', game, () => {
  transfers([
    [339,9,347,14,88],[347,51,339,11,1],[347,28,351,12,23],[351,3,347,16,1],
    [351,6,352,12,38],[352,3,351,12,2],[352,4,353,23,108],[353,59,352,12,5],
    [347,21,349,33,70],[349,7,347,1,49],[347,25,349,33,23],[349,3,347,1,25],
    [339,13,345,6,48,1],[345,6,339,33,10],[345,25,409,33,82],[409,21,345,1,19],
    [347,16,409,16,40],[409,34,347,13,46],[409,29,410,33,62],[410,9,409,1,40],
    [347,97,410,33,14],[410,8,347,1,17],[410,12,357,10,30],[357,20,410,4,21],
    [409,23,346,21,11],[346,14,409,2,57],[410,3,346,1,22],[346,17,410,30,98],
    [346,11,350,16,7],[350,10,346,7,48],[346,9,359,11,23,1],[359,7,346,9,7],
  ]);
  for (const [id,e] of [[339,13],[346,9]]) {
    const [locked,open] = pages(id,e);
    assert.deepEqual(args(locked,111), [[6,-1,8]]);
    assert.deepEqual(args(locked,123), [['A',0]]);
    assert.equal(open.condition.self_switch_valid,true);
    assert.equal(open.condition.self_switch_ch,'A');
  }
  assert.equal(args(pages(352,4)[0],201)[0][5],1);
});

test('351 duel routes, victory pickups and higher-priority pages', game, () => {
  const duel = pages(351,9);
  for (const [index,v,steps,troop,actor,jump,flag,pickup,item] of [
    [0,889,7,615,16,[0,-4],944,12,301], [1,890,8,613,14,[-2,0],943,15,300],
  ]) {
    const page = duel[index], c = page.condition;
    assert.deepEqual([c.variable_valid,c.variable_id,c.variable_value,page.trigger],[true,v,3,1]);
    const moves = args(page,205);
    assert.equal(moves[0][0],-1);
    assert.deepEqual(moves[0][1].list.map(m=>m.code),[...Array(steps).fill(4),0]);
    assert.deepEqual(moves.find(([id])=>id===actor)[1].list.find(m=>m.code===14).parameters,jump);
    assert.deepEqual(args(page,301),[[0,troop,false,true]]);
    const win = {list:page.list.slice(page.list.findIndex(c=>c.code===601),page.list.findIndex(c=>c.code===603))};
    assert.deepEqual(args(win,122),[[v,v,1,0,1]]);
    assert.ok(args(win,121).some(([id,,value])=>id===flag && value===0));
    const [loot,empty] = pages(351,pickup);
    assert.equal(loot.condition.switch1_id,flag);
    assert.deepEqual(args(loot,126),[[item,0,0,1]]);
    assert.equal(empty.condition.self_switch_valid,true);
  }
  assert.deepEqual(duel.slice(2).map(({condition:c,list})=>[
    c.variable_id,c.variable_value,c.switch1_valid ? c.switch1_id : null,list.length
  ]), [[889,3,941,1],[889,3,942,1],[890,3,939,1],[890,3,938,1],[889,4,null,1],[890,4,null,1]]);
});

test('T613 at half HP keeps exactly one real enemy for every V4 roll', game, () => {
  const {members,pages} = read('Troops')[613], phase = pages[1], c = phase.condition;
  assert.deepEqual([c.enemy_valid,c.enemy_index,c.enemy_hp],[true,0,50]);
  assert.deepEqual(args(phase,122),[[4,4,0,2,1,4]]);
  for (const roll of [1,2,3,4]) {
    const enemies = structuredClone(members);
    const start = phase.list.findIndex(c=>c.code===111 && c.parameters[3]===roll);
    assert.deepEqual(phase.list[start].parameters,[1,4,0,roll,0]);
    const flags = [];
    for (const {code,parameters:[i,value]} of phase.list.slice(start+1)) {
      if (code===412) break;
      if (code===335) enemies[i].hidden=false;
      if (code===336) enemies[i].enemy_id=value;
      if (code===121) flags.push(i);
    }
    assert.deepEqual(flags,[36+roll]);
    assert.deepEqual(enemies.map(e=>e.hidden ? null : e.enemy_id),enemies.map((_,i)=>i===roll-1 ? 556 : 557));
    assert.equal(enemies[roll-1].x,[288,160,408,520][roll-1]);
  }
});

test('350 ambush and 357 temple have separate one-shot battles', game, () => {
  const [scene,done] = pages(350,6);
  assert.deepEqual(args(scene,204),[[6,4,4],[4,4,6]]);
  assert.deepEqual(args(scene,205).filter(([,r])=>r.list.length===6).map(([id,r])=>[id,...r.list.map(m=>m.code)]),
    [[-1,1,1,1,1,1,0],[3,2,2,2,2,2,0]]);
  assert.equal(args(scene,301)[0][1],606);
  assert.equal(done.condition.switch1_id,922);
  const [intro,fight,after] = pages(357,17);
  assert.deepEqual([intro.condition.variable_id,intro.condition.variable_value],[888,4]);
  assert.equal(fight.condition.switch1_id,920);
  assert.equal(args(fight,301)[0][1],604);
  assert.deepEqual(args(fight,126),[[230,0,0,1]]);
  assert.equal(after.condition.switch1_id,913);
});

test('345 lever opens two wall cells and 351 fog must clear before the duel',game,()=>{
  const [lever,used] = pages(345,2);
  assert.deepEqual(lever.list[60].parameters,[931,931,0]);
  assert.equal(lever.list[60].code,121);
  assert.equal(used.condition.switch1_id,931);
  const map = maps.get(345), flags = read('Tilesets')[map.tileset_id].flags.data;
  for (const e of [3,4]) {
    const {x,y} = map.events.get(e), [bridge] = pages(345,e);
    assert.deepEqual([x,y],[4,16+e]);
    assert.equal(flags[map.data.data[x+y*map.width]] & 15,15);
    assert.deepEqual([bridge.condition.switch1_id,bridge.priority_type,bridge.graphic.tile_id],[931,0,495]);
    assert.equal(flags[bridge.graphic.tile_id] & 15,0);
  }
  const barrier = pages(351,13);
  for (const [i,v] of [[0,889],[1,890]]) {
    const p = barrier[i];
    assert.deepEqual([p.condition.variable_id,p.condition.variable_value,p.priority_type,p.trigger],[v,3,1,1]);
    assert.deepEqual(args(p,117),[[40]]);
    assert.deepEqual(p.list.filter(c=>[402,117].includes(c.code)).map(c=>c.code),[402,117,402]);
  }
});

test('crown extras leave other regions and unedited city maps untouched',()=>{
  const input=[];
  for (const id of [345,346,347,349,350,351,352,353,354,355,356,357,359,360,361,362,375,376,377,409,410]) {
    assert.equal(extraRole(id),'crown');
    assert.equal(regionFor(id),extra);
    if (![351,352,361].includes(id)) assert.equal(extra(id,{map:{},w:0,h:0},input),input);
  }
  for (const id of [339,348,358,397]) {
    assert.notEqual(regionFor(id),extra);
    assert.equal(extra(id,{map:{},w:0,h:0},input),input);
  }
});

function picture(base,right,up,n,w,h,uv,atlas) {
  const corner=(s,t)=>base.map((v,i)=>v+s*w*right[i]+t*h*up[i]);
  return {p:[corner(-.5,1),corner(-.5,0),corner(.5,0),corner(.5,1)],n,uv,atlas,solid:false};
}
const pair = (x,y,z) => [[0,0,1],[1,0,0]].map(n=>({n,c:[x,y,z],uv:[[8,8]],atlas:0}));
const draw = (id,g,qs) => extra(id,g,qs.slice(),picture,q=>q);

test('351 the full snow arch clears the fog, the hero and both duel jumps',()=>{
  const grid={map:{tileset_id:124},w:25,h:25,anyPassable:(x,y)=>x===12 || y!==20,
    tile:(x,y,l)=>l===2 ? (y===1 ? 74 : 148+x-12+8*(y-20)) : 0};
  const stone=[[25,3,2],[25,1,2],[19,7,8]].map(c=>({c,solid:true,atlas:0,uv:[[8,8]]}));
  const door=[...pair(25,1,37),...[23,27].flatMap(x=>[1,3,5].flatMap(h=>pair(x,h,41)))];
  const input=[...stone,...door];
  for (const invalid of [{...grid,tile:()=>0},{...grid,anyPassable:()=>false},{...grid,w:22}])
    assert.deepEqual(draw(351,invalid,input),input);
  for (const missing of [0,3,7]) {
    const partial=input.filter((_,i)=>i!==missing);
    assert.deepEqual(draw(351,grid,partial),partial);
  }
  const out=draw(351,grid,input), detail=out.filter(q=>q.detail);
  assert.deepEqual(out.filter(q=>!q.detail),stone);
  assert.ok(detail.some(q=>q.lit));
  for (const q of detail) {
    assert.ok(!q.solid && q.decal);
    assert.ok(q.p.every(([x,y,z])=>z<10 || z>40));
    assert.ok(q.p.every(([x,y])=>x<=24) || q.p.every(([x,y])=>x>=26) || q.p.every(([,y])=>y>=2));
  }
});

test('352 rebuilds complete ice columns only within blocked feet',()=>{
  const grid={map:{tileset_id:124},w:25,h:40,anyPassable:(x,y)=>x!==8 || y!==35,
    tile:(x,y,l)=>l===2 && x===8 ? 919+(y-35)*8 : 0};
  const base=[1,3,5].flatMap(y=>pair(17,y,71)), adjacent=pair(19,1,71);
  const partial=base.slice(1);
  assert.deepEqual(draw(352,grid,partial),partial);
  const out=draw(352,grid,[...base,...adjacent]);
  assert.deepEqual(out.filter(q=>!q.detail),adjacent);
  assert.ok(out.some(q=>q.detail));
  for (const q of out.filter(q=>q.detail))
    assert.ok(q.p.every(([x,y,z])=>x>16 && x<18 && z>70 && z<72 && y>=0 && y<=6));
});

test('street architecture clears the gate, both roof routes, the stair, altar and ambush',()=>{
  for (const [id,w,h,set,anchor,materials,route] of [
    [345,21,50,124,[6,48,1537],[[24,3,19],[23,4,11],[1,0,39]],[6,37,12,43,3]],
    [346,23,50,124,[7,48,1651],[[8,21,17],[9,24,9],[1,11,45]],[18,14,20,18,22]],
    [347,35,90,134,[0,0,1537],[[64,3,29],[9,8,3],[53,12,113],[55,0,69]],[30,0,36,26,4]],
    [349,35,110,134,[0,0,7090],[[23,1,42],[23,6,3],[7,0,43],[41,0,45]],[60,42,70,50,4]],
    [350,26,45,127,[10,26,1537],[[23,1,16],[23,3,16],[1,4,7]],[20,50,50,65,3]],
    [357,21,32,3,[10,9,992],[[21,3,4],[18,3,5],[11,-4,37],[17,-4,25],[19,12,9]],[14,21,28,54,1]],
    [359,25,25,5,[11,23,1586],[[15,4,9],[13,4,9],[17,0,23]],[22,28,24,49,2]],
    [409,35,90,132,[0,0,1537],[[64,3,29],[9,8,3],[53,12,113],[43,12,95]],[30,78,36,84,4]],
    [410,35,110,132,[0,0,7090],[[41,1,32],[23,12,3],[7,0,43],[27,12,89]],[58,192,64,199,4]],
  ]) {
    const grid={w,h,map:{tileset_id:set},anyPassable:()=>true,
      tile:(x,y,l)=>x===anchor[0] && y===anchor[1] && l===(id===357 ? 2 : 0) ? anchor[2] : 0};
    const src=materials.map(c=>({c,solid:true,atlas:0,uv:[[8,8]]}));
    const out=draw(id,grid,src);
    assert.deepEqual(draw(id,{...grid,tile:()=>0},src),src);
    assert.deepEqual(draw(id,grid,src.slice(1)),src.slice(1));
    assert.deepEqual(out.filter(q=>q.solid),src);
    assert.ok(out.length>src.length,'missing scenery on '+id);
    if (id===357 || id===359) {
      const roof=out.filter(q=>q.detail && q.both===false && q.n[1]<0 &&
        q.p.every(([,y])=>y>3.9) && q.p[0][2]-q.p[1][2]>2);
      const spans=id===357 ? [[6,36,18,54],[20,22,54,64]] :
        [[14,32,32,38],[22,24,28,32],[22,24,38,50]];
      for (const [x0,x1,z0,z1] of spans) for (let x=x0+.5;x<x1;x++) for (let z=z0+1;z<z1;z+=2)
        assert.equal(roof.filter(({p})=>p[1][0]<=x && p[2][0]>x &&
          p[1][2]<=z && p[0][2]>z).length,1,'vault '+[id,x,z]);
    }
    const [west,north,east,south,top]=route;
    for (const q of out.filter(q=>q.detail)) {
      assert.ok(q.p.every(([x,y,z])=>x>=0 && x<=2*w && z>=0 && z<=2*h && Number.isFinite(y)));
      assert.ok(q.p.every(([x])=>x<=west) || q.p.every(([x])=>x>=east) ||
        q.p.every(([,y])=>y>=top) || q.p.every(([,,z])=>z<=north) ||
        q.p.every(([,,z])=>z>=south),'overlap on '+id);
    }
  }
});
