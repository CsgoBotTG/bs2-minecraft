import { sample, workshop } from '../../workshop.mjs';
import { wood } from './wood.mjs';

// The long route through 139 loops around the magma lake. Its narrow
// paths and the whale's side chamber must remain usable in both directions.
export function sunkenCity(grid,quads,picture,prepare) {
  if (grid.tile(29,24,0)!==2260 || grid.tile(45,50,2)!==960 || grid.tile(62,44,0)!==2864) return;
  const kit=workshop(quads,picture,prepare), {paint}=kit;
  const stone=paint(97,4,49,6,2,29,25), shadow=paint(119,4,51,22,18,31,30);
  const mint=paint(91,6,97,1,7,31,26), bronze=paint(137,12,103,12,9,22,14);
  const jade=paint(25,4,21,3,1,27,31), crystal=paint(73,4,15,9,6,22,22);
  const weed=paint(117,8,53,6,3,25,27), marble=paint(79,10,85,8,9,22,28);
  const ash=paint(47,4,91,1,0,31,30), moss=paint(101,12,77,12,6,28,24);
  if (!stone || !shadow || !mint || !bronze || !jade || !crystal || !weed || !marble || !ash || !moss) return;
  const tools={...kit,...wood(quads,prepare)};
  const colours={stone,shadow,mint,bronze,jade,crystal,weed,marble,ash,moss};
  const slate=paint(13,12,19,9,7,20,27) ?? ash;
  const basalt=paint(65,6,87,13,8,31,29) ?? stone;
  outcrops(grid,quads,tools,colours);
  vents(grid,quads,tools,colours);
  aqueduct(tools,colours);
  cloister(tools,colours);
  whaleCove(tools,colours);
  cliffs(grid,quads,prepare,{slate,basalt,ash,moss,jade});
}

// The upper halves of the boulders belong to an open tile. The original
// crossed planes project into that approach. Keep the mass and the
// sampled rock colour, inside the actual one- or two-tile footprint.
function outcrops(grid,quads,{crown},{moss}) {
  const remove=new Set();
  function rock(x,z,id,width) {
    for (let i=0;i<width;i++) {
      if (grid.tile(x+i,z,2)!==id+i || grid.tile(x+i,z-1,2)!==id+i-8 ||
          grid.anyPassable(x+i,z) || !grid.anyPassable(x+i,z-1)) return;
    }
    const X=2*x+width,Z=2*z+1,base=width===1?.875:.75;
    const art=quads.filter(q=>!q.solid && !q.detail && q.atlas===0 &&
      Math.abs(q.c[0]-X)<width && Math.abs(q.c[2]-Z)<width &&
      (q.c[1]===base || q.c[1]===base+2));
    if (art.length!==4*width) return;
    for (let i=0;i<width;i++) for (const y of [base,base+2]) {
      const offset=2*i+1-width;
      const a=art.find(q=>q.n[2]===1 && q.c[0]===X+offset && q.c[1]===y && q.c[2]===Z);
      const b=art.find(q=>q.n[0]===1 && q.c[0]===X && q.c[1]===y && q.c[2]===Z-offset);
      if (!a || !b || a.uv[0].some((v,k)=>v!==b.uv[0][k])) return;
    }
    for (const q of art) remove.add(q);
    const front=art.find(q=>q.n[2]===1 && q.c[1]===base && q.c[0]<=X);
    if (width===1) {
      const grey=sample(front,8,3,24,24);
      crown(X,.68,Z,.89,.83,.89,grey,.12);
      crown(X+.1,1.86,Z-.13,.62,.86,.68,grey,-.17);
      crown(X-.08,2.61,Z-.11,.54,.32,.52,moss,.06);
      crown(X-.46,.95,Z+.23,.42,.34,.56,moss,-.05);
    } else {
      const brown=sample(front,9,2,30,24),mirror=id===606?-1:1;
      for (const [u,v,h,w,d] of [[-.94,-.02,2.49,.88,.9],[.29,-.18,3.12,.86,.67],
        [1.21,.12,1.78,.68,.77],[-.12,.48,1.52,.74,.45],[.93,-.49,2.26,.74,.41]]) {
        crown(X+mirror*u,h*.32,Z+v,w,h*.41,d,brown,.09*mirror);
        crown(X+mirror*(u-.02),h*.77,Z+v,w*.88,h*.23,d*.96,brown,-.13*mirror);
      }
    }
  }
  for (const [x,z,id] of [[10,24,604],[16,36,604],[19,32,606]]) rock(x,z,id,2);
  for (const [x,z] of [[38,18],[12,20],[14,25],[11,30],[54,45],[20,46],[28,49],[52,53]]) rock(x,z,545,1);
  let write=0;
  for (const q of quads) if (!remove.has(q)) quads[write++]=q;
  quads.length=write;
}

