import { test } from 'node:test';
import assert from 'node:assert/strict';
import { city } from '../lib/art/city.mjs';

function picture(b,r,u,n,w,h,[x,y,X,Y],atlas) {
  const at=(s,t)=>b.map((v,i)=>v+s*r[i]*w+t*u[i]*h);
  return {p:[at(-.5,1),at(-.5,0),at(.5,0),at(.5,1)],
    uv:[[x,y],[x,Y],[X,Y],[X,y]], n,atlas,solid:false};
}

function build(id,w,h,tileset,...sources) {
  const grid={w,h,map:{tileset_id:tileset}};
  const scene=sources.map((c,i)=>({c,solid:true,atlas:0,uv:[[8+48*i,8]]}));
  scene.unshift({atlas:2,solid:false,detail:false});
  const run=(g,q)=>city(id,g,structuredClone(q),picture,q=>q);
  const short=scene.slice(0,-1);
  assert.deepEqual(run(grid,short),short);
  assert.deepEqual(run({...grid,w:w+1},scene),scene);
  const result=run(grid,scene);
  assert.deepEqual(result.slice(0,scene.length),scene);
  const extras=result.slice(scene.length);
  assert.ok(extras.length && extras.length<1800);
  for (const {p,n,uv,solid,both,atlas,decal,detail} of extras) {
    assert.ok(!solid && !both && !atlas && decal && detail);
    assert.ok(uv.every(([u,v])=>u>=8 && (u-8)%48<=32 && v>=8 && v<=40));
    assert.ok(p.every(([x,y,z])=>x>=0 && x<=2*w && z>=0 && z<=2*h && Number.isFinite(y)));
    const a=p[1].map((v,i)=>v-p[0][i]), b=p[3].map((v,i)=>v-p[0][i]);
    const normal=a.map((_,i)=>a[(i+1)%3]*b[(i+2)%3]-a[(i+2)%3]*b[(i+1)%3]);
    const dot=n.reduce((s,v,i)=>s+v*normal[i],0);
    assert.ok(dot>.999*Math.hypot(...n)*Math.hypot(...normal),JSON.stringify(p));
  }
  return extras.flatMap(q=>q.p);
}

test('only the upper shaft receives beams, never the arrival room or the ledge falls',()=>{
  const points=build(1,40,75,21,[31,62,47],[51,15,38]);
  assert.ok(points.every(([,y,z])=>z<106 && y>0));
  for (const [z,y] of [[47,62],[69,40],[87,20]])
    assert.ok(points.every(([,Y,Z])=>Math.abs(Z-z)>1.5 || Y<y));
});

test('ribbed arena leaves the central cross, fog trigger and both exits clear',()=>{
  const points=build(52,42,45,21,[13,8,35],[35,7,18]);
  assert.ok(points.every(([,y])=>y>4));
  assert.ok(points.some(([,y])=>y>12));
});

test('gatehouse turrets flank the approach from the fog park',()=>{
  const points=build(8,50,73,79,[31,4,1],[2,3,21],[20,1,11],[41,4,13]);
  assert.ok(points.every(([x,,z])=>z<132 || x<70.5 || x>75.5));
});

test('second library tier retains the central aisle and stays below the clerestory',()=>{
  const points=build(101,44,50,19,[22,7,27],[23,14,17],[23,14,15]);
  assert.ok(points.every(([x,y])=>(x<34.5 || x>53.5) && y<7));
});

test('the archive shelves and lintels leave a continuous exit to the dungeon',()=>{
  const points=build(181,25,25,20,[5,8,31],[23,1,10]);
  assert.ok(points.every(([,y,z])=>y>3 || z<40.5 || z>43.5));
});

test('bridge cables, piers and outer arches clear both fog banks and the encounter',()=>{
  const points=build(58,80,45,25,[3,1,60],[1,0,53],[13,1,60]);
  assert.ok(points.every(([,y,z])=>z<52.5 || z>59.5 || y>4.5));
  assert.ok(points.some(([,y])=>y>16));
});

test('cell block lintels leave the bars, stairways and transfer points clear',()=>{
  for (const args of [
    [152,80,65,3,[12,1,15],[13,0,13],[13,4,11]],
    [198,50,22,3,[12,3,9],[12,1,9],[13,4,5]],
    [215,50,22,5,[12,1,9],[12,3,9],[13,4,5]],
  ]) {
    const points=build(...args);
    assert.ok(points.every(([,y])=>y>2.5 && y<4.1));
  }
});

test('great hall roof and canopy leave the lawn and the central door visible',()=>{
  const points=build(136,66,90,24,[5,12,3],[4,7,37],[65,5,30],[12,11,81]);
  assert.ok(points.every(([,y])=>y>6));
  assert.ok(points.every(([x,y,z])=>x<58 || x>70 || z<84 || z>100 || y>=12));
});

test('garden arches follow the widening path and leave the crossing open',()=>{
  const points=build(53,60,80,21,[7,0,53],[7,0,67]);
  assert.ok(points.every(([x,y,z])=>z<49 || (y>2 && (x<46 || x>48 || z<=146 || z>=152))));
  for (const [x,left,right] of [[23,142,150],[31,146,150],[61,146,152],[83,144,152]]) {
    for (const z of [left,right])
      assert.ok(points.some(([X,y,Z])=>Math.abs(X-x)<.3 && y<3.3 && Math.abs(Z-z)<.3));
  }
});

test('spore crowns leave a clear sightline on all four arms of each maze state',()=>{
  const shapes=new Set();
  for (const id of [87,88,89,90]) {
    const points=build(id,30,30,49,[28,1,3],[27,4,1],[31,0,27]);
    assert.ok(points.every(([x,y,z])=>y>2.4 && (Math.abs(x-31)>6 || Math.abs(z-31)>6)));
    shapes.add(Math.max(...points.map(([,y])=>y)));
  }
  assert.equal(shapes.size,4);
  const glade=build(72,20,20,38,[18,1,3],[17,4,1],[18,3,3]);
  assert.ok(glade.every(([x,y,z])=>y>2.4 || x<18.4 || x>21.6 || z>10));
});

test('mouldings clear the Rabbit Kingdom window and both Jack posters',()=>{
  const porch=build(53,60,80,21,[7,0,53],[7,0,67]);
  for (const [x,y,z] of porch)
    if (z<49 && Math.abs(x-101)<1.1 && y>=1.25 && y<=3) assert.ok(Math.abs(x-101)>.69);
  assert.ok(porch.some(([x,y,z])=>z<49 && Math.abs(x-101)<1.1 && y>1 && y<1.25));
  const notices=build(153,25,50,79,[13,4,7],[22,1,85],[22,3,87]);
  assert.ok(notices.some(([x,y,z])=>x>30 && z<29 && y>1 && y<1.5));
  for (const [x,y,z] of notices)
    if (z<29 && x>30.4 && x<37.6) assert.ok(y<1.5 || y>2.7);
});
