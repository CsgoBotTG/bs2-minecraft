import { test } from 'node:test';
import assert from 'node:assert/strict';
import { market } from '../lib/regions/tide/market.mjs';

function picture(base,right,up,n,w,h,[l,t,r,b],atlas) {
  const at = (u,v) => base.map((s,i) => s+w*u*right[i]+h*v*up[i]);
  return { p:[at(-.5,1),at(-.5,0),at(.5,0),at(.5,1)], n, atlas, solid:false,
    uv:[[l,t],[l,b],[r,b],[r,t]] };
}

function tile(x,y,z,atlas=0,solid=true) {
  return { c:[x,y,z], n:[0,1,0], atlas, solid, uv:[[56,8],[56,40],[88,40],[88,8]] };
}

function detail(id, grid, input) {
  const before = structuredClone(input);
  const out = market(id,grid,[...input],picture,q => q);
  assert.deepEqual(input,before);
  for (const q of input) if (q.solid) assert.ok(out.includes(q));
  const added = out.filter(q => q.detail);
  for (const q of added) {
    assert.ok(!q.solid && q.decal);
    for (const [i,max] of [[0,2*grid.w],[2,2*grid.h]]) {
      const center=q.p.reduce((s,p) => s+p[i],0)/4;
      assert.ok(center>0 && center<max);
    }
    for (const [x,y,z] of q.p)
      assert.ok(x>=0 && x<=grid.w*2 && z>=0 && z<=grid.h*2 && Number.isFinite(y));
    if (!q.both) {
      // The client uses vertex order for culling, even on emissive props.
      const [a,b]=q.p.slice(1,3).map(p=>p.map((v,i)=>v-q.p[0][i]));
      const normal=[a[1]*b[2]-a[2]*b[1],a[2]*b[0]-a[0]*b[2],a[0]*b[1]-a[1]*b[0]];
      assert.ok(normal.reduce((sum,v,i)=>sum+v*q.n[i],0)>0);
    }
    for (const [u,v] of q.uv) assert.ok(u>=56 && u<=88 && v>=8 && v<=40);
  }
  return added;
}

const spans = [[3,16],[18,15],[30,16]];
const bridge = {
  w:42,h:29,
  tile(x,z,layer) {
    if (!layer) return z===11 && [4,5,6,19,20,21,31,32,33].includes(x) ? 2672 : 0;
    if (x===15 && z===14) return 646;
    for (const [a,b] of spans)
      if (z===b && x>=a && x<=a+4) return [637,638,638,638,639][x-a];
    return 0;
  },
  anyPassable(x,z) { return !this.tile(x,z,0); },
};

test('127 retains the animated pools and both drops, including the jump from e22', () => {
  const lava = [4,5,6,19,20,21,31,32,33].map(x => tile(2*x+1,-.12,23,1));
  const added = detail(127,bridge,[tile(31,0,29), ...lava]);
  const falls = added.filter(q => q.atlas===1);
  assert.ok(falls.length && falls.every(q => q.lit && q.both));
  for (const [x,z] of spans)
    assert.ok(added.some(q => q.atlas===0 && q.p.some(([u,y,v]) =>
      u>2*x+3 && u<2*x+7 && v>2*z && v<2*z+2 && y>.15)));
  for (const q of added) {
    if (q.atlas===0) assert.ok(q.p.every(([,y]) => y<=.22));
    else {
      for (const x of [20,32])
        assert.ok(q.p.every(([u]) => u<=2*x) || q.p.every(([u]) => u>=2*x+2));
      assert.ok(q.p.every(([, ,v]) => v<26));
    }
  }
});

test('127 skips missing art and interrupted track', () => {
  assert.deepEqual(detail(127,bridge,[]),[]);
  assert.deepEqual(detail(127,{...bridge,anyPassable:()=>false},[tile(31,0,29)]),[]);
  assert.deepEqual(detail(127,{...bridge,anyPassable:()=>true},[tile(39,0,23,1)]),[]);
});

