import { sample, workshop } from './workshop.mjs';

// Each column is listed from the ground up. Match the source tileset as well
// as every piece of both views: a different sheet often reuses the same ids.
const props = new Map([
  [34, [[34], fern]],
  [42, [[42], stump]],
  [51, [[51], shrub]],
  [52, [[52], shrub]],
  [58, [[58,50], cypress]],
  [64, [[64,56],[65,57], snag]],
  [151, [[151,143,135], pottery]],
  [639, [[639], statuette]],
]);

// Run after terrain and faces. A decal already taken by regional art, a piece
// used on a block, a floating crown or a gap under one quarter rejects the set.
export function standingProps(grid, sheets, quads, picture, prepare, solid) {
  if (sheets[5] !== 'VXTileB' && sheets[7] !== 'VXTileD') return 0;
  const byPosition = new Map(), removed = new Set(), added = [];
  const shop = workshop(added,picture,prepare);
  for (const q of quads) {
    if (!q.standee || q.detail || q.decal || q.used || q.atlas || !q.both ||
        q.ss !== 4 || q.tt !== 4 || !(q.n[0] === 1 || q.n[2] === 1)) continue;
    const key = [q.n[0],...q.c].join();
    byPosition.set(key,byPosition.has(key) ? null : q);
  }
  let count = 0;
  for (const front of byPosition.values()) {
    if (!front || front.n[2] !== 1) continue;
    const [X,Y,Z] = front.c, x=(X-1)/2, z=(Z-1)/2;
    if (!Number.isInteger(x) || !Number.isInteger(z) || x<0 || z<0 || x>=grid.w || z>=grid.h) continue;
    const id=grid.tile(x,z,2), shape=props.get(id);
    if (!shape || (id===639 ? sheets[7]!=='VXTileD' : sheets[5]!=='VXTileB')) continue;
    const columns=shape.slice(0,-1), y=Math.round(Y-1);
    if (Math.abs(Y-1-y)>.26 || x+columns.length>grid.w ||
        columns.some((c,i) => grid.anyPassable(x+i,z) ||
          c.some((id,j) => z<j || grid.tile(x+i,z-j,2)!==id))) continue;
    const middle=X+columns.length-1;
    let supported=true;
    for (let a=X-1;a<X-1+2*columns.length;a++) for (let b=Z-1;b<=Z;b++)
      if (!solid(a,y-1,b) || solid(a,y,b)) supported=false;
    if (!supported) continue;
    const pairs = columns.flatMap((c,i) => c.map((_,j) => [
      byPosition.get([0,X+2*i,Y+2*j,Z].join()),
      byPosition.get([1,middle,Y+2*j,Z+middle-X-2*i].join())
    ]));
    if (pairs.some(([a,b]) => !a || !b || removed.has(a) || removed.has(b) ||
        a.uv.some(([u,v],k) => b.uv[k][0]!==u || b.uv[k][1]!==v))) continue;
    for (const q of pairs.flat()) removed.add(q);
    shape.at(-1)(shop,middle,y,Z,(i,...crop) => sample(pairs[i][0],...crop),x*17+z*31);
    count++;
  }
  for (const q of removed) q.used=true;
  for (const q of added) quads.push(q);
  return count;
}

function fern({cutout},x,y,z,tex,seed) {
  // Inclined fronds radiate from a low crown. Each tip remains in the cell.
  for (let i=0;i<6;i++) {
    const a=seed+i*Math.PI/3, dx=Math.sin(a), dz=Math.cos(a);
    const reach=i%2 ? .75 : .48, rise=i%2 ? .63 : .95;
    const length=Math.hypot(reach,rise);
    for (const s of [-1,1]) {
      cutout([x,y,z],[s*dz,0,-s*dx],[dx*reach/length,rise/length,dz*reach/length],
        [s*dx*rise,-s*reach,s*dz*rise],1.08,length,tex(0));
    }
  }
}

function shrub({turned},x,y,z,tex,seed) {
  const size=1.36+(seed%5)*.084;
  turned(x,z,y,.42,[[y+.47,.9,tex(0,6,21,26,27)],
    [y+size*.7,.78,tex(0,5,10,27,22)],[y+size,.32,tex(0,9,5,23,12)]],tex(0,12,6,21,12));
}

function stump({turned},x,y,z,tex) {
  const moss=tex(0,8,11,21,16);
  turned(x,z,y,.88,[[y+.38,.61,tex(0,6,19,21,25)],
    [y+.91,.51,tex(0,8,15,20,20)],[y+1.02,.47,moss]],moss);
}

