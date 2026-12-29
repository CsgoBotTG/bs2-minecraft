import { test } from 'node:test';
import assert from 'node:assert/strict';
import { queensland } from '../lib/regions/tide/queensland.mjs';

function picture(base,right,up,n,w,h,[l,t,r,b],atlas) {
  const corner=(a,v)=>base.map((x,i)=>x+a*w*right[i]+v*h*up[i]);
  return {p:[corner(-.5,1),corner(-.5,0),corner(.5,0),corner(.5,1)],
    uv:[[l,t],[l,b],[r,b],[r,t]],n,atlas,solid:false};
}
function prepare(q) {
  return {...q,c:[0,1,2].map(i=>q.p.reduce((s,p)=>s+p[i]/4,0))};
}

function flight(id,breakRamp=false) {
  const upper=id===170, x0=upper?34:18, z0=upper?14:0, rows=upper?4:12;
  const tiles=upper ? {'19,14,2':182,'19,15,2':190} : {'7,12,1':3536};
  const blocked=upper ? [[18,15],[20,15],[19,25],[21,25]] : [[5,12],[6,12],[8,12],[9,12]];
  if (!upper) for (const [x] of blocked) tiles[[x,12,2]]=x===5 || x===8 ? 253:255;
  const grid={w:upper?41:25,h:upper?30:20,map:{tileset_id:97},
    tile:(x,z,k)=>tiles[[x,z,k]]??0, anyPassable:(x,z)=>!blocked.some(([u,v])=>x===u && z===v)};
  const uv=[[8,8],[8,40],[40,40],[40,8]];
  const anchors=upper?[[39,1,30],[39,0,31],[41,3,30]]:[[36,11,3]];
  const quads=anchors.map(c=>({c,atlas:0,solid:true,uv,n:[0,0,1]}));
  const bars=upper?[[37,31,1],[41,31,1],[39,51,2],[43,51,2]]:[[12,25,1],[18,25,1]];
  for (const [x,z,base] of bars) for (const y of [base,base+2]) for (const s of upper?[0]:[-1,1]) {
    quads.push({c:[x+s,y,z],n:[0,0,1],atlas:0,uv},{c:[x,y,z+s],n:[1,0,0],atlas:0,uv});
  }
  const ramps=[];
  for (let i=0;i<rows;i++) for (let j=0;j<3;j++) {
    tiles[[x0+j,z0+i,0]]=1616+j;
    const x=2*(x0+j), y=(upper?0:12)-i, z=2*(z0+i);
    const p=[[x,y,z],[x,y-1,z+2],[x+2,y-1,z+2],[x+2,y,z]];
    if (breakRamp && !i && !j) p[0][1]++;
    ramps.push(prepare({p,n:[0,1,0],atlas:0,solid:true,uv}));
  }
  const result=queensland(id,grid,quads.concat(ramps),picture,prepare);
  for (const ramp of ramps) assert.ok(result.includes(ramp));
  return result.filter(q=>q.detail && q.c[0]>=2*x0-.5 && q.c[2]>=2*z0 && q.c[2]<2*(z0+rows));
}

test('170 and 60 leave all three lanes open and connect the lantern bases to the handrails',()=>{
  for (const id of [170,60]) {
    const upper=id===170, cx=upper?71:39, top=upper?0:12, start=upper?28:0;
    const parts=flight(id);
    assert.equal(parts.filter(q=>q.lit).length,upper?16:32);
    for (const q of parts) {
      assert.ok(!q.solid && q.decal && !q.both);
      assert.ok(q.p.every(([x,y,z])=>Math.abs(x-cx)>=2.6 || y>=top-(z-start)/2+2.6));
    }
    for (const x of [cx-2.87,cx+2.87]) for (let i=0;i<(upper?4:12);i+=3) {
      const z=start+2*i+1, y=top-i-.5;
      assert.ok(parts.some(q=>Math.abs(q.c[0]-x)<.1 && Math.abs(q.c[2]-z)<.1 &&
        q.p.some(p=>p[1]<=y+1.34) && q.p.some(p=>p[1]>=y+1.63)));
    }
  }
  assert.equal(flight(170,true).length,0);
});
