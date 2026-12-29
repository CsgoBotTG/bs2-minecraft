import test from 'node:test';
import assert from 'node:assert/strict';
import { foundry } from '../lib/regions/hero/garden.mjs';
import { interiors } from '../lib/regions/hero/ward.mjs';

function picture(base,right,up,n,w,h) {
  const corner=(s,t)=>base.map((v,i)=>v+s*w*right[i]+t*h*up[i]);
  return {p:[corner(-.5,1),corner(-.5,0),corner(.5,0),corner(.5,1)],solid:false,n};
}

function scene(id,w,h,anchors,tiles) {
  const grid={w,h,map:{tileset_id:123},anyPassable:()=>true,
    tile:(x,z,l)=>tiles[[x,z,l]] ?? (id===313 && !l ? 1567 : 0)};
  const source=anchors.map(c=>({c,solid:true,atlas:0,uv:[[0,0],[32,32]]}));
  const draw=id===313 ? foundry : interiors.bind(null,id);
  return draw(grid,source,picture,q=>q).filter(q=>q.detail);
}

test('313 the boiler turn has a continuous wall rail outside the running line',()=>{
  const tiles={'52,27,2':146,'53,27,2':147};
  for (let z=27;z<=30;z++) tiles[[55,z,0]]=6832;
  const draw=()=>scene(313,90,40,[[6,3,1],[6,1,3],[34,3,3],[132,3,7]],tiles)
    .filter(q=>q.p.some(([x,,z])=>x>105 && x<111 && z>=52 && z<=62));
  const bay=draw();
  assert.ok(bay.some(q=>q.p.some(([,y,z])=>y<0 && z===52) && q.p.some(p=>p[2]===62)));
  assert.ok(bay.some(q=>q.p.some(([x,y])=>x===108 && y>0) && q.p.some(p=>p[0]===110)));
  for (const q of bay) {
    assert.ok(!q.solid && !q.lit);
    for (const [x,y] of q.p) assert.ok(y>0 || x>109.75);
  }
  delete tiles['53,27,2'];
  assert.equal(draw().length,0);
});

test('321 and 322 share a barred head above the moving door and the return lane',()=>{
  for (const [id,w,h,anchors,tiles,x,z,sign] of [
    [321,75,25,[[21,1,16],[23,0,17],[21,3,8]],
      {'50,9,0':6616,'51,9,0':6616,'52,9,0':6616,'51,10,0':1625},103,20,1],
    [322,30,40,[[44,3,7],[33,1,4],[33,3,4]],
      {'15,37,0':6261,'17,37,0':6259,'16,37,0':1561,'16,38,0':1561,'16,39,0':1561},33,74,-1],
  ]) {
    const draw=()=>scene(id,w,h,anchors,tiles);
    const all=draw();
    delete tiles[Object.keys(tiles)[0]];
    const base=new Set(draw().map(q=>JSON.stringify(q.p)));
    const added=all.filter(q=>!base.has(JSON.stringify(q.p)));
    assert.ok(added.some(q=>q.n[2]===sign && q.p.every(([,y,v])=>y>4 && Math.abs(v-z)<.05)));
    for (const q of added) {
      assert.ok(!q.solid && !q.lit);
      for (const [u,y] of q.p) assert.ok(y>=4 || Math.abs(u-x)>1);
    }
    if (id===322) {
      const wall=added.find(q=>q.p.every(p=>p[2]===74) && q.n[2]===-1);
      assert.deepEqual(wall.p,[[42,6.84,74],[42,4,74],[28,4,74],[28,6.84,74]]);
      assert.ok(added.some(q=>q.n[1]===-1 && q.p.every(([u,y])=>y===4 && Math.abs(u-x)===1)
        && q.p.some(p=>p[2]===80) && q.p.some(p=>p[2]===74)));
    }
  }
});
