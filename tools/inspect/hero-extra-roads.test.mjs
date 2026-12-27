import test from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { roads } from '../lib/regions/hero/roads.mjs';
import { extraRole, regionFor } from '../lib/regions/index.mjs';

const pages = new Map();
for (const line of readFileSync(new URL('../../docs/reference/bs2-atlas/pages.tsv',import.meta.url),'utf8').split(/\r?\n/)) {
  const [id,e,p,x,y,condition,trigger,,,,,,,commands] = line.split('\t');
  if (+id >= 333 && +id <= 347) pages.set(id+'/e'+e+'p'+p,{x:+x,y:+y,condition,trigger,commands});
}
const page = (m,e,p=0) => pages.get(m+'/e'+e+'p'+p);

test('atlas transfers between both roads, the side room, bridge and White City in both directions', () => {
  for (const [a,exit,b,x,y,back,u,v] of [
    [333,90,334,9,1,5,24,23], [334,10,338,1,11,3,23,31],
    [338,9,340,7,101,4,16,5], [340,5,343,2,9,6,54,10],
    [333,87,335,11,28,3,23,1], [335,6,337,12,18,3,13,1],
    [337,6,336,48,498,9,12,1], [336,32,341,10,17,4,34,200],
    [336,25,343,19,38,10,50,1], [343,7,344,1,14,3,43,9],
    [344,7,342,1,76,3,28,14], [342,8,339,11,18,5,22,1],
    [339,9,347,14,88,51,11,1], [339,13,345,6,48,6,33,10],
  ]) {
    assert.ok(page(a,exit,b===345 ? 1 : 0).commands.includes('→M'+b+'('+x+','+y+')'), a+' → '+b);
    assert.ok(page(b,back).commands.includes('→M'+a+'('+u+','+v+')'), b+' → '+a);
  }
  assert.match(page(339,13).commands,/ГГ лицом 8.*\+A/);
  assert.equal(page(339,13,1).condition,'A');
  assert.equal(page(341,3).condition,'S915 & V888≥1');
  assert.match(page(341,3).commands,/CE321.*→M341\(11,8\).*\+D/);
  assert.match(page(344,9).commands,/ход e24.*тряска.*ход e25.*тряска.*ход e26.*тряска.*ждать 90.*бой T544/);
});

test('atlas ally recruitment, bridge activation and two distinct gate sequences', () => {
  for (const [id,e,flag,v,bridge,trigger,gate] of [
    [334,11,916,889,17,'кнопка',54],[335,8,915,890,22,'авто',60],
  ]) {
    assert.ok(page(id,e,1).commands.includes('+S'+flag));
    assert.equal(page(id,e,2).condition,'S'+flag);
    assert.equal(page(id,e,7).condition,'S945');
    for (const [m,n,p,stage] of [[id,e,2,0],[342,bridge,0,1],[339,gate,0,2]]) {
      if (stage) assert.equal(page(m,n,p).condition,'V'+v+'≥'+stage);
      assert.ok(page(m,n,p).commands.includes('V'+v+'+=1'));
      assert.equal(page(m,n,p+1).condition,'V'+v+'≥'+(stage+1));
    }
    assert.equal(page(342,bridge).trigger,trigger);
    assert.equal(page(339,gate).trigger,'авто');
  }
  assert.match(page(339,54).commands,/камера 8,4,5.*камера 2,4,6/);
  assert.equal(page(339,60).commands.match(/тряска 9,9,25/g).length,2);
});

function picture(base,right,up,n,w,h,uv,atlas) {
  const corner = (s,t) => base.map((x,i) => x+s*w*right[i]+t*h*up[i]);
  return {p:[corner(-.5,1),corner(-.5,0),corner(.5,0),corner(.5,1)],solid:false,n,uv,atlas};
}
const uv = [[0,0],[0,32],[32,32],[32,0]];
const surface = c => ({solid:true,c,atlas:0,uv});

test('bridge keeps the five-tile deck and scripted landings, replaces paired boards only on a complete span', () => {
  const grid = {map:{tileset_id:127},w:40,h:90,tile:x => 57+x-19,anyPassable:x => x>=20 && x<=24};
  const kept = [surface([1,0,1]),{solid:true,c:[45,0,111],atlas:1},
    {solid:false,c:[38.02,1,25],atlas:0,n:[-1,0,0]}];
  const old = [];
  for (let z=29; z<=149; z+=2)
    for (const x of [38.02,39.98,50.02,51.98])
      old.push({solid:false,c:[x,1,z],n:[x%2>1 ? 1 : -1,0,0],uv,atlas:0});
  const source = [...kept,...old];
  const run = (q,pass=roads) => pass(342,grid,q,picture,q => q);
  const out = run([...source]);
  assert.deepEqual(out.filter(q => !q.detail),kept);
  const added = out.filter(q => q.detail);
  assert.ok(added.some(q => q.p.some(([,y]) => y>5)));
  for (const q of added) {
    assert.ok(!q.solid && q.decal && q.p.flat().every(Number.isFinite));
    for (const [x,,z] of q.p) assert.ok((x<40 || x>50) && z>27 && z<151);
  }
  assert.equal(extraRole(342),'hero');
  assert.equal(typeof regionFor(342),'function');
  assert.deepEqual(run([...source],regionFor(342)),out);
  assert.deepEqual(run(source.slice(0,-1)),source.slice(0,-1));
  grid.anyPassable = () => true;
  assert.equal(run(source),source);
});

