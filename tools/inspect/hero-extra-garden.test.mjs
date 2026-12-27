import assert from 'node:assert/strict';
import { test } from 'node:test';
import { extraRole, regionFor } from '../lib/regions/index.mjs';
import { extra } from '../lib/regions/hero/extra.mjs';

function picture(base,right,up,n,w,h,uv,atlas) {
  const corner = (s,t) => base.map((v,i) => v+s*w*right[i]+t*h*up[i]);
  return {p:[corner(-.5,1),corner(-.5,0),corner(.5,0),corner(.5,1)],solid:false,n,uv,atlas};
}
const surface = c => ({c,solid:true,atlas:0,uv:[[48,48],[48,80],[80,80],[80,48]]});
function decorate(id, grid, source) {
  const result = regionFor(id)(id,grid,[...source],picture,q=>q);
  assert.deepEqual(result.filter(q => !q.detail),source);
  const detail = result.filter(q => q.detail);
  for (const q of detail) {
    assert.ok(q.decal && !q.solid && q.p.flat().every(Number.isFinite));
    assert.ok(q.uv.flat().every(v => v>=48 && v<=80));
  }
  return detail;
}

test('hero extras leave unrelated event maps and other regions alone', () => {
  const original = [surface([1,1,1])];
  for (const id of [304,310,312,313,314,316,317,318,319,320,321,322,323,324,348,358]) {
    assert.equal(extraRole(id),'hero');
    assert.equal(regionFor(id),extra);
  }
  for (const id of [107,202,305,311,315,345,351,363,387,397])
    assert.equal(extra(id,{},original),original);
});

test('312 keeps both lanes clear and marks exactly the four underfoot events', () => {
  const grid = {w:60,h:50,map:{tileset_id:123},
    tile:(x,z,layer) => layer===2 && z===15 ? 577 : 1552,
    anyPassable:(x,z) => z!==15 || x===23 || x===24};
  const source = [[77,0,21],[77,3,20],[45,5,20],[75,1,20]].map(surface);
  const detail = decorate(312,grid,source);
  const centres = new Set();
  for (const q of detail) for (const [x,y,z] of q.p) {
    if (z>40) {
      assert.ok(y>=0 && y<.08);
      const u = x<48 ? 45 : 51, v = z<49 ? 47 : 51;
      assert.ok(Math.hypot(x-u,z-v)<1);
      centres.add([u,v].join());
    } else {
      assert.ok(z>=19.95 && (x<=46 || x>=50 || y>6));
    }
  }
  assert.deepEqual(centres,new Set(['45,47','51,47','45,51','51,51']));
  assert.ok(detail.some(q=>q.p.some(([,y])=>y>9)));
  assert.deepEqual(decorate(312,grid,source.slice(1)),[]);
  assert.deepEqual(decorate(312,{...grid,anyPassable:()=>true},source),[]);
});

for (const [id,x,z,landings] of [[319,73,18,2],[321,51,20,1]]) {
  test(id+' leaves the lift face and all three tiles at each landing open', () => {
    const grid = {w:75,h:25,map:{tileset_id:123},
      tile:(a,b) => b===z/2-1 ? (a===(x-1)/2 ? 945 : 944) : b===7 ? 21 : 5,
      anyPassable:(a,b) => b===z/2};
    const source = [1,3,5].map(h => surface([x,h,z]));
    const detail = decorate(id,grid,source);
    assert.equal(detail.filter(q=>q.lit).length,landings*3);
    for (const q of detail) for (const [a,h,b] of q.p)
      assert.ok(a<40 ? h>4 : (Math.abs(x-a)>=1 || h>=4) && b<z+.55);
    assert.deepEqual(decorate(id,{...grid,tile:()=>0},source),[]);
    assert.deepEqual(decorate(id,grid,source.slice(1)),[]);
  });
}

test('snow gate stays behind the door and leaves both empty SEN pages clear', () => {
  const grid={w:35,h:50,map:{tileset_id:54},tile:()=>649,anyPassable:(x,y)=>y>=6};
  const source=[[13,3,44],[27,0,13],[3,12,1]].map(surface);
  const detail=decorate(304,grid,source);
  assert.ok(detail.some(q=>q.lit));
  for (const q of detail) for (const [x,y,z] of q.p)
    assert.ok(y>5 || z<13 || x<26 || x>44);
  assert.deepEqual(decorate(304,{...grid,anyPassable:()=>true},source),[]);
});

