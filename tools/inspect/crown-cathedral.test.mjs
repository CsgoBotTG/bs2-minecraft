import { test } from 'node:test';
import assert from 'node:assert/strict';
import { cathedral } from '../lib/regions/crown/cathedral.mjs';

function picture(base,right,up,n,w,h,[l,t,r,b],atlas) {
  const corner=(s,v)=>base.map((x,i)=>x+s*w*right[i]+v*h*up[i]);
  return {p:[corner(-.5,1),corner(-.5,0),corner(.5,0),corner(.5,1)],
    uv:[[l,t],[l,b],[r,b],[r,t]],n,atlas,solid:false};
}
function prepare(q) {
  q.c=[0,1,2].map(i=>q.p.reduce((s,p)=>s+p[i]/4,0));
  return q;
}

function scene(id,w,h,tileset,solids=[]) {
  const tiles=new Map(),closed=new Set(),source=[];
  const set=(x,y,n,layer=2)=>tiles.set([x,y,layer].join(),n);
  const close=(x,y)=>closed.add(x+','+y);
  const grid={w,h,map:{tileset_id:tileset},tile:(...args)=>tiles.get(args.join())??0,
    anyPassable:(x,y)=>!closed.has(x+','+y)};
  function add(c,n=[0,0,1],opts={}) {
    const q={c,n,atlas:0,solid:false,uv:[[200+48*source.length,56]],...opts};
    source.push(q);
    return q;
  }
  for (const c of solids) add(c,[0,1,0],{solid:true});
  function run() {
    const copy=structuredClone(source);
    const out=cathedral(id,grid,[...source],picture,prepare);
    assert.deepEqual(source,copy);
    for (const q of source) if (q.solid || q.detail || q.atlas) assert.ok(out.includes(q));
    const added=out.filter(q=>!source.includes(q));
    for (const q of added) {
      assert.ok(q.detail && q.decal && !q.solid && !q.both);
      assert.equal(q.atlas,0);
      assert.ok(q.p.flat().every(Number.isFinite));
      assert.ok(q.uv.flat().every(Number.isFinite));
      assert.ok(q.uv.every(([u,v])=>v>=56 && v<=88 && u>=200 && (u-200)%48<=32));
    }
    return {added,out};
  }
  return {set,close,add,run,grid,source};
}

// Test the whole quad bounds, including the interiors of wide runs.
function empty(quads,left,right,low,high,start,end) {
  for (const q of quads) {
    const bounds=[[left,right],[low,high],[start,end]];
    assert.ok(bounds.some(([a,b],k)=>q.p.every(p=>p[k]<=a) || q.p.every(p=>p[k]>=b)),
      'obstructed at '+q.c.join(','));
  }
}

test('33 raises the west front, retaining the moving door, road and a broken cross',()=>{
  const s=scene(33,70,100,29,[[57,5,20],[57,1,20],[73,10,9],[67,10,9]]);
  s.set(36,7,892);
  s.set(31,18,570);
  s.set(31,17,562);
  s.close(31,18);
  const old=s.add([63,1,37]);
  const top=s.add([63,3,37]);
  s.add([63,3,37],[0,0,1],{detail:true});
  s.add([63,1,37],[0,0,1],{atlas:1});
  const {out,added}=s.run();
  assert.ok(!out.includes(old) && !out.includes(top));
  assert.ok(added.some(q=>q.c[1]>20 && q.c[0]<60));
  assert.ok(added.some(q=>q.c[1]>20 && q.c[0]>86));
  assert.ok(added.some(q=>q.c[0]===63 && q.c[1]===3 && q.c[2]<37 && q.n[2]===-1));
  empty(added,72,74,0,3.9,15,28);
  empty(added,68,78,0,2.2,28,58);
  s.set(36,7,0);
  assert.deepEqual(s.run().added,[]);
});

test('33 wraps the solid spruce corners, keeping the path and the well turn open',()=>{
  const s=scene(33,70,100,29,[[57,5,20],[57,1,20],[73,10,9],[67,10,9],
    [64,3,175],[64,5,175],[119,1,184],[119,3,184],[119,5,184]]);
  s.set(36,7,892);
  for (const [x,y] of [[34,65],[38,67],[37,60]]) {
    s.set(x,y,x===34 ? 81 : 80); s.close(x,y);
  }
  const {added}=s.run();
  for (const [x,z] of [[69,131],[77,135],[75,121]]) {
    assert.ok(added.some(q=>q.c[1]>4 && Math.abs(q.c[0]-x)<1 && Math.abs(q.c[2]-z)<1));
    for (const [u,v] of [[x+2,z],[x-2,z],[x,z+2],[x,z-2]])
      empty(added,u-.53,u+.53,0,2.2,v-.53,v+.53);
  }
  empty(added,70.47,75.53,0,2.2,124,138);
  empty(added,66,74,0,2.2,134,142);
  empty(added,70,72,0,3,114,116);
});

