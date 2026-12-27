import test from 'node:test';
import assert from 'node:assert/strict';
import { existsSync, readFileSync } from 'node:fs';
import { resolve } from 'node:path';
import { fileURLToPath } from 'node:url';
import { descent } from '../lib/regions/hero/descent.mjs';
import { extraRole, regionFor } from '../lib/regions/index.mjs';

const data = process.env.BS2_DATA_DIR || resolve(process.env.BS2_GAME_DIR ||
  fileURLToPath(new URL('../../gamedata', import.meta.url)), 'Data');
const file = id => resolve(data, 'Map' + id + '.rvdata2');
const cache = new Map();
const { loadMarshal } = existsSync(file(327)) ?
  await import('../../vendor/bs2vr/BLACKSOULS_VR/app/src/marshal.js') : {};
function event(id, number) {
  if (!cache.has(id)) cache.set(id, loadMarshal(readFileSync(file(id))).events);
  return cache.get(id).get(number);
}
const page = (id, e, p=0) => event(id,e).pages[p];
const params = (p,code) => p.list.filter(c => c.code === code).map(c => c.parameters);
const local = {skip: !existsSync(file(327))};

test('fifth stop and final spark return to the garden before the two stair lanes', local, () => {
  for (const [id,e,to,x,y,p=0] of [
    [317,3,325,29,11,1], [325,3,326,1,19], [326,53,327,12,23],
    [326,54,327,12,23], [326,55,327,12,23], [327,2,310,20,6],
    [312,45,328,11,88], [312,46,328,12,88], [328,21,312,23,1],
    [328,20,312,24,1], [328,3,329,15,28], [329,128,330,33,92],
    [330,4,329,15,10], [330,3,348,44,7], [348,7,331,6,6],
    [331,10,348,52,18], [331,11,332,1,21], [332,5,331,28,10],
    [332,8,333,1,10], [333,81,332,118,22],
  ]) assert.ok(params(page(id,e,p),201).some(([mode,m,a,b]) =>
    !mode && m === to && a === x && b === y), id+'/e'+e);
  const spark = page(327,2);
  assert.deepEqual(spark.list.filter(c => [126,201,121].includes(c.code)).map(c => c.parameters),
    [[190,0,0,1],[0,310,20,6,2,0],[885,885,0]]);
  assert.ok(!params(page(317,3,3),201).some(t => t[1] === 325));
  const bell = page(328,24);
  assert.equal(event(328,24).x,11);
  assert.equal(event(328,24).y,81);
  assert.ok(![...cache.get(328).values()].some(e => e.x === 12 && e.y === 81));
  assert.equal(params(bell,205).filter(([id,r]) => id === 26 && r.list[0].code === 14).length,3);
  assert.equal(params(bell,301)[0][1],568);
});

test('Florence stagger, submission on both visits and the optional letter', local, () => {
  const arrivals = params(page(329,112),205).slice(1,6);
  assert.deepEqual(arrivals.map(([id,r]) =>
    [id,r.list.find(c => c.code === 15)?.parameters[0] ?? 0,r.list.filter(c => c.code === 4).length]),
    [[111,0,12],[120,20,12],[119,15,12],[118,10,12],[117,6,12]]);
  for (const p of event(329,112).pages.slice(0,2)) {
    assert.deepEqual(params(p,201),[[0,328,11,36,2,2]]);
    assert.equal(params(p,301)[0][1],569);
    assert.deepEqual(params(p,122)[0],[883,883,0,0,5]);
    const check = p.list.findIndex(c => c.code===111 && c.parameters[1]===191);
    assert.deepEqual(p.list.slice(check).filter(c => c.code===213 || c.code===230)
      .slice(0,3).map(c => c.parameters),[[108,2,false],[80],[108,8,true]]);
    assert.deepEqual(p.list.filter(c => c.code === 121 && [888,895].includes(c.parameters[0])
      || c.code === 111 && c.parameters[1] === 191 || c.code === 126 && c.parameters[0] === 191)
      .map(c => [c.code,...c.parameters]),[[121,888,888,0],[111,8,191],[126,191,1,0,1],[121,895,895,0]]);
  }
  assert.ok(params(page(329,112),121).some(([id,,state]) => id===889 && state===0));
  assert.equal(page(329,112,1).condition.switch1_id,889);
  assert.equal(page(329,112,2).condition.switch1_id,888);
  assert.deepEqual(params(page(329,112,2),301),[]);
  assert.equal(page(329,128).condition.switch1_id,888);
});

