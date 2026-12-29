import { test } from 'node:test';
import assert from 'node:assert/strict';
import { ward } from '../lib/art/ward.mjs';
import { cottage } from '../lib/cottage.mjs';
import { treatmentRooms } from '../lib/ward.mjs';
import { tableware } from '../lib/standing-props.mjs';

const tile = (c,n=[0,1,0]) => ({c,n,atlas:0,solid:true,uv:[[8,8],[8,40],[40,40],[40,8]]});
function picture(base,right,up,n,w,h,[l,t,r,b],atlas) {
  const p=[[-.5,1],[-.5,0],[.5,0],[.5,1]].map(([u,v])=>
    base.map((x,k)=>x+u*w*right[k]+v*h*up[k]));
  return {p,n,atlas,uv:[[l,t],[l,b],[r,b],[r,t]],solid:false};
}
function prepare(q) {
  assert.ok(q.p.flat().every(Number.isFinite) && Math.hypot(...q.n)>0);
  assert.ok(q.uv.flat().every(u=>u>=0 && u<=(q.cell || q.atlas===2 ? 64 : 40)));
  return {...q,c:[0,1,2].map(i=>q.p.reduce((s,p)=>s+p[i]/4,0))};
}

test('Dorothy’s solid table carries the two modelled settings without sprite pedestals',()=>{
  const events=new Map(), settings=[];
  const grid={w:31,h:35,map:{__id:21,events},tile:(x,z)=>z===29 ? 1556 : x===9 ? 3552 : 3560};
  const source=[tile([18,3,55]),tile([18,1,57])];
  for (const [id,x] of [[4,9],[5,13]]) {
    const g={character_name:'!Other3',character_index:1,direction:2};
    const ev={id,x,y:20,pages:[{graphic:g}]};
    events.set(id,ev);
    source.push({...tile([2*x+1,1,41]),p:[[2*x,1,40],[2*x,1,42],[2*x+2,1,42],[2*x+2,1,40]]});
  }
  const scene=ward(21,grid,source,picture,prepare);
  for (const ev of events.values()) {
    settings.push({first:scene.length,frame:{ev,g:ev.pages[0].graphic,info:{fw:32,fh:64},ax:0,ay:0}});
    for (let i=0;i<2;i++) scene.push({atlas:2,c:[2*ev.x+1,3.02,41]});
  }
  assert.equal(tableware(grid,settings,scene,picture,prepare,(_,y)=>y===0),2);
  for (const x of [19,27]) {
    const forms=scene.filter(q=>q.detail && Math.abs(q.c[0]-x)<1 && Math.abs(q.c[2]-41)<1);
    assert.ok(forms.length>0 && forms.every(q=>q.atlas===2 && !q.solid));
    assert.equal(Math.min(...forms.flatMap(q=>q.p.map(p=>p[1]))),1);
  }
});

test('Ward 67 boxes only complete cabinet crosses and leaves the flame and diary clear',()=>{
  const grid={w:225,h:25,tile:(x,z)=>x===53?4324:z===15||z===18?819:827};
  const input=[tile([107,3,16]),tile([98,1,21])];
  for (const [x,z] of [[285,33],[289,33],[287,39]]) {
    input.push(tile([x,-12,z]));
    for (const y of [-11,-9]) for (const n of [[0,0,1],[1,0,0]])
      input.push({...tile([x,y,z],n),solid:false,both:true,standee:true});
  }
  const partial=structuredClone(input);
  partial.at(-1).uv[0][0]++;
  treatmentRooms(grid,partial,prepare);
  assert.equal(partial.filter(q=>q.standee && q.c[2]===39).length,4);
  const scene=structuredClone(input);
  treatmentRooms(grid,scene,prepare);
  assert.deepEqual(scene.filter(q=>q.solid),input.filter(q=>q.solid));
  assert.equal(scene.filter(q=>q.standee).length,0);
  for (const [x,z] of [[285,33],[289,33],[287,39]]) {
    const body=scene.filter(q=>q.detail && q.c[1]<-7 && Math.abs(q.c[0]-x)<1 && Math.abs(q.c[2]-z)<1);
    assert.equal(body.length,6);
    assert.ok(body.every(q=>!q.solid && !q.both && q.p.every(([u,y,v])=>
      Math.abs(u-x)<1 && y>=-12 && y<=-8 && Math.abs(v-z)<1 && (x!==285 || v<33))));
    for (const n of [[-1,0,0],[1,0,0],[0,0,1],[0,0,-1],[0,1,0]])
      assert.ok(body.some(q=>q.n.every((d,i)=>d===n[i])));
  }
});

test('Ruins keep the side lane clear and ground each stone inside its own tile',()=>{
  const grid={w:30,h:30,tile:(x,z)=>z===24 ? 349 : 943,anyPassable:()=>false};
  const source=[tile([19,0,55]), ...[[1,0,0],[0,0,1]].map(n=>({
    ...tile([19,.8125,55],n),solid:false,both:true,standee:true,
  }))];
  for (const partial of [source.slice(1),source.slice(0,2)]) {
    assert.deepEqual(ward(70,grid,structuredClone(partial),picture,prepare),partial);
  }
  const out=ward(70,grid,structuredClone(source),picture,prepare);
  assert.deepEqual(out.filter(q=>q.solid),source.slice(0,1));
  assert.equal(out.filter(q=>q.standee).length,0);
  assert.equal(out.length,16);
  assert.equal(out.filter(q=>q.n[1]>0 && q.detail).length,3);
  for (const q of out.slice(1)) {
    assert.ok(q.p.every(([x,y,z])=>x>18 && x<20 && y>=0 && y<1 && z>54 && z<56));
    if (!q.n[1]) assert.equal(q.p[1][1],0);
  }
});

