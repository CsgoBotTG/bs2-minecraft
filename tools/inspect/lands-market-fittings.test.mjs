import { test } from 'node:test';
import assert from 'node:assert/strict';
import { crossings } from '../lib/art/crossings.mjs';
import { market } from '../lib/regions/tide/market.mjs';

function picture(base,right,up,n,w,h) {
  const corner=(x,y)=>base.map((v,i)=>v+x*w*right[i]+y*h*up[i]);
  return {p:[corner(-.5,1),corner(-.5,0),corner(.5,0),corner(.5,1)],n,solid:false};
}
const tile=(...c)=>({c,atlas:0,solid:true,uv:[[0,0]]});
function details(draw,id,grid,source) {
  const quads=draw(id,grid,[...source],picture,q=>q);
  assert.deepEqual(quads.slice(0,source.length),source);
  const added=quads.slice(source.length);
  assert.ok(added.length);
  for (const q of added) {
    assert.ok(q.detail && q.decal && !q.solid);
    for (const [x,y,z] of q.p)
      assert.ok(x>=0 && x<=grid.w*2 && z>=0 && z<=grid.h*2 && Number.isFinite(y));
  }
  return added;
}

// Test actual opposite corners of the same quad. Nearby independent
// fittings must not accidentally count as a continuous connection.
function joins(quads,axis,lo,hi,centre) {
  return quads.some(q=>q.p.some(p=>p[axis]<=lo) && q.p.some(p=>p[axis]>=hi) &&
    centre.every((v,i)=>i===axis || Math.abs(q.p.reduce((s,p)=>s+p[i],0)/4-v)<.1));
}

test('91 joins all five roofs to the ice house and suspends the lanterns clear of e21',()=>{
  const grid={w:55,h:20,tile:(x,z)=>z===6 ? ({25:940,29:964,33:960,37:992,41:936})[x] : 0};
  const source=[[59,-1,20],[61,-3,20],[69,1,20],[53,-1,18],[61,5,18],[77,1,20],[85,-1,18]];
  const q=details(market,91,grid,source.map(c=>tile(...c)));
  assert.ok(q.every(face=>face.p.every(([,y])=>y>-1.6)));
  for (const x of [25,29,33,37,41]) {
    const low=x===25 || x===41;
    const z=low ? 20 : 22, y=low ? -.47 : -.14, top=low ? 4.12 : 6.12;
    assert.ok(joins(q,2,z-4,z-3.54,[2*x+4,top+.04,0]));
    assert.ok(joins(q,1,y+.11,y+(top-y)*.44/3.54-.001,[2*x+5,0,z-.44]));
  }
});

test('96 and 103 support both steam lines across the span and leave the transfer strips open',()=>{
  for (const [id,w,h,x,z,start,end] of [[96,55,40,9,30,0,76],[103,100,30,97,42,48,162]]) {
    const grid={w,h,map:{tileset_id:50},tile:()=>517};
    const q=details(crossings,id,grid,[tile(x,1,z)]);
    for (const offset of [1.18,1.93]) {
      for (let a=start; a<end; a+=16)
        assert.ok(q.some(face=>face.p.some(p=>p[0]===a) && face.p.some(p=>p[0]===Math.min(a+16,end))
          && face.p.every(p=>Math.abs(p[2]-z-offset)<.25)));
    }
    for (let u=start+.5;u<end;u+=16)
      assert.ok(joins(q,1,4.35,5.7,[u,0,z+1.93]));
    const gallery=details(market,id,{...grid,tile:(u,v)=>v===z/2 ? 525 : 517},[tile(x,1,z)]);
    for (const face of [...q,...gallery]) {
      const xs=face.p.map(p=>p[0]);
      if (Math.max(...xs)-Math.min(...xs)>7)
        assert.equal(Math.floor(Math.min(...xs)/16),Math.ceil(Math.max(...xs)/16)-1);
    }
    for (const [u,y,v] of q.flatMap(face=>face.p)) {
      if (y<2.6) assert.ok(id===103 && v>48 && [55,137].every(c=>Math.abs(u-c)>2.5));
    }
    if (id===103) for (const c of [55,137]) for (const side of [-1,1]) {
      assert.ok(joins(q,1,0,.2,[c+side*2.88,0,53+.24]));
    }
  }
});

