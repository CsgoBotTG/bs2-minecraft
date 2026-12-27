import assert from 'node:assert/strict';
import { test } from 'node:test';
import { roomsA } from '../lib/regions/battle/rooms-a.mjs';
import { extraRole, regionFor } from '../lib/regions/index.mjs';

function picture(base,right,up,n,w,h,[l,t,r,b],atlas) {
  const point = (s,v) => base.map((x,i) => x+s*w*right[i]+v*h*up[i]);
  return {p:[point(-.5,1),point(-.5,0),point(.5,0),point(.5,1)],
    n,uv:[[l,t],[l,b],[r,b],[r,t]],atlas,solid:false,both:true};
}

function prepare(q) {
  q.c = [0,1,2].map(i => q.p.reduce((s,p) => s+p[i]/4,0));
  return q;
}

// Hit a south-descending 1:1 slope in the same order as hitAlong() in
// voxelize-map. At the middle of the lower flight this yields 3.4999999999999996.
function heights(quads) {
  const n = 1/Math.hypot(1,1);
  return quads.filter(q => q.ramp).flatMap(q =>
    [.5,1.5].map(d => Math.round((q.p[0][1]*n-d*n)/n)-1));
}

test('227 both flights have one-block steps, including the climb from CE286 roll 42', () => {
  const tiles = new Map(), quads = [];
  for (const [x,y,h] of [[9,14,6],[27,8,12]]) {
    for (let i=0;i<3;i++) {
      tiles.set([x,y+i,2].join(),i ? 14 : 6);
      tiles.set([x,y+i,0].join(),[6274,6272,6280][i]);
      const q = picture([2*x+1,h-2*i-2,2*(y+i+1)], [1,0,0],[0,1,-1],
        [0,1,0],2,2,[8,56,40,88],0);
      quads.push(prepare({...q,solid:true,ramp:true}));
    }
  }
  const grid = {w:35,h:25,tile:(...p)=>tiles.get(p.join())??0};
  assert.deepEqual(heights(quads).slice(0,6),[5,4,2,2,1,0]);
  const result = roomsA(227,grid,quads,picture,prepare);
  assert.deepEqual(heights(result),[5,4,3,2,1,0,11,10,9,8,7,6]);
  assert.equal(extraRole(227),'battle');
  assert.equal(typeof regionFor(227),'function');
});

test('early rooms are assigned to battle and leave other rooms alone', () => {
  const quads = Object.freeze([]);
  for (let id=1;id<=410;id++) {
    if (id===203 || (id>=207 && id<=214) || (id>=216 && id<=229)) {
      assert.equal(extraRole(id),'battle');
      assert.equal(regionFor(id),regionFor(227));
    } else {
      assert.equal(roomsA(id,null,quads),quads);
    }
  }
});

function scene(id,w,h,tiles,sources) {
  const grid = {w,h,tile:(...p)=>tiles[p]??0};
  const quads = sources.map(([x,y,z,solid=true],i) => {
    const u = 8+48*i;
    const q = picture([x,y,z+1],[1,0,0],[0,0,-1],[0,1,0],2,2,[u,56,u+32,88],0);
    return prepare({...q,solid});
  });
  const result = regionFor(id)(id,grid,quads.slice(),picture,prepare);
  assert.deepEqual(result.slice(0,quads.length),quads);
  const added = result.slice(quads.length);
  assert.ok(added.some(q=>q.lit));
  for (const q of added) {
    assert.ok(q.detail && q.decal && !q.solid && !q.both);
    for (const [x,y,z] of q.p)
      assert.ok(x>=0 && x<=2*w && z>=0 && z<=2*h && Number.isFinite(y));
    const [u,v] = q.uv[0], [r,b] = q.uv[2];
    assert.ok(u%48>=8 && u<r && r-u<=40-u%48 && v>=56 && b<=88 && b>v);
  }
  return added;
}

test('226 the three gallery landmarks leave the whole two-block slot clear', () => {
  const added = scene(226,43,46,{'16,8,0':1604,'33,32,0':1592},[[33,0,39],[33,0,31],[33,0,25]]);
  for (const [x,z] of [[33,32],[69,78],[13,24]]) {
    const gate = added.filter(q=>Math.abs(q.c[2]-z)<1);
    assert.ok(gate.some(q=>q.lit));
    for (const q of gate)
      assert.ok(q.p.every(p=>p[0]<=x-1) || q.p.every(p=>p[0]>=x+1) || q.p.every(p=>p[1]>2.5));
  }
});

test('214 exactly the pendulum paths carry red cuts, ties clear the bridge', () => {
  const added = scene(214,25,55,{'12,28,2':492,'12,52,0':2864},[[25,0,105],[25,0,57]]);
  const marks = added.filter(q=>q.lit && q.n[1]===1);
  assert.equal(marks.length,64);
  for (let y=7;y<=50;y++) {
    const gap = [7,8,22,24,28,30,34,35,38,42,44,50].includes(y);
    assert.equal(marks.filter(q=>Math.abs(q.c[2]-2*y-1)<.01).length,gap ? 0 : 2);
  }
  for (const q of added)
    assert.ok(q.p.every(p=>p[0]<=22.4) || q.p.every(p=>p[0]>=27.6) ||
      q.p.every(p=>p[1]>=3) || q.p.every(p=>p[1]<.02));
});

