import assert from 'node:assert/strict';
import { test } from 'node:test';
import { underBridge } from '../lib/bridge131.mjs';

const grid={
  w:23,h:22,
  tile(x,z,i) { return ({'11,7,1':3488,'11,21,0':2656,'12,12,0':7776})[[x,z,i]]; },
};
const donors=[[23,3,10],[23,1,10],[14,3,11],[13,8,7],[23,0,43]].map(c=>({
  c, atlas:c[1]===0 ? 1 : 0, solid:true, uv:[[8,8],[8,40],[40,40],[40,8]],
}));
const scene=structuredClone(donors);
underBridge(grid,scene,q=>q);
const details=scene.slice(donors.length);
const boxes=details.map(q=>[0,1,2].map(i=>{
  const values=q.p.map(p=>p[i]);
  return [Math.min(...values),Math.max(...values)];
}));

test('131 adds only render detail and requires its donors and layout',()=>{
  for (const [g,src] of [[{...grid,h:23},donors],[{...grid,tile:()=>0},donors],[grid,donors.slice(1)]]) {
    const q=structuredClone(src);
    underBridge(g,q,q=>q);
    assert.deepEqual(q,src);
  }
  assert.deepEqual(scene.slice(0,donors.length),donors);
  assert.ok(details.length);
  for (const q of details) {
    assert.ok(!q.solid && q.detail && q.decal && !q.both);
    assert.ok(q.p.flat().every(Number.isFinite) && Math.hypot(...q.n)>1e-8);
    assert.ok(q.uv.flat().every(u=>u>=8 && u<=40));
    assert.ok(q.p.every(([x,y,z])=>x>=0 && x<=46 && y>=0 && y<=10 && z>=0 && z<=44));
  }
});

test('all 65 original water cells retain room for combat, pickups and passage',()=>{
  for (let row=5;row<=21;row++) for (let col=7;col<=15;col++) {
    if (row>10 && col!==11) continue;
    const x=col*2+1,z=row*2+1;
    for (const [[a,b],[h],[c,d]] of boxes) {
      assert.ok(h>2 || a>x+.3 || b<x-.3 || c>z+.3 || d<z-.3,`blocked ${col},${row}`);
    }
  }
  assert.ok(boxes.every(([[a,b],[h],[c,d]])=>h>2 || b<22.5 || a>23.5 || d<10.7 || c>43.5));
});

test('both vaults face down, with overhead lights and a visible outlet beyond e2',()=>{
  for (const z of [15,25,33,41]) {
    const near=(i,r)=>boxes[i][2][0]<=z+r && boxes[i][2][1]>=z-r;
    assert.ok(details.some((q,i)=>q.lit && near(i,1) && boxes[i][1][0]>2.5));
    assert.ok(details.some((q,i)=>q.n[1]<0 && near(i,0) && boxes[i][0][0]<=23 && boxes[i][0][1]>=23));
  }
  const water=details.filter(q=>q.atlas===1);
  assert.ok(water.length && water.every(q=>q.p.every(([,y,z])=>y<1.55 && z>43.5 && z<44)));
  assert.ok(details.some(q=>q.n[2]<0 && q.p.every(p=>p[2]>43.9)));
});

test('the north grille has a radial fan, but the south portal carries the lit round window',()=>{
  const north=details.filter((q,i)=>boxes[i][2][0]>=10 && boxes[i][2][1]<10.65);
  const spokes=north.filter(q=>q.n[2]>0 && q.p.every(p=>p[2]===10.34) &&
    q.p.some(([x,y])=>Math.hypot(x-23,y-2.1)>2.4));
  assert.equal(spokes.length,11);
  for (const x of [18.94,26.94]) {
    assert.ok(north.some(q=>q.p.every(([u,y])=>Math.abs(u-x)<.71 && y<1) && q.n[2]>0));
  }
  assert.ok(north.every(q=>!q.lit));
  const panes=details.filter((q,i)=>q.lit && boxes[i][2][0]>21.9 && boxes[i][2][1]<22);
  assert.equal(panes.length,16);
  for (const q of panes) {
    assert.ok(q.n[2]<0);
    assert.ok(q.p.every(([x,y])=>Math.hypot(x-23,y-4.92)<.821 && y>4));
  }
  const exit=details.filter((q,i)=>boxes[i][2][0]>43.5);
  assert.ok(exit.some(q=>q.lit && q.n[2]<0 && q.p.every(p=>p[2]>43.9)));
});
