import { test } from 'node:test';
import assert from 'node:assert/strict';
import { duchess } from '../lib/regions/crown/duchess.mjs';

// Minimal VX/VR fixtures. No game files or hardcoded atlas slots.
function picture(b,r,u,n,w,h,[l,t,right,bottom],atlas) {
  const corner = (s,v)=>b.map((p,i)=>p+s*w*r[i]+v*h*u[i]);
  return {p:[corner(-.5,1),corner(-.5,0),corner(.5,0),corner(.5,1)],n,atlas,
    uv:[[l,t],[l,bottom],[right,bottom],[right,t]]};
}
function grid(w,h,tileset,tiles={},blocked=[]) {
  return {w,h,map:{tileset_id:tileset},tile:(x,z,k)=>tiles[[x,z,k]] ?? 0,
    anyPassable:(x,z)=>!blocked.some(([i,j])=>i===x && j===z)};
}
const panel = (x,y,z,n=[0,0,1]) => ({c:[x,y,z],n,atlas:0,uv:[[8,8]]});
const cross = (x,y,z) => [panel(x,y,z),panel(x,y,z,[1,0,0])];
const pair = (x,z,ys=[1,3]) => ys.flatMap(y=>[-1,1].flatMap(s=>
  [panel(x+s,y,z),panel(x,y,z-s,[1,0,0])]));

function build(id,g,colours=[],art=[],lowest=0) {
  const solids = colours.map((c,i)=>({c,solid:true,atlas:0,uv:[[8+i*48,8]]}));
  const first = art[0] ?? panel(1,1,1);
  const immutable = [...solids,{...first,atlas:1},{...first,atlas:2},{...first,n:[0,1,0]}];
  const baseline = structuredClone(immutable);
  const quads = [...immutable,...art];
  const out = duchess(id,g,quads,picture,q=>q);
  assert.deepEqual(out.filter(q=>immutable.includes(q)),baseline);
  const added = out.filter(q=>q.detail);
  for (const q of added) {
    assert.ok(!q.solid && q.decal && !q.both && q.atlas===0);
    for (const [x,y,z] of q.p) assert.ok(x>=0 && x<=g.w*2 && z>=0 && z<=g.h*2 && y>=lowest);
    assert.ok(q.uv.flat().every(Number.isFinite));
    const [a,b,c] = q.p, [x,y,z] = b.map((v,i)=>v-a[i]), [u,v,w] = c.map((d,i)=>d-a[i]);
    assert.ok((y*w-z*v)*q.n[0]+(z*u-x*w)*q.n[1]+(x*v-y*u)*q.n[2]>0, 'front winding');
  }
  return {added,kept:art.filter(q=>out.includes(q))};
}

// Test a player's swept volume, including the interiors of large faces.
// Wholly overhead geometry is deliberately allowed over event paths.
function clear(added,x1,z1,x2=x1,z2=z1) {
  assert.ok(added.length);
  for (const {p} of added) {
    if (p.every(v=>v[1]>=2.35)) continue;
    const free = p.every(v=>v[0]<2*x1+.5) || p.every(v=>v[0]>2*x2+1.5) ||
      p.every(v=>v[2]<2*z1+.5) || p.every(v=>v[2]>2*z2+1.5);
    assert.ok(free,JSON.stringify({p,x1,z1,x2,z2}));
  }
}

test('38 replaces a complete box only on a blocked pair and keeps the entrance and camp clear',()=>{
  const tiles = {'66,37,2':289,'67,37,2':290,'66,33,2':257};
  const g = grid(80,41,38,tiles,[[66,37],[67,37]]);
  const group = [];
  for (const y of [1.7,3.7,5.7,7.7,9.7]) for (const s of [-1,1]) {
    for (const x of y<5 ? [133,135] : [131.01,133,135,136.99])
      group.push(panel(x,y,75+s*.98,[0,0,s]));
    if (y>5) group.push(panel(134+s*3.98,y,75,[s,0,0]));
  }
  const {added,kept} = build(38,g,[],group);
  assert.equal(kept.length,0);
  clear(added,61,35,63,40);
  clear(added,68,17);
  for (const q of added) if (q.p.some(p=>p[1]<3))
    assert.ok(q.p.every(([x,,z])=>x>=132 && x<=136 && z>=74 && z<=76));
  assert.equal(build(38,g,[],group.slice(1)).added.length,0);
  assert.equal(build(38,grid(80,41,38,tiles),[],group).added.length,0);
  assert.equal(build(38,{...g,w:81},[],group).added.length,0);
  assert.equal(build(38,{...g,map:{tileset_id:49}},[],group).added.length,0);
});

