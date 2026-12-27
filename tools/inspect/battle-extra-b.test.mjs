import assert from 'node:assert/strict';
import { test } from 'node:test';
import { roomsB } from '../lib/regions/battle/rooms-b.mjs';

// Match the voxelizer's plane intersection at the two block centres per tile.
// Interpolating the corners directly would hide the rounding bug at z=42.5.
function stairHeights(quads) {
  return quads.filter(q=>q.ramp).flatMap(q=>{
    const y=q.p[0][1], n=1/Math.sqrt(2);
    return [.5,1.5].map(d=>Math.round((y*n-d*n)/n));
  });
}

test('282 has six single steps from the courtyard to the lever gallery', () => {
  const grid={tile:(x,z,i)=>x===9 && z>=20 && z<=22 && i===2 ? 236 : 0};
  const flight=[6,4,2].map(y=>{
    const z=46-y;
    return { c:[19,y-1,z+1], ramp:true, solid:true, n:[0,1,0],
      p:[[18,y,z],[18,y-2,z+2],[20,y-2,z+2],[20,y,z]] };
  });
  const other={...flight[0],c:[17,5,41]};
  assert.deepEqual(stairHeights(flight),[6,5,3,3,2,1]);
  const original=structuredClone(flight);
  const result=roomsB(282,grid,[...flight,other],null,q=>q);
  assert.deepEqual(stairHeights(result.filter(q=>q!==other)),[6,5,4,3,2,1]);
  assert.ok(result.includes(other));
  assert.deepEqual(original,flight);
});

test('central rooms leave the adjoining assignments alone', () => {
  const source=[];
  for (const id of [229,237,248,252,260,277,279,281,283])
    assert.equal(roomsB(id,null,source),source);
});

function picture(base,right,up,n,w,h,[l,t,r,b],atlas) {
  const at=(u,v)=>base.map((a,i)=>a+u*w*right[i]+v*h*up[i]);
  return {p:[at(-.5,1),at(-.5,0),at(.5,0),at(.5,1)],n,atlas,solid:false,
    uv:[[l,t],[l,b],[r,b],[r,t]]};
}

function floor(x,z) {
  return {c:[x,0,z],solid:true,atlas:0,uv:[[8,8],[8,40],[40,40],[40,8]]};
}

function scenery(id,grid,sources) {
  const result=roomsB(id,grid,[...sources],picture,q=>q);
  for (const q of sources) assert.ok(result.includes(q));
  const added=result.slice(sources.length);
  assert.ok(added.every(q=>q.detail && q.decal && !q.solid));
  for (const q of added) for (const [u,v] of q.uv)
    assert.ok(u>=8 && u<=40 && v>=8 && v<=40);
  return added;
}

test('278 marks the lever side without covering either moving door sprite', () => {
  const grid={tile:(x,z)=>z===22 ? 3200 : 3316};
  const input=[floor(29,35),floor(29,47),floor(29,45)];
  const added=scenery(278,grid,input);
  assert.ok(added.some(q=>q.p.every(([x,y])=>x>30 && y<.04)));
  assert.ok(added.every(q=>q.p.every(([x,y,z])=>Math.hypot(x-31,z-45)>1.5 &&
    (x<=30.07 || y<.04))));
  for (const q of added) assert.ok(q.p.every(([, ,z])=>z>44.04) ||
    q.p.every(([,y])=>y>4.25) || q.p.every(([,y])=>y<.04));
  assert.deepEqual(scenery(278,grid,input.slice(1)),[]);
});

test('254 marks the four actions at spawn and the outlying jumps, leaving water intact', () => {
  const source=[floor(27,19)];
  const grid={tile:(x,z)=>z===26 || z===11 && x!==25 ? 2080 : 2081};
  const added=scenery(254,grid,source);
  const cells=new Set();
  for (const q of added) {
    assert.ok(q.lit && q.both);
    for (const [x,y,z] of q.p) {
      assert.ok(y>.18 && y<.7);
      cells.add([Math.floor(x/2),Math.floor(z/2)].join(','));
    }
  }
  assert.deepEqual(cells,new Set(['25,11','25,13','16,21','16,23','16,25','17,26','19,26',
    '16,11','14,11','12,11','10,11','13,12','13,10','13,8']));
  assert.deepEqual(scenery(254,{tile:()=>0},source),[]);
});

test('257 keeps the single southern approach clear below its lintel', () => {
  const input=[floor(51,41),floor(49,43)];
  const grid={tile:x=>x===25 ? 3002 : 6473};
  const added=scenery(257,grid,input);
  assert.ok(added.length>0);
  assert.ok(added.every(q=>q.p.every(([x,y,z])=>x>=50 && x<=52 && z>40 && z<41 && y>4.25)));
  assert.deepEqual(scenery(257,grid,input.slice(1)),[]);
});

test('278 spans both end walls, keeps the overhead view open and reserves the lever', () => {
  const input=[{...floor(17,25),c:[17,4,25]},floor(19,33),floor(29,35),floor(29,47),floor(29,45)];
  const grid={w:30,h:30,tile:(x,z)=>z===22 ? 3200 : 3316};
  const result=scenery(278,grid,input);
  for (const z of [30,48]) {
    assert.ok(result.some(q=>q.lit && q.p.every(([,y,v])=>y>4 && Math.abs(z-v)<1)));
    assert.ok(result.some(q=>q.p.every(([,y,v])=>y>10 && Math.abs(z-v)<1)));
  }
  assert.ok(result.some(q=>q.n[1]<-.5 && !q.both && q.p.every(([,y])=>y>13)));
  for (const q of result) {
    const [[x0,x1],[y0],[z0,z1]]=[0,1,2].map(i=>{
      const a=q.p.map(p=>p[i]);
      return [Math.min(...a),Math.max(...a)];
    });
    if (y0<10) assert.ok(Math.hypot(Math.max(x0-31,31-x1,0),Math.max(z0-45,45-z1,0))>1.5);
  }
});

test('238 keeps the ice sheet intact and bounds the distant cliffs', () => {
  const source=[{...floor(14,47),c:[14,3,47]},floor(31,3)];
  const grid={w:30,h:30};
  const added=scenery(238,grid,source);
  assert.ok(added.some(q=>q.p.every(([,y])=>y>=5)));
  assert.ok(added.some(q=>q.lit));
  for (const q of added) for (const [x,y,z] of q.p) {
    assert.ok(x>=0 && x<60 && z>=0 && z<60 && Number.isFinite(y));
  }
  assert.deepEqual(scenery(238,grid,source.slice(1)),[]);
});

test('233 uses the wall above a dead-end chest, never a replacement for the live event', () => {
  const input=[{...floor(28,81),c:[28,1,81]},floor(21,41),{...floor(19,96),c:[19,3,96],n:[0,0,1]}];
  const site={name:'宝箱Ａ',x:9,y:48};
  const run=events=>scenery(233,{w:30,h:70,map:{events}},input);
  const base=run([]), decorated=run([site]);
  assert.ok(decorated.length>base.length);
  const alcove=decorated.slice(0,decorated.length-base.length);
  assert.ok(alcove.some(q=>q.lit));
  assert.ok(alcove.every(q=>q.p.every(([x,y,z])=>x>18 && x<20 && y>2 && z<96.5)));
  assert.equal(run([site,{name:'レバー',x:9,y:49}]).length,base.length);
});
