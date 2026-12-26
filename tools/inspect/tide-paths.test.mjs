import { test } from 'node:test';
import assert from 'node:assert/strict';
import { regionFor } from '../lib/regions/index.mjs';
import { forest } from '../lib/regions/tide/forest.mjs';
import { wood } from '../lib/regions/tide/wood.mjs';

function picture(base,right,up,n,w,h,[l,t,r,b],atlas) {
  const corner = (s,v) => base.map((x,i) => x+s*right[i]*w+v*up[i]*h);
  return {p:[corner(-.5,1),corner(-.5,0),corner(.5,0),corner(.5,1)],
    uv:[[l,t],[l,b],[r,b],[r,t]],n,atlas,solid:false,both:true};
}

function prepare(q) {
  q.c = [0,1,2].map(i => q.p.reduce((s,p) => s+p[i]/4,0));
  return q;
}

// Synthetic atlas with padding, including a nonzero row. A swatch has to
// stay inside its own tile and move with it when the atlas is repacked.
function fixture(w,h,tiles,anchors,offset=0) {
  const quads = [];
  function source([x,y,z],solid=true) {
    const l = 8+48*quads.length+offset;
    const q = picture([x,y,z+1],[1,0,0],[0,0,-1],[0,1,0],2,2,[l,56,l+32,88],0);
    quads.push(prepare({...q,solid}));
  }
  for (const p of anchors) source(p);
  const grid = {w,h,tile:(x,y,k) => tiles[[x,y,k]] ?? 0,
    anyPassable:(x,y) => !(x>=20 && x<=22 && (y===12 || y===13))};
  return {quads,grid,source};
}

function build(id,{grid,quads},pass=forest) {
  const original = new Set(quads);
  const result = pass(id,grid,quads.slice(),picture,prepare);
  const added = result.filter(q => !original.has(q));
  assert.ok(added.length);
  for (const q of added) {
    assert.ok(q.solid || (q.detail && q.decal && !q.both));
    assert.ok(q.n.every(Number.isFinite));
    for (const [x,y,z] of q.p) {
      assert.ok(Number.isFinite(y) && x>=0 && x<=grid.w*2 && z>=0 && z<=grid.h*2,
        'outside map at '+[x,y,z]);
    }
    const [l,t] = q.uv[0], [r,b] = q.uv[2];
    assert.ok(t>=56 && b<=88 && l%48>=8 && r-l<=40-l%48 && r>l && b>t);
  }
  return {result,added};
}

function aisle(quads,left,right,north,south,base=0) {
  for (const q of quads) assert.ok(
    q.p.every(([x])=>x<=left) || q.p.every(([x])=>x>=right) ||
    q.p.every(([,,z])=>z<=north) || q.p.every(([,,z])=>z>=south) ||
    q.p.every(([,y])=>y<=base) || q.p.every(([,y])=>y>=base+2.6),
    'blocked path near '+q.c);
}

test('44 replaces the six closed pear-tree columns and reconnects the seven lights', () => {
  const src = fixture(30,25,{'10,19,2':392,'20,12,2':485,'22,12,2':487},
    [[3,3,6],[19,12,39],[43,1,24],[43,3,24],[45,5,24]]);
  for (const q of src.quads.slice(2)) q.n=[0,0,-1];
  for (const z of [25,27]) for (const x of [41,43,45]) src.source([x,10,z]);
  for (const p of [[25,.94,39],[23,3,41],[27,3,41]]) {
    src.source(p,false);
    src.source(p,false);
  }
  const {result,added} = build(44,src,regionFor(44));
  assert.equal(added.filter(q=>q.lit).length,28);
  assert.equal(result.filter(q=>!q.solid && !q.detail).length,0);
  assert.equal(added.filter(q=>q.solid && q.n[1]===1 && [2,4].includes(q.c[1])).length,6);
  aisle(added,21,27,32,50);
  aisle(added,40,46,19,23.5);
  src.grid.anyPassable=()=>true;
  const fallback = build(44,src);
  assert.equal(fallback.added.filter(q=>q.solid).length,0);
});

