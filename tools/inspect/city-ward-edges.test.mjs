import { test } from 'node:test';
import assert from 'node:assert/strict';
import { ward } from '../lib/art/ward.mjs';
import { cottageInside } from '../lib/cottage.mjs';
import { isolation } from '../lib/isolation.mjs';
import { wallWalk } from '../lib/ward-corridors.mjs';
import { treatmentRooms, reception, wardCeiling } from '../lib/ward.mjs';

const tile = (c,n) => ({c,n,atlas:0,solid:true,uv:[[0,0],[0,32],[32,32],[32,0]]});

test('21/e6 has a continuous lintel over both recesses, narrowing only after the threshold', () => {
  const quads = [tile([18,3,59],[1,0,0])];
  cottageInside({w:31,h:35,tile:(x,z,d)=>d===1 ? 3552 : 1556},quads,q=>q);
  const ceiling = quads.slice(1).filter(q => q.n[1] === -1);
  for (const y of [3.7,4]) {
    const row = ceiling.filter(q => q.p[1][1] === y && Math.floor(q.p[1][2]) === 52);
    assert.deepEqual(row.map(q => q.p[1][0]).sort((a,b)=>a-b), [16,18,20]);
    assert.ok(row.every(q => q.p[2][0]-q.p[1][0] === 2 && !q.solid));
  }
  assert.ok(ceiling.filter(q => q.p[1][2] >= 54).every(q => q.p[1][0] === 18));
});

test('67 closes only the far edge of each open transfer and preserves the deep stair', () => {
  const exits = [
    ...[11,29,53,77,102,125,166,182].map(x => [x,24,x===29 || x===53 ? 0 : -6,0,-1]),
    ...[147,200,212].map(x => [x,0,-6,0,1]), [0,14,-6,1,0],
  ];
  const quads = [tile([107,3,16],[0,0,1]),tile([98,1,21],[1,0,0]),
    ...exits.map(([i,j,y]) => tile([2*i+1,y,2*j+1],[0,1,0])),
    tile([297,-12,49],[0,1,0])];
  const before = structuredClone(quads);
  treatmentRooms({w:225,h:25,tile:(i,j)=>i===0 || j===8 ? 4324 : 4336},quads,q=>q);
  assert.deepEqual(quads.slice(0,before.length),before);
  const doors = quads.slice(before.length).filter(q => !q.n[1]);
  for (const [i,j,y,nx,nz] of exits) {
    const panels = doors.filter(q => q.p.every(([x,,z]) =>
      Math.abs(x-(2*i+1)) <= 1 && Math.abs(z-(2*j+1)) <= 1));
    assert.ok(panels.every(q => q.n[0] === nx && q.n[2] === nz && !q.solid &&
      q.p.every(([x,,z]) => (x-2*i-1)*nx+(z-2*j-1)*nz < -.89)));
    for (const [bottom,top] of [[0,4],[4,6]]) {
      assert.ok(panels.some(({p}) => p[1][1] === y+bottom && p[0][1] === y+top &&
        (p[2][0]-p[1][0])*nz-(p[2][2]-p[1][2])*nx === 2));
    }
  }
  assert.ok(doors.every(q => Math.abs(q.p[0][0]-297)>1));
});

test('12, 66 and 85 have no slit between their transfer doors and ceilings', () => {
  const up = [0,1,0], wall = [0,0,1];
  const lobby = [tile([43,-1,16],wall),tile([43,-3,16],wall),tile([29,-4,45],up)];
  reception({w:30,h:25,tile:(x,z)=>z===24 ? 4336 : 6835},lobby,q=>q);
  const hall = [tile([69,-3,36],wall),tile([69,-5,36],wall),tile([43,-6,89],up)];
  wardCeiling({w:65,h:45},hall,q=>q);
  const theatre = [tile([27,1,72],wall),tile([9,8,39],up),tile([25,0,237],up)];
  isolation(85,{w:25,h:119,tile:(x,z)=>z===24 ? 1612 : z===36 ? 6846 : 1607},theatre,q=>q);
  for (const [quads,edge,floor,top] of [[lobby,50,-4,1],[hall,90,-6,0],[theatre,238,0,8]]) {
    let y = floor;
    for (const q of quads.filter(q => q.detail && q.p.every(p => p[2] === edge-.02))) {
      assert.equal(q.n[2],-1);
      assert.equal(q.p[1][1],y);
      assert.equal(q.p[1][0]-q.p[2][0],2);
      assert.ok(!q.solid);
      y = q.p[0][1];
    }
    assert.equal(y,top);
  }
});

test('68 lintels align with all four doors including the offset return e7', () => {
  const quads = [tile([21,1,18],[0,0,1]),tile([21,3,18],[0,0,1])];
  wallWalk({w:50,h:50,tile:(x,z)=>z===14 ? 4304 : z===32 ? 4324 : 7234},quads,q=>q);
  const ribs = quads.filter(q => q.n[1] === -1 && q.p[0][1] === 6-.44);
  assert.deepEqual(ribs.map(({p}) => [Math.floor((p[1][0]+p[2][0])/4),Math.floor(p[1][2]/2)]),
    [[10,9],[40,9],[9,28],[40,28]]);
});

test('50 closes behind the entire trigger row without changing the approach shared with 176', () => {
  const grid = {w:25,h:55,tile:()=>1578};
  function doors(id,source) {
    const quads = [tile([22,3,53],[1,0,0]),tile([22,1,53],[1,0,0])];
    const picture = (base,right,up,n,w,h) => ({base,right,up,n,w,h});
    return ward(id,source,quads,picture,q=>q).filter(q => q.base?.[2] === 109.975);
  }
  const panels = doors(50,grid);
  assert.equal(panels.length,12);
  for (const x of [23,25,27]) {
    const strip = panels.filter(q => q.base[0] === x);
    assert.deepEqual(strip.map(q=>q.base[1]),[0,2,4,6]);
    assert.ok(strip.every(q => q.w===2 && q.h===2 && q.n[2]===-1 && !q.solid));
  }
  assert.equal(doors(176,grid).length,0);
  assert.equal(doors(50,{...grid,tile:(x,z)=>z===54 && x===11 ? 0 : 1578}).length,0);
});
