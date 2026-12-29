import assert from 'node:assert/strict';
import test from 'node:test';
import { foundry } from '../lib/regions/hero/garden.mjs';
import { descent } from '../lib/regions/hero/descent.mjs';

const materials = centres => centres.map(c => ({c,solid:true,atlas:0,uv:[[0,0],[32,32]]}));
function picture(base,right,up,n,w,h,uv,atlas) {
  const corner=(s,t)=>base.map((v,i)=>v+s*w*right[i]+t*h*up[i]);
  return {p:[corner(-.5,1),corner(-.5,0),corner(.5,0),corner(.5,1)],solid:false,n,uv,atlas};
}

test('313 leaves the moving shelter leaf and all three exit approaches free',()=>{
  const tiles = new Map([['57,4,0',6616],['56,5,2',718],['58,5,2',718],
    ['80,31,2',598],['84,31,2',599]]);
  for (let x=81;x<=83;x++) {
    tiles.set([x,31,2].join(),x-61);
    tiles.set([x,28,2].join(),x-77);
  }
  const grid={w:90,h:40,map:{tileset_id:123},
    tile:(x,z,l)=>tiles.get([x,z,l].join()) ?? (l ? 0 : 1567),
    anyPassable:(x,z)=>z!==5 || x===57};
  const source=materials([[6,3,1],[6,1,3],[34,3,3],[132,3,7]]);
  const run=()=>foundry(grid,[...source],picture,q=>q);
  const dressed=run();
  tiles.delete('80,31,2');
  const door=run();
  tiles.delete('56,5,2');
  const rails=run();
  assert.ok(dressed.length>door.length && door.length>rails.length);
  for (const q of dressed.slice(rails.length)) {
    assert.ok(q.detail && !q.solid && !q.lit);
    for (const [x,y,z] of q.p) {
      if (z<11) assert.ok(x<114 || x>116 || y>0);
      else assert.ok((x<162.2 || x>167.8) && z>=56 && z<64.25);
    }
  }
  // At each even z the block wall ends at the height of the uphill
  // edge. Its lower edge must be covered all the way to the ramp.
  for (const side of [-1,1]) for (let i=0;i<4;i++) {
    const z=56+2*i, wall=165+3*side;
    const plate=dressed.slice(door.length).find(q=>q.n[0]===-side &&
      q.p.every(([x,,v])=>(wall-x)*side>0 && (wall-x)*side<.05 && v>=z && v<=z+2));
    assert.ok(plate);
    for (const v of [z,z+2]) {
      const heights=plate.p.filter(p=>p[2]===v).map(p=>p[1]);
      const ramp=(56-v)/2;
      assert.ok(Math.min(...heights)<=ramp && Math.max(...heights)>=ramp+.5);
    }
  }
  assert.deepEqual(dressed.slice(0,rails.length),rails);
});

test('328 ties every post to the deck face below foot level on both banks',()=>{
  const source=materials([[3,7,132],[47,8,95],[9,11,20]]);
  const grid={w:25,h:90,map:{tileset_id:123},tile:x=>14+x,anyPassable:x=>x>=10 && x<=12};
  const detail=descent(328,grid,[...source],picture,q=>q).filter(q=>q.detail);
  for (const side of [-1,1]) {
    const beyond=x=>(x-23)*side-3;
    for (let z=75;z<=131;z+=8) for (const y of [-.36,-3.22]) {
      const bracket=detail.find(q=>q.p.every(([,h,b])=>Math.abs(h-y)<.2 && Math.abs(b-z)<.28) &&
        q.p.some(([x])=>beyond(x)<0) && q.p.some(([x])=>beyond(x)>.42));
      assert.ok(bracket && !bracket.solid);
    }
    for (const q of detail) for (const [x,y] of q.p)
      if (Math.abs(x-23)<=3) assert.ok(y<0 && !q.solid);
  }
});