function crossed(x,z,y) {
  return [tile([x,0,z]),...[[1,0,0],[0,0,1]].map(n=>({
    ...tile([x,y,z],n),solid:false,both:true,standee:true,
  }))];
}

test('Dining seats clear the middle row on both sides, including Dorothy’s position',()=>{
  const grid={w:31,h:35,tile:(x,z)=>z===29 ? 1556 : 620+(x===15?1:0)+(z-19)*8,anyPassable:()=>false};
  const source=[tile([18,3,55]),tile([18,1,57])];
  for (const x of [15,31]) for (const z of [39,43]) source.push(...crossed(x,z,1));
  const out=ward(21,grid,structuredClone(source),picture,prepare);
  assert.equal(out.filter(q=>q.standee).length,0);
  assert.deepEqual(out.filter(q=>q.solid),source.filter(q=>q.solid));
  for (const x of [15,31]) for (const z of [39,43]) {
    const seat=out.filter(q=>q.detail && Math.abs(q.c[0]-x)<1 && Math.abs(q.c[2]-z)<1);
    assert.ok(seat.length<=42 && seat.every(q=>q.p.every(([u,y,v])=>Math.abs(u-x)<1 &&
      y>=0 && y<2 && Math.abs(v-z)<1)));
    assert.equal(Math.min(...seat.flatMap(q=>q.p.map(p=>p[1]))),0);
  }
});

test('Rear gable replaces both pairs of roof ends together and keeps all four hedge corners green',()=>{
  const tiles={
    '17,12':338,'20,15':343,'15,17':376,'26,17':359,
    '15,14':352,'19,14':356,'15,13':344,'19,13':348,
    '0,0':54,'1,0':55,'0,1':62,'1,1':63,
    '8,9':39,'8,10':47,'18,6':46,'28,15':38,
  };
  const grid={w:35,h:43,tile:(x,z,d)=>d===2 ? tiles[[x,z]] : 2816};
  const source=[...Array.from({length:4},(_,i)=>tile([1+2*(i%2),12,1+2*(i>>1)]))];
  for (const [x,z] of [[8,9],[8,10],[18,6],[28,15]])
    source.push({...tile([2*x+2,1,2*z+1],[1,0,0]),uv:[]});
  for (const x of [31,39]) source.push(...crossed(x,29,1),...crossed(x,29,3).slice(1));
  const partial=structuredClone(source.slice(0,-1));
  assert.ok(cottage(grid,partial,prepare));
  assert.equal(partial.filter(q=>q.standee).length,7);
  assert.ok(!partial.some(q=>q.cell && q.n[2]<0));
  const result=structuredClone(source);
  assert.ok(cottage(grid,result,prepare));
  for (const wall of result.slice(4,8)) assert.deepEqual(wall.uv,source[0].uv);
  assert.equal(result.filter(q=>q.standee).length,0);
  assert.deepEqual(result.filter(q=>q.solid).map(q=>q.c),source.filter(q=>q.solid).map(q=>q.c));
  const rear=result.filter(q=>q.cell && q.n[2]<0);
  assert.equal(rear.length,28);
  assert.ok(rear.every(q=>!q.solid && q.p.every(([,y,z])=>y>=12 && z>27 && z<32)));
  for (const q of rear) {
    const front=result.find(f=>f.n[2]>0 && f.cell?.[0]===q.cell[0] && f.cell[1]===q.cell[1]);
    assert.deepEqual(front.uv,q.uv);
  }
});

test('Dorothy retains the sprite tray for an incomplete table surface or a different pose',()=>{
  const graphic={character_name:'!Other3',character_index:1,direction:2};
  const event={x:9,y:20,pages:[{graphic}]};
  const grid={w:31,h:35,map:{events:new Map([[4,event]])},tile:(_,z)=>z===29 ? 1556 : 3552};
  const top={...tile([19,1,41]),p:[[18,1,40],[18,1,42],[20,1,42],[20,1,40]]};
  function height(counter) {
    const out=ward(21,grid,[tile([18,3,55]),tile([18,1,57]),counter],picture,prepare);
    return Math.max(...out.filter(q=>q.detail && Math.abs(q.c[2]-41)<1).flatMap(q=>q.p.map(p=>p[1])));
  }
  assert.equal(height({...top,p:[[18,1,40],[18,1,42],[19,1,42],[19,1,40]]}),1.02+17/16);
  graphic.direction=4;
  assert.equal(height(top),1.02+17/16);
});

test('Ward dolls stand on the boards with a single portrait and a closed crown',()=>{
  const grid={w:25,h:119,tile:(x,z)=>z===24 ? 1612 : z===36 ? 6846 : 1012,anyPassable:()=>false};
  const source=[...crossed(27,89,1),...crossed(17,139,.875),...crossed(3,11,1),...crossed(17,187,1)];
  const out=ward(85,grid,structuredClone(source),picture,prepare);
  assert.deepEqual(out.filter(q=>q.solid),source.filter(q=>q.solid));
  assert.deepEqual(out.filter(q=>q.standee),source.filter(q=>q.standee).slice(-4));
  for (const [x,z] of [[27,89],[17,139]]) {
    const figure=out.filter(q=>q.detail && Math.abs(q.c[0]-x)<1);
    assert.ok(figure.length<=20 && figure.every(q=>q.p.every(([a,y,b])=>
      Math.abs(a-x)<.6 && y>=0 && y<1.7 && Math.abs(b-z)<.6)));
    assert.equal(figure.filter(q=>q.n[1]===1).length,2);
    assert.equal(figure.filter(q=>q.uv[0][0]===19 && q.uv[0][1]===14).length,1);
  }
});