// Lava remains the original animated atlas, including the glowing rims
// of the chimneys. Only choose sites with a 3x3 patch of closed lava.
function vents(grid,quads,{limb,crown,turned},{stone,ash,shadow,bronze}) {
  const pool=quads.find(q=>q.solid && q.atlas===1 && q.c[0]===59 && q.c[2]===49 && q.n[1]===1);
  if (!pool) return;
  const lava=sample(pool);
  function hot(draw) {
    const first=quads.length;
    draw();
    for (let i=first;i<quads.length;i++) {
      const q=quads[i];
      q.atlas=1;
      q.lit=true;
      delete q.lampGain;
    }
  }
  function site(x,z) {
    for (let u=x-1;u<=x+1;u++) for (let v=z-1;v<=z+1;v++) {
      const floor=grid.tile(u,v,0);
      if (floor<2240 || floor>=2288 || grid.anyPassable(u,v)) return false;
    }
    return true;
  }
  for (const [x,z,h,r] of [[26,15,4.72,.91],[31,17,8.2,1.27],[33,18,5.23,.83],
    [21,19,3.81,.87],[23,20,1.91,.48],[21,26,6.91,1.17],[23,26,4.28,.71],
    [31,27,3.35,.59],[34,27,7.34,1.26],[30,30,3.81,.82],[27,31,5.01,.93]]) {
    if (!site(x,z)) continue;
    const X=x*2+1,Z=z*2+1;
    crown(X,.41,Z,1.91*r,.65,1.81*r,ash,-.26);
    const run=(k,height,size)=>{
      const angle=k*2.07+h;
      const u=X+Math.sin(angle)*r*1.24, v=Z+Math.cos(angle)*r*1.27;
      turned(u,v,-.07,size,[[height*.39,size*.83,stone],[height*.68,size*.76,ash],
        [height-.15,size*.52,shadow],[height,size*.72,stone]],ash);
    };
    for (let k=0;k<3;k++) run(k,h*(.31+.19*k),r*(.52+.09*k));
    turned(X,Z,.08,r*1.32,[[h*.4,r*.93,shadow],[h*.67,r*.79,ash],[h-.52,r*.54,stone],
      [h-.27,r*.64,shadow],[h-.14,r*.83,ash],[h,r*.78,bronze]],shadow);
    hot(()=>turned(X,Z,h+.01,r*.62,[[h+.13,r*.51,lava]],lava));
    for (let i=0;i<3;i++) {
      const a=h+i*2.09;
      const at=(d,y,b,w)=>[X+r*d*Math.sin(a+b),y,Z+r*d*Math.cos(a+b),w];
      hot(()=>limb([at(.82,h-.07,0,.067),at(.69,h-.31,.11,.074),
        at(.6,h-.51,.13,.044),at(.76,Math.min(h*.73,h-.91),.21,.019)],lava));
    }
    // Narrower stacks cool into dark, fractured pinnacles. A few bright
    // embers break up the silhouette above the three high vents.
    if (h>=6) for (let i=0;i<5;i++) {
      const d=.12+.074*Math.sin(x+i);
      const a=X+Math.cos(z+i)*.52,b=Z+Math.sin(z+i)*.43,y=h+.55+i*.53;
      hot(()=>limb([[a,y-d,b,d*.67],[a,y,b,d],[a,y+d,b,.03]],lava));
    }
  }
}

