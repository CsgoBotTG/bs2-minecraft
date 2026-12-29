import { sample, workshop } from './workshop.mjs';

// Each column is listed from the ground up. Match the source tileset as well
// as every piece of both views: a different sheet often reuses the same ids.
// A sheet can occupy any B–E slot. Keep the existing rules restricted to their
// original slots, and use sheet-local indices for the additional families.
const props = new Map([
  ['VXTileB',new Map([
    [34, [[34], fern]],
    [42, [[42], stump]],
    [46, [[46,38],[47,39], oak]],
    [51, [[51], shrub]],
    [52, [[52], shrub]],
    [58, [[58,50], cypress]],
    [61, [[61,53], fir]],
    [64, [[64,56],[65,57], snag]],
    [100, [[100,92,84], streetLight]],
    [151, [[151,143,135], pottery]],
  ])],
  ['VXTileD',new Map([[127, [[127], statuette]]])],
  ['VXTileE',new Map([[27, [[27,19], crystals]], [28, [[28], remains]]])],
  ['ビリングズゲート',new Map([
    [14, [[14], fishBasket]],
    [158, [[158], cask]],
    [167, [[167], catchBarrel]],
  ])],
  ['FW_Horror_Tile-C',new Map([[207, [[207], blade]], [244, [[244], doll]]])],
  ['名無しの森 (3)',new Map([[70, [[70,62], sunflower]]])],
  ['do8',new Map([[195, [[195], mushrooms]]])],
  ['名無しの森',new Map([[213, [[213], rafflesia]]])],
]);

// Run after terrain and faces. A decal already taken by regional art, a piece
// used on a block, a floating crown or a gap under one quarter rejects the set.
export function standingProps(grid, sheets, quads, picture, prepare, solid) {
  const families = [5,6,7,8].map(slot => props.get(sheets[slot]));
  const clouds=sheets[5]==='World_B';
  if (!clouds && !families.some(Boolean)) return 0;
  const byPosition = new Map(), removed = new Set(), added = [];
  // !Flame[6] is also the examine target. A closed barrel at the same
  // pivot can swallow every frame. Include pages revealed later, keeping
  // the low bone piles and open fronds around the sparkle.
  const markers = new Set();
  for (const event of grid.map?.events?.values() ?? []) {
    if (event.pages.some(({graphic:g})=>g.character_name==='!Flame' && g.character_index===6))
      markers.add(event.x+grid.w*event.y);
  }
  const shop = workshop(added,picture,prepare);
  shop.rings = ringBuilder(added,prepare);
  for (const q of quads) {
    if (!q.standee || q.atlas || !q.both ||
        q.ss !== 4 || q.tt !== 4 || !(q.n[0] === 1 || q.n[2] === 1)) continue;
    const key = [q.n[0],...q.c].join();
    byPosition.set(key,byPosition.has(key) || q.used || q.detail || q.decal ? null : q);
  }
  let count = 0;
  for (const front of byPosition.values()) {
    if (!front || front.n[2] !== 1) continue;
    const [X,Y,Z] = front.c, x=(X-1)/2, z=(Z-1)/2;
    if (!Number.isInteger(x) || !Number.isInteger(z) || x<0 || z<0 || x>=grid.w || z>=grid.h) continue;
    const id=grid.tile(x,z,2), slot=id>>8, offset=slot*256;
    if (clouds && id===246 && cloudBank(grid,byPosition,removed,added,prepare,X,Y,Z,solid)) {
      count++;
      continue;
    }
    const shape=families[slot]?.get(id-offset);
    if (!shape || (sheets[5+slot]==='VXTileB' && slot!==0) ||
        (sheets[5+slot]==='VXTileD' && slot!==2)) continue;
    // A blade set into the floor. The same picture appears on wall tiles.
    if (shape.at(-1)===blade && (grid.tile(x,z,0)!==1607 || grid.tile(x,z,1)!==0)) continue;
    const columns=shape.slice(0,-1), y=Math.round(Y-1);
    if (Math.abs(Y-1-y)>.26 || x+columns.length>grid.w ||
        columns.some((c,i) => grid.anyPassable(x+i,z) ||
          (shape.at(-1)!==remains && shape.at(-1)!==fern && markers.has(x+i+grid.w*z)) ||
          c.some((id,j) => z<j || grid.tile(x+i,z-j,2)!==offset+id))) continue;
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
    // Never detach a row of a taller standee. Reject adjacent rows
    // even if their own pair is ambiguous.
    if (columns.some((c,i) => [-1,c.length].some(j =>
        byPosition.has([0,X+2*i,Y+2*j,Z].join())))) continue;
    for (const q of pairs.flat()) removed.add(q);
    shape.at(-1)(shop,middle,y,Z,(i,...crop) => sample(pairs[i][0],...crop),x*17+z*31);
    count++;
  }
  for (const q of removed) q.used=true;
  for (const q of added) quads.push(q);
  return count;
}

