import { test } from 'node:test';
import assert from 'node:assert/strict';
import { late } from '../lib/art/late.mjs';

function scene(id,w,h,tileset,tiles,anchors,art=[]) {
  const cells=new Map(tiles.map(([x,y,l,t])=>[[x,y,l].join(),t]));
  const grid={w,h,map:{tileset_id:tileset},tile:(...cell)=>cells.get(cell.join())??0};
  const source=anchors.map((c,i)=>({c,solid:true,atlas:0,uv:[[8+48*i,8]]}));
  source.push(...art,{detail:true,atlas:0},{atlas:2});
  function picture(base,right,up,n,width,height,[l,t,r,b],atlas) {
    const point=(x,y)=>base.map((v,i)=>v+right[i]*width*x+up[i]*height*y);
    return {n,atlas,solid:false,p:[point(-.5,1),point(-.5,0),point(.5,0),point(.5,1)],
      uv:[[l,t],[l,b],[r,b],[r,t]]};
  }
  const run=()=>late(id,grid,structuredClone(source),picture,q=>q);
  const built=run();
  assert.deepEqual(built.slice(0,source.length),source);
  const extra=built.slice(source.length);
  assert.ok(extra.length>0 && extra.length<1200);
  const surfaces=new Set();
  for (const q of extra) {
    assert.ok(q.detail && q.decal && !q.solid && !q.both && q.atlas===0);
    assert.ok(q.p.flat().every(Number.isFinite));
    // Adjacent beams may share a cap with opposite normals.
    const points=q.p.map(point=>point.map(v=>Math.round(v*10000)).join());
    const surface=q.n.map(v=>Math.round(v*1000)).join()+'|'+points.sort().join('/');
    assert.ok(!surfaces.has(surface), 'overlapping face on map '+id);
    surfaces.add(surface);
    const delta=i=>q.p[i].map((n,k)=>n-q.p[1][k]);
    const [a,b,c]=delta(2), [d,e,f]=delta(0);
    const normal=[b*f-c*e,c*d-a*f,a*e-b*d];
    assert.ok(normal.reduce((sum,u,i)=>sum+q.n[i]*u,0)>0, 'inverted or flat face: '+q.p[0]);
    assert.ok(q.p.every(([x,,z])=>x>=-1e-6 && x<=2*w+1e-6 && z>=-1e-6 && z<=2*h+1e-6));
    assert.ok(q.uv.every(([u,v])=>u>=8 && (u-8)%48<=32 && v>=8 && v<=40));
  }
  cells.clear();
  assert.deepEqual(run(),source);
  return extra;
}

function clear(quads,x1,x2,y,z1,z2) {
  for (const {p} of quads) {
    assert.ok(p.every(a=>a[1]>=y) || p.every(a=>a[0]<=x1) || p.every(a=>a[0]>=x2)
      || p.every(a=>a[2]<=z1) || p.every(a=>a[2]>=z2), JSON.stringify(p));
  }
}

test('30 intake centre line stays open and carriers clear the sorting floor',()=>{
  const q=scene(30,70,30,50,[[36,27,0,1539],[54,9,2,40]],
    [[58,1,15],[58,3,15],[41,1,32],[129,4,25]]);
  clear(q,72.5,75.5,2.45,38,60);
  clear(q,86,114,2.54,14,24);
});

test('61 ribs stay above head level, north lever and encounter untouched',()=>{
  const q=scene(61,45,60,31,[[21,46,0,1544],[18,6,2,780]],
    [[12,3,89],[12,1,89],[13,0,89]]);
  clear(q,0,90,2.3,0,120);
  clear(q,0,90,6,0,44);
});

test('77 pediments stay against the blind ends, including the return to the stairs',()=>{
  const q=scene(77,20,45,41,[[7,6,0,1550],[6,2,0,1548]],
    [[17,1,10],[16,1,7],[17,11,34],[17,4,7]]);
  clear(q,12,40,4,4.4,15.6);
});

test('33 flying buttresses and lantern clear the doorway and gargoyles',()=>{
  const q=scene(33,70,100,29,[[36,7,2,892],[36,18,0,3235]],
    [[57,5,20],[57,1,20],[73,10,9],[67,10,9]]);
  clear(q,61,85,9.5,14,32);
  assert.ok(q.some(a=>a.p.some(p=>p[1]>29)));
});

test('62 upper ribs stay above the altar event cells and inside the raised ceiling',()=>{
  const q=scene(62,49,32,32,[[28,5,2,531],[18,9,2,791]],
    [[49,1,10],[34,1,15],[34,3,15],[33,4,5]]);
  clear(q,34,64,3.2,10,64);
  clear(q,56,58,5,10.2,15);
  assert.ok(q.every(a=>a.p.every(p=>p[1]<12)));
});