test('129 keeps the trusses above the flower room and west of the shaft', () => {
  const grid = {w:80,h:100,tile:(x,z) => x===32 && z===6 ? 994 : x===40 && z===8 ? 15 : 0};
  const art = [tile(65,138,17),tile(65,141,12),tile(81,138,17)];
  const trusses = detail(129,grid,art);
  assert.ok(trusses.some(q => q.lit));
  assert.ok(trusses.every(q => q.p.every(([x,y]) => x<80 && y>140.5)));
  assert.deepEqual(detail(129,grid,art.slice(1)),[]);
});

test('47 does not place the outward face of its leftmost chute beyond the map', () => {
  const grid={w:23,h:50,anyPassable:()=>false,tile:(x,z) => x===0 && z===29 ? 2672 : 0};
  const chute=detail(47,grid,[tile(1,-.12,59,1)]);
  assert.ok(chute.length>0 && chute.every(q => q.lit && q.atlas===1));
});

function panel(x,y,z,normal=[0,0,1]) {
  return {...tile(x,y,z,0,false),n:normal};
}

test('126 keeps both I32 pickups visible from all four approaches at eye height', () => {
  for (const [x,z] of [[30,13],[35,19]]) {
    const grid={w:110,h:26,anyPassable:(i,j)=>i!==x || j!==z,
      tile:(i,j,k)=>i===x && j===z && k===2 ? 443 : 0};
    const X=x*2+1, Z=z*2+1, tree=[];
    for (const dx of [-2,0,2]) for (const y of [1,3,5]) {
      const p=[X+dx,y+Math.abs(dx),Z+Math.abs(dx)];
      tree.push(panel(...p),panel(...p,[1,0,0]));
    }
    // Rays to the sparkle at y=1.27 from adjacent cells at y=1.62 lie
    // in the two axial strips. Leave a margin for the glow in each.
    const low=detail(126,grid,tree).filter(q=>q.p.some(([,y])=>y<=1.62));
    assert.ok(low.length>0);
    for (const q of low) {
      for (const [axis,centre] of [[0,X],[2,Z]])
        assert.ok([-1,1].some(d=>q.p.every(p=>(p[axis]-centre)*d>.14)));
    }
  }
});

test('128 puts the yellow tree behind the item and leaves the path to the lift open', () => {
  const grid={w:28,h:20,anyPassable:(x,z)=>x!==25 || z!==6,
    tile:(x,z) => x===25 && z===6 ? 454 : x===25 && z===3 ? 430 : 0};
  const tree=[1,3].flatMap(y=>[panel(49,y,13),panel(53,y,13)]);
  for (const y of [1,3,5,7]) tree.push(panel(51,y,13),panel(51,y,13,[1,0,0]));
  const crown=detail(128,grid,tree);
  assert.ok(crown.length>0);
  const trunk=crown.flatMap(q=>q.p).filter(([,y])=>y<=2.45);
  assert.ok(trunk.length>0 && trunk.every(([x,,z])=>x>51 && x<52 && z>12 && z<13));
  assert.deepEqual(detail(128,grid,tree.slice(1)),[]);
});

test('86 keeps the north stall walkable and the south pickups in front of their trays', () => {
  for (const [x,z,count] of [[50,14,7],[51,54,9]]) {
    const grid={w:70,h:88,anyPassable:(i,j) => z===14 && j===14 && i>x && i<x+count-1,
      tile(i,j,layer) {
        if (layer!==2 || i<x || i>=x+count || j<z-3 || j>z) return 0;
        const corner=i===x || i===x+count-1;
        return [corner?478:z===54?153:0,corner?470:486,462,454][z-j];
      }};
    const u=2*x+1,v=2*z+1.98;
    const art=[panel(u,1,v),panel(u,5,v),panel(u+2,3,v),panel(u+2,1,v)];
    const roof=detail(86,grid,art);
    assert.ok(roof.some(q => q.lit));
    const inside=roof.flatMap(q => q.p).filter(([a,b]) => a>u+1 && a<u+2*count-3 && b<2.4);
    if (z===14) assert.equal(inside.length,0);
    else assert.ok(inside.length>0 && inside.every(([, ,c]) => c<2*z+1));
    assert.deepEqual(detail(86,grid,art.slice(1)),[]);
  }
});

