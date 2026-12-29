import { test } from 'node:test';
import assert from 'node:assert/strict';
import { sunflowers } from '../lib/regions/tide/glade.mjs';
import { wood } from '../lib/regions/tide/wood.mjs';
import { parasols, queensland, tentEntrance } from '../lib/regions/tide/queensland.mjs';

const prepare=q=>({...q,c:[0,1,2].map(i=>q.p.reduce((s,p)=>s+p[i]/4,0))});

function picture(base,right,up,n,w,h) {
  const corner=(s,v)=>base.map((u,i)=>u+s*w*right[i]+v*h*up[i]);
  return {p:[corner(-.5,1),corner(-.5,0),corner(.5,0),corner(.5,1)],n};
}

function patch(i,j,tile) {
  const x=i*2+1,z=j*2+1;
  const grid={tile:(a,b,k)=>a===i && k===2?(b===j?tile:b===j-1?830:0):0,
    anyPassable:(a,b)=>a!==i || b!==j};
  const floor={solid:true,n:[0,1,0],c:[x,-2,z],atlas:0};
  const quads=[floor];
  for (const y of tile===838?[-1,1]:[-1]) for (const n of [[0,0,1],[1,0,0]]) {
    const u=y===1?56:8;
    quads.push({atlas:0,standee:true,both:true,n,ss:4,tt:4,c:[x,y,z],
      uv:[[u,8],[u,40],[u+32,40],[u+32,8]]});
  }
  return {quads,grid,x,z};
}

test('161 keeps the sunflower bed inside the blocked stems, below the pickup at e27',()=>{
  for (const [i,j,tile] of [[58,128,838],[61,127,838],[63,125,838],[57,123,846],[62,131,854]]) {
    const {quads,grid,x,z}=patch(i,j,tile);
    const original=quads.slice();
    const result=sunflowers(grid,quads,wood(quads,prepare),prepare);
    assert.equal(result[0],original[0]);
    assert.equal(result.length,53);
    const petals=result.filter(q=>q.both);
    assert.equal(petals.length,12);
    for (const [k,q] of petals.entries()) {
      assert.deepEqual(q.p[3],petals[(k+1)%12].p[1]);
      assert.deepEqual(q.p[0],petals[0].p[0]);
      const radius=p=>Math.hypot(...p.map((v,j)=>v-q.p[0][j]));
      assert.ok(radius(q.p[2])>radius(q.p[1]));
    }
    for (const q of result.slice(1)) {
      assert.ok(!q.standee && q.detail && !q.solid && q.n.every(Number.isFinite));
      for (const [a,y,b] of q.p) {
        assert.ok(Math.abs(a-x)<1 && Math.abs(b-z)<1);
        assert.ok(y>=-2.05 && y<(i===63?-1.5:2));
        if (i===63) assert.ok(a>x+.4 && b<z-.4);
      }
      for (const [u,v] of q.uv) assert.ok(u%48>=8 && u%48<=40 && v>=8 && v<=40);
    }
  }
});

test('161 leaves incomplete pairs, mismatched UVs and open cells alone',()=>{
  for (const alter of [
    q=>q.pop(),q=>q.shift(),q=>q[2].uv[0][0]++,q=>q[3].standee=false,
    (q,g)=>g.anyPassable=()=>true,(q,g)=>g.tile=()=>838,
  ]) {
    const {quads,grid}=patch(58,128,838);
    alter(quads,grid);
    const before=structuredClone(quads);
    assert.deepEqual(sunflowers(grid,quads,wood(quads,prepare),prepare),before);
  }
});