test('37 tree line stays clear of the cascade, bird and water',()=>{
  const q=scene(37,65,65,34,[[44,46,2,241],[46,37,0,2675]],
    [[91,3,76],[95,1,76],[119,3,110],[119,1,110]]);
  clear(q,91,95,30,65,80);
  clear(q,0,130,30,79,130);
});

test('35 and 36 trellises keep both guards and the one-cell palace transfer accessible',()=>{
  const a=scene(35,60,70,68,[[11,68,0,3216]],[[22,3,129],[79,0,7],[23,5,68]]);
  clear(a,19,29,7,119,128);
  clear(a,22.2,25.8,3,128,140);
  const b=scene(36,25,35,70,[[11,33,0,4048]],[[22,3,65],[23,10,5],[23,0,13]]);
  clear(b,22.2,23.8,3,54,70);
});

test('135 wainscot and banners on the lower aisle do not cross the staircase',()=>{
  const q=scene(135,30,35,71,[[14,19,2,960],[14,24,2,976]],
    [[3,12,11],[1,1,36],[3,12,13]]);
  clear(q,26.5,33.5,-6,58,70);
  clear(q,0,60,12,36,57.8);
});

test('39 thatch leaves the well square open, 41 upper floor is entirely over the wings',()=>{
  const a=scene(39,55,45,39,[[31,33,2,717],[44,34,2,866]],
    [[37,1,68],[66,3,37],[10,11,9],[31,1,20]]);
  clear(a,0,110,7,0,90);
  clear(a,76,96,20,66,90);
  const b=scene(41,31,37,40,[[12,21,2,478],[18,21,2,478]],
    [[29,6,19],[25,3,14],[39,6,35],[27,3,50],[17,3,46],[17,5,46]]);
  clear(b,0,62,5.8,0,74);
  clear(b,26,36,12,41,74);
});

test('82 lower tunnel keeps the exit, ladders and full walking height',()=>{
  const q=scene(82,40,37,46,[[38,32,2,554],[12,1,2,540]],
    [[13,4,1],[19,60,1],[25,20,29],[71,1,64]]);
  clear(q,0,80,2.5,0,74);
  clear(q,0,80,60,0,63);
});

test('86 and 93 canopies leave side alleys open, 95 pipe collars clear the grating',()=>{
  const a=scene(86,70,88,47,[[1,18,0,2432]],[[103,1,106],[121,7,162],[115,1,26]]);
  clear(a,0,30,3,34.4,43.6);
  clear(a,30,40,12,26,44);
  const b=scene(93,45,55,47,[[1,46,2,774]],[[31,0,19],[54,1,61]]);
  clear(b,0,64,2.2,88.4,97.6);
  clear(b,10,14,6,84,90);
  clear(b,36,44,6,84,90);
  const c=scene(95,50,32,50,[[3,1,0,1538],[5,1,0,6160]],[[6,3,3],[6,1,3]]);
  clear(c,6.45,9.55,2.25,0,14);
});

test('42 roof bridges the two gates and keeps the approach and the green pool open',()=>{
  const q=scene(42,61,50,44,[[7,29,2,554],[3,31,0,4498]],
    [[1,4,17],[101,4,1],[99,0,35],[85,4,61]]);
  clear(q,0,122,3.2,0,100);
});

test('65 execution lane stays open during both stage movements',()=>{
  const jamb=[1,3,5,7].map((y,i)=>({c:[41,y,199.98],n:[0,0,1],solid:false,atlas:0,uv:[[8+i*48,8]]}));
  const q=scene(65,45,110,34,[[13,104,2,465],[1,103,2,774]],[],jamb);
  clear(q,0,30,3.7,198,216);
});

test('276 portal clears the threshold and stays away from Prickett',()=>{
  const q=scene(276,30,20,41,[[16,5,1,4324],[15,18,1,4328]],
    [[29,1,10],[31,3,10],[33,5,10]]);
  clear(q,28.4,31.6,2.8,32,40);
  clear(q,0,60,6,0,31.8);
});

test('45 the clock and the approach stay out of the conductor and train area',()=>{
  const q=scene(45,40,50,91,[[38,45,1,3940],[16,10,2,368]],
    [[37,7,24],[53,7,24],[57,10,55],[33,0,27]]);
  clear(q,0,80,16,0,62);
  clear(q,26.5,35.5,3,64,84);
  clear(q,69,80,3,90.5,93.5);
});

test('63 beams stop short of the entrance and 64 cables leave all four exits open',()=>{
  const a=scene(63,55,55,137,[[17,53,0,7552],[18,51,0,1544]],[[36,1,107],[36,3,107]]);
  clear(a,36.32,37.68,2.4,90,110);
  const b=scene(64,40,30,34,[[2,12,2,395],[18,17,2,395]],[[3,0,29],[47,0,13]]);
  clear(b,0,48,3,26,34);
  clear(b,41,48,14,0,30);
});

