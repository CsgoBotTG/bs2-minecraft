import { workshop } from '../../workshop.mjs';

// Static surfaces in block coordinates, never atlas indices. Sample a wide
// piece of masonry / bark and a contrasting tile for lit glass or metal.
const materials = new Map([
  [230, [[3,12,1],[37,0,25]]], [231, [[7,4,1],[73,4,3]]],
  [232, [[35,12,21],[43,1,20]]], [233, [[28,1,81],[21,0,41]]],
  [234, [[18,5,13],[35,0,15],[9,3,10]]], [235, [[57,12,21],[19,0,13]]],
  [236, [[35,6,17],[41,0,19]]], [238, [[14,3,47],[31,0,3]]],
  [239, [[10,7,1],[49,4,1]]], [240, [[33,4,13],[5,10,21]]],
  [241, [[27,1,32],[27,0,41]]], [242, [[23,4,7],[13,0,37]]],
  [243, [[72,7,55],[71,0,53]]], [244, [[15,1,4],[19,1,10]]],
  [245, [[17,3,8],[35,4,33]]], [246, [[7,4,7],[57,1,12]]],
  [247, [[51,0,29],[33,0,15]]], [249, [[119,5,16],[109,1,18]]],
  [250, [[53,0,83],[59,0,89]]], [251, [[17,1,18],[43,0,45]]],
  [253, [[44,3,15],[11,0,13]]], [254, [[17,1,8],[21,0,9]]],
  [255, [[25,1,10],[19,0,23]]], [256, [[33,6,7],[35,0,17],[32,5,7]]],
  [257, [[31,1,36],[27,0,55]]], [258, [[65,4,19],[11,0,11]]],
  [259, [[79,6,63],[39,0,17]]], [278, [[17,4,25],[19,0,33]]],
  [282, [[7,1,10],[23,0,13]]],
]);

// All additions are scenery. None of the silhouettes take part in floor
// sampling or replace a wall face, even if the wall is a passability mask.
function atelier(quads, picture, prepare, samples) {
  const { paint }=workshop(quads,picture,prepare);
  // On the two overgrown streets the original sample includes a window
  // or flower box. Prefer the adjacent plain bond for the long ribs.
  const stone=(samples[2] && paint(...samples[2],4,4,28,28)) ?? paint(...samples[0],4,4,28,28);
  const trim=paint(...samples[1],5,5,27,27);
  if (!stone || !trim) return;
  const leaf=trim.slice(), dark=stone.slice(), glow=trim.slice(), shade=stone.slice();
  const gain=new Map([[leaf,.54],[stone,1],[trim,1.08],[shade,.68],[dark,.36],[glow,1.55]]);
  const { beam, post, face }=workshop(quads,(...args)=>({
    ...picture(...args), material:args[6],
  }),q=>{
    q.lampGain=gain.get(q.material);
    q.lit=q.material===glow;
    return prepare(q);
  });

  // Profiles can lie across a nave or run along its side. Keep the thickness
  // perpendicular to the profile, including the vertical members.
  function plane(x,z,along=false) {
    const at=(u,y,v=0)=>along ? [x+v,y,z+u] : [x+u,y,z+v];
    const bar=(a,b,w,d,mat,v=0)=>{
      if (along) beam(at(...a,v),at(...b,v),d,w,mat);
      else beam(at(...a,v),at(...b,v),w,d,mat);
    };
    const box=(u,lo,hi,w,d,mat,v=0)=>{
      const [X,,Z]=at(u,lo,v);
      post(X,Z,lo,hi,along ? d : w,along ? w : d,mat);
    };
    return {at,bar,box};
  }

  function pendant(x,y,z,size=1) {
    const s=size;
    post(x,z,y-s*.57,y+s*.57,.44*s,.44*s,glow);
    for (const sign of [-1,1]) {
      const h=y+sign*s*.6;
      post(x,z,h-s*.08,h+s*.08,s*.7,s*.7,dark);
      for (const dx of [-1,1])
        post(x+dx*.22*s,z+sign*.22*s,y-s*.58,y+s*.58,.065*s,.065*s,trim);
    }
    post(x,z,y-.95*s,y-.67*s,.15*s,.15*s,trim);
  }

  // Span between two wall faces, with a projecting springer at either end.
  function vault(x,z,r,y,rise,along=false,lit=true) {
    const {bar,box}=plane(x,z,along);
    for (const side of [-1,1]) {
      const u=r*side;
      box(u,y-.56,y+.15,1.28,1.33,shade);
      box(u,y+.15,y+.29,1.45,1.5,trim);
      const curve=[[u,y],[u*.86,y+rise*.48],[u*.54,y+rise*.81],[0,y+rise]];
      for (let i=1;i<curve.length;i++) {
        bar(curve[i-1],curve[i],.59,.92,stone);
        bar(curve[i-1],curve[i],.095,.99,trim);
      }
    }
    box(0,y+rise-.46,y+rise+.48,.8,1.16,shade);
    if (lit) {
      box(0,y+rise-1.42,y+rise-.45,.095,.095,dark);
      pendant(x,y+rise-1.99,z);
    }
  }

  // A framed clerestory window with two lights and a tapered head.
  function window(x,z,y,along=false) {
    const {bar,box}=plane(x,z,along);
    box(0,y,y+3.35,2.94,.38,dark);
    for (const side of [-1,1]) {
      box(side*.5,y+.26,y+2.89,.74,.44,glow);
      box(side*1.38,y-.08,y+3.12,.28,.72,stone);
      bar([side*1.48,y+3.1],[0,y+4.39],.37,.67,trim);
      bar([side*.94,y+2.85],[0,y+3.64],.29,.46,glow);
    }
    box(0,y+1.72,y+1.85,2.46,.49,shade);
    box(0,y-.26,y,3.44,.86,stone);
  }

  function column(x,z,lo,hi,r=.84) {
    post(x,z,lo,hi,r,r,stone);
    for (const base of [lo,hi-.54]) {
      post(x,z,base,base+.54,r*1.32,r*1.32,shade);
      post(x,z,base+.15,base+.27,r*1.42,r*1.42,trim);
    }
  }

  // Circular openwork, also used as a gear on the clock tower.
  function wheel(x,y,z,r,along=false,teeth=false) {
    const {bar,box}=plane(x,z,along);
    const p=(i,R)=>[R*Math.cos(i*Math.PI/8),y+R*Math.sin(i*Math.PI/8)];
    for (let i=0;i<16;i++) {
      bar(p(i,r),p(i+1,r),.36,.52,trim);
      if (i%2===0) bar([0,y],p(i,r),.16,.32,stone);
      if (teeth) bar(p(i,r+.1),p(i,r+.59),.36,.48,shade);
    }
    box(0,y-.36,y+.36,.72,.72,glow);
  }

  // Undersides only: keep overhead navigation and survey shots legible.
  function ceiling(x,z,y,width,depth) {
    for (let u=0;u<width;u+=4) {
      const w=Math.min(4,width-u);
      for (let v=0;v<depth;v+=4)
        face([x+u+w/2,y,z+v],[1,0,0],[0,0,1],[0,-1,0],w,Math.min(4,depth-v),shade);
    }
  }

  function panel(p,mat,lampGain,lit=false) {
    const [l,t,r,b]=mat;
    const [A,B,C]=p, u=B.map((x,i)=>x-A[i]),v=C.map((x,i)=>x-A[i]);
    const n=[u[1]*v[2]-u[2]*v[1],u[2]*v[0]-u[0]*v[2],u[0]*v[1]-u[1]*v[0]];
    quads.push(prepare({p,n,uv:[[l,t],[l,b],[r,b],[r,t]],atlas:0,solid:false,
      detail:true,decal:true,both:true,lampGain,lit}));
  }

  return {panel,leaf,ceiling,stone,dark,shade,glow,trim,plane,beam,post,face,pendant,vault,window,column,wheel};
}

