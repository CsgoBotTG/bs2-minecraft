import { test } from 'node:test';
import assert from 'node:assert/strict';
import { regionFor, extraRole } from '../lib/regions/index.mjs';
import { coast } from '../lib/regions/tide/coast.mjs';
import { depths } from '../lib/regions/tide/depths.mjs';
import { sunkenCity } from '../lib/regions/tide/sunken-city.mjs';

function picture(base, along, up, n, w, h, [l,t,r,b], atlas) {
  const corner = (s,v) => base.map((x,i) => x + s*w*along[i] + v*h*up[i]);
  return {p:[corner(-.5,1),corner(-.5,0),corner(.5,0),corner(.5,1)], n, atlas,
    uv:[[l,t],[l,b],[r,b],[r,t]],solid:false};
}
function prepare(q) {
  q.c = [0,1,2].map(i => q.p.reduce((s,p) => s+p[i]/4,0));
  return q;
}
function source(c, i=0, n=[0,1,0]) {
  const u = 8+48*i;
  return {c,n,atlas:0,solid:n[1]===1,uv:[[u,56],[u,88],[u+32,88],[u+32,56]]};
}
function run(id, tiles, src, open, palette=[]) {
  const grid = {tile:(x,y,k)=>tiles[[x,y,k]]??0,anyPassable:open};
  const full = src.concat(palette.map((c,i)=>source(c,i+src.length)));
  const result = regionFor(id)(id,grid,[...full],picture,prepare);
  const added = result.filter(q=>q.detail);
  assert.deepEqual(result.filter(q=>q.solid),full.filter(q=>q.solid));
  assert.ok(added.some(q=>q.lit));
  for (const q of added) {
    assert.ok(q.decal && !q.solid && q.p.flat().every(Number.isFinite));
    assert.ok(Math.hypot(...q.n)>0);
    const [l,t]=q.uv[0], [r,b]=q.uv[2];
    assert.ok(l%48>=8 && l%48+r-l<=40 && r>l && t>=56 && b<=88 && b>t);
  }
  const partial=src.slice(0,-1);
  assert.deepEqual(depths(id,grid,[...partial],picture,prepare),partial);
  assert.equal(depths(id,{...grid,tile:()=>0},full,picture,prepare),full);
  return {result,added};
}

test('depths stays inside the existing coastal pass and leaves neighbouring maps alone',()=>{
  const original=[];
  for (const id of [13,14,15,139,141,196,197]) {
    assert.equal(regionFor(id),coast);
    assert.equal(extraRole(id),undefined);
  }
  for (const id of [11,125,178]) assert.equal(depths(id,{},original),original);
});

test('139 shows the six pieces from the roof at the end of the lane, clear of e5 and the arrival',()=>{
  const tiles={'38,125,0':2864}, src=[source([77,0,251])];
  for (let j=0; j<2; j++) for (let i=0; i<3; i++) {
    tiles[[37+i,126+j,2]]=691+i+8*j;
    src.push(source([75+i*2,12,253+j*2],src.length));
  }
  const {added}=run(139,tiles,src,(x,y)=>x===38 && y<=125);
  const {added:trench}=run(139,tiles,src,(x,y)=>x===38 && y<=125,
    [[77,0,199],[75,12,167],[79,12,199]]);
  assert.ok(trench.some(q=>q.lit && q.c[2]<170));
  assert.ok(trench.some(q=>q.c[1]>7 && q.c[2]<150));
  assert.ok(trench.every(q=>q.p.every(([x,y,z])=>z<242 || z>246 || y>2.5 || Math.abs(x-77)>.64)));
  const art=added.filter(q=>!q.lampGain);
  assert.equal(art.length,6);
  for (const [i,q] of art.entries()) {
    assert.deepEqual(q.uv,src[i+1].uv);
    assert.ok(q.n[2]===-1 && q.c[2]>251.9 && q.c[2]<252);
  }
  for (const [x,y,z] of added.flatMap(q=>q.p))
    assert.ok(z>=251.55 || y>=2.5 || Math.abs(x-77)>.74,'approach from 38,125');
});