test('both entrances in 161, the side path and the east cutting on 45 stay open',()=>{
  const trail=fixture(140,170,{'69,3,0':6004},[[3,-1,292],[139,24,7]]);
  const a=build(161,trail,regionFor(161)).added;
  assert.ok(a.every(q=>!q.solid));
  aisle(a,239,245,0,17,20);
  aisle(a,135,143,4.6,5.4,20);
  aisle(a,0,10,293,295,-4);
  const side=fixture(30,30,{'25,23,0':6004},[[3,3,46],[51,8,47]]);
  aisle(build(162,side).added,0,16,47,51);
  const gate = offset => fixture(40,50,{'35,44,0':8056,'34,44,0':8057},
    [[69,3,90],[69,8,95]],offset);
  const first=build(45,gate(0)).added, second=build(45,gate(96)).added;
  aisle(first,52,80,90.65,93.35);
  assert.equal(first.length,second.length);
  for (let i=0; i<first.length; i++) {
    assert.deepEqual(first[i].p,second[i].p);
    assert.deepEqual(first[i].uv.map(([u,v])=>[u+96,v]),second[i].uv);
  }
  const partial=gate(0);
  partial.quads.pop();
  assert.equal(forest(45,partial.grid,partial.quads,picture,prepare).length,1);
});

test('25 keeps the sewer door, the monkey route and the fish-market exit clear',()=>{
  const src=fixture(30,30,{'13,13,2':303,'13,14,2':889},
    [[1,0,47],[7,6,13],[23,8,7],[7,0,29],[23,8,17],[45,12,29],
     [44,5,35],[23,3,28],[31,3,28],[7,5,34],[7,1,34]]);
  const pass=regionFor(25);
  const {added}=build(25,src,pass);
  assert.ok(added.every(q=>!q.solid));
  aisle(added,26,28,26,33);
  aisle(added,10,20,0,16);
  aisle(added,56,60,46.6,58);
  const partial=src.quads.slice(1);
  assert.deepEqual(pass(25,src.grid,partial,picture,prepare),partial);
});

test('the taper joins both sides of each bend and seals the two ends',()=>{
  const out=[];
  wood(out,prepare).limb([[0,1,2,.48],[1,3,1,.31],[2,4,0,.1]],[8,56,38,86],8);
  const edges=new Map();
  for (const {p,n} of out) {
    assert.ok(Math.abs(Math.hypot(...n)-1)<1e-8);
    for (let i=0; i<4; i++) {
      const a=p[i].join(','), b=p[(i+1)%4].join(',');
      assert.notEqual(a,b);
      const key=[a,b].sort().join('/');
      edges.set(key,(edges.get(key)??0)+(a<b?1:-1));
    }
  }
  assert.equal(edges.size,2*out.length);
  for (const count of edges.values()) assert.equal(count,0);
});

test('161 joins the two levels along the western trail and preserves the spider trigger',()=>{
  const trail=fixture(140,170,{'69,3,0':6004,'30,36,0':1622,'29,43,2':762,'27,48,0':3684},
    [[3,-3,292],[3,-1,292],[3,5,292],[139,24,7]]);
  const rows=[[27,38],[27,38],[27,36],[27,36],[27,35],[29,35],[30,30],
    [27,34],[27,33],[27,32],[27,31],[27,31],[27,31],[29,31],[26,31],[26,30],[26,29],[26,29]];
  const set=new Set();
  for (let z=29; z<=48; z++) for (let x=25; x<=39; x++) {
    const row=rows[z-30];
    let h=z===48?-2:z===29?20:42;
    if (row && x>=row[0] && x<=row[1]) {
      h=40-(z-29.5)*22/18;
      if (z===30 && x<=28) h=29.09;
      if (z===47 && x<=27) h=8.91;
      if (z>=37 && z<=39 && x>=32) h=20;
      set.add([2*x+1,2*z+1].join());
    }
    trail.source([2*x+1,h,2*z+1]);
  }
  const web=[59,25.72,85];
  trail.source(web,false);
  const marker=trail.quads.at(-1), untouched=trail.quads.find(q=>q.c[0]===53 && q.c[2]===73);
  const result=forest(161,trail.grid,trail.quads.slice(),picture,prepare);
  assert.ok(result.includes(untouched));
  assert.ok(!result.includes(marker));
  assert.ok(result.some(q=>!q.solid && q.c[0]===59 && Math.abs(q.c[1]-2.96)<.001 && q.c[2]===85));
  const points=new Map();
  for (const q of result) {
    if (!q.solid || q.n[1]!==1 || !set.has([q.c[0],q.c[2]].join())) continue;
    for (const [x,y,z] of q.p) {
      const key=x+','+z;
      if (points.has(key)) assert.equal(y,points.get(key));
      points.set(key,y);
    }
  }
  // Sample the centres of consecutive Minecraft blocks in both directions.
  // A single step can change the support height by at most one block.
  const path=[28,28,29,30,30,30,30,30,30,29,29,29,29,29,29,29,27,27];
  let prev=20;
  for (let i=0; i<36; i++) {
    const x=2*path[Math.floor(i/2)], z=60+i;
    const z0=z-z%2;
    const a=points.get(x+','+z0), b=points.get(x+','+(z0+2));
    const next=Math.round(a+(b-a)*(i%2 ? .75 : .25));
    assert.ok(Math.abs(next-prev)<=1, 'discontinuity at '+[x,z]);
    prev=next;
  }
  assert.equal(prev,-2);
  assert.equal(points.get('54,60'),20);
  assert.equal(points.get('54,96'),-2);
  assert.equal(path[43-30],29);
  for (let z=82; z<=92; z+=2) for (const x of [58,60,62])
    assert.equal(Math.round(points.get(x+','+z)),2, 'level spider landing');
  const damaged=trail.quads.filter(q=>q.c[0]!==59 || q.c[2]!==87);
  assert.ok(forest(161,trail.grid,damaged,picture,prepare).includes(marker));
});