// A coffer follows each facet of the vault soffit. Light bands are set
// into the long edges and the alternating panels use different cuts of
// the same stone. Join the two end tympana behind the bronze wheels.
function goldenVault({face,post,beam,shade,stone,dark,trim,glow}) {
  const ribs=[30.6,36.1,41.9,47.4];
  for (const s of [-1,1]) {
    const curve=[[s*12.99,9.57],[s*11.08,12.16],[s*6.96,13.98],[0,15.11]];
    for (let i=1;i<curve.length;i++) {
      const [u,y]=curve[i-1],[U,Y]=curve[i];
      const length=Math.hypot(U-u,Y-y), dx=(U-u)/length, dy=(Y-y)/length;
      // Inward facing, including on the mirrored half of the ceiling.
      const n=[-s*dy,s*dx,0], right=[dx,dy,0], along=[0,0,-s];
      const at=(d,z,t)=>[29+u+dx*d+n[0]*t,y+dy*d+n[1]*t,z];
      const strip=(d,z,w,h,t,mat,lit=false)=>
        face(at(d,z+s*h/2,t),right,along,n,w,h,mat,lit);
      for (let j=1;j<ribs.length;j++) {
        const z=(ribs[j]+ribs[j-1])/2, depth=ribs[j]-ribs[j-1];
        strip(length/2,z,length+.03,depth+.03,-.04,shade);
        const count=i===3 ? 2 : 1, width=length/count;
        for (let k=0;k<count;k++) {
          const d=width*(k+.5);
          strip(d,z,width-.22,depth-1.01,.011,dark);
          strip(d,z,width-.54,depth-1.39,.022,stone);
          for (const sign of [-1,1]) {
            strip(d+sign*(width*.5-.18),z,.073,depth-1.13,.032,trim);
            strip(d,z+sign*(depth*.5-.59),width-.37,.073,.032,trim);
          }
          strip(d,z,.49,.49,.055,trim);
          strip(d,z,.19,.19,.071,glow,true);
        }
      }
      for (const z of [29.94,48.06]) {
        // Narrow strips track the rise and avoid a rectangular wall poking
        // through the curved outline when viewed from above.
        const count=Math.ceil(Math.abs(U-u)*1.5);
        for (let j=0;j<count;j++) {
          const f=(j+.5)/count;
          post(29+u+(U-u)*f,z,9.34,y+(Y-y)*f+.13,Math.abs(U-u)/count,.46,shade);
        }
        beam([29+u,y-.28,z],[29+U,Y-.28,z],.16,.6,trim);
      }
    }
  }
}

// Gilded reliquary. Keep the two original pairs of statues in front of
// the frieze. The one-sided soffits do not cover the chest group from above.
function reliquary(a) {
  const {post,column,window,vault,wheel,shade,dark,trim}=a;
  for (const s of [-1,1]) {
    const x=29+s*13.35, z=39+s*9.35;
    post(x,39,4,9.4,.7,18,shade);
    post(29,z,4,9.4,27.4,.7,shade);
    for (const [lo,hi,mat] of [[3.89,4.26,dark],[4.26,4.38,trim],[9.3,9.65,trim]]) {
      post(x,39,lo,hi,1.04,18,mat);
      post(29,z,lo,hi,27.8,1.04,mat);
    }
    for (const u of [19.3,25.7,32.3,38.7]) window(u,z-s*.47,4.62);
    for (const v of [33.15,39,44.85]) window(x-s*.47,v,4.62,true);
    for (const u of [22.5,29,35.5]) column(u,z-s*.52,3.98,9.95,.77);
  }
  for (const z of [30.6,36.1,41.9,47.4]) {
    for (const x of [16.34,41.66]) column(x,z,3.98,9.98,1.03);
    vault(29,z,12.66,9.55,5.35,false,z===36.1 || z===41.9);
  }
  goldenVault(a);
  wheel(29,11.72,30.56,1.87);
  wheel(29,11.72,47.44,1.87);
  for (const x of [22.1,35.9]) post(x,39,13.66,13.99,.39,17.4,dark);
}

