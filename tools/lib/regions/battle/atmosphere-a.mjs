import { workshop, sample } from '../../workshop.mjs';
import { wood } from '../tide/wood.mjs';

// A cell fingerprint followed by three static surfaces, in local block
// coordinates: structure, cladding and lights. Do not assume atlas slots.
// On the flooded floor of 207 all three come from the perimeter walls.
const rooms = new Map([
  [203, [[23,13,3200],[1,0,1],[1,0,1],[1,0,1]]],
  [207, [[19,10,2048],[4,3,7],[39,1,4],[3,12,11]]],
  [208, [[5,12,1540],[51,12,15],[27,12,15],[35,0,29]]],
  [209, [[22,8,1590],[3,10,3],[29,1,38],[17,10,29]]],
  [210, [[26,21,1589],[12,11,27],[12,9,27],[6,9,27]]],
  [211, [[23,5,3604],[1,4,27],[3,4,7],[35,4,69]]],
  [212, [[45,28,3248],[1,4,1],[7,0,11],[95,4,63]]],
  [213, [[22,27,1556],[10,3,9],[35,4,25],[33,0,13]]],
  [214, [[12,52,2864],[23,8,1],[22,3,45],[25,0,9]]],
  [216, [[18,14,3632],[9,0,15],[9,1,25],[3,4,37]]],
  [217, [[11,13,1569],[1,4,3],[13,4,59],[62,9,35]]],
  [218, [[17,20,1587],[35,0,33],[1,12,1],[35,0,33]]],
  [219, [[27,25,1555],[47,0,9],[1,8,1],[19,0,21]]],
  [220, [[15,15,2940],[49,6,5],[23,0,13],[49,6,3]]],
  [221, [[4,17,3728],[23,12,5],[23,6,41],[14,3,9]]],
  [222, [[6,25,2048],[15,1,6],[17,0,9],[23,1,40]]],
  [223, [[29,4,1597],[3,8,5],[5,0,9],[49,0,9]]],
  [224, [[9,33,1553],[19,3,18],[11,8,83],[13,0,17]]],
  [225, [[11,31,2528],[19,4,3],[27,4,1],[16,3,3]]],
  [226, [[34,41,1587],[25,8,1],[13,0,19],[65,8,75]]],
  [227, [[27,12,0],[7,5,34],[3,10,3],[3,3,34]]],
  [228, [[29,6,1537],[21,0,27],[13,1,4],[11,-1,10]]],
  [229, [[24,14,1543],[21,1,3],[6,3,7],[21,-1,10]]],
]);

// The small sources are emissive faces, not collision blocks. All suspended
// members are built above the actors, with lower roots only on closed cells.
function fittings(quads, picture, prepare, anchors) {
  const shade = q => {
    const width = q.uv[2][0]-q.uv[0][0];
    if (q.lit) q.lampGain=2.25;
    else if (width===24) q.lampGain*=.73;
    return prepare(q);
  };
  const {post,beam,turned,face,paint} = workshop(quads,picture,shade);
  const {limb,crown} = wood(quads,shade);
  const [frame,skin,glass]=anchors.map((p,i)=>paint(...p,4+i*2,4+i*2,28-i*2,28-i*2));
  if (!frame || !skin || !glass) return;
  const rope = (points,r=.07,mat=frame) => limb(points.map(p=>[...p,r]),mat);
  function drop(x,y,z,len,r=.28) {
    const top=y-len;
    post(x,z,top,y,r*.19,r*.19,frame);
    turned(x,z,top-r*.28,r*1.19,[[top,.57*r,skin]],frame);
    for (const s of [-1,1]) {
      face([x,top-r*2,z+s*r],[s,0,0],[0,1,0],[0,0,s],2*r,r*1.75,glass,true);
      face([x+s*r,top-r*2,z],[0,0,-s],[0,1,0],[s,0,0],2*r,r*1.75,glass,true);
    }
    turned(x,z,top-r*2.67,.12*r,[[top-r*2,1.32*r,frame]],skin);
  }
  // Build a transverse section in either orientation. The outer springs
  // bury into the existing walls and never project down over the path.
  function vault(x,z,half,base,rise,across=false,trim=true) {
    const at=(u,h,d=0)=>across?[x+d,base+h,z+u]:[x+u,base+h,z+d];
    for (const s of [-1,1]) {
      const end=half*s;
      const points=[[end,0],[end*.81,rise*.54],[end*.4,rise*.89],[0,rise]];
      rope(points.map(([u,v])=>at(u,v)),.39,frame);
      if (trim) for (const d of [-.28,.28])
        rope(points.map(([u,v])=>at(u,v,d)),.092,glass);
      const [X,,Z]=at(end*.95,0);
      post(X,Z,base-.28,base+.28,.85,.85,skin);
    }
    post(x,z,base+rise-.47,base+rise+.32,.68,.72,skin);
  }
  function wheel(x,y,z,r,spokes,across=false) {
    const at=(u,v)=>across?[x,y+v,z+u]:[x+u,y+v,z];
    const rim=[];
    for (let i=0;i<=spokes*2;i++) {
      const a=i*Math.PI/spokes, u=Math.sin(a)*r, v=Math.cos(a)*r;
      rim.push(at(u,v));
      if (i%2===0 && i<2*spokes) {
        rope([at(0,0),at(u,v)],.045*r,skin);
        rope([at(u*.89,v*.89),at(u*1.13,v*1.13)],.115*r,frame);
      }
    }
    rope(rim,.09*r,frame);
    post(x,z,y-r*.15,y+r*.15,r*.32,r*.32,glass);
  }
  // Pleated panels behind the beds are viewed from inside the square. The
  // facing coordinates also work on the transverse walls of the basin.
  function bay(x,z,nx,nz) {
    const at=(u,y,d=0)=>[x+nz*u+nx*d,y,z-nx*u+nz*d];
    function panel(points,[l,t,r,b],gain=1,lit=false) {
      const p=points.map(a=>at(...a));
      const dx=p[2][0]-p[1][0], dz=p[2][2]-p[1][2], len=Math.hypot(dx,dz);
      quads.push(prepare({p,n:[-dz/len,0,dx/len],uv:[[l,t],[l,b],[r,b],[r,t]],
        atlas:0,solid:false,both:false,detail:true,decal:true,lampGain:gain,lit}));
    }
    return {at,panel};
  }
  return {bay,post,beam,turned,face,limb,crown,frame,skin,glass,rope,drop,vault,wheel};
}

