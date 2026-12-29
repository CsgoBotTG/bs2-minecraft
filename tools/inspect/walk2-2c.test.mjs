import { test } from 'node:test';
import assert from 'node:assert/strict';
import { market } from '../lib/regions/tide/market.mjs';

function picture(base,right,up,n,w,h) {
  const corner=(x,y)=>base.map((v,i)=>v+x*w*right[i]+y*h*up[i]);
  return {p:[corner(-.5,1),corner(-.5,0),corner(.5,0),corner(.5,1)],n,solid:false};
}
function panel(x,y,z,n) {
  return {c:[x,y,z],n,atlas:0,solid:false,uv:[[0,0],[0,32],[32,32],[32,0]]};
}
function draw(id,tiles,source,open=()=>false) {
  const [w,h]=({25:[30,30],47:[23,50],86:[70,88],93:[45,55]})[id];
  const grid={w,h,anyPassable:open,
    tile:(x,z,l)=>l===2 ? tiles(x,z) ?? (x===13 ? ({13:303,14:889})[z] : 0) : 0};
  return market(id,grid,[...source],picture,q=>q);
}

test('25 and 93 seat the skiffs within the blocked footprints and keep incomplete art',()=>{
  for (const [id,x,z] of [[25,19,20],[25,21,3],[93,19,23],[93,31,10],[93,33,8]]) {
    const tiles=(i,j)=>i>=x && i<x+3 && j>=z && j<z+2 ? 897+i-x+(j-z)*8 : undefined;
    const source=[1,3,5].flatMap(dx=>[-1,1].map(s=>panel(2*x+dx,1.8125,2*z+3+s*.05,[0,0,s])));
    const boat=draw(id,tiles,source);
    assert.ok(boat.length && boat.every(q=>q.detail && !q.solid));
    const vertices=boat.flatMap(q=>q.p);
    assert.ok(vertices.some(([,y])=>y===0));
    assert.ok(vertices.every(([u,y,v])=>u>2*x && u<2*x+6 && v>2*z && v<2*z+4 && y>=0 && y<=1.03));
    assert.deepEqual(draw(id,tiles,source.slice(1)),source.slice(1));
    assert.deepEqual(draw(id,tiles,source,(i,j)=>i===x+1 && j===z+1),source);
  }
});

test('25 and 86 fold fish baskets into low rims, leaving the pickup pictures intact',()=>{
  for (const [id,x,z,paired] of [[25,19,28,false],[25,20,22,true],[86,5,16,false],[86,60,54,false]]) {
    const X=x*2+1, Z=z*2+1;
    const source=[panel(X,1,Z+(paired ? .05 : 0),[0,0,1]),
      panel(X,1,Z-(paired ? .05 : 0),paired ? [0,0,-1] : [1,0,0])];
    const tiles=(u,v)=>u===x && v===z ? 782 : undefined;
    const basket=draw(id,tiles,source);
    assert.ok(basket.length && basket.every(q=>q.detail && !q.solid && !q.both));
    assert.ok(basket.some(q=>q.p.some(([,y])=>y===0)));
    for (const q of basket) {
      assert.ok(q.p.every(([u,y,v])=>Math.abs(X-u)<1 && Math.abs(Z-v)<1 && y>=0 && y<1.1));
      assert.ok(q.uv.every(([u,v])=>u>=0 && v>=0 && u<=32 && v<=32));
    }
    const lid=basket.filter(q=>q.n[1]===1);
    assert.equal(lid.length,4);
    for (const [i,q] of lid.entries()) {
      assert.ok(!q.lampGain, 'rectangular crops cannot preserve the octagonal top');
      assert.deepEqual(q.uv[3],lid[0].uv[3]);
      const next=lid[(i+1)%4];
      for (let k=0;k<2;k++) assert.ok(Math.abs(q.uv[2][k]-next.uv[0][k])<1e-8);
    }
    assert.ok(lid.every(q=>q.p[3][0]===X && q.p[3][2]===Z));
    assert.deepEqual(draw(id,tiles,source,()=>true),source);
    assert.deepEqual(draw(id,tiles,source.slice(1)),source.slice(1));
  }
  for (const [id,x,z] of [[25,24,23],[86,64,55]]) {
    const pair=[[0,0,1],[1,0,0]].map(n=>panel(x*2+1,1,z*2+1,n));
    assert.deepEqual(draw(id,(u,v)=>u===x && v===z ? 782 : undefined,pair),pair);
  }
});

