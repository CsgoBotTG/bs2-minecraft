import { test } from 'node:test';
import assert from 'node:assert/strict';
import { finishArt } from '../lib/art/index.mjs';

const actors=[[4,57,13],[6,48,15],[7,47,15],[10,38,14],[14,29,15],[15,25,16]];
const grid={
  w:60,h:20,map:{tileset_id:100,events:new Map(actors.map(([id,x,y])=>[id,
    {x,y,pages:[{move_type:0,graphic:{direction:8}}]}]))},
  tile:(x,z)=>z===8 ? x===6 ? 1585 : 1663 : z===16 ? 1663 : 1601,
  anyPassable:()=>false,
};
const rock=[[13,-1,18],[14,-3,17]].map(c=>({c,atlas:0,solid:true,uv:[[0,0],[0,32],[32,32],[32,0]]}));

test('389 keeps all six south watchers grounded without adding jump targets',()=>{
  const scene=finishArt(389,grid,[...rock],null,q=>q);
  const added=scene.slice(rock.length);
  assert.ok(added.every(q=>q.detail && q.decal && !q.solid && q.p.every(([,y,z])=>z>25 && y<=0 && y>=-14)));
  for (const [,x,y] of actors) assert.ok(added.some(q=>q.p.some(([u,h,v])=>u===2*x+1 && v===2*y+1 && h===0)));
});

test('389 skips changed positions, missing material and open southern cells',()=>{
  for (const g of [{...grid,map:{...grid.map,events:new Map()}},{...grid,anyPassable:()=>true}]) {
    assert.deepEqual(finishArt(389,g,[...rock],null,q=>q),rock);
  }
  assert.deepEqual(finishArt(389,grid,[rock[0]],null,q=>q),[rock[0]]);
});
