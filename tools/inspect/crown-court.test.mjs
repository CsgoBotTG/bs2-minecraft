import { test } from 'node:test';
import assert from 'node:assert/strict';
import { castle } from '../lib/regions/crown/castle.mjs';

function picture(base, right, up, n, w, h, [l,t,r,b], atlas) {
  const corner = (s,v) => base.map((x,i) => x + s*w*right[i] + v*h*up[i]);
  return { p:[corner(-.5,1),corner(-.5,0),corner(.5,0),corner(.5,1)],
    uv:[[l,t],[l,b],[r,b],[r,t]], n, atlas, solid:false };
}
function prepare(q) {
  q.c = [0,1,2].map(i => q.p.reduce((s,p) => s+p[i]/4,0));
  return q;
}

function room(mapId,w,h,tileset_id) {
  const tiles = new Map(), quads = [];
  const grid = {
    w,h,map:{tileset_id},
    tile:(x,z,layer) => layer === 2 ? (tiles.get(z*w+x) ?? 0) : 0,
    anyPassable:(x,z) => !tiles.has(z*w+x),
  };
  const set = (x,z,t) => tiles.set(z*w+x,t);
  function source(c,n,s,solid=true) {
    const u = 8+48*s;
    quads.push({solid,c,n,atlas:0,uv:[[u,8],[u,40],[u+32,40],[u+32,8]]});
  }
  function stack(x,z,y,id) {
    for (let j=0;j<3;j++) {
      set(x,z-j,id-8*j);
      for (const n of [[0,0,1],[1,0,0]]) source([2*x+1,y+1+2*j,2*z+1],n,j,false);
    }
  }
  const run = () => castle(mapId,grid,[...quads],picture,prepare);
  return {grid,set,stack,source,quads,run};
}

function details(out) {
  const result = out.filter(q => q.detail);
  assert.ok(result.length);
  for (const q of result) {
    assert.ok(!q.solid && q.decal && q.p.flat().every(Number.isFinite));
    const u = 8+48*Math.floor(q.uv[0][0]/48);
    assert.ok(q.uv.every(([x,y]) => x>=u && x<=u+32 && y>=8 && y<=40));
  }
  return result;
}

test('144 raises the gallery chairs but keeps the steps and the dock open', () => {
  const {set,source,run,quads} = room(144,30,30,74);
  set(13,16,500);
  set(16,16,500);
  set(14,14,502);
  for (let z=15;z<=22;z++) for (const x of [6,7,8,23]) set(x,z,x===23 ? 1006 : 1005);
  source([29,2,29],[0,1,0],1);
  source([17,6,31],[0,1,0],2);
  source([17,6,29],[0,1,0],3);
  const out=run(), extra=details(out);
  assert.ok(quads.every(q => out.includes(q)));
  for (const wall of [18,46]) {
    assert.ok(extra.some(q => q.c[1]>7.5 && Math.abs(q.c[0]-wall)<2));
  }
  for (const q of extra) {
    for (const [x,y,z] of q.p) {
      if (z>=30 && z<=36) assert.ok(x<28.4 || x>31.6, 'central aisle');
      if (x<24 || x>36) assert.ok(y>2.3 || x<=18.47 || x>=45.53, 'gallery edge');
    }
  }
  set(14,16,1);
  assert.deepEqual(run(),quads);
});

test('145 fits complete stands under the gilded ceiling, leaving incomplete suits untouched', () => {
  const {grid,stack,run,quads} = room(145,65,26,71);
  stack(49,7,0,877);
  stack(61,7,0,877);
  quads.pop();
  const out=run(), extra=details(out);
  assert.ok(quads.slice(6).every(q => out.includes(q)));
  assert.ok(extra.every(q => q.p.every(([x,y,z]) =>
    x>=98 && x<=100 && z>=14 && z<=16 && y>=0 && y<3.8)));
  assert.ok(extra.some(q => q.c[1]>3.2));
  grid.map.tileset_id=72;
  assert.deepEqual(run(),quads);
});

test('148 replaces only paired static pillar planes on the lower floor', () => {
  const {stack,quads,run} = room(148,70,50,72);
  stack(28,19,-4,176);
  stack(32,19,-4,176);
  quads[7].uv[0][0]++;
  const anim={...quads[0],atlas:1};
  quads.push(anim);
  const out=run(), extra=details(out);
  assert.ok(quads.slice(6).every(q => out.includes(q)));
  assert.ok(extra.every(q => q.p.every(([x,y,z]) =>
    x>=56 && x<=58 && z>=38 && z<=40 && y>=-4 && y<=2)));
});

test('148 keeps the two corridor routes and the treasure door clear', () => {
  const {source,set,run} = room(148,70,50,72);
  source([5,5,14],[0,0,1],1);
  source([5,-1,52],[0,0,1],2);
  for (let x=0;x<24;x++) {
    set(x,7,137+x%2);
    set(x,9,153+x%2);
    set(x,24,119);
    set(x,25,127);
  }
  set(24,7,139);
  const extra=details(run());
  assert.ok(extra.some(q => q.c[1]>7) && extra.some(q => q.c[1]<0));
  for (const q of extra) {
    for (const [x,y,z] of q.p) {
      if (z<20) assert.ok(z<=14.47 && y>=4);
      else assert.ok(z<=52.47 && (x<=26 || x>=28));
    }
  }
});