test('lift and rider travel together and collision returns before CE46', local, () => {
  const p = page(330,3);
  const moves = params(p,205);
  for (const [n,code,length] of [[1,4,68],[3,1,46]]) {
    for (const [index,target] of [[n,2],[n+1,-1]]) {
      assert.equal(moves[index][0],target);
      assert.deepEqual(moves[index][1].list.map(c => c.code),[...Array(length).fill(code),0]);
    }
  }
  assert.deepEqual(params(p,225),[[9,9,180,false]]);
  assert.equal(params(p,224).length,18);
  assert.deepEqual(p.list.slice(276).filter(c => [205,117,201].includes(c.code))
    .map(c => c.code === 205 ? c.parameters[1].list[0].code : c.parameters[0]),[38,46,0]);
});

function picture(base,right,up,n,w,h,uv,atlas) {
  const corner = (s,t) => base.map((x,i) => x+s*w*right[i]+t*h*up[i]);
  return {p:[corner(-.5,1),corner(-.5,0),corner(.5,0),corner(.5,1)],solid:false,n,uv,atlas};
}

test('the spark, bed and lift leave a clear line for the original events and keep collision', () => {
  for (const [id,w,h,tileset_id,tiles,walk,sources] of [
    [327,25,25,128,{'10,6,2':57,'14,6,2':58},[11,12,13],[[21,1,14],[25,11,12]]],
    [329,31,30,19,{'15,12,2':83,'15,13,2':91},[],[[31,0,25]]],
    [330,55,100,14,{'33,77,2':900,'33,76,0':8104,'33,9,0':8096},[33],[[66,1,155],[67,0,159]]],
  ]) {
    const grid = {w,h,map:{tileset_id},tile:(...args) => tiles[args],
      anyPassable:(x,y) => id===329 ? y===12 : walk.includes(x)};
    const uv = [[0,0],[0,32],[32,32],[32,0]];
    const solid = sources.map(c => ({solid:true,c,atlas:0,uv}));
    const foot = id===329 ? [[0,0,1],[1,0,0]].map(n => ({solid:false,c:[31,1,27],n,atlas:0,uv})) : [];
    const art = {solid:false,c:[31,1,27],atlas:1};
    const source = [...solid,...foot,art];
    assert.equal(extraRole(id),'hero');
    const run = (q,pass=descent) => pass(id,grid,q,picture,q => q);
    const out = run([...source]);
    assert.deepEqual(out.filter(q => q.solid),solid);
    assert.ok(out.includes(art) && !foot.some(q => out.includes(q)));
    const added = out.filter(q => q.detail);
    assert.ok(added.length);
    for (const q of added) {
      assert.ok(q.decal && !q.solid && q.p.flat().every(Number.isFinite));
      for (const [x,y,z] of q.p) {
        if (id===327) assert.ok(x<=22 || x>=28 || y>5);
        if (id===329) assert.ok(y<1 && x>=30 && x<=32 && z>=26 && z<=28);
        if (id===330) assert.ok(x<=66 || x>=68 || y>4 && z>=161);
      }
    }
    if (id===330) assert.ok(added.some(q => q.p.some(([,y,z]) => y>135 && Math.abs(z-18)<.2)));
    assert.deepEqual(run(source.slice(1)),source.slice(1));
    assert.equal(typeof regionFor(id),'function');
    assert.deepEqual(run([...source],regionFor(id)),out);
    grid.h++;
    assert.equal(run(source),source);
  }
});

