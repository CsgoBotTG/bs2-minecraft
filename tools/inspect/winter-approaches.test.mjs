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

test('336 igloo shelters e32 without covering the turn or steering through the back wall',()=>{
  const tiles={'34,199':324,'34,197':308,'50,0':905};
  const grid={w:100,h:500,map:{tileset_id:127,events:new Map([[32,{x:34,y:199}]])},
    tile:(x,y,l)=>l===0 ? 1537 : tiles[x+','+y] || 0,
    anyPassable:(x,y)=>!((x===33 || x===35) && y===199 || x===34 && y===197)};
  const faces=scenery(roads,336,grid,[[1,0,1],[1,0,7],[43,5,310],[1,3,2]]);
  assert.ok(faces.some(({p,n})=>n[2]===1 && p.every(([x,,z])=>x>=68 && x<=70 && z===396) &&
    p.some(([,y])=>y===0) && p.some(([,y])=>y>4)));
  const prints=new Set();
  for (const {p} of faces) {
    if (p.every(([,y])=>y===.018)) {
      for (const [x,,z] of p) prints.add([Math.floor(x/2),Math.floor(z/2)].join(','));
    } else for (const [x,y,z] of p)
      assert.ok(x<=68 || x>=70 || y>2.5 || z<=396 || z>=400);
  }
  assert.ok(prints.has('36,202') && prints.has('37,197') && prints.has('34,194'));
  assert.ok(!prints.has('34,199') && !prints.has('34,200'));
});

test('356 rails sit on both 16-block stair cheeks without narrowing the ascent',()=>{
  const grid={w:80,h:25,map:{tileset_id:133},anyPassable:()=>true,
    tile:(x,y,l)=>x===20 && y===7 && l===0 ? 6472 : 0};
  const faces=scenery(palace,356,grid,[[37,15,6],[67,12,3],[139,6,19],[51,4,15],[57,7,23]]);
  for (const x of [36.8,47.2]) {
    const rail=faces.filter(({p})=>p.every(([a,,z])=>Math.abs(a-x)<.4 && z>=20 && z<=26));
    assert.ok(rail.some(({p})=>p.every(([,y])=>y>16.5) &&
      p.some(([,,z])=>z<21) && p.some(([,,z])=>z>25)));
    for (const z of [21,23,25])
      assert.ok(rail.some(({p})=>p.every(([,,b])=>Math.abs(b-z)<.3) &&
        p.some(([,y])=>y<=16) && p.some(([,y])=>y>17)));
    assert.ok(rail.every(({p})=>p.every(([a])=>a<38 || a>46)));
  }
});