function cypress({turned},x,y,z,tex) {
  const tip=tex(1,13,9,19,15);
  turned(x,z,y,.18,[[y+.43,.16,tex(0,15,22,19,26)],
    [y+.72,.72,tex(0,9,15,23,22)],[y+1.91,.61,tex(0,8,2,24,16)],
    [y+2.78,.44,tex(1,11,16,21,29)],[y+3.55,.07,tip]],tip);
}

function snag({beam,cutout},x,y,z,tex,seed) {
  const bark=tex(0,27,17,31,26), lean=(seed%7-3)*.06;
  beam([x,y+.02,z],[x+lean,y+2.01,z],.41,.4,bark);
  // A forked trunk carries three staggered branches. Bend the two upper
  // courses away from the stem. Back faces share the same world-space UVs.
  for (const [dx,dz,half] of [[-1.6,.38,0],[1.69,.13,2],[lean-.28,-.85,0]]) {
    const length=Math.hypot(dx,dz), rx=dx/length, rz=dz/length;
    const bend=-.24*dx;
    if (half) beam([x,y+.68,z],[x+.95,y+1.86,z],.2,.22,bark);
    else if (dx< -1) beam([x,y+.56,z],[x-.94,y+1.8,z],.23,.23,bark);
    else beam([x,y+.97,z],[x,y+1.84,z-.61],.17,.23,bark);
    for (let row=0;row<2;row++) for (const side of [-1,1]) {
      const [u,v,r,b]=tex(half+row);
      const uv=(half===0)===(side>0) ? [r,v,u,b] : [u,v,r,b];
      cutout([x+dx/2,y+row*1.89,z+dz/2],[rx*side,0,rz*side],[0,1,row*bend/1.89],
        [-rz*side,-rx*side*row*bend/1.89,rx*side],length,1.89,uv);
    }
  }
}

function statuette({post,cutout},x,y,z,tex) {
  // A carved figure on a stepped square base. Keep the face in the original
  // orientation and sample stone from the centre for the solid core.
  post(x,z,y,y+.23,1.09,1.02,tex(0,10,28,23,31));
  post(x,z,y+.23,y+.61,.89,.83,tex(0,11,22,22,27));
  post(x,z,y+.61,y+.74,1.01,.92,tex(0,10,20,23,22));
  post(x,z,y+.74,y+1.62,.49,.42,tex(0,13,6,20,16));
  for (const sign of [-1,1])
    cutout([x,y+.71,z+sign*.22],[sign,0,0],[0,1,0],[0,0,sign],1.08,1.23,tex(0,8,1,26,21));
}

function pottery({turned},x,y,z,tex) {
  const clay=tex(0,7,10,25,23), lip=tex(2,9,2,19,5);
  turned(x,z,y,.49,[[y+.2,.55,clay],[y+1.32,.89,clay],[y+1.75,.41,tex(0,6,5,21,11)],
    [y+1.96,.5,lip],[y+2,.36,lip]],tex(2,12,6,21,10));
}

// !Door3[4] has a wooden reverse above the rooftop too. Keep the full
// 32x64 front (including the four transparent rows) for the build envelope.
// The edge returns and raised knob sample only the active atlas slot.
export function panelDoor(frame, base, right, normal, picture, quads) {
  const {g,info,ax,ay}=frame;
  if (g.character_name!=='!Door3' || g.character_index!==4 || g.direction!==2 ||
      info.fw!==32 || info.fh!==64) return false;
  const up=[0,1,0];
  const move=(x,y,z)=>base.map((v,i)=>v+right[i]*x+up[i]*y+normal[i]*z);
  const reverse=v=>v.map(a=>-a);
  function face(pos,r,u,n,w,h,l,t,a,b) {
    quads.push({...picture(pos,r,u,n,w,h,[ax+l,ay+t,ax+a,ay+b],2),
      detail:true, both:false});
  }
  function block(x,y,z,w,h,d,l,t,r,b,frontTop=t) {
    face(move(x,y,z+d),right,up,normal,w,h+(t-frontTop)/16,l,frontTop,r,b);
    face(move(x,y,z),reverse(right),up,reverse(normal),w,h,l,t,r,b);
    face(move(x+w/2,y,z+d/2),reverse(normal),up,right,d,h,r-3,t,r,b);
    face(move(x-w/2,y,z+d/2),normal,up,reverse(right),d,h,l,t,l+3,b);
    face(move(x,y+h,z+d),right,reverse(normal),up,w,d,l,t,r,t+2);
    face(move(x,y,z),right,normal,reverse(up),w,d,l,b-2,r,b);
  }
  block(0,0,0,2,3.75,.15,0,4,32,64,0);
  block(-.78,1.375,.15,.1875,.3125,.14,2,37,5,42);
  return true;
}