test('71 and 72 keep small plants next to the three-wide cup',()=>{
  for (const [id,i,j,tile,base] of [[71,18,30,449,.7],[72,10,14,705,0]]) {
    const g = grid(id===71?90:20,id===71?40:20,38,{[[i,j,2]]:tile},[[i,j]]);
    const x = 2*i+1, z = 2*j+1;
    const group = [1,3,5,7].flatMap(y=>cross(x,y+base,z));
    for (const y of [5,7]) group.push(...pair(x,z,[y+base]).map(q=>({
      ...q,c:q.c.map((u,k)=>k===1 ? u : u*2-(k===0?x:z)),
    })));
    const plant = cross(x-2,1+base,z);
    const {added,kept} = build(id,g,[],[...group,...plant]);
    assert.deepEqual(kept,plant);
    clear(added,i,j+1);
    assert.equal(build(id,g,[],group.slice(0,-1)).added.length,0);
  }
});

test('87–90 keep the four-way junction, painted signs, and the correct exit of each loop',()=>{
  for (const [id,i,j,tile,floor,exit] of [
    [87,14,5,796,3201,[0,15]], [88,26,16,986,3248,[15,29]],
    [89,14,3,907,3296,[29,15]], [90,7,16,428,2048,[15,0]],
  ]) {
    const g = grid(30,30,49,{'15,15,0':floor,[[i,j,2]]:tile},[[i,j],[i+1,j]]);
    const sign = cross(31,1,39);
    const art = id===90 ? [...cross(15,1,33),...cross(15,3,33)] : pair(i*2+2,j*2+1);
    const {added,kept} = build(id,g,[[28,1,3]],[...sign,...art]);
    assert.deepEqual(kept,sign);
    clear(added,14,14,16,16);
    clear(added,...exit);
    assert.equal(build(id,g,[],art).added.length,0);
  }
});

test('74 lowers the milkcap and opens the view of Shisha and the e13 scene',()=>{
  const g = grid(25,30,38,{'12,11,2':984,'13,11,2':985},[[12,11],[13,11]]);
  const colours = [[23,1,12],[25,6,7]];
  const art = [...cross(23,1,23),...pair(26,23),...cross(29,1,25)];
  const {added,kept} = build(74,g,colours,art);
  assert.equal(kept.length,0);
  clear(added,12,12,13,29);
  assert.ok(added.flatMap(q=>q.p).filter(([x,,z])=>x>=24 && x<=28 && z>=21 && z<=25)
    .every(([,y])=>y<1.3));
  assert.equal(build(74,g,colours,art.slice(1)).added.length,0);
});

test('39 and 40 preserve the gate, jumping house, and all six cells of the return path',()=>{
  const village = grid(55,45,39,{'44,34,2':866,'45,34,2':867},[[44,34],[45,34]]);
  const colours = [[37,1,68],[66,3,37],[10,11,9],[31,1,20]];
  const well = pair(90,69,[1,3,5]);
  const {added,kept} = build(39,village,colours,well);
  assert.equal(kept.length,0);
  clear(added,39,30,40,43);
  clear(added,39,0,44,6);
  assert.equal(build(39,village,colours,well.slice(1)).added.length,0);
  const yard = grid(35,30,39,{'14,24,2':854},[[14,24]]);
  const pile = cross(29,1,49);
  const result = build(40,yard,[[22,1,9]],pile);
  assert.equal(result.kept.length,0);
  clear(result.added,17,4,17,28);
  clear(result.added,15,26,20,29);
});