// Tangled mistletoe over the dormitory. The headboards at the very edge
// of the lawn carry the uprights; the open centre stays visible from above.
function dreams({post,rope,drop,frame,skin,glass,beam,bay,turned},quads) {
  for (const [z,low] of [[9,7],[23,9],[37,7],[53,8]]) {
    for (const x of [1,59]) {
      post(x,z,.04,13,.36,.36,frame);
      post(x,z,12.3,12.75,.65,.65,glass);
    }
    const arc=[[1,12,z],[12,low+2,z],[23,low+.38,z],[30,low,z],[37,low+.38,z],[48,low+2,z],[59,12,z]];
    rope(arc,.094,skin);
    for (const [x,y] of arc.slice(1,-1)) {
      const len=x===30 ? 1.62 : .87;
      drop(x,y,z,len,.24);
      for (const s of [-1,1]) {
        beam([x,y-len-.33,z],[x+s*.71,y-len+.07,z],.18,.1,glass);
        beam([x,y-len-.33,z],[x+s*.52,y-len-.94,z],.13,.12,skin);
      }
    }
  }
  const bed=quads.find(q=>!q.solid && !q.detail && q.atlas===0 && q.n[1]===1 &&
    q.c[0]===9 && q.c[2]===23 && Math.abs(q.c[1]-.9)<.01);
  if (!bed) return;
  const velvet=sample(bed,3,4,28,12), lace=sample(bed,6,14,26,26);
  // Draw the fabric back at waist height. The front folds hang clear of
  // the recessed glass. Close alternate bays with a deeper scalloped pelmet.
  for (const [nx,nz] of [[1,0],[-1,0],[0,1],[0,-1]]) {
    for (const u of [-24,-12,0,12,24]) {
      const {at,panel}=bay(30-nx*29.89+nz*u,30-nz*29.89-nx*u,nx,nz);
      const h=u===0 ? 16 : Math.abs(u)===12 ? 11.5 : 13.7;
      const rise=h-4.6;
      panel([[-5.96,h],[-5.96,0],[5.96,0],[5.96,h]],velvet,.26);
      for (const s of [-1,1]) {
        // Two pieces of leaded glass meet at a tall central mullion.
        const edge=3.03*s, mid=1.97*s;
        const ordered=pts=>s===1 ? pts : pts.reverse();
        panel(ordered([[0,h-.71,.051],[0,2.02,.051],[mid,2.02,.051],[mid,h-2.45,.051]]),lace,.52);
        panel(ordered([[mid,h-2.45,.051],[mid,2.02,.051],[edge,2.02,.051],[edge,rise,.051]]),lace,.36);
        rope([at(edge,2,.26),at(edge,rise,.26),at(mid,h-2.45,.26),at(0,h-.71,.26)],.19,velvet);
        rope([at(mid,2,.14),at(mid,rise-.75,.14),at(0,h-2.4,.14)],.085,velvet);
        for (let i=0;i<8;i++) {
          const fold=k=>[s*(3.11+.36*k),2.32+.46*(k%2)];
          const [a,d]=fold(i), [b,e]=fold(i+1);
          const tie=v=>s*4.06+v*.32;
          const top=v=>s*.5+v*.83;
          const gain=[.47,.24,.56,.32][i%4];
          panel(ordered([[top(a),h+1.26,d*.53],[tie(a),4.5,d*.24],
            [tie(b),4.5,e*.24],[top(b),h+1.26,e*.53]]),velvet,gain);
          panel(ordered([[tie(a),4.5,d*.24],[a,.01,d*.29],
            [b,.01,e*.29],[tie(b),4.5,e*.24]]),velvet,gain+.07);
        }
        beam(at(4.96*s,4.34,.84),at(5.98*s,4.54,.84),.19,.19,lace);
        rope([at(.06*s,h+.52,1.32),at(1.45*s,h-.17,1.64),
          at(3.36*s,h-.45,1.84),at(5.4*s,h+.61,1.68)],.12,lace);
      }
      for (const v of [2,rise]) beam(at(-3.44,v,.23),at(3.44,v,.23),.24,.32,velvet);
      beam(at(0,1.97,.21),at(0,h-.65,.21),.22,.28,velvet);
      const [x,,z]=at(0,h+1.1,.97);
      turned(x,z,h-.11,.78,[[h+1.69,.51,velvet],[h+4.6,.05,lace]],velvet);
      drop(x,h+.01,z,2.63,.35);
    }
  }
}

// Moon suspended above the flooded room. Two cranes are seated in the
// outer walls, and the smaller crescent marks the far end of the basin.
function tide({bay,post,rope,turned,drop,frame,skin,glass,beam,limb,face}) {
  // The flooded switch was lost against the featureless north bank.
  // Mount a tide gauge on the wall behind it. The two sides have
  // different water marks, clear of the event even from the east.
  for (const s of [-1,1]) {
    const x=11+s*1.95;
    post(x,4.04,.02,5.48,.46,.39,skin);
    post(x,4.18,.19,.57,.72,.48,frame);
    beam([x,4.64,4.11],[11,6.14,4.11],.27,.41,skin);
    for (let i=0;i<6;i++) {
      const w=i%3===0 ? .42 : .22;
      face([x,1+i*.58+(s>0?.29:0),4.245],[1,0,0],[0,1,0],[0,0,1],w,.095,glass,true);
    }
    beam([x,4.62,4.12],[x,4.62,4.94],.16,.19,frame);
    drop(x,4.62,4.88,.65,.31);
  }
  beam([8.78,4.33,4.11],[13.22,4.33,4.11],.22,.38,frame);
  post(11,4.11,4.31,6.24,.22,.33,glass);

  // The long black embankments carry a second, lateral rhythm. White ribs
  // dip towards the water like the tails of the floating clouds. Use the
  // dark joints between the sails to connect the two overhead cranes.
  for (const nx of [-1,1]) {
    const x=40-36*nx;
    for (const [i,z] of [9,19,29,39,49,59,69].entries()) {
      const {at,panel}=bay(x,z,nx,0);
      const high=i%2===1 ? 16.6 : 13.8;
      panel([[-4.86,11.9,.06],[-4.86,1.7,.06],[4.86,1.7,.06],[4.86,11.9,.06]],skin,.31);
      for (const s of [-1,1]) {
        const p=[[.22*s,high,.38],[2.46*s,high-2,.38],[4.19*s,8.57,.38],[4.54*s,3.54,.38]];
        const root=[s*3.82,2.16,.23];
        for (let j=0;j<3;j++) {
          const low=k=>[root[0]*k/3,root[1]+.72*(3-k),root[2]];
          const strip=[p[j],low(j),low(j+1),p[j+1]];
          panel(s===1 ? strip : strip.reverse(),glass,[.31,.54,.85][j]);
        }
        rope([...p.map(a=>at(...a)),at(s*3.35,1.68,.3)],.33,skin);
        rope([at(s*.22,high,.63),at(s*.16,4.3,.48),at(s*1.91,3.12,.51)],.11,glass);
      }
      beam(at(-4.9,1.14,.13),at(4.9,1.14,.13),.51,.42,skin);
      const [u,,v]=at(0,high,.77);
      drop(u,high-.55,v,high*.38,.52);
      post(x,z,high-.92,high+.67,1.28,1.02,skin);
      turned(x,z,high+.56,.8,[[high+3.65,.07,glass]],skin);
    }
  }

  for (const [z,x,r,h] of [[36,41,3.85,9.76],[59,30,2.55,9]]) {
    for (const [edge,s] of [[3,1],[77,-1]]) {
      const knee=edge+9*s;
      post(edge,z,11.9,19,.82,.82,frame);
      turned(edge,z,18.7,1.1,[[19,.97,skin],[22,.09,glass]],skin);
      beam([edge,15,z],[knee,17,z],.64,.77,skin);
      beam([edge+s,9,z],[knee,17,z],.5,.6,frame);
      rope([[edge,18.8,z],[knee,17,z],[x,h+r,z]],.16);
      const mid=(knee+x)/2;
      rope([[knee,17,z],[mid,11.9,z],[x,h+r,z]],.086,skin);
      drop(mid,11.9,z,1.62,.48);
      for (let j=1;j<5;j++) {
        const t=j*.2;
        drop(knee*(1-t)+mid*t,17-5.1*t,z,.4+j*.34,.24);
      }
    }
    const arc=[];
    for (let i=0;i<=28;i++) {
      const a=Math.PI*2*i/28;
      arc.push([x+r*Math.sin(a),h+r*Math.cos(a),z,.17]);
    }
    rope(arc.map(p=>p.slice(0,3)),.16,skin);
    for (let i=0;i<20;i++) {
      const a=(i+.5)*Math.PI/10;
      const p=[x+r*Math.sin(a),h+r*Math.cos(a),z];
      beam(p,[x+1.14*r*Math.sin(a),h+1.14*r*Math.cos(a),z],.13,.12,glass);
    }
    // A separate curved, tapered silver sliver inside the dark ring.
    const crescent=arc.slice(4,24).map(([X,Y,Z],i)=>
      [x+.71*(X-x),h+.71*(Y-h),Z,.045+Math.sin(i*Math.PI/19)*r*.205]);
    limb(crescent,glass,6,1.27);
    drop(x,h+r,z,r*.93,r*.16);
  }
}