test('91 clears the monkey chase, even under the two lower awnings', () => {
  const grid={w:55,h:20,tile:(x,z) => z===6 && x===41 ? 936 : 0};
  const roof=detail(91,grid,[[59,-1,20],[61,-3,20],[69,1,20],[85,-1,18]].map(p => tile(...p)));
  assert.ok(roof.some(q => q.lit));
  assert.ok(roof.every(q => q.p.every(([,y]) => y>-1.6)));
});

test('86 keeps the produce counter open toward e21 and the approach clear', () => {
  const grid={w:70,h:88,anyPassable:(x,z)=>z===54,
    tile(x,z,layer) {
      if (layer!==2 || x<45 || x>48) return 0;
      return z===53 ? x+155 : z===50 ? x+135 : 0;
    }};
  const art=[];
  for (const x of [91,93,95,97]) for (let y=1;y<12;y+=2) {
    art.push(panel(x,y,107.98),panel(x,y,106.02,[0,0,-1]));
    if (x===91 || x===97) art.push(panel(x,y,107,[1,0,0]));
  }
  const added=detail(86,grid,art);
  assert.ok(added.some(q=>q.p.some(([,y])=>y>7)));
  for (const q of added) {
    const min=i=>Math.min(...q.p.map(p=>p[i])),max=i=>Math.max(...q.p.map(p=>p[i]));
    assert.ok(max(2)<108 || min(1)>2.45);
    if (min(0)<95 && max(0)>95) assert.ok(max(1)<1.62 || min(1)>2.5);
  }
  assert.deepEqual(detail(86,grid,art.slice(1)),[]);
});

test('86 leaves both the freezer lane and the five pier exits open under the fittings', () => {
  const grid={w:70,h:88,tile(x,z,layer) {
    if (layer===2 && x>=27 && x<31 && (z===20 || z===21)) return 700+x-27+(z-20)*8;
    if (x===65 && layer===0) return z===42 ? 5801 : z===48 ? 4403 : 0;
    return x===66 && z===43 && layer===2 ? 815 : 0;
  }};
  const anchors=[[54,3,45],[70,3,45],[121,7,162],[115,1,26],[133,3,86]].map(p=>tile(...p));
  const sail=[];
  for (const x of [55,57,59,61]) for (const y of [3,5])
    sail.push(panel(x,y,45.05),panel(x,y,44.95,[0,0,-1]));
  const gates=detail(86,grid,[...sail,...anchors]);
  assert.ok(gates.some(q=>q.lit && q.p[0][0]<70));
  assert.ok(gates.some(q=>q.lit && q.p[0][0]>120));
  assert.ok(gates.every(q=>q.p.every(([x,y])=>y>2.45 && x<138)));
  assert.ok(detail(86,grid,[...sail.slice(1),...anchors]).every(q=>q.p[0][0]>120));
});

test('86 joins the prow within the closed hull south of e25', () => {
  const grid={w:70,h:88,anyPassable:()=>false,tile:(x,z)=>633+x-42+(z-36)*8};
  const bow=[];
  for (const [x,z] of [[83,79],[85,77],[87,75],[89,75],[91,75],[93,75],[95,77],[97,79]]) {
    for (const y of [1,3]) {
      bow.push(panel(x,y,z+.98),panel(x,y,z-.98,[0,0,-1]));
      if (x<87 || x>93) bow.push(panel(x+.98,y,z,[1,0,0]),panel(x-.98,y,z,[-1,0,0]));
      if (x===87 || x===93) bow.push(panel(x,y,z,[1,0,0]));
    }
    if (x===83 || x===97) bow.push(panel(x,5,z+.98),panel(x,5,z-.98,[0,0,-1]));
  }
  const hull=detail(86,grid,bow);
  assert.ok(hull.some(q=>Math.abs(q.n[0]*q.n[2])>.25));
  assert.ok(hull.every(q=>q.p.every(([x,,z])=>z>72 && z<=80 && Math.abs(90-x)<8)));
  assert.deepEqual(detail(86,{...grid,anyPassable:()=>true},bow),[]);
});

