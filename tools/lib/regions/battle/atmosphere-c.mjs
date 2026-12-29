import { workshop } from '../../workshop.mjs';

// Dimensions and tile set, then four samples from solid faces on this map:
// shadow, body, highlight and accent. The last number selects a corner of
// the 32px tile. Never address an atlas slot directly.
const rooms = new Map([
  [283,[50,50,4, [17,-4,15,1],[14,1,11],[50,-1,15,4],[77,-1,74,3]]],
  [284,[50,50,2, [21,4,23,2],[31,4,1],[45,4,17,4],[39,0,11,1]]],
  [285,[50,35,14,[19,1,14,4],[19,4,11],[53,1,42,1],[23,0,15,4]]],
  [286,[45,45,4, [33,1,42],[73,5,6],[43,10,25,4],[11,8,3,1]]],
  [287,[30,30,72,[27,1,30,3],[16,3,33],[33,0,39,2],[29,0,37]]],
  [288,[70,60,21,[29,3,56,3],[67,1,12],[117,1,60,3],[57,0,55,4]]],
  [289,[57,57,4, [55,0,75,3],[69,1,10],[48,5,37,1],[57,0,71,2]]],
  [290,[47,48,4, [41,1,10,3],[36,7,1],[44,1,15,1],[47,0,13,1]]],
  [294,[55,21,2, [47,1,14,2],[106,3,7],[53,1,14,1],[1,0,21,3]]],
  [295,[70,35,14,[53,6,27,4],[15,1,28],[53,6,27,2],[7,0,1,2]]],
  [296,[34,60,4, [29,4,19],[32,1,9],[50,5,71,3],[31,0,11,3]]],
  [297,[65,40,15,[56,3,41,3],[108,7,15],[80,5,39,4],[103,6,35,4]]],
  [298,[65,65,119,[29,6,47,3],[31,6,27],[53,6,25],[29,0,51]]],
  [299,[35,30,2, [53,8,11],[7,3,4],[17,0,11,1],[19,0,33,2]]],
  [300,[30,30,2, [21,4,7,2],[22,1,9],[39,0,19,1],[49,4,27,1]]],
  [301,[25,25,3, [9,12,3],[17,4,11],[23,0,15],[29,0,15,1]]],
  [302,[40,35,2, [7,1,34,2],[52,3,23],[71,0,41,1],[75,4,49,1]]],
  [303,[46,46,4, [27,6,55],[8,7,1],[81,0,33,1],[15,0,11,2]]],
  [305,[39,69,2, [47,8,61,1],[12,9,1],[65,8,67,2],[65,0,65,3]]],
  [307,[32,29,2, [52,3,41,3],[21,8,3],[27,0,31,1],[13,4,9,4]]],
  [308,[39,28,2, [31,4,33],[55,4,1],[67,0,21,1],[71,4,25,1]]],
  [309,[28,32,8, [48,1,19,4],[9,0,21],[49,0,11,1],[1,-4,1,4]]],
  [315,[30,30,3, [5,8,5],[39,4,1],[47,6,55,3],[21,1,15,3]]],
  [397,[53,70,2, [5,1,26,2],[1,1,24],[61,0,33,1],[11,0,37,2]]],
  [403,[100,16,15,[22,1,1],[25,0,13],[177,1,12,2],[1,12,1]]],
  [404,[80,100,15,[37,0,149],[37,1,138],[36,3,163],[37,6,139,1]]],
  [405,[140,110,12,[133,8,175],[135,3,172],[128,7,171],[143,8,179,1]]],
  [406,[60,62,4, [55,4,57,4],[14,7,1],[71,0,11,1],[55,4,43,4]]],
]);

// Each bay runs between two authored abutments. The end cells are on
// the banks or in the walls. Only the upper works cross the walkable strip.
function bay(shop, [row,left,right], acrossZ=false, inset=.76) {
  const centre=left+right+1, plane=2*row+1, r=right-left-inset;
  const point=(u,y)=>acrossZ ? [plane,y,centre+u] : [centre+u,y,plane];
  function spar(u,y,v,h,w,d,colour) {
    shop.beam(point(u,y),point(v,h),acrossZ?d:w,acrossZ?w:d,colour);
  }
  function pier(u,lo,hi,w,d,colour) {
    const [x,,z]=point(u,lo);
    shop.post(x,z,lo,hi,acrossZ?d:w,acrossZ?w:d,colour);
  }
  function pendant(u,y,drop) {
    const [x,,z]=point(u,y);
    shop.post(x,z,y-drop,y,.085,.085,shop.dark);
    shop.lamp(x,y-drop-.91,z,shop.dark,shop.light);
  }
  return {point,spar,pier,pendant,r};
}

// Faceted transverse ribs and stepped springing courses. A taller rib
// over each intersection carries the coloured keystone.
function vault(shop, spans, acrossZ=false, base=0) {
  const {dark,body,light,accent}=shop;
  for (const span of spans) {
    const {spar,pier,pendant,r}=bay(shop,span,acrossZ);
    const h=base+4.8+Math.min(r*.24,2.6), rise=Math.min(4.6,r*.65);
    for (const s of [-1,1]) {
      const x=r*s;
      pier(x,base,h,.78,.88,body);
      pier(x,base,base+.7,1.05,1.17,dark);
      pier(x,h-.72,h-.49,1.13,1.24,accent);
      pier(x,h-.49,h,.99,1.12,dark);
      const points=[[x,h-.14],[x*.83,h+rise*.52],[x*.5,h+rise*.83],[0,h+rise]];
      for (let i=1;i<points.length;i++) {
        spar(...points[i-1],...points[i],.69,.91+i*.04,body);
        spar(...points[i-1],...points[i],.14,1.05+i*.04,accent);
      }
    }
    pier(0,h+rise-.59,h+rise+.47,.73,1.37,dark);
    pier(0,h+rise-.33,h+rise+.25,.45,1.43,light);
    pendant(0,h+rise-.57,Math.min(1.45,r*.15));
  }
}

// Pitched timber headframes. The paired crosspieces tie the two halves
// together. Leave the space below the braces for encounters and doors.
function truss(shop, spans, acrossZ=false, basalt=false) {
  const {dark,body,light,accent}=shop;
  for (const span of spans) {
    // Set the broad volcanic footings entirely off the dry causeway.
    const {spar,pier,pendant,r}=bay(shop,span,acrossZ,basalt ? .32 : .76);
    const h=5.52+Math.min(2.6,r*.19), peak=h+Math.min(4,r*.41);
    for (const s of [-1,1]) {
      const x=s*r;
      if (basalt) {
        pier(x,-.38,.36,1.31,1.42,dark);
        pier(x,.31,.51,1.13,1.26,accent);
      }
      pier(x,0,h+.75,.73,.75,body);
      for (const y of [.35,h-1.37,h+.26]) pier(x,y,y+.26,.9,.92,dark);
      spar(x,h-2.04,x*.55,h,.33,.54,body);
      spar(x+s*.6,h-.16,0,peak,.44,.97,body);
      pier(x*.5,h,h+(peak-h)*.52,.23,.42,accent);
    }
    pier(0,h-.32,h+.16,2*r+1.94,.85,dark);
    pier(0,h-.21,h-.08,2*r+1.96,.91,light);
    pier(0,h,peak+.44,.34,.72,body);
    pendant(0,h-.31,Math.min(1.5,r*.12));
  }
}