// The red reading gallery is a loop. On the long northern aisle alternate
// hanging lights with open bays, then follow the side aisles to the south.
function library({vault,drop,post,beam,frame,skin,glass}) {
  // Centre the corner lanterns over the two bends, then carry an open
  // clerestory around the stacks into the low reading court.
  for (const x of [10,45]) {
    for (const s of [-1,1]) {
      beam([x,9.08,15],[x+s*5.08,7.15,15],.32,10.64,frame);
      beam([x+s*4.87,7.07,9.55],[x+s*4.87,7.07,20.57],.48,.43,skin);
      beam([x,9.03,15],[x+s*4.91,7.01,15],.49,.39,glass);
      beam([x+s*4.73,7,20.42],[x+s*4.73,3.68,20.42],.51,.59,frame);
    }
    drop(x,8.97,15,3.61,.59);
    for (const z of [23.9,x===10 ? 31 : 34.9]) {
      const r=x===10 ? 3.89 : 4.87;
      for (const s of [-1,1]) {
        const u=x+s*r;
        post(u,z,.07,4.92,.48,.49,frame);
        for (const h of [.18,3.93,4.67]) post(u,z,h,h+.18,.68,.68,skin);
        beam([u,4.74,z],[u-s*.93,5.07,z],.27,.31,skin);
        drop(u-s*.9,5.02,z,.77,.22);
      }
    }
  }
  for (const x of [13,20,27]) {
    vault(x,46,3.84,5.73,2.84,true);
    for (const s of [-1,1])
      beam([x,8.69,46],[x,6.15,46+4.03*s],6.98,.24,frame);
    drop(x,8.22,46,x===20 ? 3.02 : 1.92,.45);
  }
  for (const z of [41.96,50.04])
    beam([3.91,5.69,z],[34.23,5.69,z],.48,.58,skin);
  for (const [x,z] of [[10,42],[30.7,42],[10,50],[30.7,50]]) {
    post(x,z,5.49,9.16,.48,.53,frame);
    beam([x,9.02,z],[x,z===42 ? 10 : 9.8,46],.74,.53,skin);
  }
  for (const x of [17,23,29,35]) {
    vault(x,15,3.65,5.26,2.39,true);
    for (const z of [11.52,18.48]) {
      post(x,z,1.98,5.55,.55,.55,frame);
      for (const h of [3.95,4.85]) post(x,z,h,h+.16,.79,.79,glass);
      for (const dx of [-.3,.3]) post(x+dx,z,3.98,4.89,.09,.65,skin);
    }
    drop(x,7.45,15,x===29 ? 1.98 : 1.21,.37);
  }
  for (const s of [-1,1]) for (const x of [20,26,32]) {
    const z=15+1.53*s;
    // Pitched oak panels with a narrow open ridge along the reading aisle.
    beam([x,8.04,15+.25*s],[x,6.45,z+2.02*s],6.03,.18,frame);
  }
  for (const z of [11.52,18.48]) beam([16.62,5.69,z],[35.38,5.69,z],.3,.46,skin);
  for (const [x,z,w] of [[10,24,4.54],[10,31,4.54],[45,24,5.42],[45,34.9,5.4]]) {
    vault(x,z,w,4.22,2.96);
    drop(x,7.12,z,1.26,.29);
  }
}

// Boughs spring out of the clipped hedge tops. The two sides of each
// fork carry different weights so the foliage never makes a flat roof.
function grove(id,{bay,beam,limb,crown,drop,frame,skin,glass,rope}) {
  // Closed ends of the two hedge mazes. A serrated glasshouse roof shows
  // through the branches; each separate treasure lane ends at a flowering
  // fan of stems beneath it. Roots remain entirely within the hedge.
  function nursery(x,z,nx,nz,height,span) {
    const {at,panel}=bay(x,z,nx,nz);
    for (const sign of [-1,1]) {
      const w=span*sign, side=height*.74;
      const panels=[[0,height],[w*.46,height-.89],[w,side]];
      for (let i=0;i<2;i++) {
        const [a,b]=panels[i], [c,d]=panels[i+1];
        const strip=[[a,b],[a,3.96],[c,3.96],[c,d]];
        panel(sign===1 ? strip : strip.reverse(),glass,i ? .43 : .68);
        beam(at(a,b),at(c,d),.36,.38,frame);
        beam(at(c,3.87),at(c,d),.25,.26,frame);
      }
      beam(at(0,6.2,.19),at(w,6.2,.19),.31,.23,skin);
      beam(at(0,6.2,.15),at(w,side,.15),.17,.17,frame);
      const tip=at(w*.64,side+.28,.95);
      rope([at(w*.8,3.93,.68),at(w*.41,5.49,1.18),tip],.21,frame);
      crown(...tip,1.19,.81,.87,skin,.53*sign);
      crown(...at(w*.87,side-.36,1.14),.61,.7,.46,glass,-.41*sign);
    }
    beam(at(0,3.96),at(0,height+.8),.49,.53,frame);
    crown(...at(0,height+.9),1.16,1.37,.95,skin,.2);
    drop(...at(0,height-.46,.37),1.83,.43);
  }

  function tree(x,z,base,dx,dz,h,reach,lean) {
    const at=(u,y,v,r)=>[x+u*dx+v*dz,base+y,z+u*dz-v*dx,r];
    const root=at(0,-.24,0,.73), knee=at(.26,h*.4,lean*.35,.5);
    const crook=at(reach*.34,h*.82,lean,.33), end=at(reach,h,lean*.7,.1);
    limb([root,knee,crook,end],frame,6);
    const fork=at(-.78,h*.95,-lean*1.73,.15);
    limb([knee,at(-.55,h*.75,-lean,.25),fork],frame,4);
    const sprig=at(reach*.74,h-.89,lean+1.04,.09);
    limb([crook,sprig],frame);
    for (const [tip,w,y] of [[fork,1.69,1.22],[end,2.17,1.33],[sprig,1.21,.79]]) {
      crown(...tip.slice(0,3),w,y,w*.93,skin,lean*.37);
    }
    const bud=at(reach*.82,h-.14,lean*.88);
    drop(...bud.slice(0,3),1.63,.21);
    for (const s of [-1,1]) {
      const a=at(reach-.14,h-.37,s*.58+lean*.62,.075);
      limb([a,[a[0]+s*.36,a[1]-1.3,a[2]-.18,.05],
        [a[0]+s*.22,a[1]-2.19-.41*s,a[2]-.15,.025]],glass);
    }
  }
  if (id===211) {
    for (const x of [8,14,20,30,40,46,52])
      nursery(x,98.67,0,-1,x===30 ? 15.1 : x%4 ? 10.5 : 12.6,x===30 ? 6.99 : 2.99);
    for (const x of [3,57]) for (const z of [17,37,63,89])
      tree(x,z,4,x===3 ? 1 : -1,0,6.3,5.72,-.94);
    for (const [i,z] of [25,43,55,69,83].entries()) {
      for (const s of [-1,1]) tree(30+3*s,z+s,4,-s,0,3.38+.31*s,2.63,s*(i%2 ? 1 : -.74));
      rope([[27,6.2,z-1],[30,5.29,z],[33,6.2,z+1]],.082,skin);
      for (const s of [-1,1]) {
        const x=30+s*1.92;
        limb([[x+s*1.05,5.11,z+s,.21],[x,4.03,z+.35,.17],[x,2.73,z-.38,.12],
          [x,1.76,z+.2,.05]],frame,4);
        crown(x,2.68,z-.33,.23,.36,.52,skin,.03);
        drop(x-s*.12,2.68,z-.34,.47,.14);
      }
    }
    for (const x of [11,17,43,49]) tree(x,51,4,x<30 ? 1 : -1,0,4.01,3.3,.95);
  }
  if (id===212) {
    for (const z of [10,23,37,47,57])
      nursery(1.55,z,1,0,z===37 ? 17.6 : 11.25,z<37 ? 6.42 : 4.63);
    for (const z of [19,33,41,51,61]) tree(13,z,4,-1,0,5.22,5.66,.95);
    for (const z of [27,38,53]) for (const s of [-1,1])
      tree(90+5*s,z,4,-s,0,3.62,4.11,s*.89);
    for (const x of [11,25,42,65,78]) tree(x,45,x===11 ? 6 : 4,0,1,3.73,3.5,.81);
    for (const x of [13,28,41]) tree(x,13,x===41 ? 8 : 4,0,-1,2.83,3.72,-1);
  }
  if (id===213) {
    for (const [x,z,s] of [[9,11,1],[21,21,1],[39,17,-1],[9,27,1],[21,33,1],
      [37,31,1],[13,39,1],[25,43,-1],[39,47,-1],[27,51,1],[43,53,1]])
      tree(x,z,4,0,s,3.2,2.68,.85*s);
  }
  if (id===220) {
    for (const [x,z,s] of [[19,23,1],[41,23,-1],[33,37,-1],[9,53,1],[25,55,-1],
      [43,57,1],[51,61,-1],[45,69,1],[55,76,-1],[43,79,-1],[13,17,1]])
      tree(x,z,6,s,0,3.91,4.26,.82*s);
  }
}