test('141 keeps the fog, knight landing and the corridor free above the compass',()=>{
  const {added}=run(141,{'12,20,1':3050,'12,11,0':2816,'12,4,2':976},
    [source([25,0,23]),source([25,0,43],1)],()=>true);
  const {added:city}=run(141,{'12,20,1':3050,'12,11,0':2816,'12,4,2':976},
    [source([25,0,23]),source([25,0,43],1)],()=>true,[[13,12,11],[17,12,9],[25,0,71]]);
  assert.ok(city.some(q=>q.c[1]>15));
  assert.ok(city.some(q=>q.lit && q.c[2]>46));
  assert.ok(city.every(q=>q.p.every(([x,y])=>y<.03 || y>2.6 || Math.abs(x-25)>2.5)));
  const floor=added.filter(q=>q.c[1]<1);
  assert.equal(floor.length,48);
  for (const [x,y,z] of floor.flatMap(q=>q.p)) {
    assert.ok(y>0 && y<.03);
    assert.ok(Math.hypot(x-25,z-24)<=7.03);
  }
  assert.ok(added.every(q=>q.p.every(([,y,z])=>z<35 && (y<.03 || y>2.6))));
});

test('196 frames both statues and the door above the contact point',()=>{
  const {added}=run(196,{'15,8,2':110,'17,8,2':111,'16,2,0':6520},
    [[33,0,7],[33,0,13],[25,0,21]].map((c,i)=>source(c,i)),()=>true);
  const {added:palace}=run(196,{'15,8,2':110,'17,8,2':111,'16,2,0':6520},
    [[33,0,7],[33,0,13],[25,0,21]].map((c,i)=>source(c,i)),()=>true,[[25,0,33]]);
  assert.ok(palace.some(q=>q.c[1]>12));
  assert.ok(palace.every(q=>q.p.every(([x,y,z])=>z>6 && (y<.04 || y>2.5 || Math.abs(x-33)>.8))));
  assert.ok(added.some(q=>q.lit && q.c[2]>17));
  assert.ok(added.some(q=>q.lit && q.c[2]<8));
  assert.ok(added.every(q=>q.p.every(([x,y,z])=>z>6 && (y>2.5 || Math.abs(x-33)>1))));
});

test('197 dismantles only complete rib stacks, opening both views towards the chessboard',()=>{
  const tiles={}, floor=source([23,0,59]), other=source([23,1,59],0,[0,0,1]);
  const src=[floor,other];
  for (const [first,last] of [[18,28],[42,44]]) {
    for (let y=first; y<=last+2; y++) for (let x=9; x<=13; x++) {
      if (x===11 && y>last) continue;
      tiles[[x,y,2]]=792+x-9+8*(y===last+2 || x===11 && y===last ? 2 : y%2);
    }
    for (const [x,half] of [[20,2],[23,1],[26,2]]) {
      const z=2*last+(half===1?3:5);
      for (let row=0; row<last-first+half; row++) for (const s of [-1,1]) {
        const h=3+2*row;
        for (let a=0; a<half; a++)
          src.push(source([x+(2*a-half+1)*.99,h,z+s*.98],1,[0,0,s]));
        src.push(source([x+s*(half-.02),h,z],2,[s,0,0]));
      }
    }
  }
  const {added,result}=run(197,tiles,src,()=>true);
  const {added:hall}=run(197,tiles,src,()=>true,[[23,0,45],[23,0,19],[23,0,79]]);
  assert.ok(hall.some(q=>q.lit && q.c[1]<2 && q.c[0]>27 && q.c[0]<28));
  assert.ok(hall.some(q=>q.lit && Math.abs(q.c[0]-23)<1 && Math.abs(q.c[2]-79)<1));
  assert.ok(hall.every(q=>q.p.every(([x,y,z])=>z>=36 && (y<.04 || y>2.5 || Math.abs(x-23)>4.5))));
  Object.assign(tiles,{'11,8,2':702,'11,12,0':1539,'10,15,2':781,'12,15,2':782});
  const {added:court}=run(197,tiles,src,()=>true,[[23,0,45],[23,0,19],[23,0,79],
    [21,4,15],[23,4,17],[23,6,11],[17,0,15],[17,6,11],[27,6,13],[17,6,9]]);
  const ceiling=court.filter(q=>q.n[1]===-1 && q.c[1]>5.8);
  assert.ok(ceiling.some(q=>q.c[2]<24) && ceiling.some(q=>q.c[2]>60));
  assert.ok(ceiling.every(q=>q.c[1]>5.82 && q.c[1]<5.91),'between GILT lights and ceiling');
  assert.deepEqual(result.filter(q=>!q.detail),[floor,other]);
  assert.ok(added.every(q=>q.p.every(([,y,z])=>y>=2.5 && y<6 && z>36 && z<96)));
  assert.ok(added.some(q=>q.lit && q.c[2]>84));
  assert.ok(added.some(q=>q.lit && q.c[2]<60));
});

