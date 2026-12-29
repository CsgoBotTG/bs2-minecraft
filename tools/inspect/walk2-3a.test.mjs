import test from 'node:test';
import assert from 'node:assert/strict';
import { coast } from '../lib/regions/tide/coast.mjs';

function crossed(c, side=c) {
  const plane=(c,n)=>({c,n,both:true,solid:false,atlas:0,uv:[[8,8],[8,40],[40,40],[40,8]]});
  return [plane(c,[0,0,1]),plane(side,[1,0,0])];
}

function check(id, grid, input) {
  const run=qs=>coast(id,grid,qs,null,q=>q);
  const partial=input.slice(1);
  assert.deepEqual(run([...partial]),partial);
  const result=run([...input]);
  assert.ok(result.length>input.length);
  for (const q of result) {
    assert.ok(q.detail && !q.solid && !q.both);
    assert.ok(q.uv.flat().every(v=>v>=8 && v<=40));
    assert.ok(q.p.flat().every(Number.isFinite));
  }
  grid.anyPassable=()=>true;
  assert.deepEqual(run([...input]),input);
  return result.flatMap(q=>q.p);
}

test('26: clipped mangrove leaves the south transfers and row 68 clear',()=>{
  const input=[];
  for (let j=0;j<4;j++) for (let i=0;i<4;i++) {
    const h=1+2*j+(i===0?2:0);
    input.push(...crossed([39+i*2,h,139],[i?43:39,h,i?143-2*i:139]));
  }
  const points=check(26,{
    tile:(x,y,k)=>k===2 && x>=19 && y>=66 ? 768+x-19+8*(y-66) : 0,
    anyPassable:(x,y)=>y!==69 || x<20 || x>21
  },input);
  assert.ok(points.some(([,h])=>h>8));
  for (const [x,h,z] of points) {
    assert.ok(z<=140);
    if (h<2.2) assert.ok(x>=40 && x<=44 && z>=138);
  }
});

test('124: eight capped corals stay inside the two blocked rows beside e79',()=>{
  const input=[];
  for (let x=51;x<=57;x+=2) for (let z=77;z<=79;z+=2)
    input.push(...crossed([x,.9375,z]));
  const points=check(124,{
    tile:(x,y,k)=>k===2 && x>=25 && x<=28 && y>=38 && y<=39 ? 139 : 0,
    anyPassable:()=>false
  },input);
  assert.ok(points.every(([x,h,z])=>x>50 && x<58 && z>76 && z<80 && h<1.5));
  assert.equal(new Set(points.filter(([x,h,z])=>x%2===1 && z%2===1 && h>0)
    .map(([x,,z])=>[x,z].join())).size,8);
});