test('both portals of the Hanover cutting have clear headroom under the lining',()=>{
  const f=fixture(40,50,{'35,44,0':8056,'13,38,2':69,'14,38,2':70,
    '15,38,2':68,'16,38,2':69,'17,38,2':70},[[69,3,90],[69,8,95],[37,7,24],[57,10,55]]);
  f.grid.anyPassable=x=>x!==15;
  for (const z of [76.02,77.98]) {
    for (const x of [27.01,29,33,34.99]) for (let y=1; y<12; y+=2) f.source([x,y,z],false);
    f.source([31,1,z],false);
  }
  for (const x of [26.02,35.98]) for (let y=1; y<12; y+=2) f.source([x,y,77],false);
  const {result,added}=build(45,f);
  const originals=result.filter(q=>!q.solid && !q.detail);
  assert.equal(originals.length,42);
  assert.ok(originals.every(q=>q.c[1]>=5 || q.c[0]===31));
  for (const x of [28,34]) {
    // The wedge-shaped border slopes above the outer shoulders of the
    // opening. Test the actual edge at head height, not its bounding box.
    for (const {p,c} of added) {
      if (c[2]<75 || c[2]>79) continue;
      for (let i=0; i<4; i++) {
        const [u,h]=p[i], [v,k]=p[(i+1)%4];
        if (h>2.6 && k>2.6) continue;
        const t=h===k ? 0 : Math.max(0,Math.min(1,(2.6-h)/(k-h)));
        assert.ok(Math.abs(u+t*(v-u)-x)>1.5);
        if (h<2.6) assert.ok(Math.abs(u-x)>1.5);
      }
    }
    const vault=added.filter(q=>Math.abs(q.c[0]-x)<.1 && Math.abs(q.c[2]-77)<.1 &&
      q.n[1]<-.99 && q.c[1]>3.7 && q.c[1]<4);
    assert.equal(vault.length,1);
  }
  f.quads.pop();
  assert.equal(build(45,f).result.filter(q=>!q.solid && !q.detail).length,61);
});

test('162 lays the remains under the ribs, leaving the sword and the open notch clear',()=>{
  const tiles={'25,23,0':6004,'22,17,2':885};
  const f=fixture(30,30,tiles,[[3,3,46],[51,8,47],[33,0,37],[34,5,31],[34,3,31]]);
  f.quads[3].n=f.quads[4].n=[-1,0,0];
  const plots=new Set();
  for (const [row,end] of [[13,22],[14,23],[15,24],[16,24],[17,24],[18,19]])
    for (let x=17; x<=end; x++) {
      if (x===22 && row===17) continue;
      tiles[[x,row,2]]=848+8*(row-13)+x-17;
      f.source([x*2+1,x<22?12:x<24?10:8,row*2+1]);
      plots.add([x,row].join());
    }
  f.grid.anyPassable=(x,z)=>!plots.has([x,z].join());
  f.source([45,0,35]);
  const floor=f.quads.at(-1);
  f.source([45,2,35]);
  for (const y of [1,3,5,7,9]) {
    f.source([45,y,36],y!==1);
    f.quads.at(-1).n=[0,0,1];
  }
  const {result,added}=build(162,f);
  assert.ok(result.includes(floor));
  assert.equal(added.filter(q=>q.solid && q.c[1]===0).length,plots.size);
  assert.ok(!result.some(q=>q.c[0]===45 && q.c[2]===36 && q.c[1]>0));
  aisle(added,46,48,36,41);
  aisle(added,44.4,45.6,34.4,38);
  tiles['22,17,2']=0;
  assert.equal(build(162,f).added.filter(q=>q.solid).length,0);
});

