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
  const rails=qs=>qs.filter(q=>q.detail && q.c[2]===14.18 && q.p.every(v=>v[1]>2.1) &&
    Math.max(...q.p.map(v=>v[0]))-Math.min(...q.p.map(v=>v[0]))>3);
  const result=build();
  assert.equal(rails(result).length,6);
  // From the eye position on stage to the foot of the fire.
  for (const q of result) {
    if (!q.detail || q.c[2]<14 || q.c[2]>16.3 ||
        q.p.every(([x])=>x<22) || q.p.every(([x])=>x>26)) continue;
    for (const [,y,z] of q.p) assert.ok(y<2.8*(23-z)/10);
  }
  for (const x of [13.81,18.19,31.81,36.19]) {
    const slope=result.filter(q=>Math.abs(q.c[0]-x)<.01 && q.c[2]>14.8 && q.c[2]<15.2);
    assert.ok(slope.some(q=>q.p.some(([,y,z])=>Math.abs(y-2.28)<.1 && Math.abs(z-14.18)<.1)));
  }
  assert.equal(result.filter(q=>q.lit).length,closed.size);
  for (const q of result.filter(q=>q.detail && q.c[2]>=14 && q.c[2]<=16.3)) {
    assert.ok(!q.solid && q.decal);
    for (const x of [14,32])
      assert.ok(q.p.every(v=>v[0]<=x) || q.p.every(v=>v[0]>=x+4));
  }
  closed.delete(5);
  assert.equal(rails(build()).length,4);
});

test('274 supports the feet of e2 inside its own tile before the turn on e4',()=>{
  const page={priority_type:1,through:false,
    graphic:{character_name:'!Other_illust_5',character_index:4,direction:2}};
  const events=new Map([[2,{x:12,y:9,pages:[page]}]]);
  const grid={w:26,h:22,map:{tileset_id:1,parallax_name:'yukaparallaxes_15',events},
    tile:(x,z,k)=>k===2 && z===13 && [11,13].includes(x)?336:0,anyPassable:()=>true};
  const stand=()=>queensland(274,grid,[[24,1,31],[23,11,26],[24,11,31],[25,9,14]]
    .map(c=>source(c)),picture,prepare).filter(q=>q.detail && q.c[1]<2 && q.c[0]>20 &&
      q.c[0]<30 && q.c[2]>16 && q.c[2]<24);
  const quads=stand();
  assert.ok(quads.some(q=>q.n[1]===1 && q.c[1]===1.26));
  for (const q of quads) {
    assert.ok(!q.solid && q.decal && q.p.every(([x,y,z])=>
      x>24 && x<26 && z>18 && z<20 && y>=0 && y<=1.26));
  }
  page.through=true;
  assert.equal(stand().length,0);
});