test('86 keeps the three I56 barrels visible and turns their neighbours into tubs',()=>{
  for (const [x,z,id,pickup] of [[0,77,935,true],[3,80,926,true],[2,82,935,true],
    [1,80,935,false],[2,79,926,false]]) {
    const X=x*2+1, Z=z*2+1;
    const source=[[0,0,1],[1,0,0]].map(n=>panel(X,1,Z,n));
    const tiles=(i,j)=>i===x && j===z ? id : undefined;
    const result=draw(86,tiles,source);
    if (pickup) assert.deepEqual(result,source);
    else {
      assert.ok(result.length && result.every(q=>q.detail && !q.solid && !q.both));
      assert.ok(result.every(q=>q.p.every(([u,y,v])=>Math.abs(X-u)<1 && Math.abs(Z-v)<1 && y>=0 && y<1.7)));
      assert.deepEqual(draw(86,tiles,source,()=>true),source);
    }
  }
});

test('86 hangs all six fish lines at street level, leaving both doors clear',()=>{
  for (const [x,z] of [[3,14],[27,13],[32,13],[38,75],[5,81],[10,84]]) {
    const tiles=(u,v)=>u>=x && u<x+3 && v>=z-1 && v<=z ? 779+u-x+8*(v-z) : undefined;
    const source=[];
    for (const dx of [1,3,5]) for (const y of [1,3]) for (const n of [[0,0,1],[1,0,0]])
      source.push(panel(x*2+dx,y,z*2+1,n));
    const line=draw(86,tiles,source);
    assert.ok(line.some(q=>Math.abs(q.n[0]*q.n[2])>.25));
    assert.ok(line.every(q=>q.detail && !q.solid && q.p.every(([u,y,v])=>
      u>2*x && u<2*x+6 && y>=0 && y<3 && v>2*z && v<2*z+2)));
    assert.deepEqual(draw(86,tiles,source.slice(1)),source.slice(1));
    assert.deepEqual(draw(86,tiles,source,(i,j)=>i===x+1 && j===z),source);
  }
});

test('86 braces both rear corners outside e21 and shows the garland from inside',()=>{
  const tiles=(x,z)=>x<45 || x>48 ? 0 : z===53 ? x+155 : z===50 ? x+135 : 0;
  const source=[];
  for (const x of [91,93,95,97]) for (let y=1;y<12;y+=2) {
    source.push(panel(x,y,107.98,[0,0,1]),panel(x,y,106.02,[0,0,-1]));
    if (x===91 || x===97) source.push(panel(x,y,107,[1,0,0]));
  }
  const shop=draw(86,tiles,source,(x,z)=>z===54 || (x>=46 && x<=47 && z<53));
  for (const x of [90.23,97.77]) assert.ok(shop.some(q=>
    q.p.every(([u,,v])=>Math.abs(u-x)<.2 && Math.abs(v-102.39)<.2) &&
    q.p.some(([,y])=>y===0) && q.p.some(([,y])=>y>4)));
  assert.equal(shop.filter(q=>q.n[2]===-1 && q.p.every(([,y,v])=>y>=2.72 && v===107.97)).length,2);
  assert.ok(shop.every(q=>q.p.every(([x,y,z])=>z>=106 || x<92 || x>96 || y>3)));
});

test('93 seats the planks along their three tiles, short of the passable shadow',()=>{
  for (const [x,z] of [[17,25],[18,26]]) {
    const source=[1,3,5].flatMap(y=>[[0,0,1],[1,0,0]].map(n=>panel(x*2+1,y,z*2+1,n)));
    const tiles=(i,j)=>i===x && j>=z-2 && j<=z ? 575+8*(j-z) : undefined;
    const board=draw(93,tiles,source);
    assert.ok(board.every(q=>q.detail && !q.solid && q.p.every(([u,y,v])=>
      2*x<u && u<2*x+2 && y>=0 && y<1 && v>=2*z-4 && v<=2*z+2)));
    assert.ok(board.filter(q=>q.p.every(([,y])=>y>.56) && q.n[1]===1).length>=3);
    assert.deepEqual(draw(93,tiles,source,(i,j)=>i===x && j===z-2),source);
    assert.deepEqual(draw(93,tiles,source.slice(1)),source.slice(1));
  }
});

