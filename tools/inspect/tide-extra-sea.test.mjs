import { test } from 'node:test';
import assert from 'node:assert/strict';
import { regionFor, extraRole } from '../lib/regions/index.mjs';
import { coast } from '../lib/regions/tide/coast.mjs';
import { sea } from '../lib/regions/tide/sea.mjs';
import { hotel } from '../lib/regions/tide/hotel.mjs';

function picture(base, right, up, n, w, h, [u,v,r,b], atlas) {
  const point=(s,t)=>base.map((a,i)=>a+s*w*right[i]+t*h*up[i]);
  return {p:[point(-.5,1),point(-.5,0),point(.5,0),point(.5,1)],
    uv:[[u,v],[u,b],[r,b],[r,v]],atlas,n,solid:false};
}
function prepare(q) {
  q.c=[0,1,2].map(i=>q.p.reduce((sum,p)=>sum+p[i]/4,0));
  return q;
}
function source(c,i=0) {
  const l=8+48*i;
  return {c,atlas:0,n:[0,1,0],solid:true,uv:[[l,8],[l,40],[l+32,40],[l+32,8]]};
}
function build(id,tiles,swatches,extra=[],passable=()=>false) {
  const grid={tile:(x,y,k)=>tiles[[x,y,k]]??0,anyPassable:passable};
  const input=[...swatches.map(source),...extra];
  const run=(g,qs)=>regionFor(id)(id,g,[...qs],picture,prepare);
  const out=run(grid,input);
  assert.deepEqual(run(grid,input.slice(0,-1)),input.slice(0,-1),'incomplete source');
  assert.deepEqual(run({...grid,tile:()=>0},input),input,'changed tiles');
  const added=out.filter(q=>q.detail);
  assert.ok(added.length>0);
  for (const q of added) {
    assert.ok(q.decal && !q.solid && q.p.flat().every(Number.isFinite));
    assert.ok(Math.hypot(...q.n)>0);
    for (const [u,v] of q.uv) assert.ok(u%48>=8 && u%48<=40 && v>=8 && v<=40);
  }
  if (id!==199) {
    assert.ok(added.some(q=>q.lit));
    assert.deepEqual(out.filter(q=>q.solid),input.filter(q=>q.solid));
  }
  return {out,added,points:added.flatMap(q=>q.p)};
}

test('the sea and the hotel stay inside coast',()=>{
  const input=[];
  for (const id of [10,11,28,112,114,117,118,119,120,122,123,124,125,140,199]) {
    assert.equal(regionFor(id),coast);
    assert.equal(extraRole(id),undefined);
  }
  for (const id of [11,28,117,139,141,196,197,201,49]) {
    assert.equal(sea(id,null,input),input);
    assert.equal(hotel(id,null,input),input);
  }
});

test('10 leaves the entire diagonal ride free, including both boarding cells',()=>{
  const {points,added}=build(10,{'13,8,2':255,'13,77,2':255,'13,48,0':8000},
    [[72,141,17],[70,145,17],[23,8,161],[31,138,17]]);
  for (const [x,y,z] of points) {
    assert.ok(z>=17.5 && z<=154.5 && x>=21.9 && x<=32.1);
  }
  for (const q of added) {
    if (q.p.every(([x])=>x<25.3) || q.p.every(([x])=>x>28.7)) continue;
    for (const [,y,z] of q.p) assert.ok(y<(154-z)*138/136);
  }
});

test('118 marks the upper turn and the temple on separate levels',()=>{
  const tiles={'17,4,2':322,'5,4,0':2847,'29,3,2':173};
  for (const row of [9,14,19,29]) tiles[[11,row,0]]=2849;
  const {added,points}=build(118,tiles,[[34,1,9],[34,3,9],[59,4,7],[19,4,41],[39,4,57],[7,4,63]]);
  for (const [x,y,z] of points) {
    if (Math.abs(x-11)<.76) assert.ok(y>6.3);
    if (Math.abs(x-35)<.76) assert.ok(y>2.3);
  }
  for (const row of [9,14,19,29])
    assert.ok(added.some(q=>q.lit && Math.abs(q.c[2]-2*row-1)<.3));
});

for (const [id,tiles,swatches] of [
  [120,{'25,13,0':2897},[[61,4,17],[27,4,13],[13,4,17]]],
  [122,{'26,12,0':2897},[[1,4,13],[27,4,17],[17,4,13]]],
  [123,{'24,12,0':2849},[[13,4,7],[17,4,5],[21,4,7]]],
  [140,{'11,17,2':588,'20,4,2':173},[[7,4,5],[15,4,1],[41,4,9]]],
]) test(id+' keeps the approach and the return clear',()=>{
  const {points}=build(id,tiles,swatches);
  for (const [x,y,z] of points) {
    if (y>2.3) continue;
    if (id===140) assert.ok(Math.abs(x-23)>.72);
    else for (const row of id===120?[27]:id===122?[25]:[25,45])
      assert.ok(Math.abs(z-row)>.72);
  }
});

