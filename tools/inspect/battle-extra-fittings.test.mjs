import assert from 'node:assert/strict';
import { test } from 'node:test';
import { portals } from '../lib/regions/battle/portals.mjs';
import { levers } from '../lib/regions/battle/lever.mjs';

function picture(base,right,up,n,w,h,[l,t,r,b],atlas) {
  const point=(s,v)=>base.map((x,i)=>x+s*w*right[i]+v*h*up[i]);
  return { p:[point(-.5,1),point(-.5,0),point(.5,0),point(.5,1)],
    n,uv:[[l,t],[l,b],[r,b],[r,t]],atlas,solid:false };
}
function fixture(id,name='レバー') {
  const events=new Map([[1,{name,x:5,y:7}]]);
  const quads=[{solid:true,c:[11,0,15],atlas:0,uv:[[8,8],[8,40],[40,40],[40,8]]}];
  levers(id,{map:{events}},quads,picture,q=>q);
  const parts=quads.slice(1);
  assert.ok(parts.every(q=>q.detail && q.decal && !q.solid && q.p.flat().every(Number.isFinite)));
  return parts;
}
test('freestanding switch collars keep the rotating handle and the next tile clear',()=>{
  for (const [id,base] of [[301,0],[283,-4],[227,12],[282,6]]) {
    const parts=fixture(id);
    assert.ok(parts.some(q=>q.lit));
    for (const {p} of parts) for (const [x,y,z] of p) {
      assert.ok(Math.abs(x-11)<=1 && Math.abs(z-15)<=1 && y>=base);
      if (y>base+.6) assert.ok(Math.hypot(x-11,z-15)>.74);
    }
  }
});
test('wall switch brackets keep the sprite in front of the backing on both axes',()=>{
  for (const id of [236,242,245,247,405]) {
    const parts=fixture(id);
    const face=id===405 ? 18 : 16;
    const depth=([x,,z])=>id===247 ? x-12 : z-face;
    const base=id===405?2:0;
    assert.ok(parts.some(q=>q.lit));
    for (const {p} of parts) for (const v of p) {
      assert.ok(depth(v)>-.04 && depth(v)<.24 && v[1]>=base);
      if (Math.abs(id===247?v[2]-15:v[0]-11)<.76 && v[1]-base<2.38 && v[1]-base>.25)
        assert.ok(depth(v)<.05);
    }
  }
  assert.deepEqual(fixture(280),[]);
  assert.deepEqual(fixture(278,'扉'),[]);
});

test('frames stand behind the leaves on both the standard and boss door pages',()=>{
  for (const [id,y,name] of [[209,0,']'],[228,-4,'扉'],[233,0,'扉'],[253,0,'扉'],[283,-4,'扉']]) {
    const events=new Map([[10,{name,x:5,y:7}]]);
    const quads=[{solid:true,c:[11,y,15],atlas:0,n:[0,1,0],uv:[[8,8],[8,40],[40,40],[40,8]]}];
    portals(id,{map:{events}},quads,picture,q=>q);
    assert.ok(quads.some(q=>q.lit));
    for (const q of quads.slice(1)) {
      assert.ok(!q.solid && q.detail && q.decal);
      for (const [x,h,z] of q.p) {
        // Both sheets have 68 visible pixels measured from the bottom.
        if (h-y<=68/16) assert.ok(z>14.04 && z<16 && x>10 && x<12);
      }
    }
  }
});
