import {test} from 'node:test';
import assert from 'node:assert/strict';
import {duchess} from '../lib/regions/crown/duchess.mjs';

function picture(b,r,u,n,w,h,uv,atlas) {
  const corner=(s,t)=>b.map((v,i)=>v+r[i]*s*w+u[i]*t*h);
  return {p:[corner(-.5,1),corner(-.5,0),corner(.5,0),corner(.5,1)],n,uv,atlas};
}
function scene(id,tiles,art) {
  const grid={w:id===71?90:80,h:id===71?40:41,map:{tileset_id:38},
    tile:(x,z,k)=>k===2 ? tiles[[x,z]] ?? 0 : 0,
    anyPassable:(x,z)=>!tiles[[x,z]]};
  return duchess(id,grid,[...art],picture,q=>q);
}

for (const [id,i,j,tile,rows] of [[71,13,7,694,3],[38,51,13,414,4],
    [71,43,34,670,4],[38,56,12,438,3]]) {
  test('mushroom '+id+' at '+i+','+j+' replaces the complete three-column sprite only',()=>{
    const x=i*2+1,z=j*2+1, tiles={},art=[];
    for (let row=0; row<rows; row++) for (const d of [-1,0,1]) {
      tiles[[i+d,j-row]]=tile+d-row*8;
      const uv=[[48*(d+1),48*row],[48*(d+1),48*row+32]];
      const y=1.7+row*2;
      art.push({c:[x+2*d,y,z],atlas:0,n:[0,0,1],uv},
        {c:row?[x,y,z-2*d]:[x+2*d,y,z],atlas:0,n:[1,0,0],uv});
    }
    const last=art.at(-1), rest=art.slice(0,-1);
    for (const other of [[],[{...last,atlas:1}],[{...last,uv:[last.uv[0],[1,1]]}]]) {
      const bad=[...rest,...other];
      assert.deepEqual(scene(id,tiles,bad),bad);
    }
    const keep=[{...last,solid:true},{...last,atlas:1},{...last,c:[x,1.7,z+2]}];
    const out=scene(id,tiles,[...art,...keep]);
    assert.deepEqual(out.filter(q=>!q.detail),keep);
    const points=out.filter(q=>q.detail).flatMap(q=>q.p);
    assert.ok(points.length && points.length<=272);
    assert.ok(points.some(([,h])=>h<1));
    assert.ok(points.some(([a,h,b])=>h>5 && b!==z && a!==x));
    assert.ok(points.every(([a,h,b])=>h>2.6 || (Math.abs(a-x)<1 && Math.abs(b-z)<1)));
    delete tiles[[i+1,j]];
    assert.deepEqual(scene(id,tiles,art),art);
  });
}

test('71 southern rim keeps the last-row stalk rooted and bends into the cap',()=>{
  const tiles={'20,39':289,'21,39':290,'20,35':257}, art=[];
  const panel=(c,n)=>art.push({c,n,atlas:0,uv:[[6,6]]});
  for (const h of [1.7,3.7,5.7,7.7,9.7]) for (const s of [-1,1]) {
    for (const x of h<5 ? [41,43] : [39.01,41,43,44.99])
      panel([x,h,79+s*.98],[0,0,s]);
    if (h>5) panel([42+s*3.98,h,79],[s,0,0]);
  }
  const out=scene(71,tiles,art);
  assert.ok(out.length && out.every(q=>q.detail));
  const points=out.flatMap(q=>q.p);
  assert.ok(points.every(([x,h,z])=>z<=80 && (h>3 || (x>=40 && x<=44 && z>=78))));
  assert.ok(points.some(([,h,z])=>h<=1 && z>79));
  assert.ok(out.some(q=>q.p.some(([,h,z])=>h<3.9 && z>78.7) &&
    q.p.some(([,h,z])=>h>5.8 && z<77)));
  const cropped=art.slice(1);
  assert.deepEqual(scene(71,tiles,cropped),cropped);
});

test('75 closes the north face of the roof only when the full edge forbids entry',()=>{
  const grid={w:35,h:70,map:{tileset_id:41},anyPassable:(x,y)=>y===24,
    tile:(x,y,k)=>k===0 && (y===25 || y===26) ? (y===25?7732:7740) : 0,
    passable:(x,y,d)=>y!==25 || d!==8};
  function prepare(q) {
    q.c=[0,1,2].map(i=>q.p.reduce((s,p)=>s+p[i],0)/4);
    return q;
  }
  const solid=(p,n)=>prepare({p,n,solid:true,atlas:0});
  const wall=solid([[26,8,50],[26,6,50],[26,6,48],[26,8,48]],[1,0,0]);
  const caps=[26,28,30,32].map(x=>solid([[x,5,50],[x,5,52],[x+2,5,52],[x+2,5,50]],[0,1,0]));
  const input=[wall,...caps];
  const apply=(g,q)=>duchess(75,g,structuredClone(q),null,prepare);
  assert.deepEqual(apply({...grid,passable:()=>true},input),input);
  assert.deepEqual(apply(grid,input.slice(1)),input.slice(1));
  assert.deepEqual(apply(grid,input.slice(0,4)),input.slice(0,4));
  const result=apply(grid,input);
  assert.deepEqual(result[0],wall);
  assert.equal(result.length,13);
  for(const q of result.slice(1)){
    assert.ok(q.p.every(([x,h,z])=>x>=26 && x<=34 && z>=50 && z<=52 && h>=5 && h<=7));
    if (q.n[1]) assert.equal(q.c[1],7);
    else {
      assert.equal(q.c[2],51+q.n[2]);
      assert.equal(q.c[1],6);
      assert.equal(q.p[2][0]-q.p[1][0],2*q.n[2]);
    }
  }
});

