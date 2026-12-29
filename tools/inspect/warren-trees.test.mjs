import { test } from 'node:test';
import assert from 'node:assert/strict';
import { gardenTrees, jarRacks } from '../lib/art/warren-trees.mjs';

function cards(x,z) {
  return [1,3].flatMap(y=>[-1,1].flatMap(side=>[
    {atlas:0,c:[x+side,y,z],n:[0,0,1],uv:[[80,40]]},
    {atlas:0,c:[x,y,z+side],n:[1,0,0],uv:[[80,40]]},
  ]));
}

test('garden crowns and roots stay clear of e45, e65 and the central path',()=>{
  const trees=[...cards(94,49),...cards(56,147),...cards(40,151)];
  const other=[{atlas:0,c:[94,1,49],solid:true},{atlas:1,c:[56,3,147]},
    {atlas:0,c:[40,1,151],detail:true}];
  const crowns=[],roots=[];
  const kept= gardenTrees([...trees,...other],{
    post(x,z){roots.push([x,z]);},
    beam(a,b){for(const [x,,z] of [a,b]) assert.ok(z<51 ? x<96 : x<58 && (z<148 || z>=150));},
    turned(x,z,y,r,bands){
      for(const [h,r,uv] of bands) {
        assert.ok(x+r<58 && (z+r<148 || z-r>150 || h>2.1));
        assert.ok(uv[0]>=80 && uv[2]<=112 && uv[1]>=40 && uv[3]<=72);
        crowns.push(h);
      }
    },
  });
  assert.equal(roots.length,3);
  assert.ok(crowns.some(h=>h>3.5));
  assert.deepEqual(kept,other);
  assert.ok(other.every(q=>!q.used));
});

test('missing bark or incomplete cards retain the original sprite',()=>{
  const fir=cards(32,147);
  assert.equal(gardenTrees(fir,{}),fir);
  assert.ok(fir.every(q=>!q.used));
  const partial=cards(94,49).slice(0,7);
  assert.deepEqual(gardenTrees(partial,{}),partial);
  assert.ok(partial.every(q=>!q.used));
});

test('all six jars sit on shelves inside the original foot cell',()=>{
  const jars=[1,3,5].flatMap(y=>[[0,0,1],[1,0,0]].map(n=>({atlas:0,c:[43,y,39],n,uv:[[0,0]]})));
  const shelves=[], bottoms=[];
  jarRacks(jars,{
    post(){},
    beam(a,b,w,d){assert.ok(w<2 && d<2); shelves.push(b[1]);},
    turned(x,z,y,r,bands){
      assert.ok(bands.every(([,radius])=>Math.abs(z-39)+radius<1 && Math.abs(x-43)+radius<1));
      bottoms.push(y);
    },
  },[1,2,3,4]);
  assert.equal(bottoms.length,6);
  assert.ok(bottoms.every(y=>shelves.includes(y)));
  assert.ok(jars.every(q=>q.used));
});
