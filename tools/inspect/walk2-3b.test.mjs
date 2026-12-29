import test from 'node:test';
import assert from 'node:assert/strict';
import { foundry } from '../lib/regions/hero/garden.mjs';
import { interiors } from '../lib/regions/hero/ward.mjs';
import { city } from '../lib/regions/crown/city.mjs';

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

test('313 the turn past the beds has a continuous wall rail outside the running line',()=>{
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

test('Castletown closes both gables under each snowy ridge and follows the raised lots',()=>{
  for (const [id,count,anchors,lots] of [
    [347,12,[[64,3,29],[9,8,3],[53,12,113],[55,0,69]],[[38,48,142,10],[48,56,142,8],[50,59,118,12]]],
    [349,7,[[23,1,42],[23,6,3],[7,0,43],[41,0,45]],[[36,43,108,10],[52,60,136,8]]],
    [409,6,[[64,3,29],[9,8,3],[53,12,113],[43,12,95]],[[40,48,142,10],[48,58,142,8]]],
    [410,8,[[41,1,32],[23,12,3],[7,0,43],[27,12,89]],[[24,31,66,12]]],
  ]) {
    const main=id===347 || id===409;
    const grid={w:35,h:main ? 90 : 110,map:{tileset_id:id<400 ? 134 : 132},
      tile:()=>main ? 1537 : 7090};
    const source=anchors.map(c=>({c,solid:true,atlas:0,uv:[[0,0],[32,32]]}));
    const details=city(id,grid,source,picture,q=>q).filter(q=>q.detail);
    const ends=details.filter(q=>Math.abs(q.n[2])===1 &&
      Math.abs(q.p[3][0]-q.p[0][0])<.13 && Math.abs(q.p[2][0]-q.p[1][0])>4);
    assert.equal(ends.length,2*count);
    for (const end of ends) {
      assert.ok(!end.solid && !end.both);
      assert.ok(!end.lampGain, "keep the taper at the ridge during sprite export");
      assert.ok(end.uv[3][0]-end.uv[0][0] < end.uv[2][0]-end.uv[1][0]);
      for (const [x,y,z] of end.p) {
        const roof=details.find(q=>q.n[1]>.2 && Math.abs(q.n[0])>.2 && q.n[2]===0 &&
          q.p.some(p=>p[2]<z) && q.p.some(p=>p[2]>z) &&
          Math.abs((x-q.p[0][0])*q.n[0]+(y-q.p[0][1])*q.n[1])<1e-6);
        assert.ok(roof,'uncovered gable '+[id,x,y,z]);
      }
    }
    for (const [left,right,z,h] of lots)
      assert.ok(details.some(q=>q.n[2]===1 && q.p.every(([x,,v])=>x>left && x<right && v===z)
        && q.p.some(([,y])=>y===h-.12) && q.p.some(([,y])=>y>h+3)),id);
  }
});

test('313 keeps the two painted chair sides parallel and only replaces matched static pairs',()=>{
  const grid={w:90,h:40,map:{tileset_id:123},anyPassable:()=>false,
    tile:(x,z,l)=>l===2 ? x===52 ? 86 : 87 : 1567};
  const source=[[6,3,1],[6,1,3],[34,3,3],[132,3,7]].map(c=>({c,solid:true,atlas:0,uv:[[0,0],[32,32]]}));
  const pair=(x,z)=>[[0,0,1],[1,0,0]].map(n=>({standee:true,atlas:0,c:[x,-3,z],n,
    uv:[[0,0],[0,32],[32,32],[32,0]]}));
  const incomplete=pair(105,35)[0],other=pair(109,45);
  other[1].uv[1][1]=16;
  const result=foundry(grid,[...source,...pair(105,41),...pair(109,59),incomplete,...other],picture,q=>q);
  assert.deepEqual(result.filter(q=>q.standee),[incomplete,...other]);
  for (const [x,z] of [[105,41],[109,59]]) {
    const pieces=result.filter(q=>q.detail && q.p.every(([a,y,b])=>
      Math.abs(a-x)<=1 && Math.abs(b-z)<=1 && y<=-2));
    assert.equal(pieces.length,14);
    for (const s of [-1,1]) assert.ok(pieces.some(q=>q.n[2]===s &&
      q.p.every(([,y,b])=>b===z+s*.48 && y>=-4) && !q.both && !q.solid));
  }
});