// Some walkable 2×2 cloud banks over water are split into two separate
// billboards: the eastern half is one tile higher AND one row farther south.
// Reunite only this exact layout. Never consume a merged or taller stack.
function cloudBank(grid,byPosition,removed,added,prepare,X,Y,Z,solid) {
  const x=(X-1)/2,z=(Z-1)/2;
  if (x+1>=grid.w || z<1 || z+1>=grid.h || !Number.isInteger(Y)) return false;
  const tiles=[];
  for (const i of [0,1]) {
    const a=X+2*i, b=Z+2*i, h=Y+2*i;
    if (byPosition.has([0,a,h-2,b].join()) || byPosition.has([0,a,h+4,b].join())) return false;
    for (const j of [0,1]) {
      if (!grid.anyPassable(x+i,z-j) || grid.tile(x+i,z-j,0)!==2048 ||
          grid.tile(x+i,z-j,1)!==2096 || grid.tile(x+i,z-j,2)!==246+i-8*j) return false;
      const front=byPosition.get([0,a,h+2*j,b].join()),side=byPosition.get([1,a,h+2*j,b].join());
      if (!front || !side || removed.has(front) || removed.has(side) ||
          front.uv.some(([u,v],k)=>side.uv[k][0]!==u || side.uv[k][1]!==v)) return false;
      tiles.push([front,side]);
    }
  }
  for (let a=X-1;a<=X+2;a++) for (let b=Z-1;b<=Z+2;b++)
    for (let y=Y+1;y<=Y+4;y++) if (solid(a,y,b)) return false;

  // Share the four original UV quadrants across the upper and lower folds.
  // Leave headroom under the lowest fold. All eight faces stay inside the
  // combined height range and footprint of the source pair of stacks.
  const seed=x*17+z*31, height=Y+2.55+(seed%7)*.14;
  for (const sign of [-1,1]) {
    const point=(u,v)=>[X+1+1.98*u,height+sign*(1-Math.max(Math.abs(u),Math.abs(v)))*1.03,
      Z+1+1.76*v];
    for (const i of [0,1]) for (const j of [0,1]) {
      const [front,side]=tiles[2*i+j];
      const p=[point(i-1,-j),point(i-1,1-j),point(i,1-j),point(i,-j)];
      const uv=front.uv.slice();
      if (sign<0) { p.reverse(); uv.reverse(); }
      // Both triangles must include the raised centre. Put it on the
      // 0–2 diagonal, otherwise top and bottom share a flat triangle.
      if (p[1][1]!==height || p[3][1]!==height) {
        p.push(p.shift());
        uv.push(uv.shift());
      }
      const n=[(i-.5)*.57,sign,(.5-j)*.64];
      added.push(prepare({p,n,uv,atlas:0,solid:false,both:false,detail:true,decal:true}));
      removed.add(front);
      removed.add(side);
    }
  }
  return true;
}

// Low-sided, tapered sections. Successive rings may drift off axis. Keeping
// the same aspect ratio and phase makes every side a planar trapezoid.
function ringBuilder(quads,prepare) {
  function panel(p,[u,v,r,b]) {
    const [a,d,c]=p;
    const [ax,ay,az]=d.map((n,i)=>n-a[i]), [bx,by,bz]=c.map((n,i)=>n-d[i]);
    const n=[ay*bz-az*by,az*bx-ax*bz,ax*by-ay*bx];
    quads.push(prepare({p,n,uv:[[u,v],[u,b],[r,b],[r,v]],atlas:0,
      solid:false,both:false,detail:true,decal:true,lampGain:1}));
  }
  return (x,y,z,sides,aspect,radius,bands,cap,phase=0) => {
    const ring=(h,r,dx=0,dz=0)=>Array.from({length:sides},(_,i)=>{
      const a=phase+i*2*Math.PI/sides;
      return [x+dx+r*Math.sin(a),y+h,z+dz+r*aspect*Math.cos(a)];
    });
    let bottom=ring(0,radius);
    for (const [h,r,tex,dx,dz] of bands) {
      const top=ring(h,r,dx,dz);
      for (let i=0;i<sides;i++) {
        const j=(i+1)%sides;
        panel([top[i],bottom[i],bottom[j],top[j]],tex);
      }
      bottom=top;
    }
    for (let i=1;i<sides-2;i+=2)
      panel([bottom[0],bottom[i],bottom[i+1],bottom[i+2]],cap);
  };
}