test('161 vine ladder has 18 successive treads, including the two half-block ties',()=>{
  const tiles={'69,3,0':6004,'121,132,2':382,'121,133,2':390};
  const source=fixture(140,170,tiles,[[3,-1,292],[139,24,7]]);
  const originals=[];
  for (let row=72; row<=80; row++) {
    tiles[[100,row,2]]=row===80?390:382;
    source.source([201,0,2*row+1]);
    const q=source.quads.at(-1);
    q.p=q.p.map(([x,,z])=>[x,162-z,z]);
    originals.push(prepare(q));
  }
  const {result,added}=build(161,source);
  const ladder=result.filter(q=>q.solid && q.c[0]===201);
  assert.equal(ladder.length,9);
  for (const [i,q] of ladder.entries()) {
    assert.deepEqual(q.uv,originals[i].uv);
    const y=q.p[0][1], end=q.p[1][1];
    if (i) assert.equal(ladder[i-1].p[1][1],y);
    for (const f of [.25,.75]) {
      const centre=y*(1-f)+end*f;
      assert.equal(Math.round(centre),18-i*2-(f>.5?1:0));
      assert.ok(Math.abs(centre-Math.floor(centre)-.5)>.0001);
    }
  }
  assert.equal(ladder[0].p[0][1],18);
  assert.equal(ladder.at(-1).p[1][1],0);
  const detail=added.filter(q=>!q.solid);
  aisle(detail,200.3,201.7,144,162);
  aisle(detail,242.3,243.7,264,268,-4);
  tiles['100,74,2']=0;
  assert.ok(build(161,source).result.includes(originals[2]));
});

test('the cage stays within its closed plot and leaves the path to 162/e7 open',()=>{
  const tiles={'25,23,0':6004};
  const f=fixture(30,30,tiles,[[3,3,46],[51,8,47],[46,3,19],[46,1,19],
    [49,3,22],[49,5,22],[51,1,22],[53,3,20],[53,1,20],[45,0,21]]);
  for (const q of f.quads.slice(2,-1)) q.n=[0,0,1];
  for (const [x,z,id] of [[23,8,915],[24,8,934],[23,9,923],[24,9,924],
      [25,9,927],[23,10,931],[24,10,932],[25,10,935]]) {
    f.source([2*x+1,x===25?4:6,2*z+1]);
    tiles[[x,z,2]]=id;
  }
  f.grid.anyPassable=(x,z)=>!tiles[[x,z,2]];
  const {added}=build(162,f);
  assert.equal(added.filter(q=>q.solid && q.n[1]===1).length,8);
  assert.ok(added.some(q=>q.c[0]>48 && q.c[1]>7 && q.c[2]<20));
  aisle(added,40,45.8,5,22);
  aisle(added,45.9,54,22.25,24);
  f.grid.anyPassable=()=>true;
  assert.ok(build(162,f).added.every(q=>!q.solid));
});

test('44 restores the five closed stump and snag tiles with their original footprints',()=>{
  const tiles={'10,19,2':392};
  const source=fixture(30,25,tiles,[[3,3,6],[19,12,39],[20,5,31],[28,7,29],
    [54,1,9],[49,1,6],[49,3,6],[25,3,28],[21,1,30],[51,1,8],[51,3,8],
    [51,0,9],[23,0,29],[21,0,33]]);
  const plots=[[25,3,372,8],[26,3,373,8],[12,14,614,6],[13,14,615,6],[10,15,717,4]];
  const tops=[];
  for (const [x,z,id,h] of plots) {
    tiles[[x,z,2]]=id;
    source.source([2*x+1,h,2*z+1]);
    tops.push(source.quads.at(-1));
  }
  source.grid.anyPassable=(x,z)=>!tiles[[x,z,2]];
  const {result,added}=build(44,source);
  assert.ok(tops.every(q=>!result.includes(q)));
  const beds=added.filter(q=>q.solid && q.n[1]===1);
  assert.deepEqual(beds.map(q=>q.c),plots.map(([x,z])=>[2*x+1,0,2*z+1]));
  aisle(added,47,49.8,5,10);
  aisle(added,22.3,23.7,27,32);
  tiles['10,15,2']=0;
  const partial=build(44,source);
  assert.ok(tops.every(q=>partial.result.includes(q)));
});

