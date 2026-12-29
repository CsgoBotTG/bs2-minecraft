import {test} from 'node:test';
import assert from 'node:assert/strict';
import {portals} from '../lib/regions/battle/portals.mjs';
import {atmosphereA} from '../lib/regions/battle/atmosphere-a.mjs';
import {levers} from '../lib/regions/battle/lever.mjs';

function picture(base,right,up,n,w,h,[l,t,r,b],atlas) {
  const corner=(s,v)=>base.map((a,i)=>a+s*w*right[i]+v*h*up[i]);
  return {p:[corner(-.5,1),corner(-.5,0),corner(.5,0),corner(.5,1)],
    n,uv:[[l,t],[l,b],[r,b],[r,t]],atlas,solid:false};
}
const stone=c=>({c,solid:true,n:[0,1,0],atlas:0,uv:[[0,0],[0,32],[32,32],[32,0]]});
const bounds=(q,i)=>q.p.map(p=>p[i]);

test('the lamp and ribs above the spired exit form a continuous joint with the lintel',()=>{
  for (const [id,y] of [[210,0],[229,-4],[233,0],[309,0]]) {
    const quads=[stone([5,y,7])];
    const events=new Map([[1,{name:']',x:2,y:3}]]);
    portals(id,{map:{events}},quads,picture,q=>q);
    const crown=quads.slice(1).filter(q=>q.lit && bounds(q,0).every(x=>Math.abs(x-5)<.2));
    const heights=crown.flatMap(q=>bounds(q,1)).map(h=>h-y-4.31);
    assert.ok(Math.min(...heights)<.32 && Math.max(...heights)>1.34,'disconnected crown on '+id);
    assert.ok(quads.slice(1).every(q=>q.detail && !q.solid));
  }
});

function room(id,marker,anchors) {
  const quads=anchors.map(stone);
  atmosphereA(id,{tile:(x,z)=>x===marker[0] && z===marker[1]?marker[2]:0},quads,picture,q=>q);
  return quads.slice(anchors.length);
}

test('210 west roof bears on both low walls on row 19, above the passage',()=>{
  const parts=room(210,[26,21,1589],[[12,11,27],[12,9,27],[6,9,27]]);
  for (const x of [8.14,15.86]) {
    assert.ok(parts.some(q=>q.p.every(([u,,z])=>Math.abs(u-x)<.4 && Math.abs(z-19)<.5)
      && Math.min(...bounds(q,1))<4 && Math.max(...bounds(q,1))>=6));
  }
});

test('225 north gallery is tied back into the four-block masonry',()=>{
  const parts=room(225,[11,31,2528],[[19,4,3],[27,4,1],[16,3,3]]);
  assert.ok(parts.some(q=>q.p.every(([x,,z])=>Math.abs(x-58)<.45 && Math.abs(z-1)<.45)
    && Math.min(...bounds(q,1))<4 && Math.max(...bounds(q,1))>=8.46));
});

test('208 the four pendant cords reach the sloping stays without lowering the lamps',()=>{
  const parts=room(208,[5,12,1540],[[51,12,15],[27,12,15],[35,0,29]]);
  for (const [x,z] of [[9,28.5],[63,23.7]]) for (const s of [-1,1]) {
    const hook=x+s*2.33;
    assert.ok(parts.some(q=>q.p.every(([u,,v])=>Math.abs(u-hook)<.04 && Math.abs(v-z)<.04)
      && Math.abs(Math.min(...bounds(q,1))-5.17)<.001 && Math.max(...bounds(q,1))>7.44));
  }
});

test('one live handle retains both pages between the fixed axle bearings',()=>{
  for (const [id,y] of [[203,0],[227,12],[282,6],[283,-4]]) {
    const quads=[stone([5,y,7])];
    const event=Object.freeze({name:'レバー',x:2,y:3,pages:Object.freeze([2,8])});
    const events=new Map([[1,event]]);
    levers(id,{map:{events}},quads,picture,q=>q);
    assert.deepEqual([...events.values()],[event]);
    const axle=quads.slice(1).filter(q=>q.p.every(([x,h])=>Math.abs(x-5)<.13 && h>y+.38 && h<y+.6));
    assert.ok(axle.some(q=>Math.min(...bounds(q,2))<6.1 && Math.max(...bounds(q,2))>7.9));
    for (const s of [-1,1]) assert.ok(quads.slice(1).some(q=>q.lit &&
      q.p.every(([x,h,z])=>Math.abs(x-5)<.07 && h<y+.6 && (z-7)*s>.95)));
  }
});

test('wall plate overlaps the two mounting rails but stays behind the live event',()=>{
  for (const id of [236,242,245,247,405]) {
    const quads=[stone([5,0,7])];
    const events=new Map([[1,{name:'レバー',x:2,y:3}]]);
    levers(id,{map:{events}},quads,picture,q=>q);
    const depth=([x,,z])=>id===247 ? x-6 : z-(id===405?10:8);
    const horizontal=([x,,z])=>id===247 ? z-7 : x-5;
    const plate=quads.slice(1).filter(q=>q.p.every(v=>Math.abs(Math.abs(horizontal(v))-.94)<1e-6)
      && Math.max(...bounds(q,1))-Math.min(...bounds(q,1))>2.5);
    assert.ok(plate.length>=2);
    const front=Math.max(...plate.flatMap(q=>q.p.map(depth)));
    assert.ok(front>.085/2 && front<.05);
  }
});

test('207 the two tide scales follow the bank behind the switch, above water',()=>{
  const parts=room(207,[19,10,2048],[[4,3,7],[39,1,4],[3,12,11]]);
  for (const x of [9.05,12.95]) {
    const marks=parts.filter(q=>q.lit && q.p.every(([u,h,z])=>Math.abs(u-x)<.25 &&
      h>0 && h<4.4 && Math.abs(z-4.245)<.001));
    assert.equal(marks.length,6);
    assert.ok(parts.some(q=>q.p.every(([u])=>Math.abs(u-x)<.25) &&
      Math.min(...bounds(q,2))<4 && Math.max(...bounds(q,1))>5));
  }
});
