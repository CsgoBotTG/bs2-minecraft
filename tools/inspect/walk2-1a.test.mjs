import { test } from 'node:test';
import assert from 'node:assert/strict';
import { gardenTrees } from '../lib/art/warren-trees.mjs';
import { city } from '../lib/art/city.mjs';

function picture(base,right,up,n,w,h) {
  const p=[[-.5,1],[-.5,0],[.5,0],[.5,1]].map(([u,v])=>
    base.map((x,k)=>x+u*w*right[k]+v*h*up[k]));
  return {p,n};
}

function details(id,w,h,tileset,materials,events=[]) {
  const grid={w,h,map:{tileset_id:tileset,events:new Map(events)}};
  const source=materials.map(c=>({c,atlas:0,solid:true,uv:[[0,0]]}));
  return city(id,grid,source,picture,q=>q).filter(q=>q.detail);
}

// Cast from the player's eye to a point on the event. All four vertices
// have the same winding and the panels are convex.
function intersects({p,n},eye,target) {
  const sub=(a,b)=>a.map((v,i)=>v-b[i]);
  const dot=(a,b)=>a.reduce((s,v,i)=>s+v*b[i],0);
  const ray=sub(target,eye), d=dot(n,ray);
  if (Math.abs(d)<1e-8) return false;
  const t=dot(n,sub(p[0],eye))/d;
  if (t<=0 || t>=1) return false;
  const hit=eye.map((v,i)=>v+t*ray[i]);
  return p.every((a,i)=>{
    const u=sub(p[(i+1)%4],a), v=sub(hit,a);
    const cross=u.map((_,k)=>u[(k+1)%3]*v[(k+2)%3]-u[(k+2)%3]*v[(k+1)%3]);
    return dot(n,cross)>=-1e-8;
  });
}

test('53/e65 keeps the crown and handle visible from the path and the last step',()=>{
  const geometry=details(53,60,80,21,[[7,0,53],[7,0,67]],[[65,{x:30,y:73}]]);
  assert.ok(geometry.length);
  for (const eye of [1.62,1.8]) for (const z of [151,149]) for (const y of [1.6,2.7,3.2,3.58]) {
    const blocked=geometry.find(q=>intersects(q,[61,eye,z],[61,y,146.04]));
    assert.ok(!blocked,JSON.stringify({z,y,face:blocked?.p}));
  }
});

test('101/e6 has two jambs on the landing, a lintel above the leaf and room for the handle',()=>{
  const geometry=details(101,44,50,19,[[22,7,27],[23,14,17],[23,14,15]],[[6,{x:21,y:11}]]);
  const frame=geometry.filter(q=>q.p.every(([,y,z])=>z<25 && y>=4));
  for (const x of [42,44]) assert.ok(frame.some(q=>q.p.some(([u,y])=>Math.abs(u-x)<.1 && y===4)));
  assert.ok(frame.some(q=>q.p.every(([,y])=>y>7)));
  for (const x of [42.1,43,43.9]) for (const y of [4.1,5,5.93,6.91])
    assert.ok(!frame.some(q=>intersects(q,[43,5.62,29],[x,y,24.02])));
});

test('53 fir roots enter the soil and the lowest skirts stay out of row 74',()=>{
  const cards=(x,z)=>[1,3].flatMap(y=>[-1,1].flatMap(s=>[
    {atlas:0,c:[x+s,y,z],n:[0,0,1],uv:[[0,0]]},
    {atlas:0,c:[x,y,z+s],n:[1,0,0],uv:[[0,0]]},
  ]));
  const roots=[], skirts=[];
  gardenTrees([...cards(94,49),...cards(56,147),...cards(78,147)],{
    post(){},
    beam(a,b){if (b[2]>140 && b[1]<0) roots.push(b);},
    turned(x,z,y,r,bands){
      if (y<1.3) skirts.push(bands[0][1]);
      for (const [h,width] of bands) {
        assert.ok(y<h && z+width<148);
        y=h;
      }
    },
  });
  assert.equal(roots.length,8);
  assert.equal(new Set(skirts).size,2);
});