// Two surviving spans of the aqueduct turn at right angles before the
// crossing. The lower storey opens all the way to both existing walls.
function aqueduct({limb,turned,face,post}, {jade,stone,mint,bronze,shadow,crystal}) {
  for (const [x,z,dx,dz,span,top] of [[115,44.87,1,0,9,11.23],[102.93,65.51,0,1,8.74,10.21]]) {
    const p=(d,y,v,r)=>[x+dx*d+dz*v,y,z+dz*d-dx*v,r];
    const pier=(s,a,b,r,m)=>limb([p(s,a,0,r),p(s,b,0,r)],m,8);
    for (const s of [-1,1]) {
      const u=s*(span+.86), [a,,b]=p(u,0,0);
      turned(a,b,.08,1.05,[[.48,1.08,shadow],[.87,.93,jade],[3.1,.9,stone],
        [3.43,1.33,jade],[3.71,1.42,mint],[4.28,1.47,shadow],
        [top+.12,1.19,jade],[top+.5,1.52,stone],[top+.77,1.59,bronze],
        [top+1.03,1.37,shadow],[top+2.13,1.21,jade],[top+3.9,.23,stone]],bronze);
      // Two visible orders of stone. The narrow brass ribs are inset
      // from the inner rim and echo the keel of the wreck in the bay.
      for (const [o,r,mat] of [[0,.94,jade],[-.73,.13,mint],[.73,.13,mint]]) {
        const path=[];
        for (let i=0;i<=8;i++) {
          const t=i*Math.PI/16;
          path.push(p(s*span*Math.cos(t),3.76+(top-5.51)*Math.sin(t),o,r));
        }
        limb(path,mat,8);
      }
      for (let i=1;i<=4;i++) {
        const d=s*span*i/5,base=3.76+(top-5.51)*Math.sqrt(1-(i/5)**2);
        pier(d,base+.23,top-.06,.27,stone);
      }
      for (const t of [-1,1]) {
        const [X,,Z]=p(s*(span-.76),0,.91*t);
        post(X,Z,4.33,top+.03,.41,.41,shadow);
        face(p(s*(span-.76),5.23,1.13*t).slice(0,3),[-t*dx,0,-t*dz],[0,1,0],[t*dz,0,-t*dx],
          .18,2.66,crystal,true);
      }
      for (const [y,r,mat] of [[top-.49,.41,stone],[top,.59,jade],[top+.52,.26,mint]]) {
        limb([p(0,y,0,r),p(u,y,0,r)],mat,8);
      }
    }
    for (const t of [-1,1]) {
      const at=(d,r,w)=>p(r*Math.cos(d),top-1.49+r*Math.sin(d),t*.96,w);
      limb(Array.from({length:17},(_,i)=>at(i*Math.PI/8,1.07,.159)),bronze,6);
      limb([p(0,top-1.49,.8*t,.64),p(0,top-1.49,1.17*t,.51)],crystal,8);
    }
  }
}

// The blind western wall of the crater is punctuated by a staggered
// arcade. The sea has claimed its upper floor, leaving only half arches.
function cloister({limb,post,face,turned},{mint,jade,bronze,shadow,stone,weed}) {
  for (const [x,z,h] of [[17.35,40.91,11.6],[17.35,46.1,14.1],[17.35,51.44,9.68],
    [19.35,57.9,13.73],[19.35,63.56,10.25],[17.31,66.97,9.78]]) {
    turned(x,z,.02,.83,[[.42,.86,stone],[.59,.88,mint],[.79,.75,shadow],
      [3.17,.73,jade],[3.43,.97,bronze],[3.62,.99,shadow],[h-.53,.87,stone],
      [h-.18,1.16,jade],[h,1.12,mint]],jade);
    for (const s of [-1,1]) {
      limb([[x+.79,3.42,z,.29],[x+.94,5.53,z+s*.19,.33],
        [x+1.14,6.76,z+s*1.12,.27],[x+1.25,7.4,z+s*2.99,.22]],jade,6);
      limb([[x+.61,h-.34,z,.17],[x+1.26,h-.96,z+s*.55,.14],
        [x+1.38,h-1.13,z+s*1.86,.065]],weed,6);
    }
  }
  for (const [x,z] of [[18,43.27],[18,48.76],[20,60.91]]) {
    const panel=(d,y,w,h,m,lit=false)=>face([x+d,y,z],[0,0,-1],[0,1,0],[1,0,0],w,h,m,lit);
    panel(.05,.46,4.16,6.52,shadow);
    for (const a of [-1,0,1]) {
      const v=z+1.24*a;
      for (const t of [-1,1]) limb([[x+.14,.66,v+t*.48,.064],[x+.16,4.29,v+t*.48,.079],
        [x+.17,5.05,v,.073]],stone);
      face([x+.18,1.06,v],[0,0,-1],[0,1,0],[1,0,0],.27,3.31, jade,true);
      post(x+.13,v,.62,.87,.19,1.16,bronze);
    }
    panel(.13,5.52,3.95,.12,mint);
    panel(.17,5.69,2.19,.11,bronze);
  }
}