test('91/e6 has a single upright doorway and keeps both slopes under it',()=>{
  const grid={w:55,h:20,tile:(x,z)=>x===11 ? ({5:375,6:383})[z] : 0,anyPassable:(x,z)=>z===6};
  const slope=(y,z,u)=>({...tile(23,y,z),ramp:true,n:[0,1,0],uv:[[u,0]],
    p:[[22,y+1,z-1],[22,y-1,z+1],[24,y-1,z+1],[24,y+1,z-1]]});
  const lower=slope(-3,13,64), upper=slope(-1,11,32);
  const front={...tile(23,0,11),solid:false,n:[0,0,1]};
  const cross={...front,n:[1,0,0]};
  const source=[front,cross,lower,upper], original=structuredClone(source);
  const apply=(g,input)=>market(91,g,[...input],picture,q=>q);
  const out=apply(grid,source);
  assert.deepEqual(source,original);
  assert.deepEqual(out.filter(q=>q.solid).map(q=>q.p),[upper.p,lower.p]);
  assert.ok(out.filter(q=>q.ramp).every(q=>q.uv===upper.uv));
  const door=out.filter(q=>q.uv===lower.uv || q.uv===front.uv);
  assert.equal(door.length,2);
  assert.deepEqual(door.map(q=>q.p[1]),[[22,-3,13],[22,-1,13]]);
  assert.ok(door.every(q=>q.detail && !q.solid && q.n[2]===1 && q.p.every(p=>p[2]===13)));
  const bay={...grid,tile:(x,z,l)=>l===0 ? ({4:6257,6:6616})[z] : grid.tile(x,z)};
  const lined=apply(bay,source);
  const end=lined.find(q=>q.n[0]===-1 && q.p?.every(([x,y])=>x===22 && y>=2));
  assert.ok(end?.detail && !end.solid);
  assert.deepEqual(end.p.map(p=>p.map(v=>Math.round(v*100)/100)),[[22,4,12],[22,2,12],[22,2,12.76],[22,4,12.76]]);
  const panels=lined.filter(q=>q.p?.every(p=>p[2]===12.76));
  assert.equal(panels.length,20);
  for (let x=22;x<42;x+=2) {
    const stack=panels.filter(q=>q.p[1][0]===x && q.p[2][0]===x+2);
    assert.equal(stack.length,2);
    assert.ok(stack[0].p[1][1]<=1 && stack[0].p[0][1]===stack[1].p[1][1] && stack[1].p[0][1]>=4);
    assert.ok(stack.every(q=>q.detail && !q.solid && q.n[2]===1));
  }
  assert.deepEqual(apply(grid,source.slice(1)),source.slice(1));
  assert.deepEqual(apply({...grid,anyPassable:()=>false},source),source);
});

test('129 marks the two flush wall tops without touching the deck, shaft or changed tiles',()=>{
  const grid={w:80,h:100,tile(x,z,l) {
    if (l===1) return x===47 ? 3101 : 3089;
    if (z===8) return ({40:15,47:31,49:18})[x];
    if (x===32 && z===6) return 994;
  },anyPassable:()=>false};
  const source=[tile(65,138,17),tile(65,141,12),tile(81,138,17)];
  const rails=g=>details(market,129,g,source).filter(q=>q.p.some(([x])=>x>=80));
  const q=rails(grid);
  assert.ok(q.length && q.every(face=>face.p.every(([x,y,z])=>
    x>=80 && x<96 && y>=138 && y<139.6 && (z<14 || z>20))));
  for (const z of [13.76,20.24]) assert.ok(joins(q,0,80,95.78,[0,139.29,z]));
  const changed=rails({...grid,anyPassable:(x,z)=>x===45 && z===6});
  assert.ok(changed.length && changed.length<q.length);
  assert.ok(changed.flatMap(face=>face.p).every(([x,y])=>x<94 || y>138.6));
  assert.ok(changed.every(face=>face.p.every(([, ,z])=>z>20)));
});