const stone=[[55,3,42],[55,23,42],[15,18,21]];
test('34 retains the complete front of the shrine, the bonfire and the nave gate',()=>{
  const s=scene(34,60,70,30,stone);
  s.close(25,33); s.close(29,33);
  for (const [col,row,id,y] of [[27,61,793,1],[48,8,413,18.5]]) {
    for (let i=-1;i<=1;i++) for (let j=0;j<4;j++) {
      s.set(col+i,row-j,id+i-8*j);
      if (j<2) s.close(col+i,row-j);
      const q=s.add([2*col+1+2*i,y+j*2,2*row+1]);
      s.add([2*col+1,y+j*2,2*row+1-2*i],[1,0,0],{uv:q.uv});
    }
  }
  const {added,out}=s.run();
  assert.equal(out.filter(q=>!q.solid && !q.detail).length,24);
  assert.ok(out.filter(q=>!q.solid && !q.detail).every(q=>q.n[2]===1));
  assert.ok(added.some(q=>q.c[1]>14 && Math.abs(q.c[2]-68)<.2));
  empty(added,38,72,8,18,70,94); // clear span for the client vault
  assert.ok(added.some(q=>q.c[1]>24 && q.c[0]>90));
  empty(added,50,60,0,3,54,64);
  empty(added,52,58,0,3,64,68);
  for (const x of [51,59]) empty(added,x-.53,x+.53,0,2.2,68.47,69.53);
  empty(added,54,56,0,3,124,126);
  empty(added,96,98,18,21,18,22);
  s.set(48,8,0);
  assert.equal(s.run().out.filter(q=>!q.solid && !q.detail).length,36);
  s.grid.map.tileset_id=29;
  assert.deepEqual(s.run().added,[]);
});

const crypt=[[12,3,89],[12,1,89],[13,0,89],[43,0,29]];
test('34 to 61 keeps both level landings clear within the descending rails',()=>{
  const a=scene(34,60,70,30,stone),b=scene(61,45,60,31,crypt);
  a.set(7,9,81); a.set(7,10,89);
  for (let y=43;y<=48;y++) b.set(6,y,1611,0);
  b.set(18,6,780); b.set(25,6,780);
  for (const [s,x,y,z,length] of [[a,15,18,18,4],[b,13,0,88,10]]) {
    const {added}=s.run();
    empty(added,x-.65,x+.65,y+.09,y+2.16,z,z+length-.12);
    for (const sign of [-1,1])
      assert.ok(added.some(q=>sign*(q.c[0]-x)>.7 && q.p.some(p=>Math.abs(p[2]-z)<.02 && p[1]>y+1)
        && q.p.some(p=>Math.abs(p[2]-z-length)<.02 && p[1]<y+.7)));
  }
  const {added}=b.run();
  empty(added,44.3,45.7,0,2.17,12,16);
  empty(added,42.4,45.6,0,2.17,28,38);
  assert.ok(added.every(q=>q.p.every(p=>p[1]<3.8)));
});

test('61 keeps the Hydra and trap squares clear below the lowered green arch',()=>{
  const s=scene(61,45,60,31,[...crypt,[39,1,56],[35,3,58]]);
  for (const [x,y,id] of [[20,20,195],[23,20,196],[19,27,175],[17,28,175],[18,28,175],[23,25,212]]) {
    s.close(x,y); s.set(x,y,id);
  }
  s.set(23,24,204);
  for (const h of [1,3,5,7]) s.add([46.99,h,41.98]);
  for (const h of [1,3]) for (const n of [[0,0,1],[1,0,0]]) s.add([47,h,51],n);
  const {added,out}=s.run();
  assert.equal(out.filter(q=>!q.solid && !q.detail).length,4);
  assert.ok(added.some(q=>q.c[0]===44 && q.c[1]>3.1 && q.c[1]<3.56));
  assert.ok(added.some(q=>q.c[0]<38 && q.c[2]>57));
  empty(added,42,46,0,2.2,38,56);
  empty(added,38,50,0,2.2,42.47,49.53);
  empty(added,40.47,46,0,2.2,54.47,60);
  s.set(23,24,0); s.set(23,20,0);
  assert.deepEqual(s.run().added,[]);
});