// The whale encounter occupies the middle of the eastern chamber.
// Set the chambered shell in the back wall above the ledge, leaving
// all six blocks of clearance below it for the event and its approach.
function whaleCove({limb,crown,turned}, {bronze,stone,marble,moss,crystal,weed}) {
  const spiral=(i,d,w)=>{
    const t=i*Math.PI/12, r=d*(.45+4.63*(i/43)**2);
    return [124+r*Math.cos(t),9.34+r*Math.sin(t),82.63+.22*d,w];
  };
  limb(Array.from({length:44},(_,i)=>spiral(i,1,.11+i*.004)),marble,6);
  for (let i=21;i<=43;i+=2) {
    const end=spiral(i,1,.077), root=spiral(Math.max(0,i-24),1,.13);
    const [x,y,z]=spiral(i-2,.68,.125);
    limb([root,[x,y,z+.58,.12],end],bronze,6);
  }
  limb([[124,9.34,80,.68],[124,9.34,82.68,.51],[124,9.34,83.31,.36]],crystal,8);
  for (const s of [-1,1]) {
    limb([[124+s*10.15,7.21,81.77,.86],[124+s*6.64,8.72,82.32,.68],
      [124+s*4.31,12.47,82.13,.59],[124+s*2.44,14.42,82.39,.49],
      [124,15.34,82.5,.41]],stone,8);
    for (let i=0;i<3;i++) {
      const d=4.17+i*1.63;
      limb([[124+s*d,11.44-i*1.33,82.11,.42],[124+s*(d+.33),13.08-i*1.33,82,.33],
        [124+s*(d+1.12),13.56-i*1.33,82.44,.074]],weed,6);
    }
  }
  for (const [x,z,h] of [[116.71,81.33,8],[133.79,81.02,10],[139.86,85.53,5.11],
    [138.41,94.54,6.32],[122.91,96.24,8],[108.53,83.37,6]]) {
    crown(x,h+.34,z,1.53,1.33,1.43,stone,.22);
    crown(x,h+1.06,z,1.57,.44,1.49,moss,-.11);
    for (const d of [-1,0,1]) {
      const p=(u,y,r)=>[x+d*.77+u,h+.94+y,z+.29*Math.cos(x+u),r];
      const sign=d || 1,k=1+.21*Math.sin(x*z+d*2.49);
      limb([p(0,0,.24),p(.45*sign,1.18*k,.16),p(.76*sign,1.9*k,.082),
        p(.63*sign,2.51*k,.029)],marble,6);
      limb([p(.38*sign,1.08*k,.11),p(-.15*sign,1.46*k,.08),p(-.23*sign,2.12*k,.031)],marble);
    }
    turned(x,z+.88,h+.96,.17,[[h+1.45,.39,crystal],[h+2.1,.054,stone]],marble);
  }
}

// The source's dark reef is an overhead autotile. Along a cliff its
// bright outline repeats at every storey. Draw the exposed strata once,
// using matching endpoint heights at neighbouring blocks of the wall.
function cliffs(grid,quads,prepare,{basalt,slate,ash,moss,jade}) {
  const height=new Map(), banks=[];
  for (const q of quads) {
    if (!q.solid || q.atlas!==0 || q.c[2]>142 || q.c[0]>92 && q.c[2]<44) continue;
    if (q.n[1]===1 && q.c[1]>=4) height.set(q.c[0]+q.c[2]*150,q.c[1]);
    if (!q.n[1] && q.c[1]===1) banks.push(q);
  }
  const exposed=banks.filter(({c:[x,,z],n:[dx,,dz]})=>{
    const u=(x-dx-1)/2, v=(z-dz-1)/2;
    const bed=grid.tile(u,v,1), top=height.get(x-dx+(z-dz)*150);
    return top && bed>=3440 && bed<3488 && !grid.tile(u,v,2) &&
        grid.anyPassable(u+dx,v+dz) && !grid.anyPassable(u,v);
  });
  const runs=new Set(exposed.map(({c:[x,,z]})=>x+z*150));
  for (const {c:[x,,z],n:[dx,,dz]} of exposed) {
    const top=height.get(x-dx+(z-dz)*150);
    const edge=(s,k)=>{
      const a=x+dz*s, b=z-dx*s;
      const f=Math.sin(.37*a+.49*b)+.48*Math.cos(1.19*a+.8*b);
      const y=[0,.94+.24*f,2.96+.19*f,4.82+.77*f,7.27+.64*f,top][k];
      const d=[.061,.18+.063*f,.066,.34+.14*f,.19-.11*f,.018][k];
      const extra=runs.has(x+2*dz*s+150*(z-2*dx*s))?0:s*d;
      return [a+dx*d+dz*extra,k===5 ? top : Math.min(top-.54,y),b+dz*d-dx*extra];
    };
    const n=top===4?3:top===6?4:5;
    const tint=Math.sin(x*.71+z*.37);
    const faces=x<94 && z<75
      ? [slate,basalt,basalt,tint>.37?slate:basalt,tint>.45?moss:basalt]
      : [slate,ash,ash,tint>.43?slate:ash,tint>.25?jade:basalt];
    for (let i=0;i<n;i++) {
      const high=i===n-1?5:i+1;
      const p=[edge(-1,high),edge(-1,i),edge(1,i),edge(1,high)];
      const [l,t,r,b]=faces[i];
      const slope=(p[1][0]-p[0][0])*dx+(p[1][2]-p[0][2])*dz;
      const gain=i===2 ? .88 : tint>.55 ? .82 : .71;
      quads.push(prepare({p,n:[dx,slope/(p[0][1]-p[1][1]),dz],
        uv:[[l,t],[l,b],[r,b],[r,t]],atlas:0,solid:false,both:false,detail:true,decal:true,lampGain:gain}));
    }
  }
}