// The wind has driven these trees into the path from opposite banks.
// Trunks stop at the bank. Only their crowns meet over the path.
function bower(shop, spans, acrossZ=false) {
  const {body,dark,accent,turned}=shop;
  for (const span of spans) {
    const {r,point,spar,pendant}=bay(shop,span,acrossZ);
    for (const s of [-1,1]) {
      const [x,,z]=point(r*s,0);
      const h=6.4+Math.min(r*.34,4)+(s>0?1:0);
      turned(x,z,0,.61,[[.9,.4,dark],[h,.24,body]]);
      spar(r*s,3.83,r*s*.67,h-.62,.45,.49,body);
      spar(r*s*.67,h-.62,0,8.3,.21,.33,dark);
      for (const [f,y,size] of [[1,h,1.94],[.67,h-.61,Math.min(3.4,r*.48)]]) {
        const [cx,,cz]=point(r*s*f,0);
        turned(cx,cz,y-.47,.36,[[y,size,dark],[y+.9,size*.86,accent],
          [y+1.46,size*.61,accent],[y+2.65,.09,body]]);
      }
    }
    pendant(0,8.31,1.85);
  }
}

// The south wall of the treasury ended abruptly at the top of the
// door. Set deep green panels behind the free-standing arch. The guest
// room has the same joinery in pale wood, below an existing high wall.
function gallery(shop,centre,z,width) {
  const {post,beam,face,dark,body,light,accent,turned}=shop;
  const bayWidth=width/4;
  post(centre,z+.13,3.98,8.7,width,.52,dark);
  for (const [y,thickness,depth,mat] of [
    [.14,.33,.43,dark],[.47,.1,.5,light],[1.05,.21,.47,body],
    [6.93,.3,.54,body],[7.24,.15,.64,light],[8.26,.63,.96,body],[8.89,.14,1.04,light]])
    post(centre,z-.18,y,y+thickness,width+.48,depth,mat);

  for (let i=-2;i<=2;i++) {
    const x=centre+i*bayWidth;
    post(x,z-.25,0,7.97,.48,.68,body);
    post(x,z-.25,.04,.84,.96,.85,dark);
    post(x,z-.25,.84,1.02,.78,.78,light);
    post(x,z-.25,1.02,6.3,.13,.74,light);
    for (const [y,w] of [[6.3,.77],[6.58,1.01],[6.86,1.32]])
      post(x,z-.25,y,y+.28,w,w*.65,body);
    turned(x,z-.14,9,.61,[[9.37,.49,dark],[9.55,.57,light],[10.96,.04,body]]);
  }

  for (const i of [-1.5,-.5,.5,1.5]) {
    const x=centre+i*bayWidth;
    // Set back the glass and use the same bevel on the sill and the
    // architrave. The two nested lozenges have different depths.
    post(x,z-.2,1.25,6.91,bayWidth-.72,.18,dark);
    post(x,z-.31,1.55,5.31,3.74,.11,accent);
    for (const s of [-1,1]) {
      const edge=x+s*1.93;
      post(edge,z-.36,1.42,5.42,.16,.17,light);
      beam([edge,5.36,z-.36],[x,6.63,z-.36],.17,.23,light);
      beam([x+s*1.48,3.58,z-.41],[x,5.34,z-.41],.115,.19,body);
      beam([x+s*1.48,3.58,z-.41],[x,1.84,z-.41],.115,.21,body);
      face([x+s*.54,2.93,z-.44],[-1,0,0],[0,1,0],[0,0,-1],.15,1.3,light,true);
    }
    post(x,z-.35,1.32,1.55,4.34,.47,body);
    face([x,2.42,z-.45],[-1,0,0],[0,1,0],[0,0,-1],.23,2.32,light,true);
    post(x,z-.28,7.46,8.23,bayWidth-.4,.23,accent);
  }
}

// The little clock on the wall of the rabbit hole is repeated at the
// scale of the room. Its dial is visible over the door from the crossing.
function clock(shop) {
  const {post,beam,face,turned,body,dark,accent,light}=shop;
  const x=69, z=29.74, y=11.9;
  post(x,z-.8,6,17,11.7,1.45,body);
  for (const s of [-1,1]) {
    const edge=x+s*5.92;
    post(edge,z-.42,5.97,17.25,1.05,1.82,dark);
    post(edge,z-.42,15.96,16.57,1.5,2,light);
    turned(edge,z-.42,17.25,1.07,[[18.26,.82,accent],[21.79,.09,dark]]);
    beam([edge+s*.92,16.65,z-.33],[x,20.67,z-.33],.78,2.24,dark);
    beam([edge+s*.91,17.12,z-.33],[x,21.14,z-.33],.17,2.28,light);
    beam([x+s*2.89,7.52,z+.35],[x+s*2.89,16.26,z+.35],.21,.23,accent);
  }
  post(x,z-.13,16.61,17.15,12.95,2.14,accent);
  // Stepped ivory dial, twelve brass bezels and two hands pointing
  // towards opposite shoulders of the gable.
  for (let j=-10;j<=10;j++) {
    const dy=j*.41;
    face([x,y+dy-.205,z+.53],[1,0,0],[0,1,0],[0,0,1],
      2*Math.sqrt(4.38**2-dy**2),.41,light,true);
  }
  const ray=(j,r,d)=>[x+r*Math.sin(j*Math.PI/6),y+r*Math.cos(j*Math.PI/6),z+d];
  for (let j=0;j<12;j++) {
    beam(ray(j,4.37,.67),ray(j+1,4.37,.67),.53,j%2?.4:.46,dark);
    beam(ray(j,4.37,.67),ray(j+1,4.37,.67),.12,j%2?.52:.58,light);
    beam(ray(j,j%3?3.39:2.89,.63),ray(j,3.93,.63),j%3?.19:.34,.14,dark);
  }
  beam(ray(0,0,.77),ray(10,2.14,.77),.34,.21,dark);
  beam(ray(0,0,.87),ray(1.8,3.24,.87),.24,.18,dark);
  post(x,z+.93,y-.29,y+.29,.58,.48,accent);
  for (const side of [16,24,37,44]) {
    const {pier,spar,pendant,r}=bay(shop,[side,27,42]);
    for (const s of [-1,1]) {
      pier(s*r,0,9.43,1.08,1.11,body);
      pier(s*r,7.36,8.07,1.58,1.61,light);
      pier(s*r,9.03,9.55,1.74,1.79,dark);
      spar(s*r,6.34,s*(r-4.9),9.91,.57,.6,body);
      pendant(s*(r-5.25),9.88,1.37);
    }
    // The north table looks straight at the clock; leave the dial clear
    // between the two projecting brackets at the nearer end of the tower.
    for (const sign of [-1,1]) {
      const w=side===16||side===24?7.23:r+1.12;
      pier(sign*(r+1.08-w/2),9.49,10.27,w,1.32,body);
      pier(sign*(r+1.08-w/2),9.75,9.95,w,1.42,accent);
    }
  }
  truss(shop,[[18,27,34],[24,27,34],[45,27,34],[51,27,34]],true);
}

