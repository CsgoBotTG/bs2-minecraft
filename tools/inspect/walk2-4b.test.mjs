import { test } from 'node:test';
import assert from 'node:assert/strict';
import { atmosphereC } from '../lib/regions/battle/atmosphere-c.mjs';
import { hallsOfChaos } from '../lib/regions/battle/halls.mjs';

function picture(base,right,up,n,w,h) {
  const corner=(s,v)=>base.map((a,i)=>a+s*w*right[i]+v*h*up[i]);
  return {p:[corner(-.5,1),corner(-.5,0),corner(.5,0),corner(.5,1)],n,solid:false};
}

function room(id,w,h,tileset_id,samples) {
  const quads=samples.map(c=>({c,solid:true,atlas:0,uv:[[0,0],[0,32],[32,32],[32,0]]}));
  atmosphereC(id,{w,h,map:{tileset_id}},quads,picture,q=>q);
  const added=quads.slice(samples.length);
  assert.ok(added.length && added.every(q=>q.detail && !q.solid));
  return added;
}

test('404 the outer lip of the lava bend is open both ways, including the spur past e18',()=>{
  const parts=room(404,80,100,15,[[37,0,149],[37,1,138],[36,3,163],[37,6,139]]);
  // Rightmost reachable dry tile in each row, from the eastern end of the
  // trestle down to the next bend. The spur at 70–71 extends past the gap.
  const bank=[64,64,63,63,63,62,62,62,59,59,58,58,58,57];
  for (const [i,last] of bank.entries()) {
    const z=64+i;
    for (const {p} of parts) {
      assert.ok(p.every(([,y])=>y>=2.6) || p.every(([,y])=>y<=0) ||
        p.every(([,,v])=>v<=2*z) || p.every(([,,v])=>v>=2*z+2) ||
        p.every(([u])=>u<=2*last-2) || p.every(([u])=>u>=2*last+2),
        'rock in row '+z+' at '+last);
    }
  }
  assert.ok(parts.some(({p})=>p.every(([x,y,z])=>x>128 && z>140 && z<155 && y>10)));
});

function gallery(id,samples) {
  const quads=samples.map(c=>({c,solid:true,atlas:0,uv:[[0,0],[0,32],[32,32],[32,0]]}));
  hallsOfChaos(id,{map:{}},quads,picture,q=>q);
  return quads.slice(samples.length);
}

test('265 the two longitudinal rails are drawn once across all three frames',()=>{
  const parts=gallery(265,[[35,1,18],[37,8,9],[37,0,15]]);
  for (const x of [35.68,38.32]) {
    const sides=parts.filter(({p})=>p.every(([u])=>Math.abs(u-x)<.08) &&
      p.some(([,,z])=>z<65.5) && p.some(([,,z])=>z>73.5));
    assert.equal(sides.length,4);
  }
});

test('269 four lamp stems meet the sloped rails between the three rafters',()=>{
  const parts=gallery(269,[[46,3,35],[27,0,41],[43,8,31]]);
  for (const side of [-1,1]) for (const z of [66.9,70.8]) {
    const x=37+side*2.55;
    const stem=parts.filter(({p})=>p.every(([u,,v])=>Math.abs(u-x)<.03 && Math.abs(v-z)<.03)
      && p.some(([,h])=>Math.abs(h-3.54)<.001));
    const top=Math.max(...stem.flatMap(({p})=>p.map(([,h])=>h)));
    const rail=parts.find(({p})=>p.every(([u])=>Math.abs(u-x)<.12) &&
      p.some(([,,v])=>v<z-1) && p.some(([,,v])=>v>z+1) &&
      p.some(([,h])=>h>top) && p.some(([,h])=>h<top));
    assert.ok(rail,'no rail above '+[x,z]);
    assert.ok(top>4.5 && top<5.5);
  }
});

test('270 the five shrouds on either side reach the inner wall of the wreck',()=>{
  const parts=gallery(270,[[37,0,15],[35,8,57],[34,1,15]]);
  for (const side of [-1,1]) for (let k=0;k<5;k++) {
    const z=69.4+k*1.42;
    const tips=parts.filter(({p})=>p.every(([x,h,v])=>side*(x-37)>4.8 &&
      Math.abs(h-1.1)<.06 && Math.abs(v-z)<.06));
    assert.equal(tips.length,1);
    assert.ok(tips[0].p.every(([x])=>side*(x-37)>=5));
  }
});
