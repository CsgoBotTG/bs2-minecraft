import {test} from 'node:test';
import assert from 'node:assert/strict';
import {finale} from '../lib/regions/crown/finale.mjs';

function picture(base,right,up,n,w,h,[u,v,r,b],atlas) {
  const corner=(s,t)=>base.map((a,i)=>a+s*w*right[i]+t*h*up[i]);
  return {p:[corner(-.5,1),corner(-.5,0),corner(.5,0),corner(.5,1)],
    uv:[[u,v],[u,b],[r,b],[r,v]],n,atlas,both:true,solid:false};
}
function cell(bucket) {
  const bed=25-bucket;
  const grid={w:80,h:65,map:{tileset_id:3},anyPassable:(x,y)=>x===12 && y===37 || x===bed && y===32,
    tile(x,y,l) {
      if (!l) return x===6 && y===6 ? 1603 : 1589;
      if (y===32 && x===bucket) return 216;
      if (x===bed && (y===32 || y===33)) return y===32 ? 83 : 91;
      return ({36:[247,0,245,246],37:[255,0,253,254]})[y]?.[x-11] ?? 0;
    }};
  const source=[];
  function pair(x,y,z,offset) {
    const uv=[source.length*32,0,source.length*32+32,32];
    for (const side of [0,1]) {
      const c=[x+offset*side,y,z+offset*side];
      source.push({...picture([c[0],y-1,c[2]],[1-side,0,-side],[0,1,0],
        [side,0,1-side],2,2,uv,0),c,standee:true});
    }
  }
  for (const y of [2,4]) {
    pair(23,y,75,0);
    pair(27,y,75,1);
    pair(29,y,75,-1);
  }
  pair(2*bucket+1,1,65,0);
  pair(2*bed+1,1,67,0);
  return {grid,source};
}
const run=(grid,source)=>finale(371,grid,source,picture,q=>q);

test('371 fits the screen to the existing lintel and leaves the two-block opening clear',()=>{
  for (const bucket of [11,14]) {
    const {grid,source}=cell(bucket);
    const result=run(grid,source);
    assert.ok(result.every(q=>q.detail && q.decal && !q.solid));
    const bars=result.filter(q=>q.both);
    assert.equal(bars.length,6);
    for (const q of bars) {
      assert.ok(q.p.every(([,y,z])=>z===75 && y>=1 && y<=3.81));
      assert.ok(q.p.every(([x])=>x<=24) || q.p.every(([x])=>x>=26));
    }
    const pail=result.filter(q=>q.p.some(([,,z])=>z<66));
    const quilt=result.filter(q=>q.p.some(([,,z])=>z>66 && z<68));
    assert.ok(quilt.some(q=>q.n[1]===1));
    assert.ok(quilt.every(q=>q.p.every(([x,y,z])=>
      Math.abs(x-2*(25-bucket)-1)<1 && z>66 && z<68 && y>=0 && y<.4)));
    assert.ok(pail.some(q=>q.p.some(([,y])=>y===0)));
    assert.ok(pail.some(q=>q.n[1]===1));
    assert.ok(pail.every(q=>q.p.every(([x,y,z])=>
      Math.abs(x-2*bucket-1)<1 && Math.abs(z-65)<1 && y>=0 && y<=1)));
  }
});

test('371 skips incomplete or ambiguous sets and closed doors',()=>{
  const {grid,source}=cell(11);
  const mismatch=structuredClone(source);
  mismatch[11].uv[0][0]++;
  for (const set of [source.slice(1),[...source,source[0]],mismatch])
    assert.equal(run(grid,set),set);
  for (const g of [{...grid,anyPassable:()=>false},{...grid,map:{tileset_id:2}}])
    assert.deepEqual(run(g,source),source);
});

test('371 closes the south gallery above both end walls without lowering the vault',()=>{
  const {grid}=cell(11);
  const surface=[[60,1,65],[59,4,63],[12,3,23]].map(c=>({
    c,atlas:0,solid:true,uv:[[0,0],[0,32],[32,32],[32,0]],
  }));
  const detail=run(grid,surface).filter(q=>q.detail);
  for (const [x,sign] of [[22,1],[104,-1]]) {
    const end=detail.filter(q=>q.n[0]===sign && q.p.every(p=>p[0]===x && p[1]>=4));
    for (const z of [75.6,79,82.4]) {
      assert.ok(end.some(q=>q.p.some(p=>p[2]<=z+.001) && q.p.some(p=>p[2]>=z-.001)));
      assert.ok(detail.some(q=>q.n[1]<0 && q.p.some(([u,h,v])=>
        u===x && Math.abs(v-z)<.001 && Math.abs(h-(z===79 ? 6.79 : 4))<.001)));
    }
  }
});