test('34 and 61 replace only complete pews within three blocked seats',()=>{
  for (const [s,col,row] of [[scene(34,60,70,30,stone),19,37],[scene(61,45,60,31,crypt),18,9]]) {
    for (let i=0;i<3;i++) {
      s.close(col+i,row);
      for (let j=0;j<2;j++) {
        s.set(col+i,row-j,795+i-8*j);
        for (const n of [-1,1]) s.add([2*(col+i)+1,2*j-.0625,2*row+1+n*.05],[0,0,n]);
      }
    }
    const {out,added}=s.run();
    assert.ok(added.length>0 && out.every(q=>q.solid || q.detail));
    assert.equal(Math.min(...added.flatMap(q=>q.p.map(p=>p[1]))),-1.0625);
    assert.ok(added.every(q=>q.p.every(([x,h,z])=>x>2*col && x<2*col+6 && h<1.7 &&
      z>2*row && z<2*row+2)));
    s.source.pop();
    assert.deepEqual(s.run().added,[]);
  }
});

test('62 has a leaning ladder behind Bill, marble columns and a lit altar',()=>{
  const s=scene(62,49,32,32,[[49,1,10],[34,1,15],[34,3,15]]);
  for (const [col,row,id,y,count] of [[28,5,531,1,2],[22,8,779,1,2],[26,8,779,1,2],
      [18,9,791,.875,3],[30,9,791,.875,3],[18,16,791,.875,3],[30,16,791,.875,3]]) {
    s.close(col,row);
    for (let j=0;j<count;j++) {
      s.set(col,row-j,id-8*j);
      for (const n of [[0,0,1],[1,0,0]]) s.add([2*col+1,y+2*j,2*row+1],n);
    }
  }
  for (let i=0;i<3;i++) {
    s.set(23+i,8,40+i); s.close(23+i,8);
    for (const n of [-1,1]) s.add([47+2*i,1,17+.05*n],[0,0,n]);
  }
  const {added,out}=s.run();
  assert.ok(out.every(q=>q.solid || q.detail));
  assert.ok(added.some(q=>q.lit && q.c[1]>2.5));
  assert.ok(added.some(q=>q.c[0]===57 && q.c[1]>2 && q.c[2]<11));
  assert.equal(Math.min(...added.flatMap(q=>q.p.map(p=>p[1]))),-.125);
  assert.ok(added.some(q=>q.c[0]<38 && q.c[1]<1 && q.c[2]>32));
  // Clip the sloping rails at Bill's feet before checking the front edge.
  for (const q of added.filter(q=>q.p.every(([x,,z])=>x>=56 && x<=58 && z<=12))) {
    for (const [i,[,y,z]] of q.p.entries()) {
      if (y>=2) assert.ok(z<11.12);
      const [,h,v]=q.p[(i+1)%4];
      if ((y>=2)!==(h>=2)) assert.ok(z+(2-y)*(v-z)/(h-y)<11.12);
    }
  }
  empty(added,56,58,0,2.2,12,16);
  empty(added,48,50,0,2.2,17.04,22);
  empty(added,44,54,0,2.2,58,64);
});

test('37 leaves Dodo and the cascade clear, 65 keeps both door approaches',()=>{
  const island=scene(37,65,65,34,[[89,1,93],[87,1,93],[89,.5,95],[86,.5,93],
    [91,3,76],[95,1,76],[119,3,110],[119,1,110]]);
  for (let i=0;i<3;i++) island.set(43+i,46,240+i);
  for (let y=34;y<=37;y++) island.set(46,y,2675,0);
  const rocks=island.run().added;
  assert.ok(rocks.some(q=>q.c[1]>12));
  empty(rocks,88,90,1,5,92,94);
  empty(rocks,92.01,93.99,0,11,68,76);
  const s=scene(65,45,110,34);
  s.set(20,99,452); s.set(22,99,451);
  for (const x of [13,14]) { s.set(x,104,465); s.close(x,104); }
  for (const y of [1,3,5,7]) s.add([41,y,199.98]);
  const {added}=s.run();
  assert.ok(added.some(q=>q.c[1]>8));
  assert.ok(added.some(q=>q.c[0]<30 && q.c[2]>206));
  empty(added,42,44,0,3,196,200);
  empty(added,6,32,0,2.2,206,208);
});

test('unrelated maps and incomplete material sets keep the original static art',()=>{
  const chapel=scene(34,60,70,30,stone.slice(1));
  chapel.set(7,9,81); chapel.set(7,10,89);
  const ladder=scene(62,49,32,32,[[49,1,10],[34,1,15]]);
  ladder.set(28,4,523); ladder.set(28,5,531); ladder.close(28,5);
  for (const y of [1,3]) for (const n of [[0,0,1],[1,0,0]]) ladder.add([57,y,11],n);
  const separate=scene(184,60,70,30,stone);
  separate.set(7,9,81); separate.set(7,10,89);
  for (const s of [chapel,ladder,separate]) assert.deepEqual(s.run().out,s.source);
});
