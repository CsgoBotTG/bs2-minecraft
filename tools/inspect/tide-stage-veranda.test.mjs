import { test } from 'node:test';
import assert from 'node:assert/strict';
import { queensland } from '../lib/regions/tide/queensland.mjs';

function picture(base,right,up,n,w,h,[l,t,r,b],atlas) {
  const corner=(a,v)=>base.map((x,i)=>x+a*w*right[i]+v*h*up[i]);
  return {p:[corner(-.5,1),corner(-.5,0),corner(.5,0),corner(.5,1)],
    uv:[[l,t],[l,b],[r,b],[r,t]],n,atlas,solid:false};
}
function prepare(q) {
  return {...q,c:[0,1,2].map(i=>q.p.reduce((s,p)=>s+p[i]/4,0))};
}

function source(c,solid=true) {
  return {c,solid,atlas:0,n:[0,1,0],uv:[[8,8],[8,40],[40,40],[40,8]]};
}

test('162 closes the eastern eave to its exact pitch without entering the lane to e7',()=>{
  const tiles={'25,23':6004,'20,6':810,'19,5':774};
  const grid={w:30,h:30,tile:(x,z)=>tiles[[x,z]]??0,
    anyPassable:(x,z)=>![817,818,825].includes(tiles[[x,z]])};
  const quads=[[3,3,46],[51,8,47],[41,0,11],[35,3,14],[25,1,22],[25,5,22],
    [23,0,23],[27,3,14],[27,0,15],[21,4,7],[19,3,22],[19,1,22]].map(c=>source(c));
  for (let x=12;x<=15;x++) tiles[[x,5]]=773;
  for (const x of [10,11,12,16,17,18,19,20]) for (let z=8;z<=10;z++) {
    tiles[[x,z]]=z===8 ? x===20?818:817 : 825;
    if (x<=12) quads.push(source([2*x+1,6,2*z+1]));
  }
  for (let i=0;i<39;i++) quads.push(source([33+i%5*2,1,17+2*(i%3)],false));
  const result=queensland(162,grid,quads,picture,prepare);
  const boards=result.filter(q=>q.detail && q.n[0]===1 && q.c[0]===39.92);
  assert.equal(boards.length,7);
  for (const [i,q] of boards.entries()) {
    const [a,b,c,d]=q.p;
    assert.ok(a[2]>d[2] && b[1]===3.98 && c[1]===3.98);
    for (const [,y,z] of [a,d]) assert.ok(Math.abs(y-4.21-(14.78-z)*1.6/2.52)<1e-6);
    if (i) assert.deepEqual(d,boards[i-1].p[0]);
  }
  for (const q of result.filter(q=>q.detail && q.c[2]<15))
    assert.ok(q.p.every(([x])=>x<40.4));
});

test('174 frames only the three closed sections, leaving both stairs open',()=>{
  const closed=new Set([5,6,9,10,11,12,13,14,15,18,19,20]);
  const grid={w:25,h:22,map:{tileset_id:1,parallax_name:'yukaparallaxes_14'},
    tile:(x,z,k)=>k===2 && z===7 && closed.has(x)?336:0,anyPassable:(x,z)=>z!==7 || !closed.has(x)};
  const build=()=>queensland(174,grid,[[23,11,32],[24,11,33],[24,1,33]].map(c=>source(c)),picture,prepare);
  const rails=qs=>qs.filter(q=>q.detail && q.c[2]===14.18 && q.p.every(v=>v[1]>2.4) &&
    Math.max(...q.p.map(v=>v[0]))-Math.min(...q.p.map(v=>v[0]))>3);
  const result=build();
  assert.equal(rails(result).length,6);
  assert.equal(result.filter(q=>q.lit).length,closed.size);
  for (const q of result.filter(q=>q.detail && q.c[2]>=14 && q.c[2]<=16.3)) {
    assert.ok(!q.solid && q.decal);
    for (const x of [14,32])
      assert.ok(q.p.every(v=>v[0]<=x) || q.p.every(v=>v[0]>=x+4));
  }
  closed.delete(5);
  assert.equal(rails(build()).length,4);
});