test('329 completes a missing left arch from the paired right tile only', () => {
  const grid = {map:{tileset_id:19},w:31,h:30,tile:(x,y) => y===9 && x<=2 ? 602+x : 0};
  const solid = c => ({solid:true,c,atlas:0,uv:[[40,8],[40,40],[72,40],[72,8]]});
  const pair = [solid([3,6,19]),solid([5,7,20])];
  const run = q => descent(329,grid,q,picture,q => q);
  const out = run([...pair]);
  assert.ok(out.some(q => q.detail && q.uv[0]===72 && q.uv[2]===40));
  assert.ok(out.filter(q => q.detail).every(q => !q.solid && q.p.every(([,y,z]) => y>5 && z<=20)));
  const complete = [...pair,solid([3,7,20])];
  assert.deepEqual(run([...complete]),complete);
});

test('fifth-floor vaults span all four aisles and the three-plank walkway stays clear', () => {
  const faces = coords => coords.map(c => ({c,solid:true,atlas:0,uv:[[8,8],[8,40],[40,40],[40,8]]}));
  const gallery = {w:130,h:90,map:{tileset_id:135},
    tile:(x,z,layer) => ({'29,11,0':1588,'112,53,2':378})[[x,z,layer]]};
  const ribs = regionFor(325)(325,gallery,faces([[56,3,3],[57,0,1],[59,0,1]]),picture,q=>q)
    .filter(q=>q.detail);
  for (const x of [59,189]) for (const z of [23,65,111,153])
    assert.ok(ribs.some(q=>q.lit && q.p.every(([a,,b])=>Math.abs(x-a)<1 && Math.abs(z-b)<1)));
  assert.ok(ribs.every(q=>!q.solid && q.p.every(([,y])=>y>4)));
  const grid = {w:25,h:90,map:{tileset_id:123},tile:x=>14+x,anyPassable:()=>true};
  const source = faces([[3,7,132],[47,8,95],[9,11,20]]);
  const run = () => regionFor(328)(328,grid,[...source],picture,q=>q);
  const deck = run().filter(q=>q.detail);
  assert.ok(deck.some(q=>q.lit));
  assert.ok(deck.every(q=>!q.solid && q.p.every(([x,,z])=>(x<20 || x>26) && z>74 && z<132)));
  grid.anyPassable = (x,z) => x!==11 || z!==45;
  assert.deepEqual(run(),source);
});

test('325 adjoining courses share diagonal seams at every lantern',()=>{
  const grid={w:130,h:90,map:{tileset_id:135},tile:(x,z)=>x===29 && z===11 ? 1588 : 378};
  const src=[[56,3,3],[57,0,1],[59,0,1]].map(c=>({c,solid:true,atlas:0,uv:[[0,0],[32,32]]}));
  const shell=descent(325,grid,src,picture,q=>q).filter(q=>q.detail && !q.both && q.n[1]<0 &&
    q.p.every(([,y])=>[5.31,7.41,8.41].includes(y)));
  const edges=new Map();
  for (const q of shell) {
    assert.ok(!q.solid && q.p.every(([x,,z])=>x>=0 && z>=0 && x<=260 && z<=180));
    for (let i=0;i<4;i++) {
      const key=[q.p[i],q.p[(i+1)%4]].map(String).sort().join('/');
      edges.set(key,(edges.get(key)||0)+1);
    }
  }
  for (const x of [59,189]) for (const z of [23,65,111,153])
    for (const a of [-1,1]) for (const b of [-1,1]) {
      const key=[[x,8.41,z],[x+2*a,7.41,z+2*b]].map(String).sort().join('/');
      assert.equal(edges.get(key),2,key);
    }
});

test('348 roofs stop at the bars and respect a missing door',()=>{
  const grid={w:80,h:20,map:{tileset_id:5},anyPassable:x=>x===44,
    tile:(x,z,layer)=>z===11 && !layer ? 1589 : x===43 ? 255 : 253};
  const run=()=>descent(348,grid,[[35,.6,28],[33,5,6]].map(c=>({c,solid:true,atlas:0,
    uv:[[0,0],[32,32]]})),picture,q=>q).filter(q=>q.detail);
  const roof=run().filter(q=>q.n[1]<-.9 && q.p.some(([,y])=>y===6.06));
  assert.equal(roof.length,5);
  for (const q of roof) assert.ok(!q.solid && !q.both &&
    q.p.every(([x,y,z])=>x>=84 && x<=94 && y>4.7 && z>=12 && z<=23));
  grid.anyPassable=()=>false;
  assert.deepEqual(run(),[]);
});
