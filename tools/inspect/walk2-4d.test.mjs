import assert from 'node:assert/strict';
import test from 'node:test';
import { standingProps } from '../lib/standing-props.mjs';

const cases=[
  ['VXTileB',5,[46,38],[47,39]], ['VXTileB',5,[61,53]], ['VXTileB',5,[100,92,84]],
  ['VXTileE',6,[284]], ['VXTileE',8,[796]], ['VXTileE',8,[795,787]],
  ['ビリングズゲート',8,[782]], ['ビリングズゲート',8,[926]], ['ビリングズゲート',8,[935]],
  ['FW_Horror_Tile-C',8,[975]], ['FW_Horror_Tile-C',8,[1012]],
  ['名無しの森',5,[213]], ['do8',6,[451]],
  ['名無しの森 (3)',8,[838,830]]
];

function picture(o,r,u,n,w,h,[l,t,a,b],atlas) {
  const pos=(i,j)=>o.map((v,k)=>v+i*w*r[k]+j*h*u[k]);
  return {p:[pos(-.5,1),pos(-.5,0),pos(.5,0),pos(.5,1)],n,atlas,
    uv:[[l,t],[l,b],[a,b],[a,t]],solid:false};
}

function scene([sheet,slot,...tiles]) {
  const sheets={[slot]:sheet}, quads=[];
  const grid={w:7,h:7,tile:(x,z,layer)=>layer===2 ? tiles[x-2]?.[4-z] ?? 0 : layer===0 ? 1607 : 0,anyPassable:()=>false};
  const middle=4+tiles.length;
  for (const [i,column] of tiles.entries()) for (const [j,tile] of column.entries()) {
    const x=5+i*2,y=-1.125+j*2,l=tile*40;
    for (const side of [0,1]) quads.push({c:side ? [middle,y,9+middle-x] : [x,y,9],
      n:[side,0,1-side],standee:true,both:true,atlas:0,ss:4,tt:4,
      uv:[[l,0],[l,32],[l+32,32],[l+32,0]]});
  }
  return {grid,sheets,quads,solid:(x,y,z)=>y< -2};
}
function run({grid,sheets,quads,solid}) {
  return standingProps(grid,sheets,quads,picture,q=>q,solid);
}

test('complete static models retain support, single-slot UVs and outward winding',()=>{
  for (const entry of cases) {
    const s=scene(entry), n=s.quads.length;
    assert.equal(run(s),1,entry.join());
    assert.ok(s.quads.slice(0,n).every(q=>q.used));
    const added=s.quads.slice(n);
    assert.ok(added.length>4 && added.length<=50);
    const tiles=entry.slice(2).flat();
    for (const q of added) {
      assert.ok(q.detail && q.decal && !q.both && !q.solid && !q.atlas);
      assert.ok(tiles.some(tile=>q.uv.every(([u,v])=>u>=40*tile && u<=40*tile+32 && v>=0 && v<=32)));
      assert.ok(q.p.every(([x,y,z])=>x>=4 && x<=4+2*(entry.length-2) && z>=8 && z<=10 &&
        y>=-2 && y<=-2+entry[2].length*2),entry.join()+JSON.stringify(q.p));
      const [p,r,t]=q.p, [a,b,c]=r.map((v,i)=>v-p[i]), [d,e,f]=t.map((v,i)=>v-r[i]);
      const [x,y,z]=q.n;
      assert.ok(x*(b*f-c*e)+y*(c*d-a*f)+z*(a*e-b*d)>0,entry.join());
    }
    assert.equal(run(s),0);
  }
});