function keep({vault,post,beam,drop,frame,skin,turned,glass,face}) {
  // Folded choir ceiling across the two east-west galleries. Narrow
  // luminous lancets lead into the paired recesses with treasure.
  for (const z of [15,28,56]) {
    const y=z===56 ? 10.57 : 9.27;
    for (const s of [-1,1]) {
      beam([30,y,z],[30,y-2.28,z+3.12*s],40,.29,frame);
      beam([10,y-2.31,z+3.12*s],[50,y-2.31,z+3.12*s],.34,.38,skin);
    }
    for (const x of [13,21,29,37,47]) {
      vault(x,z,3.17,y-2.4,2.29,true,false);
      if (x===29 || z===15) drop(x,y-.39,z,2.89,.36);
    }
  }
  for (const [x,z,s] of [[7,55,1],[53,55,-1],[9,79,1],[51,79,-1]]) {
    for (const d of [-1,1]) {
      post(x-s*.81,z+1.52*d,.08,7.55,.4,.53,skin);
      beam([x-s*.81,7.45,z+1.52*d],[x-s*.81,9.14,z],.29,.33,frame);
      beam([x-s*.81,3.21,z+1.52*d],[x+s*1.17,5.44,z+1.52*d],.29,.28,frame);
      face([x-s*.78,3.82,z+.64*d],[0,0,-s],[0,1,0],[s,0,0],.17,3.4,glass,true);
    }
    beam([x-s*.82,5.53,z],[x+s*1.37,5.53,z],.43,3.45,skin);
    drop(x+s*1.23,5.43,z,1.05,.34);
  }
  // Three northbound lanes, two separate southern approaches. The centre
  // carries a double crown. The outside galleries are ribbed at each turn.
  function spire(x,z,y,r) {
    turned(x,z,y,r,[[y+2.5,r,skin],[y+2.73,r*1.2,glass],[y+3,r*1.18,frame],
      [y+5.83,.14,skin],[y+6.3,.04,glass]],frame);
  }
  for (const x of [13,29,47]) {
    for (const z of [31,41,51]) {
      vault(x,z,3.32,4.31,2.79);
      const tall=z===51;
      for (const s of [-1,1]) {
        const X=x+s*2.86;
        post(X,z,3.95,10.2,.4,.7,frame);
        for (const y of [4.32,7.6,9.9]) post(X,z,y,y+.24,.59,.86,glass);
        if (tall) {
          const u=x+s*2.69;
          post(u,z,1.02,4.4,.25,.51,skin);
          for (const y of [1,2.47,3.88]) post(u,z,y,y+.16,.38,.58,glass);
          for (const side of [-1,1])
            face([u,2.64,z+side*.27],[side,0,0],[0,1,0],[0,0,side],.1,1.11,glass,true);
        }
        if (tall) spire(x+s*4.13,z,11.88,x===29 ? 1.68 : 1.03);
      }
      if (tall || x===29) drop(x,6.96,z,1.46,.34);
    }
    for (const s of [-1,1]) beam([x+s*2.78,7.96,30],[x+s*2.78,7.96,52],.4,.34,skin);
  }
  for (const x of [19,41]) for (const z of [64,75.4]) {
    vault(x,z,3.41,4.55,3.45);
    drop(x,7.92,z,2.01,.4);
  }
}

// The spillway is four blocks below the surrounding ground. The wheels
// hang above the player's path, with the rails tied to the existing banks.
function spillway({wheel,beam,post,drop,frame,skin,rope,glass,turned}) {
  // Recessed sluice shutters opposite the wheels. The openings are high
  // on the retaining wall, clear of the four-block-wide return race.
  for (const x of [11,23,34,45,55]) {
    const h=x===34 ? 5.83 : 2.8;
    for (const s of [-1,1]) {
      const u=x+2.1*s;
      post(u,73.86,-3.99,h+.27,.45,.52,frame);
      for (const y of [-3.29,-.28,h-.56]) post(u,73.86,y,y+.19,.6,.75,glass);
      beam([u,h-.32,73.8],[x,h+.72,73.8],.47,.43,skin);
      beam([u,-.8,73.6],[x,-3.23,73.6],.26,.32,frame);
    }
    for (let y=-3.61;y<h-1.27;y+=.67)
      beam([x-1.91,y,73.92],[x+1.91,y,73.92],.55,.28,skin);
    beam([x-2.48,h-.66,73.51],[x+2.48,h-.66,73.51],.32,.62,glass);
    beam([x,h-.61,73.56],[x,h-.61,72.66],.26,.22,frame);
    drop(x,h-.63,72.68,1.46,.33);
  }
  // Alternating pipe runs in the two upper pump rooms. A bulky cylinder
  // marks the west treasure court and the other hangs over the east fork.
  for (const [x,z,r] of [[16,21,3.1],[53,37,2.46]]) {
    const left=x===16 ? 7.36 : 45, right=x===16 ? 24.8 : 60.52;
    for (const v of [z-2,z+2]) {
      beam([left,5.72,v],[right,5.72,v],.47,.7,skin);
      for (const d of [-1,1]) post(x+d*r*.61,v,2.77,5.72,.22,.24,frame);
    }
    turned(x,z,1.19,.62,[[1.58,r*.91,skin],[1.87,r,glass],[3.03,r,frame],
      [3.21,r*1.06,skin],[3.65,r*.82,frame]],frame);
    for (let i=0;i<8;i++) {
      const u=x+r*.92*Math.sin(i*Math.PI/4), v=z+r*.92*Math.cos(i*Math.PI/4);
      post(u,v,1.29,3.44,.27,.28,skin);
      if (i%2) drop(u,1.52,v,.7,.25);
    }
    for (const s of [-1,1]) {
      const u=s===1 ? right-.53 : left+.53;
      rope([[x,2.28,z],[u-1.27*s,2.28,z],[u,1.12,z],[u,-3.67,z]],.38,frame);
      post(u,z,-1.9,-1.44,.91,.91,skin);
    }
  }
  for (const [x,z,d] of [[8,47,1],[24,47,-1],[44,47,1],[60,47,-1]]) {
    for (const offset of [-1.51,1.51]) {
      const v=z+offset;
      beam([x,2.14,v],[x+d*4.72,2.14,v],.44,.56,frame);
      beam([x,-.24,v],[x+d*3.85,2.13,v],.31,.43,skin);
    }
    beam([x+d*4.41,2.16,z-1.79],[x+d*4.41,2.16,z+1.79],.41,.42,skin);
    drop(x+d*4.41,2.11,z,1.71,.32);
  }

  for (const z of [58,65]) {
    for (const x of [31,37]) {
      post(x,z,z===58?5.92:1.92,9,.92,.84,skin);
      post(x,z,8.56,8.79,1.2,1.06,frame);
      post(x,z,8.94,9.44,.51,.51,frame);
    }
    beam([31,8.35,z],[37,8.35,z],.52,.58,frame);
    wheel(34,4.88,z,2.64,9);
    for (const x of [33,35]) post(x,z,7.21,8.22,.12,.12,skin);
    drop(34,4.55,z,2.07,.41);
  }
  for (const x of [31.8,36.2]) {
    rope([[x,8.5,58],[x,6.77,61.5],[x,8.5,65]],.14);
    post(x,61.5,1.01,6.8,.42,.42,skin);
  }
  for (const [x,z,w] of [[48,21,7.7],[52,33,8.42],[13,36,3.6]]) {
    beam([x-w,1.45,z],[x+w,1.45,z],.38,.49,frame);
    drop(x,1.3,z,1.07,.34);
  }
  for (const x of [32.06,35.94]) for (const z of [58.42,61.5,64.6]) {
    post(x,z,-3.97,4,.19,.48,frame);
    for (const y of [-3.85,-.96,2.8]) post(x,z,y,y+.22,.39,.64,skin);
    drop(x+(x<34 ? .24 : -.24),-.83,z,.46,.14);
  }
}

// A pair of galleries turns at right angles around the central guest.
// Broad pelmets at the two ends give way to a narrow chandelier over the bar.
function wine({vault,drop,beam,post,rope,turned,frame,skin,glass}) {
  for (const [x,z] of [[9,28.5],[63,23.7]]) {
    vault(x,z,3.34,3.86,3.24);
    for (const s of [-1,1]) {
      const u=x+s*2.82;
      post(u,z,3.42,8.2,.42,.75,skin);
      for (const y of [3.34,4.49,7.88]) post(u,z,y,y+.19,.63,.83,glass);
      rope([[u,7.94,z],[x+s*1.43,6.58,z],[x,7.11,z]],.19,skin);
      // Hang from the diagonal tie, keeping the lantern at the old height.
      const hook=7.94-.49*(7.94-6.58)/(2.82-1.43);
      drop(u-s*.49,hook,z,hook-5.17,.26);
    }
    beam([x-3.29,8.04,z],[x+3.29,8.04,z],.57,.84,frame);
  }
  for (const [x,z] of [[14,34],[20,34],[26,34],[51,28],[56,28]]) {
    vault(x,z,2.48,3.92,2.76,true);
    drop(x,6.45,z,1.03,.34);
  }
  beam([33,7.95,24],[33,7.95,31],.46,.47,frame);
  turned(33,28,4.45,.16,[[5.04,1.73,frame],[5.26,1.82,glass],[5.42,1.65,skin]],skin);
  for (let i=0;i<8;i++) {
    const a=i*Math.PI/4, x=33+1.61*Math.cos(a), z=28+1.61*Math.sin(a);
    rope([[33,7.92,28],[x,5.4,z]],.06);
    drop(x,5.21,z,.41,.24);
  }
}