test('47 roots connect the two banks without crossing the falls or the causeway',()=>{
  for (const [x,z] of [[1,31],[2,31],[5,31],[6,31],[7,31],[13,30],[14,30],[15,30],[18,30],[19,30],[20,30],[22,30]]) {
    const tiles=(i,j)=>i===x ? (j===z ? 134 : j===z-1 ? 153 : 0) : 0;
    const source=(x===1 ? [1,3] : [1]).flatMap(y=>
      [[0,0,1],[1,0,0]].map(n=>panel(x*2+1,y,z*2+1,n)));
    const root=draw(47,tiles,source);
    assert.ok(root.some(q=>q.p.some(([,y,v])=>v<2*z && y>3)));
    assert.ok(root.some(q=>q.p.some(([,y])=>y===0)));
    assert.ok(root.every(q=>q.detail && !q.solid && q.p.every(([u,y,v])=>
      u>2*x && u<2*x+2 && v<2*z+2 && y>=0 && y<12)));
    assert.deepEqual(draw(47,tiles,source,()=>true),source);
    assert.deepEqual(draw(47,tiles,source.slice(1)),source.slice(1));
  }
});

test('86 steps the fish trays back and down at both I56 pickups',()=>{
  const tiles=(x,z)=>{
    if (x<51 || x>59) return 0;
    const corner=x===51 || x===59;
    return [corner ? 478 : 153,corner ? 470 : 486,462,454][54-z];
  };
  const art=[[103,1],[103,5],[105,3],[105,1]].map(([x,y])=>panel(x,y,109.98,[0,0,1]));
  const shop=draw(86,tiles,art);
  const surface=x=>{
    const top=shop.filter(q=>q.n[1]===1 && q.p.every(([u,y,v])=>Math.abs(u-x)<1 && y<1.3 && v>=108));
    assert.ok(top.length);
    return [1,2].map(i=>Math.max(...top.flatMap(q=>q.p.map(p=>p[i]))));
  };
  for (const x of [107,111]) {
    const [y,z]=surface(x);
    for (const side of [-2,2]) {
      const [h,v]=surface(x+side);
      assert.ok(y<h && z<v && v<109);
    }
  }
});

test('86 lays the shellfish flat opposite e21, within the two original obstacles',()=>{
  const tiles=(x,z)=>z===56 && (x===46 || x===47) ? 821+x-46 : 0;
  const source=[[93,.4375],[95,.9375]].flatMap(([x,y])=>
    [[0,0,1],[1,0,0]].map(n=>panel(x,y,113,n)));
  const result=draw(86,tiles,source);
  assert.ok(result.every(q=>q.detail && !q.solid && !q.both &&
    q.p.every(([x,y,z])=>92<x && x<96 && y>=0 && y<1 && 112<z && z<114)));
  assert.equal(result.filter(q=>q.n[1]===1 && q.p.every(([,y])=>y===.84)).length,4);
  assert.deepEqual(draw(86,tiles,source.slice(1)),source.slice(1));
  assert.deepEqual(draw(86,tiles,source,(x,z)=>x===47 && z===56),source);
});

test('92 closes the three-block sky slit between brickwork and ceiling behind the hooks',()=>{
  const brick={...panel(21,-1,18,[0,0,1]),solid:true};
  const grid={w:40,h:20,anyPassable:(x,z)=>z!==8,
    tile:(x,z,k)=>k===0 && z===8 ? (x<18 ? 6616 : x===18 ? 6611 : 6610) :
      k===2 && x===8 && z===15 ? 799 : k===2 && x===16 && z===9 ? 814 : 0};
  const build=(g,source)=>market(92,g,[source],picture,q=>q);
  const added=build(grid,brick).filter(q=>q.detail);
  assert.equal(added.length,54);
  assert.ok(added.every(q=>!q.solid && !q.both && q.n[2]===1 &&
    q.p.every(([x,y,z])=>14<=x && x<=68 && 1<=y && y<=4 && z===18)));
  for (let x=15;x<68;x+=2) {
    const span=added.filter(q=>q.p.every(([u])=>Math.abs(u-x)===1));
    assert.deepEqual(span.map(q=>q.p.map(([,y])=>y)),[[2,1,1,2],[4,2,2,4]]);
  }
  assert.deepEqual(build({...grid,anyPassable:x=>x===21},brick),[brick]);
  const back={...brick,n:[0,0,-1]};
  assert.deepEqual(build(grid,back),[back]);
});