test('73 leaves William, his landing and the knight clear through the whole scripted movement',()=>{
  const g = grid(40,31,38,{'33,17,2':954});
  const {added} = build(73,g,[[45,6,21],[67,0,35],[39,4,15],[3,1,14]]);
  clear(added,20,16,29,17);
  clear(added,20,10,20,17);
  clear(added,5,0,7,17);
});

test('41 porch and 75 columns preserve both sides of the master-key door',()=>{
  const g = grid(31,37,40,{'12,21,2':478,'18,21,2':478},[[12,21],[18,21]]);
  const porch = [];
  for (const s of [-1,1]) for (const y of [1,3,5,7]) {
    for (const x of y===7 ? [25.01,27,29,31,33,35,36.99] : [25.01,36.99])
      porch.push(panel(x,y,43+s*.98,[0,0,s]));
    porch.push(panel(31+s*6.98,y,43,[s,0,0]));
  }
  const colours = [[29,6,19],[25,3,14],[39,6,35],[27,3,50]];
  const {added,kept} = build(41,g,colours,porch);
  clear(added,14,21,16,35);
  assert.deepEqual(kept,porch.filter(q=>q.n[2]!==1 && q.c[1]<6));
  assert.equal(build(41,g,colours,porch.slice(1)).added.length,0);
  const inside = grid(35,70,41,{'16,60,0':1541,'14,62,2':778,'18,62,2':821},[[14,62],[18,62]]);
  const pillars = [...cross(29,1,125),...cross(29,3,125),...[1,3,5,7].flatMap(y=>cross(37,y,125))];
  const hall = build(75,inside,[[26,7,9],[31,0,119],[33,0,119],[21,0,127]],pillars);
  clear(hall.added,15,55,17,69);
  assert.equal(hall.kept.length,0);
});

test('18, 76–79 and 200 leave the narrow side exits and portrait accessible',()=>{
  const rooms = [
    [18,grid(22,20,27,{'8,18,0':1619}),[[9,1,22],[19,0,27],[15,4,17]],[[8,13,8,19]]],
    [76,grid(23,35,41,{'15,22,2':731}),[[17,6,5],[27,1,10]],
      [[0,7,5,7],[0,28,13,28],[18,16,22,16],[15,22],[5,3]]],
    [77,grid(20,45,41,{'18,37,0':4049}),[[17,1,10],[16,1,7],[29,1,70],[17,11,34]],
      [[7,5,19,5],[7,2,7,7],[17,20,19,20],[17,37,19,37]]],
    [78,grid(25,35,41,{'5,33,2':190}),[[16,1,13],[19,1,8],[37,1,8]],
      [[5,33],[16,28,24,28],[19,8,24,8]]],
    [79,grid(35,45,41,{'16,7,2':849}),[[30,1,7],[36,1,7]],
      [[11,18,13,18],[11,33,13,33],[16,6,16,10]]],
    [200,grid(20,30,31,{'1,12,0':1591}),[[13,0,23],[13,1,20]],[[0,12,16,12]]],
  ];
  for (const [id,g,colours,exits] of rooms) {
    const {added} = build(id,g,colours);
    for (const path of exits) clear(added,...path);
    assert.equal(build(id,g,colours.slice(1)).added.length,0);
  }
});

test('78 keeps the buried feet of the cauldrons at the original map depth',()=>{
  const g = grid(25,35,41,{'5,33,2':190,'10,6,2':845,'11,6,2':846},[[10,6],[11,6]]);
  const art = pair(22,13,[.4375,2.4375]);
  const {added,kept} = build(78,g,[[16,1,13],[19,1,8],[37,1,8]],art,-.5625);
  assert.equal(kept.length,0);
  assert.equal(Math.min(...added.flatMap(q=>q.p.map(([,y])=>y))),-.5625);
  clear(added,12,6,12,10);
});