test('218 the door remains approachable from both sides of the toy stacks', () => {
  const added = scene(218,30,30,{'19,11,2':369,'19,13,2':369,'19,12,1':3521,'3,27,1':3529},
    [[39,0,25],[35,0,33]]);
  for (const q of added)
    assert.ok(q.p.every(p=>p[1]<.02) || q.p.every(p=>p[2]<24.04));
  for (const s of [-1,1]) assert.ok(added.some(q=>q.lit && q.n[0]===s));
});

test('203 only the raised valance overhangs the door bed, clear of the sprite', () => {
  const added = scene(203,30,30,{'4,12,2':675,'20,22,2':672},[[9,.9,23,false],[41,.9,43,false]]);
  for (const [x,z] of [[9,24],[41,44]]) {
    const frame = added.filter(q=>Math.abs(q.c[0]-x)<2);
    assert.ok(frame.some(q=>q.lit));
    for (const q of frame)
      for (const [u,h,v] of q.p) {
        assert.ok(h>=1 && v<z);
        if (Math.abs(u-x)>1) assert.ok(x===9 && h>4.2 && Math.abs(u-x)<=1.36);
      }
    if (x===9) {
      for (const s of [-1,1])
        assert.ok(frame.some(q=>q.p.some(([u,h])=>s*(u-x)>1.2 && h>5)));
      assert.ok(frame.some(q=>q.lit && q.c[1]>5));
    }
  }
});

test('208 light the two blind turns above head height and leave e42 untouched', () => {
  const added = scene(208,35,35,{'4,11,0':8104,'31,8,0':8104},[[61,0,21],[63,0,21]]);
  for (const q of added)
    assert.ok(q.p.every(([x,y,z])=>y>2 && (x<10 && z<=36+1e-8 || x>60 && z<=30+1e-8)), JSON.stringify(q.p));
  assert.equal(added.filter(q=>q.lit).length,12);
});

// Static-only samples representative of the real anchors. Exercise the
// open water, cross vaults, hedges, elevated landings and sunken channels.
// A lever needs the full cylinder even when its invisible page is active.
test('room silhouettes use local static surfaces and avoid the switches', () => {
  const samples = [
    [203,30,30,{'23,13,0':3200},[[1,0,1],[9,.9,23,false]],41,45,18],
    [207,40,40,{'19,10,0':2048},[[4,3,7],[39,1,4],[3,12,11]],11,7,19],
    [208,35,35,{'5,12,0':1540},[[51,12,15],[27,12,15],[35,0,29]],9,25,7],
    [209,26,30,{'22,8,0':1590},[[3,10,3],[29,1,38],[17,10,29]],47,45,7],
    [210,30,25,{'26,21,0':1589},[[12,11,27],[12,9,27],[6,9,27]],7,11,9],
    [211,30,50,{'23,5,0':3604},[[1,4,27],[3,4,7],[35,4,69]],41,95,8],
    [212,50,35,{'45,28,0':3248},[[1,4,1],[7,0,11],[95,4,63]],91,9,14],
    [213,25,30,{'22,27,0':1556},[[10,3,9],[35,4,25],[33,0,13]],11,7,7],
    [214,25,55,{'12,52,0':2864},[[23,8,1],[22,3,45],[25,0,9]],25,107,8],
    [216,29,28,{'18,14,0':3632},[[9,0,15],[9,1,25],[3,4,37]],11,51,7],
    [217,35,30,{'11,13,0':1569},[[1,4,3],[13,4,59],[62,9,35]],19,13,7],
    [218,30,30,{'17,20,0':1587},[[35,0,33],[1,12,1],[35,0,33]],7,55,9],
    [219,35,30,{'27,25,0':1555},[[47,0,9],[1,8,1],[19,0,21]],51,9,15],
    [220,36,44,{'15,15,0':2940},[[49,6,5],[23,0,13],[49,6,3]],39,71,10],
    [221,30,40,{'4,17,0':3728},[[23,12,5],[23,6,41],[14,3,9]],35,37,12],
    [222,25,30,{'6,25,0':2048},[[15,1,6],[17,0,9],[23,1,40]],29,29,9],
    [223,35,20,{'29,4,0':1597},[[3,8,5],[5,0,9],[49,0,9]],47,17,4],
    [224,30,50,{'9,33,0':1553},[[19,3,18],[11,8,83],[13,0,17]],47,93,16],
    [225,35,35,{'11,31,0':2528},[[19,4,3],[27,4,1],[16,3,3]],5,5,9],
    [226,43,46,{'34,41,0':1587},[[25,8,1],[13,0,19],[65,8,75]],67,65,11],
    [227,35,25,{'27,12,0':0},[[7,5,34],[3,10,3],[3,3,34]],7,11,16],
    [228,34,25,{'29,6,0':1537},[[21,0,27],[13,1,4],[11,-1,10]],9,11,3],
    [229,35,48,{'24,14,0':1543},[[21,1,3],[6,3,7],[21,-1,10]],57,71,8],
  ];
  for (const [id,w,h,tiles,sources,x,z,high] of samples) {
    const added=scene(id,w,h,tiles,sources);
    assert.ok(added.some(q=>q.c[1]>=high),'missing upper tier in '+id);
    for (const q of added) {
      assert.ok(q.n.every(Number.isFinite) && q.lampGain>0);
      const gap = (axis,origin) => {
        const delta=q.p.map(p=>p[axis]-origin);
        return Math.max(0,Math.min(...delta),-Math.max(...delta));
      };
      assert.ok(Math.hypot(gap(0,x),gap(2,z))>=1.5,'over the lever in '+id);
    }
  }
});
