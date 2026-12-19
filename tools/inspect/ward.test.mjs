import { test } from 'node:test';
import assert from 'node:assert/strict';
import { ceramic, reception, wardCeiling, treatmentRooms } from '../lib/ward.mjs';

const tile = (...c) => ({ c, n:[0,1,0], solid:true, atlas:0, uv:[[0,0],[0,32],[32,32],[32,0]] });
const check = q => {
  const [a,b,c] = q.p;
  const u = b.map((x,i) => x-a[i]), v = c.map((x,i) => x-a[i]);
  const normal = u.map((_,i) => u[(i+1)%3]*v[(i+2)%3] - u[(i+2)%3]*v[(i+1)%3]);
  assert.ok(normal.reduce((sum,n,i) => sum + n*q.n[i], 0) > 0, 'front face matches lighting normal');
  assert.ok(!q.solid && q.detail && q.decal);
  assert.ok(q.p.every(([,y]) => y >= -0.33));
  return q;
};

test('reception ceiling faces down over both doors and the entrance', () => {
  const quads = [tile(43,-1,16), tile(43,-3,16), tile(29,-4,45)];
  reception({w:30, h:25, tile:()=>6835}, quads, check);
  const panels = quads.filter(q => q.n[1] < 0 && q.p[0][1] === 1);
  assert.equal(panels.length, 19*13+4);
  for (const [x,z] of [[43,17],[15,17],[29,47]]) {
    assert.ok(panels.some(q => q.p[0][0] === x-1 && q.p[0][2] === z+1));
  }
});

test('12/e7 has a cushion below the doll and a back clear of her billboard', () => {
  const grid = {w:30,h:25,tile:(x,y,d) => ({'4,5,0':6835,'14,8,2':68,'14,9,2':76})[[x,y,d]]};
  const source = [tile(43,-1,16), tile(43,-3,16), tile(29,-4,45)];
  const cross = [-1,-3].flatMap(y => [[1,0,0],[0,0,1]].map(n =>
    ({...tile(29,y,19), solid:false, both:true, n})));
  const quads = [...source,...cross];
  reception(grid, quads, q => {
    // Reuse the normal and decal checks on the sunken floor.
    check({...q, p:q.p.map(([x,y,z]) => [x,y+4,z])});
    return q;
  });
  assert.ok(cross.every(q => !quads.includes(q)));
  const chair = quads.filter(q => q.detail && q.p.every(([,y]) => y<0));
  assert.equal(chair.length, 12*6);
  assert.ok(chair.some(q => q.n[1]===1 && q.p.every(([,y]) => y===-3.15)));
  for (const q of chair) {
    assert.ok(q.p.every(([x,y,z]) => x>=28 && x<=30 && y>=-4 && z>=18 && z<=20));
    assert.ok(q.p.every(([,y]) => y<=-3.15) || q.p.every(([, ,z]) => z<18.4+1e-6) ||
      q.p.every(([x]) => Math.abs(x-29)>.7));
  }
  const partial = [...source,...cross.slice(1)];
  reception(grid, partial, q=>q);
  assert.ok(cross.slice(1).every(q => partial.includes(q)));
});

test('ward spans the lower corridor and leaves raised surfaces alone', () => {
  const quads = [tile(69,-3,36), {...tile(69,-5,36), n:[0,0,1]}, tile(61,-6,39), tile(41,-6,49), tile(61,1,35), tile(41,-5,35)];
  wardCeiling({w:65,h:45}, quads, check);
  assert.equal(quads.length, 6+3+6);
});

test('ceramic has a cool glaze and joints, never repaints coloured or transparent art', () => {
  const data = new Uint8ClampedArray(32*32*4).fill(255);
  for (const channel of [0,3]) {
    const marked = data.slice();
    marked[channel] = 0;
    const before = marked.slice();
    ceramic(marked, 32);
    assert.deepEqual(marked.slice(0,4), before.slice(0,4));
    assert.notEqual(marked[4], before[4]);
  }
  ceramic(data, 32);
  assert.ok(data[0] < data[132] && data[132] < data[134]);
  assert.ok(data.every((v,i) => i%4 !== 3 || v === 255));
});

test('treatment rooms follow the stepped floor, include the screen and stop at the exits', () => {
  const grid = {w:225,h:25,tile:(x,z,l) => x === 53 && z === 8 && l === 1 ? 4324 : 0};
  const source = [
    {...tile(107,3,16), n:[0,0,1]}, {...tile(98,1,21), n:[1,0,0]},
    tile(107,0,17), tile(107,4,29), tile(99,0,39), tile(115,1,39),
    tile(107,0,47), tile(59,0,49), tile(23,-6,47), tile(297,-5,25), tile(297,-12,35),
    tile(101,0,47), tile(63,0,49), tile(107,6,15), tile(1,0,1),
  ];
  const quads = structuredClone(source);
  treatmentRooms(grid, quads, check);
  assert.deepEqual(quads.slice(0,source.length), source);
  const added = quads.slice(source.length);
  const panels = added.filter(q => q.n[1] === -1 && Number.isInteger(q.p[0][1]));
  assert.deepEqual(panels.map(q => q.p[0]), [
    [106,6,18], [106,6,30], [98,6,40], [114,6,40], [106,6,48], [58,6,50],
    [22,0,48], [296,0,26], [296,0,36],
  ]);
  assert.equal(added.filter(q => q.n[2]).length, 8);
  assert.deepEqual(added.filter(q => q.n[0]).map(q => q.n[0]), [1,-1]);
  const other = [...source];
  treatmentRooms({...grid,tile:()=>0}, other, check);
  assert.deepEqual(other,source);
});

test('the switch room screen shows the same fabric from the lever side', () => {
  const front = {...tile(109,1,30),n:[0,0,1]}, back = {...tile(109,1,28),n:[0,0,-1]};
  const end = {...tile(110,1,29),n:[1,0,0]};
  const quads = [tile(107,3,16),tile(98,1,21),front,back,end];
  treatmentRooms({w:225,h:25,tile:(x,y,d)=>d===1 ? 4324 : x===49 ? 355 : 356},quads,check);
  assert.deepEqual(back.uv,[...front.uv].reverse());
  assert.equal(end.uv[0][0],22);
  assert.ok(quads.slice(0,5).every(q=>q.solid));
});