test('119 uses only the temple relief in front of the entrance',()=>{
  const marble={...source([49,3,61.98]),solid:false,n:[0,0,1]};
  const {points}=build(119,{'25,47,1':2192},[[50,1,95]],[marble]);
  for (const [x,y,z] of points) assert.ok(z<96 && (y>2.3 || Math.abs(x-51)>.72));
});

test('124 sets the painted doorway back, preserving the threshold and the rear wall',()=>{
  const door=prepare(picture([25,0,30],[1,0,0],[0,1,0],[0,0,1],2,2,[8,8,40,40],0));
  const {out,points}=build(124,{'12,14,2':108,'12,13,2':100},
    [[24,3,29],[24,1,29],[113,8,17],[25,2,29]],[door],()=>true);
  assert.ok(!out.includes(door));
  assert.ok(out.some(q=>q.decal && q.c[0]===25 && Math.abs(q.c[2]-28.04)<.001));
  const lining=out.find(q=>q.decal && q.n[1]===-1 && q.c[0]===25 && q.c[2]<30);
  assert.deepEqual(lining.p.map(([x,,z])=>[x,z]),[[24,30.015],[24,28],[26,28],[26,30.015]]);
  const lintel=out.find(q=>q.decal && q.n[2]===1 && q.c[2]===30.015 && q.c[0]===25);
  assert.deepEqual(lintel.p.slice(1,3),[lining.p[0],lining.p[3]]);
  for (const [x,y,z] of points) if (y<1.98 && z>28.1) assert.ok(Math.abs(x-25)>.65);
});

test('125 leaves the walrus, both lift exits and all three return cells free',()=>{
  const {points}=build(125,{'13,8,2':173,'3,13,0':1576,'14,22,0':1559},
    [[27,0,19],[11,1,24],[27,1,18]]);
  for (const [x,y,z] of points) if (y<2.2) {
    assert.ok(z<30 || x>10);
    assert.ok(z<44 || Math.abs(x-29)>2.6);
    assert.ok(Math.abs(x-29)>1.6);
  }
});

test('114 does not paint a door over e28 or block the monster and the four contacts',()=>{
  const {points}=build(114,{'25,2,0':7096,'25,3,1':3028,'35,6,0':1536},
    [[51,1,6],[103,4,7],[87,4,7]]);
  for (const [x,y,z] of points) if (y<2.55) {
    assert.ok(Math.abs(x-51)>1.4 || z>=9);
    assert.ok(z<12 || Math.abs(x-71)>4);
    if (y<2 && z>14.42) assert.ok(Math.abs(x-65)>.63 && Math.abs(x-77)>.63);
  }
});

test('112 preserves the reception fork and e13 under the return cell',()=>{
  const {points}=build(112,{'26,12,2':370,'23,14,0':7101,'29,14,0':7097},
    [[47,1,30],[47,4,27],[51,4,13]]);
  for (const [x,y,z] of points) if (y<2.1) {
    if (y<2) assert.ok(z<30 || z>32);
    assert.ok(Math.abs(x-85)>.95);
    assert.ok(Math.abs(x-53)>.95 || z<27);
  }
});

test('199 frees the sightline to e2 without changing the bed support or any transfer',()=>{
  const bed=[];
  for (const x of [41,43]) for (const z of [19,21]) {
    bed.push(prepare(picture([x,.9,z-1],[1,0,0],[0,0,1],[0,1,0],2,2,[8,8,40,40],0)));
    for (const d of [-1,1])
      bed.push(prepare(picture([x,0,z+d],[1,0,0],[0,1,0],[0,0,d],2,.9,[8,8,40,40],0)));
  }
  const {out,points}=build(199,{'21,7,2':472,'21,9,2':338,'21,10,2':346,'21,7,0':7090,'21,12,0':1556},
    [[39,1,18],[43,4,15],[47,4,13],[41,0,19],[41,0,21],[43,0,19],[43,0,21]],bed);
  assert.ok(out.some(q=>q.lit && q.c[1]>2.25 && q.c[2]>18));
  const tops=out.filter(q=>!q.solid && !q.detail && q.n[1]===1);
  assert.equal(tops.length,4);
  assert.ok(tops.every(q=>q.decal && q.c[1]<.8 && Math.round(q.c[1])===1));
  for (const [x,y,z] of points) if (y<2.2)
    for (const [u,v] of [[43,25],[45,19],[43,23],[81,23]])
      assert.ok(Math.abs(x-u)>.7 || Math.abs(z-v)>.7);
});

