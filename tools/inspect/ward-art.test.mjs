import assert from 'node:assert/strict';
import { test } from 'node:test';
import { ward } from '../lib/art/ward.mjs';

function source(...points) {
  return points.map((c,i)=>({c,n:[0,1,0],atlas:0,solid:true,uv:[[8+48*i,8]]}));
}

function draw(id,grid,original) {
  const quads=structuredClone(original);
  function picture(origin,r,u,n,w,h,[l,t,a,b],atlas) {
    const p=[[-.5,1],[-.5,0],[.5,0],[.5,1]].map(([x,y])=>
      origin.map((v,k)=>v+x*r[k]*w+y*u[k]*h));
    return {p,n,atlas,solid:false,uv:[[l,t],[l,b],[a,b],[a,t]]};
  }
  const result=ward(id,grid,quads,picture,q=>({...q,c:[0,1,2].map(k=>q.p.reduce((sum,p)=>sum+p[k]/4,0))}));
  assert.deepEqual(result.filter(q=>q.solid),original.filter(q=>q.solid));
  const details=result.filter(q=>q.detail);
  assert.ok(details.length<1300);
  for (const q of details) {
    assert.ok(!q.solid && !q.both && q.decal && q.atlas===0);
    assert.ok([...q.p.flat(),...q.n,...q.uv.flat()].every(Number.isFinite));
    assert.ok(q.uv.every(([u,v])=>u>=8 && (u-8)%48<=32 && v>=8 && v<=40));
  }
  return {details,result};
}

// Every face must miss the camera corridor, including the side rails.
function clearance(details,left,right,top,back,front) {
  for (const {p} of details)
    assert.ok(p.every(([x])=>x<=left) || p.every(([x])=>x>=right) ||
      p.every(([,y])=>y>=top) || p.every(([,,z])=>z<=back) ||
      p.every(([,,z])=>z>=front),JSON.stringify(p));
}

test('entry, long ward and post-lever corridor all retain headroom',()=>{
  const scene=source([34,-5,45],[34,-3,45]);
  const {details}=draw(66,{w:65,h:45},scene);
  assert.ok(details.length);
  clearance(details,42.3,43.7,-3.25,44,90);
  clearance(details,114.25,115.75,-3.25,12,36);
  assert.equal(draw(66,{w:65,h:44},scene).details.length,0);
  assert.equal(draw(66,{w:65,h:45},scene.slice(1)).details.length,0);
});

test('the Edith gate keeps both the flight and approach unobstructed',()=>{
  const scene=source([24,3,49],[27,1,72],[24,3,57]);
  const {details}=draw(85,{w:25,h:119,tile:()=>1612},scene);
  assert.ok(details.length);
  clearance(details,14,34,10,0,47);
  clearance(details,24.32,25.68,3,47,56);
});

test('the twins’ table replaces only a complete static pair of pictures',()=>{
  const scene=source([25,6,31],[25,3,30],[25,0,23]);
  const grid={w:25,h:25,tile:(x,y)=>280+x-12+(y-11)*8};
  for (const x of [25,27,29]) for (const y of [.75,2.75]) for (const s of [-1,1])
    scene.push({c:[x,y,25+s*.05],n:[0,0,s],atlas:0,both:true});
  const partial=scene.slice(0,-1);
  assert.deepEqual(draw(22,grid,partial).result,partial);
  const {details,result}=draw(22,grid,scene);
  assert.equal(result.length,details.length+3);
  assert.equal(Math.min(...details.flatMap(q=>q.p.map(p=>p[1]))),-.25);
  clearance(details,24,30,3,26,34);
  clearance(details,14,24,3,16,30);
  clearance(details,30,40,3,16,30);
});

test('the Tenniel Bridge deck has no decorations below the arch',()=>{
  const scene=source([11,3,10],[19,3,10],[23,0,11],[19,5,10]);
  const grid={w:23,h:40,tile:x=>x===8?739:736};
  const {details}=draw(130,grid,scene);
  assert.ok(details.length);
  clearance(details,18,28,6.5,10,62);
});