// The bridge deck is only three tiles wide. All towers, hangers and
// side ropes are outside the edges z=12 and z=18, including at midspan.
function suspension(shop) {
  const {beam,post,body,dark,accent,light,lamp}=shop;
  const towers=[25,61,99,137,173];
  for (const x of towers) {
    for (const s of [-1,1]) {
      const z=15+s*3.62;
      post(x,z,0,10.78,1.02,1,body);
      post(x,z,0,1.27,1.32,1.21,dark);
      post(x,z,10.64,11.22,1.39,1.35,accent);
      for (const y of [1.66,4.85,7.42,9.96])
        post(x,z,y,y+.29,1.22,1.19,dark);
      beam([x,4.78,z],[x,7.01,15+s*.99],.53,.56,body);
      beam([x,7.35,z+s*1.29],[x,9.21,15],.83,.48,accent);
      lamp(x,11.25,z,dark,light);
    }
    post(x,15,6.98,7.57,.98,9.74,body);
    post(x,15,7.13,7.29,1.05,9.91,light);
    post(x,15,6.19,9.35,.46,.5,dark);
    lamp(x,5.31,15,dark,light);
  }
  for (let i=1;i<towers.length;i++) for (const z of [11.38,18.62]) {
    const a=towers[i-1], length=towers[i]-a;
    const cable=t=>[a+t*length,4.17+23.8*(t-.5)**2,z];
    for (let k=1;k<=8;k++) {
      const p=cable(k/8);
      beam(cable((k-1)/8),p,.21,.22,dark);
      if (k===8) continue;
      post(p[0],z,.02,p[1],.13,.15,body);
      post(p[0],z,.99,1.28,.31,.34,light);
    }
    post(a+length/2,z,.61,.78,length,.16,body);
    post(a+length/2,z,1.06,1.22,length,.26,body);
  }
}

// Two billowing, double-sided sails. Spars, stays and yards spring from
// the solid cabin roof, leaving the whole deck at ground level intact.
function ship(shop) {
  const {post,beam,face,turned,lamp,dark,body,light,accent}=shop;
  for (const [x,z,h,w] of [[134,180,26,17],[148,180,21,12]]) {
    turned(x,z,8,.71,[[9,.58,dark],[h-.2,.26,body],[h+.17,.37,accent]],dark);
    for (const s of [-1,1]) {
      beam([x,9,z],[x,14,z+s*w*.48],.24,.24,dark);
      beam([x,h-1,z],[x,8,z+s*7],.1,.1,dark);
    }
    post(x,z,h-2.73,h-2.26,.47,w+2,body);
    post(x,z,13.72,14.15,.56,w+1.6,body);
    const cord=j=>[x-.36-2.46*Math.sin(Math.PI*j/8),14+j*(h-16.46)/8];
    for (let j=0;j<8;j++) {
      const [a,b]=cord(j), [c,d]=cord(j+1), len=Math.hypot(c-a,d-b);
      const up=[(c-a)/len,(d-b)/len,0];
      for (const s of [-1,1]) {
        const n=[s*up[1],-s*up[0],0];
        for (let k=-3;k<=3;k++) {
          const cloth=Math.abs(k)===3?accent:light;
          face([a,b,z+k*w/7],[0,0,-s],up,n,w/7,len,cloth);
        }
      }
      for (const s of [-1,1]) beam([a,b,z+s*w/2],[c,d,z+s*w/2],.12,.14,dark);
    }
    post(x,z,h+.14,h+.33,.18,5.67,accent);
    for (const dz of [-2.5,2.5]) lamp(x,h+.4,z+dz,body,light);
  }
  // On the north side a one-block gap separates the rim from the
  // planks below. Recess the strake inside the existing wall footprint.
  // Stop either side of the ladder at x=114..116, including at the helm.
  for (const [left,right,z,y] of [[104,108,167,2],[108,114,167,6],[116,118,167,2],
      [118,158,165,2],[158,162,167,2]]) {
    for (let x=left+1;x<right;x+=2) post(x,z+.34,y-.04,y+1.04,2,1.28,body);
  }
  // e9 is projected two blocks forward of the wall, over the open
  // recess between the deckhouses. Tie the back of its plate into
  // both jambs without filling the walkable cell below the fitting.
  for (const y of [2.83,3.83]) {
    post(115,167.86,y,y+.18,2.52,.31,dark);
    for (const side of [-1,1]) post(115+side*1.13,167.93,y-.08,y+.26,.25,.25,accent);
  }
  // The cabin is the first thing visible from the crates below. Brass
  // portholes face the two approaches. The thinner mullions sit forward
  // of the luminous glazing and the timber frames follow the bulkhead.
  for (const z of [181.5,184.6,187.7]) {
    post(129.92,z,3,5.75,.31,2.36,dark);
    face([129.72,3.48,z],[0,0,1],[0,1,0],[-1,0,0],1.72,1.81,light,true);
    const rim=i=>[129.62,4.38+1.09*Math.cos(Math.PI*i/4),z+1.09*Math.sin(Math.PI*i/4)];
    for (let i=0;i<8;i++) beam(rim(i),rim(i+1),i%2?.25:.3,.32,accent);
    post(129.64,z,3.44,5.32,.15,.12,dark);
    post(129.62,z,4.32,4.44,.15,1.93,dark);
  }
  for (const z of [179.98,183.02,186.21,189.28]) post(129.95,z,2.87,7.89,.45,.32,body);
  for (const y of [2.72,5.84,7.76]) post(129.81,184.6,y,y+.23,.56,10.37,accent);
  post(130.87,184.6,2.74,7.98,1.79,10.34,body);
  for (const x of [136,145,151]) {
    beam([x,4.27,188],[x,7.72,192.99],.38,.46,body);
    // Row 99 tops out at y=4, four blocks lower than the cabin.
    // Seat both ends of the southern brace on the rail and tie beam.
    post(x,198.24,3.91,4.48,.76,1.03,dark);
    post(x,198.24,4.42,4.56,.86,1.14,accent);
    beam([x,4.27,198],[x,7.72,192.99],.38,.46,body);
    post(x,193,7.54,7.99,.6,10.47,dark);
    post(x,193,5.95,7.61,.09,.09,accent);
    lamp(x,5.04,193,body,light);
  }
  for (const x of [132,139,147,151]) {
    post(x,188,6.53,8.27,.56,.57,dark);
    lamp(x,8.33,188,body,accent);
  }
  post(141.5,188,7.29,7.64,21,.53,accent);
}

