import { test } from 'node:test';
import assert from 'node:assert/strict';
import { roomsB } from '../lib/regions/battle/rooms-b.mjs';
import { atmosphereB } from '../lib/regions/battle/atmosphere-b.mjs';

function picture(base,right,up,n,w,h,[l,t,r,b],atlas) {
  const at=(u,v)=>base.map((c,i)=>c+right[i]*u*w+up[i]*v*h);
  return {p:[at(-.5,1),at(-.5,0),at(.5,0),at(.5,1)],n,atlas,solid:false,
    uv:[[l,t],[l,b],[r,b],[r,t]]};
}

function details(id,w,h,stone,trim) {
  const surfaces=[stone,trim].map(c=>({c,solid:true,atlas:0,uv:[[0,0],[0,32],[32,32],[32,0]]}));
  atmosphereB(id,{w,h},surfaces,picture,q=>q);
  const added=surfaces.slice(2);
  assert.ok(added.length);
  for (const q of added) {
    assert.ok(!q.solid && q.detail && q.decal);
    assert.ok(q.p.flat().every(Number.isFinite));
  }
  return added;
}

// Follow actual face bounds up from a roof. A floating lantern or an arch
// starting a fraction of a block above a capital must break the chain.
function supported(quads,x,z,roof,top,r=.45) {
  const intervals=[];
  for (const {p} of quads) {
    if (!p.every(([u,,v])=>Math.abs(u-x)<=r && Math.abs(v-z)<=r)) continue;
    const heights=p.map(v=>v[1]);
    intervals.push([Math.min(...heights),Math.max(...heights)]);
  }
  let y=roof;
  for (const [lo,hi] of intervals.sort((a,b)=>a[0]-b[0])) {
    if (lo>y+1e-6) break;
    y=Math.max(y,hi);
  }
  assert.ok(y>=top,`support at ${x},${z} stops at ${y}, expected ${top}`);
}

test('282 gallery window and both stair lights meet their supporting masonry',()=>{
  const q=details(282,31,37,[7,1,10],[23,0,13]);
  for (const x of [17,21]) supported(q,x,40.9,7,10.8,.56);
  supported(q,31,30,10,14.7,2.4);
  for (const x of [17,45]) supported(q,x,23,15,17.18,.43);
  assert.ok(q.every(({p})=>p.every(([x,y,z])=>z<40 || z>46 || x<=18 || x>=20 || y>9)));
});

test('street and furnace arches rise from two existing roof courses',()=>{
  const street=details(235,42,38,[57,12,21],[19,0,13]);
  supported(street,17,15,6,8.8,.8);
  supported(street,17,31,4,8.8,.8);
  const kiln=details(258,35,40,[65,4,19],[11,0,11]);
  for (const x of [19,45]) supported(kiln,x,37,4,9.3,.85);
  const town=details(256,92,35,[33,6,7],[35,0,17]);
  supported(town,107,27,6,10,.8);
});

test('clock gallery keeps the south wheels on axle stands and the vaults on ledges',()=>{
  const q=details(251,34,38,[17,1,18],[43,0,45]);
  for (const x of [19,37]) supported(q,x,35,8,10,.65);
  for (const x of [17,35]) supported(q,x,51,4,10,.65);
  supported(q,32.16,60.5,4,9.47);
  supported(q,47.34,63.69,4,8.74);
});

test('river and marsh sails share every seam and attach to the yard on both axes',()=>{
  for (const [id,w,h,stone,trim,count] of [
    [245,30,35,[17,3,8],[35,4,33],6],
    [250,45,55,[53,0,83],[59,0,89],10],
  ]) {
    const quads=details(id,w,h,stone,trim);
    const cloth=quads.filter(({p,both})=>both && Math.abs(p[0][1]-p[1][1]-1.31)<1e-6);
    assert.equal(cloth.length,count*8);
    for (let i=0;i<cloth.length;i+=4) {
      const [a,,,b]=cloth[i].p;
      assert.ok(quads.some(({p,both})=>!both && [a,b].every(v=>v.every((c,d)=>
        c>=Math.min(...p.map(u=>u[d]))-.2 && c<=Math.max(...p.map(u=>u[d]))+.2))));
      for (let j=i+1;j<i+4;j++) {
        const [left,,,right]=cloth[j].p;
        assert.deepEqual([left,right],cloth[j-1].p.slice(1,3));
      }
    }
  }
});

