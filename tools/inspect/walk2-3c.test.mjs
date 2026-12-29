import test from 'node:test';
import assert from 'node:assert/strict';
import { palace } from '../lib/regions/crown/palace.mjs';
import { roads } from '../lib/regions/hero/roads.mjs';

const uv=[[0,0],[0,32],[32,32],[32,0]];
function prepare(q) {
  q.c=[0,1,2].map(i=>q.p.reduce((v,p)=>v+p[i]/4,0));
  return q;
}
function picture(base,right,up,n,w,h) {
  const corner=(s,t)=>base.map((v,i)=>v+s*w*right[i]+t*h*up[i]);
  return {p:[corner(-.5,1),corner(-.5,0),corner(.5,0),corner(.5,1)],n};
}
const floor=(x,h,z,atlas=0)=>prepare({solid:true,atlas,uv,n:[0,1,0],
  p:[[x-1,h,z-1],[x-1,h,z+1],[x+1,h,z+1],[x+1,h,z-1]]});

test('356 the four lanes descend together by single blocks with closed risers',()=>{
  const grid={w:80,h:25,map:{tileset_id:133},anyPassable:()=>true,
    tile:(x,y)=>y===7 ? 6472 : y===13 && x===22 ? 388 : [1544,1545,1545,1546][x-19]+8*(y-11)};
  const qs=[[37,15,6],[67,12,3],[139,6,19],[51,4,15],[57,7,23]].map(a=>floor(...a));
  for (const x of [38,46]) qs.push(prepare({solid:true,atlas:0,uv,n:[(42-x)/4,0,0],
    p:[[x,15.5,20],[x,14.5,20],[x,14.5,22],[x,15.5,22]]}));
  for (const x of [39,41,43,45]) for (const [i,h] of [14.5,14.5,12.375,8.125,6].entries())
    qs.push(floor(x,h,19+i*2));
  const corner=[[1,0,0],[0,0,1]].map(n=>({standee:true,c:[45,7,27],n}));
  const draw=src=>palace(356,grid,src,picture,prepare).filter(q=>q.solid);
  const partial=structuredClone(qs.slice(0,-1));
  assert.deepEqual(draw(structuredClone(partial)),partial);
  const fixed=palace(356,grid,[...qs,...corner],picture,prepare);
  assert.ok(!fixed.some(q=>q.standee));
  const out=fixed.filter(q=>q.solid);
  assert.ok(out.some(q=>q.n[0]===1 && q.c[0]===46 && q.c[1]===6.5 && q.c[2]===26.5));
  for (const x of [39,41,43,45]) {
    const lane=out.filter(q=>q.c[0]===x).sort((a,b)=>a.c[2]-b.c[2]);
    const steps=lane.filter(q=>q.n[1]===1);
    assert.deepEqual(steps.map(q=>q.c[1]),[15,14,13,12,11,10,9,8,7,6]);
    for (const [i,q] of steps.entries()) {
      assert.deepEqual(q.p.map(p=>p[2]),[18+i,19+i,19+i,18+i]);
      if (i<9) assert.ok(lane.some(f=>f.n[2]===1 && f.c[2]===19+i &&
        f.p[0][1]===15-i && f.p[1][1]===14-i));
    }
  }
});

test('353 both sides of the short flight below e70 follow the same six treads',()=>{
  const grid={w:60,h:110,map:{tileset_id:133},anyPassable:()=>true,
    tile:(x,y)=>y===108 ? 801 : y===42 ? 1552+x-42 : 2816};
  const qs=[[90,41,27],[95,34,33],[77,38,85],[99,8,13],[95,4,15]].map(a=>floor(...a));
  for (const x of [85,87,89]) for (const [i,h] of [27,24.25,21.5].entries())
    qs.push(floor(x,h,83+i*2));
  const out=palace(353,grid,qs,picture,prepare).filter(q=>q.solid && q.n[1]===1);
  for (const x of [85,87,89]) {
    const lane=out.filter(q=>q.c[0]===x).sort((a,b)=>a.c[2]-b.c[2]);
    assert.deepEqual(lane.map(q=>q.c[1]),[27,26,25,24,23,22]);
  }
});