// Coffin galleries. The lowest openings are only one tile wide. Stack
// the masonry on the existing ledges, leaving the transverse passages
// clear below the windows and the central spine unobstructed.
function catacomb({ceiling,vault,column,post,shade,stone,trim,window}) {
  ceiling(13,39,14.24,32,24);
  ceiling(22,63,10.72,14,48);
  ceiling(13,111,14.24,32,9);
  // At z=79 the west foot was over the aisle and the east one above a low tomb.
  for (const z of [67,73,77,85,91,97,103,109]) {
    const radius=z<80 ? 1.66 : 3.76;
    for (const s of [-1,1]) column(29+s*radius,z,3.96,7.58,.65);
    vault(29,z,radius,7.2,z<80 ? 1.86 : 3.35,false,z>80);
  }
  for (const x of [23,35]) {
    post(x,87,4,10.78,1,48,shade);
    for (const z of [68,75,83,89,95,103,109]) window(x+(x<29 ? .58 : -.58),z,5.2,true);
    for (const y of [4.15,9.79]) post(x,87,y,y+.22,1.44,48,trim);
  }
  for (const x of [25,29,33]) post(x,87,10.45,10.79,.31,48,stone);
  for (const z of [44,53,61,115]) vault(29,z,14.57,8,6,false,z!==115);
  post(29,63,9.22,14.32,30,.37,shade);
  post(29,111,10.64,14.32,30,.37,shade);
}

// Green salon: a gallery of brass and green stone sits on the shelves.
// Align the feet to the stepped edge of the stacks rather than drawing
// a straight wall through the return aisle.
function salon({ceiling,post,stone,shade,trim,vault,column,window,wheel}) {
  ceiling(66,64,14.48,39,24);
  for (const x of [72,80,88,96,104]) {
    for (const z of [65.7,84.45]) column(x,z,4,10.16);
    vault(x,75.08,9.38,9.62,4.6,true);
  }
  for (const z of [65.7,84.45]) {
    const s=z<75 ? 1 : -1;
    post(86,z,4,14.42,39,.62,stone);
    post(86,z,9.8,10.06,39,.96,trim);
    post(86,z,4,4.36,39,1.23,shade);
    for (const x of [68,76,84,92,100]) window(x,z+s*.52,5.15);
  }
  // A deep shelf returns the clerestory to the lower bookcases, even
  // where their diagonal footprint steps back by a full tile.
  post(85,67,3.94,4.15,36,3.61,shade);
  post(85,85.57,3.94,4.15,36,4.2,shade);
  post(67.17,75.12,4,14.44,.64,19,shade);
  for (const z of [68,72,76,80,84]) post(86,z,14.17,14.58,39,.28,trim);
  wheel(68.65,9.3,77,3.72,true);
  post(68,77,8.95,9.65,1.92,.7,trim);
  ceiling(85,10,13.4,30,29);
  for (const z of [16,24,32]) vault(100,z,14,7.6,5.6);
  ceiling(89,44,9.59,35,10);
  for (const x of [94,106,118]) vault(x,49,3.49,6.38,2.87,true);
}

// Bent trees at the edges of the path. Foliage is built in tiers around
// the branches, with hanging strings of light instead of solid leaf walls.
function tree(a,x,z,foot,h,side,along=false,moss=false) {
  const {bar,box,at}=a.plane(x,z,along);
  const k=h/9;
  const lean=(x+3*z)%5;
  const joint=[side*(.29+.21*lean)*k,foot+h*(.41+lean*.049)];
  bar([0,foot],joint,1.24*k,1.45*k,a.shade);
  for (const s of [-1,1]) {
    const branch=[s*2.44*k,foot+h*(s===side ? .82 : .91)];
    bar(joint,branch,.68*k,.85*k,a.stone);
    bar(branch,[s*4.2*k,branch[1]+.7],.33*k,.42*k,a.shade);
    box(branch[0],branch[1]+.2,branch[1]+1.28*k,5.02*k,3.19*k,a.dark);
    box(branch[0]+s*.38,branch[1]+1.28*k,branch[1]+2.19*k,3.37*k,2.84*k,moss ? a.leaf : a.stone);
    if (moss) {
      const under=branch[1]+.11;
      box(s*3.6*k,under,under+.64*k,2.23*k,3.8*k,a.leaf);
      box(s*2*k,under+.61*k,under+1.36*k,2.65*k,4.02*k,a.leaf);
      box(s*2*k,under+1.21*k,under+1.75*k,1.82*k,3.74*k,a.trim);
      for (const d of [1.26,2.36,3.28,3.96]) {
        const l=.32+((x+z+d*2.17)%2)*.61;
        box(s*d*k,under-l,under+.27,.12,.19,a.leaf,1.37*k);
      }
    }
    for (const d of [1,2,3]) {
      const u=s*(d+.8)*k, y=branch[1]-(d===2 ? 2.22 : 1.04)*k;
      box(u,y,branch[1]+.29,.075,.085,a.shade,k);
      if (d===2) {
        const [X,Y,Z]=at(u,y,k);
        a.post(X,Z,Y-.28,Y,.2,.2,a.glow);
      }
    }
  }
  box(0,foot+h,foot+h+1.36*k,5.48*k,4.48*k,moss ? a.leaf : a.shade);
  if (moss) box(0,foot+h+1.32*k,foot+h+1.89*k,3.37*k,2.91*k,a.trim);
}

function forest(id,a) {
  // Anchors in the banks of the original clearings, not the jump islands.
  const groves={
    230:[[9,11,12,8],[23,5,6,11],[39,7,12,8],[51,19,12,10],[5,35,12,9],[43,45,4,9],[17,51,12,10],[33,65,6,8]],
    232:[[15,17,6,11],[27,25,12,9],[43,21,12,9],[51,11,8,8],[13,35,12,8],[21,37,12,9],[15,55,12,10],[41,61,12,9],[25,81,12,9]],
    241:[[5,13,12,9],[19,17,12,11],[41,11,12,9],[7,31,4,8],[39,45,4,9],[11,53,4,10],[31,61,6,8],[9,75,4,12],[27,95,6,8]],
    254:[[7,9,4,11],[17,5,4,9],[25,3,4,12],[35,5,4,10],[45,7,4,8],[55,5,4,10],[59,17,4,12],[59,33,4,9],[59,47,4,8],[7,47,4,11],[5,19,4,9],[3,17,4,10],[25,59,4,11],[45,59,4,8]],
    257:[[17,31,4,11],[37,29,4,9],[53,37,12,10],[63,53,12,9],[23,61,4,12],[47,67,4,10],[9,71,4,8],[51,89,4,11],[35,93,4,9],[63,111,4,10]],
  };
  groves[id].forEach(([x,z,base,height],i)=>tree(a,x,z,base,height,i%2 ? -1 : 1,(x<7 || (x>=51 && z>7) || (i%3===2 && z>7 && z<56)),id===254 || id===257));
}