for (const [id,tiles,swatches,width,depth] of [
  [120,{'10,9,2':46,'25,13,0':2897},[[27,4,13],[33,4,13],[13,4,17],[53,4,17]],62,50],
  [122,{'10,9,0':2898,'26,12,0':2897},[[27,4,17],[13,4,13],[5,4,13],[33,4,17]],62,50],
  [123,{'18,11,1':3533,'24,12,0':2849},[[47,4,17],[9,4,7],[49,4,37],[25,0,27],[21,4,5]],60,50],
  [140,{'12,4,2':23,'11,17,2':588},[[39,0,15],[9,4,5],[43,4,11],[29,0,33],[3,4,11]],48,40],
]) test(id+' keeps the reef crown above the approaches and patrols',()=>{
  const {points,added}=build(id,tiles,swatches);
  assert.ok(points.some(([,y])=>y>11));
  for (const [x,y,z] of points) {
    assert.ok(x>0 && x<width && y>2.5 && z>0 && z<depth);
    if (id===140) assert.ok(z>4);
  }
  if (id===123) {
    assert.ok(added.some(q=>q.lit && Math.abs(q.c[0]-27)<4.3 && Math.abs(q.c[2]-21)<4.3));
    assert.ok(added.some(q=>q.lit && q.c[0]>50 && Math.abs(q.c[2]-45)<.4));
  }
});

test('117 spans both walls of the channel, keeping the two ends and the path below open',()=>{
  const {added,points}=build(117,{'9,57,0':7962,'39,55,2':699,'48,52,0':2912},
    [[65,4,115],[77,0,113],[95,4,95],[45,4,119],[57,4,119],[25,4,113],[99,0,99]]);
  assert.ok(added.some(q=>q.lit && q.c[1]>20 && q.c[2]<90));
  for (const [x,y,z] of points) {
    assert.ok(x>0 && x<100 && z>0 && z<120);
    if (z>115 && x<48 && y<2.15) assert.ok(Math.abs(z-117)>.65);
    if (x>=77 && z>103 && z<108) assert.ok(y>3.6);
  }
});

test('118 marks all four passages, without placing a beacon in a channel',()=>{
  const {added,points}=build(118,{'33,9,0':2849,'15,27,1':3124,'17,4,2':322},
    [[17,4,43],[25,4,21],[33,12,1],[31,0,55],[37,4,53],[39,4,57],[7,4,63],[11,4,31]]);
  assert.ok(added.some(q=>q.lit && q.c[0]<12 && q.c[2]<8 && q.c[1]>6));
  for (const [x,y,z] of points) if (z<10 && x<25 && y<6.2) {
    assert.ok(Math.abs(z-9)>.7);
    assert.ok(Math.abs(x-11)>.7);
  }
  for (const row of [19,29,39,59]) {
    assert.ok(added.some(q=>q.lit && q.c[0]<16 && Math.abs(q.c[2]-row)<.4));
    for (const [x,y,z] of points) if (y<2.2 && x<28) assert.ok(Math.abs(z-row)>.65);
  }
});

test('119 keeps the rose above the vanishing seal and the vault out of the nave',()=>{
  const marble={...source([49,3,61.98]),solid:false,n:[0,0,1]};
  const {points}=build(119,{'25,25,1':2212,'25,44,1':2192},
    [[48,1,51],[41,6,55],[40,3,65]],[marble]);
  assert.ok(points.every(([,y])=>y<5.58),'below the slate ceiling and its lowest beam');
  assert.ok(points.some(([,y,z])=>z<51 && y>5.25));
  assert.ok(points.some(([x,y,z])=>z>70 && Math.abs(x-51)<.4 && y>4.8));
  for (const [x,y,z] of points) if (y<2.2) assert.ok(z>60 && Math.abs(x-51)>4);
});

test('112 hangs the clock and lighting above the counter, clear of the SEN fork',()=>{
  const {points,added}=build(112,{'26,12,2':370,'23,14,0':7101,'29,14,0':7097,
    '42,11,1':3026,'7,12,1':3052},
    [[47,1,30],[47,4,27],[49,4,13],[11,0,17],[51,4,13]]);
  assert.ok(added.some(q=>q.lit && q.c[0]===53 && q.c[1]>2.3));
  for (const [x,y,z] of points) {
    assert.ok(y<4.1);
    if (y<2.1 && z>30.33 && z<31.67) assert.ok(x<46 || x>60,[x,y,z].join());
    if (y<2.1 && z>34) assert.ok(Math.abs(x-53)>.75);
  }
});

