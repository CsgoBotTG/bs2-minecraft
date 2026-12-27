import { test } from 'node:test';
import assert from 'node:assert/strict';
import { extraRole, regionFor } from '../lib/regions/index.mjs';
import { extra } from '../lib/regions/tide/extra.mjs';
import { coast } from '../lib/regions/tide/coast.mjs';

function picture(base, right, up, n, width, height, [l,t,r,b], atlas) {
  const at = (s,v) => base.map((x,i)=>x+s*right[i]*width+v*up[i]*height);
  return { p:[at(-.5,1),at(-.5,0),at(.5,0),at(.5,1)], n, atlas, solid:false,
    uv:[[l,t],[l,b],[r,b],[r,t]] };
}

function tile(c, solid=true) {
  return {c,solid,atlas:0,n:solid?[0,1,0]:[0,0,1],uv:[[8,8],[8,40],[40,40],[40,8]]};
}

function build(id, source, pass=()=>false) {
  const original = structuredClone(source);
  const result = extra(id, {anyPassable:pass}, source.slice(), picture, q=>q);
  assert.deepEqual(result.slice(0,source.length),original);
  const added = result.slice(source.length);
  for (const q of added) {
    assert.ok(q.detail && q.decal && !q.solid && q.atlas===0);
    assert.ok(q.p.flat().every(Number.isFinite) && Math.hypot(...q.n)>0);
    assert.ok(q.uv.flat().every(k=>k>=8 && k<=40));
  }
  return added;
}

test('only the six Nightmare maps pass through tide/extra',()=>{
  for (let id=1;id<=410;id++) {
    const active=[49,178,179,193,194,273].includes(id);
    assert.equal(extraRole(id)==='tide',active);
    assert.equal(regionFor(id)===extra,active);
    const quads=[];
    assert.equal(extra(id,{},quads,picture,q=>q),quads);
    assert.equal(quads.length,0);
  }
  for (const id of [10,11,13,14,15,28,112,114,117,118,119,120,122,123,124,125,139,140,141,196,197,199])
    assert.equal(regionFor(id),coast);
});

for (const [id,floor,glow,centre,width] of [
  [49,[45,0,11],[54,7,31],45,3],
  [178,[43,0,27],[25,10,43],43,3],
  [273,[31,0,17],[41,1,26],31,1],
  [194,[27,0,17],[28,7,1],27,3],
]) test(`map ${id} leaves the touch cells clear across the full exit`,()=>{
  const added=build(id,[tile(floor),tile(glow)]);
  assert.ok(added.some(q=>q.lit));
  for (const q of added) {
    if (q.p.every(([,y])=>y>2.5)) continue;
    const [x,w]=id===49 && q.p[0][2]>100 ? [52,2] : [centre,width];
    assert.ok([-1,1].some(sign=>q.p.every(([a])=>sign*(a-x)>=w)));
  }
  assert.deepEqual(build(id,[tile(floor)]),[]);
});

test('193 replaces only the entire split tree and leaves e6 clear',()=>{
  const art = [[31,3,25.98],[31,15,25.98],[29,19,25.98],[25,5,17.98]].map(c=>tile(c,false));
  const grid={tile:(x,y)=>256+x-12+8*(y-2)};
  const original=Array.from({length:194},(_,i)=>tile([25+i%8*2,1+2*(i%11),17+2*(i%5)],false));
  const bank=tile([31,0,27]), other=tile([31,1,27],false);
  const run=src=>extra(193,grid,src,picture,q=>q);
  const partial=[...art,...original.slice(1)];
  assert.equal(run(partial),partial);
  const result=run([bank,other,...art,...original]);
  assert.deepEqual(result.filter(q=>!q.detail),[bank,other]);
  const added=result.filter(q=>q.detail);
  assert.ok(added.some(q=>q.p.some(([,y,z])=>z>28&&y>10)));
  for (const q of added) {
    assert.ok(q.decal && !q.solid && q.p.flat().every(Number.isFinite));
    assert.ok(q.p.every(([,y,z])=>y>3||z<26));
    assert.ok(q.uv.flat().every(k=>k>=8 && k<=40));
    assert.ok(Math.hypot(...q.n)>0);
  }
});