test('the catacomb rib and the orrery hub meet solid supports above the passage',()=>{
  const crypt=details(233,30,70,[28,1,81],[21,0,41]);
  for (const x of [27.34,30.66]) supported(crypt,x,77,4,7.57,.48);
  const hall=details(247,35,33,[51,0,29],[33,0,15]);
  const reaches=(axis,a,b)=>hall.some(({p})=>p.every(([x,y,z])=>
    Math.abs(x-35)<2.2 && Math.abs(y-8.19)<.3 && Math.abs(z-16.5)<.8) &&
    Math.min(...p.map(v=>v[axis]))<=a && Math.max(...p.map(v=>v[axis]))>=b);
  assert.ok(reaches(0,33,37) && reaches(2,15.94,17));
});

test('the south mushroom and northeast tree start on the bank, clear of the lane',()=>{
  const bank=details(231,38,30,[7,4,1],[73,4,3]);
  supported(bank,45,57,4,9,.86);
  supported(bank,73,20,8,12,.86);
  const grove=details(253,23,30,[44,3,15],[11,0,13]);
  assert.ok(grove.some(({p})=>p.every(([x,,z])=>Math.abs(x-43)<1 && Math.abs(z-11)<2)
    && p.some(([,y])=>y<=8) && p.some(([,y])=>y>=11)));
});


function fittings(id,tile,samples) {
  const quads=samples.map(c=>({c,solid:true,atlas:0,uv:[[0,0],[0,32],[32,32],[32,0]]}));
  return roomsB(id,{tile},quads,picture,q=>q).slice(samples.length);
}

test('254 marks the banks on both jump axes and keeps the centre above water open',()=>{
  const tile=(x,z)=>x===13 && z===12 ? 2081 : x===14 && z===11 ? 2080 : 0;
  const reeds=fittings(254,tile,[[27,0,19],[21,0,9]]).filter(q=>!q.lit);
  assert.equal(reeds.length,24);
  const corners=new Set();
  for (const q of reeds) {
    assert.ok(q.detail && q.decal && q.both && !q.solid);
    assert.equal(Math.min(...q.p.map(p=>p[1])),0);
    for (const [x,y,z] of q.p) {
      const east=x>28, u=east ? x-29 : z-25, v=east ? z-23 : x-27;
      assert.ok(Math.abs(u)>.8 && Math.abs(u)<1 && Math.abs(v)>.59 && Math.abs(v)<1 && y<.5);
      corners.add([east,Math.sign(u),Math.sign(v)].join());
    }
  }
  assert.equal(corners.size,8);
});

test('282 lines both cheeks down to the ramp with a visible first riser',()=>{
  const tile=(x,z,i)=>x===9 && z>=20 && z<=22 && i===2 ? 236 : 0;
  const q=fittings(282,tile,[[7,1,10],[23,0,13]]);
  assert.ok(q.every(f=>f.detail && f.decal && !f.solid));
  assert.ok(q.some(f=>f.n[2]===1 && f.p.every(([,y,z])=>z>46 && z<46.04 && y<=1)));
  for (const sign of [-1,1]) for (let z=40.5;z<46;z++) {
    const covers=(p,i,v)=>Math.min(...p.map(a=>a[i]))<=v && Math.max(...p.map(a=>a[i]))>=v;
    assert.ok(q.some(f=>f.n[0]===-sign && f.p.every(([x])=>(x-19)*sign>.96) &&
      covers(f.p,2,z) && covers(f.p,1,46-z)));
  }
});