test('the passage change keeps the same ceiling and rails at the transfer',()=>{
  const scene=source([22,1,53],[22,3,53]);
  const grid={w:25,h:55,tile:()=>1578};
  const common=id=>{
    const {details}=draw(id,grid,scene);
    clearance(details,22.35,27.65,3.7,16,96);
    return details.filter(q=>q.p.every(([,,z])=>z<=94));
  };
  const a=common(50);
  assert.ok(a.length>100);
  assert.deepEqual(a,common(176));
});

test('tower flywheels clear both bridge and ascent',()=>{
  const scene=source([75,70,15],[85,69,23],[83,69,23],[77,70,15]);
  const {details}=draw(157,{w:79,h:79,tile:()=>1622},scene);
  assert.ok(details.length);
  clearance(details,25,78,95,122,130);
  clearance(details,62,74,95,108,124);
  clearance(details,60,120,95,106,116);
});

test('lever, both scripted southern exits and the rotated ward remain reachable',()=>{
  const {details:rooms}=draw(67,{w:225,h:25},source([98,1,21],[98,3,21]));
  assert.ok(rooms.length);
  clearance(rooms,106.35,107.65,2.7,15,49.7);
  clearance(rooms,296.35,297.65,-9.3,42,49.6);
  const {details:turned}=draw(68,{w:50,h:50},source([21,1,18],[21,3,18]));
  assert.ok(turned.length);
  for (const z of [18,56]) clearance(turned,16,86,2.7,z+.36,z+8);
  const {details:hall}=draw(69,{w:50,h:50},source([22,-5,19],[22,-3,19]));
  assert.ok(hall.length);
  clearance(hall,25,43,-3.4,18.24,19.74);
  clearance(hall,11,83,-3.4,88.3,93.7);
});

test('the lunar rim stays north of e6 and out of the two patrol lanes',()=>{
  const grid={w:20,h:20,tile:()=>264};
  const rim=Array.from({length:20},(_,i)=>({
    c:[2*i+1,4+i%3,11],atlas:3,n:[0,1,0],solid:true,
  }));
  const out=ward(17,grid,rim.slice(),null,q=>q);
  assert.equal(out.length,80);
  for (const q of out.slice(20)) {
    assert.ok(q.detail && q.decal && !q.solid && q.atlas===3);
    assert.ok(q.p.every(([x,y,z])=>y>=0 && z>=0 && z<=12.25 && x>=0 && x<=40));
    assert.ok(q.uv.every(([x,y])=>x>=0 && x<=700 && y>=0 && y<=550));
  }
});

test('reception keeps the desk, seated events and the south exit visible',()=>{
  const scene=source([43,-3,16],[43,-1,16],[17,-4,29],[23,-3,21],[29,-4,43]);
  const {details}=draw(12,{w:30,h:25,tile:()=>121},scene);
  assert.ok(details.length);
  clearance(details,26,32,-.75,16,42);
  clearance(details,28.22,29.78,-.75,42,50);
  for (const p of details.map(q=>q.p)) {
    if (p.some(([,,z])=>z>=28 && z<=38))
      assert.ok(p.every(([,y])=>y<=-3.25) || p.every(([,y])=>y>=0));
  }
});

test('auditorium uses only the stage painting and clears all three exits',()=>{
  const grid={w:20,h:20,tile:()=>786,map:{parallax_name:'yuka学園-ドーム体育館内-遠景'}};
  const details=ward(150,grid,[],null,q=>q);
  assert.ok(details.length>300 && details.length<860);
  clearance(details,4.54,33.46,6,18.6,31.5);
  clearance(details,16.15,21.85,3.4,30,41);
  for (const {p,n,uv,atlas,solid,detail} of details) {
    assert.ok(!solid && detail && atlas===3);
    assert.ok(uv.every(([u,v])=>u>=0 && v>=0 && u<=640 && v<=640));
    assert.ok(p.every(([x,y,z])=>x>=0 && x<=40 && z>=0 && z<=40 && y>=0 && y<=16));
    assert.ok(Math.hypot(...n)>0);
  }
  assert.equal(ward(150,{...grid,map:{}},[],null,q=>q).length,0);
});