test('342 five full lanes, plank ends, water under the span and one-block approaches',()=>{
  const grid={w:40,h:90,map:{tileset_id:127},tile:x=>57+x-19,anyPassable:x=>x>19 && x<25};
  const qs=[floor(1,0,1),floor(39,-.12,89,1)];
  for (let z=29;z<=149;z+=2) {
    for (const x of [38.02,39.98,50.02,51.98])
      qs.push({c:[x,1,z],n:[1,0,0],uv,atlas:0});
    for (let x=41;x<=49;x+=2) qs.push(floor(x,0,z,1));
  }
  const out=roads(342,grid,qs,picture,prepare).filter(q=>q.solid && q.c[0]>=40);
  for (let x=41;x<=49;x+=2) for (let z=29;z<=149;z+=2) {
    const section=out.filter(q=>q.c[0]===x && q.c[2]===z && q.n[1]);
    const low=z===29 || z===149;
    assert.deepEqual(section.map(q=>q.c[1]),low ? [1] : [2,1,-.12]);
    assert.deepEqual(section.map(q=>q.n[1]),low ? [1] : [1,-1,1]);
    assert.ok(section[0].uv.every(([,v])=>v>=4 && v<=28));
  }
  assert.equal(out.filter(q=>q.n[0]).length,122);
  assert.equal(out.filter(q=>q.n[2]).length,30);
});

test('336 tracks turn west of three obstacles and never double stamp a bend',()=>{
  const walls=[[33,34,396,397],[60,61,291,292],[63,72,255,255]];
  const clear=(x,y)=>!walls.some(([a,b,c,d])=>x>=a && x<=b && y>=c && y<=d);
  const grid={w:100,h:500,map:{tileset_id:127,events:new Map()},anyPassable:clear,
    tile:(x,y,l)=>l===0 ? 1537 : x===34 && y===199 ? 324 : x===50 && y===0 ? 905 : 0};
  const qs=[[1,0,1],[1,0,7],[43,5,310],[1,3,2]].map(a=>floor(...a));
  const prints=roads(336,grid,qs,picture,prepare).filter(q=>q.c[1]===.018);
  const cells=new Map();
  for (const {c:[x,,z]} of prints) {
    const key=[Math.floor(x/2),Math.floor(z/2)].join(',');
    cells.set(key,(cells.get(key)||0)+1);
  }
  for (const key of ['32,404','32,394','58,294','58,289','61,259','61,254','37,197'])
    assert.equal(cells.get(key),4,key);
  let prev;
  for (const [key,count] of cells) {
    assert.equal(count,4,key);
    const [x,y]=key.split(',').map(Number);
    if (prev) for (let i=0;i<=100;i++) {
      const t=i/100;
      assert.ok(clear(Math.round(x*t+prev[0]*(1-t)),Math.round(y*t+prev[1]*(1-t))),key);
    }
    prev=[x,y];
  }
});

test('353 straight iron grilles lose only their transverse image, keeping the stack above',()=>{
  const grid={w:60,h:110,map:{tileset_id:133},anyPassable:()=>true,
    tile:(x,y)=>y===108 ? 801 : y===27 && x===2 ? 390 : 0};
  const qs=[[90,41,27],[95,34,33],[77,38,85],[99,8,13],[95,4,15],
    [5,38,55],[7,38,55]].map(a=>floor(...a));
  for (const [x,y] of [[5,39],[5,41],[7,39]]) for (const n of [[0,0,1],[1,0,0]]) {
    const right=n[0] ? [0,0,-1] : [1,0,0];
    qs.push(prepare({...picture([x,y-1,55],right,[0,1,0],n,2,2),uv,standee:true}));
  }
  const panels=palace(353,grid,qs,picture,prepare).filter(q=>q.standee);
  assert.deepEqual(panels.map(q=>q.n[0]),[0,0,1,0,1]);
  assert.ok(panels[0].decal);
});

test('336 the isolated ice opening keeps its four blocked tiles and has a recessed floor',()=>{
  const grid={w:100,h:500,map:{tileset_id:127,events:new Map()},
    anyPassable:(x,y)=>x<60 || x>61 || y<291 || y>292,
    tile:(x,y,l)=>l===0 ? 1619+x-60+8*(y-291) : x===34 && y===199 ? 324 : x===50 && y===0 ? 905 : 0};
  const source=[[1,0,1],[1,0,7],[43,5,310],[1,3,2]].map(a=>floor(...a));
  for (const x of [121,123]) for (const z of [583,585]) source.push(floor(x,4,z));
  for (const h of [1,3]) for (const s of [-1,1]) for (const i of [-1,1]) {
    source.push({solid:true,c:[122+s*2,h,584+i],n:[s,0,0]});
    source.push({solid:true,c:[122+i,h,584+s*2],n:[0,0,s]});
  }
  const draw=()=>roads(336,grid,structuredClone(source),picture,prepare).filter(q=>q.solid);
  const hole=draw().slice(4);
  assert.deepEqual(hole.filter(q=>q.n[1]).map(q=>q.c),[[121,-1,583],[121,-1,585],[123,-1,583],[123,-1,585]]);
  assert.equal(hole.filter(q=>!q.n[1] && q.c[1]===-.5).length,8);
  grid.anyPassable=()=>true;
  assert.deepEqual(draw(),source);
});
