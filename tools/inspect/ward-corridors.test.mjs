import { test } from 'node:test';
import assert from 'node:assert/strict';
import { wallWalk, isolationWard, wardFittings } from '../lib/ward-corridors.mjs';

const tile = (x,y,z,n = [0,0,1]) => ({
  solid:true, c:[x,y,z], atlas:0, n, uv:[[8,8],[8,40],[40,40],[40,8]],
});
const grid = {
  w:50, h:50, tile:(x,y,d) => ({
    '10,9,0':7234, '40,28,0':7234, '10,14,1':4304, '40,32,1':4324,
    '5,18,0':1607, '10,44,1':4324,
  })[[x,y,d]],
};

function validate(q) {
  assert.ok(q.detail && q.decal && !q.solid);
  const [a,b,c] = q.p, u = b.map((x,i) => x-a[i]), v = c.map((x,i) => x-a[i]);
  const normal = u.map((_,i) => u[(i+1)%3]*v[(i+2)%3] - u[(i+2)%3]*v[(i+1)%3]);
  assert.ok(normal.reduce((sum,n,i) => sum + n*q.n[i], 0) > 0);
  return q;
}

test('wall walk projects the full floor onto both south walls without covering doors', () => {
  const quads = [tile(21,1,18),tile(21,3,18)];
  assert.equal(wallWalk(grid,quads,validate),true);
  const panels = quads.filter(q => q.cell);
  assert.equal(new Set(panels.map(q => q.cell.join(','))).size, 2*35*3);
  assert.equal(panels.length,210);
  for (const q of panels) {
    const [x,y] = q.cell;
    const start = y < 16 ? 13 : 32;
    assert.ok(x>=8 && x<=42 && y>=start && y<start+3);
    assert.deepEqual(q.n,[0,0,-1]);
    assert.deepEqual(q.p[0],[2*x,2*(y-start),2*start-0.035]);
    assert.equal(q.p[1][1],q.p[0][1]+2);
  }
  assert.ok(quads.slice(2).filter(q => !q.cell).every(q => q.p.every(v => v[1]>=3.9)));
});

test('isolation ceiling follows the sunken floor only, with no geometry in the tall core', () => {
  const quads = [tile(11,-5,36),tile(11,-3,36),tile(11,-6,37,[0,1,0]),tile(13,0,37,[0,1,0]),tile(15,12,37,[0,1,0])];
  isolationWard(grid,quads,validate);
  assert.equal(quads.length,11);
  for (const q of quads.slice(5)) {
    assert.ok(q.p.every(([x,y,z]) => x>=10 && x<=12 && y<=0 && y>=-0.4 && z>=36 && z<=38));
  }
});

test('missing source art or an unrelated 50 by 50 map keeps the original scene', () => {
  for (const draw of [wallWalk,isolationWard]) {
    const quads = [tile(11,-5,36),tile(21,1,18)];
    draw(grid,quads,validate);
    assert.equal(quads.length,2);
    quads.push(tile(11,-3,36),tile(21,3,18));
    draw({...grid,tile:()=>0},quads,validate);
    assert.equal(quads.length,4);
  }
});

test('broken pane art uses both halves and is visible from the walkable side only', () => {
  const quads = [tile(21,1,18),tile(21,3,18),tile(33,4,21,[0,1,0]),tile(33,4,23,[0,1,0])];
  const windows = { ...grid, tile: (x,y,z) => x===16 && z===2 ? y===10 ? 803 : 811 : grid.tile(x,y,z),
    anyPassable: x => x===15 };
  wallWalk(windows,quads,validate);
  const added=quads.slice(4).filter(q => q.n[0] && q.p[0][1] < 4 && q.p[0][0]>31 && q.p[0][0]<35);
  assert.deepEqual(added.map(q => q.n[0]),[-1,-1,-1]);
  assert.equal(added[1].uv,quads[2].uv);
  assert.equal(added[2].uv,quads[3].uv);
});

test('a fitting needs a ceiling, uses one diffuser and never emits block light', () => {
  const floor = tile(11,-6,39,[0,1,0]);
  const quads = [floor];
  const surface = {...grid,tile: (x,y,z) => z===1 ? 4304 : 0};
  wardFittings(69,surface,quads,validate);
  assert.equal(quads.length,1);
  quads.push({...tile(11,0,39,[0,-1,0]),solid:false,detail:true});
  wardFittings(69,surface,quads,validate);
  assert.equal(quads.length,5);
  assert.equal(quads.filter(q=>q.diffuser).length,1);
  assert.ok(quads.every(q=>!q.lit));
});
