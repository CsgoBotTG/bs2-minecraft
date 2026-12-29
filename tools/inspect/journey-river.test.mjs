import test from 'node:test';
import assert from 'node:assert/strict';
import { coast } from '../lib/regions/tide/coast.mjs';
import { riverEdges } from '../lib/water.mjs';

const hidden = -2147483648;
function plankGrid(gaps) {
  return {
    w:60, h:45, map:{__id:108},
    tile(x,z,k) {
      if (!k) return 1544;
      if (k===1 || z<32 || z>34) return 0;
      return gaps && (x===8 && z===32 || x===32 && z===34) ? 876 : 875;
    },
    anyPassable(x,z) { return this.tile(x,z,2)===875; },
  };
}

function broken(grid) {
  const floor = c => ({c, atlas:0, n:[0,1,0], solid:true, uv:[[0,0],[0,32],[32,32],[32,0]]});
  const picture = (o,a,b,n,w,h,[l,t,r,d],atlas) => {
    const point = (s,v) => o.map((x,i)=>x+a[i]*s*w+b[i]*v*h);
    return {p:[point(-.5,1),point(-.5,0),point(.5,0),point(.5,1)],n,atlas,
      uv:[[l,t],[l,d],[r,d],[r,t]]};
  };
  const prepare = q => ({...q,c:[0,1,2].map(i=>q.p.reduce((s,p)=>s+p[i]/4,0))});
  return coast(108,grid,[floor([1,12,1]),floor([81,0,29])],picture,prepare).filter(q=>q.brokenDeck);
}

test('108 keeps all four broken ends on deck blocks without filling either hole',()=>{
  const grid=plankGrid(true), ends=broken(grid);
  assert.equal(ends.length,24);
  const tops=Array(grid.w*grid.h).fill(hidden);
  for (const x of [8,32]) tops[x+33*grid.w]=-1;
  const before=tops.slice();
  const free=[{uv:ends[0].uv}];
  riverEdges({grid,parKind:'water',OPEN_LEVEL:-.45},[],free,tops,ends);
  assert.deepEqual(tops,before);
  assert.equal(free.length,ends.length);
  for (const q of ends.slice(1)) {
    const f=free.find(f=>f.uv===q.uv);
    assert.ok(f && !f.solid);
    assert.equal(f.o[1],-1);
    assert.equal(f.o[2],q.brokenDeck[0]===8 ? 66 : 67);
    for (let i=0;i<4;i++) for (let k=0;k<3;k++)
      assert.ok(Math.abs(f.o[k]+f.p[i][k]-q.p[i][k])<1e-6);
  }
  assert.deepEqual(broken(plankGrid(false)),[]);
});

test('broken ends need both a solid anchor and an open water mask on 108',()=>{
  const grid=plankGrid(true), ends=broken(grid);
  const tops=Array(grid.w*grid.h).fill(hidden);
  tops[8+33*grid.w]=-1;
  tops[8+32*grid.w]=0;
  const collect=()=>{
    const free=[];
    riverEdges({grid,parKind:'water',OPEN_LEVEL:-.45},[],free,tops,ends);
    return free;
  };
  assert.deepEqual(collect(),[]);
  tops[8+32*grid.w]=hidden;
  const north=collect();
  assert.equal(north.length,12);
  assert.ok(north.every(q=>q.o[2]===66));
  grid.map.__id=31;
  assert.deepEqual(collect(),[]);
});
