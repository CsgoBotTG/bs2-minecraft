import { test } from 'node:test';
import assert from 'node:assert/strict';
import { atmosphereB } from '../lib/regions/battle/atmosphere-b.mjs';

function street(id,w,h,anchors) {
  const quads=anchors.map((c,i)=>({c,solid:true,atlas:0,uv:[[0,0],[0,32],[32,32],[32,0]].map(([u,v])=>[u+48*i,v])}));
  function picture(base,right,up,n,width,height,[l,t,r,b],atlas) {
    const at=(u,v)=>base.map((a,i)=>a+right[i]*u*width+up[i]*v*height);
    return {p:[at(-.5,1),at(-.5,0),at(.5,0),at(.5,1)],n,atlas,
      uv:[[l,t],[l,b],[r,b],[r,t]],solid:false};
  }
  atmosphereB(id,{w,h},quads,picture,q=>q);
  const added=quads.slice(anchors.length);
  assert.ok(added.every(q=>q.detail && !q.solid && q.p.flat().every(Number.isFinite)));
  return added;
}

// Sample the two small springers separately from the sloping ribs. The
// underlying heights are the tops of the solid runs in the original VOX.
function bearing(parts,x,z,roof,spring) {
  const sides=parts.filter(({p})=>p.every(([u,,v])=>Math.abs(u-x)<.8 && Math.abs(v-z)<.8));
  let y=roof;
  for (const [lo,hi] of sides.map(({p})=>p.map(v=>v[1])).map(h=>[Math.min(...h),Math.max(...h)])
    .sort((a,b)=>a[0]-b[0])) {
    if (lo>y+1e-6) break;
    y=Math.max(y,hi);
  }
  assert.ok(y>=spring+.28,`gap above roof at ${x},${z} (ends at ${y})`);
}

test('234 spans the two stepped roofs south of the street, leaving row 17 open',()=>{
  const parts=street(234,44,38,[[18,5,13],[35,0,15]]);
  bearing(parts,31,37,6,8.25);
  bearing(parts,65,37,8,8.25);
  assert.ok(parts.some(q=>q.lit && q.p.every(([x,y,z])=>Math.abs(x-48)<.4 && y>11 && Math.abs(z-37)<.4)));
});

test('256 north arch reaches the high roof beyond the recessed eaves',()=>{
  const parts=street(256,92,35,[[33,6,7],[35,0,17]]);
  for (const x of [113,169]) bearing(parts,x,15,10,10);
});

test('234 and 256 sample plain bond instead of repeating windows on the ribs',()=>{
  for (const args of [
    [234,44,38,[[18,5,13],[35,0,15],[9,3,10]]],
    [256,92,35,[[33,6,7],[35,0,17],[32,5,7]]],
  ]) {
    const parts=street(...args);
    assert.ok(parts.some(q=>q.uv.every(([u])=>u>=100)));
    assert.ok(parts.every(q=>q.uv.every(([u])=>u>=48)));
  }
});
