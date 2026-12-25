import { test } from 'node:test';
import assert from 'node:assert/strict';
import { oxward } from '../lib/oxward.mjs';

function build(id,w,h,tiles,samples,extra=[],open=true) {
  const grid = {w,h, tile:(...at)=>tiles[at.join()] ?? 0, anyPassable:()=>open};
  const source = samples.map((c,i)=>({c, n:[0,1,0], uv:[[32*i,0]], solid:true, atlas:0}));
  const quads = [...structuredClone(source),...extra];
  const picture = (b,r,u,n,w,h,uv) => {
    const point = (s,t) => b.map((v,i)=>v+r[i]*s*w+u[i]*t*h);
    return {p:[point(-.5,1),point(-.5,0),point(.5,0),point(.5,1)],n,uv};
  };
  oxward(id,grid,quads,picture,q=>q);
  assert.deepEqual(quads.slice(0,source.length), source);
  const added = quads.slice(source.length+extra.length);
  for (const q of added) {
    assert.ok(q.detail && !q.solid && q.decal);
    assert.ok(q.p.flat().every(Number.isFinite));
    assert.ok(q.uv.flat().every(Number.isFinite));
  }
  return added;
}

test('9 only raises a complete inner grille and clears the way out of e11', () => {
  const bars = Array.from({length:64},(_,i)=>({
    atlas:0,c:[32+2*(i%8),1+2*(i%4),151],n:[0,0,i<32?1:-1],p:[[35,0,151],[35,2,151]],
  }));
  const gate = extra=>build(9,55,90,{'19,82,2':996,'19,79,2':252},
    [[21,3,120],[13,10,177],[43,8,177],[35,12,159]],extra);
  assert.deepEqual(gate(bars.slice(1)),[]);
  assert.ok(bars.every(b=>b.p[0][1]===0));
  const added=gate(bars);
  assert.ok(bars.every(b=>b.p[0][1]===3.4));
  assert.ok(added.some(q=>q.lit));
  const points = added.flatMap(q=>q.p);
  for (const side of [-1,1]) {
    assert.ok(points.some(([x,y,z])=>y>19 && z>164 && side*(x-39)>4));
    assert.ok(added.some(q=>q.lit && q.p.every(([x,y,z])=>side*(x-39)>6 && z>168 && y>6)));
  }
  // The ten panels remain behind the grille, with a clear approach from e11.
  const doors = added.filter(q=>q.p.every(([, ,z])=>Math.abs(z-164.036)<.0001));
  assert.equal(doors.length,10);
  assert.ok(points.some(([x,y,z])=>Math.abs(x-39)<.18 && Math.abs(y-1.79)<.18 && z>164.1));
  assert.ok(!points.some(([x,y,z])=>Math.abs(x-39)<1 && y<2 && z>164.2));
  assert.ok(added.length<1900);
  for (const q of added) for (const [x,y,z] of q.p)
    assert.ok(Math.abs(x-39)>=5 || y>3 || Math.abs(z-151)>1.1);
});

for (const [id,w,h,tiles,samples,ceiling] of [
  [153,25,50,{'14,2,2':1006,'14,12,0':3712},
    [[47,7,28],[25,8,1],[9,4,1],[1,4,65],[13,4,17],[15,4,17],[19,0,57]],null],
  [154,44,50,{'21,23,1':3516,'21,12,1':3508},
    [[23,14,17],[21,4,15],[65,1,73],[25,1,60],[25,14,19]],13.9],
  [155,110,38,{'40,36,0':3344},
    [[61,11,4],[111,13,41],[60,5,39],[18,17,31],[31,9,58],[15,0,61],[129,15,37]],12.78],
]) {
  test(id+' scenery requires its original layout and a complete palette',()=>{
    const scene=(s,open=true)=>build(id,w,h,tiles,s,[],open);
    assert.deepEqual(scene(samples,false),[]);
    assert.deepEqual(scene(samples.slice(1)),[]);
    const faces=scene(samples);
    assert.ok(faces.some(q=>q.lit));
    if (ceiling) {
      const panels=faces.filter(q=>q.n[1]===-1 && q.p.every(v=>v[1]===ceiling));
      assert.equal(panels.length,id===154?143:172);
      if (id===155) {
        const roof=faces.filter(q=>q.n[1]===-1 && q.p.every(v=>v[1]===25.9));
        assert.equal(roof.length,85);
        assert.ok(roof.every(q=>q.p.every(v=>v[2]>=24 && v[2]<=44)));
      }
      assert.ok(panels.every(q=>q.both===false && q.p.every(v=>v[2]>=(id===154?24:44))));
    } else {
      for (const q of faces) for (const [x,y] of q.p)
        assert.ok(y>2.25 || Math.abs(x-29)>.95);
    }
  });
}

test('23 clears the riders and leaves the stop in darkness',()=>{
  const geometry = [[31,136,17],[51,136,15],[65,3,154],[53,0,177]];
  const grid = {w:55,h:100,tile:(...c)=>({'33,9,2':18,'33,77,2':900,'33,57,0':8000}[c.join()]??0),
    anyPassable:(x,y)=>x===33 && (y===9 || y===77)};
  const quads = geometry.map((c,i)=>({c,uv:[[32*i,0]],solid:true,atlas:0}));
  oxward(23,grid,quads,(b,r,u,n,w,h)=>({p:[-.5,.5].flatMap(a=>[0,1].map(t=>
    b.map((p,i)=>p+a*r[i]*w+t*u[i]*h)))}),q=>q);
  const added=quads.slice(geometry.length);
  assert.equal(added.filter(q=>q.lit).length,12);
  for (const q of added) {
    assert.ok(q.detail && !q.solid);
    for (const [x,y,z] of q.p) {
      if (q.lit) assert.ok(Math.abs(z-115)>20);
      assert.ok(Math.abs(x-67)>3 || y>(154-z)*136/134+4);
    }
  }
});
