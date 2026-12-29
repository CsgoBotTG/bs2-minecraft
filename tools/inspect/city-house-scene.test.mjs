import { test } from 'node:test';
import assert from 'node:assert/strict';
import { ward } from '../lib/art/ward.mjs';

const source = (...points) => points.map(c => ({
  c,atlas:0,solid:true,n:[0,1,0],uv:[[8,8],[8,40],[40,40],[40,8]],
}));
function draw(id,grid,quads) {
  function picture(base,right,up,n,w,h) {
    const p = [[-.5,1],[-.5,0],[.5,0],[.5,1]].map(([u,v]) =>
      base.map((x,k)=>x+u*w*right[k]+v*h*up[k]));
    return {p,n};
  }
  const result = ward(id,grid,quads,picture,q => ({
    ...q,c:[0,1,2].map(j=>q.p.reduce((s,v)=>s+v[j]/4,0)),
  }));
  return result.filter(q=>q.detail);
}

test('20 tree forks have a rooted base and keep the gate, well and lawn clear',()=>{
  const grid={w:35,h:43,tile:(x,z)=>z===12 ? 338 : 54};
  const scene=source([25,0,51],[27,0,53],[45,12,81],[47,12,81],[45,12,83],[47,12,83]);
  const details=draw(20,grid,scene);
  const canopy=details.filter(q=>q.c[2]>52.1 && q.c[2]<76);
  assert.ok(canopy.length>0 && details.length<1300);
  for (const q of canopy) {
    assert.ok(!q.solid && q.p.every(([x,y])=>y>3.7 && (x<32 || x>46)));
  }
  for (const [x,z] of [[18,53],[18,61],[24,67],[26,71],[58,53],[54,63],[54,69],[52,73]]) {
    assert.ok(canopy.some(q=>q.p.some(([u,y,v])=>Math.abs(u-x)<.6 && y<12 && Math.abs(v-z)<.4)));
  }
});

test('21 supports the opaque feet of e4 and e5 inside their original table cells',()=>{
  const bottle=i=>({x:i,y:20,pages:[{graphic:{character_name:'!Other3',character_index:1}}]});
  const events=new Map([[4,bottle(9)],[5,bottle(13)]]);
  const grid={w:31,h:35,map:{events},tile:(x,z)=>z===29 ? 1556 : x===9 ? 3552 : 3560};
  const drawTrays=()=>draw(21,grid,source([18,3,55],[18,1,57])).filter(q=>q.c[2]<43);
  const trays=drawTrays();
  for (const x of [19,27]) {
    const points=trays.filter(q=>Math.abs(q.c[0]-x)<1).flatMap(q=>q.p);
    assert.ok(points.every(([u,,v])=>Math.abs(u-x)<1 && Math.abs(v-41)<1));
    assert.equal(Math.max(...points.map(p=>p[1])),1.02+17/16);
    assert.equal(Math.min(...points.map(p=>p[1])),1);
  }
  events.get(4).x++;
  events.get(5).pages[0].graphic.character_index++;
  assert.equal(drawTrays().length,0);
});