// Two bays of the broken trestle survive above the west court. Its missing
// span lets players see the contrasting intact gantry over the east lane.
function trestle({beam,post,rope,drop,wheel,frame,skin,glass}) {
  // North and south galleries abut the broken span. Carry the end ties
  // back to the high dividing wall and cantilever the hoist over the aisle.
  for (const [x,z,w,length] of [[36,19,4.4,9],[12,19,3.86,8],
    [35,35,5.42,16],[52,42,6.23,11],[18,42,15.21,8]]) {
    const roof=w>10 ? 11.36 : 9.42;
    const y=6.03;
    for (const s of [-1,1]) {
      const u=x+s*w;
      beam([x,roof,z],[u,y,z],.42,length,skin);
      beam([u,y-.07,z-length/2],[u,y-.07,z+length/2],.36,.59,frame);
      for (const v of [z-length*.44,z+length*.44]) {
        beam([x,roof-.44,v],[u,y-.37,v],.52,.68,frame);
        beam([u,4.08,v],[x+s*w*.47,y-.31,v],.29,.51,glass);
        post(u,v,4.04,y+.21,.49,.54,frame);
      }
    }
    for (const v of [z-length*.44,z+length*.44])
      beam([x-w,y-.39,v],[x+w,y-.39,v],.36,.61,skin);
    beam([x,roof-.46,z-length/2],[x,roof-.46,z+length/2],.52,.46,frame);
    drop(x,roof-.5,z,roof-5.64,.5);
  }
  // The west trusses straddle the wall instead of landing on it. Seat
  // both purlins on the surviving masonry either side of the opening.
  for (const x of [8.14,15.86]) {
    post(x,19,3.94,6.12,.51,.63,frame);
    post(x,19,4.02,4.26,.79,.86,skin);
    for (const s of [-1,1]) beam([x,4.37,19],[x,5.91,19+s*2.35],.27,.31,glass);
  }
  for (const u of [32,39.61]) {
    post(u,19,3.89,8,.51,.63,frame);
    for (const y of [4.3,7.74]) post(u,19,y,y+.22,.83,.87,glass);
  }
  wheel(36,6.7,18.21,1.81,8);
  beam([31,7.71,18.56],[40.43,7.71,18.56],.42,.66,frame);
  for (const [x,d] of [[1.81,1],[40.3,-1]]) {
    for (const z of [24,34]) {
      const edge=x+d*13;
      beam([x,6.35,z],[edge,6.35,z],.71,.84,frame);
      beam([x,4.05,z],[x+d*7,6.34,z],.49,.58,skin);
      for (const u of [1,6,11]) {
        post(x+d*u,z,6.64,8.67,.23,.24,frame);
        post(x+d*u,z,8.58,8.83,.37,.37,glass);
      }
      rope([[x+d,8.6,z],[x+d*6,8.2,z],[x+d*11,8.61,z],[edge,7.23,z],[edge,5.15,z]],.077);
      drop(edge,5.18,z,.66,.27);
    }
    for (let j=0;j<9;j++) {
      const X=x+d*(.68+j*1.45);
      beam([X,6.84,23.27],[X,6.84,j===8 ? 29 : 34.62],1.34,.22,skin);
    }
  }
  for (const z of [21,31,38]) {
    beam([45,6.46,z],[59,6.46,z],.55,.55,frame);
    for (const s of [-1,1]) beam([52+s*6.6,3.26,z],[52+s*3.25,6.45,z],.39,.53,skin);
    drop(52,6.4,z,1.12,.31);
  }
  wheel(52,7.9,31,1.77,8);
  beam([41,8.21,17],[41,8.21,10],.64,.7,frame);
  drop(41,8.1,14,2.1,.42);
}

// The pendulums themselves must remain live events. Put the drive shafts
// and gearing high over the wider breaks between their tracks.
function clock({wheel,beam,post,drop,frame,skin}) {
  for (const x of [22.66,27.34]) beam([x,5.85,15],[x,5.85,102],.32,.42,skin);
  for (const [i,z] of [17,45,57,69,89,101].entries()) {
    const x=i%2 ? 24.13 : 25.87;
    wheel(x,6.72,z,1.41,10);
    wheel(50-x,7.94,z,.73,7);
    beam([21.6,8.83,z],[28.4,8.83,z],.36,.61,frame);
    for (const u of [x,50-x]) post(u,z+.26,5.46,8.84,.15,.26,skin);
    drop(50-x,5.28,z,.83,.21);
  }
}

// The long butchery racks have hooks at different heights above the gaps.
// The central chain ends well above the moving actors.
function racks({vault,face,post,beam,rope,drop,frame,skin,glass}) {
  // Ridged roof and roof lights above the three conveyors. The hooks run
  // along the dark trusses. Daylight enters through high narrow slots.
  for (const s of [-1,1]) {
    const edge=23+11*s;
    for (let i=0;i<12;i++) {
      const x=7+i*4;
      beam([x,13.36,23],[x,8.24,edge],3.98,.37,frame);
      beam([x,8.23,edge],[x,3.87,edge],3.98,.31,skin);
      if (i%3!==1)
        for (let j=-1;j<=1;j++)
          face([x+j,5.18,edge-.22*s],[-s,0,0],[0,1,0],[0,0,-s],.57,2.31,glass,true);
    }
    for (const x of [5,13,21,29,37,45,53]) {
      beam([x,13.18,23],[x,7.93,edge],.58,.54,skin);
      post(x,edge-s*.27,3.91,8.3,.53,.54,frame);
      beam([x,7.67,edge],[x,7.67,23],.29,.49,skin);
      beam([x,7.71,23],[x,10.86,23+s*5.03],.37,.38,frame);
    }
    for (const y of [4.33,7.98])
      beam([4.84,y,edge-s*.27],[53.36,y,edge-s*.27],.44,.65,frame);
  }
  for (const x of [5.73,52.27]) {
    post(x,23,3.93,8.31,.5,22.52,frame);
    for (const z of [14,20,26,32]) post(x,z,3.92,9.03,.95,.66,skin);
    for (const s of [-1,1]) beam([x,8.26,23+s*10.53],[x,13.2,23],.48,.54,skin);
    for (let i=-5;i<=5;i++) post(x,23+2*i,8.29,13.41-Math.abs(i)*.94,.43,2,frame);
  }
  for (const x of [12,46]) {
    for (const z of (x===12 ? [36,42] : [36,42,48])) {
      vault(x,z,2.14,3.55,1.92,false,false);
      for (const s of [-1,1]) {
        const u=x+2.12*s;
        beam([x,5.57,z],[u,3.79,z],.28,5.99,frame);
        beam([u,3.55,z-2.93],[u,3.55,z+2.93],.38,.49,skin);
      }
    }
  }

  for (const z of [17,23,29]) {
    for (const x of [5,53]) {
      post(x,z,3.87,8.14,.66,.63,frame);
      const inside=x===5 ? 1 : -1;
      beam([x,4.19,z],[x+inside*5.88,7.28,z],.46,.52,skin);
    }
    beam([4.5,7.46,z],[53.5,7.46,z],.48,.62,frame);
    beam([4.5,7.12,z],[53.5,7.12,z],.17,.72,skin);
    for (let i=0;i<12;i++) {
      const x=8+i*3.72;
      if ((i+z)%4===0) drop(x,7.13,z,1.58,.33);
      else {
        const y=5.23+.38*Math.sin(i+z);
        post(x,z,y,7.19,.087,.088,frame);
        beam([x-.25,7.63,z],[x+.25,7.63,z],.27,.81,glass);
        rope([[x,y,z],[x,y-.72,z],[x+.38,y-1,z],[x+.81,y-.83,z],[x+.83,y-.47,z]],.071,skin);
      }
    }
  }
  for (const x of [12,46]) for (const z of [37,46]) {
    beam([x-2.7,4.02,z],[x+2.7,4.02,z],.26,.35,skin);
    drop(x,4.02,z,.24,.19);
  }
}

