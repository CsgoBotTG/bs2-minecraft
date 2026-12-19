import assert from 'node:assert/strict';
import { test } from 'node:test';
import { sewer } from '../lib/sewer.mjs';

const cells = new Map([['29,6',100],['38,25',134],['39,25',134],['42,25',134],['21,30',724]]);
const event = (x,y,name) => ({ x,y,pages:[{ graphic:{ character_name:name } }] });
const grid = {
  w:45, h:110, tile(x,y,z) { return z===1 && x===35 && y===22 ? 3488 : cells.get([x,y].join()); },
  map: { events:[event(35,19,'!$sewagedrain'),event(31,24,'!Other3'),event(20,52,'!$_boat')] },
};
function donor(x,y,z,atlas=0) {
  return { c:[x,y,z], n:[0,1,0], solid:true, atlas, uv:[[8,8],[8,40],[40,40],[40,8]] };
}
function cross(x,y,z,atlas=0) {
  const dy=atlas===2 ? 2 : 1;
  return [[0,0,1],[1,0,0]].map(n => ({
    ...donor(x,y,z,atlas), solid:false, n, p:[[x-1,y+dy,z],[x-1,y-dy,z],[x+1,y-dy,z],[x+1,y+dy,z]],
  }));
}
const shell = [
  donor(71,23,37),donor(71,3,38),donor(59,25,12),donor(23,22,15),donor(35,22,15),
  donor(49,-5,146,1),{ ...donor(27.01,9,45.98), n:[0,0,1] },
];
const fittings = [
  ...[23,25,27].flatMap(y=>cross(59,y,13)),
  ...[77,79,85].flatMap(x=>cross(x,1,51)),
  ...cross(43,.1875,61),...cross(71,2,39,2),...cross(63,2,49,2),...cross(41,1.5,105,2),
];
const unknown = cross(39,0,89,2);
const scene = [...shell,...fittings,...unknown];
const original = structuredClone(scene);
const out = sewer(grid,scene,q=>q);
const added = out.filter(q=>q.detail);
const range = (q,i) => [Math.min(...q.p.map(p=>p[i])),Math.max(...q.p.map(p=>p[i]))];
function intersects(q,x,y,z) {
  return [x,y,z].every(([a,b],i) => {
    const [l,r]=range(q,i);
    return l<b && r>a;
  });
}

test('56 has an explicit layout and donor guard, and keeps the collision shell and unknown art', () => {
  assert.equal(sewer({ ...grid,w:46 },scene),scene);
  const partial = scene.slice(1);
  assert.equal(sewer(grid,partial),partial);
  assert.deepEqual(scene,original);
  assert.deepEqual(out.filter(q=>q.solid),shell);
  assert.ok(unknown.every(q=>out.includes(q)));
  assert.ok(fittings.every(q=>!out.includes(q)));
  assert.ok(added.length>0);
  for (const q of added) {
    assert.ok(q.decal && !q.solid);
    assert.ok(q.p.flat().every(Number.isFinite) && q.uv.flat().every(Number.isFinite));
    const [a,b,,d]=q.p;
    const u=b.map((v,i)=>v-a[i]), v=d.map((w,i)=>w-a[i]);
    const cross=u.map((_,i)=>u[(i+1)%3]*v[(i+2)%3]-u[(i+2)%3]*v[(i+1)%3]);
    assert.ok(cross.reduce((s,n,i)=>s+n*q.n[i],0)>0);
  }
});

test('the entrance, junction, collector and outlet have inward-facing vaults and working lights', () => {
  for (const [x,y,z] of [[46,22,6],[71,0,45],[49,0,75],[49,-42,200]]) {
    assert.ok(added.some(q=>q.n[1]<0 && intersects(q,[x-.1,x+.1],[y+3.8,y+10],[z-.1,z+.1])));
    assert.ok(added.some(q=>q.lit && intersects(q,[x-7,x+7],[y+2.5,y+8],[z-10,z+10])));
  }
  const panels = added.filter(q=>q.atlas===1);
  assert.ok(panels.every(q=>q.p.every(([,y])=>y>0 && y<.1)));
  assert.ok(panels.some(q=>range(q,2)[0]===38));
  assert.ok(panels.some(q=>range(q,2)[1]===146));
});