// The two desert maps share a sun temple. In the open basin the
// terraces sit out on the dunes. In the ruins only its central gate
// and a few of the flanking pylons remain.
function temple(shop,ruins) {
  const {post,beam,turned,body,dark,accent,light}=shop;
  function pylon(x,z,y,h) {
    turned(x,z,y,2.38,[[y+.78,2.13,dark],[y+1,2.21,light],
      [y+1.91,1.5,body],[y+h,1.02,body],[y+h+.26,1.21,dark],
      [y+h+2.47,.06,accent]]);
    for (const s of [-1,1]) {
      beam([x,y+1.9,z+s*1.5],[x,y+h,z+s*1.02],.28,.14,dark);
      beam([x+s*1.5,y+1.9,z],[x+s*1.02,y+h,z],.14,.28,dark);
    }
  }
  const [x,z,y]=ruins?[31,6,8]:[71,10,4];
  for (let i=0;i<4;i++) {
    const half=9.89-1.57*i, h=y+1.77*i;
    post(x,z,h,h+1.53,half*2,half,body);
    post(x,z,h+1.53,h+1.77,half*2+.35,half+.24,dark);
  }
  for (const s of [-1,1]) {
    pylon(x+s*11.31,z,y-2,13.3);
    for (const f of [1.46,4.29]) {
      const px=x+f*s;
      post(px,z,y+7.08,y+11.6,1.27,3.79,body);
      post(px,z,y+11.12,y+11.53,1.96,4.13,accent);
    }
    beam([x+s*6.53,y+12.3,z],[x,y+15.1,z],.59,4.56,light);
  }
  post(x,z,y+11.51,y+12.52,12.69,4.43,dark);
  post(x,z,y+11.83,y+12.19,12.81,4.49,accent);
  if (ruins) {
    for (const [x,z,h] of [[11,18,6],[51,18,9],[13,35,4],[49,35,5]]) pylon(x,z,4,h);
  } else {
    for (const [x,z,h] of [[12,20,12],[23,14,7],[88,23,10],[85,69,9],
      [68,84,4],[18,83,8],[13,79,6],[48,92,11]]) pylon(x,z,4,h);
    for (const [x,z,r,h] of [[9,9,8,5],[18,9,8,8],[9,24,6,4],[84,8,7,6],
      [91,17,7,5],[91,77,8,8],[74,86,10,4],[61,91,8,6],[10,90,9,7]]) {
      turned(x,z,4,r,[[4+h*.47,r*.64,body],[4+h,r*.17,light]],body);
    }
  }
}

// Recessed apertures on the raised strip above the masonry in the
// prison. Their bars end at the sill, well above the live cell doors.
function clerestory(shop) {
  const {post,beam,face,body,light,dark,accent}=shop;
  for (const [z,s,columns] of [[47.62,1,[25,32,39,46,75,81]],
    [54.38,-1,[15,22,29,36,51,78,85,92]],[22.38,-1,[27,38,49,58,73,79,90,101]]]) {
    for (const x of columns) {
      const at=z+s*.33;
      post(x,z,3.92,9.1,5.66,.56,dark);
      face([x,4.41,at],[s,0,0],[0,1,0],[0,0,s],3.54,3.38,light,true);
      for (let j=-2;j<=2;j++) post(x+j*.8,at+s*.11,4.31,7.97,.19,.16,body);
      for (const y of [4.02,6.41,7.77]) post(x,at+s*.16,y,y+.26,4.17,.26,dark);
      for (const side of [-1,1]) {
        post(x+side*2.28,z,3.8,8.55,.56,.93,body);
        beam([x+side*2.61,8.23,z],[x,9.51,z],.43,1.14,body);
        post(x+side*2.28,z,7.77,8.06,.82,1.09,accent);
      }
    }
  }
}

// Layer the background in front of the map edge. A separate foot on
// every outcrop lets the water, grass and lava meet it at their own level.
function crags(shop,points,ground,volcanic=false) {
  const {turned,body,dark,light,accent}=shop;
  for (const [x,z,r,h] of points) {
    const y=ground;
    turned(x,z,y-.13,r,[[y+h*.26,r*.73,dark],[y+h*.57,r*.55,body],
      [y+h*.72,r*.38,volcanic?dark:body],[y+h,r*.07,volcanic?body:accent]],body);
    const cx=x+(x%2?.35:-.35)*r, cz=z+.33*r;
    turned(cx,cz,y-.15,r*.52,[[y+h*.33,r*.37,body],[y+h*.66,r*.04,dark]],dark);
    if (volcanic) {
      turned(x,z,y+.32,r*.98,[[y+.55,r*.94,accent],[y+.89,r*.92,dark],
        [y+1.19,r*.89,body]],body);
      // The vent at the top is open to the sky. Its light is framed by
      // the darker needle, so the silhouette reads against the bright sea.
      turned(x,z,y+h-.18,.53,[[y+h,.65,dark],[y+h+.45,.44,accent],
        [y+h+.73,.27,light],[y+h+1.92,.02,accent]]);
    }
  }
}

function pine(shop,x,z,y,h) {
  const {turned,dark,body,accent}=shop;
  turned(x,z,y,.51,[[y+h*.84,.14,body]]);
  for (const [a,b] of [[.22,.68],[.45,.84],[.67,1]]) {
    const r=h*(1.06-a)*.28;
    turned(x,z,y+a*h,.19,[[y+a*h+.28,r,dark],[y+b*h,.08,accent]]);
  }
}

function highPass(shop) {
  crags(shop,[[12,12,10,13],[24,11,10,21],[38,11,10,14],[48,13,12,24],
    [65,14,13,17],[78,11,10,23],[91,12,11,16],[99,16,6,16],
    [32,23,9,9],[43,21,7,14],[54,22,6,10],[72,23,8,8],[87,22,8,10]],0);
  // High ledges to either side of the hairpin, above the path.
  for (const [x,z,h] of [[39,64,12],[45,66,8],[54,75,11],[55,80,7],[51,91,10],
    [76,87,14],[80,81,8],[75,68,12],[78,65,10],[42,98,13],[35,105,8],[27,103,13]])
    pine(shop,x,z,12,h);
}

function bridgeBanks(shop) {
  crags(shop,[[31,4,3,7],[38,4,3.8,9],[69,3,2.8,5],[115,5,4.3,6],[121,4,3,9],
    [131,4,3,5],[165,4,3,8],[51,27,4,6],[62,28,3,8],[78,26,4,4],
    [97,28,3,8],[135,27,4,6],[142,27,4,10],[157,27,4,6]],0);
  for (const [x,z,h] of [[8,5,9],[14,4,13],[18,6,8],[181,5,9],[187,4,14],[194,4,8]])
    pine(shop,x,z,10,h);
}

function caldera(shop) {
  crags(shop,[[99,14,7,11],[97,25,8,17],[105,31,6,8],[114,41,5,11],
    [103,51,10,23],[113,61,9,11],[110,78,8,14],[95,97,11,21],[108,101,6,8],
    [100,119,9,13],[87,135,11,19],[83,147,8,11],[72,153,6,7],
    [147,11,8,10],[152,24,7,18],[149,39,5,8],[154,54,5,16],[152,72,6,10],
    [151,81,6,13],[147,101,7,16],[149,118,10,23],[139,130,8,9],
    // Leave the two-tile spur past e18 (x=61..62, rows 70..71) on the dry side.
    [141,148,11,14],
    [123,170,8,10],[103,183,8,15],[88,192,7,11],[69,190,8,8],[46,190,9,14],
    [22,173,10,16],[15,158,9,13],[19,139,8,24],[30,122,9,12],[47,115,12,20]],-.12,true);
  // The city on the far shore is visible twice, first across the basin,
  // then above the last bend. The roofs step down towards the causeway.
  const {turned,dark,body,accent,light,post}=shop;
  for (const [x,z,h] of [[38,141,15],[48,142,21],[59,141,13],[63,151,9],[35,152,9]]) {
    turned(x,z,6,3.37,[[h,2.28,body],[h+.53,2.88,dark],[h+.92,2.87,accent],
      [h+3.11,2.29,dark],[h+3.63,3.32,body],[h+8.82,.11,dark]]);
    for (const s of [-1,1]) {
      post(x+2.38*s,z,h+.87,h+2.91,.48,.45,light);
      post(x,z+2.38*s,h+.87,h+2.91,.45,.48,light);
    }
  }
}