test('179 supports only blocked pairs and keeps both approaches open',()=>{
  const floor=tile([27,0,27]);
  assert.deepEqual(build(179,[floor],x=>x%2===0),[]);
  const added=build(179,[floor]);
  assert.ok(added.length>0);
  assert.ok(added.every(q=>q.p.every(([x])=>x<24||x>30)));
});

test('the long vaulted passages use only fixed surfaces above the player',()=>{
  for(const [id,w,h,floor,light,shade] of [
    [49,30,80,[45,0,11],[54,7,31],[9,0,11]],
    [178,44,50,[43,0,27],[25,10,43],[67,0,39]],
    [194,30,40,[27,0,17],[28,7,1],[1,12,1]],
    [273,35,36,[31,0,17],[41,1,26],[1,12,1]],
  ]) {
    const base=[tile(floor),tile(light),tile(shade)];
    const original=extra(id,{},base.slice(),picture,q=>q);
    const result=extra(id,{w,h},base.slice(),picture,q=>q);
    const vault=result.slice(original.length);
    assert.ok(vault.length>0);
    for (const q of vault) {
      assert.ok(q.detail && !q.solid && q.p.flat().every(Number.isFinite));
      assert.ok(q.p.every(([x,y,z])=>x>0 && x<2*w && z>0 && z<2*h && y>2.4),id+' '+q.p);
      assert.ok(q.uv.flat().every(k=>k>=8&&k<=40));
      assert.ok(Number.isFinite(Math.hypot(...q.n))&&Math.hypot(...q.n)>0);
    }
  }
});

test('179 folds complete paired tiles only on blocked pod footprints',()=>{
  const grid={w:26,h:22,tile:(x,y,k)=>k===2&&y===6&&[4,5].includes(x)?692+x:0,
    anyPassable:(x,y)=>y!==6||![4,5].includes(x)};
  const bank=[tile([27,0,27]),tile([37,0,3])];
  const art=[];
  for (let row=0;row<3;row++) for (const side of [-1,1]) {
    art.push(tile([10+side,1+2*row,13],false),
      {...tile([10,1+2*row,13-side],false),n:[1,0,0]});
  }
  const render=(tiles,g=grid)=>extra(179,g,[...bank,...tiles],picture,q=>q).filter(q=>!q.detail);
  assert.deepEqual(render(art),bank);
  for (const tiles of [art.slice(1),art.slice(0,10)])
    assert.deepEqual(render(tiles),[...bank,...tiles]);
  assert.deepEqual(render(art,{...grid,anyPassable:()=>true}),[...bank,...art]);
});

test('193 keeps the track to the tree free of flower stalks',()=>{
  const grid={w:30,h:24,anyPassable:()=>true};
  const result=extra(193,grid,[tile([31,0,27]),tile([37,0,3])],picture,q=>q).slice(2);
  assert.ok(result.length);
  for (const q of result) {
    assert.ok(q.detail && !q.solid && q.p.flat().every(Number.isFinite));
    assert.ok(q.p.every(([x,y,z])=>y<.7 && (z<24 || x<30 || x>32)));
  }
});

test('178 shows the smith sign along the east aisle above the interaction tile',()=>{
  const grid={w:44,h:50,anyPassable:()=>false};
  const sources=[tile([43,0,27]),tile([25,10,43]),tile([67,0,39])];
  const run=value=>extra(178,{...grid,tile:(x,y,k)=>x===12 && y===23 && k===2 ? value : 0},
    sources.slice(),picture,q=>q);
  const original=run(0);
  const added=run(917);
  const panel=q=>q.n[0]===1 && q.p.every(([x,y,z])=>x>26 && x<27 && y>3 && y<5 && z>48 && z<50);
  assert.ok(!original.some(panel));
  assert.ok(added.some(q=>panel(q) && Math.max(...q.p.map(p=>p[2]))-Math.min(...q.p.map(p=>p[2]))>1.5));
  assert.ok(added.some(q=>panel(q)&&q.lit));
});