test('114 keeps the lamps below deck and the tear open along the creature route',()=>{
  const {points,added}=build(114,{'25,2,0':7096,'25,3,1':3028,'35,6,0':1536,
    '49,22,1':3052,'38,7,1':3041},
    [[51,1,6],[103,4,7],[105,4,7],[83,4,7],[25,4,3],[87,4,7]]);
  assert.ok(added.filter(q=>q.lit).every(q=>q.c[1]<3.6));
  for (const [x,y,z] of points) {
    assert.ok(z>=0 && z<=48);
    if (y>2.2) continue;
    if (z<14.4 && z>10) assert.ok(Math.abs(x-71)>2);
    if (z>=14.4 && z<18) assert.ok(x<64 || x>78,[x,y,z].join());
    if (z<8) assert.ok(Math.abs(x-51)>1.35);
  }
});

test('10 keeps counterweights outside the tracks and the upper entry open',()=>{
  const {points}=build(10,{'31,8,1':3556,'13,92,2':152,'13,45,0':8000},
    [[9,8,175],[27,0,159],[27,0,191],[69,146,17],[17,146,163]]);
  for (const [x,y,z] of points) {
    assert.ok(x>0 && x<80 && z>0 && z<200);
    if (z>18 && z<154) assert.ok(Math.abs(x-27)>1.68);
    if (y>=138 && y<140.14 && z>16.3 && z<17.7) assert.ok(x>64 || x<26);
    if (y<2.1 && z>154) assert.ok(Math.abs(x-27)>.78);
  }
});

test('124 leaves the widened gallery, the cranes and the eastern turn walkable',()=>{
  const {points}=build(124,{'53,4,0':1555,'41,24,0':1563,'12,32,0':1561},
    [[103,12,73],[63,1,78],[51,1,74],[103,8,59],[11,8,49],[37,0,89],[63,10,71]]);
  assert.ok(points.some(([x,y,z])=>x<10 && z>80 && y>11));
  for (const [x,y,z] of points) {
    if (x>102 && z>22.3 && z<25.7) assert.ok(y>2.1);
    assert.ok(x>=0 && x<116 && z>0 && z<100);
    if (y>=2.1) continue;
    if (x<34 && z>30) assert.ok(x<20.3 || x>(z<40?29.7:27.7));
    if (x>=106 && z<10) assert.ok(Math.abs(z-9)>.72);
    if (z>76.35) assert.fail('crane hook too low');
  }
});

test('125 places the bronze wheel above the merchant without narrowing the lift lobby',()=>{
  const {points}=build(125,{'18,11,2':173,'3,16,0':1576,'14,22,0':1559},
    [[29,0,17],[9,0,29],[27,1,18],[13,12,31]]);
  assert.ok(points.some(([,y])=>y>15));
  for (const [x,y,z] of points) {
    assert.ok(z>0 && z<48);
    if (y<2.16 && z>=25) assert.ok(x<6.3 || x>9.7);
    if (Math.abs(x-29)<2 && z<24) assert.ok(y>3.5);
  }
});

test('the ship graveyard keeps the lift, Dagon crossing and original seabed open',()=>{
  const {points}=build(11,{'31,8,2':104,'61,39,0':1536,'51,31,2':673},
    [[17,0,11],[95,6,31],[139,6,35],[92,7,7],[77,12,1],[139,6,37]]);
  assert.ok(points.every(([x,y,z])=>x>0 && x<140 && z>0 && z<100 && y>=0));
  assert.ok(points.some(([x,y,z])=>x>96 && z>88 && y>14));
  assert.ok(points.some(([x,y,z])=>x>103 && z<43 && y>17));
  assert.ok(!points.some(([x,,z])=>x>120 && x<126 && z>77 && z<84));
  assert.ok(!points.some(([x,y,z])=>x>78 && x<126 && z>50 && z<58 && y<3));
});

test('the shell banks and kelp flank both sides of the oyster passage',()=>{
  const {points}=build(28,{'4,11,0':7960,'24,13,2':173,'3,15,0':2960},
    [[35,4,11],[61,4,17],[25,4,17],[43,0,41],[17,4,41],[61,4,37]]);
  assert.ok(points.every(([x,y,z])=>x>0 && x<62 && z>0 && z<60 && y>2.2));
  assert.ok(points.some(([x,y,z])=>x<26 && z<24 && y>12));
  assert.ok(points.some(([x,y,z])=>x>38 && z>39 && y>8));
});
