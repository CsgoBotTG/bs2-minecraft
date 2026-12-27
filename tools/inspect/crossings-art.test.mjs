import { test } from 'node:test';
import assert from 'node:assert/strict';
import { finishArt } from '../lib/art/index.mjs';

function draw(id, w, h, tileset, source, tile=()=>0, pass=()=>false) {
  const grid={w,h,map:{tileset_id:tileset},tile,anyPassable:pass};
  function picture(base,right,up,n,width,height,[l,t,r,b],atlas) {
    const at=(u,v)=>base.map((a,i)=>a+u*right[i]*width+v*up[i]*height);
    return {n,atlas,solid:false,p:[at(-.5,1),at(-.5,0),at(.5,0),at(.5,1)],uv:[[l,t],[l,b],[r,b],[r,t]]};
  }
  const original=structuredClone(source);
  const result=finishArt(id,grid,source,picture,q=>q);
  assert.deepEqual(result.slice(0,original.length),original);
  const added=result.slice(original.length);
  assert.ok(added.length<=1000);
  for (const q of added) {
    assert.ok(!q.solid && q.detail && q.decal && !q.both && !q.atlas);
    assert.ok([...q.n,...q.p.flat(),...q.uv.flat()].every(Number.isFinite));
    for (const [x,,z] of q.p) assert.ok(x>=0 && z>=0 && x<=w*2 && z<=h*2);
  }
  return added;
}
const wall=(...c)=>({c,atlas:0,n:[0,1,0],solid:true,uv:[[8,8]]});

test('attic roof stays over the single aisle and clears the tallest player',()=>{
  const added=draw(48,30,180,19,[wall(29,0,1),wall(28,1,1)]);
  assert.ok(added.length);
  for (const [x,y] of added.flatMap(q=>q.p)) assert.ok(x>=27.9 && x<=30.1 && y>2.55);
});

test('the ambush on the east deck and the gaps in the rail stay clear',()=>{
  const added=draw(108,60,45,53,[wall(81,0,29)]);
  assert.ok(added.length);
  for (const q of added) {
    const eastSide=q.p.every(([x])=>x>75);
    if (eastSide) assert.ok(q.p.every(([x,y,z])=>z>32 && z<58 && (y>2.5 || Math.abs(x-83)>2.38 && Math.abs(x-83)<3)));
    else assert.ok(q.p.every(([,y,z])=>y>2.5 || Math.abs(z-67)>2.38 && Math.abs(z-67)<3));
  }
});

test('foundry steam pipes leave both landing centre lines clear',()=>{
  const added=draw(103,100,30,50,[wall(97,1,42)],()=>517);
  assert.ok(added.length);
  for (const [x,y,z] of added.flatMap(q=>q.p))
    if (y<2.6 && z>=48) assert.ok(Math.min(Math.abs(x-55),Math.abs(x-137))>2.5);
});

test('charred trees grow on bare lava only, never on a changed route or an event tile',()=>{
  const args=()=>[47,23,50,65,[wall(22,3,1)]];
  const lava=(x,z,l)=>l===0?2624:0;
  assert.ok(draw(...args(),lava).length);
  assert.equal(draw(...args(),lava,()=>true).length,0);
  assert.equal(draw(...args(),()=>2624).length,0);
  assert.equal(draw(...args()).length,0);
});

test('unrecognised layouts and missing source art keep their original quads',()=>{
  assert.equal(draw(48,30,180,19,[]).length,0);
  assert.equal(draw(108,60,45,1,[wall(81,0,29)]).length,0);
  assert.equal(draw(311,30,25,66,[]).length,0);
});

test('the low ends of the roots are on the forest side of the lift',()=>{
  const added=draw(128,28,20,66,[wall(1,1,8),wall(1,3,8)]);
  assert.ok(added.length);
  for (const [,y,z] of added.flatMap(q=>q.p)) if (y<4) assert.ok(z<9);
});