test('91 hangs the catch within blocked tiles and keeps the aisles clear', () => {
  const grid={w:55,h:20,anyPassable:()=>false,tile:(x,z)=>x<20 ? 779+x-17+(z-9)*8 : 0};
  const line=[];
  for (const x of [35,37,39]) for (const y of [-3,-1])
    line.push(panel(x,y,19),panel(x,y,19,[1,0,0]));
  const rack=detail(91,grid,line);
  assert.ok(rack.some(q=>Math.abs(q.n[0]*q.n[2])>.25));
  assert.ok(rack.every(q=>q.p.every(([x,,z])=>x>=34 && x<=40 && z>18 && z<20)));
  assert.deepEqual(detail(91,grid,line.slice(1)),[]);
  assert.deepEqual(detail(91,{...grid,anyPassable:x=>x===18},line),[]);
});

test('92 replaces the crossed rack inside its blocked footprint, with headroom on the ice', () => {
  const grid={w:40,h:20,anyPassable:()=>false,
    tile:(x,z) => x===8 && z===15 ? 799 : x===8 && z===14 ? 791 : x===16 && z===9 ? 814 : 0};
  const rack=[-3,-1].flatMap(y => [panel(17,y,31),panel(17,y,31,[1,0,0])]);
  const added=detail(92,grid,[tile(17,-4,29),...rack]);
  const wood=added.flatMap(q=>q.p).filter(([,y]) => y<-1.6);
  assert.ok(wood.length>0 && wood.every(([x,,z]) => x>=16 && x<=18 && z>=30 && z<=32));
  assert.ok(added.some(q => q.lit));
});

test('93 keeps the five guns on the hull, away from e19 and the sight line to the ghost ship', () => {
  const guns=[9,11,13,15,18];
  const grid={w:45,h:55,anyPassable:(x)=>x!==16,
    tile:(x,z) => x===16 && z===19 ? 733 : x===16 && guns.includes(z) ? 695 : 0};
  const hull=detail(93,grid,[tile(31,0,19),panel(33.98,1,39),panel(33.98,3,19),panel(33.98,17,19)]);
  assert.ok(hull.every(q => q.p.every(([x,y]) => x>=32 && x<34 && y<7)));
  for (const z of guns)
    assert.ok(hull.some(q => q.p.every(([x,y,v]) => x>33.95 && y>1.3 && y<2.1 && Math.abs(v-2*z-1)<.27)));
});

test('94 restacks the barrels beside the storage box without masking its contents', () => {
  const grid={w:20,h:20,anyPassable:()=>false,tile:(x,z)=>z===9 ? ({8:858,9:859,12:875}[x]??0) : 0};
  const art=[tile(21,-3,18)];
  for (const x of [17.01,18.99,24.99]) for (const y of [-3,-1])
    art.push(panel(x,y,19.98),panel(x,y,18.02,[0,0,-1]),panel(x+.95,y,19,[1,0,0]));
  const racks=detail(94,grid,art);
  assert.ok(racks.some(q=>q.lit));
  const barrels=racks.flatMap(q=>q.p).filter(([,y])=>y<=-1.6);
  assert.ok(barrels.length && barrels.every(([x,,z])=>z>18 && z<20 && (x<20 || x>24)));
  assert.deepEqual(detail(94,{...grid,anyPassable:()=>true},art),[]);
});

