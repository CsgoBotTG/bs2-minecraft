import { test } from 'node:test';
import assert from 'node:assert/strict';
import { duchess } from '../lib/regions/crown/duchess.mjs';

function picture(b,r,u,n,w,h,uv,atlas) {
  const corner=(s,t)=>b.map((v,i)=>v+r[i]*s*w+u[i]*t*h);
  return {p:[corner(-.5,1),corner(-.5,0),corner(.5,0),corner(.5,1)],n,uv,atlas};
}
function scene(id,i,j,tile,passable=false) {
  const grid={
    w:id===38?80:90, h:id===38?41:40, map:{tileset_id:38},
    anyPassable:(x,y)=>x!==i || y!==j || passable,
    tile:(x,y,k)=>x===i && y===j ? [2936,0,tile][k] : 0,
  };
  return quads=>duchess(id,grid,quads,picture,q=>q);
}

for (const [id,i,j,sources] of [[38,60,37,[[34,1,5],[143,0,1],[129,0,27]]],[71,18,37,[[7,0,1],[9,0,1]]]]) {
  test('road verge '+id+' keeps all low wood inside the blocked tile',()=>{
    const terrain=sources.map((c,k)=>({c,atlas:0,solid:true,uv:[[48*k,0]]}));
    if (id===38) terrain.push({c:[73,0,9],solid:true,atlas:1,uv:[[144,0]]});
    const trees=scene(id,i,j,0)([...terrain]).slice(terrain.length);
    assert.ok(trees.length);
    if (id===38) {
      // Both leaf layers must come from the clearing, never the black rim.
      const leaves=trees.filter(q=>q.p.every(([,y])=>y>4) && Array.isArray(q.uv[0]));
      assert.ok(leaves.some(q=>q.uv[0][0]===52));
      assert.ok(leaves.some(q=>q.uv[0][0]===100));
    }
    const points=trees.flatMap(q=>q.p);
    assert.ok(points.some(([,y])=>y<=1));
    assert.ok(points.some(([x,y])=>y>4 && Math.abs(x-2*i-1)>2));
    for (const [x,y,z] of points) if (y<3.2) {
      assert.equal(Math.floor(x/2),i);
      assert.equal(Math.floor(z/2),j);
    }
    assert.ok(trees.every(q=>q.detail && !q.solid && q.atlas===0));
    assert.deepEqual(scene(id,i,j,0,true)([...terrain]),terrain);
    assert.deepEqual(scene(id,i,j,777)([...terrain]),terrain);
  });
}

test('all fourteen 38 verge sites retain rooted trunks and crowns with animated ground present',()=>{
  const sites=[[60,37,2936],[64,35,2946],[68,32,2946],[60,28,2950],
    [74,26,2952],[64,21,2936],[63,16,2948],[76,15,2928],[74,8,2928],
    [67,3,2940],[52,15,2952],[35,23,2936],[28,27,2940],[21,22,2952]];
  const at=(x,z)=>sites.find(([i,j])=>i===x && j===z);
  const grid={w:80,h:41,map:{tileset_id:38},anyPassable:(x,z)=>!at(x,z),
    tile:(x,z,k)=>k===0 ? at(x,z)?.[2] ?? 0 : 0};
  const terrain=[[73,0,9],[143,0,1],[129,0,27],[34,1,5]].map((c,k)=>
    ({c,atlas:k===0 ? 1 : 0,solid:true,uv:[[48*k,0]]}));
  const trees=duchess(38,grid,[...terrain],picture,q=>q).slice(terrain.length);
  for (const [i,j] of sites) {
    const near=([x,,z])=>Math.hypot(x-2*i-1,z-2*j-1);
    assert.ok(trees.some(q=>q.p.every(p=>near(p)<1) && q.p.some(p=>p[1]<1)));
    assert.ok(trees.some(q=>q.p.every(p=>p[1]>5 && near(p)<4) && q.p.some(p=>near(p)>3)));
  }
});

for (const [tile,y] of [[701,1.7],[955,.9375],[838,.9375],[972,1]]) {
  test('spores '+tile+' require a matching static cross and preserve other layers',()=>{
    const apply=scene(38,19,6,tile);
    const front={c:[39,y,13],n:[0,0,1],atlas:0,uv:[[21,39]]};
    const side={...front,n:[1,0,0]};
    const keep=[{...side,atlas:1},{...side,solid:true},{...side,uv:[[21,41]]}];
    assert.deepEqual(apply([front,...keep]),[front,...keep]);
    const result=apply([front,side,...keep]);
    assert.deepEqual(result.filter(q=>!q.detail),keep);
    const points=result.filter(q=>q.detail).flatMap(q=>q.p);
    assert.ok(points.length);
    const bottom=Math.min(...points.map(p=>p[1]));
    assert.ok(bottom<=Math.round(y-1) && bottom>Math.round(y-1)-.06);
    assert.ok(points.every(([x,,z])=>38<x && x<40 && 12<z && z<14));
  });
}
