import assert from 'node:assert/strict';
import { test } from 'node:test';
import { roomsC } from '../lib/regions/battle/rooms-c.mjs';
import { extraRole, regionFor } from '../lib/regions/index.mjs';

test('late Chaos rooms do not claim the neighbouring groups', () => {
  const source = [];
  for (const id of [278,282,291,292,293,304,306,310,314,316,396,398,402,407,408])
    assert.equal(roomsC(id,null,source),source);
  for (const id of [283,287,290,294,301,303,305,307,309,315,397,403,404,405,406]) {
    assert.equal(extraRole(id),'battle');
    assert.equal(typeof regionFor(id),'function');
  }
});

function picture(base, right, up, n, width, height, [l,t,r,b], atlas) {
  const point = (s,v) => base.map((x,i) => x + s*width*right[i] + v*height*up[i]);
  return {p:[point(-.5,1), point(-.5,0), point(.5,0), point(.5,1)],
    uv:[[l,t],[l,b],[r,b],[r,t]], n, atlas, solid:false, both:true};
}

function prepare(q) {
  q.c = [0,1,2].map(i => q.p.reduce((s,p) => s + p[i]/4,0));
  return q;
}

function source(centres) {
  return centres.map((c,i) => {
    const u = 8 + 48*i;
    return {solid:true, c, atlas:0, uv:[[u,8],[u,40],[u+32,40],[u+32,8]]};
  });
}

function decorate(id,grid,centres) {
  const original = source(centres);
  const quads = regionFor(id)(id,grid,original.slice(),picture,prepare);
  assert.deepEqual(quads.slice(0,original.length),source(centres));
  const added = quads.slice(original.length);
  assert.ok(added.length);
  for (const q of added) {
    assert.ok(q.detail && q.decal && !q.solid && !q.both);
    const [u,v] = q.uv[0], [r,b] = q.uv[2];
    assert.ok(u%48 >= 8 && r-u <= 40-u%48 && r>u && v>=8 && b<=40 && b>v);
    assert.ok(q.p.flat().every(Number.isFinite));
  }
  return added;
}

// A decorative beam may cross above an interaction cell but must never
// mask its sprite or cut across the player's eye line.
function clear(quads,x,z,radius=.85) {
  for (const {p,c} of quads) {
    assert.ok(p.every(([,y])=>y>=2.6) || p.every(([,y])=>y<.04) ||
      p.every(([a])=>a<=2*x+1-radius) || p.every(([a])=>a>=2*x+1+radius) ||
      p.every(([,,b])=>b<=2*z+1-radius) || p.every(([,,b])=>b>=2*z+1+radius),
      'obstructed '+[x,z]+' at '+c);
  }
}

test('287 keeps both interactions and all seven mimic spots clear', () => {
  const tiles = {'14,13,2':196,'14,18,0':3324,'15,22,0':3200};
  const grid = {w:30,h:30,tile:(...p)=>tiles[p]??0};
  const centres = [[41,4,49],[39,0,45],[29,0,37]];
  const added = decorate(287,grid,centres);
  for (const x of [13,14,15]) for (const z of [17,18,20,21,22]) clear(added,x,z);
  clear(added,14,16);
  assert.equal(added.filter(q=>q.lit).length,8);
  // Looking south, the stone should run from both capitals up to the
  // horizontal crown. Its brightest swatch comes from the wall, not metal.
  const arch = added.filter(q=>q.n[2]===-1 && q.uv[0][0]===12 && q.uv[0][1]===24);
  assert.equal(arch.length,7);
  for (const s of [-1,1]) {
    const ribs = arch.filter(q=>s*(q.c[0]-29)>.1).sort((a,b)=>a.c[1]-b.c[1]);
    assert.equal(ribs.length,3);
    assert.ok(Math.min(...ribs[0].p.map(p=>p[1]))<4.06);
    assert.ok(Math.max(...ribs[2].p.map(p=>p[1]))>5.50);
  }
  assert.ok(arch.some(q=>q.c[0]===29 && q.c[1]>5.5));
  const partial = source(centres.slice(1));
  assert.deepEqual(roomsC(287,grid,partial,picture,prepare),source(centres.slice(1)));
});

test('301 leaves the merchant, companions and the return from the west rug clear', () => {
  const tiles = {'12,7,0':1590,'12,12,0':1591,'8,15,0':3344};
  const grid = {w:25,h:25,tile:(...p)=>tiles[p]??0};
  const added = decorate(301,grid,[[37,12,39],[25,0,25],[25,0,15],[25,4,13]]);
  for (const [x,z] of [[15,14],[8,10],[7,10],[9,13],[12,12],[12,7]]) clear(added,x,z);
  for (let x=8;x<=12;x++) clear(added,x,15);
  for (let z=8;z<=15;z++) clear(added,11,z);
  assert.ok(added.some(q=>q.c[0]<20 && q.c[1]<.04));
});

test('295 opens both wings without a static remnant below any of the four doors', () => {
  const tiles = {'26,13,1':3095,'57,5,0':1552,'27,19,0':3372};
  const grid = {w:70,h:35,tile:(...p)=>tiles[p]??0};
  const added = decorate(295,grid,[[53,6,27]]);
  assert.ok(added.every(q=>q.p.every(([,y])=>y>2.6)));
  assert.equal(added.filter(q=>q.lit && q.c[0]>110 && q.c[2]>28).length,8);
});