for (const [id,tiles,swatches,clear] of [
  [13,{'21,27,2':8,'43,25,1':3172},
    [[31,0,19],[33,0,25],[35,0,39],[31,0,47],[43,0,55],[77,0,23],[57,12,5],[39,0,19],[31,0,53]],
    [[44,58,52,54],[42,44,54,56],[66,68,50,80],[64,70,22,26]]],
  [14,{'14,29,2':303,'63,29,2':614},
    [[17,10,27],[29,0,59],[119,8,43],[117,12,35],[77,0,49],[77,0,45],[19,4,25],[125,4,51],
      [17,12,43],[119,4,61],[31,8,9]],
    [[28,30,56,60],[20,22,16,18],[72,74,14,16],[80,82,56,58],[132,134,56,60],[122,124,16,18]]],
  [15,{'16,10,2':608,'15,30,0':2958},
    [[39,6,21],[37,6,19],[39,6,19],[41,6,25],[27,12,41],[33,0,21],[31,0,47],[29,12,11],[35,4,17],[35,4,19]],
    [[32,34,18,22],[40,42,32,46],[30,32,54,62]]],
]) test('Erebus '+id+' preserves the approach lanes and original transfer tiles',()=>{
  const src=swatches.map((c,i)=>source(c,i));
  const grid={tile:(x,y,k)=>tiles[[x,y,k]]??0};
  const result=depths(id,grid,[...src],picture,prepare);
  assert.deepEqual(result.filter(q=>!q.detail),src);
  assert.equal(depths(id,{tile:()=>0},src,picture,prepare),src);
  const work=result.filter(q=>q.detail);
  assert.ok(work.some(q=>q.lit));
  for (const q of work) {
    assert.ok(q.decal && !q.solid && q.p.flat().every(Number.isFinite));
    assert.ok(Math.hypot(...q.n)>0);
    const lo=k=>Math.min(...q.p.map(p=>p[k])), hi=k=>Math.max(...q.p.map(p=>p[k]));
    if (lo(1)>2.5 || hi(1)<.2) continue;
    for (const [x,r,z,b] of clear)
      assert.ok(hi(0)<=x || lo(0)>=r || hi(2)<=z || lo(2)>=b,'lane '+[x,z]+' at '+q.c);
  }
});