// Coffered soffit with a timber grid under the panels. The rectangular
// light well above a switch keeps the full column over that cell open.
function ceiling(shop,X,Z,y,well) {
  const {post,face,body,dark,accent}=shop;
  const [x0,z0,x1,z1]=well??[];
  const inner=(x,z)=>well&&x>x0&&x<x1&&z>z0&&z<z1;
  for (let i=1;i<X.length;i++) for (let j=1;j<Z.length;j++) {
    const w=X[i]-X[i-1], d=Z[j]-Z[j-1], x=X[i]-w/2,z=Z[j]-d/2;
    if (inner(x,z)) continue;
    face([x,y,Z[j-1]],[1,0,0],[0,0,1],[0,-1,0],w,d,(i+j)%3?body:dark);
    for (const sign of [-1,1]) {
      post(x+sign*(w/2-.16),z,y-.38,y,.32,d,dark);
      post(x,z+sign*(d/2-.16),y-.47,y-.03,w,.32,dark);
      if (Math.min(w,d)<5||y>20) continue;
      post(x+sign*(w/2-.69),z,y-.09,y+.02,.11,d-1.38,accent);
      post(x,z+sign*(d/2-.69),y-.09,y+.02,w-1.27,.11,accent);
    }
  }
  if (well) for (const s of [-1,1]) {
    post(s>0?x1+.22:x0-.22,(z0+z1)/2,y-.41,y+5,.44,z1-z0,body);
    post((x0+x1)/2,s>0?z1+.22:z0-.22,y-.41,y+5,x1-x0+.88,.44,body);
  }
}

function chamber(shop,guest) {
  const {post,beam,dark,body,light,accent}=shop;
  const [x0,z0,x1,z1]=guest?[12,14,38,36]:[16,30,42,48];
  const x=(x0+x1)/2,z=(z0+z1)/2,w=x1-x0,d=z1-z0;
  if (guest) ceiling(shop,[11,15,19,25,32,39],[13,19,27,29,33,37],13,[15,29,19,33]);
  else ceiling(shop,[15,22,29,33,36,43],[29,35,41,43,47,49],13,[29,43,33,47]);
  for (const s of [-1,1]) {
    const edge=x+s*(w/2+.42);
    post(edge,z,4,13,.79,d+1.6,body);
    post(x,z+s*(d/2+.42),guest?4.32:4,13,w+.08,.79,body);
    for (const [y,m] of [[guest?4.32:4,dark],[8.4,accent],[8.61,dark],[11.98,light],[12.2,dark]]) {
      post(edge-s*.38,z,y,y+.22,.39,d,m);
      post(x,z+s*(d/2+.03),y,y+.22,w,.39,m);
    }
    for (let j=0;j<=3;j++) {
      const at=z0+j*d/3;
      post(edge-s*.35,at,4,10.52,.83,.61,dark);
      post(edge-s*.54,at,5.12,9.71,.59,.21,light);
      beam([edge-s*.31,9.71,at],[edge-s*4.14,12.86,at],.63,.66,body);
      beam([edge-s*.57,9.44,at],[edge-s*4.63,12.78,at],.16,.71,light);
    }
  }
}

// The long banquet aisle is framed by two levels of galleries. The
// near roofs on either side of the dial are lower than the far gables.
function banquet(shop) {
  const {post,beam,face,turned,dark,body,accent,light}=shop;
  ceiling(shop,[12,24,35,46,56,63,70,77,84,94,105,116,128],
    [8,18,28,39,49,60,70,81,91,101,104],25.5);
  for (const s of [-1,1]) {
    const wall=s>0?127:13;
    for (let z=14;z<=98;z+=12) {
      post(wall,z,6,25.5,1.7,12,body);
      post(wall-s*.93,z,6,25.47,.74,.85,dark);
      post(wall-s*1.01,z,12.3,12.86,1.19,12,accent);
      beam([wall,16,z],[wall-s*12,25.27,z],.88,1.05,dark);
    }
    const end=s>0?104.35:9;
    for (let x=18;x<128;x+=12) {
      post(x,end,6,25.5,12,1.74,body);
      post(x,end-s*.94,6,25.49,.7,.81,dark);
      post(x,end-s*.91,16.45,16.81,12,1.1,accent);
      beam([x,17,end],[x,25.36,end-s*15],.72,.82,dark);
    }
  }
  for (const z of [29,97]) for (const s of [-1,1]) {
    const x=70+s*26;
    post(x,z,6,13,38,1.08,body);
    for (const y of [6.03,11.84,12.79]) post(x,z,y,y+.41,38,1.76,dark);
    post(x,z,12.25,12.49,38,1.82,accent);
    for (let i=0;i<5;i++) {
      const px=70+s*(10+i*7.75),h=i%2?12.94:16.43;
      post(px,z,6,h,5.59,2,body);
      beam([px-3.44,h-.5,z],[px,h+2.82,z],.62,2.76,dark);
      beam([px+3.44,h-.5,z],[px,h+2.82,z],.62,2.76,dark);
      for (const sign of [-1,1]) {
        post(px+sign*2.86,z,6,h,.39,2.33,accent);
        const front=z+sign*1.04;
        face([px,7.48,front],[sign,0,0],[0,1,0],[0,0,sign],3.43,3.83,light,true);
        post(px,front,7.36,11.51,.27,.24,dark);
        post(px,front,9.24,9.53,3.67,.26,dark);
      }
      if (!(i%2)) turned(px,z,h,3.65,[[h+.39,3.79,dark],[h+4.12,.14,accent]]);
    }
  }
  // Split the upper ribs around the clock axis and draw them back to a
  // ridge above the view from the tea service.
  for (const z of [33,49,75,89]) for (const s of [-1,1]) {
    const x=70+s*14.24;
    post(x,z,10,16.49,.83,.98,body);
    post(x,z,14.67,15.24,1.38,1.36,light);
    beam([x,15.41,z],[70,25.18,z],.88,1.22,dark);
    beam([x,14.95,z],[70,24.72,z],.15,1.29,accent);
  }
}

// Broad canopies on the islands contrast with the narrow pines on the
// cliffs. Side boughs carry their own crowns instead of a flat leaf card.
function copse(shop,trees) {
  const {beam,turned,body,dark,accent}=shop;
  for (const [x,z,y,h] of trees) {
    turned(x,z,y-.1,1.32,[[y+1,.74,dark],[y+h,.39,body]]);
    for (const [dx,dz,k] of [[0,0,1],[-.26,0,.79],[0,.23,.69],[.25,0,.82]]) {
      const cx=x+h*dx, cz=z+h*dz, top=y+h*k;
      if (k<1) beam([x,top-h*.22,z],[cx,top,cz],.44,.45,body);
      const r=h*(k===1?.34:.22);
      turned(cx,cz,top-.31,.31,[[top+.71,r,dark],[top+.71+r*.48,r*.96,accent],
        [top+.71+r,r*.56,accent],[top+.82+r*1.19,.29,dark]],accent);
    }
  }
}