test('White Gate leaves the road and the two gate scenes open', () => {
  const grid = {map:{tileset_id:129},w:35,h:20,tile:x => x+841,anyPassable:x => x>=10 && x<=13};
  const source = [surface([19,3,20]),surface([19,0,21])];
  const run = (id,q) => roads(id,grid,q,picture,q => q);
  const out = run(339,[...source]);
  assert.deepEqual(out.filter(q => q.solid),source);
  assert.ok(out.some(q => q.detail && q.p.some(([,y]) => y>11)));
  for (const q of out.filter(q => q.detail)) {
    assert.ok(!q.solid && q.decal && q.p.flat().every(Number.isFinite));
    for (const [x,y,z] of q.p) assert.ok(z<21 && (x<=20 || x>=28 || y>6));
  }
  assert.equal(run(345,source),source);
  assert.equal(run(347,source),source);
  grid.map.tileset_id++;
  assert.equal(run(339,source),source);
});

test('bridge and city thresholds have no gap between their outermost touch events', () => {
  for (const [map,row,first,last,dest] of [
    [342,0,18,26,'→M339(11,18) d8'],
    [339,19,10,13,'→M342(22,1) d2'],
    [339,0,10,13,'→M347(14,88) d8'],
    [347,89,10,18,'→M339(11,1) d2'],
  ]) {
    const cells = [...pages].filter(([key,p]) =>
      key.startsWith(map+'/') && p.y===row && p.commands.includes(dest));
    assert.deepEqual(cells.map(([,p])=>p.x).sort((a,b)=>a-b),
      Array.from({length:last-first+1},(_,i)=>first+i), map+' to '+dest);
    for (const [key,p] of cells)
      assert.deepEqual([p.condition,p.trigger],['*','касание ГГ'],key);
  }
});

test('343 chain stays within the gorge, leaving the entire single-tile crossing free', () => {
  const grid = {w:45,h:40,map:{tileset_id:131},tile:x=>x===9 ? 288 : x===42 ? 295 : 0};
  const source = [surface([13,1,22]),surface([3,0,11])];
  const out = regionFor(343)(343,grid,[...source],picture,q=>q);
  const added = out.filter(q=>q.detail);
  assert.ok(added.some(q=>q.p.some(([x])=>x>82)));
  for (const q of added) assert.ok(!q.solid &&
    q.p.every(([x,y,z])=>x>=18 && x<=84 && y>=4 && (y>7.5 || z<18 || z>20)));
});

test('341 ice vault uses only interior pixels of the exact original parallax', () => {
  const grid = {w:21,h:19,map:{tileset_id:1,parallax_name:'yukaかまくら内装土台'},tile:()=>1543};
  const wall = {...surface([21,1,12]),n:[0,0,1],p:[[20,2,12],[20,0,12],[22,0,12],[22,2,12]]};
  const run = () => regionFor(341)(341,grid,[wall],picture,q=>q);
  const panels = run().filter(q=>q.detail);
  assert.ok(panels.some(q=>q.p.every(([,y])=>y>10)));
  assert.ok(panels.every(q=>!q.solid && q.atlas===3 && q.both &&
    q.uv.every(([u,v])=>u>=198 && u<=438 && v>=86 && v<=170)));
  grid.map.parallax_name='';
  assert.deepEqual(run(),[wall]);
});

test('335 side linings follow all eight blocks of the fort stair without crossing the ramp', () => {
  const grid = {w:35,h:30,map:{tileset_id:122},anyPassable:x=>x===19 || x===20,
    tile:(x,z,l) => z===12 && x===10 && l===2 ? 510 : z===28 && (x===9 || x===13) ? 6464 : 0};
  const source = [[15,3,14],[2,3,41],[15,0,11],[11,5,30]].map(surface);
  const out = roads(335,grid,[...source],picture,q=>q);
  const stairs = out.filter(q=>q.detail && q.p.some(([,y])=>y<0));
  assert.equal(stairs.length,20);
  for (const side of [-1,1]) for (let i=0; i<4; i++) {
    const course=stairs.filter(q=>q.n[0]===-side && q.p[1][2]+q.p[2][2]===106+4*i);
    assert.equal(course.length,i+1);
    assert.equal(Math.min(...course.map(q=>q.p[1][1])),-2*(i+1));
    assert.ok(course.every(q=>!q.solid && q.p.every(([x])=>Math.abs(x-23)>2.97)));
  }
});