test('R7 stair and fall, R8 shaft, R9 jump and the connecting stairs have clear centres', () => {
  for (const [xRange,yRange,zRange] of [
    [[38.6,85.4],[-7.9,24],[18,35]],[[78.6,79.4],[0,5],[35,38]],
    [[38.8,59.2],[-42,2.5],[146,189]],[[10.6,23.6],[0,10.5],[53,60]],[[26.4,27.6],[0,10.5],[53,60]],
    [[24.5,25.5],[0,10.5],[52,60]],
    [[78.6,79.4],[0,2.5],[37,42]],[[48.6,49.4],[-42,-39.5],[206,219]],
  ]) {
    const blocked=added.find(q=>intersects(q,xRange,yRange,zRange));
    assert.equal(blocked,undefined);
  }
});

test('e7 has one wall outlet, e29 lies on the floor and the barrel rims leave pickup glints exposed', () => {
  const stream=added.filter(q=>q.atlas===2 && intersects(q,[70,72],[0,4],[38,40]));
  assert.ok(stream.some(q=>q.n[2]>0 && range(q,2)[1]<38.4));
  assert.ok(stream.some(q=>q.n[1]>0 && range(q,1)[1]<.04));
  const blood=added.filter(q=>q.atlas===2 && intersects(q,[62,64],[0,3],[48,50]));
  assert.equal(blood.length,1);
  assert.ok(blood[0].n[1]>0 && range(blood[0],1)[1]<.04);
  for (const x of [77,79,85]) {
    const barrel=added.filter(q=>intersects(q,[x-.75,x+.75],[0,1.5],[50,52]));
    const top=Math.max(...barrel.map(q=>range(q,1)[1]));
    assert.ok(x===79 ? top>1.2 : top>.7 && top<.9);
    assert.ok(barrel.some(q=>range(q,1)[0]===0));
    assert.ok(barrel.some(q=>q.n[0] && q.n[2]));
  }
});

test('the entry lamp connects to its foot and both discarded bottles sit on the lower floor', () => {
  const lamp=added.filter(q=>q.p.every(([x,y,z])=>Math.abs(x-59)<.6 && Math.abs(z-13)<.6 && y>=22));
  const glass=lamp.filter(q=>q.lit);
  assert.equal(glass.length,4);
  // Every section between the original ground and the glass touches the previous one.
  const intervals=lamp.map(q=>range(q,1)).sort(([a],[b])=>a-b);
  let height=22;
  for (const [a,b] of intervals) {
    if (a>height+1e-6) break;
    height=Math.max(height,b);
  }
  assert.ok(height>=range(glass[0],1)[1]);
  for (const x of [42.77,43.16]) {
    const bottle=added.filter(q=>intersects(q,[x-.16,x+.16],[0,1],[60.75,61.25]));
    assert.equal(Math.min(...bottle.map(q=>range(q,1)[0])),0);
    assert.ok(bottle.some(q=>q.n[0] && q.n[2]));
  }
});

test('return bends face out, and the R9 stair lining clears the old wall plane', () => {
  const elbow=added.filter(q=>q.p.every(([x,y,z])=>x>48 && x<50 && y<=-35.9 && y>-37.5 && z>190.4 && z<=192));
  assert.equal(elbow.length,32);
  for (const q of elbow) {
    const [x,y,z]=[0,1,2].map(i=>q.p.reduce((sum,p)=>sum+p[i],0)/4);
    const d=Math.hypot(y+35.9,z-192);
    const radial=[x-49,(y+35.9)*(1-.85/d),(z-192)*(1-.85/d)];
    assert.ok(radial.reduce((sum,v,i)=>sum+v*q.n[i],0)>0);
  }
  const lining=added.filter(q=>intersects(q,[29.95,30.01],[2,12],[54,60]) && q.n[0]<0 && q.n[1]===0);
  assert.ok(lining.length>0 && lining.every(q=>range(q,0)[1]<30));
  assert.ok(added.some(q=>intersects(q,[24,24.1],[6,8],[52,54]) && q.n[0]>0));
});