test('25 turns just the three painted guns outwards and keeps the waterline clear',()=>{
  const tiles={'13,13,2':303,'13,14,2':889,'4,16,2':695,'4,20,2':695,'4,25,2':695};
  const f=fixture(30,30,tiles,[[1,0,47],[7,6,13],[23,8,7],[7,0,29],[23,8,17],
    [45,12,29],[44,5,35],[23,3,28],[31,3,28],[7,5,34],[7,1,34]]);
  const panels=[];
  for (let z=21; z<53; z+=2) for (const [x,y] of [[8.02,1],[9,1],[9.98,1],[8.02,3],[9.98,3]]) {
    f.source([x,y,z],false);
    panels.push(f.quads.at(-1));
  }
  const {added,result}=build(25,f,regionFor(25));
  assert.ok(panels.every(q=>!result.includes(q)));
  for (const z of [33,41,51])
    assert.ok(added.some(q=>q.c[0]>11.65 && q.c[1]>2.84 && Math.abs(q.c[2]-z)<.26));
  aisle(added,10.43,12,30,52);
  f.quads.pop();
  assert.ok(build(25,f,regionFor(25)).result.includes(panels[0]));
});

test('161 grounds a tree with a missing half of the crown and preserves adjacent tiles',()=>{
  const tiles={'69,3,0':6004,'118,13,2':206};
  const f=fixture(140,170,tiles,[[3,-1,292],[139,24,7],[237,21,27],[235,20,27]]);
  f.grid.anyPassable=(x,z)=>x!==118 || z!==13;
  for (const [dx,dz] of [[-1,0],[1,0],[0,-1],[0,1]]) {
    f.source([237+dx,20.5,27+dz]);
    f.quads.at(-1).n=[dx,0,dz];
  }
  for (const u of [235,237]) for (let h=0; h<(u===235?4:5); h++)
    for (const [dx,dz] of [[-.98,0],[.98,0],[0,-.98],[0,.98]])
      f.source([u+dx,22+(u===235?1:0)+h*2,27+dz],false);
  const {added,result}=build(161,f);
  assert.ok(result.includes(f.quads[3]));
  assert.ok(!result.includes(f.quads[2]));
  assert.deepEqual(added.filter(q=>q.solid).map(q=>q.c),[[237,20,27]]);
  assert.ok(added.some(q=>q.c[0]>239 && q.c[1]>24 && q.c[2]<30));
  aisle(added,238.4,239.6,24,30,20);
  f.grid.anyPassable=()=>true;
  assert.ok(build(161,f).result.includes(f.quads[2]));
});

test('162 aligns the two sets of piles without narrowing either turn to the rear pickup',()=>{
  const tiles={'25,23,0':6004,'20,6,2':810,'19,5,2':774};
  for (let x=12; x<=15; x++) tiles[[x,5,2]]=773;
  const f=fixture(30,30,tiles,[[3,3,46],[51,8,47],[41,0,11],[35,3,14],
    [25,1,22],[25,5,22],[23,0,23],[27,3,14],[27,0,15],[21,4,7],[19,3,22],[19,1,22]]);
  for (const q of f.quads.slice(2)) if (q.c[1]===1 || q.c[1]===3 || q.c[1]===5) q.n=[0,0,1];
  for (const x of [10,11,12,16,17,18,19,20]) for (let z=8; z<=10; z++) {
    tiles[[x,z,2]]=z===8 ? x===20?818:817 : 825;
    if (x<=12) f.source([2*x+1,x===10?(z===8?8:4):6,2*z+1]);
  }
  f.grid.anyPassable=(x,z)=>![817,818,825].includes(tiles[[x,z,2]]);
  for (let i=0; i<39; i++) f.source([33+i%5*2,1,17+2*(i%3)],false);
  const {result,added}=build(162,f);
  assert.equal(added.filter(q=>q.solid && q.n[1]===1).length,9);
  assert.ok(!result.includes(f.quads.at(-1)));
  aisle(added,26.4,31.6,14.4,23);
  aisle(added,26.4,41.6,14.4,15.6);
  aisle(added,40.4,41.6,5,15.6);
  tiles['20,6,2']=0;
  assert.ok(build(162,f).result.includes(f.quads.at(-1)));
});
