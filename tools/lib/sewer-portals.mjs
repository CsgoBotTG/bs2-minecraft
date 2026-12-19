// The same cast-stone surround marks the watercourse at both ends of
// 131/e2. All jambs are outside the opening, including the narrow drains.
export function portal(m,x,y,z,sign,h,r,w,depth,grated=false) {
  const front=z+sign*depth, back=grated ? z-.025 : z;
  const point = (i,R,Z) => [x-R*Math.cos(i*Math.PI/12),y+h+R*Math.sin(i*Math.PI/12),Z];
  for (let i=0;i<12;i++) {
    m.face([point(i,r+w,front),point(i,r,front),point(i+1,r,front),point(i+1,r+w,front)],
      i%2 ? m.stone : m.wet,2,sign);
    for (const R of [r,r+w]) {
      m.face([point(i,R,back),point(i,R,front),point(i+1,R,front),point(i+1,R,back)],m.trim,1,R===r?-1:1);
    }
    const a=point(i,r,z), b=point(i+1,r,z), top=y+(grated ? h-.03 : 4);
    m.face([a,[a[0],top,z],[b[0],top,z],b],grated ? m.deep : m.wet,2,sign);
  }
  for (const s of [-1,1]) {
    const cx=x+s*(r+w/2), Z=(back+front)/2;
    m.box(cx,y,Z,w,h,Math.abs(front-back),m.stone,1);
    m.box(cx,y+h-.22,Z,w+.14,.22,depth+.13,m.trim);
    m.box(cx,y,Z,w+.12,.33,depth+.11,m.wet);
  }
  m.box(x,y+h+r-.09,(z+front)/2,w+.06,w+.21,depth+.16,m.trim);
}

// Keep the outlet and its arch on exactly the same six chords.
export function bore(m,x,y,start,end,h,bands) {
  const point=(i,z,r=1) => [x-r*Math.cos(i*Math.PI/6),y+h+r*Math.sin(i*Math.PI/6),z];
  for (let i=0;i<6;i++) {
    const span=(a,b,r,mat) =>
      m.face([point(i,a,r),point(i,b,r),point(i+1,b,r),point(i+1,a,r)],mat,1,-1);
    for (let a=start;a<end-.44;a+=2) span(a,Math.min(a+2,end-.44),1,m.vault);
    for (const z of bands) {
      span(z-.14,z+.14,.88,m.trim);
      for (const s of [-1,1]) {
        const k=z+.14*s;
        m.face([point(i,k),point(i,k,.88),point(i+1,k,.88),point(i+1,k)],m.stone,2,s);
      }
    }
  }
  for (const s of [-1,1]) {
    for (const z of bands)
      m.box(x+s*.95,y,z,.14,h,.28,m.wet,1);
    for (let z=start;z<end;z+=2)
      m.box(x+s*.93,y,z+1,.15,.19,2,m.trim,2);
  }
}

// A short forced perspective beyond the transfer centre. Keep the lamp
// and its reflection on the back of the recess, away from the character.
export function outlet(m,x,y,end,h,floor) {
  const scales=[1,.72,.54,.41,.32], k=scales.at(-1);
  const p=(u,v,s) => [x+s*u,y+1.55+s*(v-1.55),end-.08-.36*(s-k)/(1-k)];
  const stones=[m.wet,m.vault,m.shadow,m.deep];
  for (let i=0;i<4;i++) {
    const a=scales[i], b=scales[i+1];
    // Subdivide the floor to keep the water line continuous across the
    // diagonal of each trapezoid. Walls can use a whole course.
    for (const s of [-1,1]) {
      m.face([p(s,2,a),p(s,0,a),p(s,0,b),p(s,2,b)],stones[i],0,-s);
      m.face([p(s,h,a),p(s,2,a),p(s,2,b),p(s,h,b)],stones[i],0,-s);
    }
    for (let j=0;j<8;j++) {
      const u=a+(b-a)*j/8, v=a+(b-a)*(j+1)/8;
      const [left,t]=floor.uv[0], top=t+j*4;
      const strip={...floor,uv:[[left,top],[left,top+4],[left+32,top+4],[left+32,top]]};
      m.face([p(-1,0,u),p(-1,0,v),p(1,0,v),p(1,0,u)],strip,1);
    }
    const crown=(j,s)=>p(-Math.cos(j*Math.PI/6),h+Math.sin(j*Math.PI/6),s);
    for (let j=0;j<6;j++) {
      m.face([crown(j,a),crown(j,b),crown(j+1,b),crown(j+1,a)],stones[i],1,-1);
    }
  }
  m.face([p(-1,h+1,k),p(-1,0,k),p(1,0,k),p(1,h+1,k)],m.deep,2,-1);
  const mark=(u,v,w,d,mat) => m.face([
    p(u-w,v+d,k+.01),p(u-w,v,k+.01),p(u+w,v,k+.01),p(u+w,v+d,k+.01),
  ],mat,2,-1);
  mark(0,h-.3,.2,.39,m.glass);
  mark(0,h+.09,.08,.8,m.iron);
  for (const [i,u] of [-.03,.12,-.09,.02].entries()) mark(u,.04+i*.08,.31-i*.045,.05,m.reflection);
}

