import { test } from 'node:test';
import assert from 'node:assert/strict';
import { pond } from '../lib/regions/crown/pond.mjs';

function picture(base, right, up, n, w, h, [l,t,r,b], atlas) {
  const corner = (s,v) => base.map((x,i) => x + s*w*right[i] + v*h*up[i]);
  return { p:[corner(-.5,1),corner(-.5,0),corner(.5,0),corner(.5,1)],
    uv:[[l,t],[l,b],[r,b],[r,t]], n, atlas, solid:false };
}
function prepare(q) {
  q.c = [0,1,2].map(i => q.p.reduce((s,p) => s+p[i]/4,0));
  return q;
}

function lake(w, y, spans) {
  const tiles = new Map(), quads = [];
  const tile = (x,z) => tiles.get(x+z*w) ?? 0;
  const set = (x,z,id) => tiles.set(x+z*w,id);
  const h = {65:65, 40:30, 45:110}[w];
  const grid = {w, h, map:{tileset_id:34}, tile, anyPassable:(x,z) => tile(x,z)<370};
  for (const [a,b,z] of spans) for (let x=a; x<=b; x++) {
    set(x,z,x === a && a ? 394 : x === b && b < w-1 ? 396 : 395);
    for (const h of [1,3]) quads.push({solid:false, atlas:0, n:[0,0,1],
      c:[2*x+1,y+h,2*z+1.98], uv:[[96,48*h]]});
  }
  const run = id => pond(id,grid,[...quads],picture,prepare);
  return {grid,set,quads,run};
}

test('37 retains both three-cell breaks in the eastern parapets and the elevated deck', () => {
  const {quads,run} = lake(65,10,[[8,18,14],[33,52,14],[56,64,14],[26,52,19],[56,64,19]]);
  const bridge = {solid:true,atlas:0,n:[0,1,0],c:[113,10,33]};
  const water = {solid:false,atlas:1,n:[0,0,1],c:[113,11,29]};
  quads.push(bridge,water);
  const out = run(37);
  assert.ok(out.includes(bridge) && out.includes(water));
  const detail = out.filter(q => q.detail);
  assert.ok(detail.some(q => q.c[0]>112 && q.c[1]>12));
  assert.ok(detail.every(q => q.decal && !q.solid && q.p.every(([x,h]) =>
    (x<=106 || x>=112) && h>=10)));
  assert.ok(detail.some(q => q.uv[0][0] === 105 && q.uv[0][1] === 160));
});

test('64 keeps a clear four-cell crossing and the right-angle route into the forest', () => {
  const {quads,run,set} = lake(40,0,[[0,19,12],[0,23,17]]);
  for (const [x,end,side] of [[20,12,0],[24,17,1]]) {
    for (let z=9;z<=end;z++) set(x,z,(z===9 ? 376 : z===end ? 392 : 384)+side);
    quads.push({solid:false,atlas:0,n:[1,0,0],c:[2*x+1,1,21]});
  }
  for (let x=0;x<24;x++) {
    set(x,15,22);
    quads.push({solid:true,atlas:0,n:[0,1,0],c:[2*x+1,0,31],uv:[[0,0],[0,32],[32,32],[32,0]]});
  }
  const out = run(64);
  assert.equal(out.filter(q => q.solid).length,24);
  assert.equal(out.filter(q => q.detail && q.c[1]===.016 && q.p[0][2]<32 && q.p[1][2]===34).length,24);
  for (const q of out.filter(q => q.detail)) {
    assert.ok(!q.solid && q.decal && q.p.flat().every(Number.isFinite));
    for (const [x,h,z] of q.p) {
      if (h < .02) continue;
      assert.ok(x>=48 || z<=26 || z>=34, 'bridge');
      assert.ok(z>=34 || x<=42 || x>=48, 'north turn');
    }
  }
  assert.ok(out.some(q => q.detail && q.c[0]>48 && q.c[2]<21));
});

test('65 keeps the three cells onto the pier open and requires the original art', () => {
  const {quads,grid,run} = lake(45,0,[[1,19,1],[23,43,1]]);
  const out = run(65);
  assert.ok(out.some(q => q.detail));
  assert.ok(out.every(q => q.p.every(([x]) => x<=40 || x>=46)));
  assert.deepEqual(run(63),quads);
  grid.h = 40;
  assert.deepEqual(run(65),quads);
  grid.h = 110;
  grid.map.tileset_id = 99;
  assert.deepEqual(run(65),quads);
  grid.map.tileset_id = 34;
  grid.anyPassable = () => true;
  assert.deepEqual(run(65),quads);
  grid.anyPassable = () => false;
  quads.splice(5,1);
  assert.deepEqual(run(65),quads);
});

test('37 joins the raised west pier across alternating water-level segments', () => {
  const {quads,run,set,grid} = lake(65,10,[[8,18,14]]);
  const old = [];
  for (let z=15;z<65;z++) {
    set(2,z,z===15 ? 376 : 384);
    old.push({solid:false,atlas:0,n:[1,0,0],c:[5.98,z%2 ? 1 : 11,2*z+1]});
  }
  const floor = {solid:true,atlas:0,n:[0,1,0],c:[5,0,53]};
  const animated = {solid:false,atlas:1,n:[1,0,0],c:[5,1,53]};
  quads.push(...old,floor,animated);
  const out = run(37);
  assert.ok(out.includes(floor) && out.includes(animated));
  assert.ok(old.every(q => out.includes(q) === (q.c[1] === 1)));
  const west = out.filter(q => q.detail && q.c[2] > 30);
  assert.ok(west.some(q => q.c[1] > 11 && q.c[2] > 126));
  assert.ok(west.some(q => q.c[1] === 5));
  assert.ok(west.every(q => q.p.every(([x,h]) => x>=4 && x<=6 && h>=0)));
  set(2,34,0);
  const incomplete = run(37);
  assert.ok(old.every(q => incomplete.includes(q)));
});

test('64 keeps mushrooms close to the floor and branch tips above head height', () => {
  const {quads,run,set} = lake(40,0,[[0,19,12]]);
  for (const [x,z] of [[21,2],[23,6]]) set(x,z,261);
  set(24,8,80);
  const tile = {solid:true,atlas:0,n:[0,1,0],c:[47,0,13],uv:[[32,64],[32,96],[64,96],[64,64]]};
  const fir = {solid:false,atlas:0,n:[0,0,1],c:[49,1,17.98],uv:[[112,208]]};
  quads.push(tile,fir,{...tile,c:[45,0,13]});
  const out = run(64);
  assert.ok(out.includes(tile) && out.includes(fir));
  const path = out.filter(q => q.detail && q.c[2]<18);
  const caps = path.filter(q => q.c[1]<1 && q.c[1]!==.012);
  assert.ok(caps.length && caps.every(q => q.p.every(([x,y,z]) =>
    y>=0 && y<.5 && [[21,2],[23,6]].some(([i,j]) =>
      Math.floor(x/2) === i && Math.floor(z/2) === j))));
  for (const q of caps) for (const [x,,z] of q.p)
    assert.ok(Math.abs(x%2-1)>.53 || Math.abs(z%2-1)>.53);
  const fronds = path.filter(q => [112,144].includes(q.uv[0][0]));
  assert.equal(fronds.length,12);
  assert.ok(fronds.every(q => q.p.every(p => p[1]>2.5) && !q.solid && q.decal));
});
