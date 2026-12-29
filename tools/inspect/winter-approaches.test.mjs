import test from 'node:test';
import assert from 'node:assert/strict';
import { roads } from '../lib/regions/hero/roads.mjs';
import { palace } from '../lib/regions/crown/palace.mjs';

function scenery(draw,id,grid,swatches) {
  const sources=swatches.map(c=>({c,solid:true,atlas:0,uv:[[0,0]]}));
  function picture(base,right,up,n,w,h) {
    const point=(u,v)=>base.map((a,i)=>a+u*right[i]*w+v*up[i]*h);
    return {p:[point(-.5,1),point(-.5,0),point(.5,0),point(.5,1)],n,solid:false};
  }
  const out=draw(id,grid,sources.slice(),picture,q=>q);
  assert.deepEqual(out.filter(q=>q.solid),sources);
  return out.filter(q=>q.detail);
}

test('340 arch feet reach the ledge and clear the low shelf with pickup e38',()=>{
  const grid={w:120,h:110,map:{tileset_id:130},
    tile:(x,y,l)=>x===54 && y===9 && l===2 ? 342 : x===7 && y===101 && !l ? 2864 :
      x===47 && y===100 && l===2 ? 297 : 0,
    anyPassable:(x,y)=>x===55 && y===61 || x===47 && y===99};
  const faces=scenery(roads,340,grid,[[175,3,34],[112,7,21],[109,0,19]]);
  const points=faces.flatMap(q=>q.p);
  assert.ok(points.some(([x,y,z])=>x>94 && x<96 && y===0 && z>=200 && z<202));
  assert.ok(points.some(([x,y,z])=>x>=114 && y>5 && Math.abs(z-123)<1));
  assert.ok(points.every(([x,y,z])=>x<124 || x>126 || z<154 || z>156 || y>=6.5));
  assert.ok(points.every(([x,y,z])=>x<94 || x>96 || z<190 || z>=200 || y>=3));
});

test('353 both faces of the southern door lamps clear the wall at e55 and e56',()=>{
  const grid={w:60,h:110,map:{tileset_id:133},anyPassable:()=>true,
    tile:(x,y,l)=>x===23 && y===108 && l===2 ? 801 : 0};
  const faces=scenery(palace,353,grid,[[90,41,27],[95,34,33],[77,38,85],[99,8,13],[95,4,15]]);
  for (const [centre,wall,floor] of [[81,114,19],[37,104,21]]) {
    for (const s of [-1,1]) {
      const lamps=faces.filter(q=>q.lit && q.p.every(([x,y,z])=>
        Math.abs(x-centre-s*2)<.5 && y>floor && z>wall && z<wall+1));
      assert.equal(lamps.length,4,'all four glass panes in front of wall '+wall);
    }
    for (const {p} of faces)
      assert.ok(p.every(([x,y,z])=>Math.abs(x-centre)>=1 || z<wall-2 || z>wall+2 || y>=floor+2.2));
  }
});