test('reject repurposed sheets, passable props, missing supports and partial stacks',()=>{
  for (const entry of cases) for (const change of [
    s=>s.sheets[entry[1]]='Inside_B',
    s=>s.grid.anyPassable=()=>true,
    s=>s.solid=(x,y,z)=>y< -2 && x!==4,
    s=>s.quads.at(-1).used=true,
    s=>s.quads[0].standee=false,
    s=>s.quads[1].uv[2][1]--,
    s=>s.quads[0].atlas=1,
    s=>s.quads[0].decal=true,
    s=>s.quads.push({...s.quads[0],used:true}),
    s=>s.quads.push({...s.quads[0],c:[5,-1.125+2*entry[2].length,9]}),
  ]) {
    const s=scene(entry);
    change(s);
    const before=structuredClone(s.quads);
    assert.equal(run(s),0,entry.join());
    assert.deepEqual(s.quads,before);
  }
});

test('a later sparkle page keeps its footprint, without blocking nearby scenery',()=>{
  function place(entry,x,index=6) {
    const s=scene(entry);
    const event={x,y:4,pages:[{graphic:{character_name:''}},
      {graphic:{character_name:'!Flame',character_index:index}}]};
    s.grid.map={events:new Map([[68,event]])};
    return run(s);
  }
  for (const entry of [['ビリングズゲート',8,[926]],['VXTileE',8,[795,787]],
      ['名無しの森 (3)',8,[838,830]]]) {
    assert.equal(place(entry,2),0);
    assert.equal(place(entry,3),1);
    assert.equal(place(entry,2,7),1);
  }
  assert.equal(place(['VXTileE',6,[284]],2),1);
  assert.equal(place(['VXTileB',5,[34]],2),1);
  assert.equal(place(['VXTileB',5,[52]],2),0);
});

test('floating cloud halves need the original water, displacement, depth and both complete views',()=>{
  function bank() {
    const grid={w:7,h:7,anyPassable:()=>true,tile:(x,z,k)=>k===0 ? 2048 : k===1 ? 2096 :
      [2,3].includes(x) && [3,4].includes(z) ? 246+(x-2)+8*(z-4) : 0};
    const quads=[];
    for (const i of [0,1]) for (const j of [0,1]) for (const side of [0,1]) {
      const l=(2*i+j)*40;
      quads.push({c:[5+i*2,1+i*2+j*2,9+i*2],n:[side,0,1-side],standee:true,both:true,
        atlas:0,ss:4,tt:4,uv:[[l,0],[l,32],[l+32,32],[l+32,0]]});
    }
    return {grid,sheets:{5:'World_B'},quads,solid:(x,y,z)=>y<0};
  }
  const s=bank();
  assert.equal(run(s),1);
  assert.equal(s.quads.length,16);
  assert.ok(s.quads.slice(0,8).every(q=>q.used));
  const clouds=s.quads.slice(8);
  assert.ok(clouds.every(q=>q.p.every(([x,y,z])=>x>=4 && x<=8 && y>2 && y<=6 && z>=8 && z<=12)));
  for (const q of clouds) {
    assert.ok(q.detail && !q.both && !q.solid && !q.lampGain);
    assert.ok(q.p[0][1]!==q.p[2][1]);
    assert.deepEqual(q.uv.slice().sort(),s.quads.find(f=>f.used &&
      Math.min(...f.uv.map(([u])=>u))===Math.min(...q.uv.map(([u])=>u))).uv.slice().sort());
  }
  for (const change of [
    s=>s.quads[6].used=true,
    s=>s.quads.pop(),
    s=>s.quads[7].uv[0][0]++,
    s=>s.quads[5].c[1]--,
    s=>s.sheets[5]='VXTileB',
    s=>s.grid.anyPassable=()=>false,
    s=>s.grid.tile=()=>246,
    s=>s.solid=(x,y,z)=>y===3,
    s=>s.quads.push({...s.quads[0],c:[5,5,9]})
  ]) {
    const s=bank();
    change(s);
    const before=structuredClone(s.quads);
    assert.equal(run(s),0);
    assert.deepEqual(s.quads,before);
  }
});

test('a blade on a wall uses its original art',()=>{
  const s=scene(['FW_Horror_Tile-C',8,[975]]);
  s.grid.tile=(x,z,k)=>[0,4328,975][k];
  assert.equal(run(s),0);
  assert.ok(s.quads.every(q=>!q.used));
});