// The ruined towns have quite different street plans. Raise only the
// surviving corners, so the view down each side street remains open.
function belfry(a,x,z,y,h) {
  const {post,stone,shade,dark,trim,glow}=a;
  post(x,z,y,y+h,2.82,2.82,stone);
  post(x,z,y+h-.28,y+h+.31,3.38,3.38,dark);
  post(x,z,y+h+.31,y+h+.5,3.55,3.55,trim);
  for (const i of [-1,1]) for (const j of [-1,1])
    post(x+i*1.24,z+j*1.24,y+h+.5,y+h+3.19,.36,.36,shade);
  post(x,z,y+h+1,y+h+3.19,.82,.82,glow);
  post(x,z,y+h+.92,y+h+1.18,1.43,1.43,trim);
  for (let i=0;i<5;i++) {
    const r=4-i*.76;
    post(x,z,y+h+3.18+i*.63,y+h+3.81+i*.63,r,r,i%2 ? shade : dark);
  }
  post(x,z,y+h+6.32,y+h+7.55,.15,.15,trim);
}

function town(id,a) {
  // [tile x, tile z, original roof in blocks, parapet height]
  const sites={
    234:[[7,8,6,3],[30,5,4,6],[39,11,4,4],[14,17,6,4],[33,26,4,3]],
    235:[[3,8,4,4],[12,11,4,5],[27,11,12,3],[23,17,4,3],[9,29,8,6]],
    236:[[10,11,6,6],[26,11,6,6],[33,17,6,3],[6,23,6,4],[24,23,6,4]],
    240:[[4,5,4,4],[14,8,4,5],[20,8,4,5],[25,11,4,3],[12,20,4,4]],
    242:[[8,8,4,4],[19,8,4,6],[33,14,8,4],[21,20,4,4],[15,29,4,5],[31,32,4,3]],
    256:[[6,22,4,3],[14,7,6,7],[27,12,6,4],[48,17,6,4],[56,7,10,6],[84,22,4,3]],
    282:[[8,11,10,4],[22,11,10,4],[7,17,10,2],[23,17,10,2],[7,32,4,3],[24,32,4,3]],
  };
  for (const [x,z,y,h] of sites[id]) belfry(a,x*2+1,z*2+1,y,h);
  if (id===234) {
    // Both feet used to hang over the lane. The next row has staggered
    // roofs at 6 and 8 blocks, with a clear span over the bend.
    a.column(31,37,6,8.25);
    a.vault(48,37,17,8.25,6);
  }
  if (id===235) {
    // Span the two actual roof courses. The alley continues under the arch.
    a.column(17,15,6,8.88);
    a.column(17,31,4,8.88);
    a.vault(17,23,8,8.8,5.1,true);
  }
  if (id===236) {
    a.vault(37,23,16,10.16,5.9);
    a.vault(31,47,18,9.13,5.61);
  }
  if (id===240) a.vault(35,17,6,8.8,3.41);
  if (id===242) {
    a.vault(28,17,11,8,6);
    a.wheel(39,11.6,19.1,2.27);
  }
  if (id===256) {
    // The eastern abutment is two blocks south of the old span.
    a.column(107,27,6,10.12,1.08);
    a.vault(83.5,27,23.5,10,6);
    // Bridge the recessed eaves at x=165 to the next full-height course.
    a.vault(141,15,28,10,7);
  }
  if (id===282) {
    a.vault(31,35,16,11.56,5.1);
    for (const x of [17,21]) {
      a.column(x,40.9,7,9.5,.72);
      a.pendant(x,10.29,40.9,.92);
    }
    // Seat the clerestory on the roof behind the gallery. The projecting
    // sill catches the two jambs, the dark gable backs the pointed light.
    a.post(31,29.89,9.92,10.29,4.76,1.66,a.shade);
    a.post(31,29.89,10.29,13.63,3.8,1.2,a.stone);
    for (const s of [-1,1]) {
      a.beam([31+s*2.15,13.46,29.89],[31,15.46,29.89],.36,1.48,a.shade);
      a.post(31+s*.58,29.89,13.6,14.18,1.17,1.18,a.stone);
    }
    a.post(31,29.89,14.16,14.79,1.16,1.18,a.stone);
    for (const x of [29.73,32.27]) {
      a.post(x,30.2,9.12,10.18,.41,.48,a.shade);
      a.beam([x,9.21,30.16],[x,10.14,30.86],.31,.27,a.stone);
    }
    a.window(31,30.62,10.43);
  }
}

// Faceted hoods and ice spears. The tapered faces are not parallelograms,
// so they are details only, never passed to solid face sampling.
function facets(prepare,quads) {
  return function(x,z,levels,n=6) {
    for (let j=1;j<levels.length;j++) {
      const [lo,r]=levels[j-1], [hi,R,material,gain=1,lit=false]=levels[j];
      const [l,t,u,b]=material;
      for (let i=0;i<n;i++) {
        const point=(a,y,d)=>[x+Math.sin(a*2*Math.PI/n)*d,y,z+Math.cos(a*2*Math.PI/n)*d];
        const angle=(i+.5)*2*Math.PI/n;
        quads.push(prepare({
          p:[point(i,hi,R),point(i,lo,r),point(i+1,lo,r),point(i+1,hi,R)],
          n:[Math.sin(angle),(r-R)*Math.cos(Math.PI/n)/(hi-lo),Math.cos(angle)],
          uv:[[l,t],[l,b],[u,b],[u,t]],atlas:0,solid:false,decal:true,detail:true,
          both:true,lampGain:gain,lit,
        }));
      }
    }
  };
}