function forest(shop,id) {
  switch (id) {
    case 285:
      copse(shop,[[18,8,4,10],[36,8,4,13],[64,7,4,8],[87,17,4,13],
        [31,34,4,12],[48,35,4,9],[62,35,4,13],[86,43,4,8],[41,59,4,11],[13,49,4,8]]);
      break;
    case 294:
      copse(shop,[[29,19,4,9],[42,27,12,11],[43,34,12,7],[69,12,12,12],[82,25,10,7]]);
      for (const [x,z,y,h] of [[5,9,10,7],[12,5,7,12],[26,4,7,10],[33,5,4,14],
        [66,5,6,10],[79,5,6,7],[87,5,6,12],[104,5,6,8]]) pine(shop,x,z,y,h);
      break;
    case 300:
      copse(shop,[[27,24,0,17],[11,8,4,9],[49,10,4,12],[54,26,4,10],
        [44,40,4,7],[15,48,4,10]]);
      break;
    case 302:
      copse(shop,[[23,34,10,9],[55,35,10,13],[67,38,12,9],[36,27,0,15]]);
      for (const [x,z,h] of [[6,12,10],[5,20,8],[6,56,9],[76.5,53,12],[58,58,11]])
        pine(shop,x,z,4,h);
      break;
    case 308:
      copse(shop,[[7,12,4,13],[11,6,4,7],[37,9,4,10],[44,8,4,13],[69,6,4,9],
        [27,38,4,11],[37,45,4,13],[55,48,4,8],[63,48,4,12],[72,32,4,10]]);
      break;
    case 309:
      copse(shop,[[8,9,4,10],[18,7,4,9],[32,10,4,13],[46,7,4,8]]);
      for (const [x,z,h] of [[5,24,8],[5,31,13],[5,46,11],[49,30,10],[49,38,12],[49,51,8]])
        pine(shop,x,z,4,h);
      break;
  }
}

// At each yard the walkway and the firing platform sit above the
// original palisade. The side openings stay empty when the gates rise.
function watch(shop,x,z,y,h) {
  const {post,beam,turned,dark,body,light,accent,lamp}=shop;
  for (const s of [-1,1]) {
    for (const t of [-1,1]) {
      post(x+s*1.89,z+t*1.31,y,h+3.48,.58,.49,body);
      // The rails and lamps stand outboard of the four roof posts.
      post(x+s*2.35,z+t*1.81,h-.08,h+.96,.24,.25,dark);
      beam([x+s*1.89,y,z+t*1.31],[x-s*1.89,h,z+t*1.31],.36,.34,dark);
    }
    post(x+s*2.39,z,h+.88,h+1.11,.23,3.72,body);
    post(x,z+s*1.86,h+.88,h+1.11,4.94,.23,body);
    lamp(x+s*1.87,h+1.18,z+1.84,dark,light);
  }
  post(x,z,h-.31,h,5.19,4.1,dark);
  post(x,z,h+3.11,h+3.61,5.08,4.18,body);
  // Close the overhang from the rectangular beam to the octagonal eave.
  turned(x,z,h+3.47,2,[[h+3.69,3.87,body],[h+3.97,3.99,dark],[h+6.84,.19,accent]],dark);
}

function stockadeTowers(shop) {
  // At the north end of the west yard the solid cap starts at y=3
  // but the fence panels end at y=2. The last two bays have barrels.
  for (const x of [49,51,53,55]) shop.post(x,11,1.96,3.04,2,1.96,shop.body);
  for (const [x,z,h] of [[18,26,9],[46,26,11],[65,40,10],[104,26,12],[125,40,9]])
    watch(shop,x,z,0,h);
  for (const [x,z,h] of [[29,19,10],[40,13,14],[75,16,13],[83,20,11],[99,11,15],
    [125,18,12],[28,49,10],[38,47,14],[74,51,16],[83,49,11],[96,50,13]]) pine(shop,x,z,0,h);
}

// The wheels are fixed scenery, not interactive levers. Their two rims
// are linked by broad paddles, with spokes set behind the front ring.
function wheel(shop,x,z,y,r) {
  const {beam,post,dark,body,light,accent}=shop;
  const p=(k,radius,d)=>[x+radius*Math.cos(k*Math.PI/8),y+radius*Math.sin(k*Math.PI/8),z+d];
  for (let k=0;k<16;k++) {
    for (const d of [-.72,.72]) {
      beam(p(k,r,d),p(k+1,r,d),.41,.23,body);
      beam(p(k,r-.29,d),p(k+1,r-.29,d),.11,.26,light);
      if (k%2===0) beam([x,y,z+d],p(k,r,d),.29,.18,accent);
    }
    beam(p(k,r-.13,0),p(k,r+.49,0),.26,1.36,dark);
  }
  post(x,z,y-.51,y+.51,1.02,2.54,body);
  post(x,z,y-.28,y+.28,.56,2.83,light);
}

function sluices(shop) {
  const {post,beam,body,dark,light}=shop;
  for (const x of [10,33,55,81]) {
    wheel(shop,x,48.84,8.61,4.72);
    for (const s of [-1,1]) {
      beam([x+5.46*s,12.44,46.89],[x,15.83,46.89],.52,2.81,body);
      post(x+5.63*s,46.94,8,12.74,.88,2.3,dark);
    }
    post(x,47.48,12.44,12.98,12.6,2.62,body);
    post(x,47.48,12.56,12.73,12.71,2.69,light);
  }
  for (const x of [10,25,41,54,65,80]) {
    beam([x,8,70.41],[x,13,62.51],.91,.81,body);
    post(x,58.63,12.61,13.38,.96,24.31,body);
    post(x,58.63,12.72,12.93,1.06,24.36,light);
  }
}

function minehead(shop) {
  const {beam,post,dark,body,light}=shop;
  for (const [x,z] of [[33,42],[33,82],[37,95]]) {
    for (const s of [-1,1]) {
      beam([x+s*4.34,4,z],[x+s*1.97,15.44,z],.64,.95,body);
      beam([x+s*3.66,6.44,z],[x-s*2.58,12.56,z],.47,.68,dark);
      post(x+s*2,z,13.25,15.56,.84,1.28,body);
    }
    post(x,z,12.66,13.28,7.32,1.31,dark);
    post(x,z,15.17,15.69,6.15,1.46,light);
    wheel(shop,x,z+1.12,13.83,2.27);
  }
  for (const x of [32.79,33.21]) {
    beam([x,16.15,43.12],[x,15.97,83.12],.09,.09,dark);
    beam([x,13.43,43.12],[x,11.59,83.12],.09,.09,dark);
  }
}

