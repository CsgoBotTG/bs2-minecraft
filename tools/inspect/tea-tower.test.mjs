import { test } from 'node:test';
import assert from 'node:assert/strict';
import { teaParty } from '../lib/tea-party.mjs';
import { clockHall } from '../lib/clock-hall.mjs';
import { clockwork } from '../lib/clockwork.mjs';
import { towerGallery } from '../lib/tower-gallery.mjs';
import { clockExterior } from '../lib/clock-exterior.mjs';
import { flights } from '../lib/clock-tower.mjs';
import { portraitHall } from '../lib/portrait-hall.mjs';

function picture(b,r,u,n,w,h,uv) {
  const corner = (s,t)=>b.map((v,i)=>v+r[i]*s*w+u[i]*t*h);
  return {p:[corner(-.5,1),corner(-.5,0),corner(.5,0),corner(.5,1)],n,uv};
}

function scene(draw,grid,samples,extra=[]) {
  const base = samples.map((c,i)=>({c, uv:[[i*48,0]], solid:true, atlas:0}));
  function build(g,source) {
    const quads = [...structuredClone(source),...extra];
    const out = draw(g,quads,picture,q=>q) ?? quads;
    assert.deepEqual(out.filter(q=>q.solid),source);
    return out;
  }
  assert.deepEqual(build({...grid,anyPassable:()=>false},base),[...base,...extra]);
  assert.deepEqual(build(grid,base.slice(1)),[...base.slice(1),...extra]);
  const out = build(grid,base);
  const added=out.filter(q=>q.detail);
  assert.ok(added.some(q=>q.lit));
  for (const q of added) {
    assert.ok(!q.solid && q.decal && !q.both);
    assert.ok(q.p.flat().every(Number.isFinite) && q.uv.flat().every(Number.isFinite));
    for (const [x,y,z] of q.p) {
      // The extractor derives the foundation from the lowest vertex.
      assert.ok(x>=0 && x<=grid.w*2 && z>=0 && z<=grid.h*2 && y>=grid.floor);
    }
    const [a,b,c]=q.p, [x,y,z]=b.map((v,i)=>v-a[i]), [u,v,w]=c.map((v,i)=>v-a[i]);
    assert.ok((y*w-z*v)*q.n[0]+(z*u-x*w)*q.n[1]+(x*v-y*u)*q.n[2]>0, 'front winding');
  }
  return {out, added};
}

const cross=(x,y,z)=>[[0,0,1],[1,0,0]].map(n=>({c:[x,y,z],n,uv:[[0,0]],atlas:0}));

test('156 keeps the arrival, the fall from 159 and both occupied seats clear',()=>{
  const grid={w:65,h:65,map:{tileset_id:84},floor:-1,anyPassable:(_,z)=>z===13 || z===39,
    tile:(...v)=>({'31,12,0':6520,'31,51,0':2848,'31,20,2':730,'24,24,2':936,'35,24,2':452,
      '28,23,2':483,'38,26,2':918}[v.join()]??0)};
  const samples=[[61,3,26],[59,12,1],[55,12,19],[47,8,27],[37,0,49],[45,8,1],[43,0,47],[87,0,49]];
  const chairs=[53,57,61,65,69,73];
  const places=[chairs,[49,51,57,65,69,71,73,75,77],[47,55,59,63,67,73,75,77,79],[53,61,73,77],chairs]
    .flatMap((xs,i)=>xs.flatMap(x=>cross(x,1,47+i*2))).concat(cross(71,4,49));
  const tree=[];
  for (const [x,z,lo,hi] of [[61.01,41,1,9],[62.99,41,1,9],[67,41,3,7],[59,43,3,11],[65,43,3,11]]) {
    for (let y=lo; y<=hi; y+=2) for (const s of [-1,1]) {
      tree.push({c:[x,y,z+s*.98],n:[0,0,s],uv:[[0,0]],atlas:0});
      if (s*x!==61.01 && s*x!==-62.99)
        tree.push({c:[Math.round(x)+s*.98,y,z],n:[s,0,0],uv:[[0,0]],atlas:0});
    }
  }
  const {out,added}=scene(teaParty,grid,samples,[...places,...tree]);
  assert.ok(![...places,...tree].some(q=>out.includes(q)));
  for (const q of added) for (const [x,y,z] of q.p) {
    if (z>=78 && Math.abs(x-63)<.68) assert.ok(y>2.65);
    if (z<=26 && Math.abs(x-63)<1) assert.ok(y<12 || y>15);
    if (z>45 && z<48 && (Math.abs(x-53)<1 || Math.abs(x-57)<1)) assert.ok(y<.73);
    if (z>38 && z<43 && Math.abs(x-63)<4 && y<2.35)
      assert.ok(Math.abs(x-63)<1 && Math.abs(z-41)<1);
  }
  const incomplete=[...places.slice(1),...tree.slice(1)];
  const partial=scene(teaParty,grid,samples,incomplete);
  assert.ok(incomplete.every(q=>partial.out.includes(q)));
});

test('24 replaces only complete crossed pillars and lowers the broken planks',()=>{
  const grid={w:25,h:25,map:{tileset_id:85},floor:-1,anyPassable:(_,y)=>y!==18 && y!==19,
    tile:(...v)=>({'13,13,2':140,'12,24,2':118,'8,18,2':250,'8,15,2':234,
      '15,19,2':117,'15,18,2':109}[v.join()]??0)};
  const samples=[[11,Math.fround(.3),29],[6,7,27],[4,11,1],[7,12,11],[25,3,26],[25,0,49],[25,0,29]];
  const pillar=[1,3,5,7].flatMap(y=>cross(17,y,37));
  const broken=[...cross(31,.6875,39),...cross(31,2.6875,39)];
  const {out,added}=scene(clockHall,grid,samples,[...pillar,...broken]);
  assert.ok(![...pillar,...broken].some(q=>out.includes(q)));
  assert.equal(added.filter(q=>q.n[1]===1 && q.p.every(v=>v[1]===.018)).length,2);
  assert.ok(scene(clockHall,grid,samples,pillar.slice(1)).out.includes(pillar[1]));
  for (const q of added) for (const [x,y,z] of q.p)
    if (z>=44 && Math.abs(x-25)<.78) assert.ok(y>2.48);
});