function sporeBank(a,shape) {
  for (const [x,z,base,h] of [[3,10,4,9],[3,24,4,6],[3,34,4,11],[3,45,4,8],
    [16,57,4,9],[45,57,4,6],[59,57,4,11],[73,44,4,8],[73,30,4,10],
    [73,20,8,5],[56,3,4,8],[34,3,4,12],[20,3,4,7]]) {
    const y=base+h, cap=Math.min(3,h*.37);
    shape(x,z,[[base,.85],[y-1,.39,a.stone],[y,cap,a.trim,1.15,true],
      [y+.87,cap*.91,a.stone,.58],[y+2.14,.04,a.stone]],8);
    for (const side of [-1,1]) {
      const u=x+side*cap*.58;
      a.post(u,z,y-2.35,y-.31,.061,.061,a.shade);
      a.post(u,z,y-2.51,y-2.28,.16,.16,a.glow);
    }
  }
}

function ice(id,a,shape) {
  const groups=id===238 ?
    [[7,19],[15,7],[39,11],[37,19],[29,49],[41,41],[7,45],[47,49]] :
    [[17,23],[21,31],[35,31],[37,21],[19,19],[37,35],[31,37]];
  groups.forEach(([x,z],i)=>{
    const h=6+(i*3)%7;
    for (const s of [-1,0,1]) {
      const H=h*(s===0 ? 1 : s<0 ? .64 : .47), r=s ? .6 : 1.24;
      shape(x+s*1.49,z+s*s*.85,[[-.2,r],[H*.7,r*.73,a.stone,.88],
        [H*.79,r*.69,a.trim,1.21,true],[H,.04,a.trim]],5);
    }
  });
}

// The two water routes have no enclosing wall. Set masts outside the
// islands, with staggered sails and a pair of stays running to the feet.
function mast(a,x,z,h,along) {
  const {bar,box,at}=a.plane(x,z,along);
  box(0,-.32,h,.49,.49,a.shade);
  box(0,h*.78,h*.78+.34,9,.39,a.dark);
  for (const s of [-1,1]) {
    bar([0,h-.4],[s*4.24,h*.8],.12,.12,a.trim);
    bar([s*4.24,h*.8],[0,1.63],.09,.09,a.stone);
    // Each seam belongs to both adjoining cloth panels. The head runs
    // through the yard, and the wind fills the middle of the sail.
    const seams=[.12,.56,.78,.62,.34].map((depth,i)=>{
      const y=h*.78-i*1.31;
      return [at(s*.35,y,depth),at(s*(3.74-i*.25),y,depth)];
    });
    for (let i=1;i<seams.length;i++) {
      const [A,B]=seams[i-1], [C,D]=seams[i];
      a.panel([A,C,D,B],i===2 ? a.trim : a.stone,i===2 ? 1.08 : 1);
    }
  }
  a.pendant(x,h+.81,z,.92);
}

function sails(id,a) {
  const sites=id===245 ?
    // Water here is a parallax outside the riverbanks. Anchor to the
    // six blocked pilings instead of leaving stumps in empty cells.
    [[9,17,10],[37,17,12],[45,23,11],[13,45,14],[51,51,11],[31,65,10]] :
    [[21,27,15],[52,22,10],[82,38,13],[50,58,16],[85,65,14],
      [31,76,13],[79,87,10],[13,95,16],[12,84,12],[81,100,14]];
  sites.forEach(([x,z,h],i)=>mast(a,x,z,h,i%3!==1));
}

// Ember shafts rise from the wall, their slits visible from both ends of
// the lava channel. Vary the stack height with the bank, not with a roll.
function furnace(id,a,shape) {
  const stacks={
    243:[[24,32,4,7],[42,37,4,8],[26,42,4,9],[39,42,4,9],[34,47,4,6],[48,42,4,6]],
    255:[[6,8,4,6],[18,8,4,6],[6,17,4,10],[18,17,4,10],[10,23,4,4],[14,23,4,4]],
    258:[[7,11,4,6],[8,14,4,5],[17,17,4,7],[24,17,4,7],[31,11,4,9],
      [9,23,4,6],[14,26,4,8],[19,29,4,8],[13,32,4,6],[18,32,4,6]],
    259:[[5,8,6,7],[34,11,6,8],[29,32,6,10],[36,35,6,7],[27,38,6,6],[30,47,6,9]],
  };
  for (const [u,v,y,h] of stacks[id]) {
    const x=u*2+1,z=v*2+1;
    shape(x,z,[[y,1.62],[y+h,.87,a.stone],[y+h+.18,1.23,a.trim,1.48,true],
      [y+h+.81,1.1,a.stone,.63],[y+h+.93,.12,a.trim,1.48,true]],8);
    for (const side of [-1,1]) {
      a.beam([x,y+1.38,z+side*1.26],[x,y+h-.37,z+side*.89],.17,.31,a.glow);
    }
  }
  if (id===243) {
    a.vault(66,85,13,11.43,4.6);
    a.wheel(69,10.4,93.41,3.44,false,true);
  }
  if (id===255) {
    a.vault(25,17,12,9.28,4.8);
    a.vault(25,35,12,12.33,5.71);
  }
  if (id===258) {
    for (const x of [19,45]) a.column(x,37,4,9.44,1.14);
    a.vault(32,37,13,9.3,4.51);
    a.vault(32,65,5,9.42,3.71);
  }
  if (id===259) {
    for (const [x,z,h] of [[21,35,8],[47,49,6],[21,61,11],[37,73,5],[49,33,9]]) {
      shape(x,z,[[-.2,.89],[h*.6,.53,a.stone],[h*.64,.56,a.trim,1.37,true],[h,.02,a.stone]]);
    }
  }
}