test('139 leaves the animated pools intact and only places vents inside closed lava',()=>{
  const tiles={'29,24,0':2260,'45,50,2':960,'62,44,0':2864};
  const palette=[[97,4,49],[119,4,51],[91,6,97],[137,12,103],[25,4,21],[73,4,15],
    [117,8,53],[79,10,85],[47,4,91],[101,12,77]].map((c,i)=>source(c,i));
  const pool={...source([59,-.12,49]),atlas:1};
  const run=(closed,rocks=[])=>{
    const grid={
      tile:(x,y,k)=>tiles[[x,y,k]]??(!k && Math.abs(x-31)<=1 && Math.abs(y-17)<=1?2260:0),
      anyPassable:(x,y)=>y===35 || !closed && x===32 && y===18,
    };
    const input=[...palette,pool,...rocks];
    sunkenCity(grid,input,picture,prepare);
    assert.deepEqual(input.filter(q=>q.solid),[...palette,pool]);
    return input.filter(q=>!q.solid);
  };
  const art=run(true),hot=art.filter(q=>q.atlas===1);
  assert.ok(hot.length && hot.every(q=>q.lit && q.uv.flat().every(Number.isFinite)));
  assert.ok(hot.every(q=>q.p.every(([x,,z])=>Math.abs(x-63)<3 && Math.abs(z-35)<3)));
  assert.ok(run(false).every(q=>q.atlas===0));
  // Crossed boulder planes at the bend in the path are only retired as
  // a complete set. Their replacements stay in the two blocked tiles.
  tiles['16,36,2']=604; tiles['17,36,2']=605;
  tiles['16,35,2']=596; tiles['17,35,2']=597;
  const rock=[];
  for (const offset of [-1,1]) for (const h of [.75,2.75]) {
    const i=rock.length;
    rock.push(source([34+offset,h,73],i,[0,0,1]),source([34,h,73-offset],i,[1,0,0]));
  }
  const incomplete=rock.slice(1);
  assert.deepEqual(run(true,incomplete).filter(q=>!q.detail),incomplete);
  const outcrop=run(true,rock);
  assert.ok(outcrop.every(q=>q.detail));
  const replacement=outcrop.filter(q=>Math.abs(q.c[0]-34)<2 && Math.abs(q.c[2]-73)<1);
  assert.ok(replacement.length>0 && replacement.every(q=>
    q.p.every(([x,,z])=>x>=32 && x<=36 && z>=72 && z<=74)));
  for (const q of art) {
    assert.ok(q.decal && !q.solid && q.p.flat().every(Number.isFinite));
    assert.ok(Math.hypot(...q.n)>0);
    for (const [x,y,z] of q.p) if (y<2.5) {
      assert.ok(x<110 || x>122 || z<41 || z>49,'first gate');
      assert.ok(z<60 || z>72 || x<100 || x>106,'second gate');
      assert.ok(Math.hypot(x-125,z-89)>6,'whale');
    }
  }
});

test('141 replaces complete crossed pickaxes inside their blocked tiles, preserving the lower bound',()=>{
  const tiles={'12,20,1':3050,'12,11,0':2816,'12,4,2':976,'7,9,2':880,'7,8,2':872};
  const grid={tile:(x,z,k)=>tiles[[x,z,k]]??0,anyPassable:(x,z)=>x!==7 || z!==9};
  const palette=[[25,0,23],[25,0,43],[21,12,9],[21,12,51],[15,12,59],[13,12,11]].map((c,i)=>source(c,i));
  const picks=[];
  for (const h of [-.0625,1.9375])
    picks.push(source([15,h,19],6,[1,0,0]),source([15,h,19],6,[0,0,1]));
  const run=art=>depths(141,grid,[...palette,...art],picture,prepare);
  const full=run(picks);
  assert.deepEqual(full.filter(q=>!q.detail),palette);
  assert.deepEqual(run(picks.slice(1)).filter(q=>!q.detail),[...palette,...picks.slice(1)]);
  const low=full.filter(q=>q.detail && q.c[1]<2.6 && q.c[2]<21 && q.c[0]<17);
  assert.ok(low.length && low.every(q=>q.p.every(([x,,z])=>x>=14 && x<=16 && z>=18 && z<=20)));
  assert.equal(Math.floor(Math.min(...low.flatMap(q=>q.p.map(p=>p[1])))),-2);
});