test('dining room replaces only its complete low roof and keeps the doorway clear',()=>{
  const scene=source([18,3,55],[18,1,57],[18,3,57]);
  const grid={w:31,h:35,tile:()=>1556};
  for (let x=9;x<36;x+=2) {
    for (let z=31;z<52;z+=2) scene.push({detail:true,c:[x,4,z]});
    for (let z=30;z<52;z+=6) for (const y of [3.7,3.85,3.85])
      scene.push({detail:true,c:[x,y,z+.26]});
  }
  const {details,result}=draw(21,grid,scene);
  assert.equal(result.length,details.length+3);
  assert.equal(Math.max(...details.flatMap(q=>q.p.map(p=>p[1]))),8);
  clearance(details,9,35,3.4,30,52);
  clearance(details,18.25,19.75,2.9,52,61);
  const partial=structuredClone(scene.slice(0,-1));
  const previous=partial.slice();
  const out=ward(21,grid,partial,(c)=>({c}),q=>q);
  assert.deepEqual(out.slice(0,previous.length),previous);
});

test('the well requires both original panels and leaves the house approach clear',()=>{
  const scene=source([25,0,51],[27,0,53]);
  const grid={w:35,h:43,tile:(x,y)=>y===12?338:x===23?98:99};
  for (const y of [1,3,5]) for (const s of [-1,1]) {
    const sprite={both:true,atlas:0,uv:[[8,8]]};
    scene.push({...sprite,c:[48+s,y,67],n:[0,0,1]});
    scene.push({...sprite,c:[48,y,67+s],n:[1,0,0]});
  }
  const {details,result}=draw(20,grid,scene);
  assert.equal(result.length,details.length+2);
  clearance(details,34,36,3.05,50,82);
  const partial=scene.slice(0,-1);
  const {result:kept}=draw(20,grid,partial);
  assert.deepEqual(kept.filter(q=>!q.detail),partial);
});

test('the shaft landing keeps a clear path and does not extend over the moving lift',()=>{
  const scene=source([43,137,16],[31,136,17],[31,140,13],[51,136,17]);
  const {details}=draw(23,{w:55,h:100,tile:()=>7472},scene);
  assert.ok(details.length>200);
  clearance(details,28,48,138.5,16.7,21.3);
  clearance(details,48,62,138.5,16.5,19.5);
  assert.ok(details.every(q=>q.p.every(([x,y,z])=>x<62 && y>=135.9 && z<22.1)));
});

function branch(id,w,h,tileset_id,tile,points) {
  const grid={w,h,map:{tileset_id},tile:()=>tile};
  const scene=source(...points);
  const {details}=draw(id,grid,scene);
  assert.ok(details.length>100);
  assert.equal(draw(id,{...grid,map:{tileset_id:0}},scene).details.length,0);
  assert.equal(draw(id,{...grid,tile:()=>-1},scene).details.length,0);
  assert.equal(draw(id,grid,scene.slice(1)).details.length,0);
  return details;
}

test('well shaft keeps the sky opening, ladder axis and goat accessible',()=>{
  const details=branch(184,24,40,31,526,[[14,3,51],[17,7,42],[19,16,1],[19,16,41]]);
  clearance(details,22.61,27.39,5.2,34,60);
  clearance(details,21.7,28.3,29,48,54);
  assert.equal(Math.max(...details.flatMap(q=>q.p.map(p=>p[1]))),24);
});

test('the old chamber and pantry leave the event approaches clear',()=>{
  const chamber=branch(16,20,20,33,1589,[[11,1,14],[19,1,14],[13,1,14],[17,1,14]]);
  clearance(chamber,12.4,13.6,2.45,20,38);
  clearance(chamber,21,24,2.45,15,29);
  const pantry=branch(18,22,20,27,1619,[[24,1,13],[23,4,7],[19,0,27]]);
  clearance(pantry,14.52,19.5,2.55,26,40);
  clearance(pantry,25,35,2.55,13,21);
});

test('fairy gate, pumpkin stair and cake stay beneath the new fixtures',()=>{
  const cage=branch(60,25,20,97,3536,[[39,0,25],[41,11.5,1],[19,0,15]]);
  clearance(cage,10,20,3.8,11,32);
  const pumpkin=branch(116,30,30,59,89,[[27,4,13],[37,0,31],[49,4,39],[45,4,9]]);
  clearance(pumpkin,34.35,39.65,2.52,23,43);
  clearance(pumpkin,33,42,2.52,40,44);
  const room=branch(169,21,20,97,293,[[11,-4,23],[13,-3,22],[17,-3,22],[10,-1,23]]);
  clearance(room,12,30,-1.38,22,39);
});