// Two strips of sailcloth facing the open market. Use individual sections
// with alternating depths, like the cloth draped over a real ridge pole.
function market({bay,post,beam,rope,drop,frame,skin,glass}) {
  // Above a fish market, two tall spars have been lashed to the warehouse
  // roofs. Buntlines and belly panels pull the sails towards the quay.
  for (const [x,z,nx,nz,h] of [[42,30,0,-1,17],[20,36,1,0,19],[60,36,-1,0,16]]) {
    const {at,panel}=bay(x,z,nx,nz);
    post(x,z,3.92,h+.84,.65,.61,frame);
    for (const y of [h-7.1,h-.81])
      beam(at(-7.43,y),at(7.43,y),.43,.49,frame);
    for (let j=-4;j<4;j++) {
      const high=k=>[k*1.64,h-1,.22];
      const fold=k=>[k*1.92,h-4.83,2.69-.1*k*k];
      const low=k=>[k*1.75,h-7.14,.2];
      panel([high(j),fold(j),fold(j+1),high(j+1)],(j===-2||j===1) ? skin : glass,.77);
      panel([fold(j),low(j),low(j+1),fold(j+1)],(j===-2||j===1) ? skin : glass,.56);
    }
    for (const s of [-1,1]) {
      rope([at(0,h+.54),at(s*7.32,h-.84),at(s*7.51,h-4.86,1.12),
        at(s*7.21,h-7.11),at(0,h-10)],.1,frame);
      drop(...at(7.05*s,h-7.26),1.45,.37);
    }
  }
  // Nets are staked to the closed quays on the west, south and north.
  for (const [x,z,nx,nz] of [[7,21,1,0],[42,9,0,1],[65,40,-1,0],[23,57,0,-1]]) {
    const {at}=bay(x,z,nx,nz);
    for (const s of [-1,1]) {
      beam(at(6*s,3.8),at(6*s,11.2),.54,.56,frame);
      beam(at(6*s,10.34),at(0,9.22),.35,.32,skin);
      for (let i=-2;i<=2;i++) {
        const u=i*2, y=9.19+Math.abs(u)*.19;
        rope([at(u,y),at(u+s*1.12,7.71,.39),at(u+s*2,5.38)],.078,glass);
      }
    }
    rope([at(-6,6.51),at(-4,5.38),at(4,5.38),at(6,6.51)],.11,frame);
    drop(...at(0,9.27),1.93,.37);
  }

  for (const [x,z,span] of [[14,21,20],[38,21,19],[8,41,10],[44,49,15]]) {
    const end=x+span;
    for (const u of [x,end]) {
      beam([u,5.51,z-3.86],[u,7.41,z],.29,.31,frame);
      beam([u,7.41,z],[u,5.23,z+3.94],.29,.31,frame);
    }
    const n=Math.round(span/1.72);
    for (let i=0;i<n;i++) {
      const u=x+span*(i+.5)/n, w=span/n;
      const cloth=i%3===1 ? glass : skin;
      beam([u,5.65,z-3.86],[u,7.48,z],w,.098,cloth);
      beam([u,7.48,z],[u,5.35,z+3.94],w,.098,cloth);
      post(u,z+3.93,4.87-.16*(i%2),5.37,w-.01,.095,cloth);
    }
    beam([x-.55,7.38,z],[end+.55,7.38,z],.32,.31,frame);
    for (const u of [x+1.42,end-1.42]) drop(u,5.37,z+3.89,.66,.26);
  }
  for (const [a,b,z,h] of [[7,67,21,7.4],[5,19,41,7.4],[39,63,49,7.4]]) {
    for (const x of [a,b]) {
      const Z=x===39 ? 41 : z;
      post(x,Z,3.82,h+.65,.49,.46,frame);
      if (z!==Z) beam([x,h,Z],[x,h,z],.49,.46,frame);
    }
    beam([a,h,z],[b,h,z],.26,.24,frame);
    rope([[a,h+.62,z],[(a+b)/2,h-2.53,z],[b,h+.62,z]],.078);
  }
}

// Wind-up toy wheels sit across the maze's principal crossings. Smaller
// squares are occupied by the bears, so suspend the strings above them.
function toybox({beam,post,wheel,drop,frame,skin,rope}) {
  for (const [x,z,y] of [[11,23,6],[23,39,6],[45,47,6],[13,3,4],[33,36,6]]) {
    post(x,z,y-.17,9.35,.52,.53,frame);
    if (x===11) beam([11,9.2,23],[11,9.2,24],.38,.38,skin);
    if (x===33) beam([33,9.2,36],[35,9.2,36],.38,.38,skin);
  }
  for (const [x,z,r,side] of [[7,24,1.69,false],[35,33,2.21,true],
    [19,39,1.61,false],[45,51,1.8,true],[13,6,1.9,true]]) {
    const at=(d,h)=>side?[x,h,z+d]:[x+d,h,z];
    wheel(x,6.72,z,r,6,side);
    beam(at(-4.6,9.2),at(4.6,9.2),.28,.28,skin);
    for (const s of [-1,1]) {
      const [X,,Z]=at(s*r*.7,9.24);
      post(X,Z,6.72+r*.68,9.24,.074,.074,frame);
      const [u,,v]=at(s*2.75,9.14);
      drop(u,9.14,v,s===1 ? 3.12 : 2.03,.27);
    }
    rope([at(-4,7.93),at(0,6.72),at(4,7.93)],.061);
  }
}

// Asymmetric remnants over the wide court of Erebus. A surviving rose
// window is visible from both lanes beside the ruined central island.
function ruins({bay,vault,post,beam,turned,drop,frame,skin,glass,wheel,rope}) {
  // One intact flying buttress reaches across the forecourt towards the
  // rose. The other ribs stop short, leaving the sky visible at the break.
  for (const [x,z,r,h] of [[49,39,11.46,7.68],[19,37,8,4.28],[38,21,23,9.26]]) {
    vault(x,z,r,8.43,h,false,false);
    for (const s of [-1,1]) {
      const u=x+s*r;
      post(u,z,7.88,11.34,1.43,1.63,frame);
      for (const v of [8.55,10.76]) post(u,z,v,v+.36,1.85,1.96,skin);
      rope([[u,10.62,z],[x+s*.71*r,8.29+.9*h,z],[x,h+10.39,z]],.62,skin);
      beam([x+s*r*.68,h*.81+8,z],[x+s*r*.68,h*.92+8.94,z],.22,.36,glass);
      drop(x+s*.43*r,h*.87+8,z,3.45,.44);
    }
    drop(x,h+8.48,z,4.36,.63);
  }
  for (const [x,z,dx,dz] of [[27,13,0,1],[12,31,1,0],[57,35,-1,0],[37,44,1,0]]) {
    const {at}=bay(x,z,dx,dz);
    for (const u of [-3.74,0,3.74]) {
      beam(at(u,7.67),at(u,15.44),.82,1.15,skin);
      beam(at(u,15.43),at(u,17.28),.43,.57,frame);
    }
    for (const u of [-1.87,1.87]) {
      for (const s of [-1,1]) beam(at(u+1.87*s,13.51),at(u,15.41),.8,.82,frame);
      drop(...at(u,15.24),2.72,.29);
    }
    beam(at(-4.29,15.71),at(4.29,15.71),.65,.85,skin);
  }

  for (const [x,z,h] of [[15,23,14],[13,30,9],[11,41,12],[27,41,15],[37,41,13],
                          [27,47,10],[37,47,12],[57,30,15],[61,21,11],[37,13,13]]) {
    turned(x,z,7.92,1.05,[[8.46,1.02,frame],[8.84,.73,skin],
      [h-.45,.65,skin],[h,.96,frame],[h+.32,1.03,glass]],frame);
    const s=x<32 ? 1 : -1;
    beam([x,h,z],[x+2.45*s,h+1.72,z],1.01,1.4,skin);
    beam([x+2.31*s,h+1.68,z],[x+3.62*s,h+1.83,z],.7,1.39,frame);
    drop(x+2.35*s,h+1.54,z,3.63,.32);
  }
  wheel(32,15,41,4.29,12);
  beam([26.64,10.51,41],[37.37,10.51,41],.89,1,skin);
  for (const [x,z,s] of [[26,42,-1],[38,42,1],[16,24,1],[56,30,-1]]) {
    for (const offset of [0,3]) {
      post(x+.31*s,z+offset,3.96,8.42,.74,.61,frame);
      beam([x,4.2,z+offset],[x+s*3.15,7.81,z+offset],.62,.52,skin);
      beam([x,7.92,z+offset],[x+s*3.43,7.92,z+offset],.61,.71,skin);
    }
    rope([[x+s*3.24,7.9,z],[x+s*2.98,5.57,z+1.55],[x+s*3.24,7.9,z+3]],.12,glass);
  }
}