function glacier(shop) {
  const {turned,body,dark,accent,light}=shop;
  for (const [x,z,h,base=0] of [[16,11,13],[26,11,9,1],[39,11,17],[54,12,8],[72,11,12],[88,19,10],
    [11,32,8],[54,42,10],[63,42,6],[29,64,11],[41,65,7],[57,65,10],[71,66,6],
    [22,92,9],[36,92,14],[51,92,11],[65,92,7],[77,92,13]]) {
    for (const [dx,dz,k] of [[0,0,1],[1.92,.45,.6],[-1.72,-.35,.71]]) {
      // The northern shelf is one block higher. Keep the centre of
      // the lowest band above its surface so the exporter retains it.
      turned(x+dx,z+dz,base-.2,1.24,[[base+k*h*.19,1.67,dark],[base+k*h*.66,1.14,accent],
        [base+k*h*.79,.94,body],[base+k*h,.07,light]]);
    }
  }
}

// Lantern towers mark turns which are otherwise hidden by the high
// labyrinth walls. The drum and the cornice share a course with the
// domed imperial court. Ruined ones have lost the drum and roof.
function rotunda(shop,x,z,y,r,h,ruined=false) {
  const {turned,post,dark,body,accent,light}=shop;
  turned(x,z,y-.18,r,[[y+.56,r,dark],[y+1.11,r*.83,accent],
    [y+h-1,r*.73,body],[y+h-.64,r*.84,dark],[y+h,r*.92,body]],body);
  for (let k=0;k<8;k++) {
    const a=k*Math.PI/4;
    const px=x+r*.77*Math.cos(a), pz=z+r*.77*Math.sin(a);
    post(px,pz,y+.82,y+h-.54,.49,.49,body);
    post(px,pz,y+h-.93,y+h-.61,.69,.69,accent);
    if (ruined) {
      if (k<5) post(px,pz,y+h,y+h+(k%3+1)*.51,.42,.42,body);
    } else {
      post(px,pz,y+h,y+h+2.91,.55,.55,dark);
    }
  }
  if (ruined) return;
  turned(x,z,y+h,r*.59,[[y+h+2.78,r*.59,light],[y+h+2.81,r,dark],
    [y+h+3.16,r,accent],[y+h+3.54,r*.9,body],[y+h+4.14,r*.84,body],
    [y+h+4.71,r*.64,body],[y+h+5.32,r*.21,accent],[y+h+6.7,.08,light]]);
}

function imperialCourt(shop) {
  const {post,beam,body,accent,dark}=shop;
  for (const side of [-1,1]) {
    rotunda(shop,61+side*17,44,6,4.12,9.38);
    rotunda(shop,61+side*28,67,6,2.46,5.17,true);
    beam([61+side*17,13,44],[61,20.73,44],.92,3.1,dark);
    beam([61+side*17,13.46,44],[61,21.19,44],.29,3.19,accent);
    for (const d of [6,11]) {
      const x=61+side*d;
      post(x,44,6,13.48,1.39,1.52,body);
      post(x,44,11.67,12.43,2.25,2.46,accent);
    }
  }
  post(61,44,12.51,13.68,34,2.93,body);
  post(61,44,13.31,13.63,34,3.11,accent);
  rotunda(shop,61,64,10,5.11,9.43);
}

function crypt(shop) {
  // Lower stumps by the doors, whole towers at the ends of the aisles.
  for (const [x,z,r,h] of [[32,17,3,8],[53,13,3,8],[62,35,4,11],
    [34,51,2,5],[67,57,2,7],[29,74,2,4],[77,43,3,7],[23,39,3,8]])
    rotunda(shop,x,z,4,r,h,h<7);
}

function icePalace(shop) {
  const {post,beam,body,light,dark}=shop;
  // Each flying arch springs from the tops of two different roofs.
  for (const [x,z,r,y] of [[39,28,8,8],[39,40,7,10],[39,52,17,8],[45,70,14,8],
    [39,88,8,8],[34,100,7,12],[33,112,6,12],[39,128,8,12]]) {
    for (const s of [-1,1]) {
      const edge=x+s*r;
      post(edge,z,y-.08,y+4,1.65,1.83,body);
      post(edge,z,y+3,y+3.61,2.33,2.42,light);
      beam([edge,y+3.73,z],[x,y+8.27,z],.91,1.52,dark);
      beam([edge,y+3.65,z],[x,y+8.19,z],.17,1.62,light);
    }
    post(x,z,y+7.47,y+9,.65,1.82,body);
    post(x,z,y+7.9,y+8.41,.87,2.05,light);
  }
  for (const [x,z] of [[26,35],[55,36],[31,65],[58,74],[49,99],[25,114]])
    rotunda(shop,x,z,8,3.11,7.44);
}

// An enclosed timber hall. Above the low partitions an independent
// structure carries three pendant light rings at different heights.
function maze(shop) {
  const {post,beam,turned,dark,body,accent,light,lamp}=shop;
  ceiling(shop,[2,5,10,18,26,34,42,50,59.9],[.1,9,17,25,34,43,51,59.9],15,[5,9,10,17]);
  for (const x of [3,58.8]) for (const z of [6,18,30,42,54]) {
    post(x,z,4,15,1.73,12,body);
    post(x,z,10.62,11,2.24,12,accent);
  }
  for (const z of [1,59]) for (const x of [8,20,32,44,54]) {
    post(x,z,4,15,12,1.78,body);
    post(x,z,10.62,11,12,1.97,accent);
  }
  for (const [x,z,y] of [[17,5,5],[33,9,4],[53,17,12],[25,23,4],
    [39,23,8],[11,31,4],[41,31,4],[49,39,4],[25,53,1],[51,49,4]]) {
    post(x,z,y,14.77,1.31,1.48,body);
    for (const s of [-1,1]) {
      beam([x,10.48,z],[x+s*5.21,14.78,z],.45,.64,dark);
      beam([x,11.48,z],[x,14.78,z+s*3.74],.61,.44,body);
    }
    post(x,z,10.26,10.77,1.74,1.9,accent);
  }
  for (const [x,z,y] of [[24,13,9.14],[31,37,10.37],[18,47,8.46]]) {
    post(x,z,y,15,.12,.12,dark);
    turned(x,z,y-.62,.17,[[y,2.25,dark],[y+.34,2.31,light],[y+.54,2.43,accent]]);
    for (const s of [-1,1]) {
      beam([x,13,z],[x+s*2.18,y+.34,z],.09,.09,dark);
      lamp(x+s*2.13,y+.54,z,body,light);
      lamp(x,y+.54,z+s*2.13,body,light);
    }
  }
}

function crossing(shop) {
  const {post,beam,dark,body,accent}=shop;
  // A continuous rail above the long east-west route, held by the
  // existing trusses. The braces flank the narrow junction at x=45.
  for (const x of [28,52]) {
    post(x,81,7.81,8.31,24.1,.52,body);
    post(x,81,7.86,7.98,24.15,.59,accent);
  }
  for (const x of [21,35,59,69]) {
    post(x,81,6.09,8.32,.49,.49,dark);
    for (const s of [-1,1]) beam([x,6.43,81],[x+s*2.61,8,81],.24,.29,body);
  }
  // The west flank is a twelve-block ridge. Keep both platforms
  // on its crest, away from the narrow corridor at x=16..20.
  watch(shop,11,62,12,17);
  watch(shop,32,46,12,16);
  for (const [x,z,h] of [[54,49,9],[65,49,10],[77,69,14]]) watch(shop,x,z,4,h);
}