test('86 grounds the skiff at e5 without obscuring e57 or touching either aisle',()=>{
  const grid={w:70,h:88,tile:(x,z,l)=>l===2 && x>=31 && x<=33 && (z===16 || z===17) ?
    897+x-31+8*(z-16) : 0,anyPassable:()=>false};
  const source=[63,65,67].flatMap(x=>[-1,1].map(d=>({
    ...tile(x,1.81,35+.05*d),n:[0,0,d],solid:false
  })));
  const apply=(g,input)=>market(86,g,[...input],picture,q=>q);
  const added=apply(grid,source);
  assert.ok(added.length>6 && added.every(q=>q.detail && !q.solid && q.decal));
  const vertices=added.flatMap(q=>q.p);
  assert.ok(vertices.some(([,y])=>y===0));
  assert.ok(vertices.every(([x,y,z])=>x>62 && x<68 && z>32 && z<36 && y>=0 && y<1.1));
  assert.deepEqual(apply({...grid,anyPassable:x=>x===32},source),source);
  assert.deepEqual(apply(grid,source.slice(1)),source.slice(1));
});

test('103 braces terminate in the south wall and skip both open stair mouths',()=>{
  const grid={w:100,h:30,tile:(x,z)=>z===20 ? 517 : z===21 ? 525 :
    z===24 && x!==28 && x!==68 ? 549 : 0};
  const q=details(market,103,grid,[tile(97,1,42)]);
  const feet=q.flatMap(face=>face.p).filter(([,y,z])=>y<3 && z>46);
  assert.ok(feet.length && feet.every(([, ,z])=>z>48));
  assert.deepEqual([...new Set(feet.map(([x])=>Math.floor(x/2)))],
    [24,32,36,40,44,48,52,56,60,64,72,76,80]);
});

test('86 ties the four stall braces into the same ridge as the folded rafters',()=>{
  for (const [x,z,count] of [[50,14,7],[51,54,9]]) {
    const grid={w:70,h:88,anyPassable:()=>false,tile(i,j,l) {
      if (l!==2 || i<x || i>=x+count) return 0;
      const edge=i===x || i===x+count-1;
      return [edge ? 478 : z===54 ? 153 : 0,edge ? 470 : 486,462,454][z-j];
    }};
    const front=z*2+2, left=2*x+1;
    const source=[[left,1],[left,5],[left+2,3],[left+2,1]].map(([u,y])=>
      ({...tile(u,y,front-.02),solid:false,n:[0,0,1]}));
    const q=market(86,grid,source,picture,q=>q);
    for (const u of [left,left+2*count-2]) {
      const centre=face=>face.p.reduce((p,v)=>p.map((a,i)=>a+v[i]/4),[0,0,0]);
      const at=(y,z)=>q.filter(face=>Math.hypot(...centre(face).map((v,i)=>v-[u,y,z][i]))<.001);
      assert.equal(at(6.5,front-3.97).length,2);
      assert.equal(at(4.82,front-1.76).length,2);
      assert.equal(at(4.07,front-.45).length,1);
    }
  }
});

test('95 marks the three 103 exits against the terminal wall, behind every trigger',()=>{
  const grid={w:50,h:32,tile:(x,z)=>z===16 ? 6161 : z===17 ? 1609+x-26 : 1538,
    anyPassable:()=>true};
  const source=[[15,3,50],[11,3,50],[13,3,50],[31,3,20]].map(p=>tile(...p));
  const portal=g=>details(market,95,g,source).filter(q=>q.p.every(([, ,z])=>z>=34 && z<35));
  const q=portal(grid);
  assert.ok(q.some(face=>face.lit && face.n[2]===1));
  assert.ok(q.flatMap(face=>face.p).every(([x,y,z])=>x>=52 && x<=58 && y>=0 && y<4 && z<34.6));
  for (const x of [52.17,57.83]) assert.ok(joins(q,1,.001,3.79,[x,0,34.33]));
  assert.equal(portal({...grid,tile:(x,z)=>z===16 ? 0 : grid.tile(x,z)}).length,0);
  assert.equal(portal({...grid,anyPassable:(x,z)=>z===17 && x!==28}).length,0);
});