test('39 leafless forks stay clear of the lane and require a complete matching tree',()=>{
  const tiles={'38,34':824,'39,34':825,'38,35':832,'39,35':833};
  const grid={w:55,h:45,map:{tileset_id:39},tile:(x,z,k)=>k===2 ? tiles[[x,z]]??0 : 0,
    anyPassable:(x,z)=>!(z===35 && (x===38||x===39))};
  const art=[];
  for (const d of [-1,1]) for (const y of [.9375,2.9375]) {
    const uv=[[24+12*d,16*y]];
    art.push({c:[78+d,y,71],n:[0,0,1],atlas:0,uv},{c:[78,y,71-d],n:[1,0,0],atlas:0,uv});
  }
  const apply=(a,g=grid)=>duchess(39,g,[...a],picture,q=>q);
  assert.deepEqual(apply(art.slice(1)),art.slice(1));
  assert.deepEqual(apply(art,{...grid,anyPassable:()=>true}),art);
  const mismatch=[{...art[0],uv:[[0,0]]},...art.slice(1)];
  assert.deepEqual(apply(mismatch),mismatch);
  const tree=apply(art);
  assert.ok(tree.length>8 && tree.every(q=>q.detail && !q.solid));
  const points=tree.flatMap(q=>q.p);
  assert.ok(points.some(([,h])=>h<0) && points.some(([,h])=>h>4));
  for (const [x,h,z] of points) {
    assert.ok(x>76 && x<80);
    if (h<2.5) assert.ok(z>70 && z<72);
  }
});

test('75 gallery ties reach the tall walls or bear on both side ledges',()=>{
  const grid={w:35,h:70,map:{tileset_id:41},anyPassable:(x,y)=>y===68,
    tile:(x,y,k)=>({'16,60,0':1541,'14,62,2':778,'18,62,2':821}[[x,y,k]]??0)};
  const colours=[[26,7,9],[31,0,119],[33,0,119],[21,0,127]].map(c=>
    ({c,solid:true,atlas:0,uv:[[1,1]]}));
  const pillars=[29,37].flatMap(x=>(x===29?[1,3]:[1,3,5,7]).flatMap(y=>
    [[0,0,1],[1,0,0]].map(n=>({c:[x,y,125],n,atlas:0,uv:[[1,1]]}))));
  const art=duchess(75,grid,[...colours,...pillars],picture,q=>q).filter(q=>q.detail);
  for (const [z,left,right] of [[38,26,40],[51,26,34],[70,26,40],[88,26,40],[101,30,36]]) {
    const section=art.filter(q=>q.p.every(p=>Math.abs(p[2]-z)<.5));
    assert.ok(section.some(q=>q.p.every(p=>p[1]>=7.49) &&
      q.p.some(p=>p[0]<=left) && q.p.some(p=>p[0]>=right)));
    if (z===51) assert.ok(section.every(q=>q.p.every(p=>p[1]>=7.49)));
    if (z>=70) for (const x of [left,right]) {
      assert.ok(section.some(q=>q.p.every(p=>Math.abs(p[0]-x)<.6) &&
        q.p.some(p=>p[1]<4) && q.p.some(p=>p[1]>7.49)));
    }
  }
});

for (const [id,i,j,tile,wide] of [[71,16,31,451,false],[71,47,33,451,true],[38,63,31,829,true]]) {
  test('small cap at '+id+' '+i+','+j+' connects its bowl to the foot without clearing neighbours',()=>{
    const x=2*i+2,z=2*j+1,cup=tile===451,centre=cup?z-2:z,art=[],tiles={};
    for (const d of [-1,1]) {
      const uv=[[48+d*32,0]];
      for (let r=0;r<(cup?3:2);r++) tiles[[i+(d+1)/2,j-r]]=tile+(d+1)/2-8*r;
      for (const y of cup?[1.7,3.7]:[1,3])
        art.push({c:[x+d,y,centre],n:[0,0,1],uv,atlas:0},
          {c:wide?[x,y,centre-d]:[x+d,y,centre],n:[1,0,0],uv,atlas:0});
      if (cup) for (const s of [1,-1])
        art.push({c:[x+d,1.575,z+s*.05],n:[0,0,s],uv,atlas:0});
    }
    assert.deepEqual(scene(id,tiles,art.slice(1)),art.slice(1));
    const keep={...art[0],c:[x+3,1.7,centre]};
    const out=scene(id,tiles,[...art,keep]);
    assert.deepEqual(out.filter(q=>!q.detail),[keep]);
    const pts=out.filter(q=>q.detail).flatMap(q=>q.p);
    assert.ok(pts.some(([,h])=>h<=(cup?1:0)));
    assert.ok(pts.some(([,h])=>h>3.7));
    assert.ok(pts.every(([a,h,b])=>Math.abs(a-x)<2 && (h>2.5 || Math.abs(b-(cup?z-1:z))<1)));
  });
}