// A ray parallel to Z hits the visible side of either of the two rendered
// triangles. Checking just the bounding box misses gaps at the haunches.
function covers({p},x,y) {
  function triangle(a,b,c) {
    const edge=(u,v)=>(v[0]-u[0])*(y-u[1])-(v[1]-u[1])*(x-u[0]);
    const d=[edge(a,b),edge(b,c),edge(c,a)];
    return Math.abs(d[0]+d[1]+d[2])>1e-10 && (d.every(v=>v>=-1e-8) || d.every(v=>v<=1e-8));
  }
  return triangle(p[0],p[1],p[2]) || triangle(p[0],p[2],p[3]);
}

test('the eight city exits and the market drain have no open sky beyond the transfer row', () => {
  const north=added.filter(q=>q.n[2]>0 && q.p.every(p=>p[2]>=0 && p[2]<=.5));
  const south=added.filter(q=>q.n[2]<0 && q.p.every(p=>p[2]>219.5 && p[2]<220));
  for (let x=38.1;x<54;x+=.2) {
    const top=25.9+3.9*Math.sqrt(1-((x-46)/8)**2);
    for (let y=22.1;y<top;y+=.2)
      assert.ok(north.some(q=>covers(q,x,y)),`open city exit x=${x} y=${y}`);
  }
  // Sample the flat chords of the six-sided vault, including the
  // two steep faces where the ellipse would extend above the masonry.
  const crown=Array.from({length:7},(_,i)=>[49-Math.cos(i*Math.PI/6),-39+Math.sin(i*Math.PI/6)]);
  for (let x=48.05;x<50;x+=.1) {
    const i=crown.findIndex(([u])=>u>=x);
    const [a,h]=crown[i-1],[b,k]=crown[i];
    const top=h+(k-h)*(x-a)/(b-a);
    for (let y=-41.96;y<top;y+=.1)
      assert.ok(south.some(q=>covers(q,x,y)),`open market drain x=${x} y=${y}`);
  }
  for (let x=39;x<=53;x+=2) {
    assert.ok(!added.some(q=>intersects(q,[x-.31,x+.31],[22,24],[.51,1.4])));
  }
  assert.ok(south.some(q=>q.lit));
});

test('the lit stair gap, raised screen and overflow ring remain clear of the route', () => {
  for (const x of [77.76,80.24]) {
    assert.ok(added.some(q=>q.lit && intersects(q,[x-.3,x+.3],[22,24],[16.8,17.7])));
  }
  assert.ok(!added.some(q=>intersects(q,[78.25,79.75],[22,24],[16.5,18])));
  assert.ok(added.some(q=>intersects(q,[48.9,49.1],[4,7],[145,145.9])));
  assert.ok(!added.some(q=>intersects(q,[39,59],[.2,2.7],[145,146])));
  for (const x of [38.5,59.5]) for (const h of [1,-14,-29]) {
    assert.ok(added.some(q=>q.n[0] && intersects(q,[x-.06,x+.06],[h-1,h+1],[155,158])));
  }
  for (const x of [44,54]) {
    assert.ok(added.some(q=>q.n[2]<0 && intersects(q,[x-.5,x+.5],[-11,-10],[191,191.3])));
  }
});

test('the stretched R9 backing repeats the original stone without moving its ends or nearby art', () => {
  const wall=(z,bottom)=>({
    ...donor(21,0,z), n:[0,0,1],p:[[20,8,z],[20,bottom,z],[22,bottom,z],[22,8,z]],
  });
  const face=wall(54,-8), near=wall(52,-8), snapshot=structuredClone(face);
  const scene=sewer(grid,[...shell,face,near,...fittings],q=>q);
  const strips=scene.filter(q=>q.solid && q.c[2]===54);
  assert.deepEqual(face,snapshot);
  assert.ok(scene.includes(near));
  assert.equal(strips.length,8);
  for (const [i,q] of strips.entries()) {
    assert.deepEqual(q.uv,face.uv);
    assert.deepEqual(q.n,face.n);
    assert.deepEqual(range(q,1),[6-2*i,8-2*i]);
    assert.deepEqual(range(q,2),[54,54]);
  }
});