test('165 keeps both sides of the tent off the return route from 173',()=>{
  const grid={tile:(i,j,k)=>j===8 && k===2?539+i:0,anyPassable:(i,j)=>j===8 && i>5};
  const source=[];
  function panel(x,y,z,a,b) {
    const corner=(s,v)=>[x+b*s,y+v,z-a*s];
    source.push(prepare({atlas:0,both:true,n:[a,0,b],uv:[[8,8],[8,40],[40,40],[40,8]],
      p:[corner(-.98,1),corner(-.98,-1),corner(.98,-1),corner(.98,1)]}));
  }
  for (const sign of [-1,1]) for (const y of [5,7,9,11,13]) {
    const width=y>9?2:4;
    for (let x=15-width;x<=15+width;x+=2) panel(x,y,17+sign*.98,0,sign);
    if (y<=9) panel(15+4.98*sign,y,17,sign,0);
  }
  const other={solid:true,c:[15,4,17]};
  source.push(other);
  const out=tentEntrance(grid,source,prepare);
  assert.equal(out.at(-1),other);
  for (const q of out.slice(0,-1)) {
    assert.ok(!q.standee && q.detail && !q.solid);
    assert.ok(q.p.every(([x,y,z])=>z>14 && z<16 && y>=4 && y<=14));
    if (q.p[1][1]===4) {
      assert.equal(q.uv[1][1]-q.uv[0][1],8);
      assert.equal(q.p[0][1],4.5);
    }
    if (q.c[1]>10) assert.ok(Math.abs(q.c[2]-15)<.65);
  }
  const partial=source.slice(1);
  assert.equal(tentEntrance(grid,partial,prepare),partial);
  assert.equal(tentEntrance({...grid,anyPassable:()=>true},source,prepare),source);
});

test('167 hangs all six side lamps from the theatre ceiling and ties the curtain to the posts',()=>{
  const grid={w:35,h:40,map:{tileset_id:96},anyPassable:()=>true,
    tile:(x,z,k)=>({'17,11,2':767,'17,8,1':3440}[[x,z,k]]??0)};
  const quads=[[9,11,12],[9,7,12],[6,1,29],[7,0,25]]
    .map(c=>({c,atlas:0,solid:true,uv:[[8,8],[8,40],[40,40],[40,8]]}));
  const parts=queensland(167,grid,quads,picture,prepare).filter(q=>q.detail);
  const height=(q,fn)=>fn(...q.p.map(p=>p[1]));
  for (const z of [36,51,66]) for (const x of [21.95,48.05]) {
    const centre=parts.filter(q=>Math.abs(q.c[0]-x)<.3 && Math.abs(q.c[2]-z)<.3);
    const shaft=centre.filter(q=>height(q,Math.min)<9.05 && height(q,Math.max)>20.73);
    assert.equal(shaft.length,4);
    assert.ok(centre.some(q=>height(q,Math.min)<height(shaft[0],Math.max) && height(q,Math.max)>=21));
  }
  for (const x of [7,63]) {
    assert.ok(parts.some(q=>Math.abs(q.c[0]-x)<.38 && Math.abs(q.c[2]-22.54)<.01 &&
      height(q,Math.min)<9.35 && height(q,Math.max)>9.7));
  }
});

test('57 removes the rotated table from both aisles only with a complete canopy',()=>{
  const tiles={},quads=[];
  const grid={anyPassable:(x,z)=>z!==64 || x<3 || x>5,tile:(x,z,k)=>tiles[[x,z,k]]};
  for (const d of [-1,0,1]) for (const [j,id] of [990,974,966].entries()) {
    tiles[[4+d,64-j,2]]=id+d;
    for (const side of [false,true]) quads.push({atlas:0,standee:true,both:true,
      c:[side?9:9+d*2,1+j*2,side?129-d*2:129],n:side?[1,0,0]:[0,0,1],
      uv:[[8+48*(d+1),8+48*j]]});
  }
  const out=parasols(grid,quads,picture,prepare);
  assert.ok(out.length>18 && out.length<120);
  for (const q of out) {
    assert.ok(!q.both && !q.solid && q.detail);
    assert.ok(q.p.every(([x,y,z])=>x>6 && x<12 && y>=0 && y<6 && (y>3 || (z>128 && z<130))));
  }
  const broken=quads.slice(1);
  assert.equal(parasols(grid,broken,picture,prepare),broken);
  quads[1].uv[0][0]++;
  assert.equal(parasols(grid,quads,picture,prepare),quads);
});