function ribcage(a) {
  a.ceiling(5,4,11.38,45,36);
  for (const x of [5.3,49.46]) {
    a.post(x,22,4,11.45,.67,36,a.shade);
    for (const z of [9,15,22,30,35]) a.column(x,z,4,11.39,1.05);
  }
  for (const z of [4.25,39.84]) {
    a.post(27,z,4,11.48,45,.68,a.shade);
    for (const x of [11,19,27,35,43]) a.window(x,z+(z<20 ? .43 : -.43),5.31);
  }
  // Ribs curve away from the only crossing through Bruno's cell, then fold
  // back towards the spine high above the approaches to the central chamber.
  for (const [z,r] of [[13,14],[18,8],[23,6],[32,9],[37,8]]) {
    const {bar}=a.plane(27,z);
    for (const s of [-1,1]) {
      bar([s*r,4.11],[s*r*.91,7.42],1.29,1.5,a.stone);
      bar([s*r*.91,7.42],[s*r*.59,9],1.15,1.32,a.trim);
      bar([s*r*.59,9],[0,10.4],.77,1.14,a.trim);
      bar([s*r*.54,9.1],[s*r*.49,7.94],.19,.39,a.glow);
    }
    a.post(27,z,9.34,11.42,1.74,2.18,a.shade);
  }
  a.post(27,25,10.1,10.77,.86,24,a.stone);
}

function hotel(a) {
  a.ceiling(10,10,10.97,52,14);
  // Preserve the repeated five-tile partition spacing at the guest rooms.
  for (const x of [13,23,33,43,53,63]) {
    for (const z of [10.7,23.14]) a.column(x,z,4,7.56);
    a.vault(x,16.92,6.22,7.11,3.64,true);
  }
  for (const z of [10.7,23.14]) {
    a.post(38,z,4,7.04,51,.58,a.shade);
    for (const x of [18,28,38,48,58]) a.window(x,z+(z<15 ? .46 : -.46),4.47);
  }
}

function orrery(a) {
  // A radial halo faces the northern door. The smaller hoops recede along
  // the stepped terraces of the pyramid.
  for (const [z,r,y] of [[17,2,10],[29,8,8],[41,14,7],[53,20,6]]) {
    for (const s of [-1,1]) a.column(35+s*r,z,4,y);
    a.vault(35,z,r,y,2+.32*r,false,z>20);
  }
  // Carry the halo on the nearest pair of pillars, over the door sightline.
  a.post(35,17,7.99,8.39,4.27,.41,a.shade);
  a.post(35,16.45,7.95,8.43,.48,1.32,a.trim);
  a.wheel(35,8.19,15.94,3.58);
}

function clockworks(a) {
  // The two interlocking wheels share a carrier frame behind the teeth.
  for (const x of [10.5,18.88,25.2]) {
    a.column(x,17.46,4,10.2,.76);
    a.beam([x,6.75,17.46],[x+2.14,9,17.46],.29,.39,a.trim);
  }
  a.post(18.14,17.46,8.59,9.38,18.28,.77,a.stone);
  for (const [x,y,z,r,along] of [[14.4,9,19.55,4,false],[23.2,8.35,19.54,3.6,false],
    [34.2,10.3,28,5,true],[39,10.52,36.44,4.76,false],[33,9.47,59,3.65,true],
    [49,8.74,64.53,4.13,false]]) {
    a.wheel(x,y,z,r,along,true);
    const {box}=a.plane(x,z,along);
    box(0,y-.43,y+.43,.88,3.96,a.shade,-.95);
    box(0,y-r-.46,y+r+.47,.42,.52,a.stone,-.84);
    box(0,y-r-.46,y+r+.47,.42,.52,a.stone,.84);
  }
  // The two southern wheels clear the walls below. Carry their axles
  // on the raised return and the parapet behind the last landing.
  a.post(32.16,60.5,4,9.62,.49,.51,a.shade);
  a.post(32.16,59.75,9.19,9.66,.48,1.72,a.trim);
  a.post(47.34,63.69,4,8.85,.56,.52,a.shade);
  a.post(48.17,63.69,8.53,8.89,2.1,.46,a.trim);
  a.vault(27,20,10,10,4);
  for (const [x,z,y] of [[28,35,8],[26,51,4]]) {
    for (const s of [-1,1]) a.column(x+s*9,z,y,10.1);
    a.vault(x,z,9,10,4);
  }
}

// The edge of these maps used to be a perfectly straight line of water
// against the void. Use only the outer bank, preserving the playable
// islands, ice bridges and the two routes around the lava.
function shore(id,grid,a) {
  const {stone,trim,panel}=a;
  const ice=id===238 || id===239, hot=id===259;
  const W=2*grid.w,H=2*grid.h;
  // Peaks read in order along the north, east, south and west banks.
  const coast={
    230:[[12,17,20,17,15,14,17,21,19,16,12],[12,13,16,15,20,19,15,17,20,16,12],
      [12,17,13,19,17,12,14,22,20,12],[12,19,17,15,20,22,16,17,19,14,12]],
    232:[[12,16,19,14,17,21,23,18,13,17,12],[12,15,17,20,13,18,21,16,14],
      [14,20,17,18,22,16,20,18,13],[14,18,12,17,23,14,12,17,18,12]],
    231:[[6,8,7,12,10,9,7,5,7,12,11,7,6],[],[6,11,10,8,6,5,5,8,10,11,7,6,5],[7,9,8,6,9,10,14,12,7,7]],
    238:[[8,6,11,14,13,10,6,5,3,6,12,16,12,8,6],[6,3,5,8,11,7,8,12,8,4,5],
      [5,7,14,9,8,4,3,5,9,8,10,6,5],[5,8,9,7,12,18,13,10,11,6,8]],
    239:[[6,9,10,7,6,8,4,7,11,13,8,7],[],[8,9,5,11,15,13,11,8,5,8],[]],
    242:[[4,3,5,8,10,9,5,3,4,6,8,7,4],[],[4,7,5,3,2,4,8,9,12,9,4,3],[]],
    245:[[4,7,8,4,3,3,5,9,11,6,4],[4,6,7,5,3,2,2,4,7,5,3],[],[6,9,12,7,4,2,3,5,5,4,6]],
    250:[[5,9,12,7,6,4,4,9,10,14,9,7,6,4],[4,3,2,5,7,12,10,6,7,9,5,4,3,6,8],
      [7,5,6,10,8,5,4,6,8,7,6,4,8],[5,8,11,14,8,7,5,6,11,7,3,4,9,7,5,7]],
    254:[[9,13,10,9,11,13,9,11,8,10,13,9,8],[8,7,10,13,11,9,12,8,11,10],
      [9,8,10,11,7,9,11,14,9,8,10],[9,13,11,12,7,9,10,14,12,8,9]],
    259:[[9,7,8,10,9,7,7,9,12,15,11,10,12],[],[13,11,14,10,7,8,5,7,12,16,13,10,7,8],
      [9,14,17,13,10,8,7,10,13,15,9,10,8,11,12,10,13]],
  };
  for (const [side,peaks] of coast[id].entries()) {
    const length=side%2 ? H : W;
    const point=(u,y,d)=>side===0 ? [u,y,d] : side===1 ? [W-d,y,u] :
      side===2 ? [u,y,H-d] : [d,y,u];
    // Recessed top, projecting shoulder and submerged base. Shared edge
    // coordinates keep the folds closed even on the irregular ice cliffs.
    const edges=peaks.map((h,i)=>{
      const u=.19+i*(length-.38)/(peaks.length-1);
      // The dry forest has its lowest tile at zero. Going any lower
      // adds a layer beneath the entire map during voxelization.
      return [point(u,id===230 ? 0 : -.16,1.73),point(u,h*.62,i%2 ? 1.62 : .98),point(u,h,.18)];
    });
    for (let i=1;i<edges.length;i++) {
      const [L,M,T]=edges[i-1], [R,N,U]=edges[i];
      const tone=ice ? 1.39 : hot ? .94 : .74;
      panel([M,L,R,N],id===254 ? trim : stone,(id===254 ? .32 : tone)*(i%2 ? .72 : .97));
      panel([T,M,N,U],ice || id===254 ? trim : stone,tone*(i%3 ? .68 : .85));
      if (hot && i%3===2) {
        const shift=P=>point((side%2 ? P[2] : P[0])-.14,P[1],1.83);
        const s=M=>point((side%2 ? M[2] : M[0])+.19,M[1],1.83);
        panel([shift(M),shift(L),s(L),s(M)],trim,1.9,true);
      }
    }
  }
}