test('96 lays the upright grate flat under e15 without duplicating an existing floor', () => {
  const grid={w:55,h:40,tile:(x,z)=>x===42 ? 525+8*(z-33) : 0,anyPassable:()=>true};
  const grate={...panel(85,1,68),p:[[84,2,68],[84,0,68],[86,0,68],[86,2,68]]};
  const approach=tile(85,0,69);
  const apply=(g,input)=>market(96,g,[...input],picture,q=>q);
  const input=[grate,approach], before=structuredClone(input);
  const out=apply(grid,input);
  assert.deepEqual(input,before);
  assert.equal(out.length,2);
  assert.equal(out[0],approach);
  assert.ok(out[1].solid && !out[1].decal);
  assert.deepEqual(out[1].p,[[84,0,66],[84,0,68],[86,0,68],[86,0,66]]);
  assert.deepEqual(out[1].n,[0,1,0]);
  assert.deepEqual(out[1].uv,grate.uv);
  for (const art of [[grate],[approach],[...input,tile(85,0,67)]])
    assert.deepEqual(apply(grid,art),art);
  assert.deepEqual(apply({...grid,anyPassable:()=>false},input),input);
  assert.deepEqual(apply({...grid,tile:()=>533},input),input);
});

test('96 and 103 align the bars along the edge without obstructing the walkways', () => {
  for (const [id,w,h,z,x] of [[96,55,40,14,9],[103,100,30,20,97]]) {
    const grid={w,h,tile:(u,v)=>v===z ? 517 : v===z+1 ? 525 : 533};
    const wall=2*z+2;
    const braces=detail(id,grid,[tile(x,1,wall)]);
    assert.ok(braces.some(q=>q.p.every(([,y])=>y>3.7)));
    assert.ok(braces.every(q=>q.p.every(([,y,d])=>y>2.45 || Math.abs(d-wall)<.11)));
  }
});

test('overhead pipes stay above the doors, corridors and butcher encounter', () => {
  for (const [id,w,h,tileId,art] of [
    [30,70,30,1620,[[19,3,32],[33,3,32],[31,3,32],[61,4,13],[79,1,30]]],
    [95,50,32,1538,[[15,3,50],[11,3,50],[13,3,50],[31,3,20]]],
    [102,35,40,1538,[[31,3,20],[35,3,20],[33,3,20],[63,3,64]]],
    [105,40,34,1540,[[47,3,54],[35,3,54],[33,4,29]]],
  ]) {
    const added=detail(id,{w,h,tile:()=>tileId,anyPassable:()=>false},art.map(p=>tile(...p)));
    assert.ok(added.some(q => q.lit));
    assert.ok(added.every(q => q.p.every(([,y]) => y>2.45)));
  }
});

test('106 clears the centre hook, item and moving events', () => {
  const grid={w:25,h:23,tile:(x,z)=>z===15 ? 369 : 3248};
  const shelves=detail(106,grid,[tile(21,3,32),tile(17,1,32),tile(17,3,32)]);
  assert.ok(shelves.some(q=>q.lit));
  assert.ok(shelves.every(q=>q.p.every(([,y])=>y>2.5)));
});

test('the three lava backdrops leave their boss, treasure and return routes open', () => {
  for (const [id,x,z,width] of [[133,7,9,2],[182,19,11,6],[311,10,1,9]]) {
    const grid={w:30,h:25,anyPassable:()=>false,tile(i,j,layer) {
      if (layer===0 && j===z && i>=x && i<x+width) return 2672;
      if (j===11 && i===18) return 314;
      if (j===11 && i===25) return 312;
      return 0;
    }};
    const lava=Array.from({length:width},(_,i) => tile(2*x+2*i+1,-.12,2*z+1,1));
    const added=detail(id,grid,lava);
    assert.ok(added.length>0 && added.every(q => q.lit && q.atlas===1));
    assert.ok(added.every(q => q.p.every(([,y,v]) => v>=2*z && v<2*z+2 && (id!==182 || y<1))));
    assert.deepEqual(detail(id,grid,lava.slice(1)),[]);
  }
});