// The clock flights use a three-stripe A5 painting for two actual steps.
// Only split a complete north-rising 1:1 ramp after the voxel columns have
// been resolved. Keep the bronze first riser supplied by the local passes.
export function clockTreads(grid, sheet, quads, picture, prepare, solid) {
  if (sheet!=='TileA5_interior' || grid.map.tileset_id!==85 ||
      ![157,160].includes(grid.map.__id)) return 0;
  const rows=new Map();
  for (const q of quads) {
    if (!q.ramp || q.used || q.detail || q.atlas!==0 || !q.solid || !q.c.every(Number.isInteger)) continue;
    const [x,y,z]=q.c;
    if (x%2!==1 || z%2!==1 || x>=2*grid.w || z>=2*grid.h) continue;
    const i=(x-1)/2, j=(z-1)/2, tile=grid.tile(i,j,0);
    if (!grid.anyPassable(i,j) || (grid.map.__id===160 ? tile!==1612 : tile<1621 || tile>1623)) continue;
    if (!q.p.every(([a,b,c],k)=>a===x+(k<2 ? -1 : 1) &&
        b===y+(k===0 || k===3 ? 1 : -1) && c===z+y-b)) continue;
    if (![x-1,x].every(a=>solid(a,y,z-1) && !solid(a,y+1,z-1) &&
        solid(a,y-1,z) && !solid(a,y,z))) continue;
    const key=q.c.join();
    rows.set(key,rows.has(key) ? null : q);
  }
  let count=0;
  for (const q of rows.values()) {
    if (!q) continue;
    const [x,y,z]=q.c;
    const below=rows.get([x,y-2,z+2].join());
    if (!below && !rows.get([x,y+2,z-2].join())) continue;
    const face=(base,up,n,t,b)=>quads.push(prepare({
      ...picture(base,[1,0,0],up,n,2,1,sample(q,0,t,32,b),0),
      detail:true, decal:true, both:false, lampGain:1,
    }));
    face([x,y+1,z],[0,0,-1],[0,1,0],0,7);
    face([x,y,z],[0,1,0],[0,0,1],6,11);
    face([x,y,z+1],[0,0,-1],[0,1,0],11,18);
    if (below) face([x,y-1,z+1],[0,1,0],[0,0,1],17,22);
    q.used=true;
    count++;
  }
  return count;
}

// Two static place settings in Dorothy's dining room. Their 64-pixel frames
// include the table height as transparent padding. Stand the two vessels on
// the actual counter, sampling their own portions of the original event atlas.
export function tableware(grid, settings, quads, picture, prepare, solid) {
  if (!settings.length || grid.map.__id!==21) return 0;
  let count=0;
  const {turned}=workshop(quads,picture,q=>prepare({...q,atlas:2,lampGain:0}));
  for (const {frame,first} of settings) {
    const {ev,g,info,ax,ay}=frame;
    const tile=ev.id===4 && ev.x===9 ? 3552 : ev.id===5 && ev.x===13 ? 3560 : null;
    if (!tile || ev.y!==20 || grid.tile(ev.x,ev.y,1)!==tile ||
        g.character_name!=='!Other3' || g.character_index!==1 || g.direction!==2 ||
        info.fw!==32 || info.fh!==64) continue;
    const x=ev.x*2+1, z=ev.y*2+1;
    const pair=[quads[first],quads[first+1]];
    if (pair.some(q=>!q || q.used || q.atlas!==2 || q.c[0]!==x || q.c[2]!==z ||
        Math.abs(q.c[1]-3.02)>.001)) continue;
    if (![x-1,x].every(i=>[z-1,z].every(j=>solid(i,0,j) && !solid(i,1,j) && !solid(i,2,j)))) continue;
    const tex=(l,t,r,b)=>[ax+l,ay+t,ax+r,ay+b];
    const red=tex(9,39,14,44), gold=tex(10,22,13,25);
    turned(x-.28,z,1,.18,[
      [1.10,.22,red],[1.84,.22,tex(8,30,15,43)],[2.02,.087,tex(9,29,14,32)],
      [2.28,.087,tex(10,25,13,29)],[2.4,.1,gold]
    ],gold);
    const rim=tex(19,35,23,36), stem=tex(20,41,22,43);
    turned(x+.32,z+.11,1,.18,[
      [1.07,.055,tex(18,43,24,45)],[1.31,.04,stem],
      [1.49,.18,tex(19,38,23,41)],[1.65,.18,tex(18,36,24,39)],[1.69,.19,rim]
    ],tex(19,36,23,38));
    for (const q of pair) q.used=true;
    count++;
  }
  return count;
}
