import { test } from 'node:test';
import assert from 'node:assert/strict';
import { bridge, bridgeAnchors, bridgeStay } from '../lib/bridge.mjs';
import { fogPark } from '../lib/fog-park.mjs';
import { southRoad, wallLanterns } from '../lib/lutwidge.mjs';
import { workshop } from '../lib/workshop.mjs';

const picture = (base, right, up, n, width, height, uv) => {
  const corner = (s,t) => base.map((v,i) => v + s * width * right[i] + t * height * up[i]);
  return { p: [corner(-.5,1), corner(-.5,0), corner(.5,0), corner(.5,1)], n, uv };
};

test('130 west stay clears the e2 rail cell and ties back into the cap', () => {
  const pieces = [];
  bridgeStay((...args) => pieces.push(args), 16.35, 'iron');
  const [[top, foot, w]] = pieces;
  assert.ok(top[0] + w/2 < 16 && foot[0] + w/2 < 16);
  assert.ok(Math.abs(top[0] - 16.35) + w/2 < 1.97/2);
  const posts = [];
  bridgeAnchors({beam: () => {}, post: (...args) => posts.push(args)}, 16.35);
  assert.ok(posts.some(([x,z,lo,hi,width]) => Math.abs(x-foot[0])+w/2 <= width/2 &&
    z === foot[2] && lo < foot[1] && hi > foot[1]));
});

test('8 wall lights take their brackets from the correct wall and preserve headroom', () => {
  for (const side of [-1, 1]) {
    const grid = { tile: (x,z) => x===8 && z===9 ? (side > 0 ? 213 : 214) : 0, anyPassable: () => true };
    const wall = { solid: true, n: [-side,0,0], c: [17+side,3,21] };
    const pair = [[0,0,1],[1,0,0]].map(n => ({
      c: [17,3,21], atlas: 0, both: true, n, uv: [[0,0],[0,32],[32,32],[32,0]],
    }));
    const build = (src, map=grid) => {
      const quads = [...src];
      return wallLanterns(map, quads, workshop(quads, picture, q => q));
    };
    assert.deepEqual(build(pair), pair);
    assert.deepEqual(build([wall,pair[0]]), [wall,pair[0]]);
    const wrong = [wall,pair[0],{...pair[1], uv: pair[1].uv.toReversed()}];
    assert.deepEqual(build(wrong), wrong);
    const src = [wall,...pair];
    const duplicate = [...src, {...pair[0]}];
    assert.deepEqual(build(duplicate), duplicate);
    assert.deepEqual(build(src, {...grid, anyPassable: () => false}), src);
    const [original, ...lamp] = build(src);
    assert.equal(original, wall);
    assert.ok(lamp.length && lamp.every(q => q.detail && !q.both && !q.lit));
    const points = lamp.flatMap(q => q.p);
    assert.ok(points.every(([x,y,z]) => y >= 2.5 && y <= 4 && Math.abs(z-21)<.4 &&
      (x-17)*side >= -.5 && (x-17)*side < 1.05));
    assert.ok(points.some(([x]) => (x-17)*side >= 1));
  }
});


function parkTile(tile,x,z,y) {
  const grid = {
    w:75, h:75, tile:(i,j) => i===x && j===z ? tile : 0, anyPassable:() => false,
  };
  const sprites = [[0,0,1],[1,0,0]].map(n => ({
    c:[2*x+1,y,2*z+1], atlas:0, both:true, n, uv:[[0,0],[0,32],[32,32],[32,0]],
  }));
  return fogPark(grid,sprites,picture,q => q);
}

test('6 pickup remains sit below the glint with the original limbs cut out against the turf', () => {
  const pieces = parkTile(796,20,62,.875);
  const cut = pieces.find(q => !q.lampGain);
  assert.ok(cut.n[1] > 0 && !cut.both && cut.detail);
  const points = pieces.flatMap(q => q.p);
  assert.ok(points.some(([,y]) => y===0) && points.some(([,y]) => y>=.4));
  assert.ok(points.every(([x,y,z]) => x>40 && x<42 && z>124 && z<126 && y>=0 && y<.5));
});

test('6 board clears eye level on return to 37,64', () => {
  const sign = parkTile(49,37,63,1);
  assert.ok(sign.length && sign.flatMap(q => q.p).every(([,y]) => y < 1.62));
});

test('2 chase braces reach both walls and leave the sight line to the mirror open', () => {
  const grid = {
    w:75, h:65, anyPassable:x => x===31,
    tile:(x,z) => ({'66,25':736,'65,26':754,'30,44':752,'32,44':755})[[x,z]],
  };
  const walls = [[67,3,52],[129,1,92],[123,1,92],[61,5,110]].map(c =>
    ({c, solid:true, atlas:0, n:[0,0,1], uv:[[0,0]]}));
  const end = [[1,0,0],[0,0,1]].map(n => ({n,c:[133,1,51]}));
  const points = bridge(grid,[...walls,...end],picture,q => q).filter(q => q.detail).flatMap(q => q.p);
  for (const z of [57,65,79,85]) {
    const tie = points.filter(p => Math.abs(p[2]-z)<1);
    assert.ok(tie.some(([x]) => x<=62) && tie.some(([x]) => x>=64));
    assert.ok(tie.every(([,y]) => y>4.7));
  }
});

test('4 south road puts the gallery above a stone base and leaves paving, tops and short walls untouched', () => {
  const panel = (x,y,z,n=[0,0,1]) => ({ c:[x,y,z], solid:true, atlas:0, n, uv:[x,y,z] });
  const panels = Array.from({length:6}, (_, i) => [5,7].map(y => panel(135+2*i,y,26))).flat();
  const west = [1,3,5,7,9,11].map(y => panel(116,y,45,[1,0,0]));
  const east = [1,3,5,7,9,11].map(y => panel(122,y,45,[-1,0,0]));
  const fixed = [panel(135,1,26),panel(139,1,26),panel(122,1,47,[-1,0,0]),panel(121,12,45,[0,1,0])];
  const before = structuredClone(fixed);
  southRoad([...panels,...west,...east,...fixed]);
  assert.deepEqual(fixed,before);
  for (const wall of [west,east]) {
    assert.equal(wall[0].uv[2],26);
    assert.deepEqual(wall[1].uv,[116,9,45]);
    assert.deepEqual(wall.slice(2,4).map(q=>q.uv.slice(1)),[[5,26],[7,26]]);
    assert.equal(wall[2].uv[0],wall[3].uv[0]);
    assert.deepEqual(wall[5].uv,[116,1,45]);
  }
});

test('6 seam still lifes stay inside three blocked cells, below the line of sight', () => {
  let total = 0;
  for (const [tile,x,z] of [[102,68,44],[103,69,44],[109,72,45]]) {
    const pieces = parkTile(tile,x,z,1);
    total += pieces.length;
    const points = pieces.flatMap(q => q.p);
    assert.ok(pieces.length && pieces.every(q => q.detail && !q.both && !q.lit));
    assert.ok(points.every(([u,y,v]) => Math.abs(u-2*x-1)<1 && Math.abs(v-2*z-1)<1 && y>=0 && y<(tile===109 ? 1.2 : .95)));
    assert.equal(Math.min(...points.map(p => p[1])),0);
  }
  assert.ok(total < 180);
});