// An upper storey with recessed luminous casements projects over the low
// street walls. The ridge orientation follows each side of the square.
function roofs({post,beam,face,drop,frame,skin,glass,rope,wheel}) {
  // Across the street a clock rises above the fork. The hanging bridges
  // between the warehouses frame the bend towards the back lane.
  for (const [x,z,y] of [[34,31,8],[17,4,6],[50,13,8]]) {
    post(x,z,y-.25,y+5.4,5.61,5.35,frame);
    for (const h of [y+.53,y+5.36]) post(x,z,h,h+.34,6.21,5.91,skin);
    for (const s of [-1,1]) {
      beam([x,y+10.33,z],[x+s*3.72,y+5.74,z],.43,6.83,skin);
      post(x+s*2.59,z+2.77,y+.77,y+5.61,.35,.36,glass);
    }
    wheel(x,y+3,z+2.89,1.96,12);
    for (const [u,v] of [[-1.18,.72],[.4,1.8]])
      beam([x,y+3,z+3.21],[x+u,y+3+v,z+3.21],.2,.19,glass);
    drop(x,y+5.36,z+2.99,1.91,.32);
  }
  for (const [x,z,w] of [[17,11,4],[49,25,3.5],[49,43,3.5],[16,61,4.2],[34,47,4.3]]) {
    beam([x-w,5.35,z],[x+w,5.35,z],.61,2.93,frame);
    for (const s of [-1,1]) {
      const v=z+s*1.38;
      beam([x-w,7.11,v],[x+w,7.11,v],.29,.31,skin);
      for (let i=-4;i<=4;i++) post(x+i*w*.24,v,5.51,7.12,.17,.14,glass);
    }
    drop(x,5.21,z,.92,.34);
  }

  for (const [x,z,d,h] of [[2.93,28,1,9.28],[16,29,-1,8.3],[43.96,30,1,10],
      [9.97,59,1,9.2],[22,59,-1,8.08],[27.95,61,1,10.35],[40,61,-1,9.4]]) {
    post(x,z,3.93,h,3.87,8,frame);
    const X=x+1.97*d;
    for (const v of [-3.72,0,3.72]) post(X,z+v,4,h,.27,.29,skin);
    for (const y of [4.13,h-.15])
      beam([X,y,z-4.1],[X,y,z+4.1],.39,.27,glass);
    for (const s of [-1,1]) {
      beam([x,h+2.38,z],[x+s*2.59,h-.19,z],.36,8.67,skin);
      beam([X,h-2.33,z+s*.91],[X,h-2.33,z+s*2.9],.41,.23,skin);
      face([X+d*.04,h-2.23,z+s*1.9],[0,0,-d],[0,1,0],[d,0,0],1.72,1.58,glass,true);
      post(X+d*.09,z+s*1.9,h-2.34,h-.54,.15,.14,frame);
      beam([X+d*.09,h-1.35,z+s*1.04],[X+d*.09,h-1.35,z+s*2.78],.14,.16,frame);
    }
    post(x+.56,z+2.73,h+.3,h+2.89,.69,.73,frame);
    post(x+.56,z+2.73,h+2.89,h+3.11,.98,.95,glass);
  }
  for (const [x,z,w] of [[9,28,5.13],[16,59,4.13],[34,61,4.12],[49,32,3.41]]) {
    rope([[x-w,7.54,z],[x,5.94,z],[x+w,7.54,z]],.083);
    drop(x,5.94,z,1.12,.27);
  }
}

// Broad caps over the banks of the spore forest, with lit gills and
// smaller conks sprouting from the stalk on the path-facing side.
function spores({turned,limb,drop,beam,frame,skin,glass}) {
  // The colony continues above the low banks, with broad overlapping
  // shelves at the east end and clusters of smaller, pale fruiting bodies.
  for (const [x,z,dx,dz] of [[3,16,1,0],[13,3,0,1],[27,17,0,-1],[37,17,0,-1],
    [37,21,0,1],[47,37,-1,0],[31,41,0,-1],[23,58.37,0,-1],[4,29,1,0],[15,58.37,0,-1]]) {
    const X=x+3.12*dx, Z=z+3.12*dz;
    const h=11.62+1.79*Math.cos(x+z);
    limb([[x,3.66,z,1.25],[x-.31*dx,7.76,z-.31*dz,.84],[X,h,Z,.51]],frame,6);
    turned(X,Z,h-.85,.91,[[h,4.52,glass],[h+.64,4.62,skin],
      [h+1.7,3.84,skin],[h+2.58,.8,skin]],skin);
    for (const k of [-1,1]) {
      const u=X+dz*k*2.64, v=Z-dx*k*2.64;
      limb([[x,5.21,z,.65],[x+1.51*k*dz,6.36,z-1.51*k*dx,.47],[u,h-2.11,v,.2]],frame,4);
      turned(u,v,h-2.42,.42,[[h-2.12,1.79,glass],[h-1.34,.89,skin]],skin);
      drop(u,h-2.41,v,1.79+.77*k,.24);
    }
  }

  for (const [x,z,dx,dz,r] of [[7,11,1,1,3.3],[19,5,0,1,2.1],[42,16,-1,-1,3.42],
    [6,24,1,0,2.34],[21,25,-1,0,3.63],[3,33,1,0,2.71],[23,36,-1,1,2.57],
    [25,43,0,1,3.66],[36,44,0,1,2.65],[17,59,0,-1,3.03],[34,59,0,-1,2.18]]) {
    const X=x+dx*r, Z=z+dz*r, h=5.58+r*1.04;
    limb([[x,3.65,z,.78],[x+dx*.53,5.38,z+dz*.53,.44],[X,h,Z,.28]],frame,6);
    turned(X,Z,h-.67,.42,[[h,r,glass],[h+.34,r*.97,skin],[h+1.31,r*.6,skin],
      [h+1.63,r*.22,skin]],skin);
    for (let i=0;i<8;i++) {
      const a=i*Math.PI/4;
      const u=X+.88*r*Math.cos(a), v=Z+.88*r*Math.sin(a);
      beam([u,h-.24,v],[u,h-.02,v],.22,.2,glass);
      if (i%3===0) drop(u,h-.11,v,.73+.58*Math.cos(a),.14);
    }
    turned(x+dx*.81,z+dz*.81,5.31,.31,[[5.64,1.27,glass],[5.91,1.23,skin],
      [6.22,.45,skin]],skin);
  }
}

function ward(id,{beam,post,drop,frame,skin,glass,rope}) {
  if (id===223) {
    // The return passage is only one cell wide. Run bundles of pipes from
    // the padded cells to the turn instead of putting bars in doorways.
    for (const [a,b,z] of [[30,67,31],[1,23,9],[8,37,25]]) {
      for (const s of [-1,1]) {
        const Z=z+s*.6;
        rope([[a,3.68,Z],[a+.46,4.67,Z],[b-.46,4.67,Z],[b,3.68,Z]],.22,skin);
        for (let x=a+1;x<b-1;x+=3) beam([x,4.67,Z],[x+.19,4.67,Z],.6,.56,frame);
      }
      for (let x=a+3;x<b-2;x+=8) {
        beam([x,4.48,z-1.21],[x,4.48,z+1.21],.23,.26,frame);
        drop(x,4.54,z,.56,.21);
      }
    }
    for (const x of [27,59]) {
      for (const d of [-.49,.49]) beam([x+d,4.9,8],[x+d,4.9,32],.24,.26,skin);
      for (const z of [10,16,22,28]) {
        beam([x-2.4,4.68,z],[x+2.4,4.68,z],.21,.41,frame);
        drop(x,4.75,z,.57,.19);
      }
    }
    return;
  }
  // The long six-bay ward lies at y=-4. Each divider terminates in a
  // fanlight carried across the hall to a corbel in the far wall.
  for (const x of [13,23,33,43,53]) {
    post(x,18.7,-.18,3.28,.43,.44,skin);
    beam([x,3.13,19],[x,3.13,28],.38,.39,frame);
    for (let i=-3;i<=3;i++) {
      const z=23+i*.88;
      post(x,z,1.02+.47*Math.abs(i),3.14,.17,.17,glass);
    }
    rope([[x,3.16,19],[x,1.43,21],[x,.91,23],[x,1.43,25],[x,3.16,27]],.19,skin);
    post(x,27.25,0,3.31,.45,.52,skin);
    drop(x,.93,23,.49,.21);
  }
  for (const x of [18,28,38,48,58]) {
    beam([x-5,1.72,15],[x+5,1.72,15],.19,.23,frame);
    for (const s of [-1,1]) post(x+s*4.9,15,-.08,2.08,.28,.32,skin);
    drop(x,1.7,15,.71,.26);
  }
}