// Original chest sites can become mimics, or be empty after looting. Only
// dress the masonry above the site. The event remains the sole chest art.
function niches(grid,a,quads) {
  if (!grid.map?.events) return;
  const events=[...grid.map.events.values()];
  const levers=events.filter(e=>e.name==='レバー');
  const sides=[[0,-1],[0,1],[-1,0],[1,0]];
  for (const e of events) {
    if (!e.name.startsWith('宝箱') ||
        levers.some(l=>Math.hypot(l.x-e.x,l.y-e.y)<2)) continue;
    const x=2*e.x+1,z=2*e.y+1;
    // Use an actual vertical wall, not the top of a hedge, water, or a
    // standee. Prefer the end of the passage over either side of it.
    const walls=sides.filter(([dx,dz])=>quads.some(q=>q.solid && q.c[1]===3 &&
      q.c[0]===x+dx && q.c[2]===z+dz && q.n[0]===-dx && q.n[2]===-dz));
    if (!walls.length) continue;
    const [dx,dz]=walls.find(([u,v])=>!walls.some(([s,t])=>s===-u && t===-v)) ?? walls[0];
    const {bar,box}=a.plane(x+dx*.91,z+dz*.91,dx!==0);
    const front=-(dx+dz);
    box(0,2.42,3.87,1.29,.18,a.shade);
    box(0,2.38,2.53,1.52,.34,a.dark);
    for (const s of [-1,1]) {
      bar([.52*s,3.12],[0,3.65],.12,.08,a.trim,front*.13);
      bar([.52*s,3.12],[0,2.59],.12,.08,a.trim,front*.13);
    }
    box(0,2.92,3.32,.24,.12,a.glow,front*.15);
  }
}

// Asymmetric edging on dead ends. These are the original side passages
// leading to the caches, not the main door route. A broken light strip at
// the inside corner is visible even before the chest turns into view.
const inlays=new Map([
  [233,[[21,30,21,31],[7,30,7,31],[8,56,10,56]]],
  [234,[[19,12,21,12]]],
  [236,[[5,33,11,33],[11,29,11,32]]],
  [241,[[9,9,10,9]]],
  [242,[[13,21,13,23]]],
  [249,[[8,52,10,52]]],
  [251,[[2,5,2,12],[2,20,2,23]]],
  [257,[[35,51,35,52]]],
  [258,[[4,28,4,29]]],
]);
function edging(id,a,quads) {
  for (const [x,z,endX,endZ] of inlays.get(id) ?? []) {
    for (let i=x;i<=endX;i++) for (let j=z;j<=endZ;j++) {
      const X=2*i+1,Z=2*j+1;
      if (!quads.some(q=>q.solid && !q.ramp && q.c[0]===X && q.c[2]===Z &&
        q.c[1]===0 && q.n[1]===1)) continue;
      const across=x!==endX;
      const u=across ? [1,0,0] : [0,0,1], v=across ? [0,0,-1] : [1,0,0];
      const strip=(height,w,d,mat)=>a.face([X+v[0]*(.74-d*.5),height,Z+v[2]*(.74-d*.5)],
        u,v,[0,1,0],w,d,mat);
      strip(.014,2,.29,a.dark);
      strip(.023,1.72,.072,a.trim);
      strip(.031,.16,.16,a.glow);
    }
  }
}

