import {test} from 'node:test';
import assert from 'node:assert/strict';
import {actionMirror} from '../lib/regions/tide/queensland.mjs';
import {mirrorRecess} from '../lib/regions/tide/forest.mjs';

function picture(base,right,up,n,w,h,[l,t,r,b],atlas) {
  const corner=(s,v)=>base.map((x,i)=>x+s*w*right[i]+v*h*up[i]);
  return {p:[corner(-.5,1),corner(-.5,0),corner(.5,0),corner(.5,1)],
    uv:[[l,t],[l,b],[r,b],[r,t]],n,atlas};
}

test('44/e21 keeps the mirror skin and closes the forced step at the north bank',()=>{
  const e={x:24,y:2,pages:[{trigger:1}]};
  const grid={map:{events:new Map([[21,e]])},
    tile:(x,z,k)=>x===24 && k===2 ? [0,60,68][z] : 0,
    anyPassable:(x,z)=>z===3};
  const src=[[49,0,7],[3,3,6],[49,6,3],[49,6,5],[49,1,6],[49,3,6]]
    .map(c=>({c,atlas:0,solid:true,uv:[[8,8],[8,40],[40,40],[40,8]]}));
  const run=()=>{
    const qs=src.slice();
    mirrorRecess(grid,qs,picture,q=>q);
    assert.deepEqual(qs.slice(0,src.length),src);
    return qs.slice(src.length);
  };
  const result=run();
  assert.equal(result.length,14);
  for (const q of result) {
    assert.ok(q.solid && !q.detail);
    for (const [x,y,z] of q.p)
      assert.ok(x>=48 && x<=50 && z>=2 && z<=6 && y>=0 && y<=4);
    if (q.n[1]) assert.ok(q.p.every(([,y])=>y===(q.n[1]===1?0:4)));
    if (q.n[2]) assert.ok(q.n[2]===1 && q.p.every(([,,z])=>z===2));
  }
  assert.equal(result.filter(q=>q.n[1]===1).length,2);
  assert.equal(result.filter(q=>q.n[1]===-1).length,2);
  e.pages[0].trigger=0;
  assert.equal(run().length,0);
  e.pages[0].trigger=1;
  grid.anyPassable=(x,z)=>z!==2;
  assert.equal(run().length,0);
});

for (const [map,id,x,y,f,tile] of [[169,10,8,10,-4,169],[57,61,4,78,0,838]]) {
  test(map+'/e'+id+' clears the scripted step and keeps the action mirror closed',()=>{
    const e={x,y,pages:[{trigger:0}]};
    const grid={map:{events:new Map([[id,e]])},tile:()=>tile,anyPassable:(i,j)=>j>y};
    const cx=2*x+1,cz=2*y+1;
    const front=picture([cx,f,cz+1],[1,0,0],[0,1,0],[0,0,1],2,2,[8,8,40,40],0);
    const src=[{...front,c:[cx,f+1,cz+1],solid:true}];
    if (id===61) {
      const east=picture([cx+1,f,cz],[0,0,-1],[0,1,0],[1,0,0],2,2,[8,8,40,40],0);
      src.push({...east,c:[cx+1,f+1,cz],solid:true});
    } else {
      const top=picture([cx,f+2,cz+1],[1,0,0],[0,1,0],[0,0,1],2,2,[48,8,80,40],0);
      src.push({...top,c:[cx,f+3,cz+1],solid:true});
    }
    const qs=src.slice();
    actionMirror(grid,qs,picture,q=>q,id);
    const skins=qs.filter(q=>q.decal);
    assert.equal(skins.length,2);
    if (id===61) {
      for (const q of skins) assert.deepEqual(q.uv,[[8,8],[8,24],[40,24],[40,8]]);
    } else {
      for (const [i,q] of skins.entries()) {
        assert.deepEqual(q.uv,src[i].uv);
        assert.deepEqual(q.p,src[i].p.map(([u,h,v])=>[u,h,v+.02]));
      }
      assert.deepEqual(skins[0].p[0],skins[1].p[1]);
    }
    const floors=qs.filter(q=>q.n[1]===1);
    assert.equal(floors.length,4);
    for (const q of floors) {
      const [u,h,v]=q.p[0];
      assert.equal(h,u<cx && v<cz ? f : f+1);
      assert.ok(q.solid);
    }
    const lintel=qs.find(q=>q.n[1]===-1);
    assert.ok(lintel.solid && lintel.p.every(([,h])=>h===f+2));
    const untouched=src.slice();
    e.pages[0].trigger=1;
    actionMirror(grid,untouched,picture,q=>q,id);
    assert.deepEqual(untouched,src);
  });
}
