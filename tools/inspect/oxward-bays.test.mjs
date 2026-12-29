import assert from 'node:assert/strict';
import { test } from 'node:test';
import { oxward } from '../lib/oxward.mjs';

test('155 closes both side walls above the masonry through the longer south bay',()=>{
  const grid={w:110,h:38,tile:(x,y)=>x===40 && y===36 ? 3344 : 0,anyPassable:()=>true};
  const source=[[61,11,4],[111,13,41],[60,5,39],[18,17,31],[31,9,58],[15,0,61],[129,15,37]];
  const quads=source.map(c=>({c,atlas:0,solid:true,uv:[[0,0]]}));
  const walls=[[],[]];
  const picture=([x,y,z],right,up,n,w,h)=>{
    if (y===6 && h===6.8 && Math.abs(n[0])===1) {
      assert.equal(x,80-n[0]*26);
      walls[Number(n[0]>0)].push([z-w/2,z+w/2]);
    }
    return {};
  };
  oxward(155,grid,quads,picture,q=>q);
  for (const wall of walls) assert.deepEqual(wall,[[44,50],[50,56],[56,62],[62,70]]);
});

test('23 keeps the frame centred over the lift grade across every beam joint',()=>{
  const grid={w:55,h:100,tile:(x,y)=>x===33?({9:18,57:8000,77:900}[y]??0):0,
    anyPassable:(x,y)=>x===33 && (y===9 || y===77)};
  const quads=[[31,136,17],[51,136,15],[65,3,154],[53,0,177]]
    .map(c=>({c,atlas:0,solid:true,uv:[[0,0]]}));
  const joints=[];
  const picture=(base,right,up,n,w,h)=>{
    if (w===.42 && h===.38 && Math.abs(n[2])>.5) {
      const [,y,z]=base.map((v,i)=>v+up[i]*h/2);
      assert.ok(Math.abs(y-9-(154-z)*136/134)<1e-8);
      joints.push(Math.round(z));
    }
    return {};
  };
  oxward(23,grid,quads,picture,q=>q);
  assert.equal(joints.length,32);
  for (const z of [42,58,74,90,106,122,138]) assert.equal(joints.filter(d=>d===z).length,4);
});