// Street sections follow runs of exposed wall in the exported mesh.
// Each row gives the axis of the street, the centre of the façade, its
// width, eaves level, number of bays and which side looks into the lane.
function rooftops(id,a) {
  const streets={
    234:[[0,33,9.5,48,4,4,1],[0,54,25.5,23,4,3,-1],[0,54,49.5,25,4,2,-1],
      [1,7.5,42,16,4,2,1],[1,78.5,18,14,4,1,-1]],
    235:[[0,51,9.5,48,4,4,1],[0,32,31.5,25,4,3,1],[0,32,50.5,25,4,2,-1],
      [1,76.5,41,17,4,2,-1],[0,16,9.5,14,4,1,1]],
    236:[[1,66.5,25,28,6,3,-1],[1,52.5,21,20,6,2,-1],
      [0,49,68.5,32,6,3,-1],[0,14,68.5,18,6,2,-1]],
    240:[[1,66.5,35,29,4,3,-1],[1,56.5,13,13,4,1,-1],
      [0,12,28.5,11,4,1,-1],[0,60,38.5,10,4,1,-1]],
    242:[[0,40,50.5,18,4,2,-1],[1,66.5,30,15,4,1,-1],
      [0,65,52.5,16,4,2,-1],[1,56.5,61,16,4,2,-1]],
    256:[[0,71,9.5,64,4,5,1],[0,40,42.5,42,4,4,-1],
      [0,106,42.5,34,4,3,-1],[0,146,42.5,34,4,3,-1],[1,7.5,26,30,4,3,1]],
    282:[[1,5.5,37,52,4,5,1],[1,56.5,37,52,4,5,-1],
      [0,31,9.5,49,4,4,1],[0,31,64.5,48,4,5,-1]],
  };
  for (const [along,x,z,w,h,n,front] of streets[id]) {
    const {bar,box}=a.plane(x,z,along);
    const width=w/n;
    box(0,h-.09,h+.3,w,1.78,a.dark);
    for (let i=0;i<n;i++) {
      const u=(i+.5)*width-w/2;
      const rise=h+3.45+((i*3+x+z)%4)*.56;
      box(u,h+.25,rise,width-1.05,2,a.shade,-front*.84);
      box(u,rise-.37,rise,width,2.74,a.dark,-front*.67);
      if (id===282) {
        // The warm desert fortress has crenellations instead of pitched roofs.
        for (const dx of [-.41,-.14,.14,.41])
          box(u+dx*width,rise,rise+1.08,1.44,1.86,a.stone,-front*.75);
      } else {
        const cap=rise+Math.min(3.86,width*.39);
        for (const s of [-1,1]) {
          bar([u+s*width*.49,rise],[u,cap],.58,3.22,id===240 ? a.trim : a.stone,-front*.57);
          bar([u+s*width*.44,rise],[u,cap-.52],.14,1.02,a.trim,front*.28);
        }
        box(u,rise-.16,cap-.14,.23,1.61,a.dark);
      }
      for (const s of [-1,1]) {
        const dx=u+s*.154*width;
        box(dx,rise-2.73,rise-.89,1.38,.28,a.dark,front*.26);
        box(dx,rise-2.52,rise-1.08,.71,.27,i%3===1 ? a.stone : a.glow,front*.45);
        box(dx,rise-1.95,rise-1.83,1,.12,a.shade,front*.63);
      }
    }
  }
}

// Open ribs over the heat channels. Place the buttresses directly on
// the wall courses and suspend a glowing grate between opposing rows.
function kilns(id,a) {
  const sites={
    243:[[38.5,99.5,69],[38.5,99.5,80],[38.5,99.5,92],[38.5,99.5,100]],
    255:[[5.5,44.5,21],[5.5,44.5,30],[5.5,44.5,41]],
    258:[[9,16.55,29],[7,12.5,18],[9,42.5,42],[28.5,36.5,64]],
  };
  for (const [L,R,z] of sites[id]) {
    const x=(L+R)/2, h=8+(R-L)*.091;
    for (const X of [L,R]) {
      a.column(X,z,4,h,1.32);
      a.post(X,z,h-.91,h-.68,1.83,1.83,a.glow);
      const dx=Math.sign(x-X);
      a.beam([X,h-.3,z],[X+dx*2.25,h+1.66,z],.47,.73,a.shade);
    }
    const {bar}=a.plane(x,z);
    for (const s of [-1,1]) {
      const u=s*(R-L)*.5;
      bar([u,h],[0,h+4.67],.64,.82,a.stone);
      bar([u,h-.42],[0,h+4.25],.081,.36,a.glow);
    }
  }
  if (id===243) {
    // Set hot vents in the walls along the two lanes beside the central pit.
    for (const x of [38,100]) {
      const {box}=a.plane(x,85,true);
      const front=x===38 ? 1 : -1;
      for (const u of [-12,-6,0,6,12]) {
        box(u,2.22,3.81,2,.16,a.dark,front*.13);
        for (const s of [-1,0,1])
          box(u+s*.47,2.48,3.62,.18,.12,a.glow,front*.24);
      }
    }
  }
}

export function atmosphereB(id,grid,quads,picture,prepare) {
  if (!materials.has(id) || !grid.w || !grid.h) return;
  const a=atelier(quads,picture,prepare,materials.get(id));
  if (!a) return;
  const shape=facets(prepare,quads);
  if ([230,231,232,238,239,242,245,250,254,259].includes(id)) shore(id,grid,a);
  niches(grid,a,quads);
  edging(id,a,quads);
  if (id===278) reliquary(a);
  if (id===233) catacomb(a);
  if (id===249) salon(a);
  if ([230,232,241,254,257].includes(id)) forest(id,a);
  if ([234,235,236,240,242,256,282].includes(id)) {
    town(id,a);
    rooftops(id,a);
  }
  if ([243,255,258].includes(id)) kilns(id,a);
  if ([243,255,258,259].includes(id)) furnace(id,a,shape);
  if ([238,239].includes(id)) ice(id,a,shape);
  if ([245,250].includes(id)) sails(id,a);
  if (id===231) sporeBank(a,shape);
  if (id===244) ribcage(a);
  if (id===246) hotel(a);
  if (id===247) orrery(a);
  if (id===251) clockworks(a);
  if (id===253) {
    for (const z of [14,23,34,44]) {
      tree(a,3,z,8,10,-1,true);
      tree(a,43,z===14 ? 11 : z,8,8,1,true);
    }
    a.post(21,10.55,9.72,14.18,1.34,1.73,a.shade);
    a.post(21,11.11,12.34,13.22,1.23,2.24,a.trim);
    for (const x of [10,32]) {
      a.column(x,9.51,10,13.21);
      a.beam([x,13.12,9.51],[21,16.38,9.51],.38,.62,a.shade);
    }
    a.wheel(21,12.78,11.86,4.45);
  }
}