// First coordinate = fixed row (or column for a transverse bay). The
// pair that follows identifies the flanking banks, not a travel order.
function build(id,shop) {
  forest(shop,id);
  switch (id) {
    case 283: // flooded lower chambers
      glacier(shop);
      vault(shop,[[11,29,41],[11,7,16],[37,7,14]],false,-2);
      truss(shop,[[16,19,21],[26,36,43]],true);
      break;
    case 284:
      temple(shop,false);
      vault(shop,[[38,12,23],[13,13,26],[20,23,28]]);
      truss(shop,[[35,13,30],[20,26,41]],true);
      break;
    case 285:
      bower(shop,[[14,34,39],[13,9,15],[24,7,19]]);
      truss(shop,[[25,12,15]],true);
      break;
    case 286:
      sluices(shop);
      vault(shop,[[11,8,12],[16,8,12],[9,31,43]]);
      truss(shop,[[18,16,18],[29,16,18],[12,23,35],[37,23,35]],true);
      break;
    case 287:
      chamber(shop,false);
      gallery(shop,29,48.11,24);
      truss(shop,[[16,7,21],[20,7,21]]);
      break;
    case 288: banquet(shop); clock(shop); break;
    case 289: // paired branches, with a higher rib over each junction
      for (const [x,z,h] of [[21,25,8],[47,25,6],[65,34,9],[83,49,6],[37,63,5],
        [49,72,7],[65,73,7],[34,83,5],[83,79,8],[28,93,7],[104,64,6]])
        rotunda(shop,x,z,4,3.05,h,h<7);
      vault(shop,[[38,26,30],[44,26,30],[28,12,22],[33,35,39],[19,29,39]]);
      truss(shop,[[13,18,20],[35,17,23]],true);
      break;
    case 290:
      crossing(shop);
      truss(shop,[[10,39,42],[17,39,42],[29,39,42],[34,39,42],[32,25,28]],true);
      vault(shop,[[13,19,24],[29,20,23]]);
      break;
    case 294:
      bower(shop,[[12,2,11],[12,26,34],[13,41,44]]);
      truss(shop,[[19,10,13],[43,10,19]],true);
      break;
    case 295: // uninterrupted tie beams stop short of all four gate leaves
      stockadeTowers(shop);
      truss(shop,[12,18,31,37,44,54,62].map(x=>[x,13,19]),true);
      break;
    case 296:
      minehead(shop);
      truss(shop,[[10,9,12],[17,9,12],[24,7,14],[34,8,13]]);
      truss(shop,[[15,42,45],[22,42,45]],true);
      break;
    case 297:
      crags(shop,[[28,14,10,11],[46,12,10,19],[64,12,9,9],[83,13,9,13],
        [95,14,8,18],[118,12,9,14],[12,37,8,10],[63,51,7,13],[78,61,9,12],
        [56,69,8,11],[95,70,8,14],[122,71,7,13]],11.91);
      truss(shop,[[19,20,28],[23,12,22],[24,39,42]]);
      vault(shop,[[32,12,17],[41,22,26]],true);
      break;
    case 298:
      imperialCourt(shop);
      vault(shop,[[29,14,26],[29,34,44]]);
      vault(shop,[[21,26,32],[42,27,32]],true);
      break;
    case 299:
      for (const [x,z,y,h] of [[19,27,6,6],[27,27,6,4],[44,34,6,9],[52,27,6,4],
        [55,11,8,7],[35,42,4,5],[57,51,4,9],[29,51,4,6]]) rotunda(shop,x,z,y,2.48,h,true);
      vault(shop,[[10,10,14],[14,14,19],[18,18,29]]);
      truss(shop,[[12,4,12],[18,21,26],[25,21,26]],true);
      break;
    case 300:
      bower(shop,[[10,18,25],[16,15,21],[20,8,17]]);
      truss(shop,[[10,15,22],[14,16,26]],true);
      break;
    case 301:
      chamber(shop,true);
      gallery(shop,25,36.11,22);
      truss(shop,[[9,5,19],[13,5,19],[16,5,19]]);
      break;
    case 302:
      bower(shop,[[9,5,12],[16,7,10]]);
      truss(shop,[[12,24,27],[19,24,27],[24,24,27]],true);
      break;
    case 303:
      crypt(shop);
      vault(shop,[[12,18,23],[20,20,22],[32,24,28],[17,2,6],[17,35,42],[8,35,39]]);
      vault(shop,[[14,37,41],[26,29,37]],true);
      break;
    case 305:
      icePalace(shop);
      vault(shop,[[13,17,21],[20,17,21],[29,17,21],[43,17,22],[52,14,18],[60,16,21]]);
      truss(shop,[[21,33,44]],true);
      break;
    case 307:
      temple(shop,true);
      vault(shop,[[8,7,23],[12,19,29],[22,11,19]]);
      vault(shop,[[5,10,16],[22,2,17]],true);
      break;
    case 308:
      bower(shop,[[10,7,16],[11,4,21],[9,20,36]]);
      bower(shop,[[9,8,17],[28,4,11]],true);
      break;
    case 309:
      truss(shop,[[19,2,10],[19,10,16],[20,16,24]]);
      bower(shop,[[5,9,27],[20,9,27]],true);
      break;
    case 315:
      maze(shop);
      vault(shop,[[5,7,14],[12,3,10],[7,18,26],[18,6,21]],false,2);
      truss(shop,[[19,16,21],[21,1,8]],true);
      break;
    case 397:
      highPass(shop);
      bower(shop,[[51,27,34],[41,29,36],[34,30,35]]);
      truss(shop,[[11,54,60],[24,52,58]],true);
      break;
    case 403: bridgeBanks(shop); suspension(shop); break;
    case 404:
      caldera(shop);
      truss(shop,[[14,57,66],[32,63,69],[45,61,70],
        [64,58,65],[77,51,58]],false,true);
      truss(shop,[[46,83,88],[37,85,89]],true,true);
      vault(shop,[[81,17,31]]);
      break;
    case 405: ship(shop); break;
    case 406:
      clerestory(shop);
      vault(shop,[[15,8,11],[22,8,11],[34,5,11],[45,8,11],
        [14,23,27],[24,23,27],[37,22,27]],true);
      vault(shop,[[16,5,10],[15,41,43]]);
      break;
  }
}

export function atmosphereC(mapId,grid,quads,picture,prepare) {
  const room=rooms.get(mapId);
  if (!room || grid?.w!==room[0] || grid.h!==room[1] || grid.map?.tileset_id!==room[2]) return;
  const shop=workshop(quads,picture,q=>{
    if (q.lit) q.lampGain=1.38;
    return prepare(q);
  });
  function colour([x,y,z,corner]) {
    if (!corner) return shop.paint(x,y,z,1,1,31,31);
    const l=corner%2?3:18, t=corner<3?3:18;
    return shop.paint(x,y,z,l,t,l+9,t+9);
  }
  const palette=room.slice(3).map(colour);
  if (palette.some(v=>!v)) return;
  [shop.dark,shop.body,shop.light,shop.accent]=palette;
  build(mapId,shop);
}