test('overhead rails clear the chase and the extractor stays on the far wall', () => {
  for (const [id,w,h,tile,anchors] of [
    [313,90,40,1567,[[6,3,1],[6,1,3],[34,3,3],[132,3,7]]],
    [314,23,20,1550,[[15,6,7],[15,1,14],[17,0,17]]],
  ]) {
    const grid={w,h,map:{tileset_id:123},tile:()=>tile};
    const source=anchors.map(surface);
    const detail=decorate(id,grid,source);
    assert.ok(detail.some(q=>q.lit));
    for (const q of detail) for (const [,y,z] of q.p)
      assert.ok(id===313 ? y>-.25 : y>4 || z>21.6);
    assert.deepEqual(decorate(id,grid,source.slice(1)),[]);
  }
});

test('ward wings sample local materials and keep decoration off the floor', () => {
  for (const [id,w,h,set,anchors] of [
    [310,28,25,123,[[13,1,12],[13,0,13],[13,6,7]]],
    [316,75,25,123,[[14,3,13],[13,0,19],[15,3,10]]],
    [317,21,22,123,[[19,0,19],[16,1,21],[17,6,13]]],
    [318,70,20,123,[[13,3,12],[41,6,15],[27,5,12]]],
    [319,75,25,123,[[23,3,8],[23,5,8],[23,1,8]]],
    [320,70,40,33,[[15,10,3],[15,0,13],[78,3,3]]],
    [321,75,25,123,[[21,1,16],[23,0,17],[21,3,8]]],
    [322,30,40,123,[[44,3,7],[33,1,4],[33,3,4]]],
    [323,20,20,51,[[19,0,19],[5,6,7],[5,5,4]]],
    [324,28,30,123,[[27,3,4],[37,0,13],[27,0,15]]],
    [358,23,25,123,[[22,3,31],[12,5,7],[12,1,11]]],
  ]) {
    const grid={w,h,map:{tileset_id:set},tile:()=>0},source=anchors.map(surface);
    const detail=decorate(id,grid,source);
    assert.ok(detail.length>0,id);
    for (const q of detail) for (const [x,y,z] of q.p) {
      assert.ok(x>=0 && x<=w*2 && z>=0 && z<=h*2,id);
      if (id===317) assert.ok(Math.abs(x-21)>4.5 || y>5,id);
      else assert.ok(y>1.5,id);
    }
    assert.deepEqual(decorate(id,grid,source.slice(1)),[]);
    assert.deepEqual(decorate(id,{...grid,w:w+1},source),[]);
  }
});

test('312 side galleries clear the water and both entrances', () => {
  const grid={w:60,h:50,map:{tileset_id:123},
    tile:(x,z,layer)=>!layer ? 1552 : z===15 ? 577 : 584,
    anyPassable:(x,z)=>z===15 ? x===23||x===24 : ![13,35].includes(x) || z>=24 && z<=26};
  const source=[[77,0,21],[77,3,20],[45,5,20],[75,1,20]].map(surface);
  const wings=decorate(312,grid,source).filter(q=>q.p.some(([x])=>x<37 || x>61));
  assert.ok(wings.some(q=>q.lit));
  for (const q of wings) for (const [x,y,z] of q.p) {
    assert.ok(Math.abs(Math.abs(x-49)-22)<1.5);
    assert.ok(y>3.8 && (z<=48 || z>=54 || y>7));
  }
});

test('312 pool reflects the galleries only on water, with an unlit rim below the lamps',()=>{
  const grid={w:60,h:50,map:{tileset_id:123},
    tile(x,z,layer) {
      if (layer) return z===15 ? 577 : 0;
      if (x>=22 && x<=25 && z>=22 && z<=26) return z===22 ? 2748 : z===26 ? 2740 : 1552;
      return x===17 ? 1552 : 2720;
    },
    anyPassable:(x,z)=>z!==15 || x===23 || x===24};
  const source=[[77,0,21],[77,3,20],[45,5,20],[75,1,20]].map(surface);
  const floor=decorate(312,grid,source).filter(q=>q.p.every(([,y])=>y>0 && y<=.025));
  const banks=new Set();
  for (const q of floor) {
    assert.ok(!q.lit);
    for (const [x,y,z] of q.p) {
      if (y===.016) {
        assert.equal(grid.tile(Math.floor(x/2),Math.floor(z/2),0),2720);
        banks.add(Math.sign(x-48));
      } else assert.ok(Math.abs(x-48)<=4 && Math.abs(z-49)<=3);
    }
  }
  assert.deepEqual(banks,new Set([-1,1]));
});
