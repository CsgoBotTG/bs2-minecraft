import { test } from 'node:test';
import assert from 'node:assert/strict';
import { flights } from '../lib/clock-tower.mjs';
import { clockTreads } from '../lib/clock-treads.mjs';

function stairs(runs,width) {
  const mesh=[];
  let y=1;
  for (const [left,first,last] of runs) for (let row=last; row>=first; row--,y+=2) {
    for (let lane=0; lane<width; lane++) {
      const x=2*(left+lane), z=2*row;
      mesh.push({solid:true,atlas:0,ramp:true,c:[x+1,y,z+1],
        p:[[x,y+1,z],[x,y-1,z+2],[x+2,y-1,z+2],[x+2,y+1,z]],
        uv:[[32,16],[32,48],[64,48],[64,16]]});
    }
  }
  return mesh;
}

for (const [id,runs,width] of [[157,flights,3],[160,[[36,0,13]],1]]) {
  test(id+' folds the full tower stair onto the collision blocks and preserves both landings',()=>{
    const source=stairs(runs,width), mesh=structuredClone(source);
    clockTreads(mesh,q=>q,runs,width);
    let at=source.length;
    for (const [i,q] of source.entries()) {
      assert.deepEqual(mesh[i],{...q,used:true});
      const [x,y,z]=q.c;
      const foot=runs.some(([, ,last])=>z===2*last+1);
      const n=foot?3:4, panels=mesh.slice(at,at+n);
      assert.equal(panels.length,n);
      assert.deepEqual(panels[0].p[0],[x-1,y+1,z-1]);
      assert.deepEqual(panels.at(-1).p[2],[x+1,foot?y:y-1,z+1]);
      for (const [j,p] of panels.entries()) {
        assert.equal(p.solid,false);
        assert.equal(p.detail,true);
        assert.deepEqual(p.n,j%2?[0,0,1]:[0,1,0]);
        assert.deepEqual(p.uv[0],[32,16+j*8]);
        if (j) {
          assert.deepEqual(p.p[0],panels[j-1].p[1]);
          assert.deepEqual(p.p[3],panels[j-1].p[2]);
        }
      }
      at+=n;
    }
    assert.equal(mesh.length,at);
  });
  test(id+' leaves all slopes intact if a final tile is missing or tilted',()=>{
    const source=stairs(runs,width);
    source.at(-1).p[0][1]+=.2;
    const mesh=structuredClone(source);
    clockTreads(mesh,q=>q,runs,width);
    assert.deepEqual(mesh,source);
  });
}