function cages({bay,turned,beam,post,drop,frame,skin,glass,rope}) {
  // A continuous ring of upper cells behind the red floor. Each barred
  // recess is cut between two masonry piers. The central watch towers
  // rise another storey above the prison wings.
  for (const [nx,nz] of [[1,0],[0,1],[-1,0],[0,-1]]) {
    for (const u of [-30,-20,-10,0,10,20,30]) {
      const {at,panel}=bay(35-nx*34.81+nz*u,35-nz*34.81-nx*u,nx,nz);
      const tower=u===0, h=tower ? 16.53 : Math.abs(u)===30 ? 12.62 : 9.75;
      for (const delta of [-2.5,2.5]) {
        const w=2.49;
        for (let y=0;y<h;y+=3.78)
          panel([[delta-w,Math.min(h,y+3.78)],[delta-w,y],[delta+w,y],
            [delta+w,Math.min(h,y+3.78)]],skin,y ? .63 : .42);
      }
      for (const s of [-1,1]) {
        const [x,,z]=at(4.38*s,0,.38);
        post(x,z,.01,h+.42,.67,.67,frame);
        post(x,z,h-.86,h-.38,1.03,1.04,glass);
        beam(at(4.38*s,h-.57,.56),at(2.19*s,h-2.94,.56),.42,.37,frame);
      }
      for (const y of [3.81,h-.27]) beam(at(-4.99,y,.68),at(4.99,y,.68),.47,.56,frame);
      for (const y of (tower ? [5.15,10.95] : [5.15])) {
        panel([[-1.86,y+2.67,.03],[-1.86,y,.03],[1.86,y,.03],[1.86,y+2.67,.03]],frame,.24);
        for (let i=-3;i<=3;i++) beam(at(i*.55,y,.17),at(i*.55,y+2.67,.17),.14,.14,skin);
        for (const v of [y,y+2.69])
          beam(at(-2.12,v,.36),at(2.12,v,.36),.35,.37,glass);
      }
      for (const s of [-1,1])
        beam(at(4.72*s,h,.59),at(0,h+(tower ? 4.76 : 1.45),.59),.86,.83,frame);
      if (Math.abs(u)!==30) {
        const [x,,z]=at(0,h,1.68);
        beam(at(0,h-.26,.55),at(0,h-.26,2.13),.27,.31,skin);
        drop(x,h-.26,z,tower ? 6.23 : 1.59,tower ? .61 : .39);
      }
    }
  }
  // The north rails used to stop in front of the prison facade. Carry
  // them across the middle buttress, directly above the existing wall.
  post(58,1,3.91,8.69,.67,.67,frame);
  beam([45.8,8.46,1],[68.2,8.46,1],.54,.56,skin);
  for (const s of [-1,1]) beam([58,5.26,1],[58+s*4.12,8.43,1],.41,.4,frame);
  // Lower parallel crossbars in the long south and east wings.
  for (const [x,z,w] of [[22,58,14],[18,65,14],[55,56,14],[57,14,11],[52,45,9]]) {
    if (z!==45) for (const s of [-1,1]) {
      const u=x+s*w;
      beam([u,8.46,z],[u,8.46,z===14 ? .72 : 69.35],.64,.49,frame);
      beam([u,4.14,z],[u,8.53,z+(z===14 ? -4 : 4)],.44,.44,skin);
    }
    beam([x-w,8.31,z],[x+w,8.31,z],.53,.56,skin);
    for (const s of [-1,1]) {
      post(x+s*w,z,3.96,8.74,.49,.51,frame);
      beam([x+s*w,5.31,z],[x+s*(w-4),8.33,z],.37,.5,frame);
      drop(x+s*w*.31,8.31,z,2.46,.31);
    }
  }

  for (const [a,b,z] of [[8,52,19],[25,57,37],[5,30,48]]) {
    for (const x of [a,b]) {
      post(x,z,3.7,10,.64,.71,frame);
      beam([x,6,z],[x+(x===a?4:-4),9.38,z],.5,.54,skin);
    }
    beam([a-.47,9.4,z],[b+.47,9.4,z],.58,.58,skin);
    for (const t of [.22,.51,.77]) {
      const x=a+(b-a)*t, h=t===.51 ? 4.22 : 5.4;
      turned(x,z,h,.96,[[h+.25,1.09,frame],[h+.31,1.08,glass]],skin);
      turned(x,z,h+2.24,1.11,[[h+2.43,1.1,frame],[h+3,.22,skin]],frame);
      for (let i=0;i<10;i++) {
        const u=x+Math.cos(i*Math.PI/5), v=z+Math.sin(i*Math.PI/5);
        post(u,v,h+.22,h+2.3,.088,.09,frame);
      }
      drop(x,h+2.33,z,.53,.32);
      rope([[x,h+3,z],[x,9.23,z]],.076);
    }
  }
}

function transept({vault,drop,wheel,beam,post,frame,skin,glass}) {
  // Across the two repeated transepts, put the rose windows on the
  // checkerboard axis and reserve the side chapels for lower rib vaults.
  for (const z of [34,80]) {
    for (const x of [10,23,27,39,43,49,57,61,73]) {
      vault(x,z,2.48,4.87,2.67,true);
      if (x===23 || x===43 || x===61) drop(x,7.34,z,1.74,.32);
    }
    beam([7.5,4.74,z+2.35],[77.1,4.74,z+2.35],.36,.49,skin);
    for (const s of [-1,1]) {
      beam([9,7.37,z+s*1.33],[73.5,7.37,z+s*1.33],.21,.41,frame);
      post(33+3.4*s,z-2.06,4.11,9.1,.61,.37,skin);
      beam([33+s*3.37,9.06,z-2.06],[33,11.86,z-2.06],.39,.4,glass);
    }
    wheel(33,8.37,z-2.04,2.38,12);
  }
}

function banquet({vault,drop,post,beam,rope,frame,skin,glass}) {
  // The two opposed ladders are the only way between the three buffets.
  // Following the swags leads to the next flight on each landing.
  for (const [y,z,from,to] of [[7,25,7,61],[13,13,15,60]]) {
    for (const s of [-1,1]) beam([from,y+5,z+s*2.39],[to,y+5,z+s*2.39],.36,.33,frame);
    for (let x=from;x<=to;x+=9) {
      post(x,z+3.5,y-.12,y+2.53,.41,.47,frame);
      vault(x,z,3.42,y+2.37,3.11,true);
      drop(x,y+5.17,z,1.26,.33);
      if (x+9<=to) for (const s of [-1,1])
        rope([[x,y+5,z+2.39*s],[x+4.5,y+3.64,z+2.39*s],[x+9,y+5,z+2.39*s]],.12,skin);
    }
  }
  for (const [x,z,y] of [[19,34,0],[55,22,6]]) {
    for (const s of [-1,1]) {
      post(x+1.54*s,z+.19,y+.05,y+6.24,.44,.51,frame);
      for (const v of [.24,3.01,6.05]) post(x+1.54*s,z+.19,y+v,y+v+.13,.53,.61,glass);
    }
    beam([x-2.23,y+6.39,z+.19],[x+2.23,y+6.39,z+.19],.36,.52,skin);
    drop(x,y+6.39,z+.19,1.02,.25);
  }
}

export function atmosphereA(id,grid,quads,picture,prepare) {
  const plan=rooms.get(id);
  if (!plan) return;
  const [[x,y,tile],...anchors]=plan;
  if (grid.tile(x,y,0)!==tile) return;
  const kit=fittings(quads,picture,prepare,anchors);
  if (!kit) return;
  switch (id) {
    case 203: return dreams(kit,quads);
    case 207: return tide(kit);
    case 209: return library(kit);
    case 211: case 212: case 213: case 220: return grove(id,kit);
    case 224: return keep(kit);

    case 208: return wine(kit);
    case 210: return trestle(kit);
    case 214: return clock(kit);
    case 216: return racks(kit);
    case 217: return market(kit);
    case 218: return toybox(kit);
    case 219: return ruins(kit);
    case 221: return roofs(kit);
    case 222: return spores(kit);
    case 223: case 228: return ward(id,kit);
    case 225: return cages(kit);
    case 226: return transept(kit);
    case 227: return banquet(kit);
    case 229: return spillway(kit);
  }
}