test('157 leaves six wide flights and all moving blade lanes open',()=>{
  const grid={w:79,h:79,map:{tileset_id:85},floor:-16,anyPassable:()=>true,tile:(x,z,k)=>{
    if (k===2 && x===36 && z===7) return 139;
    const run=flights.find(([a,n,s])=>z>=n && z<=s && x>=a && x<a+3);
    return run?1621+x-run[0]:0;
  }};
  const samples=[[75,70,15],[77,70,15],[39,-15,2],[82,69,23],[85,69,23],[83,69,23],[77,Math.fround(70.7),13]];
  const rims=new Map([[4,[31,117,12.68]],[55,[41,49,50.81]],[51,[81,9,77.68]]]);
  const {added}=scene((...args)=>clockwork(...args,rims),grid,samples);
  const points=added.flatMap(q=>q.p);
  for (const [x,z,y] of rims.values())
    assert.ok(points.some(([a,b,c])=>b===y && Math.abs(x-a)<.1 && Math.abs(z-c)<.1));
  let base=0;
  for (const [left,first,last] of flights) {
    for (const [x,y,z] of points) {
      const row=(last+1)*2-z;
      if (Math.abs(x-(left*2+3))<2.9 && z>=first*2 && row>=0)
        assert.ok(y<base+row-.1 || y>base+row+3);
    }
    base+=(last-first+1)*2;
  }
  for (const [a,b,z,h] of [[64,118,112,6],[56,130,78,28],[24,90,42,52]]) {
    // The thin inlay on the solid curb is offset .009 from its face.
    assert.ok(!points.some(([x,y,d])=>x>a && x<b && Math.abs(d-z)<1.99 && y>=h && y<h+2.5));
  }
});

test('158 leaves the fog, high drops, bonfire and skeletal encounter uncluttered',()=>{
  const grid={w:38,h:45,map:{tileset_id:85},floor:0,anyPassable:()=>true,
    tile:(...v)=>({'33,38,2':130,'9,27,2':826,'21,25,2':859}[v.join()]??0)};
  const samples=[[43,47,6],[46,45,1],[52,13,7],[69,2,81],[47,44,1],[43,11,52],
    [19,1,56],[19,3,56],[45,7,52]];
  const {added}=scene(towerGallery,grid,samples);
  for (const q of added) for (const [x,y,z] of q.p) {
    if (z<52) assert.ok(x<44.8 || x>51.2);
    if (Math.abs(x-47)<.82 && z>=61 && z<=80) assert.ok(y>2.65);
    if (Math.abs(x-19)<.82 && z>=58) assert.ok(y>2.65);
    if (Math.abs(x-41)<.96 && Math.abs(z-79)<.96) assert.ok(y>3);
    if (x>43 && x<51 && z>52.3 && z<61.7) assert.ok(y>6);
  }
});

test('159 has no trim over the secret walk or either drop, and lights only at the two doors',()=>{
  const grid={w:70,h:30,map:{tileset_id:86},floor:0,anyPassable:()=>true,
    tile:(...v)=>({'47,6,2':805,'47,12,2':853,'41,13,0':1536,'52,13,0':1536}[v.join()]??0)};
  const samples=[[25,28,1],[79,28,3],[25,28,9],[23,-9,32],[73,28,11],[73,28,9],
    [21,28,1],[93,28,11]];
  const {added}=scene(clockExterior,grid,samples);
  for (const q of added) {
    assert.ok(q.p.every(([x])=>x<36) || q.p.every(([x])=>x>66));
    for (const [x,y,z] of q.p) {
      if (q.lit) assert.ok(x>80 && x<108 && z>28);
      if (Math.abs(x-83)<.94 || Math.abs(x-105)<.94) assert.ok(y>2.1);
      if (x<71 || x>117) assert.ok(y>2.5 || z<28.3);
    }
  }
});

test('160 keeps the door under the portrait and the sloped skylight open',()=>{
  const grid={w:60,h:30,map:{tileset_id:85},floor:0,anyPassable:()=>true,
    tile:(x,y,k)=>x===36 && y<14 && !k ? 1612 : ({'14,19,2':719,'13,20,2':55}[[x,y,k].join()]??0)};
  const samples=[[71,3,28],[73,0,31],[71,31,2],[31,5,42],[29,0,45],[71,32,1],[29,5,42]];
  const {added}=scene(portraitHall,grid,samples);
  const cladding=added.filter(q=>q.p.every(([x])=>Math.abs(Math.abs(x-73)-.928)<1e-6));
  assert.equal(cladding.length,28);
  for (const q of cladding) {
    const z=q.p.reduce((sum,p)=>sum+p[2]/4,0);
    const y=q.p.reduce((sum,p)=>sum+p[1]/4,0);
    assert.ok(y>=28-z, 'a panel anchored in a solid riser would be culled');
  }
  for (const q of added) for (const [x,y,z] of q.p) {
    if (Math.abs(x-29)<.91 && z<44) assert.ok(y>2);
    if (Math.abs(x-73)<.79 && z<28) assert.ok(y>28-z+2.7);
    if (Math.abs(x-65)<.78 && z>=46) assert.ok(y>2.6);
  }
});