test('137 frames only the entrance. 147 leaves fire and wind events at full height',()=>{
  const a=scene(137,21,33,73,[[10,12,2,217],[10,17,2,984]],
    [[11,1,28],[21,12,21],[17,4,29],[18,3,31]]);
  clear(a,18.6,23.4,3.2,56,66);
  clear(a,0,42,12,0,55.9);
  const b=scene(147,70,70,75,[[65,50,0,6616],[65,54,0,6148]],
    [[133,3,102],[133,1,102],[133,3,108],[133,1,108]]);
  clear(b,0,110,3.6,0,140);
  clear(b,110,140,2.5,102.3,107.7);
});

test('172 drawings stay on the south wall, clear of the original bed and its rails',()=>{
  const q=scene(172,25,20,99,[[7,14,2,776],[10,16,0,3004]],
    [[11,6,9],[13,6,11],[11,6,7],[25,3,34]]);
  clear(q,0,22,8,0,40);
  clear(q,0,50,8,0,33.56);
});

test('78 web strands occupy the high corner, 92 return pipes clear the -4 entry',()=>{
  const a=scene(78,25,35,41,[[4,28,2,156],[5,33,2,190]],
    [[16,1,13],[9,0,45],[37,1,8]]);
  clear(a,8.34,34,2.16,44,70);
  const b=scene(92,40,20,48,[[8,15,2,799],[7,18,0,4048]],
    [[17,-4,29],[14,-1,35],[14,-3,35]]);
  clear(b,14,34,-1.6,18,40);
});

test('104 leaves the full clearing and approach to the tree open',()=>{
  const tree=Array.from({length:12},(_,i)=>({c:[29,2*i+1,31.98],n:[0,0,1],atlas:0,uv:[[8+i*48,8]]}));
  const q=scene(104,30,30,67,[[14,28,0,2048],[14,15,2,748]],[],tree);
  clear(q,0,60,24,0,50);
  clear(q,26.8,31.2,2.28,50,60);
});

test('138 gilding keeps the treasure hall and golden path unobstructed',()=>{
  const q=scene(138,30,30,72,[[14,28,0,3232],[14,15,2,182]],[[29,0,49],[16,3,33],[35,1,30]]);
  clear(q,28.21,29.79,2.35,47,60);
  clear(q,16.6,41.4,2.35,30,47);
});

test('145 south panels avoid the guard line and 148 ribs keep the aisle clear',()=>{
  const a=scene(145,65,26,71,[[57,7,2,877],[63,9,0,2912]],[[125,6,9],[25,4,33],[41,0,29]]);
  clear(a,92,130,4,14,21.5);
  const b=scene(148,70,50,72,[[1,28,0,2912],[4,25,2,127]],[[9,-4,57],[11,-1,60],[11,-3,60]]);
  clear(b,0,58,-1.32,52,59.45);
});

test('177 chase stays visible between the damaged arches',()=>{
  const a=scene(177,25,80,95,[[12,78,0,1537],[11,78,0,6680]],[[24,3,157],[23,4,11]]);
  clear(a,24.2,25.8,2.5,50,160);
});

test('40 canopy keeps the moving house and the approach in view',()=>{
  const q=scene(40,35,30,39,[[17,28,0,3200],[14,24,2,854]],
    [[22,3,9],[48,1,9],[63,6,41],[65,6,41]]);
  clear(q,30.6,41.4,4,50,56);
  clear(q,0,70,8,0,51);
});

for (const id of [19,81]) test(id+' portcullises remain free under the panelled ceiling',()=>{
  const q=scene(id,37,20,45,[[3,1,0,1550],[23,9,2,358]],[[5,0,1],[61,6,29],[43,1,28]]);
  clear(q,4.25,7.75,3.4,0,28);
  for (const z of [8.52,16.52,26.52]) clear(q,4,8,3.53,z-.7,z+.7);
  clear(q,8,54,2.42,28.29,31.71);
});

test('83 and 84 shortcake roofs leave space for both turns',()=>{
  const a=scene(83,45,65,44,[[21,46,2,775]],[[39,4,21],[85,4,73],[78,3,1]]);
  clear(a,4.3,7.7,2.65,0,16);
  clear(a,78.3,83.7,2.65,0,16);
  const b=scene(84,60,30,44,[[6,28,1,4328]],[[101,4,13],[57,4,41],[29,4,31]]);
  clear(b,10.3,13.7,2.65,46,60);
});

test('102 west handwheel clears the entrance and the row of bars',()=>{
  const q=scene(102,35,40,50,[[1,19,0,1538],[6,11,0,1538]],
    [[55,0,69],[61,4,61],[53,4,9],[53,0,41]]);
  clear(q,0,16,3,38,41.5);
});

test('275 roundel stays on the gable and off the bridge',()=>{
  const q=scene(275,40,25,94,[[38,7,2,16],[34,7,0,6284]],
    [[27,6,19],[47,12,7],[65,12,13],[47,12,13]]);
  clear(q,68,80,14,16,22);
  clear(q,71,80,14,0,16);
});