test('80 cooks, Margaret and the two escorts can move around the serving area',()=>{
  const tiles = {'15,20,2':584,'18,22,2':845,'19,22,2':846,'20,22,2':843,'21,22,2':844};
  const g = grid(30,30,42,tiles,[18,19,20,21].map(x=>[x,22]));
  const colours = [[17,6,31],[27,1,38],[33,6,35],[33,6,33],[25,6,35],[21,6,33]];
  const first = pair(38,45,[.4375,2.4375]), second = pair(42,45,[.4375,2.4375]);
  const {added,kept} = build(80,g,colours,[...first,...second]);
  assert.equal(kept.length,0);
  clear(added,14,19,16,29);
  clear(added,21,13,21,19);
  assert.deepEqual(build(80,g,colours,[...first.slice(1),...second]).kept,first.slice(1));
  assert.deepEqual(build(80,grid(30,30,42,tiles),colours,first).kept,first);
});

test('81 and 19 frame the three gates without obstructing the approach to e8',()=>{
  const g = grid(37,20,45,{'3,4,0':1550,'23,9,2':358},[[23,8]]);
  const colours = [[8,1,25],[29,1,28],[7,0,29],[57,6,29]];
  for (const id of [81,19]) {
    const {added} = build(id,g,colours);
    clear(added,3,1,3,14);
    clear(added,3,14,23,14);
    clear(added,23,9,23,14);
  }
});

test('82 keeps both colours of hearts and the shaft clear along its full drop',()=>{
  const g = grid(40,37,46,{'12,1,2':540,'10,0,2':50,'15,1,2':58});
  const colours = [[21,60,1],[19,60,3],[13,4,1],[19,60,1],[25,20,29]];
  const {added} = build(82,g,colours);
  const hearts = added.filter(q=>q.uv[0][0]===8 || q.uv[0][0]===56);
  assert.deepEqual(hearts.map(q=>[q.n[0],q.lit]),[[1,true],[-1,false]]);
  for (const {p} of added) {
    assert.ok(p.every(v=>v[0]<24.5) || p.every(v=>v[0]>25.5) ||
      p.every(([,y,z])=>y>=48-z+2.35));
  }
});

test('42 lays the nine dishes flat and preserves upright props beside the cake',()=>{
  const g = grid(61,50,44,{'15,38,2':248,'25,39,2':287});
  const colours = [[1,4,17],[101,4,1],[99,0,35],[85,4,61]];
  const table = [77,79].flatMap(z=>Array.from({length:11},(_,i)=>cross(31+2*i,2,z)).flat());
  table.push(...cross(31,4,77));
  const {added,kept} = build(42,g,colours,table);
  assert.equal(kept.length,24);
  assert.ok(kept.every(q=>q.c[0]!==31 || q.c[2]!==77));
  const dishes = added.filter(q=>q.p.every(([,y])=>y===1.196));
  assert.equal(dishes.length,9);
  assert.ok(dishes.every(q=>q.n[1]===1 && !q.lampGain));
  clear(added,1,29,12,30);
  clear(added,26,36,26,41);
  assert.deepEqual(build(42,g,colours,table.slice(1)).kept,table.slice(1));
});

test('83 preserves the cake approach and 84 only replaces complete pendant lights',()=>{
  const g = grid(45,65,44,{'21,46,2':775});
  const {added} = build(83,g,[[35,4,91],[33,4,25],[13,4,73],[6,1,5]]);
  clear(added,22,32,22,50);
  const path = grid(60,30,44,{'8,14,2':221,'6,28,0':3704});
  const colours = [[33,4,11],[39,4,41],[9,4,21]];
  const art = [...cross(17,3,29),...cross(17,5,29)];
  const result = build(84,path,colours,art);
  assert.equal(result.kept.length,0);
  clear(result.added,5,18,6,28);
  clear(result.added,8,14);
  clear(result.added,54,18,54,29);
  assert.deepEqual(build(84,path,colours,art.slice(1)).kept,art.slice(1));
});

test('115 and 116 keep the inn entrance and the seated knight accessible',()=>{
  const outside = grid(23,21,59,{'11,11,2':316});
  const porch = build(115,outside,[[18,11,13],[23,0,23],[21,1,22],[25,10,15]]);
  clear(porch.added,11,11,11,19);
  const inside = grid(30,30,59,{'12,22,2':89});
  const inn = build(116,inside,[[37,0,31],[27,4,13],[45,4,9],[55,0,17]]);
  clear(inn.added,12,22,17,28);
});