// The eight northern transfer cells lead back to the broad stairs at
// 5 (45,38). The whole vignette fits north of the first row's centres.
export function cityStairs(m) {
  const p=(u,v,s) => [46+s*u,25.9+s*(v-3.9),.48*s];
  const arch=(j,s)=>p(-8*Math.cos(j*Math.PI/8),3.9+4*Math.sin(j*Math.PI/8),s);
  const k=.21;
  for (let i=0;i<6;i++) {
    const a=1-(1-k)*i/6, b=1-(1-k)*(i+1)/6;
    for (let u=-8;u<8;u+=2) {
      m.face([p(u,0,b),p(u,0,a),p(u+2,0,a),p(u+2,0,b)],i%2 ? m.tread : m.riser,2);
    }
    for (const s of [-1,1]) for (const v of [0,1.95]) {
      m.face([p(s*8,v+1.95,a),p(s*8,v,a),p(s*8,v,b),p(s*8,v+1.95,b)],m.masonry,0,-s);
    }
    for (let j=0;j<8;j++) {
      m.face([arch(j,a),arch(j,b),arch(j+1,b),arch(j+1,a)],i%3 ? m.vault : m.trim,1,-1);
    }
  }
  for (let i=0;i<8;i++) {
    const a=arch(i,k), b=arch(i+1,k);
    m.face([a,[a[0],25.07,a[2]],[b[0],25.07,b[2]],b],m.vault,2);
  }
  // Distant landing and two lit windows, above the transfer plane.
  for (const sign of [-1,1]) {
    const x=46+sign*1.12;
    m.box(x,25.25,.134,.62,1.08,.04,m.plank);
    for (const dx of [-.13,.13]) {
      for (const y of [25.39,25.85])
        m.face([[x+dx-.09,y+.37,.158],[x+dx-.09,y,.158],[x+dx+.09,y,.158],[x+dx+.09,y+.37,.158]],m.glass,2);
    }
  }
  for (let i=0;i<6;i++) {
    const u=.99-i*.085, y=25.08+i*.13;
    m.face([[46-u+.085,y+.13,.154],[46-u,y,.154],[46+u,y,.154],[46+u-.085,y+.13,.154]],
      i%2 ? m.riser : m.tread,2);
  }
  // The roof starts at z=0. Close the corners behind the last course.
  for (let i=0;i<8;i++) {
    const a=arch(i,1), b=arch(i+1,1);
    m.face([[a[0],30.1,.48],a,b,[b[0],30.1,.48]],m.masonry,2);
  }
  for (const s of [-1,1]) {
    const x=46+s*3.3;
    m.box(x,24.07,.31,.38,3.24,.15,m.wet,1);
    m.box(x,24.07,.32,.56,.27,.25,m.trim);
    m.box(x,26.86,.42,.56,.22,.42,m.trim);
    m.lantern(46+s*3.1,24.97,.78,27.15);
  }
  m.box(46,27.08,.64,7.36,.3,.76,m.iron);
  m.box(46,27.38,.64,7.36,.27,.76,m.trim);
}

// A barred skylight above the two southbound arches. The culvert behind
// the player on entering 56 is one-way and gets no light.
export function fanlight(m,x,y,z) {
  m.turn(2,[x,y,z-.48],[
    [0,.82],[0,1.04,m.trim],[.41,1.04,m.wet],
    [.41,.82],[0,.82,m.iron],
  ],16);
  m.turn(2,[x,y,z-.04],[[0,.01],[0,.82,m.glass]],16);
  for (const i of [-2,-1,0,1,2]) {
    const d=i*.33,h=Math.sqrt(.82**2-d*d);
    m.box(x+d,y-h,z-.22,.09,h*2,.1,m.iron,1);
  }
  m.box(x,y-.07,z-.32,1.66,.14,.12,m.rust,0);
  m.box(x,y-1.11,z-.29,2.4,.21,.6,m.trim);
}

// A lower transverse arch marks the opening to the west landing. The
// ring sits below the long barrel vault, above both side pipes.
export function crossing(m) {
  function point(i,z,offset=0) {
    const a=i*Math.PI/14;
    return [49-(10.27+offset)*Math.cos(a),3.42+(2.81+offset)*Math.sin(a),z];
  }
  for (let i=0;i<14;i++) {
    const reveal=(z,offset)=>point(i,z,offset);
    m.face([reveal(88),reveal(89.4),point(i+1,89.4),point(i+1,88)],m.vault,1,-1);
    for (const sign of [-1,1]) {
      const z=88.7+sign*.7, inset=z-sign*.23;
      m.face([reveal(z),reveal(z,.78),point(i+1,z,.78),point(i+1,z)],i%2 ? m.stone : m.wet,2,sign);
      m.face([reveal(z,.78),reveal(inset,.78),point(i+1,inset,.78),point(i+1,z,.78)],m.trim,1);
      const a=reveal(inset,.78), b=point(i+1,inset,.78);
      m.face([a,[a[0],9.8,inset],[b[0],9.8,inset],b],m.masonry,2,sign);
    }
  }
  for (const x of [38.33,59.67]) {
    m.box(x,0,88.7,.74,2.69,1.04,m.wet,1);
    m.box(x,0,88.7,.99,.42,1.43,m.trim);
    m.box(x,2.46,88.7,1.04,.34,1.49,m.trim);
    m.box(x,2.8,88.7,.32,.56,1.22,m.iron,1);
    m.box(x,3.36,88.7,1.11,.32,1.66,m.trim);
  }
  m.box(49,5.97,88.7,1.31,1.31,1.81,m.trim);
  for (const x of [44,54]) m.lantern(x,3.76,88.7,5.95);
}