function crystals({rings},x,y,z,tex,seed) {
  const shaft=tex(1,10,16,21,31), tip=tex(1,12,10,18,16);
  const a=seed*.61, lean=.12*Math.sin(a);
  rings(x,y,z,6,1,.43,[[2.91,.46,shaft,lean],[3.86,.025,tip,lean*2]],tip,a);
  // Two smaller points break from the foot in different directions.
  for (const sign of [-1,1]) {
    const dx=sign*Math.cos(a), dz=sign*Math.sin(a), h=1.28+sign*.32;
    rings(x+.23*dx,y,z+.23*dz,4,1,.36,[
      [h*.68,.23,tex(0,10,2,20,13),dx*.33,dz*.33],
      [h,.025,tip,dx*.69,dz*.69]],tip,a);
  }
}

function remains({rings,cutout},x,y,z,tex,seed) {
  // The drawing already shows the ribs in perspective. Fold the two
  // slopes over a low ridge and raise the cranium at the near end.
  const a=seed*.37, dx=Math.sin(a), dz=Math.cos(a);
  for (const sign of [-1,1]) {
    const edge=sign<0 ? -.67 : 0;
    const uv=sign>0 ? tex(0,16,0,32,32) : tex(0,0,0,16,32);
    const mid=edge+.335;
    cutout([x+mid*dz+.69*dx,y+.17,z-mid*dx+.69*dz],[dz*.67,-sign*.3,-dx*.67],
      [-dx,0,-dz],[sign*.3*dz,.67,-sign*.3*dx],1,1.38,uv);
  }
  const bone=tex(0,18,19,23,22);
  rings(x+.55*dx+.23*dz,y,z+.55*dz-.23*dx,6,.94,.18,
    [[.32,.32,tex(0,17,21,25,26)],[.55,.18,bone]],bone,a);
}

function oak({rings},x,y,z,tex,seed) {
  const bark=tex(0,28,24,32,29),leaf=tex(1,18,12,31,24);
  const lean=(seed%7-3)*.07;
  rings(x,y,z,6,1,.49,[[.41,.25,bark],[1.68,.22,bark,lean]],bark);
  rings(x+lean,y+.78,z,8,.53,.42,[
    [.65,1.58,tex(2,2,2,19,11)], [1.51,1.77,tex(0,4,1,29,15)],
    [2.47,1.16,tex(3,1,13,16,27),-lean],[3.15,.37,leaf,-lean*2]],leaf);
}

function fir({rings},x,y,z,tex,seed) {
  const bark=tex(0,14,23,18,28),tip=tex(1,12,3,21,11);
  rings(x,y,z,6,1,.27,[[1.03,.15,bark]],bark);
  rings(x,y+.62,z,6,1,.18,[
    [.49,.97,tex(0,6,11,26,17)],[1.46,.86,tex(0,3,1,26,12)],
    [2.36,.63,tex(1,6,11,25,27)],[3.31,.1,tip]],tip,seed);
}

function rafflesia({rings},x,y,z,tex,seed) {
  // Five spotted lobes meet at a raised golden centre. Each leans
  // out from the foot, leaving the notches between neighbouring tips.
  const vein=tex(0,8,17,14,24), pollen=tex(0,13,12,19,16);
  for (let i=0;i<5;i++) {
    const a=seed*.61+i*Math.PI*2/5, dx=Math.sin(a), dz=Math.cos(a);
    const skin=i%2 ? tex(0,3,9,10,16) : tex(0,21,16,28,23);
    const h=.68+.12*Math.cos(2*a);
    rings(x+.34*dx,y,z+.34*dz,4,1,.21,[
      [h*.64,.435,vein,.15*dx,.15*dz],
      [h,.295,skin,.19*dx,.19*dz]],skin,a+Math.PI/4);
  }
  rings(x,y,z,4,1,.36,[[.92,.235,pollen]],pollen,Math.PI/4);
}

function mushrooms({rings},x,y,z,tex,seed) {
  const stem=tex(0,10,20,16,24),cap=tex(0,8,7,18,14);
  for (const s of [-1,1]) {
    const h=.63+s*.21+(seed%5)*.05, a=seed+s*1.41;
    const dx=.43*Math.cos(a),dz=.43*Math.sin(a);
    rings(x+dx,y,z+dz,s>0 ? 6 : 4,1,.16,[
      [h,.12,stem],[h+.1,.46,tex(0,8,15,20,19)],[h+.43,.23,cap]],cap,a);
  }
}

