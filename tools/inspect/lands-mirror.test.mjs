import {test} from 'node:test';
import assert from 'node:assert/strict';
import {cathedral} from '../lib/regions/crown/cathedral.mjs';

function gallery({pass=false,count=4}={}) {
  const grid={w:45,h:110,map:{tileset_id:34},
    tile:(x,y,k)=>x===3 && y===99 && k===2 ? 457 : 0,
    anyPassable:(x,y)=>pass || x!==3 || y!==99};
  const front=Array.from({length:count},(_,i)=>({
    c:[7,1+2*i,199.98],atlas:0,n:[0,0,1],uv:[[32*i,0]]
  }));
  const back={...front[0],n:[0,0,-1],c:[7,1,198.02]};
  const event={...front[0],atlas:2,c:[7,2,199]};
  const source=[...front,back,event];
  function picture(base,right,up,n,w,h,uv,atlas) {
    const corner=(s,v)=>base.map((x,i)=>x+s*w*right[i]+v*h*up[i]);
    return {p:[corner(-.5,1),corner(-.5,0),corner(.5,0),corner(.5,1)],n,uv,atlas};
  }
  const out=cathedral(65,grid,[...source],picture,q=>q);
  return {source,out};
}

test('65/e2 leaves a two-block aperture in front of both mirror pages',()=>{
  const {source,out}=gallery();
  assert.deepEqual(out.filter(q=>!q.detail),source.slice(2));
  const added=out.filter(q=>q.detail);
  assert.equal(added.filter(q=>q.p.every(p=>p[2]===198.12)).length,2);
  for (const q of added) {
    assert.ok(!q.solid && q.decal);
    assert.ok(q.p.every(([x])=>x<=6) || q.p.every(([x])=>x>=8) ||
      q.p.every(([,y])=>y>=4) || q.p.every(([,,z])=>z<199));
    assert.ok(q.p.every(([,,z])=>z<200.2));
  }
});

test('65/e2 keeps incomplete masonry and open tiles unchanged',()=>{
  for (const options of [{pass:true},{count:3}]) {
    const {source,out}=gallery(options);
    assert.deepEqual(out,source);
  }
});