test('296 keeps the e5 crossing clear on both approaches to the north branch', () => {
  const tiles = {'24,42,2':120,'23,35,0':2954,'23,49,0':2944};
  const grid = {w:34,h:60,tile:(...p)=>tiles[p]??0};
  const added = decorate(296,grid,[[47,0,99],[47,0,105]]);
  assert.ok(added.every(q=>q.p.every(([,y])=>y>2.6)));
  for (let x=18;x<=25;x++) clear(added,x,43);
  for (let z=35;z<=53;z++) clear(added,23,z);
});

test('403 preserves the chest on the south wall and both sides of the exit', () => {
  const tiles = {'85,7,0':1612,'96,9,2':73,'97,8,2':80};
  const grid = {w:100,h:16,tile:(...p)=>tiles[p]??0};
  const added = decorate(403,grid,[[171,0,15],[189,12,19]]);
  for (const [x,z] of [[96,9],[96,8],[94,5],[94,6],[93,5],[95,5]]) clear(added,x,z,.5);
});

test('406 marks the hidden turn without narrowing the approach at (42,24)', () => {
  const tiles = {'42,18,1':3568,'45,24,0':1632,'44,23,2':167};
  const grid = {w:60,h:62,tile:(...p)=>tiles[p]??0};
  const added = decorate(406,grid,[[85,0,37],[91,0,49],[85,0,21]]);
  for (let z=10;z<=24;z++) clear(added,42,z);
  for (let x=42;x<=46;x++) clear(added,x,24);
  assert.equal(added.filter(q=>q.lit).length,20);
});

// Sample the large additions separately from the existing fittings. A
// repacked atlas without one of the source faces must not yield half a span.
function room(id,w,h,tileset_id,centres) {
  const grid = {w,h,map:{tileset_id},tile:()=>0};
  const partial = source(centres.slice(1));
  assert.deepEqual(roomsC(id,grid,partial,picture,prepare),source(centres.slice(1)));
  return decorate(id,grid,centres);
}

test('287 recessed gallery stays behind the door and leaves space for the live switch', () => {
  const additions = room(287,30,30,72,[[27,1,30],[16,3,33],[33,0,39],[29,0,37]]);
  clear(additions,15,22,1.5);
  clear(additions,14,22,1.5);
  assert.ok(additions.some(q=>q.lit && q.c[2]>47 && q.c[0]<25));
  assert.ok(additions.some(q=>q.lit && q.c[2]>47 && q.c[0]>33));
});

test('288 clock is above the north passage, clear of both tea tables', () => {
  const additions = room(288,70,60,21,[[29,3,56],[67,1,12],[117,1,60],[57,0,55]]);
  for (const [x,z] of [[35,29],[34,9],[34,19],[34,53]]) clear(additions,x,z,1.5);
  assert.ok(additions.some(q=>q.lit && q.c[1]>11 && q.n[2]===1));
});

test('403 every suspension tower spans the whole three-tile bridge', () => {
  const additions = room(403,100,16,15,[[22,1,1],[25,0,13],[177,1,12],[1,12,1]]);
  for (const {p} of additions) assert.ok(p.every(([,y])=>y>4) ||
    p.every(([,,z])=>z<=12) || p.every(([,,z])=>z>=18));
});

test('405 the cabin rig leaves the working deck open and shows canvas from either end', () => {
  const additions = room(405,140,110,12,[[133,8,175],[135,3,172],[128,7,171],[143,8,179]]);
  for (const [x,z] of [[61,94],[87,91],[71,94],[57,82]]) clear(additions,x,z,1.5);
  for (const sign of [-1,1])
    assert.ok(additions.some(q=>q.c[1]>17 && q.n[0]*sign>.7 && Math.abs(q.n[1])>.1));
});

test('315 light well clears the entire switch column, with a roof over the crossing', () => {
  const additions = room(315,30,30,3,[[5,8,5],[39,4,1],[47,6,55],[21,1,15]]);
  for (const {p} of additions) {
    assert.ok(p.every(([x,,z])=>x>=0 && x<=60 && z>=0 && z<=60));
    assert.ok(p.every(([x])=>x<=5.5) || p.every(([x])=>x>=8.5) ||
      p.every(([,,z])=>z<=11.5) || p.every(([,,z])=>z>=14.5));
  }
  assert.ok(additions.some(q=>q.c[1]===15 && q.n[1]===-1));
  for (const [x,z] of [[11,6],[28,8],[21,3],[17,19],[12,14]]) clear(additions,x,z);
});

test('404 keeps the causeway, bend and final approach clear between the vents', () => {
  const additions = room(404,80,100,15,[[37,0,149],[37,1,138],[36,3,163],[37,6,139]]);
  for (const [x,z] of [[59,7],[66,24],[64,44],[64,52],[57,74],[55,80],[24,74]])
    clear(additions,x,z);
  assert.ok(additions.some(q=>q.c[1]>18 && q.c[2]<100));
  assert.ok(additions.some(q=>q.c[1]>18 && q.c[2]>135));
});

test('302 trees along the river stay inside the banks and away from the bridge spawn', () => {
  const additions = room(302,40,35,2,[[7,1,34],[52,3,23],[71,0,41],[75,4,49]]);
  for (const {p} of additions) assert.ok(p.every(([x,,z])=>x>=0 && x<=80 && z>=0 && z<=70));
  for (const [x,z] of [[9,15],[18,25],[30,22],[23,18],[9,7]]) clear(additions,x,z);
});