function sunflower({post,cutout},x,y,z,tex,seed) {
  const stalk=tex(0,13,16,16,26);
  post(x,z,y,y+3.19,.15,.15,stalk);
  const a=seed*.61;
  // Front and reverse of each inclined blade share one footprint. Flip
  // the reverse U to preserve the outline, including the split leaves.
  const blade=(h,angle,width,height,lean,[l,t,r,b])=>{
    const dx=Math.sin(angle), dz=Math.cos(angle);
    for (const sign of [-1,1])
      cutout([x,y+h,z],[sign*dz,0,-sign*dx],[lean*dx,1,lean*dz],
        [sign*dx,-sign*lean,sign*dz],width,height,sign>0 ? [l,t,r,b] : [r,t,l,b]);
  };
  for (let i=0;i<3;i++) blade(.49+i*.49,a+i*2.1,1.25,1.04,.59,tex(0,0,9,24,23));
  blade(1.95,a,1.91,1.99,-.11,tex(1));
}

function streetLight({post,face},x,y,z,tex) {
  const base=tex(0,6,23,26,30),iron=tex(1,13,6,19,30),rim=tex(2,9,14,22,17);
  post(x,z,y,y+.39,1.23,1.23,base);
  post(x,z,y+.39,y+1.07,.59,.59,tex(0,12,11,20,16));
  post(x,z,y+1.07,y+4.41,.34,.34,iron);
  post(x,z,y+4.41,y+4.59,.78,.78,rim);
  for (const s of [-1,1]) {
    face([x,y+4.59,z+s*.34],[s,0,0],[0,1,0],[0,0,s],.68,.57,tex(2,8,17,24,23));
    face([x+s*.34,y+4.59,z],[0,0,-s],[0,1,0],[s,0,0],.68,.57,tex(2,8,17,24,23));
  }
  post(x,z,y+5.16,y+5.39,.94,.94,rim);
  post(x,z,y+5.39,y+5.6,.59,.59,tex(2,10,8,21,13));
  post(x,z,y+5.6,y+5.78,.22,.22,iron);
}

function cask({rings},x,y,z,tex) {
  const hoop=tex(0,9,24,23,26),wood=tex(0,6,16,25,24);
  rings(x,y,z,6,1,.63,[[.16,.71,hoop],[.84,.85,wood],
    [1.43,.68,wood],[1.56,.69,hoop]],tex(0,9,6,22,12));
}

function catchBarrel(shop,x,y,z,tex) {
  cask(shop,x,y,z,tex);
  const catchTop=tex(0,7,3,24,11);
  shop.rings(x,y+1.56,z,6,1,.59,[[.25,.33,catchTop]],catchTop);
}

function fishBasket({rings},x,y,z,tex) {
  rings(x,y,z,8,.79,.69,[[.77,.91,tex(0,6,21,25,27)],
    [.88,.95,tex(0,6,18,24,21)]],tex(0,6,8,26,17));
}

function blade({rings,beam,cutout},x,y,z,tex,seed) {
  // A short narrow point, a thicker crossguard and the grip share
  // a tilted axis. Only the drops from the source lie on the floor.
  const sign=seed%2 ? 1 : -1;
  const steel=tex(0,13,13,17,16), grip=tex(0,18,10,21,13);
  cutout([x-.08,y+.016,z+.36],[1,0,0],[0,0,-1],[0,1,0],.83,.56,tex(0,5,18,17,26));
  rings(x-.32*sign,y,z,4,.43,.062,[
    [.25,.15,tex(0,11,17,15,19),.16*sign],[.46,.17,steel,.31*sign]],steel,Math.PI/2);
  beam([x-.29,y+.46+sign*.18,z],[x+.29,y+.46-sign*.18,z],.085,.15,steel);
  beam([x,y+.46,z],[x+.31*sign,y+.92,z],.142,.14,grip);
}

function doll({rings,cutout},x,y,z,tex) {
  const cloth=tex(0,11,19,21,26),hair=tex(0,12,4,19,8);
  rings(x,y,z,4,.78,.54,[[.21,.61,cloth],[.83,.29,tex(0,12,13,19,20)],
    [1.14,.33,cloth],[1.48,.36,hair],[1.72,.19,hair]],hair);
  cutout([x,y+.03,z+.43],[1,0,0],[0,1,-.085],[0,.085,1],1.28,1.74,tex(0,6,1,26,29));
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
